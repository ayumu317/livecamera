package com.example.livecamera;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.exifinterface.media.ExifInterface;

import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts GPS coordinates and capture timestamps from photo EXIF metadata and matches
 * them against unchecked stops in the active travel companion plan.
 */
public final class PhotoExifMetadataHelper {

    private static final String TAG = "PhotoExifMetadata";
    public static final double DEFAULT_NEARBY_RADIUS_METERS = 300.0;

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;
    private static final Pattern EXIF_DATE_PATTERN = Pattern.compile(
            "^(\\d{4})[:/-](\\d{2})[:/-](\\d{2})(?:[ T](\\d{2}):(\\d{2})(?::(\\d{2}))?)?.*$"
    );

    public static final class ExifPhotoInfo {
        public final boolean hasLocation;
        public final double latitude;
        public final double longitude;
        @NonNull
        public final String capturedTimeDisplay;

        public ExifPhotoInfo(
                boolean hasLocation,
                double latitude,
                double longitude,
                @Nullable String capturedTimeDisplay
        ) {
            this.hasLocation = hasLocation;
            this.latitude = latitude;
            this.longitude = longitude;
            this.capturedTimeDisplay = capturedTimeDisplay == null ? "" : capturedTimeDisplay.trim();
        }

        public boolean isValid() {
            return hasLocation && isValidCoordinate(latitude, longitude);
        }

        @NonNull
        public static ExifPhotoInfo empty() {
            return new ExifPhotoInfo(false, Double.NaN, Double.NaN, "");
        }
    }

    public static final class NearbyStopMatch {
        public final int planId;
        @NonNull
        public final String planName;
        @NonNull
        public final String stopKey;
        @NonNull
        public final String stopName;
        public final int distanceMeters;

        public NearbyStopMatch(
                int planId,
                @Nullable String planName,
                @Nullable String stopKey,
                @Nullable String stopName,
                int distanceMeters
        ) {
            this.planId = planId;
            this.planName = planName == null ? "" : planName.trim();
            this.stopKey = stopKey == null ? "" : stopKey.trim();
            this.stopName = stopName == null ? "" : stopName.trim();
            this.distanceMeters = Math.max(0, distanceMeters);
        }
    }

    private PhotoExifMetadataHelper() {
    }

    @NonNull
    public static ExifPhotoInfo extractFromUri(@Nullable Context context, @Nullable Uri uri) {
        return extractFromUri(context, uri, null);
    }

    @NonNull
    public static ExifPhotoInfo extractFromUri(
            @Nullable Context context,
            @Nullable Uri primaryUri,
            @Nullable Uri originalSourceUri
    ) {
        if (context == null || (primaryUri == null && originalSourceUri == null)) {
            return ExifPhotoInfo.empty();
        }
        ContentResolver resolver = context.getContentResolver();
        if (resolver == null) {
            return ExifPhotoInfo.empty();
        }

        // 1. Try unredacted MediaStore original first for originalSourceUri / primaryUri
        ExifPhotoInfo best = ExifPhotoInfo.empty();
        Uri[] candidates = originalSourceUri != null && !originalSourceUri.equals(primaryUri)
                ? new Uri[] { originalSourceUri, primaryUri }
                : new Uri[] { primaryUri != null ? primaryUri : originalSourceUri };

        for (Uri candidate : candidates) {
            if (candidate == null) {
                continue;
            }
            ExifPhotoInfo info = readExifFromBestStream(context, resolver, candidate);
            if (info.isValid()) {
                return info;
            }
            if (!best.hasLocation && !info.capturedTimeDisplay.isEmpty()) {
                best = info;
            }
            // 2. Fallback: resolve underlying MediaStore original (Photo Picker / DocumentsUI / OEM Gallery)
            Uri resolvedMedia = resolveOriginalMediaStoreUri(context, resolver, candidate);
            if (resolvedMedia != null && !resolvedMedia.equals(candidate)) {
                ExifPhotoInfo mediaInfo = readExifFromStream(resolver, resolvedMedia);
                if (mediaInfo.isValid()) {
                    return mediaInfo;
                }
                if (!best.hasLocation && !mediaInfo.capturedTimeDisplay.isEmpty()) {
                    best = mediaInfo;
                }
            }
        }
        return best;
    }

