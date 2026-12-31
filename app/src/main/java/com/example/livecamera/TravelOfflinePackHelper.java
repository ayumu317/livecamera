package com.example.livecamera;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.FutureTarget;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline Field Kit manager per travel plan: stores atomic JSON snapshots under
 * {@code files/offline_packs/plan_<id>.json} and warms map tile + Glide image disk caches
 * with zero Room migrations and zero extra permissions.
 */
public final class TravelOfflinePackHelper {

    private static final String OFFLINE_PACKS_DIR = "offline_packs";
    private static final String MAP_TILES_CACHE_DIR = "map_tiles";
    private static final String PLAN_FILE_PREFIX = "plan_";
    private static final String PLAN_FILE_SUFFIX = ".json";

    private static final int PACK_SCHEMA_VERSION = 1;
    private static final int BACKDROP_WIDTH_PX = 960;
    private static final int BACKDROP_HEIGHT_PX = 540;
    private static final int MAX_TILES_PER_BACKDROP = 12;
    private static final int MIN_FETCH_ZOOM = 2;
    private static final long FALLBACK_TILE_BYTES = 32L * 1024L;
    private static final int MAX_WARM_IMAGES = 24;
    private static final long IMAGE_WARM_TIMEOUT_SECONDS = 5L;

    private static final String[] IMAGE_MAP_KEYS = new String[] {
            "image_url",
            "cover_url",
            "photo_url",
            "thumbnail_url",
            "reference_image_url",
            "poster_url",
            "image",
            "cover"
    };

    private static final Pattern IMAGE_URL_PATTERN = Pattern.compile(
            "https?://[^\\s\"'<>()]+\\.(?:jpg|jpeg|png|webp)(?:\\?[^\\s\"'<>()]*)?",
            Pattern.CASE_INSENSITIVE
    );

    private static final Gson GSON = new Gson();

    private TravelOfflinePackHelper() {
    }

    public static final class OfflinePackSummary {
        public final int planId;
        @NonNull
        public final String planName;
        public final int stopCount;
        public final int cachedMapTiles;
        public final int cachedImages;
        public final long savedAtMs;
        public final long estimatedBytes;

        public OfflinePackSummary(
                int planId,
                @Nullable String planName,
                int stopCount,
                int cachedMapTiles,
                int cachedImages,
                long savedAtMs,
                long estimatedBytes
        ) {
            this.planId = planId;
            this.planName = clean(planName);
            this.stopCount = Math.max(0, stopCount);
            this.cachedMapTiles = Math.max(0, cachedMapTiles);
            this.cachedImages = Math.max(0, cachedImages);
            this.savedAtMs = Math.max(0L, savedAtMs);
            this.estimatedBytes = Math.max(0L, estimatedBytes);
        }

        @NonNull
        public String formatStatusLabel() {
            return "已离线缓存 · " + stopCount + " 站点 · " + formatByteSize(estimatedBytes);
        }
    }

    public interface ProgressCallback {
        void onProgress(int percent, @NonNull String stepLabel);
    }

    @NonNull
    public static String serializePackJson(
            @NonNull TourTravelPlanOverviewResult overview,
            long savedAtMs,
            int cachedTiles,
            int cachedImages,
            long estimatedBytes
    ) {
        TourTravelPlanResult plan = overview.getPlan();
        int planId = plan != null ? plan.getId() : 0;
        String planName = plan != null ? clean(plan.getPlanName()) : "";
        int stopCount = countNonNullStops(overview.getAttractions());

        JsonObject root = new JsonObject();
        root.addProperty("schema_version", PACK_SCHEMA_VERSION);
        root.addProperty("plan_id", planId);
        root.addProperty("plan_name", planName);
        root.addProperty("stop_count", stopCount);
        root.addProperty("cached_map_tiles", Math.max(0, cachedTiles));
        root.addProperty("cached_images", Math.max(0, cachedImages));
        root.addProperty("saved_at_ms", Math.max(0L, savedAtMs));
        root.addProperty("estimated_bytes", Math.max(0L, estimatedBytes));
        root.add("overview", GSON.toJsonTree(overview));
        return GSON.toJson(root);
    }

