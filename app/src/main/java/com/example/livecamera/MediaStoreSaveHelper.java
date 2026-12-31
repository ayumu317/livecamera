package com.example.livecamera;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Unified system photo album saver that persists exported PNG bitmaps and files
 * into {@code Pictures/巡礼相机} via scoped {@link MediaStore} on Android 10+ (API 29+)
 * with a safe legacy fallback for Android 7.0–9.0 (API 24–28).
 */
public final class MediaStoreSaveHelper {

    public static final String ALBUM_FOLDER_NAME = "巡礼相机";
    public static final String ALBUM_RELATIVE_PATH = "Pictures/巡礼相机";
    public static final String VIDEO_ALBUM_RELATIVE_PATH = "Movies/巡礼相机";

    private static final String DEFAULT_PREFIX = "pilgrim_export";
    private static final String MIME_PNG = "image/png";
    private static final String MIME_MP4 = "video/mp4";
    private static final int MAX_PREFIX_LENGTH = 32;

    private interface PngStreamWriter {
        void writeTo(@NonNull OutputStream outputStream) throws IOException;
    }

    private MediaStoreSaveHelper() {
    }

    @NonNull
    public static Uri saveBitmapToSystemAlbum(
            @NonNull Context context,
            @NonNull Bitmap bitmap,
            @Nullable String fileNamePrefix
    ) throws IOException {
        if (bitmap.isRecycled()) {
            throw new IOException("Cannot save a recycled bitmap to system album");
        }
        return saveToSystemAlbumInternal(context, fileNamePrefix, out -> {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                throw new IOException("Failed to compress bitmap as PNG");
            }
            out.flush();
        });
    }

    @NonNull
    public static Uri savePngFileToSystemAlbum(
            @NonNull Context context,
            @NonNull File pngFile,
            @Nullable String fileNamePrefix
    ) throws IOException {
        if (!pngFile.exists() || !pngFile.isFile() || pngFile.length() <= 0L) {
            throw new IOException("PNG source file does not exist or is empty");
        }
        return saveToSystemAlbumInternal(context, fileNamePrefix, out -> {
            try (InputStream in = new FileInputStream(pngFile)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) {
                    out.write(buffer, 0, count);
                }
                out.flush();
            }
        });
    }

    @NonNull
    public static String sanitizeFileNamePrefix(@Nullable String prefix) {
        if (prefix == null) {
            return DEFAULT_PREFIX;
        }
        String trimmed = prefix.trim();
        if (trimmed.length() > 4
                && (trimmed.regionMatches(true, trimmed.length() - 4, ".png", 0, 4)
                || trimmed.regionMatches(true, trimmed.length() - 4, ".mp4", 0, 4))) {
            trimmed = trimmed.substring(0, trimmed.length() - 4).trim();
        }
        String cleaned = trimmed.replaceAll("[^a-zA-Z0-9\\u4e00-\\u9fa5_-]+", "_");
        cleaned = cleaned.replaceAll("_+", "_");
        cleaned = trimEdgeSeparators(cleaned);
        if (cleaned.length() > MAX_PREFIX_LENGTH) {
            cleaned = trimEdgeSeparators(cleaned.substring(0, MAX_PREFIX_LENGTH));
        }
        return cleaned.isEmpty() ? DEFAULT_PREFIX : cleaned;
    }

    @NonNull
    public static String buildExportDisplayName(@Nullable String prefix, long timestampMs) {
        return buildExportDisplayName(prefix, timestampMs, TimeZone.getDefault());
    }

    @NonNull
    public static String buildExportDisplayName(
            @Nullable String prefix,
            long timestampMs,
            @NonNull TimeZone timeZone
    ) {
        String safePrefix = sanitizeFileNamePrefix(prefix);
        long effectiveMs = timestampMs > 0L ? timestampMs : System.currentTimeMillis();
        SimpleDateFormat formatter = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US);
        formatter.setTimeZone(timeZone);
        return safePrefix + "_" + formatter.format(new Date(effectiveMs)) + ".png";
    }

    @NonNull
    public static String buildVideoExportDisplayName(@Nullable String prefix, long timestampMs) {
        return buildVideoExportDisplayName(prefix, timestampMs, TimeZone.getDefault());
    }

    @NonNull
    public static String buildVideoExportDisplayName(
            @Nullable String prefix,
            long timestampMs,
            @NonNull TimeZone timeZone
    ) {
        String safePrefix = sanitizeFileNamePrefix(prefix);
        long effectiveMs = timestampMs > 0L ? timestampMs : System.currentTimeMillis();
        SimpleDateFormat formatter = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US);
        formatter.setTimeZone(timeZone);
        return safePrefix + "_" + formatter.format(new Date(effectiveMs)) + ".mp4";
    }

    @NonNull
    public static Uri saveMp4FileToSystemMovies(
            @NonNull Context context,
            @NonNull File mp4File,
            @Nullable String fileNamePrefix
    ) throws IOException {
        if (!mp4File.exists() || !mp4File.isFile() || mp4File.length() <= 0L) {
            throw new IOException("MP4 source file does not exist or is empty");
        }
        long nowMs = System.currentTimeMillis();
        String displayName = buildVideoExportDisplayName(fileNamePrefix, nowMs);
        String title = displayName.substring(0, displayName.length() - 4);
        ContentResolver resolver = context.getContentResolver();
        PngStreamWriter writer = out -> {
            try (InputStream in = new FileInputStream(mp4File)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) {
                    out.write(buffer, 0, count);
                }
                out.flush();
            }
        };

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Video.Media.DISPLAY_NAME, displayName);
            values.put(MediaStore.Video.Media.TITLE, title);
            values.put(MediaStore.Video.Media.MIME_TYPE, MIME_MP4);
            values.put(MediaStore.Video.Media.DATE_ADDED, nowMs / 1000L);
            values.put(MediaStore.Video.Media.DATE_TAKEN, nowMs);
            values.put(MediaStore.Video.Media.RELATIVE_PATH, VIDEO_ALBUM_RELATIVE_PATH);
            values.put(MediaStore.Video.Media.IS_PENDING, 1);

            Uri inserted = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
            if (inserted == null) {
                throw new IOException("MediaStore insert returned null for " + VIDEO_ALBUM_RELATIVE_PATH);
            }
            writeOrCleanupMediaStoreEntry(resolver, inserted, writer);

            ContentValues readyValues = new ContentValues();
            readyValues.put(MediaStore.Video.Media.IS_PENDING, 0);
            resolver.update(inserted, readyValues, null, null);
            return inserted;
        }

        File fallbackBase = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        if (fallbackBase == null) {
            fallbackBase = new File(context.getCacheDir(), "exports");
        } else {
            fallbackBase = new File(fallbackBase, ALBUM_FOLDER_NAME);
        }
        if (!fallbackBase.exists() && !fallbackBase.mkdirs()) {
            throw new IOException("Unable to create fallback movies directory");
        }
        File outFile = new File(fallbackBase, displayName);
        try (OutputStream out = new FileOutputStream(outFile)) {
            writer.writeTo(out);
        }
        MediaScannerConnection.scanFile(
                context.getApplicationContext(),
                new String[] {outFile.getAbsolutePath()},
                new String[] {MIME_MP4},
                null
        );
        try {
            return FileProvider.getUriForFile(
                    context,
                    context.getPackageName() + ".fileprovider",
                    outFile
            );
        } catch (IllegalArgumentException ignored) {
            return Uri.fromFile(outFile);
        }
    }

    @NonNull
    private static Uri saveToSystemAlbumInternal(
            @NonNull Context context,
            @Nullable String fileNamePrefix,
            @NonNull PngStreamWriter writer
    ) throws IOException {
        long nowMs = System.currentTimeMillis();
        String displayName = buildExportDisplayName(fileNamePrefix, nowMs);
        String title = displayName.substring(0, displayName.length() - 4);
        ContentResolver resolver = context.getContentResolver();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, displayName);
            values.put(MediaStore.Images.Media.TITLE, title);
            values.put(MediaStore.Images.Media.MIME_TYPE, MIME_PNG);
            values.put(MediaStore.Images.Media.DATE_ADDED, nowMs / 1000L);
            values.put(MediaStore.Images.Media.DATE_TAKEN, nowMs);
            values.put(MediaStore.Images.Media.RELATIVE_PATH, ALBUM_RELATIVE_PATH);
            values.put(MediaStore.Images.Media.IS_PENDING, 1);

            Uri inserted = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (inserted == null) {
                throw new IOException("MediaStore insert returned null for " + ALBUM_RELATIVE_PATH);
            }
            writeOrCleanupMediaStoreEntry(resolver, inserted, writer);

            ContentValues readyValues = new ContentValues();
            readyValues.put(MediaStore.Images.Media.IS_PENDING, 0);
            resolver.update(inserted, readyValues, null, null);
            return inserted;
        }

        return saveLegacyPreApi29(context, resolver, displayName, title, nowMs, writer);
    }

    @NonNull
    @SuppressWarnings("deprecation")
    private static Uri saveLegacyPreApi29(
            @NonNull Context context,
            @NonNull ContentResolver resolver,
            @NonNull String displayName,
            @NonNull String title,
            long nowMs,
            @NonNull PngStreamWriter writer
    ) throws IOException {
        ContentValues baseValues = new ContentValues();
        baseValues.put(MediaStore.Images.Media.DISPLAY_NAME, displayName);
        baseValues.put(MediaStore.Images.Media.TITLE, title);
        baseValues.put(MediaStore.Images.Media.MIME_TYPE, MIME_PNG);
        baseValues.put(MediaStore.Images.Media.DATE_ADDED, nowMs / 1000L);

        File targetLegacyFile = null;
        try {
            File picturesRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES);
            if (picturesRoot != null) {
                File albumDir = new File(picturesRoot, ALBUM_FOLDER_NAME);
                if ((albumDir.exists() || albumDir.mkdirs()) && albumDir.canWrite()) {
                    targetLegacyFile = new File(albumDir, displayName);
                }
            }
        } catch (RuntimeException ignored) {
            targetLegacyFile = null;
        }

        try {
            Uri inserted = null;
            if (targetLegacyFile != null) {
                ContentValues pathValues = new ContentValues(baseValues);
                pathValues.put(MediaStore.Images.Media.DATA, targetLegacyFile.getAbsolutePath());
                inserted = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, pathValues);
            }
            if (inserted == null) {
                inserted = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, baseValues);
            }
            if (inserted != null) {
                writeOrCleanupMediaStoreEntry(resolver, inserted, writer);
                if (targetLegacyFile != null && targetLegacyFile.exists()) {
                    MediaScannerConnection.scanFile(
                            context.getApplicationContext(),
                            new String[] {targetLegacyFile.getAbsolutePath()},
                            new String[] {MIME_PNG},
                            null
                    );
                }
                return inserted;
            }
        } catch (SecurityException ignored) {
            // Fall through to app-scoped external Pictures directory when legacy permission is unavailable
        }

        File fallbackBase = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES);
        if (fallbackBase == null) {
            fallbackBase = new File(context.getCacheDir(), "exports");
        } else {
            fallbackBase = new File(fallbackBase, "livecamera_captures");
        }
        if (!fallbackBase.exists() && !fallbackBase.mkdirs()) {
            throw new IOException("Unable to create fallback picture directory");
        }
        File outFile = new File(fallbackBase, displayName);
        try (OutputStream out = new FileOutputStream(outFile)) {
            writer.writeTo(out);
        }
        MediaScannerConnection.scanFile(
                context.getApplicationContext(),
                new String[] {outFile.getAbsolutePath()},
                new String[] {MIME_PNG},
                null
        );
        try {
            return FileProvider.getUriForFile(
                    context,
                    context.getPackageName() + ".fileprovider",
                    outFile
            );
        } catch (IllegalArgumentException ignored) {
            return Uri.fromFile(outFile);
        }
    }

    private static void writeOrCleanupMediaStoreEntry(
            @NonNull ContentResolver resolver,
            @NonNull Uri entryUri,
            @NonNull PngStreamWriter writer
    ) throws IOException {
        try (OutputStream out = resolver.openOutputStream(entryUri)) {
            if (out == null) {
                throw new IOException("Unable to open MediaStore output stream");
            }
            writer.writeTo(out);
        } catch (IOException | RuntimeException error) {
            try {
                resolver.delete(entryUri, null, null);
            } catch (Exception ignored) {
                // Best-effort cleanup of incomplete pending entry
            }
            if (error instanceof IOException) {
                throw (IOException) error;
            }
            throw new IOException("Failed writing PNG stream to MediaStore", error);
        }
    }

    @NonNull
    private static String trimEdgeSeparators(@NonNull String value) {
        int start = 0;
        int end = value.length();
        while (start < end && isSeparator(value.charAt(start))) {
            start++;
        }
        while (end > start && isSeparator(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(start, end);
    }

    private static boolean isSeparator(char ch) {
        return ch == '_' || ch == '-';
    }
}
