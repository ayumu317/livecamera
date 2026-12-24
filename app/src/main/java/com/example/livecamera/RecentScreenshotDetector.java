package com.example.livecamera;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.util.Locale;

/**
 * Pure foreground-only detector for a screenshot captured just before returning to the app.
 * Never runs a background service or polls MediaStore; only executes a single lightweight
 * query on MainActivity.onResume() when read-media permission is already granted.
 */
public final class RecentScreenshotDetector {

    private static final String TAG = "RecentScreenshotDetector";
    public static final long DEFAULT_WINDOW_MS = 90_000L;
    private static final long FUTURE_SKEW_TOLERANCE_MS = 10_000L;
    private static final String PREFS_NAME = PilgrimShortcutHelper.PREFS_NAME;
    private static final String KEY_LAST_HANDLED_MEDIA_ID = "last_handled_screenshot_media_id";

    public static final class ScreenshotCandidate {
        public final long mediaId;
        @NonNull
        public final Uri contentUri;
        @NonNull
        public final String displayName;
        public final long capturedAtMs;

        public ScreenshotCandidate(
                long mediaId,
                @NonNull Uri contentUri,
                @Nullable String displayName,
                long capturedAtMs
        ) {
            this.mediaId = mediaId;
            this.contentUri = contentUri;
            this.displayName = displayName == null ? "" : displayName.trim();
            this.capturedAtMs = Math.max(0L, capturedAtMs);
        }
    }

    private RecentScreenshotDetector() {
    }