    @Nullable
    public static OfflinePackSummary parsePackSummary(@Nullable String json) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (parsed == null || !parsed.isJsonObject()) {
                return null;
            }
            JsonObject root = parsed.getAsJsonObject();
            boolean hasPlanIdField = root.has("plan_id") && !root.get("plan_id").isJsonNull();
            boolean hasOverviewObj = root.has("overview") && root.get("overview").isJsonObject();
            if (!hasPlanIdField && !hasOverviewObj) {
                return null;
            }

            int planId = getIntOrDefault(root, "plan_id", 0);
            String planName = getStringOrDefault(root, "plan_name", "");
            int stopCount = getIntOrDefault(root, "stop_count", -1);

            if (hasOverviewObj) {
                JsonObject overviewObj = root.getAsJsonObject("overview");
                if (overviewObj.has("plan") && overviewObj.get("plan").isJsonObject()) {
                    JsonObject planObj = overviewObj.getAsJsonObject("plan");
                    if (planId <= 0) {
                        planId = getIntOrDefault(planObj, "id", 0);
                    }
                    if (planName.isEmpty()) {
                        planName = getStringOrDefault(planObj, "plan_name", "");
                    }
                }
                if (stopCount < 0 && overviewObj.has("attractions") && overviewObj.get("attractions").isJsonArray()) {
                    stopCount = overviewObj.getAsJsonArray("attractions").size();
                }
            }

            if (planId <= 0 && !hasOverviewObj) {
                return null;
            }

            int cachedTiles = getIntOrDefault(root, "cached_map_tiles", 0);
            int cachedImages = getIntOrDefault(root, "cached_images", 0);
            long savedAtMs = getLongOrDefault(root, "saved_at_ms", 0L);
            long estimatedBytes = getLongOrDefault(root, "estimated_bytes", 0L);

            return new OfflinePackSummary(
                    planId,
                    planName,
                    Math.max(0, stopCount),
                    cachedTiles,
                    cachedImages,
                    savedAtMs,
                    estimatedBytes
            );
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Nullable
    public static TourTravelPlanOverviewResult parseCachedOverview(@Nullable String json) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (parsed == null || !parsed.isJsonObject()) {
                return null;
            }
            JsonObject root = parsed.getAsJsonObject();
            if (!root.has("overview") || !root.get("overview").isJsonObject()) {
                return null;
            }
            return GSON.fromJson(root.getAsJsonObject("overview"), TourTravelPlanOverviewResult.class);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Nullable
    public static OfflinePackSummary readPackSummary(@NonNull Context context, int planId) {
        if (context == null || planId <= 0) {
            return null;
        }
        String json = readFileUtf8Quietly(getPackFile(context, planId));
        return parsePackSummary(json);
    }

    @Nullable
    public static TourTravelPlanOverviewResult loadCachedOverview(@NonNull Context context, int planId) {
        if (context == null || planId <= 0) {
            return null;
        }
        String json = readFileUtf8Quietly(getPackFile(context, planId));
        return parseCachedOverview(json);
    }

    @NonNull
    public static List<OfflinePackSummary> listAllCachedPacks(@NonNull Context context) {
        if (context == null) {
            return Collections.emptyList();
        }
        File dir = getPacksDirectory(context);
        if (!dir.exists() || !dir.isDirectory()) {
            return Collections.emptyList();
        }
        File[] files = dir.listFiles();
        if (files == null || files.length == 0) {
            return Collections.emptyList();
        }
        List<OfflinePackSummary> summaries = new ArrayList<>();
        for (File file : files) {
            if (file == null || !file.isFile()) {
                continue;
            }
            String fileName = file.getName();
            if (!fileName.startsWith(PLAN_FILE_PREFIX) || !fileName.endsWith(PLAN_FILE_SUFFIX)) {
                continue;
            }
            String json = readFileUtf8Quietly(file);
            OfflinePackSummary summary = parsePackSummary(json);
            if (summary != null) {
                summaries.add(summary);
            }
        }
        Collections.sort(summaries, (a, b) -> Long.compare(b.savedAtMs, a.savedAtMs));
        return summaries;
    }

    public static boolean deletePack(@NonNull Context context, int planId) {
        if (context == null || planId <= 0) {
            return false;
        }
        File packFile = getPackFile(context, planId);
        return packFile.exists() && packFile.delete();
    }