    public static boolean hasMediaLocationPermission(@Nullable Context context) {
        if (context == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return true;
        }
        return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_MEDIA_LOCATION
        ) == PackageManager.PERMISSION_GRANTED;
    }

    @Nullable
    static InputStream openBestEffortOriginalInputStream(
            @NonNull Context context,
            @NonNull Uri sourceUri
    ) {
        ContentResolver resolver = context.getContentResolver();
        if (resolver == null) {
            return null;
        }
        Uri resolvedMedia = resolveOriginalMediaStoreUri(context, resolver, sourceUri);
        if (resolvedMedia != null) {
            try {
                InputStream stream = resolver.openInputStream(resolvedMedia);
                if (stream != null) {
                    return stream;
                }
            } catch (Throwable ignored) {
                // Fall back to direct sourceUri below.
            }
        }
        try {
            return resolver.openInputStream(sourceUri);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @NonNull
    private static ExifPhotoInfo readExifFromBestStream(
            @NonNull Context context,
            @NonNull ContentResolver resolver,
            @NonNull Uri uri
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && hasMediaLocationPermission(context)
                && "media".equalsIgnoreCase(uri.getAuthority())) {
            try {
                Uri requireOriginal = MediaStore.setRequireOriginal(uri);
                ExifPhotoInfo origInfo = readExifFromStream(resolver, requireOriginal);
                if (origInfo.isValid()) {
                    return origInfo;
                }
            } catch (Throwable ignored) {
                // Fallback to direct stream below.
            }
        }
        return readExifFromStream(resolver, uri);
    }

    @NonNull
    private static ExifPhotoInfo readExifFromStream(
            @NonNull ContentResolver resolver,
            @NonNull Uri uri
    ) {
        try (InputStream inputStream = resolver.openInputStream(uri)) {
            if (inputStream == null) {
                return ExifPhotoInfo.empty();
            }
            ExifInterface exif = new ExifInterface(inputStream);
            double[] latLong = exif.getLatLong();
            boolean validLocation = latLong != null
                    && latLong.length >= 2
                    && isValidCoordinate(latLong[0], latLong[1]);
            double lat = validLocation ? latLong[0] : Double.NaN;
            double lng = validLocation ? latLong[1] : Double.NaN;

            String rawDate = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL);
            if (isBlank(rawDate)) {
                rawDate = exif.getAttribute(ExifInterface.TAG_DATETIME);
            }
            String capturedTime = parseExifDateTimeDisplay(rawDate);
            return new ExifPhotoInfo(validLocation, lat, lng, capturedTime);
        } catch (Throwable t) {
            Log.w(TAG, "Failed to extract EXIF metadata from uri=" + uri, t);
            return ExifPhotoInfo.empty();
        }
    }

    @Nullable
    private static Uri resolveOriginalMediaStoreUri(
            @NonNull Context context,
            @NonNull ContentResolver resolver,
            @NonNull Uri uri
    ) {
        if (!"content".equalsIgnoreCase(uri.getScheme())) {
            return null;
        }
        if (!RecentScreenshotDetector.hasReadMediaPermission(context)) {
            return null;
        }
        String authority = uri.getAuthority();
        if (authority != null && authority.startsWith(context.getPackageName())) {
            return null;
        }

        // Case A: direct numeric media ID from MediaStore, Photo Picker, or MediaDocumentsProvider
        long mediaId = extractNumericMediaId(uri.toString());
        if (mediaId <= 0L && DocumentsContract.isDocumentUri(context, uri)) {
            try {
                String docId = DocumentsContract.getDocumentId(uri);
                mediaId = extractNumericMediaId(docId);
            } catch (Throwable ignored) {
                mediaId = -1L;
            }
        }
        if (mediaId > 0L) {
            Uri baseMediaUri = ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    mediaId
            );
            return wrapRequireOriginal(context, baseMediaUri);
        }

        // Case B: OEM Gallery URI (e.g. ColorOS Gallery) — match DISPLAY_NAME + SIZE in MediaStore
        String displayName = null;
        long fileSize = -1L;
        try (Cursor metaCursor = resolver.query(
                uri,
                new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE },
                null,
                null,
                null
        )) {
            if (metaCursor != null && metaCursor.moveToFirst()) {
                int nameIdx = metaCursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int sizeIdx = metaCursor.getColumnIndex(OpenableColumns.SIZE);
                if (nameIdx >= 0) {
                    displayName = metaCursor.getString(nameIdx);
                }
                if (sizeIdx >= 0 && !metaCursor.isNull(sizeIdx)) {
                    fileSize = metaCursor.getLong(sizeIdx);
                }
            }
        } catch (Throwable ignored) {
            return null;
        }
        if (isBlank(displayName)) {
            return null;
        }
        String selection = fileSize > 0L
                ? MediaStore.Images.Media.DISPLAY_NAME + " = ? AND " + MediaStore.Images.Media.SIZE + " = ?"
                : MediaStore.Images.Media.DISPLAY_NAME + " = ?";
        String[] selectionArgs = fileSize > 0L
                ? new String[] { displayName, String.valueOf(fileSize) }
                : new String[] { displayName };
        try (Cursor mediaCursor = resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                new String[] { MediaStore.Images.Media._ID },
                selection,
                selectionArgs,
                MediaStore.Images.Media.DATE_MODIFIED + " DESC"
        )) {
            if (mediaCursor != null && mediaCursor.moveToFirst()) {
                long matchedId = mediaCursor.getLong(0);
                if (matchedId > 0L) {
                    Uri baseMediaUri = ContentUris.withAppendedId(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            matchedId
                    );
                    return wrapRequireOriginal(context, baseMediaUri);
                }
            }
        } catch (Throwable ignored) {
            return null;
        }
        return null;
    }

    @NonNull
    private static Uri wrapRequireOriginal(@NonNull Context context, @NonNull Uri mediaUri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && hasMediaLocationPermission(context)) {
            try {
                return MediaStore.setRequireOriginal(mediaUri);
            } catch (Throwable ignored) {
                return mediaUri;
            }
        }
        return mediaUri;
    }

    public static long extractNumericMediaId(@Nullable String rawUriOrDocId) {
        if (isBlank(rawUriOrDocId)) {
            return -1L;
        }
        String decoded;
        try {
            decoded = java.net.URLDecoder.decode(rawUriOrDocId.trim(), "UTF-8");
        } catch (Throwable ignored) {
            decoded = rawUriOrDocId.trim();
        }
        // Pattern 1: image:12345 (DocumentsUI)
        int colonIdx = decoded.lastIndexOf("image:");
        if (colonIdx >= 0) {
            long parsed = parsePositiveLong(decoded.substring(colonIdx + 6));
            if (parsed > 0L) {
                return parsed;
            }
        }
        // Pattern 2: .../media/12345 (MediaStore or Android Photo Picker)
        int mediaIdx = decoded.lastIndexOf("/media/");
        if (mediaIdx >= 0) {
            String tail = decoded.substring(mediaIdx + 7);
            int queryIdx = tail.indexOf('?');
            if (queryIdx >= 0) {
                tail = tail.substring(0, queryIdx);
            }
            int slashIdx = tail.indexOf('/');
            if (slashIdx >= 0) {
                tail = tail.substring(0, slashIdx);
            }
            long parsed = parsePositiveLong(tail);
            if (parsed > 0L) {
                return parsed;
            }
        }
        return -1L;
    }

    private static long parsePositiveLong(@Nullable String text) {
        if (isBlank(text)) {
            return -1L;
        }
        String trimmed = text.trim();
        for (int i = 0; i < trimmed.length(); i++) {
            if (!Character.isDigit(trimmed.charAt(i))) {
                return -1L;
            }
        }
        try {
            long val = Long.parseLong(trimmed);
            return val > 0L ? val : -1L;
        } catch (NumberFormatException ignored) {
            return -1L;
        }
    }

    public static boolean isValidCoordinate(double lat, double lng) {
        if (Double.isNaN(lat) || Double.isInfinite(lat) || Double.isNaN(lng) || Double.isInfinite(lng)) {
            return false;
        }
        if (lat < -90.0 || lat > 90.0 || lng < -180.0 || lng > 180.0) {
            return false;
        }
        return Math.abs(lat) >= 1e-6 || Math.abs(lng) >= 1e-6;
    }

    @NonNull
    public static String parseExifDateTimeDisplay(@Nullable String rawExifDate) {
        if (isBlank(rawExifDate)) {
            return "";
        }
        String trimmed = rawExifDate.trim();
        Matcher matcher = EXIF_DATE_PATTERN.matcher(trimmed);
        if (!matcher.matches()) {
            return "";
        }
        try {
            int year = Integer.parseInt(matcher.group(1));
            int month = Integer.parseInt(matcher.group(2));
            int day = Integer.parseInt(matcher.group(3));
            if (year < 1900 || year > 2200 || month < 1 || month > 12 || day < 1 || day > 31) {
                return "";
            }
            String hourStr = matcher.group(4);
            String minuteStr = matcher.group(5);
            if (hourStr != null && minuteStr != null) {
                int hour = Integer.parseInt(hourStr);
                int minute = Integer.parseInt(minuteStr);
                if (hour < 0 || hour > 23 || minute < 0 || minute > 59) {
                    return "";
                }
                String secondStr = matcher.group(6);
                if (secondStr != null) {
                    int second = Integer.parseInt(secondStr);
                    if (second < 0 || second > 59) {
                        return "";
                    }
                }
                return String.format(Locale.US, "%04d-%02d-%02d %02d:%02d", year, month, day, hour, minute);
            }
            return String.format(Locale.US, "%04d-%02d-%02d", year, month, day);
        } catch (NumberFormatException ignored) {
            return "";
        }
    }

    @NonNull
    public static String formatCoordinateSubtitle(
            double lat,
            double lng,
            @Nullable String capturedTimeDisplay
    ) {
        String cleanTime = capturedTimeDisplay == null ? "" : capturedTimeDisplay.trim();
        if (!isValidCoordinate(lat, lng)) {
            return cleanTime;
        }
        String coords = String.format(Locale.US, "%.4f, %.4f", lat, lng);
        if (cleanTime.isEmpty()) {
            return coords;
        }
        return coords + " · " + cleanTime;
    }

    public static double haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        if (Double.isNaN(lat1) || Double.isInfinite(lat1)
                || Double.isNaN(lng1) || Double.isInfinite(lng1)
                || Double.isNaN(lat2) || Double.isInfinite(lat2)
                || Double.isNaN(lng2) || Double.isInfinite(lng2)) {
            return Double.POSITIVE_INFINITY;
        }
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double radLat1 = Math.toRadians(lat1);
        double radLat2 = Math.toRadians(lat2);
        double sinLat = Math.sin(dLat / 2.0);
        double sinLng = Math.sin(dLng / 2.0);
        double a = sinLat * sinLat + Math.cos(radLat1) * Math.cos(radLat2) * sinLng * sinLng;
        double clampedA = Math.max(0.0, Math.min(1.0, a));
        double c = 2.0 * Math.atan2(Math.sqrt(clampedA), Math.sqrt(1.0 - clampedA));
        return EARTH_RADIUS_METERS * c;
    }

    @Nullable
    public static NearbyStopMatch findNearestUncheckedStop(
            int planId,
            @Nullable String planName,
            @Nullable List<DepartureNotificationHelper.StopEntry> stops,
            @Nullable Set<String> checkedKeys,
            double lat,
            double lng,
            double maxMeters
    ) {
        if (planId <= 0
                || stops == null
                || stops.isEmpty()
                || !isValidCoordinate(lat, lng)
                || Double.isNaN(maxMeters)
                || maxMeters <= 0.0) {
            return null;
        }

        DepartureNotificationHelper.StopEntry nearestStop = null;
        double nearestDistance = Double.POSITIVE_INFINITY;

        for (DepartureNotificationHelper.StopEntry stop : stops) {
            if (stop == null || !stop.hasCoords || !isValidCoordinate(stop.latitude, stop.longitude)) {
                continue;
            }
            String key = stop.stopKey == null ? "" : stop.stopKey.trim();
            if (key.isEmpty()) {
                continue;
            }
            if (checkedKeys != null && checkedKeys.contains(key)) {
                continue;
            }
            double dist = haversineMeters(lat, lng, stop.latitude, stop.longitude);
            if (dist <= maxMeters && dist < nearestDistance) {
                nearestDistance = dist;
                nearestStop = stop;
            }
        }

        if (nearestStop == null) {
            return null;
        }

        String resolvedStopName = !isBlank(nearestStop.name)
                ? nearestStop.name.trim()
                : (!isBlank(nearestStop.address) ? nearestStop.address.trim() : "未命名站点");
        int roundedMeters = Math.max(0, (int) Math.round(nearestDistance));
        return new NearbyStopMatch(
                planId,
                planName,
                nearestStop.stopKey,
                resolvedStopName,
                roundedMeters
        );
    }

    @Nullable
    public static NearbyStopMatch findNearestUncheckedStopForActivePlan(
            @Nullable Context context,
            double lat,
            double lng,
            double maxMeters
    ) {
        if (context == null || !isValidCoordinate(lat, lng) || Double.isNaN(maxMeters) || maxMeters <= 0.0) {
            return null;
        }
        int planId = DepartureNotificationHelper.getSavedCompanionPlanId(context);
        if (planId <= 0) {
            return null;
        }
        String planName = DepartureNotificationHelper.getSavedCompanionPlanName(context);
        List<DepartureNotificationHelper.StopEntry> stops =
                DepartureNotificationHelper.loadSavedPlanStops(context);
        if (stops == null || stops.isEmpty()) {
            return null;
        }
        Set<String> checkedKeys = new TravelDepartureHelper(context).getCheckedStopKeys(planId);
        return findNearestUncheckedStop(planId, planName, stops, checkedKeys, lat, lng, maxMeters);
    }

    @NonNull
    public static Uri buildGeoUri(double lat, double lng, @Nullable String label) {
        String coords = String.format(Locale.US, "%.6f,%.6f", lat, lng);
        String cleanLabel = label == null ? "" : label.trim();
        if (cleanLabel.isEmpty()) {
            return Uri.parse("geo:" + coords + "?q=" + coords);
        }
        return Uri.parse("geo:" + coords + "?q=" + coords + "(" + Uri.encode(cleanLabel) + ")");
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }
}
