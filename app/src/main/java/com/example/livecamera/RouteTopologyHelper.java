package com.example.livecamera;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Pure geographic / Web Mercator & stepped journey route topology layout engine and shared
 * Clear-Sky Journal Canvas renderer used by both interactive views and 1080px long-image exports.
 */
public final class RouteTopologyHelper {

    public static final int MAX_DISPLAY_NODES = 16;

    private static final double MIN_GEO_SPAN_METERS = 35.0;
    private static final int SERPENTINE_MAX_COLS = 4;

    private static final int MIN_MAP_ZOOM = 4;
    private static final int MAX_MAP_ZOOM = 16;
    private static final double MAX_MERCATOR_LAT = 85.05112878;
    private static final double EQUATOR_METERS_PER_PX_Z0 = 156543.03392;

    private static final float NODE_MIN_NORM_X = 0.10f;
    private static final float NODE_MAX_NORM_X = 0.90f;
    private static final float NODE_MIN_NORM_Y = 0.18f;
    private static final float NODE_MAX_NORM_Y = 0.82f;

    private static final float GEO_LEFT = 0.13f;
    private static final float GEO_RIGHT = 0.87f;
    private static final float GEO_TOP = 0.20f;
    private static final float GEO_BOTTOM = 0.80f;

    private static final float VIEWPORT_FIT_LEFT = 0.14f;
    private static final float VIEWPORT_FIT_RIGHT = 0.86f;
    private static final float VIEWPORT_FIT_TOP = 0.22f;
    private static final float VIEWPORT_FIT_BOTTOM = 0.80f;

    private static final float SERP_LEFT = 0.14f;
    private static final float SERP_RIGHT = 0.86f;
    private static final float SERP_TOP = 0.22f;
    private static final float SERP_BOTTOM = 0.78f;

    private static final int COLOR_EMERALD = 0xFF10B981;
    private static final int COLOR_EMERALD_HIGHLIGHT = 0xFF34D399;
    private static final int COLOR_SKY_BLUE = 0xFF2563EB;
    private static final int COLOR_SKY_BLUE_HIGHLIGHT = 0xFF60A5FA;
    private static final int COLOR_COMPASS_NORTH = 0xFFEF4444;
    private static final int COLOR_WHITE = 0xFFFFFFFF;
    private static final int COLOR_DARK_SLATE = 0xFF0F172A;

    private static final double[] NICE_SCALE_METERS = new double[] {
            10.0, 20.0, 50.0, 100.0, 200.0, 500.0,
            1000.0, 2000.0, 5000.0, 10000.0, 20000.0, 50000.0,
            100000.0, 200000.0, 500000.0, 1000000.0
    };

    private RouteTopologyHelper() {
    }

    public static final class TopologyStop {
        public final String id;
        public final String label;
        public final String sublabel;
        public final double latitude;
        public final double longitude;
        public final boolean hasCoordinates;
        public final boolean completed;
        public final long timestampMs;

        public TopologyStop(
                @Nullable String id,
                @Nullable String label,
                @Nullable String sublabel,
                double latitude,
                double longitude,
                boolean hasCoordinates,
                boolean completed,
                long timestampMs
        ) {
            this.id = safeTrim(id);
            this.label = safeTrim(label);
            this.sublabel = safeTrim(sublabel);
            this.latitude = latitude;
            this.longitude = longitude;
            this.hasCoordinates = hasCoordinates
                    && PhotoExifMetadataHelper.isValidCoordinate(latitude, longitude);
            this.completed = completed;
            this.timestampMs = timestampMs;
        }
    }

    public static final class PositionedNode {
        public final int index;
        public final int displayNumber;
        public final TopologyStop stop;
        public final float normX;
        public final float normY;

        public PositionedNode(
                int index,
                int displayNumber,
                @NonNull TopologyStop stop,
                float normX,
                float normY
        ) {
            this.index = index;
            this.displayNumber = displayNumber;
            this.stop = stop;
            this.normX = clamp(normX, NODE_MIN_NORM_X, NODE_MAX_NORM_X);
            this.normY = clamp(normY, NODE_MIN_NORM_Y, NODE_MAX_NORM_Y);
        }
    }

    public static final class TopologyModel {
        public final List<PositionedNode> nodes;
        public final boolean isGeographic;
        public final double totalRouteKm;
        public final int completedCount;
        public final int totalCount;
        public final String modeBadgeText;
        public final String spanBadgeText;

        public TopologyModel(
                @Nullable List<PositionedNode> nodes,
                boolean isGeographic,
                double totalRouteKm,
                int completedCount,
                int totalCount,
                @Nullable String modeBadgeText,
                @Nullable String spanBadgeText
        ) {
            this.nodes = nodes == null || nodes.isEmpty()
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(nodes));
            this.isGeographic = isGeographic;
            this.totalRouteKm = Math.max(0.0, totalRouteKm);
            this.completedCount = Math.max(0, completedCount);
            this.totalCount = Math.max(0, totalCount);
            this.modeBadgeText = isBlank(modeBadgeText)
                    ? (isGeographic ? "地理拓扑" : "足迹脉络")
                    : modeBadgeText.trim();
            this.spanBadgeText = isBlank(spanBadgeText)
                    ? ("共 " + Math.max(0, totalCount) + " 站")
                    : spanBadgeText.trim();
        }

