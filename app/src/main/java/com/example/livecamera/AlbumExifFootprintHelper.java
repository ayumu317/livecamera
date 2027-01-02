package com.example.livecamera;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

/**
 * Stage 6B zero-upload local photo album GPS EXIF footprint scanner and spatial/date clusterer.
 * Reuses {@link PhotoExifMetadataHelper} strictly on-device without uploading photos or making
 * network requests during scanning, and feeds discovered clusters into {@link RouteTopologyHelper},
 * {@link BatchIdentifyQueueHelper}, and local {@link PilgrimRecord} quick imports.
 */
public final class AlbumExifFootprintHelper {

    private static final String TAG = "AlbumExifFootprint";

    public static final double DEFAULT_CLUSTER_RADIUS_METERS = 5_000.0;
    public static final int DEFAULT_MAX_SCAN_ITEMS = 120;
    public static final int MAX_CLUSTER_IMPORT_PHOTOS = 6;
    private static final long MAX_IMPORT_PHOTO_BYTES = 24L * 1024L * 1024L;
    private static final String PRIVATE_DIARY_DIR_NAME = "livecamera_diary";

    public interface ScanProgressListener {
        void onProgress(int scannedCount, int totalTarget, int geotaggedCount);
    }

    public static final class ScannedPhoto {
        @NonNull
        public final String uriString;
        @NonNull
        public final String displayName;
        public final long dateTakenMs;
        @NonNull
        public final String dateDayKey;
        public final double latitude;
        public final double longitude;
        @NonNull
        public final String bucketName;

        public ScannedPhoto(
                @Nullable String uriString,
                @Nullable String displayName,
                long dateTakenMs,
                @Nullable String dateDayKey,
                double latitude,
                double longitude,
                @Nullable String bucketName
        ) {
            this.uriString = clean(uriString);
            this.displayName = clean(displayName);
            this.dateTakenMs = Math.max(0L, dateTakenMs);
            String normalizedDay = clean(dateDayKey);
            if (normalizedDay.isEmpty() && this.dateTakenMs > 0L) {
                normalizedDay = formatDayKey(this.dateTakenMs);
            }
            this.dateDayKey = normalizedDay;
            this.latitude = latitude;
            this.longitude = longitude;
            this.bucketName = clean(bucketName);
        }

        public boolean hasValidCoordinate() {
            return PhotoExifMetadataHelper.isValidCoordinate(latitude, longitude);
        }
    }

    public static final class FootprintCluster {
        @NonNull
        public final String clusterId;
        @NonNull
        public final String regionLabel;
        @NonNull
        public final String dateSpanLabel;
        public final double centroidLat;
        public final double centroidLng;
        public final long earliestTimestampMs;
        public final long latestTimestampMs;
        public final double spanKm;
        @NonNull
        public final List<ScannedPhoto> photos;

        public FootprintCluster(
                @NonNull String clusterId,
                @NonNull String regionLabel,
                @NonNull String dateSpanLabel,
                double centroidLat,
                double centroidLng,
                long earliestTimestampMs,
                long latestTimestampMs,
                double spanKm,
                @NonNull List<ScannedPhoto> photos
        ) {
            this.clusterId = clean(clusterId);
            this.regionLabel = clean(regionLabel);
            this.dateSpanLabel = clean(dateSpanLabel);
            this.centroidLat = centroidLat;
            this.centroidLng = centroidLng;
            this.earliestTimestampMs = Math.max(0L, earliestTimestampMs);
            this.latestTimestampMs = Math.max(0L, latestTimestampMs);
            this.spanKm = Math.max(0.0, spanKm);
            this.photos = Collections.unmodifiableList(new ArrayList<>(photos));
        }

        public int getPhotoCount() {
            return photos.size();
        }
    }

    public static final class ScanSummary {
        public final int scannedCount;
        public final int geotaggedCount;
        @NonNull
        public final List<FootprintCluster> clusters;
        public final boolean fromManualSelection;

        public ScanSummary(
                int scannedCount,
                int geotaggedCount,
                @Nullable List<FootprintCluster> clusters,
                boolean fromManualSelection
        ) {
            this.scannedCount = Math.max(0, scannedCount);
            this.geotaggedCount = Math.max(0, geotaggedCount);
            this.clusters = clusters == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(clusters));
            this.fromManualSelection = fromManualSelection;
        }

