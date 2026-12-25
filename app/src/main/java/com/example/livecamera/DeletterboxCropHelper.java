package com.example.livecamera;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Locale;

/**
 * Auto-deletterbox border detection and private-storage crop export helper.
 * {@link #detectContentBounds(int[], int, int)} is pure Java (no Android framework calls)
 * so it runs deterministically in JVM unit tests as well as on-device.
 */
public final class DeletterboxCropHelper {

    private static final double MAX_BAR_LUMA_MEAN = 24.0;
    private static final double MAX_BAR_LUMA_STD = 18.0;
    private static final double MAX_BAR_CHANNEL_MEAN = 32.0;
    private static final double BRIGHT_PIXEL_LUMA_THRESHOLD = 48.0;
    private static final double MAX_BRIGHT_PIXEL_RATIO = 0.02;

    private static final float MIN_CONTENT_FRACTION = 0.35f;
    private static final float MIN_TRIM_FRACTION = 0.03f;

    private static final int SCAN_MAX_EDGE = 256;
    private static final int MAX_CROP_EDGE = 2048;
    private static final int CROP_JPEG_QUALITY = 92;

    public static final class CropRect {
        public final float left;
        public final float top;
        public final float right;
        public final float bottom;
        public final boolean hasTrim;

        public CropRect(float left, float top, float right, float bottom, boolean hasTrim) {
            float safeLeft = clampUnit(left, 0f);
            float safeTop = clampUnit(top, 0f);
            float safeRight = clampUnit(right, 1f);
            float safeBottom = clampUnit(bottom, 1f);
            if (safeRight < safeLeft) {
                safeRight = safeLeft;
            }
            if (safeBottom < safeTop) {
                safeBottom = safeTop;
            }
            this.left = safeLeft;
            this.top = safeTop;
            this.right = safeRight;
            this.bottom = safeBottom;
            this.hasTrim = hasTrim;
        }

        @NonNull
        public static CropRect full() {
            return new CropRect(0f, 0f, 1f, 1f, false);
        }

        public float width() {
            return Math.max(0f, right - left);
        }

