package com.example.livecamera;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Pure on-device composition similarity analyzer ("机位同步率") and 5-color cinema palette
 * extractor ("电影帧色卡") for pilgrimage scene comparisons and souvenir postcards.
 */
public final class SceneCompositionAnalyzer {

    public static final int ANALYSIS_GRID_SIZE = 64;
    public static final int DEFAULT_PALETTE_SIZE = 5;
    private static final int SHIFT_STEP_PX = 4;

    public enum SyncTier {
        S("S级复刻", 85),
        A("A级同款", 72),
        B("B级留念", 55),
        C("自由构图", 0);

        @NonNull
        public final String label;
        public final int minScore;

        SyncTier(@NonNull String label, int minScore) {
            this.label = label;
            this.minScore = minScore;
        }
    }

    public static final class SyncAnalysis {
        public final int scorePercent;
        @NonNull
        public final SyncTier tier;
        @NonNull
        public final String gradeLabel;
        @NonNull
        public final String alignmentTip;
        public final float edgeSimilarity;
        public final float orientationSimilarity;
        public final float luminanceSimilarity;

        public SyncAnalysis(
                int scorePercent,
                @NonNull SyncTier tier,
                @NonNull String alignmentTip,
                float edgeSimilarity,
                float orientationSimilarity,
                float luminanceSimilarity
        ) {
            this.scorePercent = clampScore(scorePercent);
            this.tier = tier;
            this.gradeLabel = tier.label;
            this.alignmentTip = alignmentTip;
            this.edgeSimilarity = clampUnit(edgeSimilarity);
            this.orientationSimilarity = clampUnit(orientationSimilarity);
            this.luminanceSimilarity = clampUnit(luminanceSimilarity);
        }

        @NonNull
        public String formatBadgeText() {
            return "机位同步率 " + scorePercent + "% · " + gradeLabel;
        }
    }

    private static final class ColorBucket {
        long sumR;
        long sumG;
        long sumB;
        int count;

        int averageColor() {
            if (count <= 0) {
                return 0xFF5B6CFF;
            }
            int r = (int) Math.min(255L, Math.max(0L, Math.round((double) sumR / count)));
            int g = (int) Math.min(255L, Math.max(0L, Math.round((double) sumG / count)));
            int b = (int) Math.min(255L, Math.max(0L, Math.round((double) sumB / count)));
            return 0xFF000000 | (r << 16) | (g << 8) | b;
        }
    }

    private SceneCompositionAnalyzer() {
    }

    @NonNull
    public static SyncTier classifyTier(int scorePercent) {
        int clamped = clampScore(scorePercent);
        if (clamped >= SyncTier.S.minScore) {
            return SyncTier.S;
        }
        if (clamped >= SyncTier.A.minScore) {
            return SyncTier.A;
        }
        if (clamped >= SyncTier.B.minScore) {
            return SyncTier.B;
        }
        return SyncTier.C;
    }

    @NonNull
    public static SyncAnalysis analyzeBitmaps(
            @NonNull Bitmap animeBitmap,
            @NonNull Bitmap realBitmap,
            float realScale,
            float realOffsetXFraction,
            float realOffsetYFraction
    ) {
        int size = ANALYSIS_GRID_SIZE;
        Bitmap refSmall = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Bitmap realSmall = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        try {
            RectF rect = new RectF(0f, 0f, size, size);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

            Canvas refCanvas = new Canvas(refSmall);
            SceneCompareView.drawAlignedCenterCrop(refCanvas, animeBitmap, rect, 1f, 0f, 0f, paint);

            Canvas realCanvas = new Canvas(realSmall);
            SceneCompareView.drawAlignedCenterCrop(
                    realCanvas,
                    realBitmap,
                    rect,
                    realScale,
                    realOffsetXFraction,
                    realOffsetYFraction,
                    paint
            );

            int[] refPixels = new int[size * size];
            int[] realPixels = new int[size * size];
            refSmall.getPixels(refPixels, 0, size, 0, 0, size, size);
            realSmall.getPixels(realPixels, 0, size, 0, 0, size, size);
            return analyzeArgbArrays(refPixels, realPixels, size, size);
        } finally {
            refSmall.recycle();
            realSmall.recycle();
        }
    }

