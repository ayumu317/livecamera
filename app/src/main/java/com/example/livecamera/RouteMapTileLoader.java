package com.example.livecamera;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Pure WGS-84/GCJ-02 coordinate helper and lightweight cached raster tile stitcher for
 * Stage 2 Route Topology real-map backdrops (AMap in Mainland China, Carto Voyager / OSM overseas).
 */
public final class RouteMapTileLoader {

    public static final String ATTRIBUTION_AMAP = "© 高德地图";
    public static final String ATTRIBUTION_CARTO_OSM = "© CARTO · OSM";

    private static final String USER_AGENT = "LiveCamera-LBS/2.0";
    private static final String DISK_CACHE_DIR = "map_tiles";
    private static final int MEMORY_CACHE_MAX_TILES = 24;
    private static final int MAX_TILES_PER_BACKDROP = 12;
    private static final int MIN_FETCH_ZOOM = 2;
    private static final long CONNECT_TIMEOUT_MS = 2500L;
    private static final long READ_TIMEOUT_MS = 3000L;
    private static final long BATCH_WAIT_TIMEOUT_MS = 4200L;

    // Krasovsky 1940 ellipsoid constants for GCJ-02 transform
    private static final double KRASOVSKY_A = 6378245.0;
    private static final double KRASOVSKY_EE = 0.00669342162296594323;

    private static final Object INIT_LOCK = new Object();
    @Nullable
    private static volatile OkHttpClient httpClient;
    @Nullable
    private static volatile LruCache<String, Bitmap> tileMemoryCache;
    @Nullable
    private static volatile ExecutorService asyncExecutor;
    @Nullable
    private static volatile ExecutorService tileFetchExecutor;
    @Nullable
    private static volatile Handler mainHandler;

    public static final class MapBackdropResult {
        @NonNull
        public final Bitmap bitmap;
        @NonNull
        public final String attribution;

        public MapBackdropResult(@NonNull Bitmap bitmap, @Nullable String attribution) {
            this.bitmap = bitmap;
            this.attribution = attribution == null ? "" : attribution.trim();
        }
    }

    public interface BackdropCallback {
        void onBackdropLoaded(@Nullable MapBackdropResult result);
    }

    private RouteMapTileLoader() {
    }

    /**
     * Pure JVM-testable check for whether a WGS-84 coordinate lies inside Mainland China
     * (excluding Japan, Korea, Okinawa, and Taiwan so overseas anime pilgrimage spots
     * stay on accurate WGS-84 Carto/OSM tiles).
     */
    public static boolean isInMainlandChina(double lat, double lng) {
        if (!Double.isFinite(lat) || !Double.isFinite(lng)) {
            return false;
        }
        if (lat < 18.0 || lat > 53.6 || lng < 73.5 || lng > 135.1) {
            return false;
        }
        // Exclude Taiwan island
        if (lat >= 21.8 && lat <= 25.4 && lng >= 119.9 && lng <= 122.2) {
            return false;
        }
        // Piecewise eastern coastline limit to exclude Korea, Kyushu, Okinawa, and western Japan
        if (lat < 25.5 && lng > 119.8) {
            return false;
        }
        if (lat < 29.5 && lng > 122.2) {
            return false;
        }
        if (lat < 38.0 && lng > 123.0) {
            return false;
        }
        if (lat < 41.0 && lng > 124.5) {
            return false;
        }
        if (lat < 43.5 && lng > 131.3) {
            return false;
        }
        return true;
    }