        public float height() {
            return Math.max(0f, bottom - top);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof CropRect)) {
                return false;
            }
            CropRect other = (CropRect) o;
            return Float.compare(other.left, left) == 0
                    && Float.compare(other.top, top) == 0
                    && Float.compare(other.right, right) == 0
                    && Float.compare(other.bottom, bottom) == 0
                    && hasTrim == other.hasTrim;
        }

        @Override
        public int hashCode() {
            int result = Float.floatToIntBits(left);
            result = 31 * result + Float.floatToIntBits(top);
            result = 31 * result + Float.floatToIntBits(right);
            result = 31 * result + Float.floatToIntBits(bottom);
            result = 31 * result + (hasTrim ? 1 : 0);
            return result;
        }

        @NonNull
        @Override
        public String toString() {
            return String.format(
                    Locale.US,
                    "CropRect[%.4f, %.4f, %.4f, %.4f, hasTrim=%s]",
                    left,
                    top,
                    right,
                    bottom,
                    hasTrim
            );
        }
    }

    private DeletterboxCropHelper() {
    }

    /**
     * Pure JVM-testable border scanner. Detects uniform black or very dark letterbox/pillarbox
     * bars from all four edges inward, with safety guards against over-trimming dark photos.
     */
    @NonNull
    public static CropRect detectContentBounds(@Nullable int[] pixels, int width, int height) {
        if (pixels == null || width < 4 || height < 4) {
            return CropRect.full();
        }
        long expectedLength = (long) width * (long) height;
        if (expectedLength <= 0L || expectedLength > pixels.length) {
            return CropRect.full();
        }

        int topIdx = 0;
        while (topIdx < height && isDarkBarRow(pixels, width, topIdx, 0, width)) {
            topIdx++;
        }
        if (topIdx >= height) {
            return CropRect.full();
        }

        int bottomIdx = height - 1;
        while (bottomIdx >= topIdx && isDarkBarRow(pixels, width, bottomIdx, 0, width)) {
            bottomIdx--;
        }
        int bottomExclusive = bottomIdx + 1;
        float top = (float) topIdx / (float) height;
        float bottom = (float) bottomExclusive / (float) height;
        if (bottom - top < MIN_CONTENT_FRACTION) {
            return CropRect.full();
        }

        int leftIdx = 0;
        while (leftIdx < width && isDarkBarCol(pixels, width, leftIdx, topIdx, bottomExclusive)) {
            leftIdx++;
        }
        if (leftIdx >= width) {
            return CropRect.full();
        }

        int rightIdx = width - 1;
        while (rightIdx >= leftIdx && isDarkBarCol(pixels, width, rightIdx, topIdx, bottomExclusive)) {
            rightIdx--;
        }
        int rightExclusive = rightIdx + 1;
        float left = (float) leftIdx / (float) width;
        float right = (float) rightExclusive / (float) width;
        if (right - left < MIN_CONTENT_FRACTION) {
            return CropRect.full();
        }

        boolean hasSignificantTrim = top >= MIN_TRIM_FRACTION
                || (1f - bottom) >= MIN_TRIM_FRACTION
                || left >= MIN_TRIM_FRACTION
                || (1f - right) >= MIN_TRIM_FRACTION;
        if (!hasSignificantTrim) {
            return CropRect.full();
        }

        return new CropRect(left, top, right, bottom, true);
    }

    /**
     * Fast bitmap content-bounds scanner. Downscales large bitmaps to <= 256px max edge
     * before scanning pixels, and recycles any temporary scaled bitmap.
     */
    @NonNull
    public static CropRect detectContentBounds(@Nullable Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled()) {
            return CropRect.full();
        }
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        if (width < 4 || height < 4) {
            return CropRect.full();
        }

        Bitmap scanBitmap = bitmap;
        boolean ownsScanBitmap = false;
        int longestEdge = Math.max(width, height);
        if (longestEdge > SCAN_MAX_EDGE) {
            float scale = (float) SCAN_MAX_EDGE / (float) longestEdge;
            int scaledW = Math.max(4, Math.round(width * scale));
            int scaledH = Math.max(4, Math.round(height * scale));
            scanBitmap = Bitmap.createScaledBitmap(bitmap, scaledW, scaledH, true);
            ownsScanBitmap = scanBitmap != bitmap;
        }

        try {
            int sw = scanBitmap.getWidth();
            int sh = scanBitmap.getHeight();
            int[] pixels = new int[sw * sh];
            scanBitmap.getPixels(pixels, 0, sw, 0, 0, sw, sh);
            return detectContentBounds(pixels, sw, sh);
        } finally {
            if (ownsScanBitmap && scanBitmap != null && !scanBitmap.isRecycled()) {
                scanBitmap.recycle();
            }
        }
    }

    /**
     * Loads the source image with EXIF orientation applied (capped at 2048px longest edge),
     * crops the normalized {@code cropRect}, writes a quality-92 JPEG into the app's private
     * capture directory, recycles intermediate bitmaps, and returns a FileProvider Uri.
     */
    @NonNull
    public static Uri applyCropToPrivateFile(
            @NonNull Context context,
            @NonNull Uri sourceUri,
            @NonNull CropRect cropRect
    ) throws IOException {
        Bitmap decoded = MainMediaBitmapHelper.decodeScaledBitmap(context, sourceUri, MAX_CROP_EDGE);
        Bitmap oriented = null;
        Bitmap cropped = null;
        try {
            oriented = MainMediaBitmapHelper.applyExifRotation(context, sourceUri, decoded);
            if (oriented != decoded && !decoded.isRecycled()) {
                decoded.recycle();
            }
            decoded = null;

            int width = oriented.getWidth();
            int height = oriented.getHeight();
            if (width <= 0 || height <= 0) {
                throw new IOException("无法读取裁剪图片尺寸");
            }

            CropRect safeRect = cropRect != null ? cropRect : CropRect.full();
            int leftPx = clampInt(Math.round(safeRect.left * width), 0, Math.max(0, width - 1));
            int topPx = clampInt(Math.round(safeRect.top * height), 0, Math.max(0, height - 1));
            int rightPx = clampInt(Math.round(safeRect.right * width), leftPx + 1, width);
            int bottomPx = clampInt(Math.round(safeRect.bottom * height), topPx + 1, height);
            int cropW = Math.max(1, rightPx - leftPx);
            int cropH = Math.max(1, bottomPx - topPx);

            Bitmap outputBitmap;
            if (leftPx == 0 && topPx == 0 && cropW == width && cropH == height) {
                outputBitmap = oriented;
            } else {
                cropped = Bitmap.createBitmap(oriented, leftPx, topPx, cropW, cropH);
                outputBitmap = cropped;
            }

            File captureDir = MainMediaBitmapHelper.getPrivateCaptureDirectory(context);
            File targetFile = createUniqueCroppedFile(captureDir);
            try (FileOutputStream outputStream = new FileOutputStream(targetFile)) {
                boolean saved = outputBitmap.compress(Bitmap.CompressFormat.JPEG, CROP_JPEG_QUALITY, outputStream);
                outputStream.flush();
                if (!saved) {
                    MainMediaBitmapHelper.deleteFileQuietly(targetFile);
                    throw new IOException("裁剪图片编码失败");
                }
            } catch (IOException e) {
                MainMediaBitmapHelper.deleteFileQuietly(targetFile);
                throw e;
            }

            return FileProvider.getUriForFile(
                    context,
                    context.getPackageName() + ".fileprovider",
                    targetFile
            );
        } finally {
            if (cropped != null && cropped != oriented && !cropped.isRecycled()) {
                cropped.recycle();
            }
            if (oriented != null && !oriented.isRecycled()) {
                oriented.recycle();
            }
            if (decoded != null && !decoded.isRecycled()) {
                decoded.recycle();
            }
        }
    }

    @NonNull
    private static File createUniqueCroppedFile(@NonNull File captureDir) {
        long timestamp = System.currentTimeMillis();
        File candidate = new File(captureDir, "cropped_" + timestamp + ".jpg");
        int attempt = 1;
        while (candidate.exists() && attempt < 1000) {
            candidate = new File(captureDir, "cropped_" + (timestamp + attempt) + ".jpg");
            attempt++;
        }
        return candidate;
    }

    private static boolean isDarkBarRow(
            @NonNull int[] pixels,
            int width,
            int y,
            int xStart,
            int xEndExclusive
    ) {
        int count = xEndExclusive - xStart;
        if (count <= 0) {
            return false;
        }
        int rowOffset = y * width;
        double sumLuma = 0.0;
        double sumSqLuma = 0.0;
        double sumMaxChannel = 0.0;
        int brightPixels = 0;

        for (int x = xStart; x < xEndExclusive; x++) {
            int argb = pixels[rowOffset + x];
            int r = (argb >> 16) & 0xFF;
            int g = (argb >> 8) & 0xFF;
            int b = argb & 0xFF;
            double luma = 0.299 * r + 0.587 * g + 0.114 * b;
            sumLuma += luma;
            sumSqLuma += luma * luma;
            sumMaxChannel += Math.max(r, Math.max(g, b));
            if (luma > BRIGHT_PIXEL_LUMA_THRESHOLD) {
                brightPixels++;
            }
        }
        return isUniformDarkLine(sumLuma, sumSqLuma, sumMaxChannel, brightPixels, count);
    }

    private static boolean isDarkBarCol(
            @NonNull int[] pixels,
            int width,
            int x,
            int yStart,
            int yEndExclusive
    ) {
        int count = yEndExclusive - yStart;
        if (count <= 0) {
            return false;
        }
        double sumLuma = 0.0;
        double sumSqLuma = 0.0;
        double sumMaxChannel = 0.0;
        int brightPixels = 0;

        for (int y = yStart; y < yEndExclusive; y++) {
            int argb = pixels[y * width + x];
            int r = (argb >> 16) & 0xFF;
            int g = (argb >> 8) & 0xFF;
            int b = argb & 0xFF;
            double luma = 0.299 * r + 0.587 * g + 0.114 * b;
            sumLuma += luma;
            sumSqLuma += luma * luma;
            sumMaxChannel += Math.max(r, Math.max(g, b));
            if (luma > BRIGHT_PIXEL_LUMA_THRESHOLD) {
                brightPixels++;
            }
        }
        return isUniformDarkLine(sumLuma, sumSqLuma, sumMaxChannel, brightPixels, count);
    }

    private static boolean isUniformDarkLine(
            double sumLuma,
            double sumSqLuma,
            double sumMaxChannel,
            int brightPixels,
            int count
    ) {
        double meanLuma = sumLuma / count;
        if (meanLuma > MAX_BAR_LUMA_MEAN) {
            return false;
        }
        double meanMaxChannel = sumMaxChannel / count;
        if (meanMaxChannel > MAX_BAR_CHANNEL_MEAN) {
            return false;
        }
        if ((double) brightPixels / (double) count > MAX_BRIGHT_PIXEL_RATIO) {
            return false;
        }
        double variance = Math.max(0.0, (sumSqLuma / count) - (meanLuma * meanLuma));
        double std = Math.sqrt(variance);
        return std <= MAX_BAR_LUMA_STD;
    }

    private static float clampUnit(float value, float fallback) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return fallback;
        }
        return Math.max(0f, Math.min(1f, value));
    }

    private static int clampInt(int value, int min, int max) {
        if (max < min) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }
}