    /**
     * Pure-Java composition similarity scoring on two equal-sized ARGB pixel grids.
     * Combines Sobel edge magnitude correlation, 8x8 orientation histogram cosine similarity,
     * and 8x8 normalized luminance layout correlation so anime cel art and real photos
     * compare structurally without being penalized by lighting or color-style differences.
     */
    @NonNull
    public static SyncAnalysis analyzeArgbArrays(
            @Nullable int[] refArgb,
            @Nullable int[] realArgb,
            int width,
            int height
    ) {
        if (refArgb == null || realArgb == null || width < 8 || height < 8
                || refArgb.length < width * height || realArgb.length < width * height) {
            return new SyncAnalysis(0, SyncTier.C, "暂无法评估构图", 0f, 0f, 0f);
        }

        float[] refLum = toLuminance(refArgb, width, height);
        float[] realLum = toLuminance(realArgb, width, height);

        if (Arrays.equals(refArgb, realArgb)) {
            return new SyncAnalysis(99, SyncTier.S, "构图完全重合，可直接导出成片", 1f, 1f, 1f);
        }

        float[] refEdge = new float[width * height];
        float[] realEdge = new float[width * height];
        float[] refHist = new float[8 * 8 * 4];
        float[] realHist = new float[8 * 8 * 4];

        computeEdgeFeatures(refLum, width, height, refEdge, refHist);
        computeEdgeFeatures(realLum, width, height, realEdge, realHist);

        float edgeSim = computePearsonNormalized(refEdge, realEdge, 0, 0, width, height);
        float orientSim = computeCosineSimilarity(refHist, realHist);
        float lumSim = computeBlockLuminanceSimilarity(refLum, realLum, width, height);

        float combined = 0.42f * edgeSim + 0.36f * orientSim + 0.22f * lumSim;
        int scorePercent = mapCombinedToScore(combined, edgeSim, orientSim, lumSim);
        SyncTier tier = classifyTier(scorePercent);
        String tip = resolveAlignmentTip(refEdge, realEdge, width, height, edgeSim, tier);

        return new SyncAnalysis(scorePercent, tier, tip, edgeSim, orientSim, lumSim);
    }

    /**
     * Extracts a harmonious 5-color cinema palette from one or two bitmaps (e.g., anime + real).
     */
    @NonNull
    public static int[] extractCinemaPalette(
            @Nullable Bitmap primaryBitmap,
            @Nullable Bitmap secondaryBitmap
    ) {
        return extractCinemaPalette(primaryBitmap, secondaryBitmap, DEFAULT_PALETTE_SIZE);
    }

    @NonNull
    public static int[] extractCinemaPalette(
            @Nullable Bitmap primaryBitmap,
            @Nullable Bitmap secondaryBitmap,
            int targetCount
    ) {
        int safeCount = Math.max(1, Math.min(8, targetCount));
        int[] primarySample = sampleBitmapPixels(primaryBitmap, 48);
        int[] secondarySample = sampleBitmapPixels(secondaryBitmap, 40);

        int totalLen = primarySample.length + secondarySample.length;
        if (totalLen == 0) {
            return fallbackPalette(safeCount);
        }
        int[] combined = new int[totalLen];
        System.arraycopy(primarySample, 0, combined, 0, primarySample.length);
        System.arraycopy(secondarySample, 0, combined, primarySample.length, secondarySample.length);
        return extractCinemaPaletteFromPixels(combined, safeCount);
    }