    @NonNull
    public static OfflinePackSummary buildAndCacheOfflinePack(
            @NonNull Context context,
            @NonNull TourTravelPlanOverviewResult overview,
            @Nullable ProgressCallback progressCallback
    ) throws IOException {
        if (context == null) {
            throw new IOException("Context 不能为空");
        }
        if (overview == null) {
            throw new IOException("行程数据为空，无法缓存离线包");
        }
        TourTravelPlanResult plan = overview.getPlan();
        int planId = plan != null ? plan.getId() : 0;
        if (planId <= 0) {
            throw new IOException("无效的行程 ID，无法缓存离线包");
        }
        String planName = plan != null ? clean(plan.getPlanName()) : "";
        Context appContext = context.getApplicationContext() != null
                ? context.getApplicationContext()
                : context;

        notifyProgress(progressCallback, 5, "正在准备离线行程数据…");

        // 1. Warm map tile disk cache via RouteTopologyHelper + RouteMapTileLoader (light + dark)
        List<RouteTopologyHelper.TopologyStop> topologyStops = buildTopologyStops(overview.getAttractions());
        RouteTopologyHelper.TopologyModel model = RouteTopologyHelper.buildModel(topologyStops);

        int cachedMapTiles = 0;
        long tileBytesEstimate = 0L;
        if (model.isGeographic) {
            RouteTopologyHelper.MapViewport viewport = RouteTopologyHelper.computeWebMercatorViewport(
                    model,
                    BACKDROP_WIDTH_PX,
                    BACKDROP_HEIGHT_PX
            );
            if (viewport != null) {
                File tileCacheDir = new File(appContext.getCacheDir(), MAP_TILES_CACHE_DIR);
                long beforeBytes = computeDirectoryBytes(tileCacheDir);
                int beforeCount = countDirectoryFiles(tileCacheDir);
                int expectedViewportTiles = estimateViewportTileCount(viewport, BACKDROP_WIDTH_PX, BACKDROP_HEIGHT_PX);

                notifyProgress(progressCallback, 25, "正在缓存日间离线地图瓦片…");
                if (warmMapBackdrop(appContext, viewport, false)) {
                    cachedMapTiles += expectedViewportTiles;
                }

                notifyProgress(progressCallback, 48, "正在缓存夜间离线地图瓦片…");
                if (warmMapBackdrop(appContext, viewport, true)) {
                    cachedMapTiles += expectedViewportTiles;
                }

                long afterBytes = computeDirectoryBytes(tileCacheDir);
                int afterCount = countDirectoryFiles(tileCacheDir);
                long deltaBytes = Math.max(0L, afterBytes - beforeBytes);
                int deltaCount = Math.max(0, afterCount - beforeCount);
                if (deltaCount > cachedMapTiles) {
                    cachedMapTiles = deltaCount;
                }
                if (deltaBytes > 0L) {
                    tileBytesEstimate = deltaBytes;
                } else if (cachedMapTiles > 0) {
                    tileBytesEstimate = cachedMapTiles * FALLBACK_TILE_BYTES;
                }
            }
        }

        // 2. Best-effort Glide disk cache warming for any referenced image URLs
        List<String> imageUrls = extractCandidateImageUrls(overview);
        int cachedImages = 0;
        long imageBytesEstimate = 0L;
        if (!imageUrls.isEmpty()) {
            int totalImages = imageUrls.size();
            for (int i = 0; i < totalImages; i++) {
                String url = imageUrls.get(i);
                int percent = 55 + Math.round(((i + 1) * 30f) / totalImages);
                notifyProgress(
                        progressCallback,
                        Math.min(85, percent),
                        "正在缓存参考图 (" + (i + 1) + "/" + totalImages + ")…"
                );
                long warmedBytes = warmSingleGlideImageBestEffort(appContext, url);
                if (warmedBytes >= 0L) {
                    cachedImages++;
                    imageBytesEstimate += warmedBytes;
                }
            }
        } else {
            notifyProgress(progressCallback, 80, "正在整理站点离线快照…");
        }

        // 3. Serialize and atomically persist JSON snapshot
        notifyProgress(progressCallback, 92, "正在保存离线行程包…");
        long savedAtMs = System.currentTimeMillis();
        long mediaBytes = tileBytesEstimate + imageBytesEstimate;

        String preliminaryJson = serializePackJson(
                overview,
                savedAtMs,
                cachedMapTiles,
                cachedImages,
                mediaBytes
        );
        long jsonBytes = preliminaryJson.getBytes(StandardCharsets.UTF_8).length;
        long totalEstimatedBytes = jsonBytes + mediaBytes;

        String finalJson = serializePackJson(
                overview,
                savedAtMs,
                cachedMapTiles,
                cachedImages,
                totalEstimatedBytes
        );
        byte[] finalBytes = finalJson.getBytes(StandardCharsets.UTF_8);
        if (finalBytes.length != jsonBytes) {
            totalEstimatedBytes = finalBytes.length + mediaBytes;
        }

        File targetFile = getPackFile(appContext, planId);
        writeFileAtomically(targetFile, finalBytes);

        notifyProgress(progressCallback, 100, "离线行程包缓存完成");
        return new OfflinePackSummary(
                planId,
                planName,
                countNonNullStops(overview.getAttractions()),
                cachedMapTiles,
                cachedImages,
                savedAtMs,
                totalEstimatedBytes
        );
    }