        public boolean hasClusters() {
            return !clusters.isEmpty();
        }
    }

    private static final class RegionBox {
        final String label;
        final double minLat;
        final double maxLat;
        final double minLng;
        final double maxLng;

        RegionBox(String label, double minLat, double maxLat, double minLng, double maxLng) {
            this.label = label;
            this.minLat = minLat;
            this.maxLat = maxLat;
            this.minLng = minLng;
            this.maxLng = maxLng;
        }

        boolean contains(double lat, double lng) {
            return lat >= minLat && lat <= maxLat && lng >= minLng && lng <= maxLng;
        }
    }

    // Compact offline gazetteer (fine-grained pilgrimage districts listed before wider metro boxes).
    private static final RegionBox[] OFFLINE_REGIONS = new RegionBox[] {
            new RegionBox("东京 · 台场 / 有明", 35.615, 35.645, 139.765, 139.812),
            new RegionBox("东京 · 秋叶原 / 神田", 35.688, 35.710, 139.760, 139.784),
            new RegionBox("东京 · 新宿 / 代代木", 35.675, 35.706, 139.685, 139.722),
            new RegionBox("东京 · 涩谷 / 原宿", 35.650, 35.676, 139.688, 139.718),
            new RegionBox("东京 · 下北泽", 35.652, 35.670, 139.655, 139.680),
            new RegionBox("东京 · 上野 / 浅草", 35.704, 35.726, 139.765, 139.808),
            new RegionBox("东京 · 吉祥寺 / 三鹰", 35.688, 35.716, 139.555, 139.596),
            new RegionBox("东京 · 都心巡礼区", 35.580, 35.770, 139.550, 139.880),
            new RegionBox("神奈川 · 镰仓 / 江之岛", 35.290, 35.345, 139.470, 139.575),
            new RegionBox("神奈川 · 横滨", 35.380, 35.520, 139.580, 139.700),
            new RegionBox("静冈 · 沼津 / 内浦", 35.000, 35.150, 138.820, 138.940),
            new RegionBox("神奈川 · 箱根", 35.180, 35.280, 138.970, 139.130),
            new RegionBox("京都 · 宇治", 34.865, 34.925, 135.775, 135.840),
            new RegionBox("京都 · 市区", 34.930, 35.090, 135.660, 135.830),
            new RegionBox("大阪 · 市区", 34.600, 34.760, 135.420, 135.580),
            new RegionBox("奈良 · 公园周边", 34.650, 34.715, 135.800, 135.865),
            new RegionBox("岐阜 · 飞驒高山", 36.100, 36.260, 137.160, 137.320),
            new RegionBox("爱知 · 名古屋", 35.100, 35.240, 136.840, 137.020),
            new RegionBox("北海道 · 札幌", 42.980, 43.140, 141.260, 141.450),
            new RegionBox("福冈 · 博多 / 天神", 33.540, 33.640, 130.340, 130.460),
            new RegionBox("上海", 30.920, 31.420, 121.180, 121.820),
            new RegionBox("北京", 39.720, 40.160, 116.120, 116.680),
            new RegionBox("浙江 · 杭州", 30.120, 30.420, 119.980, 120.420),
            new RegionBox("江苏 · 苏州", 31.200, 31.420, 120.480, 120.800),
            new RegionBox("江苏 · 南京", 31.920, 32.180, 118.650, 118.960),
            new RegionBox("广东 · 广州", 22.980, 23.320, 113.120, 113.520),
            new RegionBox("广东 · 深圳", 22.460, 22.740, 113.820, 114.320),
            new RegionBox("广东 · 潮州", 23.580, 23.750, 116.560, 116.720),
            new RegionBox("四川 · 成都", 30.520, 30.800, 103.900, 104.240),
            new RegionBox("重庆", 29.440, 29.700, 106.400, 106.720),
            new RegionBox("陕西 · 西安", 34.160, 34.380, 108.820, 109.100),
            new RegionBox("福建 · 厦门", 24.400, 24.620, 118.020, 118.240),
            new RegionBox("山东 · 青岛", 36.020, 36.220, 120.260, 120.520),
            new RegionBox("香港", 22.180, 22.520, 113.860, 114.360),
            new RegionBox("台北", 24.960, 25.160, 121.440, 121.660)
    };

    private static final class MutableCluster {
        final List<ScannedPhoto> photos = new ArrayList<>();
        double sumLat = 0.0;
        double sumLng = 0.0;
        long earliestMs = Long.MAX_VALUE;
        long latestMs = 0L;

        void add(@NonNull ScannedPhoto photo) {
            photos.add(photo);
            sumLat += photo.latitude;
            sumLng += photo.longitude;
            if (photo.dateTakenMs > 0L) {
                if (photo.dateTakenMs < earliestMs) {
                    earliestMs = photo.dateTakenMs;
                }
                if (photo.dateTakenMs > latestMs) {
                    latestMs = photo.dateTakenMs;
                }
            }
        }

        double centroidLat() {
            return photos.isEmpty() ? 0.0 : sumLat / photos.size();
        }

        double centroidLng() {
            return photos.isEmpty() ? 0.0 : sumLng / photos.size();
        }
    }

    private AlbumExifFootprintHelper() {
    }

    /**
     * Resolves an offline human-friendly region label from GPS coordinates using zero network calls.
     */
    @NonNull
    public static String formatOfflineRegionLabel(double lat, double lng) {
        if (!PhotoExifMetadataHelper.isValidCoordinate(lat, lng)) {
            return "未知坐标区域";
        }
        for (RegionBox box : OFFLINE_REGIONS) {
            if (box.contains(lat, lng)) {
                return box.label;
            }
        }
        String ns = lat >= 0.0 ? "北纬" : "南纬";
        String ew = lng >= 0.0 ? "东经" : "西经";
        return String.format(
                Locale.US,
                "%s %.2f° · %s %.2f°",
                ns,
                Math.abs(lat),
                ew,
                Math.abs(lng)
        );
    }

    /**
     * Pure-Java spatial clustering of locally scanned geotagged photos.
     * Groups photos whose distance to a cluster centroid is within {@code radiusMeters}
     * (default {@link #DEFAULT_CLUSTER_RADIUS_METERS}) and sorts clusters newest-first.
     */
    @NonNull
    public static List<FootprintCluster> clusterPhotos(
            @Nullable List<ScannedPhoto> rawPhotos,
            double radiusMeters
    ) {
        if (rawPhotos == null || rawPhotos.isEmpty()) {
            return Collections.emptyList();
        }
        double effectiveRadius = (Double.isFinite(radiusMeters) && radiusMeters > 50.0)
                ? radiusMeters
                : DEFAULT_CLUSTER_RADIUS_METERS;

        List<ScannedPhoto> validPhotos = new ArrayList<>();
        Set<String> seenUris = new HashSet<>();
        for (ScannedPhoto photo : rawPhotos) {
            if (photo == null || !photo.hasValidCoordinate()) {
                continue;
            }
            if (!photo.uriString.isEmpty() && !seenUris.add(photo.uriString)) {
                continue;
            }
            validPhotos.add(photo);
        }
        if (validPhotos.isEmpty()) {
            return Collections.emptyList();
        }

        // Process newest-first so centroids anchor cleanly around recent trips.
        Collections.sort(validPhotos, new Comparator<ScannedPhoto>() {
            @Override
            public int compare(ScannedPhoto a, ScannedPhoto b) {
                int timeCmp = Long.compare(b.dateTakenMs, a.dateTakenMs);
                if (timeCmp != 0) {
                    return timeCmp;
                }
                return a.uriString.compareTo(b.uriString);
            }
        });

        List<MutableCluster> buckets = new ArrayList<>();
        for (ScannedPhoto photo : validPhotos) {
            MutableCluster bestMatch = null;
            double bestDistance = Double.POSITIVE_INFINITY;
            for (MutableCluster candidate : buckets) {
                double dist = PhotoExifMetadataHelper.haversineMeters(
                        photo.latitude,
                        photo.longitude,
                        candidate.centroidLat(),
                        candidate.centroidLng()
                );
                if (dist <= effectiveRadius && dist < bestDistance) {
                    bestDistance = dist;
                    bestMatch = candidate;
                }
            }
            if (bestMatch == null) {
                MutableCluster created = new MutableCluster();
                created.add(photo);
                buckets.add(created);
            } else {
                bestMatch.add(photo);
            }
        }

        List<FootprintCluster> result = new ArrayList<>(buckets.size());
        for (int i = 0; i < buckets.size(); i++) {
            MutableCluster bucket = buckets.get(i);
            double cLat = bucket.centroidLat();
            double cLng = bucket.centroidLng();
            String regionLabel = formatOfflineRegionLabel(cLat, cLng);
            long earliest = bucket.earliestMs == Long.MAX_VALUE ? 0L : bucket.earliestMs;
            long latest = bucket.latestMs;
            String dateSpan = formatDateSpanLabel(bucket.photos, earliest, latest);
            double maxDistMeters = 0.0;
            for (ScannedPhoto p : bucket.photos) {
                double d = PhotoExifMetadataHelper.haversineMeters(cLat, cLng, p.latitude, p.longitude);
                if (Double.isFinite(d) && d > maxDistMeters) {
                    maxDistMeters = d;
                }
            }
            String clusterId = "cluster_" + (i + 1) + "_" + Math.round(cLat * 100.0) + "_" + Math.round(cLng * 100.0);
            result.add(new FootprintCluster(
                    clusterId,
                    regionLabel,
                    dateSpan,
                    cLat,
                    cLng,
                    earliest,
                    latest,
                    maxDistMeters / 1000.0,
                    bucket.photos
            ));
        }

        Collections.sort(result, new Comparator<FootprintCluster>() {
            @Override
            public int compare(FootprintCluster a, FootprintCluster b) {
                int timeCmp = Long.compare(b.latestTimestampMs, a.latestTimestampMs);
                if (timeCmp != 0) {
                    return timeCmp;
                }
                return Integer.compare(b.getPhotoCount(), a.getPhotoCount());
            }
        });
        return Collections.unmodifiableList(result);
    }

    /**
     * Converts discovered footprint clusters into a {@link RouteTopologyHelper.TopologyModel}
     * so {@link RouteTopologyCanvasView} can plot them on real map tiles immediately.
     */
    @NonNull
    public static RouteTopologyHelper.TopologyModel buildClusterTopologyModel(
            @Nullable List<FootprintCluster> clusters
    ) {
        if (clusters == null || clusters.isEmpty()) {
            return RouteTopologyHelper.buildModel(Collections.emptyList());
        }
        List<RouteTopologyHelper.TopologyStop> stops = new ArrayList<>(clusters.size());
        int limit = Math.min(clusters.size(), RouteTopologyHelper.MAX_DISPLAY_NODES);
        for (int i = 0; i < limit; i++) {
            FootprintCluster cluster = clusters.get(i);
            if (cluster == null) {
                continue;
            }
            String sub = cluster.getPhotoCount() + " 张"
                    + (cluster.dateSpanLabel.isEmpty() ? "" : (" · " + cluster.dateSpanLabel));
            stops.add(new RouteTopologyHelper.TopologyStop(
                    cluster.clusterId,
                    cluster.regionLabel,
                    sub,
                    cluster.centroidLat,
                    cluster.centroidLng,
                    true,
                    true,
                    cluster.latestTimestampMs
            ));
        }
        return RouteTopologyHelper.buildModel(stops);
    }

    /**
     * Extracts up to {@code maxCount} unique photo URI strings from a cluster for batch identification.
     */
    @NonNull
    public static List<String> collectBatchUriKeys(@Nullable FootprintCluster cluster, int maxCount) {
        if (cluster == null || cluster.photos.isEmpty() || maxCount <= 0) {
            return Collections.emptyList();
        }
        int cap = Math.min(maxCount, BatchIdentifyQueueHelper.MAX_BATCH_SIZE);
        List<String> keys = new ArrayList<>(cap);
        Set<String> seen = new HashSet<>();
        for (ScannedPhoto photo : cluster.photos) {
            if (keys.size() >= cap) {
                break;
            }
            if (photo != null && !photo.uriString.isEmpty() && seen.add(photo.uriString)) {
                keys.add(photo.uriString);
            }
        }
        return keys;
    }

    @NonNull
    public static List<Uri> collectBatchUris(@Nullable FootprintCluster cluster, int maxCount) {
        List<String> keys = collectBatchUriKeys(cluster, maxCount);
        List<Uri> uris = new ArrayList<>(keys.size());
        for (String key : keys) {
            try {
                Uri parsed = Uri.parse(key);
                if (parsed != null) {
                    uris.add(parsed);
                }
            } catch (RuntimeException ignored) {
                // Skip malformed URI
            }
        }
        return uris;
    }

    /**
     * Builds a Room-compatible {@link PilgrimRecord} for quick local diary import (zero schema change).
     */
    @NonNull
    public static PilgrimRecord buildQuickDiaryRecord(
            @NonNull FootprintCluster cluster,
            @NonNull ScannedPhoto photo,
            @NonNull String savedLocalUri
    ) {
        PilgrimRecord record = new PilgrimRecord();
        String region = cluster.regionLabel.isEmpty()
                ? formatOfflineRegionLabel(photo.latitude, photo.longitude)
                : cluster.regionLabel;
        record.animeName = region;
        record.locationName = region;
        String coordsLine = PhotoExifMetadataHelper.formatCoordinateSubtitle(
                photo.latitude,
                photo.longitude,
                photo.dateDayKey
        );
        StringBuilder desc = new StringBuilder("由本地相册 EXIF 足迹导入（零上传）");
        if (!coordsLine.isEmpty()) {
            desc.append("\n坐标与拍摄时间：").append(coordsLine);
        }
        if (!photo.displayName.isEmpty()) {
            desc.append("\n原图文件：").append(photo.displayName);
        }
        record.description = desc.toString();
        record.localImageUri = savedLocalUri;
        record.referenceImageUrl = "";
        record.timestamp = photo.dateTakenMs > 0L ? photo.dateTakenMs : System.currentTimeMillis();
        return record;
    }

    /**
     * Foreground-only zero-upload scan of the user's recent MediaStore photos.
     * Requires existing gallery permission ({@link RecentScreenshotDetector#hasReadMediaPermission}).
     */
    @NonNull
    public static ScanSummary scanRecentMediaStorePhotos(
            @Nullable Context context,
            int maxScanCount,
            @Nullable ScanProgressListener progressListener
    ) {
        if (context == null || !RecentScreenshotDetector.hasReadMediaPermission(context)) {
            return new ScanSummary(0, 0, Collections.emptyList(), false);
        }
        ContentResolver resolver = context.getContentResolver();
        if (resolver == null) {
            return new ScanSummary(0, 0, Collections.emptyList(), false);
        }

        int cap = Math.max(10, Math.min(maxScanCount > 0 ? maxScanCount : DEFAULT_MAX_SCAN_ITEMS, 240));
        String[] projection = new String[] {
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_TAKEN,
                MediaStore.Images.Media.DATE_MODIFIED,
                MediaStore.Images.Media.BUCKET_DISPLAY_NAME
        };
        String sortOrder = MediaStore.Images.Media.DATE_TAKEN + " DESC, "
                + MediaStore.Images.Media.DATE_MODIFIED + " DESC";

        List<ScannedPhoto> geotagged = new ArrayList<>();
        int scanned = 0;

        try (Cursor cursor = resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
        )) {
            if (cursor == null) {
                return new ScanSummary(0, 0, Collections.emptyList(), false);
            }
            int totalTarget = Math.min(cursor.getCount(), cap);
            int idIdx = cursor.getColumnIndex(MediaStore.Images.Media._ID);
            int nameIdx = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME);
            int takenIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN);
            int modIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED);
            int bucketIdx = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME);

            while (cursor.moveToNext() && scanned < cap) {
                if (Thread.currentThread().isInterrupted()) {
                    break;
                }
                scanned++;
                long mediaId = idIdx >= 0 ? cursor.getLong(idIdx) : -1L;
                if (mediaId <= 0L) {
                    continue;
                }
                Uri contentUri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        mediaId
                );
                PhotoExifMetadataHelper.ExifPhotoInfo exif =
                        PhotoExifMetadataHelper.extractFromUri(context, contentUri);
                if (exif.isValid()) {
                    String displayName = nameIdx >= 0 ? clean(cursor.getString(nameIdx)) : "";
                    String bucketName = bucketIdx >= 0 ? clean(cursor.getString(bucketIdx)) : "";
                    long dateTaken = resolveTimestampMs(
                            takenIdx >= 0 && !cursor.isNull(takenIdx) ? cursor.getLong(takenIdx) : 0L,
                            modIdx >= 0 && !cursor.isNull(modIdx) ? cursor.getLong(modIdx) : 0L
                    );
                    String dayKey = extractDayKeyFromExifOrMillis(exif.capturedTimeDisplay, dateTaken);
                    geotagged.add(new ScannedPhoto(
                            contentUri.toString(),
                            displayName,
                            dateTaken,
                            dayKey,
                            exif.latitude,
                            exif.longitude,
                            bucketName
                    ));
                }
                if (progressListener != null && (scanned % 8 == 0 || scanned == totalTarget)) {
                    progressListener.onProgress(scanned, totalTarget, geotagged.size());
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "Unable to scan MediaStore EXIF metadata", t);
        }

        List<FootprintCluster> clusters = clusterPhotos(geotagged, DEFAULT_CLUSTER_RADIUS_METERS);
        return new ScanSummary(scanned, geotagged.size(), clusters, false);
    }

    /**
     * Foreground-only zero-upload scan of explicitly selected URIs (manual picker fallback).
     */
    @NonNull
    public static ScanSummary scanExplicitUris(
            @Nullable Context context,
            @Nullable List<Uri> uris,
            @Nullable ScanProgressListener progressListener
    ) {
        if (context == null || uris == null || uris.isEmpty()) {
            return new ScanSummary(0, 0, Collections.emptyList(), true);
        }
        ContentResolver resolver = context.getContentResolver();
        List<ScannedPhoto> geotagged = new ArrayList<>();
        int total = Math.min(uris.size(), DEFAULT_MAX_SCAN_ITEMS);
        int scanned = 0;

        for (int i = 0; i < total; i++) {
            if (Thread.currentThread().isInterrupted()) {
                break;
            }
            Uri uri = uris.get(i);
            if (uri == null) {
                continue;
            }
            scanned++;
            PhotoExifMetadataHelper.ExifPhotoInfo exif =
                    PhotoExifMetadataHelper.extractFromUri(context, uri);
            if (exif.isValid()) {
                String displayName = queryDisplayName(resolver, uri);
                long ts = parseTimestampFromExifDisplay(exif.capturedTimeDisplay);
                if (ts <= 0L) {
                    ts = System.currentTimeMillis();
                }
                String dayKey = extractDayKeyFromExifOrMillis(exif.capturedTimeDisplay, ts);
                geotagged.add(new ScannedPhoto(
                        uri.toString(),
                        displayName,
                        ts,
                        dayKey,
                        exif.latitude,
                        exif.longitude,
                        ""
                ));
            }
            if (progressListener != null) {
                progressListener.onProgress(scanned, total, geotagged.size());
            }
        }
        List<FootprintCluster> clusters = clusterPhotos(geotagged, DEFAULT_CLUSTER_RADIUS_METERS);
        return new ScanSummary(scanned, geotagged.size(), clusters, true);
    }

    /**
     * Copies up to {@code maxPhotos} photos from a footprint cluster into private diary storage
     * and inserts deduplicated {@link PilgrimRecord}s into Room without changing the schema.
     */
    public static int importClusterToDiary(
            @NonNull Context context,
            @NonNull FootprintCluster cluster,
            int maxPhotos
    ) {
        Context appContext = context.getApplicationContext();
        Context safeContext = appContext != null ? appContext : context;
        int cap = Math.max(1, Math.min(maxPhotos, MAX_CLUSTER_IMPORT_PHOTOS));
        PilgrimDao dao = AppDatabase.getInstance(safeContext).pilgrimDao();
        List<PilgrimRecord> existing = dao.getAllRecordsByNewest();
        Set<String> dedupeKeys = new HashSet<>();
        if (existing != null) {
            for (PilgrimRecord rec : existing) {
                if (rec == null) {
                    continue;
                }
                dedupeKeys.add(buildDedupeKey(rec.timestamp, rec.locationName, rec.description));
            }
        }

        int imported = 0;
        for (int i = 0; i < cluster.photos.size() && imported < cap; i++) {
            ScannedPhoto photo = cluster.photos.get(i);
            if (photo == null || photo.uriString.isEmpty()) {
                continue;
            }
            Uri sourceUri = Uri.parse(photo.uriString);
            String savedUri = copyPhotoToPrivateDiaryFile(safeContext, sourceUri, i);
            if (savedUri == null || savedUri.isEmpty()) {
                continue;
            }
            PilgrimRecord candidate = buildQuickDiaryRecord(cluster, photo, savedUri);
            String dedupeKey = buildDedupeKey(candidate.timestamp, candidate.locationName, candidate.description);
            if (!dedupeKeys.add(dedupeKey)) {
                deleteQuietly(savedUri);
                continue;
            }
            dao.insert(candidate);
            imported++;
        }

        if (imported > 0) {
            try {
                List<PilgrimRecord> allRecords = dao.getAllRecordsByNewest();
                PilgrimPassportHelper.PassportStats stats = PilgrimPassportHelper.computeStats(allRecords);
                PilgrimRecord latest = (allRecords != null && !allRecords.isEmpty()) ? allRecords.get(0) : null;
                PilgrimWidgetStateHelper.saveDiarySummarySnapshot(
                        safeContext,
                        stats.totalCheckIns,
                        stats.uniqueWorksCount,
                        stats.latestTitle,
                        latest == null ? "" : clean(latest.locationName),
                        latest == null ? "" : clean(latest.localImageUri),
                        stats.latestTimestamp
                );
                PilgrimPolaroidWidgetHelper.savePolaroidEntries(safeContext, allRecords);
                PilgrimSolarWidgetHelper.saveDiaryFallbackSpot(
                        safeContext,
                        cluster.regionLabel,
                        cluster.centroidLat,
                        cluster.centroidLng
                );
                PilgrimAppWidgetProvider.requestRefresh(safeContext);
            } catch (Throwable t) {
                Log.w(TAG, "Unable to sync widgets after EXIF diary import", t);
            }
        }
        return imported;
    }

    @Nullable
    private static String copyPhotoToPrivateDiaryFile(
            @NonNull Context context,
            @NonNull Uri sourceUri,
            int index
    ) {
        File dir = new File(context.getFilesDir(), PRIVATE_DIARY_DIR_NAME);
        if (!dir.exists() && !dir.mkdirs()) {
            return null;
        }
        File dest = new File(dir, "diary_exif_" + System.currentTimeMillis() + "_" + index + ".jpg");
        try (InputStream in = PhotoExifMetadataHelper.openBestEffortOriginalInputStream(context, sourceUri)) {
            if (in == null) {
                return null;
            }
            long totalCopied = 0L;
            byte[] buffer = new byte[16384];
            try (FileOutputStream out = new FileOutputStream(dest)) {
                int read;
                while ((read = in.read(buffer)) != -1) {
                    totalCopied += read;
                    if (totalCopied > MAX_IMPORT_PHOTO_BYTES) {
                        out.flush();
                        deleteQuietly(Uri.fromFile(dest).toString());
                        return null;
                    }
                    out.write(buffer, 0, read);
                }
                out.flush();
            }
            if (totalCopied <= 0L) {
                deleteQuietly(Uri.fromFile(dest).toString());
                return null;
            }
            return Uri.fromFile(dest).toString();
        } catch (Throwable t) {
            Log.w(TAG, "Unable to copy EXIF photo into private diary dir", t);
            deleteQuietly(Uri.fromFile(dest).toString());
            return null;
        }
    }

    private static void deleteQuietly(@Nullable String fileUriString) {
        if (fileUriString == null || fileUriString.isEmpty()) {
            return;
        }
        try {
            Uri uri = Uri.parse(fileUriString);
            if ("file".equalsIgnoreCase(uri.getScheme()) && uri.getPath() != null) {
                File f = new File(uri.getPath());
                if (f.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        } catch (Throwable ignored) {
            // Best-effort cleanup
        }
    }

    @NonNull
    private static String buildDedupeKey(long timestamp, @Nullable String location, @Nullable String description) {
        long minuteBucket = timestamp / 60_000L;
        return minuteBucket + "|" + clean(location) + "|" + clean(description);
    }

    @NonNull
    private static String queryDisplayName(@Nullable ContentResolver resolver, @NonNull Uri uri) {
        if (resolver == null) {
            return "";
        }
        try (Cursor cursor = resolver.query(
                uri,
                new String[] { OpenableColumns.DISPLAY_NAME },
                null,
                null,
                null
        )) {
            if (cursor != null && cursor.moveToFirst()) {
                return clean(cursor.getString(0));
            }
        } catch (Throwable ignored) {
            // Best effort
        }
        return "";
    }

    private static long resolveTimestampMs(long dateTakenMs, long dateModifiedSec) {
        if (dateTakenMs > 100_000_000_000L) {
            return dateTakenMs;
        }
        if (dateModifiedSec > 0L) {
            return dateModifiedSec * 1000L;
        }
        return 0L;
    }

    @NonNull
    private static String extractDayKeyFromExifOrMillis(@Nullable String exifDisplay, long millis) {
        String cleanExif = clean(exifDisplay);
        if (cleanExif.length() >= 10 && cleanExif.charAt(4) == '-' && cleanExif.charAt(7) == '-') {
            return cleanExif.substring(0, 10);
        }
        return millis > 0L ? formatDayKey(millis) : "";
    }

    private static long parseTimestampFromExifDisplay(@Nullable String exifDisplay) {
        String value = clean(exifDisplay);
        if (value.isEmpty()) {
            return 0L;
        }
        String pattern = value.length() >= 16 ? "yyyy-MM-dd HH:mm" : "yyyy-MM-dd";
        try {
            SimpleDateFormat fmt = new SimpleDateFormat(pattern, Locale.US);
            fmt.setLenient(false);
            Date parsed = fmt.parse(value);
            return parsed != null ? parsed.getTime() : 0L;
        } catch (Exception ignored) {
            return 0L;
        }
    }

    @NonNull
    static String formatDateSpanLabel(
            @NonNull List<ScannedPhoto> photos,
            long earliestMs,
            long latestMs
    ) {
        String minDay = "";
        String maxDay = "";
        for (ScannedPhoto photo : photos) {
            if (photo == null || photo.dateDayKey.isEmpty()) {
                continue;
            }
            if (minDay.isEmpty() || photo.dateDayKey.compareTo(minDay) < 0) {
                minDay = photo.dateDayKey;
            }
            if (maxDay.isEmpty() || photo.dateDayKey.compareTo(maxDay) > 0) {
                maxDay = photo.dateDayKey;
            }
        }
        if (minDay.isEmpty() && earliestMs > 0L) {
            minDay = formatDayKey(earliestMs);
        }
        if (maxDay.isEmpty() && latestMs > 0L) {
            maxDay = formatDayKey(latestMs);
        }
        if (minDay.isEmpty() && maxDay.isEmpty()) {
            return "未知拍摄日期";
        }
        if (minDay.equals(maxDay) || maxDay.isEmpty()) {
            return minDay;
        }
        if (minDay.isEmpty()) {
            return maxDay;
        }
        if (minDay.length() >= 10 && maxDay.length() >= 10 && minDay.substring(0, 4).equals(maxDay.substring(0, 4))) {
            return minDay + " ~ " + maxDay.substring(5);
        }
        return minDay + " ~ " + maxDay;
    }

    @NonNull
    public static String formatDayKey(long epochMillis) {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        fmt.setTimeZone(TimeZone.getDefault());
        return fmt.format(new Date(epochMillis));
    }

    public static boolean needsMediaLocationPermission(@Nullable Context context) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && !PhotoExifMetadataHelper.hasMediaLocationPermission(context);
    }

    @NonNull
    private static String clean(@Nullable String value) {
        return value == null ? "" : value.trim();
    }
}