    /**
     * Pure-Java 12-bit quantized palette extractor that balances color dominance, visual
     * distinctness, and smooth luminance ordering from deep anchor tone to highlight.
     */
    @NonNull
    public static int[] extractCinemaPaletteFromPixels(@Nullable int[] argbPixels, int targetCount) {
        int safeCount = Math.max(1, Math.min(8, targetCount));
        if (argbPixels == null || argbPixels.length == 0) {
            return fallbackPalette(safeCount);
        }

        ColorBucket[] buckets = new ColorBucket[4096];
        int validPixels = 0;
        for (int pixel : argbPixels) {
            int alpha = (pixel >>> 24) & 0xFF;
            if (alpha < 128) {
                continue;
            }
            int r = (pixel >>> 16) & 0xFF;
            int g = (pixel >>> 8) & 0xFF;
            int b = pixel & 0xFF;
            int key = ((r >> 4) << 8) | ((g >> 4) << 4) | (b >> 4);
            ColorBucket bucket = buckets[key];
            if (bucket == null) {
                bucket = new ColorBucket();
                buckets[key] = bucket;
            }
            bucket.sumR += r;
            bucket.sumG += g;
            bucket.sumB += b;
            bucket.count++;
            validPixels++;
        }

        if (validPixels == 0) {
            return fallbackPalette(safeCount);
        }

        List<ColorBucket> populated = new ArrayList<>();
        for (ColorBucket bucket : buckets) {
            if (bucket != null && bucket.count > 0) {
                populated.add(bucket);
            }
        }
        if (populated.isEmpty()) {
            return fallbackPalette(safeCount);
        }

        // Rank buckets by prominence with a mild chroma bonus so accent tones survive large neutral skies.
        final int totalValidPixels = validPixels;
        Collections.sort(populated, (a, b) -> Float.compare(
                bucketImportance(b, totalValidPixels),
                bucketImportance(a, totalValidPixels)
        ));

        List<Integer> selected = new ArrayList<>(safeCount);
        int candidateLimit = Math.min(populated.size(), 96);
        int[] candidateColors = new int[candidateLimit];
        float[] candidateWeights = new float[candidateLimit];
        for (int i = 0; i < candidateLimit; i++) {
            ColorBucket bucket = populated.get(i);
            candidateColors[i] = bucket.averageColor();
            candidateWeights[i] = bucketImportance(bucket, validPixels);
        }

        // Pick top-ranked color first, then greedily pick colors with strong prominence + RGB separation.
        selected.add(candidateColors[0]);
        float minDistanceSq = 58f * 58f;
        for (int pass = 0; pass < 3 && selected.size() < safeCount; pass++) {
            float threshold = pass == 0 ? minDistanceSq : (pass == 1 ? 30f * 30f : 10f * 10f);
            while (selected.size() < safeCount) {
                int bestIdx = -1;
                float bestScore = -1f;
                for (int i = 0; i < candidateLimit; i++) {
                    int candidate = candidateColors[i];
                    float nearestDistSq = Float.MAX_VALUE;
                    for (int existing : selected) {
                        float d = colorDistanceSq(candidate, existing);
                        if (d < nearestDistSq) {
                            nearestDistSq = d;
                        }
                    }
                    if (nearestDistSq < threshold) {
                        continue;
                    }
                    float diversityBoost = (float) Math.sqrt(Math.min(nearestDistSq, 180f * 180f)) / 180f;
                    float combinedScore = candidateWeights[i] * (0.45f + 0.55f * diversityBoost);
                    if (combinedScore > bestScore) {
                        bestScore = combinedScore;
                        bestIdx = i;
                    }
                }
                if (bestIdx < 0) {
                    break;
                }
                selected.add(candidateColors[bestIdx]);
            }
        }

        // If source image is monochrome / flat, synthesize subtle tonal variations around the anchor color.
        int anchor = selected.get(0);
        int padIndex = 0;
        float[] padFactors = {0.72f, 0.86f, 1.14f, 1.28f, 0.60f, 1.40f};
        while (selected.size() < safeCount) {
            float factor = padFactors[padIndex % padFactors.length];
            selected.add(scaleRgbLuminance(anchor, factor));
            padIndex++;
        }

        // Sort swatches smoothly from deep anchor to luminous highlight like a cinema color strip.
        Collections.sort(selected, (c1, c2) -> Float.compare(relativeLuminance(c1), relativeLuminance(c2)));

        int[] result = new int[safeCount];
        for (int i = 0; i < safeCount; i++) {
            result[i] = selected.get(i) | 0xFF000000;
        }
        return result;
    }