    @NonNull
    public static String requiredReadPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return Manifest.permission.READ_MEDIA_IMAGES;
        }
        return Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    public static boolean hasReadMediaPermission(@Nullable Context context) {
        if (context == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            boolean fullGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_IMAGES
            ) == PackageManager.PERMISSION_GRANTED;
            if (fullGranted) {
                return true;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                return ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                ) == PackageManager.PERMISSION_GRANTED;
            }
            return false;
        }
        return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean isScreenshotPathOrName(
            @Nullable String displayName,
            @Nullable String relativePath,
            @Nullable String bucketName
    ) {
        String name = displayName == null ? "" : displayName.trim().toLowerCase(Locale.US);
        String rel = relativePath == null ? "" : relativePath.trim().toLowerCase(Locale.US);
        String bucket = bucketName == null ? "" : bucketName.trim().toLowerCase(Locale.US);

        if (name.startsWith(".pending-")) {
            return false;
        }
        return containsScreenshotKeyword(name)
                || containsScreenshotKeyword(rel)
                || containsScreenshotKeyword(bucket);
    }

    private static boolean containsScreenshotKeyword(@NonNull String value) {
        if (value.isEmpty()) {
            return false;
        }
        return value.contains("screenshot")
                || value.contains("screen_shot")
                || value.contains("截屏")
                || value.contains("截图");
    }

    public static long resolveCapturedTimestampMs(long dateAddedSec, long dateModifiedSec) {
        long addedMs = dateAddedSec > 0L ? dateAddedSec * 1000L : 0L;
        long modifiedMs = dateModifiedSec > 0L ? dateModifiedSec * 1000L : 0L;
        return Math.max(addedMs, modifiedMs);
    }

    public static boolean isWithinRecentWindow(long capturedAtMs, long nowMs, long windowMs) {
        if (capturedAtMs <= 0L || nowMs <= 0L || windowMs <= 0L) {
            return false;
        }
        long ageMs = nowMs - capturedAtMs;
        return ageMs >= -FUTURE_SKEW_TOLERANCE_MS && ageMs <= windowMs;
    }

    public static boolean isEligibleCandidate(
            long mediaId,
            long lastHandledMediaId,
            @Nullable String displayName,
            @Nullable String relativePath,
            @Nullable String bucketName,
            long dateAddedSec,
            long dateModifiedSec,
            boolean isPending,
            boolean isTrashed,
            long nowMs,
            long windowMs
    ) {
        if (mediaId <= 0L || mediaId <= lastHandledMediaId || isPending || isTrashed) {
            return false;
        }
        if (!isScreenshotPathOrName(displayName, relativePath, bucketName)) {
            return false;
        }
        long capturedAtMs = resolveCapturedTimestampMs(dateAddedSec, dateModifiedSec);
        return isWithinRecentWindow(capturedAtMs, nowMs, windowMs);
    }

    @NonNull
    public static String formatRelativeAgeText(long capturedAtMs, long nowMs) {
        long deltaSec = Math.max(1L, (nowMs - capturedAtMs) / 1000L);
        if (deltaSec < 10L) {
            return "刚刚截屏 · 一键载入识图";
        }
        if (deltaSec < 60L) {
            return deltaSec + " 秒前截屏 · 一键载入识图";
        }
        return "1 分钟前截屏 · 一键载入识图";
    }

    public static long getLastHandledMediaId(@Nullable Context context) {
        if (context == null) {
            return 0L;
        }
        return getLastHandledMediaId(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE));
    }

    public static long getLastHandledMediaId(@Nullable SharedPreferences prefs) {
        return prefs == null ? 0L : prefs.getLong(KEY_LAST_HANDLED_MEDIA_ID, 0L);
    }

    public static void markMediaIdHandled(@Nullable Context context, long mediaId) {
        if (context == null || mediaId <= 0L) {
            return;
        }
        markMediaIdHandled(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE), mediaId);
    }

    public static void markMediaIdHandled(@Nullable SharedPreferences prefs, long mediaId) {
        if (prefs == null || mediaId <= 0L) {
            return;
        }
        long existing = prefs.getLong(KEY_LAST_HANDLED_MEDIA_ID, 0L);
        if (mediaId > existing) {
            prefs.edit().putLong(KEY_LAST_HANDLED_MEDIA_ID, mediaId).apply();
        }
    }

    /**
     * Queries MediaStore for the single most recent screenshot captured within {@code windowMs}.
     * Must be invoked off the main thread.
     */
    @Nullable
    public static ScreenshotCandidate findLatestRecentScreenshot(
            @Nullable Context context,
            long nowMs,
            long windowMs
    ) {
        if (context == null || !hasReadMediaPermission(context)) {
            return null;
        }
        ContentResolver resolver = context.getContentResolver();
        if (resolver == null) {
            return null;
        }
        long lastHandledId = getLastHandledMediaId(context);
        long minTimestampSec = Math.max(0L, (nowMs - windowMs) / 1000L);

        boolean hasScopedColumns = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
        boolean hasTrashedColumn = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R;
        String[] projection;
        if (hasTrashedColumn) {
            projection = new String[] {
                    MediaStore.Images.Media._ID,
                    MediaStore.Images.Media.DISPLAY_NAME,
                    MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
                    MediaStore.Images.Media.RELATIVE_PATH,
                    MediaStore.Images.Media.DATE_ADDED,
                    MediaStore.Images.Media.DATE_MODIFIED,
                    MediaStore.Images.Media.IS_PENDING,
                    MediaStore.Images.Media.IS_TRASHED
            };
        } else if (hasScopedColumns) {
            projection = new String[] {
                    MediaStore.Images.Media._ID,
                    MediaStore.Images.Media.DISPLAY_NAME,
                    MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
                    MediaStore.Images.Media.RELATIVE_PATH,
                    MediaStore.Images.Media.DATE_ADDED,
                    MediaStore.Images.Media.DATE_MODIFIED,
                    MediaStore.Images.Media.IS_PENDING
            };
        } else {
            projection = new String[] {
                    MediaStore.Images.Media._ID,
                    MediaStore.Images.Media.DISPLAY_NAME,
                    MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
                    MediaStore.Images.Media.DATE_ADDED,
                    MediaStore.Images.Media.DATE_MODIFIED
            };
        }

        String selection = MediaStore.Images.Media.DATE_ADDED + " >= ? OR "
                + MediaStore.Images.Media.DATE_MODIFIED + " >= ?";
        String[] selectionArgs = new String[] {
                String.valueOf(minTimestampSec),
                String.valueOf(minTimestampSec)
        };
        String sortOrder = MediaStore.Images.Media.DATE_ADDED + " DESC";

        try (Cursor cursor = resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
        )) {
            if (cursor == null) {
                return null;
            }
            int colId = cursor.getColumnIndex(MediaStore.Images.Media._ID);
            int colName = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME);
            int colBucket = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME);
            int colRel = hasScopedColumns ? cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH) : -1;
            int colAdded = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED);
            int colModified = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED);
            int colPending = hasScopedColumns ? cursor.getColumnIndex(MediaStore.Images.Media.IS_PENDING) : -1;
            int colTrashed = hasTrashedColumn ? cursor.getColumnIndex(MediaStore.Images.Media.IS_TRASHED) : -1;

            int scanned = 0;
            while (cursor.moveToNext() && scanned < 12) {
                scanned++;
                long mediaId = colId >= 0 ? cursor.getLong(colId) : 0L;
                String displayName = colName >= 0 ? cursor.getString(colName) : "";
                String bucketName = colBucket >= 0 ? cursor.getString(colBucket) : "";
                String relativePath = colRel >= 0 ? cursor.getString(colRel) : "";
                long dateAddedSec = colAdded >= 0 ? cursor.getLong(colAdded) : 0L;
                long dateModifiedSec = colModified >= 0 ? cursor.getLong(colModified) : 0L;
                boolean isPending = colPending >= 0 && cursor.getInt(colPending) != 0;
                boolean isTrashed = colTrashed >= 0 && cursor.getInt(colTrashed) != 0;

                if (isEligibleCandidate(
                        mediaId,
                        lastHandledId,
                        displayName,
                        relativePath,
                        bucketName,
                        dateAddedSec,
                        dateModifiedSec,
                        isPending,
                        isTrashed,
                        nowMs,
                        windowMs
                )) {
                    Uri contentUri = ContentUris.withAppendedId(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            mediaId
                    );
                    long capturedAtMs = resolveCapturedTimestampMs(dateAddedSec, dateModifiedSec);
                    return new ScreenshotCandidate(mediaId, contentUri, displayName, capturedAtMs);
                }
            }
        } catch (SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "Unable to query recent screenshots", e);
        }
        return null;
    }
}