    private static boolean warmMapBackdrop(
            @NonNull Context appContext,
            @NonNull RouteTopologyHelper.MapViewport viewport,
            boolean isDarkTheme
    ) {
        try {
            RouteMapTileLoader.MapBackdropResult result = RouteMapTileLoader.loadBackdropBitmapSync(
                    appContext,
                    viewport,
                    BACKDROP_WIDTH_PX,
                    BACKDROP_HEIGHT_PX,
                    isDarkTheme
            );
            if (result != null) {
                if (result.bitmap != null && !result.bitmap.isRecycled()) {
                    result.bitmap.recycle();
                }
                return true;
            }
        } catch (Throwable ignored) {
            // Offline or tile server failure should not abort offline pack creation
        }
        return false;
    }

    /**
     * Best-effort Glide disk cache warm for a single URL.
     * Returns file byte length (>= 0) on success, or -1 on failure.
     */
    private static long warmSingleGlideImageBestEffort(
            @NonNull Context appContext,
            @NonNull String url
    ) {
        FutureTarget<File> futureTarget = null;
        try {
            futureTarget = Glide.with(appContext)
                    .downloadOnly()
                    .load(url)
                    .submit();
            File cachedFile = futureTarget.get(IMAGE_WARM_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (cachedFile != null && cachedFile.exists() && cachedFile.isFile()) {
                return Math.max(0L, cachedFile.length());
            }
            return -1L;
        } catch (Throwable ignored) {
            return -1L;
        } finally {
            if (futureTarget != null) {
                try {
                    Glide.with(appContext).clear(futureTarget);
                } catch (Throwable ignored) {
                    // Best-effort cleanup
                }
            }
        }
    }

    @NonNull
    private static List<RouteTopologyHelper.TopologyStop> buildTopologyStops(
            @Nullable List<TourTravelAttractionResult> attractions
    ) {
        List<RouteTopologyHelper.TopologyStop> stops = new ArrayList<>();
        if (attractions == null || attractions.isEmpty()) {
            return stops;
        }
        for (TourTravelAttractionResult attraction : attractions) {
            if (attraction == null) {
                continue;
            }
            boolean hasCoords = TravelDepartureHelper.hasValidCoordinates(attraction);
            double lat = hasCoords ? attraction.getLatitude() : 0.0;
            double lng = hasCoords ? attraction.getLongitude() : 0.0;
            String label = clean(attraction.getAttractionName());
            if (label.isEmpty()) {
                label = "未命名站点";
            }
            String sublabel = !clean(attraction.getAddress()).isEmpty()
                    ? clean(attraction.getAddress())
                    : clean(attraction.getDescription());
            stops.add(new RouteTopologyHelper.TopologyStop(
                    TravelDepartureHelper.buildStopKey(attraction),
                    label,
                    sublabel,
                    lat,
                    lng,
                    hasCoords,
                    false,
                    0L
            ));
        }
        return stops;
    }

    @NonNull
    private static List<String> extractCandidateImageUrls(
            @NonNull TourTravelPlanOverviewResult overview
    ) {
        Set<String> urls = new LinkedHashSet<>();

        List<TourTravelAttractionResult> attractions = overview.getAttractions();
        if (attractions != null) {
            for (TourTravelAttractionResult stop : attractions) {
                if (stop == null) {
                    continue;
                }
                collectImageUrlsFromText(stop.getDescription(), urls);
                if (urls.size() >= MAX_WARM_IMAGES) {
                    break;
                }
            }
        }

        if (urls.size() < MAX_WARM_IMAGES) {
            collectImageUrlsFromMaps(overview.getHotels(), urls);
        }
        if (urls.size() < MAX_WARM_IMAGES) {
            collectImageUrlsFromMaps(overview.getRoutes(), urls);
        }

        return new ArrayList<>(urls);
    }

    private static void collectImageUrlsFromText(@Nullable String text, @NonNull Set<String> out) {
        String cleaned = clean(text);
        if (cleaned.isEmpty() || out.size() >= MAX_WARM_IMAGES) {
            return;
        }
        Matcher matcher = IMAGE_URL_PATTERN.matcher(cleaned);
        while (matcher.find() && out.size() < MAX_WARM_IMAGES) {
            String candidate = clean(matcher.group());
            if (isHttpUrl(candidate)) {
                out.add(candidate);
            }
        }
    }

    private static void collectImageUrlsFromMaps(
            @Nullable List<Map<String, Object>> items,
            @NonNull Set<String> out
    ) {
        if (items == null || items.isEmpty() || out.size() >= MAX_WARM_IMAGES) {
            return;
        }
        for (Map<String, Object> item : items) {
            if (item == null || out.size() >= MAX_WARM_IMAGES) {
                continue;
            }
            for (String key : IMAGE_MAP_KEYS) {
                if (out.size() >= MAX_WARM_IMAGES) {
                    break;
                }
                Object value = item.get(key);
                if (value instanceof String) {
                    String candidate = clean((String) value);
                    if (isHttpUrl(candidate)) {
                        out.add(candidate);
                    }
                }
            }
        }
    }

    private static boolean isHttpUrl(@Nullable String candidate) {
        if (candidate == null) {
            return false;
        }
        String lower = candidate.toLowerCase(Locale.US);
        return lower.startsWith("https://") || lower.startsWith("http://");
    }

    private static int estimateViewportTileCount(
            @NonNull RouteTopologyHelper.MapViewport viewport,
            int widthPx,
            int heightPx
    ) {
        double worldSizePx = 256.0 * Math.pow(2.0, viewport.zoom);
        if (!Double.isFinite(worldSizePx) || worldSizePx <= 0.0) {
            return 1;
        }
        double worldLeft = viewport.centerWorldX - (widthPx * 0.5) / worldSizePx;
        double worldRight = viewport.centerWorldX + (widthPx * 0.5) / worldSizePx;
        double worldTop = viewport.centerWorldY - (heightPx * 0.5) / worldSizePx;
        double worldBottom = viewport.centerWorldY + (heightPx * 0.5) / worldSizePx;

        int fetchZoom = viewport.zoom;
        int tileCount = computeTileCountForZoom(worldLeft, worldRight, worldTop, worldBottom, fetchZoom);
        while (fetchZoom > MIN_FETCH_ZOOM && tileCount > MAX_TILES_PER_BACKDROP) {
            fetchZoom--;
            tileCount = computeTileCountForZoom(worldLeft, worldRight, worldTop, worldBottom, fetchZoom);
        }
        return Math.max(1, Math.min(MAX_TILES_PER_BACKDROP, tileCount));
    }

    private static int computeTileCountForZoom(
            double worldLeft,
            double worldRight,
            double worldTop,
            double worldBottom,
            int zoom
    ) {
        int n = 1 << zoom;
        int minTileX = (int) Math.floor(worldLeft * n);
        int maxTileX = Math.max(minTileX, (int) Math.floor(worldRight * n - 1e-9));
        int minTileY = Math.max(0, (int) Math.floor(worldTop * n));
        int maxTileY = Math.max(minTileY, Math.min(n - 1, (int) Math.floor(worldBottom * n - 1e-9)));
        return (maxTileX - minTileX + 1) * (maxTileY - minTileY + 1);
    }

    @NonNull
    private static File getPacksDirectory(@NonNull Context context) {
        Context appContext = context.getApplicationContext() != null
                ? context.getApplicationContext()
                : context;
        return new File(appContext.getFilesDir(), OFFLINE_PACKS_DIR);
    }

    @NonNull
    private static File getPackFile(@NonNull Context context, int planId) {
        return new File(getPacksDirectory(context), PLAN_FILE_PREFIX + planId + PLAN_FILE_SUFFIX);
    }

    private static void writeFileAtomically(
            @NonNull File targetFile,
            @NonNull byte[] content
    ) throws IOException {
        File parent = targetFile.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("无法创建离线缓存目录: " + parent.getAbsolutePath());
        }
        File tempFile = new File(parent, targetFile.getName() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tempFile)) {
            fos.write(content);
            fos.flush();
            try {
                fos.getFD().sync();
            } catch (IOException ignored) {
                // Best-effort sync
            }
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            tempFile.delete();
            throw e;
        }