        public boolean isEmpty() {
            return nodes.isEmpty();
        }
    }

    /**
     * Exact 1:1 Web Mercator (EPSG:3857) viewport describing the canvas projection and exact
     * screen coordinates for every stop in a geographic {@link TopologyModel}.
     */
    public static final class MapViewport {
        public final int zoom;
        public final double centerWorldX;
        public final double centerWorldY;
        public final double centerLat;
        public final boolean useGcj02Tiles;
        public final double metersPerPixel;
        public final float[] nodeScreenX;
        public final float[] nodeScreenY;

        public MapViewport(
                int zoom,
                double centerWorldX,
                double centerWorldY,
                double centerLat,
                boolean useGcj02Tiles,
                double metersPerPixel,
                @NonNull float[] nodeScreenX,
                @NonNull float[] nodeScreenY
        ) {
            this.zoom = zoom;
            this.centerWorldX = centerWorldX;
            this.centerWorldY = centerWorldY;
            this.centerLat = centerLat;
            this.useGcj02Tiles = useGcj02Tiles;
            this.metersPerPixel = metersPerPixel;
            this.nodeScreenX = nodeScreenX;
            this.nodeScreenY = nodeScreenY;
        }
    }

    @NonNull
    public static TopologyModel buildModel(@Nullable List<TopologyStop> rawStops) {
        if (rawStops == null || rawStops.isEmpty()) {
            return emptyModel();
        }

        List<TopologyStop> validStops = new ArrayList<>(rawStops.size());
        int completedCount = 0;
        for (TopologyStop stop : rawStops) {
            if (stop == null) {
                continue;
            }
            validStops.add(stop);
            if (stop.completed) {
                completedCount++;
            }
        }

        int totalCount = validStops.size();
        if (totalCount == 0) {
            return emptyModel();
        }

        int[] sampledIndices = sampleIndices(totalCount, MAX_DISPLAY_NODES);
        int displayCount = sampledIndices.length;
        List<TopologyStop> sampledStops = new ArrayList<>(displayCount);
        for (int origIdx : sampledIndices) {
            sampledStops.add(validStops.get(origIdx));
        }

        boolean[] sampledHasGeo = new boolean[displayCount];
        int geoCount = 0;
        double minLat = Double.POSITIVE_INFINITY;
        double maxLat = Double.NEGATIVE_INFINITY;
        double minLng = Double.POSITIVE_INFINITY;
        double maxLng = Double.NEGATIVE_INFINITY;
        double sumLat = 0.0;

        for (int i = 0; i < displayCount; i++) {
            TopologyStop stop = sampledStops.get(i);
            if (hasValidCoordinates(stop)) {
                sampledHasGeo[i] = true;
                geoCount++;
                minLat = Math.min(minLat, stop.latitude);
                maxLat = Math.max(maxLat, stop.latitude);
                minLng = Math.min(minLng, stop.longitude);
                maxLng = Math.max(maxLng, stop.longitude);
                sumLat += stop.latitude;
            }
        }

        boolean useGeographic = false;
        if (geoCount >= 2) {
            double bboxSpanMeters = PhotoExifMetadataHelper.haversineMeters(
                    minLat, minLng, maxLat, maxLng
            );
            useGeographic = Double.isFinite(bboxSpanMeters) && bboxSpanMeters > MIN_GEO_SPAN_METERS;
        }

        float[] normXs = new float[displayCount];
        float[] normYs = new float[displayCount];

        if (useGeographic) {
            projectGeographicCoordinates(
                    sampledStops,
                    sampledHasGeo,
                    geoCount,
                    sumLat / geoCount,
                    normXs,
                    normYs
            );
            double totalRouteMeters = computeSequentialRouteMeters(validStops);
            double totalRouteKm = totalRouteMeters / 1000.0;
            String spanBadgeText = totalRouteKm < 1.0
                    ? String.format(Locale.CHINA, "跨度 %.0f m", totalRouteMeters)
                    : String.format(Locale.CHINA, "全程 %.1f km", totalRouteKm);

            List<PositionedNode> nodes = new ArrayList<>(displayCount);
            for (int i = 0; i < displayCount; i++) {
                nodes.add(new PositionedNode(
                        i,
                        sampledIndices[i] + 1,
                        sampledStops.get(i),
                        normXs[i],
                        normYs[i]
                ));
            }
            return new TopologyModel(
                    nodes,
                    true,
                    totalRouteKm,
                    completedCount,
                    totalCount,
                    "地理拓扑",
                    spanBadgeText
            );
        }

        layoutSerpentineCoordinates(displayCount, normXs, normYs);
        List<PositionedNode> nodes = new ArrayList<>(displayCount);
        for (int i = 0; i < displayCount; i++) {
            nodes.add(new PositionedNode(
                    i,
                    sampledIndices[i] + 1,
                    sampledStops.get(i),
                    normXs[i],
                    normYs[i]
            ));
        }
        return new TopologyModel(
                nodes,
                false,
                0.0,
                completedCount,
                totalCount,
                "足迹脉络",
                "共 " + totalCount + " 站"
        );
    }

    /**
     * Computes an exact 1:1 Web Mercator (EPSG:3857) viewport for a geographic topology model
     * on a canvas of size {@code (width, height)} without horizontal or vertical aspect distortion.
     */
    @Nullable
    public static MapViewport computeWebMercatorViewport(
            @Nullable TopologyModel model,
            float width,
            float height
    ) {
        if (model == null
                || model.isEmpty()
                || !model.isGeographic
                || width <= 0f
                || height <= 0f
                || Float.isNaN(width)
                || Float.isNaN(height)
                || Float.isInfinite(width)
                || Float.isInfinite(height)) {
            return null;
        }

        List<PositionedNode> nodes = model.nodes;
        int count = nodes.size();
        boolean[] hasGeo = new boolean[count];
        int geoCount = 0;
        double sumLat = 0.0;
        double sumLng = 0.0;

        for (int i = 0; i < count; i++) {
            TopologyStop stop = nodes.get(i).stop;
            if (hasValidCoordinates(stop)) {
                hasGeo[i] = true;
                geoCount++;
                sumLat += stop.latitude;
                sumLng += stop.longitude;
            }
        }
        if (geoCount == 0) {
            return null;
        }

        double meanLat = sumLat / geoCount;
        double meanLng = sumLng / geoCount;
        boolean useGcj02Tiles = RouteMapTileLoader.isInMainlandChina(meanLat, meanLng);

        double[] worldX = new double[count];
        double[] worldY = new double[count];
        double minWorldX = Double.POSITIVE_INFINITY;
        double maxWorldX = Double.NEGATIVE_INFINITY;
        double minWorldY = Double.POSITIVE_INFINITY;
        double maxWorldY = Double.NEGATIVE_INFINITY;

        for (int i = 0; i < count; i++) {
            if (!hasGeo[i]) {
                continue;
            }
            TopologyStop stop = nodes.get(i).stop;
            double projLat = stop.latitude;
            double projLng = stop.longitude;
            if (useGcj02Tiles) {
                double[] gcj = RouteMapTileLoader.wgs84ToGcj02(projLat, projLng);
                projLat = gcj[0];
                projLng = gcj[1];
            }
            double wx = lngToWebMercatorX(projLng);
            double wy = latToWebMercatorY(projLat);
            worldX[i] = wx;
            worldY[i] = wy;
            minWorldX = Math.min(minWorldX, wx);
            maxWorldX = Math.max(maxWorldX, wx);
            minWorldY = Math.min(minWorldY, wy);
            maxWorldY = Math.max(maxWorldY, wy);
        }

        double spanWorldX = Math.max(0.0, maxWorldX - minWorldX);
        double spanWorldY = Math.max(0.0, maxWorldY - minWorldY);
        double availW = (VIEWPORT_FIT_RIGHT - VIEWPORT_FIT_LEFT) * width;
        double availH = (VIEWPORT_FIT_BOTTOM - VIEWPORT_FIT_TOP) * height;

        int chosenZoom = MIN_MAP_ZOOM;
        for (int z = MAX_MAP_ZOOM; z >= MIN_MAP_ZOOM; z--) {
            double candidateWorldSize = 256.0 * Math.pow(2.0, z);
            if (spanWorldX * candidateWorldSize <= availW + 1e-6
                    && spanWorldY * candidateWorldSize <= availH + 1e-6) {
                chosenZoom = z;
                break;
            }
        }

        double worldSizePx = 256.0 * Math.pow(2.0, chosenZoom);
        double midWorldX = (minWorldX + maxWorldX) * 0.5;
        double midWorldY = (minWorldY + maxWorldY) * 0.5;

        // Place bounding-box center at horizontal 50% and vertical 51% (center of [22%..80%])
        double targetCenterYFraction = (VIEWPORT_FIT_TOP + VIEWPORT_FIT_BOTTOM) * 0.5;
        double verticalShiftPx = (targetCenterYFraction - 0.5) * height;
        double centerWorldX = midWorldX;
        double centerWorldY = clampDouble(midWorldY - verticalShiftPx / worldSizePx, 0.0, 1.0);
        double centerLat = webMercatorYToLat(centerWorldY);
        double metersPerPixel = EQUATOR_METERS_PER_PX_Z0
                * Math.max(0.01, Math.cos(Math.toRadians(centerLat)))
                / Math.pow(2.0, chosenZoom);

        float[] screenX = new float[count];
        float[] screenY = new float[count];
        for (int i = 0; i < count; i++) {
            if (hasGeo[i]) {
                screenX[i] = (float) (width * 0.5 + (worldX[i] - centerWorldX) * worldSizePx);
                screenY[i] = (float) (height * 0.5 + (worldY[i] - centerWorldY) * worldSizePx);
            }
        }

        // Gently separate virtually identical duplicate coordinates (< 5px apart) so pins stay tappable
        for (int i = 1; i < count; i++) {
            if (!hasGeo[i]) {
                continue;
            }
            for (int j = 0; j < i; j++) {
                if (!hasGeo[j]) {
                    continue;
                }
                float dx = screenX[i] - screenX[j];
                float dy = screenY[i] - screenY[j];
                if (dx * dx + dy * dy < 25f) {
                    double angle = i * 1.25;
                    float nudge = Math.max(8f, Math.min(width, height) * 0.032f);
                    screenX[i] = clamp(
                            screenX[i] + (float) (Math.cos(angle) * nudge),
                            width * 0.08f,
                            width * 0.92f
                    );
                    screenY[i] = clamp(
                            screenY[i] + (float) (Math.sin(angle) * nudge),
                            height * 0.16f,
                            height * 0.86f
                    );
                }
            }
        }

        if (geoCount < count) {
            interpolateUnlocatedScreenCoords(hasGeo, width, height, screenX, screenY);
        }

        return new MapViewport(
                chosenZoom,
                centerWorldX,
                centerWorldY,
                centerLat,
                useGcj02Tiles,
                metersPerPixel,
                screenX,
                screenY
        );
    }

    public static void drawTopologyOnCanvas(
            @NonNull Canvas canvas,
            float width,
            float height,
            @Nullable TopologyModel model,
            @NonNull AppThemeStyler.Palette palette,
            int selectedNodeIndex,
            float density
    ) {
        drawTopologyOnCanvas(
                canvas,
                width,
                height,
                model,
                palette,
                selectedNodeIndex,
                density,
                null,
                null
        );
    }

    public static void drawTopologyOnCanvas(
            @NonNull Canvas canvas,
            float width,
            float height,
            @Nullable TopologyModel model,
            @NonNull AppThemeStyler.Palette palette,
            int selectedNodeIndex,
            float density,
            @Nullable Bitmap mapBackdrop,
            @Nullable String attributionText
    ) {
        if (canvas == null || width <= 0f || height <= 0f || Float.isNaN(width) || Float.isNaN(height)) {
            return;
        }
        if (palette == null) {
            palette = AppThemeStyler.paletteForKey(AppThemeStyler.THEME_DEFAULT);
        }

        float safeDensity = (Float.isNaN(density) || density <= 0f) ? 1f : density;
        float maxFitDensity = Math.min(width / 290f, height / 168f);
        float u = Math.max(0.75f, Math.min(safeDensity, Math.max(1f, maxFitDensity)));

        float borderWidth = Math.max(1f, 1f * u);
        float halfBorder = borderWidth * 0.5f;
        float cornerRadius = 18f * u;
        RectF cardRect = new RectF(halfBorder, halfBorder, width - halfBorder, height - halfBorder);

        boolean hasModel = model != null && !model.isEmpty();
        MapViewport viewport = (hasModel && model.isGeographic)
                ? computeWebMercatorViewport(model, width, height)
                : null;
        boolean isGeoMode = hasModel && model.isGeographic && viewport != null;
        boolean hasRealMap = isGeoMode && mapBackdrop != null && !mapBackdrop.isRecycled();

        int saveCount = canvas.save();
        Path clipPath = new Path();
        clipPath.addRoundRect(cardRect, cornerRadius, cornerRadius, Path.Direction.CW);
        canvas.clipPath(clipPath);

        // 1. Backdrop layer
        if (isGeoMode) {
            if (hasRealMap) {
                drawRealMapBackdrop(canvas, cardRect, mapBackdrop, palette, u);
            } else {
                drawOfflineTopographicBackdrop(canvas, cardRect, width, height, viewport, palette, u);
            }
        } else {
            drawNonGeoCardBackdrop(canvas, cardRect, width, height, palette, u);
        }

        // 2. Top-left modeBadgeText & top-right spanBadgeText pills
        String modeText = resolveDisplayModeText(model, isGeoMode);
        String spanText = resolveDisplaySpanText(model, isGeoMode);
        float headerBottomY = drawHeaderPills(
                canvas,
                width,
                modeText,
                spanText,
                isGeoMode,
                hasRealMap,
                palette,
                u
        );

        if (!hasModel) {
            Paint emptyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            emptyPaint.setColor(palette.textSecondary);
            emptyPaint.setTextSize(12.5f * u);
            emptyPaint.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = emptyPaint.getFontMetrics();
            float centerY = (height + headerBottomY) * 0.5f - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText("暂无足迹节点", width * 0.5f, centerY, emptyPaint);
            canvas.restoreToCount(saveCount);
            drawCardBorder(canvas, cardRect, cornerRadius, borderWidth, palette);
            return;
        }

        List<PositionedNode> nodes = model.nodes;
        int nodeCount = nodes.size();

        if (isGeoMode) {
            float[] px = viewport.nodeScreenX;
            float[] py = viewport.nodeScreenY;

            // 3. Elevated glowing route polylines + directional chevrons + per-leg distance pills
            drawGeographicRoutes(canvas, nodes, px, py, hasRealMap, palette, u);

            // 4. Elevated 3D-feel map pins + collision-aware floating glass labels
            float bottomSafeY = height - 30f * u;
            drawGeographicPinsAndLabels(
                    canvas,
                    width,
                    headerBottomY,
                    bottomSafeY,
                    nodes,
                    px,
                    py,
                    selectedNodeIndex,
                    hasRealMap,
                    palette,
                    u
            );

            // 5. Bottom-left true metric scale bar + bottom-right North compass & attribution
            drawMapScaleBar(canvas, height, viewport.metersPerPixel, hasRealMap, palette, u);
            drawNorthCompassAndAttribution(canvas, width, height, attributionText, hasRealMap, palette, u);
        } else {
            float[] px = new float[nodeCount];
            float[] py = new float[nodeCount];
            for (int i = 0; i < nodeCount; i++) {
                PositionedNode node = nodes.get(i);
                px[i] = node.normX * width;
                py[i] = node.normY * height;
            }

            // Honest stepped journey rail + glossy milestone pins & cards
            drawSteppedJourneyRail(canvas, width, nodes, px, py, palette, u);
            drawMilestoneNodesAndCards(
                    canvas,
                    width,
                    height,
                    headerBottomY,
                    nodes,
                    px,
                    py,
                    selectedNodeIndex,
                    palette,
                    u
            );
        }

        canvas.restoreToCount(saveCount);
        drawCardBorder(canvas, cardRect, cornerRadius, borderWidth, palette);
    }

    @NonNull
    static String truncateStopLabel(@Nullable String rawLabel, int displayNumber) {
        String clean = safeTrim(rawLabel);
        if (clean.isEmpty()) {
            return "第" + Math.max(1, displayNumber) + "站";
        }
        int codePoints = clean.codePointCount(0, clean.length());
        if (codePoints <= 7) {
            return clean;
        }
        int endOffset = clean.offsetByCodePoints(0, 7);
        return clean.substring(0, endOffset) + "…";
    }

    @NonNull
    private static String resolveDisplayModeText(@Nullable TopologyModel model, boolean isGeoMode) {
        if (model == null || model.isEmpty()) {
            return "足迹脉络";
        }
        if (isGeoMode) {
            return isBlank(model.modeBadgeText) ? "地理拓扑" : model.modeBadgeText;
        }
        if (isBlank(model.modeBadgeText) || "足迹脉络".equals(model.modeBadgeText)) {
            return "时间脉络";
        }
        return model.modeBadgeText;
    }

    @NonNull
    private static String resolveDisplaySpanText(@Nullable TopologyModel model, boolean isGeoMode) {
        if (model == null || model.isEmpty()) {
            return "共 0 站";
        }
        if (isGeoMode) {
            return isBlank(model.spanBadgeText) ? ("共 " + model.totalCount + " 站") : model.spanBadgeText;
        }
        String defaultCountText = "共 " + model.totalCount + " 站";
        if (isBlank(model.spanBadgeText) || defaultCountText.equals(model.spanBadgeText)) {
            return defaultCountText + " · 无坐标";
        }
        return model.spanBadgeText;
    }

    private static double lngToWebMercatorX(double lng) {
        return (lng + 180.0) / 360.0;
    }

    private static double latToWebMercatorY(double lat) {
        double clampedLat = clampDouble(lat, -MAX_MERCATOR_LAT, MAX_MERCATOR_LAT);
        double sinLat = Math.sin(Math.toRadians(clampedLat));
        return 0.5 - Math.log((1.0 + sinLat) / (1.0 - sinLat)) / (4.0 * Math.PI);
    }

    private static double webMercatorYToLat(double worldY) {
        double n = Math.PI * (1.0 - 2.0 * clampDouble(worldY, 0.0, 1.0));
        return Math.toDegrees(Math.atan(Math.sinh(n)));
    }

    private static void interpolateUnlocatedScreenCoords(
            @NonNull boolean[] hasGeo,
            float width,
            float height,
            @NonNull float[] screenX,
            @NonNull float[] screenY
    ) {
        int count = hasGeo.length;
        int firstGeo = -1;
        int secondGeo = -1;
        int lastGeo = -1;
        int secondLastGeo = -1;
        for (int i = 0; i < count; i++) {
            if (hasGeo[i]) {
                if (firstGeo < 0) {
                    firstGeo = i;
                } else if (secondGeo < 0) {
                    secondGeo = i;
                }
                secondLastGeo = lastGeo;
                lastGeo = i;
            }
        }

        float minX = width * 0.12f;
        float maxX = width * 0.88f;
        float minY = height * 0.20f;
        float maxY = height * 0.82f;
        float stepPx = Math.min(width, height) * 0.08f;

        for (int i = 0; i < count; i++) {
            if (hasGeo[i]) {
                continue;
            }
            int prev = -1;
            for (int p = i - 1; p >= 0; p--) {
                if (hasGeo[p]) {
                    prev = p;
                    break;
                }
            }
            int next = -1;
            for (int n = i + 1; n < count; n++) {
                if (hasGeo[n]) {
                    next = n;
                    break;
                }
            }

            if (prev >= 0 && next >= 0) {
                float ratio = (i - prev) / (float) (next - prev);
                screenX[i] = screenX[prev] + ratio * (screenX[next] - screenX[prev]);
                screenY[i] = screenY[prev] + ratio * (screenY[next] - screenY[prev]);
            } else if (next >= 0) {
                int steps = next - i;
                int ref = secondGeo >= 0 ? secondGeo : next;
                extrapolateScreenPoint(
                        screenX[next], screenY[next],
                        screenX[ref], screenY[ref],
                        steps, stepPx, minX, maxX, minY, maxY,
                        i, screenX, screenY
                );
            } else if (prev >= 0) {
                int steps = i - prev;
                int ref = secondLastGeo >= 0 ? secondLastGeo : prev;
                extrapolateScreenPoint(
                        screenX[prev], screenY[prev],
                        screenX[ref], screenY[ref],
                        steps, stepPx, minX, maxX, minY, maxY,
                        i, screenX, screenY
                );
            } else {
                screenX[i] = width * 0.5f;
                screenY[i] = height * 0.5f;
            }
        }
    }

    private static void extrapolateScreenPoint(
            float anchorX,
            float anchorY,
            float otherX,
            float otherY,
            int steps,
            float stepPx,
            float minX,
            float maxX,
            float minY,
            float maxY,
            int targetIdx,
            @NonNull float[] outX,
            @NonNull float[] outY
    ) {
        float vx = anchorX - otherX;
        float vy = anchorY - otherY;
        float len = (float) Math.hypot(vx, vy);
        if (len < 1e-3f) {
            vx = anchorX <= (minX + maxX) * 0.5f ? 1f : -1f;
            vy = 0f;
            len = 1f;
        }
        float dist = stepPx * steps;
        outX[targetIdx] = clamp(anchorX + (vx / len) * dist, minX, maxX);
        outY[targetIdx] = clamp(anchorY + (vy / len) * dist, minY, maxY);
    }

    @NonNull
    private static TopologyModel emptyModel() {
        return new TopologyModel(
                Collections.emptyList(),
                false,
                0.0,
                0,
                0,
                "足迹脉络",
                "共 0 站"
        );
    }

    private static boolean hasValidCoordinates(@Nullable TopologyStop stop) {
        return stop != null
                && stop.hasCoordinates
                && PhotoExifMetadataHelper.isValidCoordinate(stop.latitude, stop.longitude);
    }

    @NonNull
    private static int[] sampleIndices(int totalCount, int maxNodes) {
        if (totalCount <= maxNodes) {
            int[] all = new int[totalCount];
            for (int i = 0; i < totalCount; i++) {
                all[i] = i;
            }
            return all;
        }
        int[] sampled = new int[maxNodes];
        sampled[0] = 0;
        sampled[maxNodes - 1] = totalCount - 1;
        double step = (totalCount - 1) / (double) (maxNodes - 1);
        for (int i = 1; i < maxNodes - 1; i++) {
            int candidate = (int) Math.round(i * step);
            int minAllowed = sampled[i - 1] + 1;
            int maxAllowed = totalCount - (maxNodes - i);
            sampled[i] = Math.max(minAllowed, Math.min(maxAllowed, candidate));
        }
        return sampled;
    }

    private static double computeSequentialRouteMeters(@NonNull List<TopologyStop> stops) {
        double totalMeters = 0.0;
        TopologyStop previousGeo = null;
        for (TopologyStop stop : stops) {
            if (!hasValidCoordinates(stop)) {
                continue;
            }
            if (previousGeo != null) {
                double legMeters = PhotoExifMetadataHelper.haversineMeters(
                        previousGeo.latitude,
                        previousGeo.longitude,
                        stop.latitude,
                        stop.longitude
                );
                if (Double.isFinite(legMeters) && legMeters > 0.0) {
                    totalMeters += legMeters;
                }
            }
            previousGeo = stop;
        }
        return totalMeters;
    }

    private static void projectGeographicCoordinates(
            @NonNull List<TopologyStop> stops,
            @NonNull boolean[] hasGeo,
            int geoCount,
            double meanLatDeg,
            @NonNull float[] outNormX,
            @NonNull float[] outNormY
    ) {
        int count = stops.size();
        double cosLat = Math.max(0.01, Math.abs(Math.cos(Math.toRadians(meanLatDeg))));
        double[] rawX = new double[count];
        double[] rawY = new double[count];
        double minX = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;

        for (int i = 0; i < count; i++) {
            if (!hasGeo[i]) {
                continue;
            }
            TopologyStop stop = stops.get(i);
            double x = stop.longitude * cosLat;
            double y = -stop.latitude;
            rawX[i] = x;
            rawY[i] = y;
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
        }

        double spanX = maxX - minX;
        double spanY = maxY - minY;
        double boxW = GEO_RIGHT - GEO_LEFT;
        double boxH = GEO_BOTTOM - GEO_TOP;

        double scale;
        if (spanX > 1e-12 && spanY > 1e-12) {
            scale = Math.min(boxW / spanX, boxH / spanY);
        } else if (spanX > 1e-12) {
            scale = boxW / spanX;
        } else if (spanY > 1e-12) {
            scale = boxH / spanY;
        } else {
            scale = 1.0;
        }

        double projW = spanX * scale;
        double projH = spanY * scale;
        double startX = (GEO_LEFT + GEO_RIGHT - projW) * 0.5;
        double startY = (GEO_TOP + GEO_BOTTOM - projH) * 0.5;

        for (int i = 0; i < count; i++) {
            if (hasGeo[i]) {
                outNormX[i] = clamp((float) (startX + (rawX[i] - minX) * scale), GEO_LEFT, GEO_RIGHT);
                outNormY[i] = clamp((float) (startY + (rawY[i] - minY) * scale), GEO_TOP, GEO_BOTTOM);
            }
        }

        // Nudge exact duplicate coordinates slightly so stacked stops stay distinct on canvas
        for (int i = 1; i < count; i++) {
            if (!hasGeo[i]) {
                continue;
            }
            for (int j = 0; j < i; j++) {
                if (!hasGeo[j]) {
                    continue;
                }
                float dx = outNormX[i] - outNormX[j];
                float dy = outNormY[i] - outNormY[j];
                if (dx * dx + dy * dy < 0.0009f) {
                    double angle = (i * 1.15);
                    outNormX[i] = clamp(
                            outNormX[i] + (float) (Math.cos(angle) * 0.042),
                            GEO_LEFT,
                            GEO_RIGHT
                    );
                    outNormY[i] = clamp(
                            outNormY[i] + (float) (Math.sin(angle) * 0.042),
                            GEO_TOP,
                            GEO_BOTTOM
                    );
                }
            }
        }

        if (geoCount == count) {
            return;
        }

        int firstGeo = -1;
        int secondGeo = -1;
        int lastGeo = -1;
        int secondLastGeo = -1;
        for (int i = 0; i < count; i++) {
            if (hasGeo[i]) {
                if (firstGeo < 0) {
                    firstGeo = i;
                } else if (secondGeo < 0) {
                    secondGeo = i;
                }
                secondLastGeo = lastGeo;
                lastGeo = i;
            }
        }

        for (int i = 0; i < count; i++) {
            if (hasGeo[i]) {
                continue;
            }
            int prev = -1;
            for (int p = i - 1; p >= 0; p--) {
                if (hasGeo[p]) {
                    prev = p;
                    break;
                }
            }
            int next = -1;
            for (int n = i + 1; n < count; n++) {
                if (hasGeo[n]) {
                    next = n;
                    break;
                }
            }

            if (prev >= 0 && next >= 0) {
                float ratio = (i - prev) / (float) (next - prev);
                outNormX[i] = outNormX[prev] + ratio * (outNormX[next] - outNormX[prev]);
                outNormY[i] = outNormY[prev] + ratio * (outNormY[next] - outNormY[prev]);
            } else if (next >= 0) {
                int steps = next - i;
                int ref = secondGeo >= 0 ? secondGeo : next;
                extrapolateNeighbor(
                        outNormX[next],
                        outNormY[next],
                        outNormX[ref],
                        outNormY[ref],
                        steps,
                        i,
                        outNormX,
                        outNormY
                );
            } else if (prev >= 0) {
                int steps = i - prev;
                int ref = secondLastGeo >= 0 ? secondLastGeo : prev;
                extrapolateNeighbor(
                        outNormX[prev],
                        outNormY[prev],
                        outNormX[ref],
                        outNormY[ref],
                        steps,
                        i,
                        outNormX,
                        outNormY
                );
            } else {
                outNormX[i] = 0.50f;
                outNormY[i] = 0.50f;
            }
        }
    }

    private static void extrapolateNeighbor(
            float anchorX,
            float anchorY,
            float otherX,
            float otherY,
            int steps,
            int targetIdx,
            @NonNull float[] outNormX,
            @NonNull float[] outNormY
    ) {
        float vx = anchorX - otherX;
        float vy = anchorY - otherY;
        float len = (float) Math.hypot(vx, vy);
        if (len < 1e-4f) {
            vx = anchorX <= 0.5f ? 1f : -1f;
            vy = 0f;
            len = 1f;
        }
        float stepDist = 0.065f * steps;
        float candidateX = clamp(anchorX + (vx / len) * stepDist, GEO_LEFT, GEO_RIGHT);
        float candidateY = clamp(anchorY + (vy / len) * stepDist, GEO_TOP, GEO_BOTTOM);
        if (Math.hypot(candidateX - anchorX, candidateY - anchorY) < 0.03f) {
            float towardCenterY = anchorY <= 0.5f ? 0.055f * steps : -0.055f * steps;
            candidateY = clamp(anchorY + towardCenterY, GEO_TOP, GEO_BOTTOM);
        }
        outNormX[targetIdx] = candidateX;
        outNormY[targetIdx] = candidateY;
    }

    private static void layoutSerpentineCoordinates(
            int count,
            @NonNull float[] outNormX,
            @NonNull float[] outNormY
    ) {
        if (count <= 0) {
            return;
        }
        if (count == 1) {
            outNormX[0] = 0.50f;
            outNormY[0] = 0.50f;
            return;
        }

        int totalRows = (count + SERPENTINE_MAX_COLS - 1) / SERPENTINE_MAX_COLS;
        if (totalRows == 1) {
            float left = count == 2 ? 0.25f : (count == 3 ? 0.18f : SERP_LEFT);
            float right = count == 2 ? 0.75f : (count == 3 ? 0.82f : SERP_RIGHT);
            for (int i = 0; i < count; i++) {
                float ratio = i / (float) (count - 1);
                outNormX[i] = clamp(left + ratio * (right - left), SERP_LEFT, SERP_RIGHT);
                float waveOffset = (i % 2 == 0) ? -0.035f : 0.035f;
                outNormY[i] = clamp(0.50f + waveOffset, SERP_TOP, SERP_BOTTOM);
            }
            return;
        }

        float colStep = (SERP_RIGHT - SERP_LEFT) / (float) (SERPENTINE_MAX_COLS - 1);
        float topY = totalRows == 2 ? 0.34f : SERP_TOP;
        float bottomY = totalRows == 2 ? 0.66f : SERP_BOTTOM;
        float rowStep = (bottomY - topY) / (float) (totalRows - 1);

        for (int i = 0; i < count; i++) {
            int row = i / SERPENTINE_MAX_COLS;
            int posInRow = i % SERPENTINE_MAX_COLS;
            int col = (row % 2 == 0) ? posInRow : (SERPENTINE_MAX_COLS - 1 - posInRow);
            outNormX[i] = clamp(SERP_LEFT + col * colStep, SERP_LEFT, SERP_RIGHT);
            outNormY[i] = clamp(topY + row * rowStep, SERP_TOP, SERP_BOTTOM);
        }
    }

    // =========================================================================
    // Geographic Mode Backdrops (Real Map + Rich Offline Topographic Contours)
    // =========================================================================

    private static void drawRealMapBackdrop(
            @NonNull Canvas canvas,
            @NonNull RectF cardRect,
            @NonNull Bitmap mapBackdrop,
            @NonNull AppThemeStyler.Palette palette,
            float u
    ) {
        Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        Rect src = new Rect(0, 0, mapBackdrop.getWidth(), mapBackdrop.getHeight());
        canvas.drawBitmap(mapBackdrop, src, cardRect, bmpPaint);

        // Subtle translucent tint veil so route lines and pins pop with razor-sharp contrast
        Paint veilPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        veilPaint.setStyle(Paint.Style.FILL);
        veilPaint.setColor(palette.isDark
                ? withAlpha(0xFF0A1328, 52)
                : withAlpha(palette.surface, 26));
        canvas.drawRect(cardRect, veilPaint);

        // Soft edge scrims at top and bottom so header badges and scale/compass remain legible
        float topScrimH = Math.min(cardRect.height() * 0.24f, 44f * u);
        Paint topScrim = new Paint(Paint.ANTI_ALIAS_FLAG);
        topScrim.setShader(new LinearGradient(
                0f, cardRect.top,
                0f, cardRect.top + topScrimH,
                withAlpha(palette.isDark ? 0xFF0B1224 : 0xFFFFFFFF, palette.isDark ? 115 : 95),
                0x00000000,
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(cardRect.left, cardRect.top, cardRect.right, cardRect.top + topScrimH, topScrim);

        float botScrimH = Math.min(cardRect.height() * 0.22f, 38f * u);
        Paint botScrim = new Paint(Paint.ANTI_ALIAS_FLAG);
        botScrim.setShader(new LinearGradient(
                0f, cardRect.bottom - botScrimH,
                0f, cardRect.bottom,
                0x00000000,
                withAlpha(palette.isDark ? 0xFF0B1224 : 0xFFFFFFFF, palette.isDark ? 120 : 88),
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(cardRect.left, cardRect.bottom - botScrimH, cardRect.right, cardRect.bottom, botScrim);
    }

    private static void drawOfflineTopographicBackdrop(
            @NonNull Canvas canvas,
            @NonNull RectF cardRect,
            float width,
            float height,
            @NonNull MapViewport viewport,
            @NonNull AppThemeStyler.Palette palette,
            float u
    ) {
        int topColor = palette.isDark ? 0xFF131D36 : 0xFFF2F7FC;
        int bottomColor = palette.isDark ? 0xFF0C1427 : 0xFFE5EFFA;
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setShader(new LinearGradient(
                0f, 0f, width * 0.35f, height,
                topColor, bottomColor,
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(cardRect, bgPaint);

        // Soft elevation hill wash zones around corners and route center
        int ridgeTint = palette.isDark ? 0xFF1E325C : 0xFFD0E3F8;
        int valleyTint = palette.isDark ? 0xFF15343D : 0xFFD8F0EB;
        float[][] hillSpecs = new float[][] {
                { width * 0.18f, height * 0.26f, Math.max(width, height) * 0.34f, 0f },
                { width * 0.84f, height * 0.72f, Math.max(width, height) * 0.38f, 1f },
                { width * 0.56f, height * 0.44f, Math.max(width, height) * 0.26f, 0f }
        };

        Paint contourFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        contourFillPaint.setStyle(Paint.Style.FILL);

        Paint majorContourPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        majorContourPaint.setStyle(Paint.Style.STROKE);
        majorContourPaint.setStrokeWidth(Math.max(1f, 1.05f * u));
        majorContourPaint.setColor(withAlpha(
                palette.isDark ? 0xFF60A5FA : 0xFF4778B8,
                palette.isDark ? 48 : 50
        ));

        Paint minorContourPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        minorContourPaint.setStyle(Paint.Style.STROKE);
        minorContourPaint.setStrokeWidth(Math.max(0.8f, 0.7f * u));
        minorContourPaint.setColor(withAlpha(
                palette.isDark ? 0xFF93C5FD : 0xFF6B93C4,
                palette.isDark ? 30 : 32
        ));

        Path contourPath = new Path();
        for (int h = 0; h < hillSpecs.length; h++) {
            float cx = hillSpecs[h][0];
            float cy = hillSpecs[h][1];
            float maxR = hillSpecs[h][2];
            int fillTint = hillSpecs[h][3] > 0.5f ? valleyTint : ridgeTint;
            int rings = 5;
            for (int ring = rings; ring >= 1; ring--) {
                float frac = ring / (float) rings;
                float rx = maxR * frac;
                float ry = maxR * frac * 0.62f;
                buildOrganicContourPath(contourPath, cx, cy, rx, ry, h * 1.7f + ring * 0.45f);
                contourFillPaint.setColor(withAlpha(fillTint, palette.isDark ? 24 : 34));
                canvas.drawPath(contourPath, contourFillPaint);
                canvas.drawPath(contourPath, (ring % 2 == 0) ? majorContourPaint : minorContourPaint);
            }
        }

        // Latitude / longitude hairline graticule
        Paint graticulePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        graticulePaint.setStyle(Paint.Style.STROKE);
        graticulePaint.setStrokeWidth(Math.max(0.8f, 0.75f * u));
        graticulePaint.setColor(withAlpha(
                palette.isDark ? 0xFF94A3B8 : 0xFF64748B,
                palette.isDark ? 36 : 38
        ));

        float gridSpacing = Math.max(44f * u, Math.min(width, height) * 0.28f);
        for (float x = gridSpacing; x < width - 10f * u; x += gridSpacing) {
            canvas.drawLine(x, 0f, x, height, graticulePaint);
        }
        for (float y = gridSpacing; y < height - 10f * u; y += gridSpacing) {
            canvas.drawLine(0f, y, width, y, graticulePaint);
        }

        // Subtle coordinate crosshairs at graticule intersections
        Paint crossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        crossPaint.setStyle(Paint.Style.STROKE);
        crossPaint.setStrokeWidth(Math.max(1f, 0.9f * u));
        crossPaint.setColor(withAlpha(
                palette.isDark ? 0xFF94A3B8 : 0xFF475569,
                palette.isDark ? 64 : 62
        ));
        float arm = 3.2f * u;
        for (float x = gridSpacing; x < width - 10f * u; x += gridSpacing) {
            for (float y = gridSpacing; y < height - 10f * u; y += gridSpacing) {
                canvas.drawLine(x - arm, y, x + arm, y, crossPaint);
                canvas.drawLine(x, y - arm, x, y + arm, crossPaint);
            }
        }

        // Subtle terrain tag indicating offline topographic chart with live scale
        if (viewport.zoom >= MIN_MAP_ZOOM) {
            Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            tickPaint.setStyle(Paint.Style.STROKE);
            tickPaint.setStrokeWidth(Math.max(1f, 1f * u));
            tickPaint.setColor(withAlpha(palette.primary, palette.isDark ? 45 : 35));
            canvas.drawLine(0f, height * 0.5f, 6f * u, height * 0.5f, tickPaint);
            canvas.drawLine(width - 6f * u, height * 0.5f, width, height * 0.5f, tickPaint);
        }
    }

    private static void buildOrganicContourPath(
            @NonNull Path path,
            float cx,
            float cy,
            float rx,
            float ry,
            float phase
    ) {
        path.reset();
        int steps = 36;
        for (int s = 0; s <= steps; s++) {
            double theta = (s / (double) steps) * Math.PI * 2.0;
            double wobble = 1.0
                    + 0.085 * Math.sin(theta * 2.0 + phase)
                    + 0.045 * Math.cos(theta * 3.0 - phase * 0.7);
            float px = cx + (float) (Math.cos(theta) * rx * wobble);
            float py = cy + (float) (Math.sin(theta) * ry * wobble);
            if (s == 0) {
                path.moveTo(px, py);
            } else {
                path.lineTo(px, py);
            }
        }
        path.close();
    }

    private static void drawNonGeoCardBackdrop(
            @NonNull Canvas canvas,
            @NonNull RectF cardRect,
            float width,
            float height,
            @NonNull AppThemeStyler.Palette palette,
            float u
    ) {
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int topBg = palette.surfaceElevated;
        int bottomBg = blendColors(
                palette.surfaceElevated,
                palette.softPrimaryBg,
                palette.isDark ? 0.28f : 0.38f
        );
        bgPaint.setShader(new LinearGradient(
                0f, 0f, width * 0.4f, height,
                topBg, bottomBg,
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(cardRect, bgPaint);

        // Subtle horizontal timeline guide bands (clean journal aesthetic, NOT a geographic map)
        Paint guidePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        guidePaint.setStyle(Paint.Style.STROKE);
        guidePaint.setStrokeWidth(Math.max(1f, 0.85f * u));
        guidePaint.setColor(withAlpha(palette.stroke, palette.isDark ? 72 : 95));
        guidePaint.setPathEffect(new DashPathEffect(new float[] { 4f * u, 6f * u }, 0f));
        canvas.drawLine(14f * u, height * 0.50f, width - 14f * u, height * 0.50f, guidePaint);
    }

    // =========================================================================
    // Header Pills
    // =========================================================================

    private static float drawHeaderPills(
            @NonNull Canvas canvas,
            float width,
            @NonNull String modeBadgeText,
            @NonNull String spanBadgeText,
            boolean isGeoMode,
            boolean hasRealMap,
            @NonNull AppThemeStyler.Palette palette,
            float u
    ) {
        float padX = 10f * u;
        float topY = 9f * u;
        float pillH = 21f * u;
        float pillRadius = pillH * 0.5f;

        Paint leftTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        leftTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        leftTextPaint.setTextSize(10.5f * u);
        leftTextPaint.setColor(isGeoMode
                ? (palette.isDark ? COLOR_SKY_BLUE_HIGHLIGHT : COLOR_SKY_BLUE)
                : palette.primary);

        String modeLabel = (isGeoMode ? "✦ " : "◷ ") + modeBadgeText;
        float leftW = leftTextPaint.measureText(modeLabel) + 17f * u;
        RectF leftRect = new RectF(padX, topY, padX + leftW, topY + pillH);

        Paint leftBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        leftBg.setColor(hasRealMap
                ? (palette.isDark ? withAlpha(0xFF10192E, 224) : withAlpha(COLOR_WHITE, 232))
                : withAlpha(palette.softPrimaryBg, palette.isDark ? 228 : 244));
        canvas.drawRoundRect(leftRect, pillRadius, pillRadius, leftBg);

        Paint leftStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        leftStroke.setStyle(Paint.Style.STROKE);
        leftStroke.setStrokeWidth(Math.max(1f, 0.9f * u));
        leftStroke.setColor(hasRealMap
                ? (palette.isDark ? withAlpha(0xFF60A5FA, 110) : withAlpha(COLOR_SKY_BLUE, 72))
                : withAlpha(palette.primary, palette.isDark ? 105 : 72));
        canvas.drawRoundRect(leftRect, pillRadius, pillRadius, leftStroke);

        Paint.FontMetrics lfm = leftTextPaint.getFontMetrics();
        float leftBaseline = leftRect.centerY() - (lfm.ascent + lfm.descent) * 0.5f;
        canvas.drawText(modeLabel, leftRect.left + 8.5f * u, leftBaseline, leftTextPaint);

        Paint rightTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rightTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        rightTextPaint.setTextSize(10.5f * u);
        rightTextPaint.setColor(hasRealMap
                ? (palette.isDark ? 0xFFE2E8F0 : 0xFF1E293B)
                : palette.textSecondary);

        float rightW = rightTextPaint.measureText(spanBadgeText) + 17f * u;
        RectF rightRect = new RectF(width - padX - rightW, topY, width - padX, topY + pillH);

        Paint rightBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        rightBg.setColor(hasRealMap
                ? (palette.isDark ? withAlpha(0xFF10192E, 224) : withAlpha(COLOR_WHITE, 232))
                : withAlpha(palette.surface, palette.isDark ? 220 : 238));
        canvas.drawRoundRect(rightRect, pillRadius, pillRadius, rightBg);

        Paint rightStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        rightStroke.setStyle(Paint.Style.STROKE);
        rightStroke.setStrokeWidth(Math.max(1f, 0.9f * u));
        rightStroke.setColor(hasRealMap
                ? (palette.isDark ? withAlpha(0xFF94A3B8, 95) : withAlpha(0xFF0F172A, 38))
                : withAlpha(palette.stroke, palette.isDark ? 200 : 220));
        canvas.drawRoundRect(rightRect, pillRadius, pillRadius, rightStroke);

        Paint.FontMetrics rfm = rightTextPaint.getFontMetrics();
        float rightBaseline = rightRect.centerY() - (rfm.ascent + rfm.descent) * 0.5f;
        canvas.drawText(spanBadgeText, rightRect.left + 8.5f * u, rightBaseline, rightTextPaint);

        return topY + pillH;
    }

    // =========================================================================
    // Geographic Mode Routes, Chevrons, Distance Pills, 3D Pins & Map Chrome
    // =========================================================================

    private static void drawGeographicRoutes(
            @NonNull Canvas canvas,
            @NonNull List<PositionedNode> nodes,
            @NonNull float[] px,
            @NonNull float[] py,
            boolean hasRealMap,
            @NonNull AppThemeStyler.Palette palette,
            float u
    ) {
        if (nodes.size() < 2) {
            return;
        }

        Paint completedGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        completedGlowPaint.setStyle(Paint.Style.STROKE);
        completedGlowPaint.setStrokeCap(Paint.Cap.ROUND);
        completedGlowPaint.setStrokeJoin(Paint.Join.ROUND);
        completedGlowPaint.setStrokeWidth(8.4f * u);
        completedGlowPaint.setColor(withAlpha(COLOR_EMERALD, palette.isDark ? 72 : 52));

        Paint upcomingGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        upcomingGlowPaint.setStyle(Paint.Style.STROKE);
        upcomingGlowPaint.setStrokeCap(Paint.Cap.ROUND);
        upcomingGlowPaint.setStrokeJoin(Paint.Join.ROUND);
        upcomingGlowPaint.setStrokeWidth(8.0f * u);
        upcomingGlowPaint.setColor(withAlpha(COLOR_SKY_BLUE, palette.isDark ? 72 : 46));

        Paint casingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        casingPaint.setStyle(Paint.Style.STROKE);
        casingPaint.setStrokeCap(Paint.Cap.ROUND);
        casingPaint.setStrokeJoin(Paint.Join.ROUND);
        casingPaint.setStrokeWidth(5.2f * u);
        casingPaint.setColor(palette.isDark
                ? withAlpha(0xFF0C1427, 232)
                : withAlpha(COLOR_WHITE, 238));

        Paint completedStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        completedStrokePaint.setStyle(Paint.Style.STROKE);
        completedStrokePaint.setStrokeCap(Paint.Cap.ROUND);
        completedStrokePaint.setStrokeJoin(Paint.Join.ROUND);
        completedStrokePaint.setStrokeWidth(3.0f * u);
        completedStrokePaint.setColor(COLOR_EMERALD);

        Paint upcomingStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        upcomingStrokePaint.setStyle(Paint.Style.STROKE);
        upcomingStrokePaint.setStrokeCap(Paint.Cap.ROUND);
        upcomingStrokePaint.setStrokeJoin(Paint.Join.ROUND);
        upcomingStrokePaint.setStrokeWidth(2.8f * u);
        upcomingStrokePaint.setColor(palette.isDark ? COLOR_SKY_BLUE_HIGHLIGHT : COLOR_SKY_BLUE);
        upcomingStrokePaint.setPathEffect(new DashPathEffect(new float[] { 7f * u, 4.5f * u }, 0f));

        Paint distPillBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        distPillBg.setStyle(Paint.Style.FILL);
        distPillBg.setColor(palette.isDark
                ? withAlpha(0xFF0F182E, 224)
                : withAlpha(COLOR_WHITE, 230));

        Paint distPillStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        distPillStroke.setStyle(Paint.Style.STROKE);
        distPillStroke.setStrokeWidth(Math.max(0.8f, 0.85f * u));
        distPillStroke.setColor(palette.isDark
                ? withAlpha(0xFF94A3B8, 95)
                : withAlpha(0xFF0F172A, 42));

        Paint distTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        distTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        distTextPaint.setTextSize(8.6f * u);
        distTextPaint.setTextAlign(Paint.Align.CENTER);
        distTextPaint.setColor(palette.isDark ? 0xFFE2E8F0 : 0xFF1E293B);
        Paint.FontMetrics distFm = distTextPaint.getFontMetrics();
        float distPillH = (distFm.descent - distFm.ascent) + 4f * u;

        List<LegBadgeSpec> distanceBadges = new ArrayList<>();
        Path segPath = new Path();

        for (int i = 0; i < nodes.size() - 1; i++) {
            float x0 = px[i];
            float y0 = py[i];
            float x1 = px[i + 1];
            float y1 = py[i + 1];
            float dx = x1 - x0;
            float dy = y1 - y0;
            float segLen = (float) Math.hypot(dx, dy);
            if (segLen < 1f) {
                continue;
            }

            // Very subtle quadratic lift so the line stays tightly faithful to real map geometry
            float midX = (x0 + x1) * 0.5f;
            float midY = (y0 + y1) * 0.5f;
            float nx = -dy / segLen;
            float ny = dx / segLen;
            float curveOffset = segLen >= 26f * u
                    ? ((i % 2 == 0 ? 1f : -1f) * Math.min(4.5f * u, segLen * 0.04f))
                    : 0f;
            float ctrlX = midX + nx * curveOffset;
            float ctrlY = midY + ny * curveOffset;

            segPath.reset();
            segPath.moveTo(x0, y0);
            if (Math.abs(curveOffset) > 0.1f) {
                segPath.quadTo(ctrlX, ctrlY, x1, y1);
            } else {
                segPath.lineTo(x1, y1);
            }

            boolean bothCompleted = nodes.get(i).stop.completed && nodes.get(i + 1).stop.completed;
            canvas.drawPath(segPath, bothCompleted ? completedGlowPaint : upcomingGlowPaint);
            canvas.drawPath(segPath, casingPaint);
            canvas.drawPath(segPath, bothCompleted ? completedStrokePaint : upcomingStrokePaint);

            TopologyStop s0 = nodes.get(i).stop;
            TopologyStop s1 = nodes.get(i + 1).stop;
            boolean showDistancePill = segLen >= 54f * u
                    && hasValidCoordinates(s0)
                    && hasValidCoordinates(s1);

            // Directional chevron along route tangent
            if (segLen >= 22f * u) {
                float arrowT = showDistancePill ? 0.72f : 0.50f;
                float ax = evalQuad(x0, ctrlX, x1, arrowT);
                float ay = evalQuad(y0, ctrlY, y1, arrowT);
                float tx = evalQuadTangent(x0, ctrlX, x1, arrowT);
                float ty = evalQuadTangent(y0, ctrlY, y1, arrowT);
                int arrowColor = bothCompleted
                        ? COLOR_EMERALD
                        : (palette.isDark ? COLOR_SKY_BLUE_HIGHLIGHT : COLOR_SKY_BLUE);
                drawDirectionalChevron(canvas, ax, ay, tx, ty, arrowColor, palette.isDark, u);
            }

            if (showDistancePill) {
                double legMeters = PhotoExifMetadataHelper.haversineMeters(
                        s0.latitude, s0.longitude, s1.latitude, s1.longitude
                );
                if (Double.isFinite(legMeters) && legMeters >= 1.0) {
                    float bx = evalQuad(x0, ctrlX, x1, 0.44f);
                    float by = evalQuad(y0, ctrlY, y1, 0.44f);
                    distanceBadges.add(new LegBadgeSpec(bx, by, formatLegDistance(legMeters), bothCompleted));
                }
            }
        }

        // Draw compact frosted distance pills on top of polylines
        List<RectF> placedDistRects = new ArrayList<>(distanceBadges.size());
        for (LegBadgeSpec badge : distanceBadges) {
            float textW = distTextPaint.measureText(badge.label);
            float pillW = textW + 9f * u;
            RectF rect = new RectF(
                    badge.x - pillW * 0.5f,
                    badge.y - distPillH * 0.5f,
                    badge.x + pillW * 0.5f,
                    badge.y + distPillH * 0.5f
            );
            boolean overlaps = false;
            for (RectF existing : placedDistRects) {
                if (RectF.intersects(existing, rect)) {
                    overlaps = true;
                    break;
                }
            }
            if (overlaps) {
                continue;
            }
            placedDistRects.add(rect);
            float r = distPillH * 0.5f;
            canvas.drawRoundRect(rect, r, r, distPillBg);
            distPillStroke.setColor(badge.completed
                    ? withAlpha(COLOR_EMERALD, palette.isDark ? 150 : 120)
                    : withAlpha(hasRealMap ? COLOR_SKY_BLUE : palette.primary, palette.isDark ? 140 : 100));
            canvas.drawRoundRect(rect, r, r, distPillStroke);
            float baseline = rect.centerY() - (distFm.ascent + distFm.descent) * 0.5f;
            canvas.drawText(badge.label, rect.centerX(), baseline, distTextPaint);
        }
    }

    private static void drawDirectionalChevron(
            @NonNull Canvas canvas,
            float cx,
            float cy,
            float tx,
            float ty,
            int fillColor,
            boolean isDark,
            float u
    ) {
        float len = (float) Math.hypot(tx, ty);
        if (len < 1e-4f) {
            return;
        }
        float ux = tx / len;
        float uy = ty / len;
        float px = -uy;
        float py = ux;

        float tipLen = 4.6f * u;
        float backLen = 3.2f * u;
        float wingHalf = 3.8f * u;

        Path chevron = new Path();
        chevron.moveTo(cx + ux * tipLen, cy + uy * tipLen);
        chevron.lineTo(cx - ux * backLen + px * wingHalf, cy - uy * backLen + py * wingHalf);
        chevron.lineTo(cx - ux * (backLen * 0.35f), cy - uy * (backLen * 0.35f));
        chevron.lineTo(cx - ux * backLen - px * wingHalf, cy - uy * backLen - py * wingHalf);
        chevron.close();

        Paint casing = new Paint(Paint.ANTI_ALIAS_FLAG);
        casing.setStyle(Paint.Style.STROKE);
        casing.setStrokeJoin(Paint.Join.ROUND);
        casing.setStrokeWidth(2.2f * u);
        casing.setColor(isDark ? withAlpha(0xFF0C1427, 235) : withAlpha(COLOR_WHITE, 240));
        canvas.drawPath(chevron, casing);

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(fillColor);
        canvas.drawPath(chevron, fill);
    }

    private static void drawGeographicPinsAndLabels(
            @NonNull Canvas canvas,
            float width,
            float headerBottomY,
            float bottomSafeY,
            @NonNull List<PositionedNode> nodes,
            @NonNull float[] px,
            @NonNull float[] py,
            int selectedNodeIndex,
            boolean hasRealMap,
            @NonNull AppThemeStyler.Palette palette,
            float u
    ) {
        int count = nodes.size();
        float basePinRadius = 10.6f * u;

        // Selection halo beneath selected pin
        if (selectedNodeIndex >= 0 && selectedNodeIndex < count) {
            PositionedNode selectedNode = nodes.get(selectedNodeIndex);
            int haloAccent = selectedNode.stop.completed ? COLOR_EMERALD : COLOR_SKY_BLUE;
            Paint haloFill = new Paint(Paint.ANTI_ALIAS_FLAG);
            haloFill.setStyle(Paint.Style.FILL);
            haloFill.setColor(withAlpha(haloAccent, palette.isDark ? 76 : 54));
            canvas.drawCircle(px[selectedNodeIndex], py[selectedNodeIndex], 20.5f * u, haloFill);

            Paint haloRing = new Paint(Paint.ANTI_ALIAS_FLAG);
            haloRing.setStyle(Paint.Style.STROKE);
            haloRing.setStrokeWidth(1.6f * u);
            haloRing.setColor(withAlpha(haloAccent, palette.isDark ? 225 : 205));
            canvas.drawCircle(px[selectedNodeIndex], py[selectedNodeIndex], 16.4f * u, haloRing);
        }

        // Draw unselected pins first, then selected pin on top
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < count; i++) {
                boolean isSelected = (i == selectedNodeIndex);
                if ((pass == 0 && isSelected) || (pass == 1 && !isSelected)) {
                    continue;
                }
                drawElevatedMapPin(
                        canvas,
                        px[i],
                        py[i],
                        nodes.get(i),
                        isSelected ? basePinRadius * 1.12f : basePinRadius,
                        palette.isDark,
                        u
                );
            }
        }

        // Floating frosted-glass label pills with collision avoidance
        Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        labelPaint.setTextSize(9.8f * u);
        labelPaint.setColor(palette.isDark ? 0xFFF1F5F9 : 0xFF0F172A);
        labelPaint.setTextAlign(Paint.Align.CENTER);

        Paint pillShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pillShadowPaint.setStyle(Paint.Style.FILL);
        pillShadowPaint.setColor(withAlpha(0xFF0F172A, palette.isDark ? 92 : 34));

        Paint pillBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pillBgPaint.setStyle(Paint.Style.FILL);
        pillBgPaint.setColor(palette.isDark
                ? withAlpha(0xFF121C34, 232)
                : withAlpha(COLOR_WHITE, hasRealMap ? 238 : 232));

        Paint pillStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pillStrokePaint.setStyle(Paint.Style.STROKE);
        pillStrokePaint.setStrokeWidth(Math.max(1f, 0.95f * u));

        Paint.FontMetrics lfm = labelPaint.getFontMetrics();
        float labelTextH = lfm.descent - lfm.ascent;
        float labelPillH = labelTextH + 5.2f * u;
        float topSafeY = headerBottomY + 4f * u;

        List<RectF> placedLabels = new ArrayList<>(count);
        List<RectF> pinBounds = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            float pr = (i == selectedNodeIndex ? basePinRadius * 1.12f : basePinRadius) + 2f * u;
            pinBounds.add(new RectF(px[i] - pr, py[i] - pr, px[i] + pr, py[i] + pr + 3f * u));
        }

        // Place selected node label first so it always gets the cleanest position
        int[] labelOrder = new int[count];
        int cursor = 0;
        if (selectedNodeIndex >= 0 && selectedNodeIndex < count) {
            labelOrder[cursor++] = selectedNodeIndex;
        }
        for (int i = 0; i < count; i++) {
            if (i != selectedNodeIndex) {
                labelOrder[cursor++] = i;
            }
        }

        for (int orderIdx = 0; orderIdx < count; orderIdx++) {
            int i = labelOrder[orderIdx];
            PositionedNode node = nodes.get(i);
            boolean isSelected = (i == selectedNodeIndex);
            float cx = px[i];
            float cy = py[i];
            float r = (isSelected ? basePinRadius * 1.12f : basePinRadius) + 2.5f * u;

            String labelText = truncateStopLabel(node.stop.label, node.displayNumber);
            float pillW = labelPaint.measureText(labelText) + 11f * u;
            RectF chosenRect = chooseBestLabelRect(
                    cx,
                    cy,
                    r,
                    pillW,
                    labelPillH,
                    width,
                    topSafeY,
                    bottomSafeY,
                    i % 2 == 0,
                    placedLabels,
                    pinBounds,
                    i,
                    u
            );
            placedLabels.add(chosenRect);

            float corner = labelPillH * 0.5f;
            RectF shadowRect = new RectF(
                    chosenRect.left,
                    chosenRect.top + 1.4f * u,
                    chosenRect.right,
                    chosenRect.bottom + 1.4f * u
            );
            canvas.drawRoundRect(shadowRect, corner, corner, pillShadowPaint);
            canvas.drawRoundRect(chosenRect, corner, corner, pillBgPaint);

            int accent = node.stop.completed ? COLOR_EMERALD : COLOR_SKY_BLUE;
            pillStrokePaint.setColor(isSelected
                    ? withAlpha(accent, 230)
                    : (palette.isDark
                            ? withAlpha(0xFF94A3B8, 92)
                            : withAlpha(0xFF0F172A, 42)));
            canvas.drawRoundRect(chosenRect, corner, corner, pillStrokePaint);

            float baseline = chosenRect.centerY() - (lfm.ascent + lfm.descent) * 0.5f;
            canvas.drawText(labelText, chosenRect.centerX(), baseline, labelPaint);
        }
    }

    private static void drawElevatedMapPin(
            @NonNull Canvas canvas,
            float cx,
            float cy,
            @NonNull PositionedNode node,
            float radius,
            boolean isDark,
            float u
    ) {
        // 1. Elliptical ground drop shadow beneath pin for 3D floating depth
        Paint groundShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        groundShadowPaint.setStyle(Paint.Style.FILL);
        groundShadowPaint.setColor(withAlpha(0xFF090F1E, isDark ? 128 : 66));
        RectF shadowOval = new RectF(
                cx - radius * 0.88f,
                cy + radius * 0.92f,
                cx + radius * 0.88f,
                cy + radius * 1.44f
        );
        canvas.drawOval(shadowOval, groundShadowPaint);

        // 2. Small bottom pin anchor pointer + crisp white outer rim
        float outerR = radius + 2.2f * u;
        Path pinTail = new Path();
        pinTail.moveTo(cx - radius * 0.42f, cy + radius * 0.72f);
        pinTail.lineTo(cx, cy + radius * 1.24f);
        pinTail.lineTo(cx + radius * 0.42f, cy + radius * 0.72f);
        pinTail.close();

        Paint rimShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rimShadowPaint.setStyle(Paint.Style.STROKE);
        rimShadowPaint.setStrokeWidth(Math.max(1f, 0.9f * u));
        rimShadowPaint.setColor(withAlpha(COLOR_DARK_SLATE, isDark ? 160 : 56));

        Paint rimFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rimFillPaint.setStyle(Paint.Style.FILL);
        rimFillPaint.setColor(isDark ? 0xFFF1F5F9 : COLOR_WHITE);

        canvas.drawPath(pinTail, rimFillPaint);
        canvas.drawCircle(cx, cy, outerR, rimFillPaint);
        canvas.drawCircle(cx, cy, outerR, rimShadowPaint);

        // 3. Colored 3D-shaded inner disc (emerald checked / sky blue pending)
        int baseColor = node.stop.completed ? COLOR_EMERALD : COLOR_SKY_BLUE;
        int highlightColor = node.stop.completed ? COLOR_EMERALD_HIGHLIGHT : COLOR_SKY_BLUE_HIGHLIGHT;
        Paint discPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        discPaint.setStyle(Paint.Style.FILL);
        discPaint.setShader(new RadialGradient(
                cx - radius * 0.30f,
                cy - radius * 0.35f,
                radius * 1.35f,
                highlightColor,
                baseColor,
                Shader.TileMode.CLAMP
        ));
        canvas.drawCircle(cx, cy, radius, discPaint);

        // 4. Crisp bold white number
        Paint numPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        numPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        numPaint.setTextAlign(Paint.Align.CENTER);
        numPaint.setColor(COLOR_WHITE);
        String numText = String.valueOf(node.displayNumber);
        numPaint.setTextSize((numText.length() >= 2 ? 9.1f : 10.3f) * u);
        Paint.FontMetrics nfm = numPaint.getFontMetrics();
        float numBaseline = cy - (nfm.ascent + nfm.descent) * 0.5f;
        canvas.drawText(numText, cx, numBaseline, numPaint);
    }

    @NonNull
    private static RectF chooseBestLabelRect(
            float cx,
            float cy,
            float pinClearance,
            float pillW,
            float pillH,
            float canvasW,
            float topSafeY,
            float bottomSafeY,
            boolean preferBelow,
            @NonNull List<RectF> placedLabels,
            @NonNull List<RectF> pinBounds,
            int selfIndex,
            float u
    ) {
        float gapY = 4.2f * u;
        float gapX = 5.0f * u;
        float belowY = cy + pinClearance + gapY + pillH * 0.5f;
        float aboveY = cy - pinClearance - gapY + 0.5f * u - pillH * 0.5f;
        float rightX = cx + pinClearance + gapX + pillW * 0.5f;
        float leftX = cx - pinClearance - gapX - pillW * 0.5f;

        float[][] candidates = preferBelow
                ? new float[][] { { cx, belowY }, { cx, aboveY }, { rightX, cy }, { leftX, cy } }
                : new float[][] { { cx, aboveY }, { cx, belowY }, { rightX, cy }, { leftX, cy } };

        float minCenterX = 6f * u + pillW * 0.5f;
        float maxCenterX = Math.max(minCenterX, canvasW - 6f * u - pillW * 0.5f);
        float minCenterY = topSafeY + pillH * 0.5f;
        float maxCenterY = Math.max(minCenterY, bottomSafeY - pillH * 0.5f);

        RectF bestRect = null;
        float bestPenalty = Float.MAX_VALUE;

        for (int c = 0; c < candidates.length; c++) {
            float rawX = candidates[c][0];
            float rawY = candidates[c][1];
            float clampedX = clamp(rawX, minCenterX, maxCenterX);
            float clampedY = clamp(rawY, minCenterY, maxCenterY);
            float clampPenalty = (Math.abs(rawX - clampedX) + Math.abs(rawY - clampedY)) * 8f;

            RectF rect = new RectF(
                    clampedX - pillW * 0.5f,
                    clampedY - pillH * 0.5f,
                    clampedX + pillW * 0.5f,
                    clampedY + pillH * 0.5f
            );

            float overlapPenalty = clampPenalty + c * 12f;
            for (RectF other : placedLabels) {
                overlapPenalty += intersectionArea(rect, other) * 3f;
            }
            for (int p = 0; p < pinBounds.size(); p++) {
                float weight = (p == selfIndex) ? 10f : 4f;
                overlapPenalty += intersectionArea(rect, pinBounds.get(p)) * weight;
            }

            if (overlapPenalty < bestPenalty) {
                bestPenalty = overlapPenalty;
                bestRect = rect;
            }
        }
        return bestRect != null
                ? bestRect
                : new RectF(
                        cx - pillW * 0.5f,
                        belowY - pillH * 0.5f,
                        cx + pillW * 0.5f,
                        belowY + pillH * 0.5f
                );
    }

    private static float intersectionArea(@NonNull RectF a, @NonNull RectF b) {
        float left = Math.max(a.left, b.left);
        float right = Math.min(a.right, b.right);
        float top = Math.max(a.top, b.top);
        float bottom = Math.min(a.bottom, b.bottom);
        if (right <= left || bottom <= top) {
            return 0f;
        }
        return (right - left) * (bottom - top);
    }

    private static void drawMapScaleBar(
            @NonNull Canvas canvas,
            float height,
            double metersPerPixel,
            boolean hasRealMap,
            @NonNull AppThemeStyler.Palette palette,
            float u
    ) {
        if (!Double.isFinite(metersPerPixel) || metersPerPixel <= 0.0) {
            return;
        }
        float targetBarPx = 50f * u;
        double bestMeters = NICE_SCALE_METERS[0];
        double bestDiff = Double.MAX_VALUE;
        for (double candidate : NICE_SCALE_METERS) {
            double barPx = candidate / metersPerPixel;
            double diff = Math.abs(barPx - targetBarPx);
            if (diff < bestDiff) {
                bestDiff = diff;
                bestMeters = candidate;
            }
        }
        float barPx = clamp((float) (bestMeters / metersPerPixel), 24f * u, 82f * u);
        String scaleLabel = bestMeters >= 1000.0
                ? String.format(Locale.US, "%.0f km", bestMeters / 1000.0)
                : String.format(Locale.US, "%.0f m", bestMeters);

        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setTextSize(8.8f * u);
        textPaint.setColor(palette.isDark ? 0xFFE2E8F0 : 0xFF1E293B);
        float labelW = textPaint.measureText(scaleLabel);

        float padX = 10f * u;
        float bottomMargin = 8.5f * u;
        float pillH = 18.5f * u;
        float pillW = barPx + labelW + 17f * u;
        RectF pillRect = new RectF(
                padX,
                height - bottomMargin - pillH,
                padX + pillW,
                height - bottomMargin
        );

        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setColor(palette.isDark
                ? withAlpha(0xFF0F182E, hasRealMap ? 216 : 204)
                : withAlpha(COLOR_WHITE, hasRealMap ? 228 : 220));
        canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, bgPaint);

        Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(Math.max(0.8f, 0.85f * u));
        strokePaint.setColor(palette.isDark
                ? withAlpha(0xFF94A3B8, 88)
                : withAlpha(0xFF0F172A, 38));
        canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, strokePaint);

        // Bracketed metric bar inside pill
        float barStartX = pillRect.left + 7f * u;
        float barEndX = barStartX + barPx;
        float barY = pillRect.centerY() + 2.2f * u;
        float tickH = 4.0f * u;

        Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        barPaint.setStyle(Paint.Style.STROKE);
        barPaint.setStrokeWidth(Math.max(1.2f, 1.4f * u));
        barPaint.setStrokeCap(Paint.Cap.SQUARE);
        barPaint.setColor(palette.isDark ? 0xFF93C5FD : COLOR_DARK_SLATE);
        canvas.drawLine(barStartX, barY, barEndX, barY, barPaint);
        canvas.drawLine(barStartX, barY - tickH, barStartX, barY, barPaint);
        canvas.drawLine(barEndX, barY - tickH, barEndX, barY, barPaint);

        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseline = pillRect.centerY() - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText(scaleLabel, barEndX + 5f * u, baseline, textPaint);
    }

    private static void drawNorthCompassAndAttribution(
            @NonNull Canvas canvas,
            float width,
            float height,
            @Nullable String attributionText,
            boolean hasRealMap,
            @NonNull AppThemeStyler.Palette palette,
            float u
    ) {
        float padX = 10f * u;
        float bottomMargin = 8.5f * u;
        float pillH = 18.5f * u;

        Paint compassText = new Paint(Paint.ANTI_ALIAS_FLAG);
        compassText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        compassText.setTextSize(9.2f * u);
        compassText.setColor(palette.isDark ? 0xFFF1F5F9 : 0xFF0F172A);

        Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        arrowPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        arrowPaint.setTextSize(9.0f * u);
        arrowPaint.setColor(COLOR_COMPASS_NORTH);

        float nW = compassText.measureText("N");
        float aW = arrowPaint.measureText("▲");
        float compassW = nW + aW + 13f * u;
        RectF compassRect = new RectF(
                width - padX - compassW,
                height - bottomMargin - pillH,
                width - padX,
                height - bottomMargin
        );

        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setColor(palette.isDark
                ? withAlpha(0xFF0F182E, hasRealMap ? 216 : 204)
                : withAlpha(COLOR_WHITE, hasRealMap ? 228 : 220));
        canvas.drawRoundRect(compassRect, pillH * 0.5f, pillH * 0.5f, bgPaint);

        Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(Math.max(0.8f, 0.85f * u));
        strokePaint.setColor(palette.isDark
                ? withAlpha(0xFF94A3B8, 88)
                : withAlpha(0xFF0F172A, 38));
        canvas.drawRoundRect(compassRect, pillH * 0.5f, pillH * 0.5f, strokePaint);

        Paint.FontMetrics fm = compassText.getFontMetrics();
        float baseline = compassRect.centerY() - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText("N", compassRect.left + 5.5f * u, baseline, compassText);
        canvas.drawText("▲", compassRect.left + 7.5f * u + nW, baseline, arrowPaint);

        String cleanAttr = safeTrim(attributionText);
        if (!cleanAttr.isEmpty()) {
            Paint attrText = new Paint(Paint.ANTI_ALIAS_FLAG);
            attrText.setTextSize(7.6f * u);
            attrText.setColor(palette.isDark ? 0xFFCBD5E1 : 0xFF334155);
            float attrW = attrText.measureText(cleanAttr);
            float attrPillH = 14.5f * u;
            float attrRight = compassRect.left - 5f * u;
            float attrLeft = attrRight - attrW - 9f * u;
            if (attrLeft > width * 0.38f) {
                RectF attrRect = new RectF(
                        attrLeft,
                        compassRect.centerY() - attrPillH * 0.5f,
                        attrRight,
                        compassRect.centerY() + attrPillH * 0.5f
                );
                Paint attrBg = new Paint(Paint.ANTI_ALIAS_FLAG);
                attrBg.setColor(palette.isDark
                        ? withAlpha(0xFF0F182E, 178)
                        : withAlpha(COLOR_WHITE, 198));
                canvas.drawRoundRect(attrRect, attrPillH * 0.5f, attrPillH * 0.5f, attrBg);
                Paint.FontMetrics afm = attrText.getFontMetrics();
                float attrBase = attrRect.centerY() - (afm.ascent + afm.descent) * 0.5f;
                canvas.drawText(cleanAttr, attrRect.left + 4.5f * u, attrBase, attrText);
            }
        }
    }

    // =========================================================================
    // Non-GPS Mode: Honest Stepped Journey Rail + Glossy Milestone Cards
    // =========================================================================

    private static void drawSteppedJourneyRail(
            @NonNull Canvas canvas,
            float width,
            @NonNull List<PositionedNode> nodes,
            @NonNull float[] px,
            @NonNull float[] py,
            @NonNull AppThemeStyler.Palette palette,
            float u
    ) {
        if (nodes.size() < 2) {
            return;
        }

        Paint railTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        railTrackPaint.setStyle(Paint.Style.STROKE);
        railTrackPaint.setStrokeCap(Paint.Cap.ROUND);
        railTrackPaint.setStrokeWidth(6.4f * u);
        railTrackPaint.setColor(withAlpha(palette.stroke, palette.isDark ? 120 : 145));

        Paint completedGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        completedGlowPaint.setStyle(Paint.Style.STROKE);
        completedGlowPaint.setStrokeCap(Paint.Cap.ROUND);
        completedGlowPaint.setStrokeWidth(5.8f * u);
        completedGlowPaint.setColor(withAlpha(COLOR_EMERALD, palette.isDark ? 56 : 42));

        Paint completedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        completedPaint.setStyle(Paint.Style.STROKE);
        completedPaint.setStrokeCap(Paint.Cap.ROUND);
        completedPaint.setStrokeWidth(3.0f * u);
        completedPaint.setColor(COLOR_EMERALD);

        Paint pendingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pendingPaint.setStyle(Paint.Style.STROKE);
        pendingPaint.setStrokeCap(Paint.Cap.ROUND);
        pendingPaint.setStrokeWidth(2.4f * u);
        pendingPaint.setColor(withAlpha(palette.primary, palette.isDark ? 195 : 170));
        pendingPaint.setPathEffect(new DashPathEffect(new float[] { 6f * u, 4.5f * u }, 0f));

        Path segmentPath = new Path();
        for (int i = 0; i < nodes.size() - 1; i++) {
            float x0 = px[i];
            float y0 = py[i];
            float x1 = px[i + 1];
            float y1 = py[i + 1];

            segmentPath.reset();
            segmentPath.moveTo(x0, y0);
            float dx = x1 - x0;
            float dy = y1 - y0;

            if (Math.abs(dx) < 6f * u && Math.abs(dy) > 10f * u) {
                float bowOffset = (x0 >= width * 0.5f) ? 18f * u : -18f * u;
                float ctrlX = clamp(x0 + bowOffset, 10f * u, width - 10f * u);
                segmentPath.cubicTo(ctrlX, y0, ctrlX, y1, x1, y1);
            } else if (Math.abs(dx) >= Math.abs(dy) * 0.65f) {
                float midX = (x0 + x1) * 0.5f;
                float gentleArch = Math.abs(dy) < 4f * u
                        ? ((i % 2 == 0 ? -1f : 1f) * Math.min(6f * u, Math.abs(dx) * 0.08f))
                        : 0f;
                segmentPath.cubicTo(midX, y0 + gentleArch, midX, y1 + gentleArch, x1, y1);
            } else {
                float midY = (y0 + y1) * 0.5f;
                segmentPath.cubicTo(x0, midY, x1, midY, x1, y1);
            }

            canvas.drawPath(segmentPath, railTrackPaint);
            boolean bothCompleted = nodes.get(i).stop.completed && nodes.get(i + 1).stop.completed;
            if (bothCompleted) {
                canvas.drawPath(segmentPath, completedGlowPaint);
                canvas.drawPath(segmentPath, completedPaint);
            } else {
                canvas.drawPath(segmentPath, pendingPaint);
            }
        }
    }

    private static void drawMilestoneNodesAndCards(
            @NonNull Canvas canvas,
            float width,
            float height,
            float headerBottomY,
            @NonNull List<PositionedNode> nodes,
            @NonNull float[] px,
            @NonNull float[] py,
            int selectedNodeIndex,
            @NonNull AppThemeStyler.Palette palette,
            float u
    ) {
        float badgeRadius = 11f * u;
        int count = nodes.size();

        if (selectedNodeIndex >= 0 && selectedNodeIndex < count) {
            PositionedNode selectedNode = nodes.get(selectedNodeIndex);
            int haloAccent = selectedNode.stop.completed ? COLOR_EMERALD : palette.primary;
            Paint haloFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            haloFillPaint.setStyle(Paint.Style.FILL);
            haloFillPaint.setColor(withAlpha(haloAccent, palette.isDark ? 64 : 44));
            canvas.drawCircle(px[selectedNodeIndex], py[selectedNodeIndex], 18.5f * u, haloFillPaint);

            Paint haloRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            haloRingPaint.setStyle(Paint.Style.STROKE);
            haloRingPaint.setStrokeWidth(1.5f * u);
            haloRingPaint.setColor(withAlpha(haloAccent, palette.isDark ? 210 : 185));
            canvas.drawCircle(px[selectedNodeIndex], py[selectedNodeIndex], 15.2f * u, haloRingPaint);
        }

        Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadowPaint.setStyle(Paint.Style.FILL);
        shadowPaint.setColor(withAlpha(0xFF0F172A, palette.isDark ? 95 : 34));

        Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rimPaint.setStyle(Paint.Style.FILL);
        rimPaint.setColor(palette.isDark ? 0xFFE2E8F0 : COLOR_WHITE);

        Paint completedFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        completedFillPaint.setStyle(Paint.Style.FILL);
        completedFillPaint.setColor(COLOR_EMERALD);

        Paint pendingFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pendingFillPaint.setStyle(Paint.Style.FILL);
        pendingFillPaint.setColor(palette.surface);

        Paint pendingBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pendingBorderPaint.setStyle(Paint.Style.STROKE);
        pendingBorderPaint.setStrokeWidth(2f * u);
        pendingBorderPaint.setColor(palette.primary);

        Paint numberPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        numberPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        numberPaint.setTextAlign(Paint.Align.CENTER);

        Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        labelPaint.setTextSize(10f * u);
        labelPaint.setColor(palette.textPrimary);
        labelPaint.setTextAlign(Paint.Align.CENTER);

        Paint cardBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardBgPaint.setStyle(Paint.Style.FILL);
        cardBgPaint.setColor(withAlpha(palette.surface, palette.isDark ? 228 : 242));

        Paint cardStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardStrokePaint.setStyle(Paint.Style.STROKE);
        cardStrokePaint.setStrokeWidth(Math.max(1f, 0.9f * u));

        Paint.FontMetrics labelFm = labelPaint.getFontMetrics();
        float labelTextH = labelFm.descent - labelFm.ascent;
        float cardH = labelTextH + 6f * u;

        for (int i = 0; i < count; i++) {
            PositionedNode node = nodes.get(i);
            float cx = px[i];
            float cy = py[i];
            boolean isSelected = (i == selectedNodeIndex);
            float r = isSelected ? badgeRadius * 1.08f : badgeRadius;

            // Soft drop shadow
            canvas.drawCircle(cx, cy + 1.8f * u, r + 2.0f * u, shadowPaint);
            canvas.drawCircle(cx, cy, r + 1.8f * u, rimPaint);
            if (node.stop.completed) {
                canvas.drawCircle(cx, cy, r, completedFillPaint);
                numberPaint.setColor(COLOR_WHITE);
            } else {
                canvas.drawCircle(cx, cy, r, pendingFillPaint);
                canvas.drawCircle(cx, cy, r - 1f * u, pendingBorderPaint);
                numberPaint.setColor(palette.primary);
            }

            String numText = String.valueOf(node.displayNumber);
            numberPaint.setTextSize((numText.length() >= 2 ? 9.4f : 10.4f) * u);
            Paint.FontMetrics nfm = numberPaint.getFontMetrics();
            float numBaseline = cy - (nfm.ascent + nfm.descent) * 0.5f;
            canvas.drawText(numText, cx, numBaseline, numberPaint);

            // Glossy milestone card pill
            String labelText = truncateStopLabel(node.stop.label, node.displayNumber);
            float textW = labelPaint.measureText(labelText);
            float cardW = textW + 12f * u;

            boolean preferBelow = (i % 2 == 0);
            float aboveCenterY = cy - r - 4.5f * u - cardH * 0.5f;
            float belowCenterY = cy + r + 4.5f * u + cardH * 0.5f;

            float pillCenterY;
            if (preferBelow) {
                pillCenterY = (belowCenterY + cardH * 0.5f <= height - 5f * u)
                        ? belowCenterY
                        : aboveCenterY;
            } else {
                pillCenterY = (aboveCenterY - cardH * 0.5f >= headerBottomY + 4f * u)
                        ? aboveCenterY
                        : belowCenterY;
            }
            pillCenterY = clamp(
                    pillCenterY,
                    headerBottomY + 3f * u + cardH * 0.5f,
                    height - 4f * u - cardH * 0.5f
            );

            float minCenterX = 6f * u + cardW * 0.5f;
            float maxCenterX = Math.max(minCenterX, width - 6f * u - cardW * 0.5f);
            float pillCenterX = clamp(cx, minCenterX, maxCenterX);

            RectF cardRect = new RectF(
                    pillCenterX - cardW * 0.5f,
                    pillCenterY - cardH * 0.5f,
                    pillCenterX + cardW * 0.5f,
                    pillCenterY + cardH * 0.5f
            );
            float corner = 8f * u;
            RectF cardShadow = new RectF(
                    cardRect.left,
                    cardRect.top + 1.2f * u,
                    cardRect.right,
                    cardRect.bottom + 1.2f * u
            );
            canvas.drawRoundRect(cardShadow, corner, corner, shadowPaint);
            canvas.drawRoundRect(cardRect, corner, corner, cardBgPaint);
            cardStrokePaint.setColor(isSelected
                    ? withAlpha(node.stop.completed ? COLOR_EMERALD : palette.primary, 220)
                    : withAlpha(palette.stroke, palette.isDark ? 190 : 210));
            canvas.drawRoundRect(cardRect, corner, corner, cardStrokePaint);

            float labelBaseline = pillCenterY - (labelFm.ascent + labelFm.descent) * 0.5f;
            canvas.drawText(labelText, pillCenterX, labelBaseline, labelPaint);
        }
    }

    private static void drawCardBorder(
            @NonNull Canvas canvas,
            @NonNull RectF cardRect,
            float cornerRadius,
            float borderWidth,
            @NonNull AppThemeStyler.Palette palette
    ) {
        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(borderWidth);
        borderPaint.setColor(palette.stroke);
        canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, borderPaint);
    }

    private static float evalQuad(float p0, float p1, float p2, float t) {
        float inv = 1f - t;
        return inv * inv * p0 + 2f * inv * t * p1 + t * t * p2;
    }

    private static float evalQuadTangent(float p0, float p1, float p2, float t) {
        return 2f * (1f - t) * (p1 - p0) + 2f * t * (p2 - p1);
    }

    @NonNull
    private static String formatLegDistance(double meters) {
        if (meters >= 1000.0) {
            return String.format(Locale.US, "%.1fkm", meters / 1000.0);
        }
        return String.format(Locale.US, "%dm", Math.max(1, (int) Math.round(meters)));
    }

    private static int withAlpha(int color, int alpha) {
        int clampedAlpha = Math.max(0, Math.min(255, alpha));
        return (color & 0x00FFFFFF) | (clampedAlpha << 24);
    }

    private static int blendColors(int fromColor, int toColor, float ratio) {
        float t = clamp(ratio, 0f, 1f);
        float inv = 1f - t;
        int a = Math.round(((fromColor >>> 24) & 0xFF) * inv + ((toColor >>> 24) & 0xFF) * t);
        int r = Math.round(((fromColor >>> 16) & 0xFF) * inv + ((toColor >>> 16) & 0xFF) * t);
        int g = Math.round(((fromColor >>> 8) & 0xFF) * inv + ((toColor >>> 8) & 0xFF) * t);
        int b = Math.round((fromColor & 0xFF) * inv + (toColor & 0xFF) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static float clamp(float value, float min, float max) {
        if (Float.isNaN(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    private static double clampDouble(double value, double min, double max) {
        if (Double.isNaN(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    @NonNull
    private static String safeTrim(@Nullable String text) {
        return text == null ? "" : text.trim();
    }

    private static boolean isBlank(@Nullable String text) {
        return text == null || text.trim().isEmpty();
    }

    private static final class LegBadgeSpec {
        final float x;
        final float y;
        final String label;
        final boolean completed;

        LegBadgeSpec(float x, float y, String label, boolean completed) {
            this.x = x;
            this.y = y;
            this.label = label;
            this.completed = completed;
        }
    }
}