    @NonNull
    public static String toHexColor(int argb) {
        return String.format(Locale.US, "#%06X", argb & 0x00FFFFFF);
    }

    private static int[] sampleBitmapPixels(@Nullable Bitmap bitmap, int maxDim) {
        if (bitmap == null || bitmap.isRecycled() || bitmap.getWidth() <= 0 || bitmap.getHeight() <= 0) {
            return new int[0];
        }
        int bw = bitmap.getWidth();
        int bh = bitmap.getHeight();
        int targetW;
        int targetH;
        if (bw >= bh) {
            targetW = Math.min(bw, maxDim);
            targetH = Math.max(1, Math.round(targetW * ((float) bh / bw)));
        } else {
            targetH = Math.min(bh, maxDim);
            targetW = Math.max(1, Math.round(targetH * ((float) bw / bh)));
        }
        Bitmap scaled = (targetW == bw && targetH == bh)
                ? bitmap
                : Bitmap.createScaledBitmap(bitmap, targetW, targetH, true);
        try {
            int[] pixels = new int[targetW * targetH];
            scaled.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH);
            return pixels;
        } finally {
            if (scaled != bitmap && !scaled.isRecycled()) {
                scaled.recycle();
            }
        }
    }

    private static float[] toLuminance(@NonNull int[] argb, int width, int height) {
        int len = width * height;
        float[] lum = new float[len];
        for (int i = 0; i < len; i++) {
            int p = argb[i];
            int r = (p >>> 16) & 0xFF;
            int g = (p >>> 8) & 0xFF;
            int b = p & 0xFF;
            lum[i] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f;
        }
        return lum;
    }

    private static void computeEdgeFeatures(
            @NonNull float[] lum,
            int width,
            int height,
            @NonNull float[] edgeOut,
            @NonNull float[] histOut
    ) {
        Arrays.fill(edgeOut, 0f);
        Arrays.fill(histOut, 0f);
        for (int y = 1; y < height - 1; y++) {
            int row = y * width;
            int cellY = Math.min(7, (y * 8) / height);
            for (int x = 1; x < width - 1; x++) {
                float tl = lum[row - width + x - 1];
                float tc = lum[row - width + x];
                float tr = lum[row - width + x + 1];
                float ml = lum[row + x - 1];
                float mr = lum[row + x + 1];
                float bl = lum[row + width + x - 1];
                float bc = lum[row + width + x];
                float br = lum[row + width + x + 1];

                float gx = -tl + tr - 2f * ml + 2f * mr - bl + br;
                float gy = -tl - 2f * tc - tr + bl + 2f * bc + br;
                float mag = (float) Math.sqrt(gx * gx + gy * gy);
                edgeOut[row + x] = mag;

                if (mag > 0.04f) {
                    double angle = Math.atan2(gy, gx);
                    if (angle < 0.0) {
                        angle += Math.PI;
                    }
                    int bin = Math.min(3, (int) ((angle / Math.PI) * 4.0));
                    int cellX = Math.min(7, (x * 8) / width);
                    histOut[((cellY * 8 + cellX) * 4) + bin] += mag;
                }
            }
        }
    }

    private static float computePearsonNormalized(
            @NonNull float[] a,
            @NonNull float[] b,
            int dx,
            int dy,
            int width,
            int height
    ) {
        int startX = Math.max(1, 1 - dx);
        int endX = Math.min(width - 1, width - 1 - dx);
        int startY = Math.max(1, 1 - dy);
        int endY = Math.min(height - 1, height - 1 - dy);
        int count = 0;
        double sumA = 0.0;
        double sumB = 0.0;
        for (int y = startY; y < endY; y++) {
            int rowA = y * width;
            int rowB = (y + dy) * width;
            for (int x = startX; x < endX; x++) {
                sumA += a[rowA + x];
                sumB += b[rowB + x + dx];
                count++;
            }
        }
        if (count < 16) {
            return 0f;
        }
        double meanA = sumA / count;
        double meanB = sumB / count;
        double cov = 0.0;
        double varA = 0.0;
        double varB = 0.0;
        for (int y = startY; y < endY; y++) {
            int rowA = y * width;
            int rowB = (y + dy) * width;
            for (int x = startX; x < endX; x++) {
                double da = a[rowA + x] - meanA;
                double db = b[rowB + x + dx] - meanB;
                cov += da * db;
                varA += da * da;
                varB += db * db;
            }
        }
        double denom = Math.sqrt(varA * varB);
        if (denom < 1e-8) {
            // Both flat uniform frames match structurally only if both have near-zero energy.
            return (varA < 1e-8 && varB < 1e-8) ? 0.5f : 0f;
        }
        double corr = cov / denom;
        return clampUnit((float) ((corr + 1.0) * 0.5));
    }

    private static float computeCosineSimilarity(@NonNull float[] a, @NonNull float[] b) {
        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        int len = Math.min(a.length, b.length);
        for (int i = 0; i < len; i++) {
            dot += (double) a[i] * b[i];
            normA += (double) a[i] * a[i];
            normB += (double) b[i] * b[i];
        }
        double denom = Math.sqrt(normA * normB);
        if (denom < 1e-8) {
            return (normA < 1e-8 && normB < 1e-8) ? 0.5f : 0f;
        }
        return clampUnit((float) (dot / denom));
    }

    private static float computeBlockLuminanceSimilarity(
            @NonNull float[] refLum,
            @NonNull float[] realLum,
            int width,
            int height
    ) {
        float[] refBlocks = new float[64];
        float[] realBlocks = new float[64];
        int[] blockCounts = new int[64];
        for (int y = 0; y < height; y++) {
            int by = Math.min(7, (y * 8) / height);
            int row = y * width;
            for (int x = 0; x < width; x++) {
                int bx = Math.min(7, (x * 8) / width);
                int idx = by * 8 + bx;
                refBlocks[idx] += refLum[row + x];
                realBlocks[idx] += realLum[row + x];
                blockCounts[idx]++;
            }
        }
        double meanA = 0.0;
        double meanB = 0.0;
        for (int i = 0; i < 64; i++) {
            if (blockCounts[i] > 0) {
                refBlocks[i] /= blockCounts[i];
                realBlocks[i] /= blockCounts[i];
            }
            meanA += refBlocks[i];
            meanB += realBlocks[i];
        }
        meanA /= 64.0;
        meanB /= 64.0;
        double cov = 0.0;
        double varA = 0.0;
        double varB = 0.0;
        for (int i = 0; i < 64; i++) {
            double da = refBlocks[i] - meanA;
            double db = realBlocks[i] - meanB;
            cov += da * db;
            varA += da * da;
            varB += db * db;
        }
        double denom = Math.sqrt(varA * varB);
        if (denom < 1e-8) {
            return (varA < 1e-8 && varB < 1e-8) ? 0.5f : 0f;
        }
        return clampUnit((float) (((cov / denom) + 1.0) * 0.5));
    }

    private static int mapCombinedToScore(
            float combined,
            float edgeSim,
            float orientSim,
            float lumSim
    ) {
        // Real-world anime vs photo pairs typically score 0.42-0.88 on raw edge+orientation metrics,
        // while mismatched scenes sit around 0.20-0.44. Map smoothly into an intuitive 15..99 scale.
        if (edgeSim > 0.985f && orientSim > 0.985f && lumSim > 0.985f) {
            return 99;
        }
        float normalized = (combined - 0.26f) / 0.66f;
        float curved = (float) Math.pow(clampUnit(normalized), 0.85);
        int score = Math.round(18f + curved * 80f);
        return clampScore(score);
    }

    @NonNull
    private static String resolveAlignmentTip(
            @NonNull float[] refEdge,
            @NonNull float[] realEdge,
            int width,
            int height,
            float baseEdgeSim,
            @NonNull SyncTier tier
    ) {
        int[][] probes = {
                {SHIFT_STEP_PX, 0},
                {-SHIFT_STEP_PX, 0},
                {0, SHIFT_STEP_PX},
                {0, -SHIFT_STEP_PX}
        };
        int bestDx = 0;
        int bestDy = 0;
        float bestSim = baseEdgeSim;
        for (int[] probe : probes) {
            float candidate = computePearsonNormalized(refEdge, realEdge, probe[0], probe[1], width, height);
            if (candidate > bestSim + 0.035f) {
                bestSim = candidate;
                bestDx = probe[0];
                bestDy = probe[1];
            }
        }
        if (bestDx > 0) {
            return "实拍略偏右，双指微向左移更贴合";
        }
        if (bestDx < 0) {
            return "实拍略偏左，双指微向右移更贴合";
        }
        if (bestDy > 0) {
            return "实拍略偏下，双指微向上移更贴合";
        }
        if (bestDy < 0) {
            return "实拍略偏上，双指微向下移更贴合";
        }
        if (tier == SyncTier.S) {
            return "构图高度吻合，可直接导出拉帘成片";
        }
        if (tier == SyncTier.A) {
            return "主景比例很接近，可轻调缩放冲击 S 级";
        }
        if (tier == SyncTier.B) {
            return "可双指缩放并微调画面，对齐核心建筑线";
        }
        return "视角差异较大，可用叠图实拍校准机位";
    }

    private static float bucketImportance(@NonNull ColorBucket bucket, int totalPixels) {
        float freq = (float) bucket.count / Math.max(1, totalPixels);
        int c = bucket.averageColor();
        int r = (c >>> 16) & 0xFF;
        int g = (c >>> 8) & 0xFF;
        int b = c & 0xFF;
        int maxC = Math.max(r, Math.max(g, b));
        int minC = Math.min(r, Math.min(g, b));
        float sat = maxC == 0 ? 0f : (float) (maxC - minC) / maxC;
        return freq * (0.70f + 0.65f * sat);
    }

    private static float colorDistanceSq(int c1, int c2) {
        int dr = ((c1 >>> 16) & 0xFF) - ((c2 >>> 16) & 0xFF);
        int dg = ((c1 >>> 8) & 0xFF) - ((c2 >>> 8) & 0xFF);
        int db = (c1 & 0xFF) - (c2 & 0xFF);
        return dr * dr * 0.299f + dg * dg * 0.587f + db * db * 0.114f + (dr * dr + dg * dg + db * db) * 0.35f;
    }

    private static float relativeLuminance(int argb) {
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        return 0.2126f * r + 0.7152f * g + 0.0722f * b;
    }

    private static int scaleRgbLuminance(int argb, float factor) {
        int r = Math.min(255, Math.max(0, Math.round(((argb >>> 16) & 0xFF) * factor)));
        int g = Math.min(255, Math.max(0, Math.round(((argb >>> 8) & 0xFF) * factor)));
        int b = Math.min(255, Math.max(0, Math.round((argb & 0xFF) * factor)));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    @NonNull
    private static int[] fallbackPalette(int count) {
        int[] defaults = {
                0xFF28355C,
                0xFF5B6CFF,
                0xFF8AA8FF,
                0xFFFF88B5,
                0xFFEAF0FF
        };
        int[] out = new int[count];
        for (int i = 0; i < count; i++) {
            out[i] = defaults[i % defaults.length];
        }
        return out;
    }

    private static int clampScore(int value) {
        return Math.max(0, Math.min(99, value));
    }

    private static float clampUnit(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return 0f;
        }
        return Math.max(0f, Math.min(1f, value));
    }
}