    /**
     * Converts WGS-84 coordinates to GCJ-02 when inside Mainland China; returns
     * {@code [wgsLat, wgsLng]} unchanged outside Mainland China.
     */
    @NonNull
    public static double[] wgs84ToGcj02(double wgsLat, double wgsLng) {
        if (!isInMainlandChina(wgsLat, wgsLng)) {
            return new double[] { wgsLat, wgsLng };
        }
        double dLat = transformLat(wgsLng - 105.0, wgsLat - 35.0);
        double dLng = transformLng(wgsLng - 105.0, wgsLat - 35.0);
        double radLat = wgsLat / 180.0 * Math.PI;
        double magic = Math.sin(radLat);
        magic = 1.0 - KRASOVSKY_EE * magic * magic;
        double sqrtMagic = Math.sqrt(magic);
        dLat = (dLat * 180.0) / ((KRASOVSKY_A * (1.0 - KRASOVSKY_EE)) / (magic * sqrtMagic) * Math.PI);
        dLng = (dLng * 180.0) / (KRASOVSKY_A / sqrtMagic * Math.cos(radLat) * Math.PI);
        return new double[] { wgsLat + dLat, wgsLng + dLng };
    }

    /**
     * Synchronously fetches (via memory -> disk -> network) and stitches a real map backdrop
     * bitmap matching {@code viewport}. Never throws; returns {@code null} when offline,
     * timed out, or fewer than half the required tiles loaded.
     */
    @Nullable
    public static MapBackdropResult loadBackdropBitmapSync(
            @NonNull Context context,
            @NonNull RouteTopologyHelper.MapViewport viewport,
            int widthPx,
            int heightPx,
            boolean isDarkTheme
    ) {
        if (context == null || viewport == null || widthPx <= 0 || heightPx <= 0) {
            return null;
        }
        Bitmap stitched = null;
        try {
            Context appContext = context.getApplicationContext();
            if (appContext == null) {
                appContext = context;
            }
            File diskCacheDir = new File(appContext.getCacheDir(), DISK_CACHE_DIR);
            if (!diskCacheDir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                diskCacheDir.mkdirs();
            }

            double worldSizePx = 256.0 * Math.pow(2.0, viewport.zoom);
            if (!Double.isFinite(worldSizePx) || worldSizePx <= 0.0) {
                return null;
            }

            double worldLeft = viewport.centerWorldX - (widthPx * 0.5) / worldSizePx;
            double worldRight = viewport.centerWorldX + (widthPx * 0.5) / worldSizePx;
            double worldTop = viewport.centerWorldY - (heightPx * 0.5) / worldSizePx;
            double worldBottom = viewport.centerWorldY + (heightPx * 0.5) / worldSizePx;

            // Choose highest tile zoom <= viewport.zoom that covers the canvas in <= 12 tiles.
            // Because AMap scale=2 and Carto @2x return 512x512 tiles, stepping down 1 zoom on
            // high-DPI / 1080px canvases yields crisp 1:1 native resolution with 4-6 tiles.
            int fetchZoom = viewport.zoom;
            TileRange range = computeTileRange(worldLeft, worldRight, worldTop, worldBottom, fetchZoom);
            while (fetchZoom > MIN_FETCH_ZOOM && range.tileCount() > MAX_TILES_PER_BACKDROP) {
                fetchZoom--;
                range = computeTileRange(worldLeft, worldRight, worldTop, worldBottom, fetchZoom);
            }

            int totalTiles = range.tileCount();
            if (totalTiles <= 0 || totalTiles > MAX_TILES_PER_BACKDROP) {
                return null;
            }

            final int resolvedFetchZoom = fetchZoom;
            final int n = 1 << resolvedFetchZoom;
            final boolean useAmap = viewport.useGcj02Tiles;
            final File cacheDirRef = diskCacheDir;

            List<TileRequest> requests = new ArrayList<>(totalTiles);
            for (int ty = range.minTileY; ty <= range.maxTileY; ty++) {
                for (int tx = range.minTileX; tx <= range.maxTileX; tx++) {
                    int wrappedTx = ((tx % n) + n) % n;
                    requests.add(new TileRequest(tx, wrappedTx, ty));
                }
            }

            // Fetch tiles concurrently on bounded daemon pool so multi-tile loads complete quickly
            ExecutorService pool = getTileFetchExecutor();
            List<Future<TileLoadResult>> futures = new ArrayList<>(requests.size());
            for (final TileRequest req : requests) {
                Callable<TileLoadResult> task = () -> fetchSingleTile(
                        cacheDirRef,
                        useAmap,
                        isDarkTheme,
                        resolvedFetchZoom,
                        req
                );
                futures.add(pool.submit(task));
            }

            long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(BATCH_WAIT_TIMEOUT_MS);
            List<TileLoadResult> loadedTiles = new ArrayList<>(requests.size());
            boolean anyUsedOsmFallback = false;

            for (Future<TileLoadResult> future : futures) {
                long remainingMs = TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime());
                try {
                    TileLoadResult res = future.get(Math.max(150L, remainingMs), TimeUnit.MILLISECONDS);
                    if (res != null && res.bitmap != null && !res.bitmap.isRecycled()) {
                        loadedTiles.add(res);
                        if (res.usedOsmFallback) {
                            anyUsedOsmFallback = true;
                        }
                    }
                } catch (Throwable ignored) {
                    future.cancel(true);
                }
            }

            // Require at least half the tiles to succeed; otherwise let caller render rich contours
            if (loadedTiles.isEmpty() || loadedTiles.size() * 2 < totalTiles) {
                return null;
            }

            stitched = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(stitched);
            canvas.drawColor(isDarkTheme ? 0xFF121B31 : 0xFFEEF3F8);

            Paint tilePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            Rect srcRect = new Rect();
            RectF dstRect = new RectF();

            for (TileLoadResult tile : loadedTiles) {
                Bitmap bmp = tile.bitmap;
                if (bmp == null || bmp.isRecycled()) {
                    continue;
                }
                double wx0 = tile.request.unwrappedTx / (double) n;
                double wx1 = (tile.request.unwrappedTx + 1) / (double) n;
                double wy0 = tile.request.ty / (double) n;
                double wy1 = (tile.request.ty + 1) / (double) n;

                float left = (float) (widthPx * 0.5 + (wx0 - viewport.centerWorldX) * worldSizePx);
                float right = (float) (widthPx * 0.5 + (wx1 - viewport.centerWorldX) * worldSizePx);
                float top = (float) (heightPx * 0.5 + (wy0 - viewport.centerWorldY) * worldSizePx);
                float bottom = (float) (heightPx * 0.5 + (wy1 - viewport.centerWorldY) * worldSizePx);

                // Overlap tile edges by 0.5px to prevent subpixel hairline seams on high-DPI screens
                srcRect.set(0, 0, bmp.getWidth(), bmp.getHeight());
                dstRect.set(left - 0.5f, top - 0.5f, right + 0.5f, bottom + 0.5f);
                canvas.drawBitmap(bmp, srcRect, dstRect, tilePaint);
            }

            // Apply cohesive dark-blue dim overlay over light AMap or fallback OSM tiles in dark theme
            if (isDarkTheme && (useAmap || anyUsedOsmFallback)) {
                Paint dimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                dimPaint.setStyle(Paint.Style.FILL);
                dimPaint.setColor(Color.argb(122, 11, 20, 44));
                canvas.drawRect(0f, 0f, widthPx, heightPx, dimPaint);
            }

            String attribution = useAmap ? ATTRIBUTION_AMAP : ATTRIBUTION_CARTO_OSM;
            Bitmap ready = stitched;
            stitched = null;
            return new MapBackdropResult(ready, attribution);
        } catch (Throwable ignored) {
            if (stitched != null && !stitched.isRecycled()) {
                stitched.recycle();
            }
            return null;
        }
    }

    /**
     * Asynchronously loads a real map backdrop bitmap on a dedicated daemon background executor
     * and delivers the result to {@code callback} on the main thread.
     */
    public static void loadBackdropBitmapAsync(
            @NonNull Context context,
            @NonNull RouteTopologyHelper.MapViewport viewport,
            int widthPx,
            int heightPx,
            boolean isDarkTheme,
            @NonNull BackdropCallback callback
    ) {
        if (callback == null) {
            return;
        }
        if (context == null || viewport == null || widthPx <= 0 || heightPx <= 0) {
            postToMain(() -> callback.onBackdropLoaded(null));
            return;
        }
        final Context appContext = context.getApplicationContext() != null
                ? context.getApplicationContext()
                : context;
        getAsyncExecutor().execute(() -> {
            MapBackdropResult result = null;
            try {
                result = loadBackdropBitmapSync(appContext, viewport, widthPx, heightPx, isDarkTheme);
            } catch (Throwable ignored) {
                result = null;
            }
            final MapBackdropResult delivered = result;
            postToMain(() -> callback.onBackdropLoaded(delivered));
        });
    }

    @Nullable
    private static TileLoadResult fetchSingleTile(
            @NonNull File diskCacheDir,
            boolean useAmap,
            boolean isDarkTheme,
            int zoom,
            @NonNull TileRequest req
    ) {
        String styleKey = useAmap
                ? "amap"
                : (isDarkTheme ? "carto_dark" : "carto_voyager");
        String cacheKey = String.format(
                Locale.US,
                "%s_z%d_x%d_y%d",
                styleKey,
                zoom,
                req.wrappedTx,
                req.ty
        );

        LruCache<String, Bitmap> memCache = getMemoryCache();
        Bitmap cachedMem = memCache.get(cacheKey);
        if (cachedMem != null && !cachedMem.isRecycled()) {
            return new TileLoadResult(req, cachedMem, false);
        }

        File diskFile = new File(diskCacheDir, cacheKey + ".tile");
        Bitmap cachedDisk = decodeBitmapFromFile(diskFile);
        if (cachedDisk != null) {
            memCache.put(cacheKey, cachedDisk);
            return new TileLoadResult(req, cachedDisk, false);
        }

        if (useAmap) {
            String primaryUrl = String.format(
                    Locale.US,
                    "https://webrd02.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=2&style=8&x=%d&y=%d&z=%d",
                    req.wrappedTx,
                    req.ty,
                    zoom
            );
            byte[] bytes = downloadTileBytes(primaryUrl);
            if (bytes == null) {
                String backupUrl = String.format(
                        Locale.US,
                        "https://webrd01.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=2&style=7&x=%d&y=%d&z=%d",
                        req.wrappedTx,
                        req.ty,
                        zoom
                );
                bytes = downloadTileBytes(backupUrl);
            }
            Bitmap decoded = decodeAndCache(bytes, diskFile, cacheKey, memCache);
            return decoded != null ? new TileLoadResult(req, decoded, false) : null;
        }

        // Overseas: Carto Voyager (light) or Carto Dark All (dark), fallback to OSM
        String cartoUrl = String.format(
                Locale.US,
                isDarkTheme
                        ? "https://basemaps.cartocdn.com/dark_all/%d/%d/%d@2x.png"
                        : "https://basemaps.cartocdn.com/rastertiles/voyager/%d/%d/%d@2x.png",
                zoom,
                req.wrappedTx,
                req.ty
        );
        byte[] bytes = downloadTileBytes(cartoUrl);
        if (bytes != null) {
            Bitmap decoded = decodeAndCache(bytes, diskFile, cacheKey, memCache);
            if (decoded != null) {
                return new TileLoadResult(req, decoded, false);
            }
        }

        String osmKey = String.format(Locale.US, "osm_z%d_x%d_y%d", zoom, req.wrappedTx, req.ty);
        Bitmap cachedOsmMem = memCache.get(osmKey);
        if (cachedOsmMem != null && !cachedOsmMem.isRecycled()) {
            return new TileLoadResult(req, cachedOsmMem, true);
        }
        File osmDiskFile = new File(diskCacheDir, osmKey + ".tile");
        Bitmap cachedOsmDisk = decodeBitmapFromFile(osmDiskFile);
        if (cachedOsmDisk != null) {
            memCache.put(osmKey, cachedOsmDisk);
            return new TileLoadResult(req, cachedOsmDisk, true);
        }

        String osmUrl = String.format(
                Locale.US,
                "https://tile.openstreetmap.org/%d/%d/%d.png",
                zoom,
                req.wrappedTx,
                req.ty
        );
        byte[] osmBytes = downloadTileBytes(osmUrl);
        Bitmap osmDecoded = decodeAndCache(osmBytes, osmDiskFile, osmKey, memCache);
        return osmDecoded != null ? new TileLoadResult(req, osmDecoded, true) : null;
    }

    @Nullable
    private static byte[] downloadTileBytes(@NonNull String url) {
        try {
            Request request = new Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "image/png,image/webp,image/jpeg,image/*;q=0.8")
                    .get()
                    .build();
            try (Response response = getHttpClient().newCall(request).execute()) {
                if (!response.isSuccessful()) {
                    return null;
                }
                ResponseBody body = response.body();
                if (body == null) {
                    return null;
                }
                byte[] data = body.bytes();
                if (data == null || data.length < 64) {
                    return null;
                }
                return data;
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Nullable
    private static Bitmap decodeAndCache(
            @Nullable byte[] bytes,
            @NonNull File diskFile,
            @NonNull String cacheKey,
            @NonNull LruCache<String, Bitmap> memCache
    ) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
        if (decoded == null || decoded.getWidth() <= 0 || decoded.getHeight() <= 0) {
            return null;
        }
        memCache.put(cacheKey, decoded);
        writeDiskCacheBestEffort(diskFile, bytes);
        return decoded;
    }

    @Nullable
    private static Bitmap decodeBitmapFromFile(@NonNull File file) {
        if (!file.exists() || !file.isFile() || file.length() < 64L) {
            return null;
        }
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap decoded = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
            if (decoded != null && decoded.getWidth() > 0 && decoded.getHeight() > 0) {
                return decoded;
            }
        } catch (Throwable ignored) {
            // Corrupt file; remove best effort.
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
        return null;
    }

    private static void writeDiskCacheBestEffort(@NonNull File diskFile, @NonNull byte[] bytes) {
        File tempFile = new File(diskFile.getParentFile(), diskFile.getName() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tempFile)) {
            fos.write(bytes);
            fos.flush();
        } catch (IOException ignored) {
            //noinspection ResultOfMethodCallIgnored
            tempFile.delete();
            return;
        }
        if (!tempFile.renameTo(diskFile)) {
            //noinspection ResultOfMethodCallIgnored
            diskFile.delete();
            if (!tempFile.renameTo(diskFile)) {
                //noinspection ResultOfMethodCallIgnored
                tempFile.delete();
            }
        }
    }

    @NonNull
    private static TileRange computeTileRange(
            double worldLeft,
            double worldRight,
            double worldTop,
            double worldBottom,
            int zoom
    ) {
        int n = 1 << zoom;
        int minTileX = (int) Math.floor(worldLeft * n);
        int maxTileX = (int) Math.floor(worldRight * n - 1e-9);
        if (maxTileX < minTileX) {
            maxTileX = minTileX;
        }
        int minTileY = Math.max(0, (int) Math.floor(worldTop * n));
        int maxTileY = Math.min(n - 1, (int) Math.floor(worldBottom * n - 1e-9));
        if (maxTileY < minTileY) {
            maxTileY = minTileY;
        }
        return new TileRange(minTileX, maxTileX, minTileY, maxTileY);
    }

    private static double transformLat(double x, double y) {
        double ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y
                + 0.2 * Math.sqrt(Math.abs(x));
        ret += (20.0 * Math.sin(6.0 * x * Math.PI) + 20.0 * Math.sin(2.0 * x * Math.PI)) * 2.0 / 3.0;
        ret += (20.0 * Math.sin(y * Math.PI) + 40.0 * Math.sin(y / 3.0 * Math.PI)) * 2.0 / 3.0;
        ret += (160.0 * Math.sin(y / 12.0 * Math.PI) + 320.0 * Math.sin(y * Math.PI / 30.0)) * 2.0 / 3.0;
        return ret;
    }

    private static double transformLng(double x, double y) {
        double ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y
                + 0.1 * Math.sqrt(Math.abs(x));
        ret += (20.0 * Math.sin(6.0 * x * Math.PI) + 20.0 * Math.sin(2.0 * x * Math.PI)) * 2.0 / 3.0;
        ret += (20.0 * Math.sin(x * Math.PI) + 40.0 * Math.sin(x / 3.0 * Math.PI)) * 2.0 / 3.0;
        ret += (150.0 * Math.sin(x / 12.0 * Math.PI) + 300.0 * Math.sin(x / 30.0 * Math.PI)) * 2.0 / 3.0;
        return ret;
    }

    @NonNull
    private static OkHttpClient getHttpClient() {
        OkHttpClient client = httpClient;
        if (client != null) {
            return client;
        }
        synchronized (INIT_LOCK) {
            if (httpClient == null) {
                httpClient = new OkHttpClient.Builder()
                        .connectTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                        .readTimeout(READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                        .retryOnConnectionFailure(true)
                        .build();
            }
            return httpClient;
        }
    }

    @NonNull
    private static LruCache<String, Bitmap> getMemoryCache() {
        LruCache<String, Bitmap> cache = tileMemoryCache;
        if (cache != null) {
            return cache;
        }
        synchronized (INIT_LOCK) {
            if (tileMemoryCache == null) {
                tileMemoryCache = new LruCache<>(MEMORY_CACHE_MAX_TILES);
            }
            return tileMemoryCache;
        }
    }

    @NonNull
    private static ExecutorService getAsyncExecutor() {
        ExecutorService executor = asyncExecutor;
        if (executor != null) {
            return executor;
        }
        synchronized (INIT_LOCK) {
            if (asyncExecutor == null) {
                asyncExecutor = Executors.newFixedThreadPool(2, new DaemonThreadFactory("MapBackdropAsync"));
            }
            return asyncExecutor;
        }
    }

    @NonNull
    private static ExecutorService getTileFetchExecutor() {
        ExecutorService executor = tileFetchExecutor;
        if (executor != null) {
            return executor;
        }
        synchronized (INIT_LOCK) {
            if (tileFetchExecutor == null) {
                tileFetchExecutor = Executors.newFixedThreadPool(4, new DaemonThreadFactory("MapTileFetch"));
            }
            return tileFetchExecutor;
        }
    }

    private static void postToMain(@NonNull Runnable runnable) {
        Handler handler = mainHandler;
        if (handler == null) {
            synchronized (INIT_LOCK) {
                if (mainHandler == null) {
                    mainHandler = new Handler(Looper.getMainLooper());
                }
                handler = mainHandler;
            }
        }
        handler.post(runnable);
    }

    private static final class TileRange {
        final int minTileX;
        final int maxTileX;
        final int minTileY;
        final int maxTileY;

        TileRange(int minTileX, int maxTileX, int minTileY, int maxTileY) {
            this.minTileX = minTileX;
            this.maxTileX = maxTileX;
            this.minTileY = minTileY;
            this.maxTileY = maxTileY;
        }

        int tileCount() {
            return (maxTileX - minTileX + 1) * (maxTileY - minTileY + 1);
        }
    }

    private static final class TileRequest {
        final int unwrappedTx;
        final int wrappedTx;
        final int ty;

        TileRequest(int unwrappedTx, int wrappedTx, int ty) {
            this.unwrappedTx = unwrappedTx;
            this.wrappedTx = wrappedTx;
            this.ty = ty;
        }
    }

    private static final class TileLoadResult {
        final TileRequest request;
        final Bitmap bitmap;
        final boolean usedOsmFallback;

        TileLoadResult(TileRequest request, Bitmap bitmap, boolean usedOsmFallback) {
            this.request = request;
            this.bitmap = bitmap;
            this.usedOsmFallback = usedOsmFallback;
        }
    }

    private static final class DaemonThreadFactory implements ThreadFactory {
        private final String prefix;
        private final AtomicInteger counter = new AtomicInteger(1);

        DaemonThreadFactory(String prefix) {
            this.prefix = prefix;
        }

        @Override
        public Thread newThread(@NonNull Runnable r) {
            Thread thread = new Thread(r, prefix + "-" + counter.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        }
    }
}