        if (tempFile.renameTo(targetFile)) {
            return;
        }
        if (targetFile.exists() && !targetFile.delete()) {
            //noinspection ResultOfMethodCallIgnored
            tempFile.delete();
            throw new IOException("无法替换旧离线缓存文件: " + targetFile.getName());
        }
        if (!tempFile.renameTo(targetFile)) {
            //noinspection ResultOfMethodCallIgnored
            tempFile.delete();
            throw new IOException("原子保存离线缓存文件失败: " + targetFile.getName());
        }
    }

    @Nullable
    private static String readFileUtf8Quietly(@NonNull File file) {
        if (!file.exists() || !file.isFile()) {
            return null;
        }
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.min(file.length(), 65536L))) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = fis.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static long computeDirectoryBytes(@NonNull File dir) {
        if (!dir.exists() || !dir.isDirectory()) {
            return 0L;
        }
        File[] files = dir.listFiles();
        if (files == null) {
            return 0L;
        }
        long sum = 0L;
        for (File file : files) {
            if (file != null && file.isFile()) {
                sum += Math.max(0L, file.length());
            }
        }
        return sum;
    }

    private static int countDirectoryFiles(@NonNull File dir) {
        if (!dir.exists() || !dir.isDirectory()) {
            return 0;
        }
        File[] files = dir.listFiles();
        if (files == null) {
            return 0;
        }
        int count = 0;
        for (File file : files) {
            if (file != null && file.isFile()) {
                count++;
            }
        }
        return count;
    }

    private static int countNonNullStops(@Nullable List<TourTravelAttractionResult> attractions) {
        if (attractions == null || attractions.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (TourTravelAttractionResult item : attractions) {
            if (item != null) {
                count++;
            }
        }
        return count;
    }

    private static void notifyProgress(
            @Nullable ProgressCallback callback,
            int percent,
            @NonNull String stepLabel
    ) {
        if (callback == null) {
            return;
        }
        int clamped = Math.max(0, Math.min(100, percent));
        callback.onProgress(clamped, stepLabel);
    }

    @NonNull
    static String formatByteSize(long bytes) {
        long safeBytes = Math.max(0L, bytes);
        if (safeBytes >= 1024L * 1024L) {
            return String.format(Locale.US, "%.1f MB", safeBytes / (1024.0 * 1024.0));
        }
        if (safeBytes >= 1024L) {
            return String.format(Locale.US, "%.1f KB", safeBytes / 1024.0);
        }
        if (safeBytes == 0L) {
            return "0 KB";
        }
        return safeBytes + " B";
    }

    private static int getIntOrDefault(@NonNull JsonObject obj, @NonNull String key, int defaultValue) {
        try {
            if (obj.has(key) && !obj.get(key).isJsonNull()) {
                return obj.get(key).getAsInt();
            }
        } catch (Throwable ignored) {
            // Fall through to default
        }
        return defaultValue;
    }

    private static long getLongOrDefault(@NonNull JsonObject obj, @NonNull String key, long defaultValue) {
        try {
            if (obj.has(key) && !obj.get(key).isJsonNull()) {
                return obj.get(key).getAsLong();
            }
        } catch (Throwable ignored) {
            // Fall through to default
        }
        return defaultValue;
    }

    @NonNull
    private static String getStringOrDefault(
            @NonNull JsonObject obj,
            @NonNull String key,
            @NonNull String defaultValue
    ) {
        try {
            if (obj.has(key) && !obj.get(key).isJsonNull()) {
                return clean(obj.get(key).getAsString());
            }
        } catch (Throwable ignored) {
            // Fall through to default
        }
        return defaultValue;
    }

    @NonNull
    private static String clean(@Nullable String value) {
        return value == null ? "" : value.trim();
    }
}
