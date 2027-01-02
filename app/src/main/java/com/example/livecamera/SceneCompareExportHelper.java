package com.example.livecamera;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.text.TextPaint;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Renders 1440px-wide themed pilgrimage comparison souvenir images (curtain composite,
 * stacked top/bottom diptych, or side-by-side diptych) and exports them via FileProvider
 * share sheet or MediaStore gallery.
 */
public final class SceneCompareExportHelper {

    public static final int EXPORT_WIDTH = 1440;

    public static final int LAYOUT_CURTAIN = 0;
    public static final int LAYOUT_STACKED = 1;
    public static final int LAYOUT_SIDE_BY_SIDE = 2;
    public static final int LAYOUT_DIAGONAL = 3;
    public static final int LAYOUT_FILMSTRIP = 4;

    public static final String FOOTER_BRAND_BADGE = "✦ 巡礼相机";

    private static final float OUTER_MARGIN = 48f;
    private static final float CARD_PADDING = 44f;
    private static final float HEADER_HEIGHT = 128f;
    private static final float FOOTER_HEIGHT = 96f;
    private static final float SECTION_GAP = 28f;
    private static final float PANEL_GAP = 22f;

    private SceneCompareExportHelper() {
    }

    public static final class Box {
        public final float left;
        public final float top;
        public final float right;
        public final float bottom;

        public Box(float left, float top, float right, float bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        public float width() {
            return right - left;
        }

        public float height() {
            return bottom - top;
        }

        @NonNull
        public RectF toRectF() {
            return new RectF(left, top, right, bottom);
        }
    }

    public static final class CompositeLayoutMetrics {
        public final int layoutMode;
        public final int canvasWidth;
        public final int canvasHeight;
        public final Box cardBox;
        public final Box headerBox;
        public final Box primaryPanelBox;
        @Nullable
        public final Box secondaryPanelBox;
        public final Box footerBox;

        CompositeLayoutMetrics(
                int layoutMode,
                int canvasWidth,
                int canvasHeight,
                @NonNull Box cardBox,
                @NonNull Box headerBox,
                @NonNull Box primaryPanelBox,
                @Nullable Box secondaryPanelBox,
                @NonNull Box footerBox
        ) {
            this.layoutMode = layoutMode;
            this.canvasWidth = canvasWidth;
            this.canvasHeight = canvasHeight;
            this.cardBox = cardBox;
            this.headerBox = headerBox;
            this.primaryPanelBox = primaryPanelBox;
            this.secondaryPanelBox = secondaryPanelBox;
            this.footerBox = footerBox;
        }
    }

    public static final class ExportRequest {
        @NonNull
        public final Bitmap animeBitmap;
        @NonNull
        public final Bitmap realBitmap;
        public final int layoutMode;
        public final int compareMode;
        public final float splitFraction;
        public final float overlayAlpha;
        public final float realScale;
        public final float realOffsetXFraction;
        public final float realOffsetYFraction;
        @Nullable
        public final String animeTitle;
        @Nullable
        public final String spotSubtitle;
        @Nullable
        public final String sourceAttribution;
        public final long timestampMs;
        public final int syncScorePercent;
        @Nullable
        public final String syncGradeLabel;
        @Nullable
        public final int[] paletteColors;

        public ExportRequest(
                @NonNull Bitmap animeBitmap,
                @NonNull Bitmap realBitmap,
                int layoutMode,
                int compareMode,
                float splitFraction,
                float overlayAlpha,
                float realScale,
                float realOffsetXFraction,
                float realOffsetYFraction,
                @Nullable String animeTitle,
                @Nullable String spotSubtitle,
                @Nullable String sourceAttribution,
                long timestampMs
        ) {
            this(
                    animeBitmap,
                    realBitmap,
                    layoutMode,
                    compareMode,
                    splitFraction,
                    overlayAlpha,
                    realScale,
                    realOffsetXFraction,
                    realOffsetYFraction,
                    animeTitle,
                    spotSubtitle,
                    sourceAttribution,
                    timestampMs,
                    0,
                    null,
                    null
            );
        }

        public ExportRequest(
                @NonNull Bitmap animeBitmap,
                @NonNull Bitmap realBitmap,
                int layoutMode,
                int compareMode,
                float splitFraction,
                float overlayAlpha,
                float realScale,
                float realOffsetXFraction,
                float realOffsetYFraction,
                @Nullable String animeTitle,
                @Nullable String spotSubtitle,
                @Nullable String sourceAttribution,
                long timestampMs,
                int syncScorePercent,
                @Nullable String syncGradeLabel,
                @Nullable int[] paletteColors
        ) {
            this.animeBitmap = animeBitmap;
            this.realBitmap = realBitmap;
            this.layoutMode = layoutMode;
            this.compareMode = compareMode;
            this.splitFraction = splitFraction;
            this.overlayAlpha = overlayAlpha;
            this.realScale = realScale;
            this.realOffsetXFraction = realOffsetXFraction;
            this.realOffsetYFraction = realOffsetYFraction;
            this.animeTitle = animeTitle;
            this.spotSubtitle = spotSubtitle;
            this.sourceAttribution = sourceAttribution;
            this.timestampMs = timestampMs > 0L ? timestampMs : System.currentTimeMillis();
            this.syncScorePercent = Math.max(0, Math.min(99, syncScorePercent));
            this.syncGradeLabel = syncGradeLabel;
            this.paletteColors = paletteColors;
        }
    }

    @NonNull
    public static CompositeLayoutMetrics computeLayout(int layoutMode, int refWidth, int refHeight) {
        int safeLayout = (layoutMode == LAYOUT_STACKED
                || layoutMode == LAYOUT_SIDE_BY_SIDE
                || layoutMode == LAYOUT_DIAGONAL
                || layoutMode == LAYOUT_FILMSTRIP)
                ? layoutMode
                : LAYOUT_CURTAIN;
        float rawAspect = (refWidth > 0 && refHeight > 0)
                ? ((float) refWidth / (float) refHeight)
                : (16f / 9f);

        float contentLeft = OUTER_MARGIN + CARD_PADDING;
        float contentRight = EXPORT_WIDTH - OUTER_MARGIN - CARD_PADDING;
        float contentWidth = contentRight - contentLeft;

        float headerTop = OUTER_MARGIN + CARD_PADDING;
        float headerBottom = headerTop + HEADER_HEIGHT;
        Box headerBox = new Box(contentLeft, headerTop, contentRight, headerBottom);

        float mediaTop = headerBottom + SECTION_GAP;
        Box primaryPanel;
        Box secondaryPanel = null;
        float mediaBottom;

        if (safeLayout == LAYOUT_STACKED) {
            float clampedAspect = Math.max(1.25f, Math.min(2.10f, rawAspect));
            float panelHeight = Math.round(contentWidth / clampedAspect);
            primaryPanel = new Box(contentLeft, mediaTop, contentRight, mediaTop + panelHeight);
            float secondTop = primaryPanel.bottom + PANEL_GAP;
            secondaryPanel = new Box(contentLeft, secondTop, contentRight, secondTop + panelHeight);
            mediaBottom = secondaryPanel.bottom;
        } else if (safeLayout == LAYOUT_SIDE_BY_SIDE) {
            float panelWidth = (contentWidth - PANEL_GAP) * 0.5f;
            float clampedAspect = Math.max(0.75f, Math.min(1.50f, rawAspect));
            float panelHeight = Math.round(panelWidth / clampedAspect);
            primaryPanel = new Box(contentLeft, mediaTop, contentLeft + panelWidth, mediaTop + panelHeight);
            float rightLeft = primaryPanel.right + PANEL_GAP;
            secondaryPanel = new Box(rightLeft, mediaTop, contentRight, mediaTop + panelHeight);
            mediaBottom = primaryPanel.bottom;
        } else if (safeLayout == LAYOUT_FILMSTRIP) {
            float innerFilmWidth = contentWidth - 116f;
            float clampedAspect = Math.max(1.45f, Math.min(2.10f, rawAspect));
            float singleFrameHeight = Math.round(innerFilmWidth / clampedAspect);
            float totalFilmHeight = singleFrameHeight * 3f + 36f * 2f + 44f * 2f;
            primaryPanel = new Box(contentLeft, mediaTop, contentRight, mediaTop + totalFilmHeight);
            mediaBottom = primaryPanel.bottom;
        } else {
            float clampedAspect = Math.max(0.75f, Math.min(2.00f, rawAspect));
            float panelHeight = Math.round(contentWidth / clampedAspect);
            primaryPanel = new Box(contentLeft, mediaTop, contentRight, mediaTop + panelHeight);
            mediaBottom = primaryPanel.bottom;
        }

        float footerTop = mediaBottom + SECTION_GAP;
        float footerBottom = footerTop + FOOTER_HEIGHT;
        Box footerBox = new Box(contentLeft, footerTop, contentRight, footerBottom);

        float cardBottom = footerBottom + CARD_PADDING;
        int canvasHeight = Math.round(cardBottom + OUTER_MARGIN);
        Box cardBox = new Box(OUTER_MARGIN, OUTER_MARGIN, EXPORT_WIDTH - OUTER_MARGIN, cardBottom);

        return new CompositeLayoutMetrics(
                safeLayout,
                EXPORT_WIDTH,
                canvasHeight,
                cardBox,
                headerBox,
                primaryPanel,
                secondaryPanel,
                footerBox
        );
    }

    @NonNull
    public static String layoutLabel(int layoutMode) {
        if (layoutMode == LAYOUT_STACKED) {
            return "上下双联";
        }
        if (layoutMode == LAYOUT_SIDE_BY_SIDE) {
            return "左右双联";
        }
        if (layoutMode == LAYOUT_DIAGONAL) {
            return "时空斜切";
        }
        if (layoutMode == LAYOUT_FILMSTRIP) {
            return "35mm 胶片";
        }
        return "拉帘同框";
    }

    @NonNull
    public static String sanitizeDisplayTitle(@Nullable String rawTitle) {
        if (rawTitle == null) {
            return "圣地同框对照";
        }
        String cleaned = rawTitle.trim();
        while (cleaned.startsWith("✦")) {
            cleaned = cleaned.substring(1).trim();
        }
        return cleaned.isEmpty() ? "圣地同框对照" : cleaned;
    }

    @Nullable
    public static String formatSourceAttribution(@Nullable String rawSource) {
        if (rawSource == null) {
            return null;
        }
        String cleaned = rawSource.trim();
        if (cleaned.startsWith("来源：")) {
            cleaned = cleaned.substring(3).trim();
        } else if (cleaned.startsWith("来源:")) {
            cleaned = cleaned.substring(3).trim();
        }
        if (cleaned.endsWith("↗")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1).trim();
        }
        if (cleaned.isEmpty()) {
            return null;
        }
        return "图源：" + cleaned;
    }

    @NonNull
    public static Bitmap renderSouvenirBitmap(@NonNull Context context, @NonNull ExportRequest request) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(context);
        CompositeLayoutMetrics metrics = computeLayout(
                request.layoutMode,
                request.animeBitmap.getWidth(),
                request.animeBitmap.getHeight()
        );

        Bitmap out = Bitmap.createBitmap(metrics.canvasWidth, metrics.canvasHeight, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);

        // 1. Themed backdrop (luminous sky gradient in light themes, starry night indigo in dark)
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int bgStart = palette.isDark ? Color.parseColor("#0B1022") : palette.softPrimaryBg;
        int bgMid = palette.isDark ? Color.parseColor("#111932") : palette.surfaceElevated;
        int bgEnd = palette.isDark ? Color.parseColor("#161F3E") : blendColors(palette.softPrimaryBg, palette.secondaryAccent, 0.14f);
        bgPaint.setShader(new LinearGradient(
                0f, 0f, metrics.canvasWidth, metrics.canvasHeight,
                new int[] {bgStart, bgMid, bgEnd},
                new float[] {0f, 0.55f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0f, 0f, metrics.canvasWidth, metrics.canvasHeight, bgPaint);

        // 2. Main souvenir card with hairline stroke
        RectF cardRect = metrics.cardBox.toRectF();
        Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardPaint.setColor(palette.surface);
        canvas.drawRoundRect(cardRect, 40f, 40f, cardPaint);

        Paint cardStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardStroke.setStyle(Paint.Style.STROKE);
        cardStroke.setStrokeWidth(2.5f);
        cardStroke.setColor(palette.stroke);
        canvas.drawRoundRect(cardRect, 40f, 40f, cardStroke);

        // 3. Header: layout pill on right + anime work title & spot subtitle on left
        RectF headerRect = metrics.headerBox.toRectF();
        String modeTag = layoutLabel(metrics.layoutMode);
        Paint tagTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        tagTextPaint.setTextSize(26f);
        tagTextPaint.setFakeBoldText(true);
        tagTextPaint.setColor(palette.primary);
        float tagTextW = tagTextPaint.measureText(modeTag);
        float tagBoxW = tagTextW + 44f;
        float tagBoxH = 54f;
        RectF tagRect = new RectF(
                headerRect.right - tagBoxW,
                headerRect.top + 8f,
                headerRect.right,
                headerRect.top + 8f + tagBoxH
        );
        Paint tagBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        tagBgPaint.setColor(palette.softPrimaryBg);
        canvas.drawRoundRect(tagRect, tagBoxH * 0.5f, tagBoxH * 0.5f, tagBgPaint);

        Paint tagStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        tagStrokePaint.setStyle(Paint.Style.STROKE);
        tagStrokePaint.setStrokeWidth(2f);
        tagStrokePaint.setColor(palette.stroke);
        canvas.drawRoundRect(tagRect, tagBoxH * 0.5f, tagBoxH * 0.5f, tagStrokePaint);

        Paint.FontMetrics tagFm = tagTextPaint.getFontMetrics();
        float tagBaseline = tagRect.centerY() - (tagFm.ascent + tagFm.descent) * 0.5f;
        canvas.drawText(modeTag, tagRect.left + 22f, tagBaseline, tagTextPaint);

        float rightBoundaryForTitle = tagRect.left;
        if (request.syncScorePercent > 0) {
            String grade = (request.syncGradeLabel != null && !request.syncGradeLabel.trim().isEmpty())
                    ? request.syncGradeLabel.trim()
                    : SceneCompositionAnalyzer.classifyTier(request.syncScorePercent).label;
            String syncTag = "同步率 " + request.syncScorePercent + "% · " + grade;
            Paint syncTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            syncTextPaint.setTextSize(24f);
            syncTextPaint.setFakeBoldText(true);
            boolean strongMatch = request.syncScorePercent >= 72;
            int syncBgColor = strongMatch
                    ? (palette.isDark ? Color.parseColor("#183C33") : Color.parseColor("#E3F9F3"))
                    : palette.softPrimaryBg;
            int syncFgColor = strongMatch
                    ? (palette.isDark ? Color.parseColor("#6EE7B7") : Color.parseColor("#0F7B58"))
                    : palette.primary;
            syncTextPaint.setColor(syncFgColor);
            float syncW = syncTextPaint.measureText(syncTag) + 36f;
            RectF syncRect = new RectF(
                    tagRect.left - 14f - syncW,
                    tagRect.top,
                    tagRect.left - 14f,
                    tagRect.bottom
            );
            Paint syncBg = new Paint(Paint.ANTI_ALIAS_FLAG);
            syncBg.setColor(syncBgColor);
            canvas.drawRoundRect(syncRect, tagBoxH * 0.5f, tagBoxH * 0.5f, syncBg);
            Paint.FontMetrics syncFm = syncTextPaint.getFontMetrics();
            canvas.drawText(
                    syncTag,
                    syncRect.left + 18f,
                    syncRect.centerY() - (syncFm.ascent + syncFm.descent) * 0.5f,
                    syncTextPaint
            );
            rightBoundaryForTitle = syncRect.left;
        }

        float maxTitleW = Math.max(200f, rightBoundaryForTitle - headerRect.left - 24f);
        TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(palette.textPrimary);
        titlePaint.setTextSize(42f);
        titlePaint.setFakeBoldText(true);
        String displayTitle = sanitizeDisplayTitle(request.animeTitle);
        CharSequence ellipsizedTitle = TextUtils.ellipsize(
                displayTitle, titlePaint, maxTitleW, TextUtils.TruncateAt.END);
        Paint.FontMetrics titleFm = titlePaint.getFontMetrics();
        canvas.drawText(
                ellipsizedTitle, 0, ellipsizedTitle.length(),
                headerRect.left,
                headerRect.top - titleFm.ascent + 4f,
                titlePaint
        );

        String subtitle = request.spotSubtitle != null ? request.spotSubtitle.trim() : "";
        if (!subtitle.isEmpty()) {
            TextPaint subPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            subPaint.setColor(palette.textSecondary);
            subPaint.setTextSize(28f);
            CharSequence ellipsizedSub = TextUtils.ellipsize(
                    subtitle, subPaint, maxTitleW, TextUtils.TruncateAt.END);
            Paint.FontMetrics subFm = subPaint.getFontMetrics();
            canvas.drawText(
                    ellipsizedSub, 0, ellipsizedSub.length(),
                    headerRect.left,
                    headerRect.top + 74f - subFm.ascent,
                    subPaint
            );
        }

        // 4. Comparison media frame(s)
        float panelCorner = 26f;
        Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        Paint panelBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        panelBgPaint.setColor(Color.parseColor("#0F1426"));
        Paint panelBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        panelBorderPaint.setStyle(Paint.Style.STROKE);
        panelBorderPaint.setStrokeWidth(2f);
        panelBorderPaint.setColor(palette.stroke);

        if (metrics.layoutMode == LAYOUT_CURTAIN || metrics.layoutMode == LAYOUT_DIAGONAL) {
            RectF panelRect = metrics.primaryPanelBox.toRectF();
            int effectiveCompareMode = metrics.layoutMode == LAYOUT_DIAGONAL
                    ? SceneCompareView.MODE_DIAGONAL
                    : request.compareMode;
            drawRoundedPanel(canvas, panelRect, panelCorner, panelBgPaint, panelBorderPaint, () ->
                    SceneCompareView.renderCompositeToRect(
                            canvas,
                            panelRect,
                            request.animeBitmap,
                            request.realBitmap,
                            effectiveCompareMode,
                            request.splitFraction,
                            request.overlayAlpha,
                            request.realScale,
                            request.realOffsetXFraction,
                            request.realOffsetYFraction,
                            true,
                            "动画原片",
                            "实拍巡礼"
                    )
            );
        } else if (metrics.layoutMode == LAYOUT_FILMSTRIP) {
            RectF filmRect = metrics.primaryPanelBox.toRectF();
            drawFilmstripPanel(canvas, filmRect, request, bmpPaint);
        } else {
            RectF animeRect = metrics.primaryPanelBox.toRectF();
            RectF realRect = metrics.secondaryPanelBox != null
                    ? metrics.secondaryPanelBox.toRectF()
                    : animeRect;
            drawRoundedPanel(canvas, animeRect, panelCorner, panelBgPaint, panelBorderPaint, () -> {
                SceneCompareView.drawAlignedCenterCrop(
                        canvas, request.animeBitmap, animeRect, 1f, 0f, 0f, bmpPaint);
                drawPanelTag(canvas, "动画原片", animeRect.left + 22f, animeRect.top + 22f, false);
            });
            drawRoundedPanel(canvas, realRect, panelCorner, panelBgPaint, panelBorderPaint, () -> {
                SceneCompareView.drawAlignedCenterCrop(
                        canvas,
                        request.realBitmap,
                        realRect,
                        request.realScale,
                        request.realOffsetXFraction,
                        request.realOffsetYFraction,
                        bmpPaint
                );
                drawPanelTag(canvas, "实拍巡礼", realRect.right - 22f, realRect.top + 22f, true);
            });
        }

        // 5. Footer: hairline divider, optional source attribution + date on left, brand pill on right
        RectF footerRect = metrics.footerBox.toRectF();
        Paint hairlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        hairlinePaint.setColor(palette.stroke);
        hairlinePaint.setStrokeWidth(2f);
        canvas.drawLine(footerRect.left, footerRect.top, footerRect.right, footerRect.top, hairlinePaint);

        // Brand footer badge pill: "✦ 巡礼相机"
        Paint badgeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        badgeTextPaint.setColor(palette.primaryButtonFg);
        badgeTextPaint.setTextSize(26f);
        badgeTextPaint.setFakeBoldText(true);
        float badgeTextW = badgeTextPaint.measureText(FOOTER_BRAND_BADGE);
        float badgeW = badgeTextW + 46f;
        float badgeH = 54f;
        float badgeTop = footerRect.top + (footerRect.height() - badgeH) * 0.5f + 6f;
        RectF badgeRect = new RectF(footerRect.right - badgeW, badgeTop, footerRect.right, badgeTop + badgeH);

        Paint badgeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        badgeBgPaint.setShader(new LinearGradient(
                badgeRect.left, badgeRect.top, badgeRect.right, badgeRect.bottom,
                palette.primaryButtonBg, palette.primary,
                Shader.TileMode.CLAMP
        ));
        canvas.drawRoundRect(badgeRect, badgeH * 0.5f, badgeH * 0.5f, badgeBgPaint);

        Paint.FontMetrics badgeFm = badgeTextPaint.getFontMetrics();
        float badgeBaseline = badgeRect.centerY() - (badgeFm.ascent + badgeFm.descent) * 0.5f;
        canvas.drawText(FOOTER_BRAND_BADGE, badgeRect.left + 23f, badgeBaseline, badgeTextPaint);

        // Left metadata: optional 5-color cinema palette swatches + date & source attribution
        float metaLeft = footerRect.left;
        if (request.paletteColors != null && request.paletteColors.length > 0) {
            float swatchW = 30f;
            float swatchH = 30f;
            float swatchGap = 8f;
            float swatchTop = badgeRect.centerY() - swatchH * 0.5f;
            Paint swatchPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            Paint swatchBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
            swatchBorder.setStyle(Paint.Style.STROKE);
            swatchBorder.setStrokeWidth(1.5f);
            swatchBorder.setColor(palette.stroke);
            int swatchCount = Math.min(5, request.paletteColors.length);
            for (int i = 0; i < swatchCount; i++) {
                float sx = metaLeft + i * (swatchW + swatchGap);
                RectF sr = new RectF(sx, swatchTop, sx + swatchW, swatchTop + swatchH);
                swatchPaint.setColor(request.paletteColors[i] | 0xFF000000);
                canvas.drawRoundRect(sr, 9f, 9f, swatchPaint);
                canvas.drawRoundRect(sr, 9f, 9f, swatchBorder);
            }
            metaLeft += swatchCount * swatchW + Math.max(0, swatchCount - 1) * swatchGap + 24f;
        }

        String dateText = new SimpleDateFormat("yyyy.MM.dd", Locale.CHINA)
                .format(new Date(request.timestampMs));
        String sourceText = formatSourceAttribution(request.sourceAttribution);
        String metaLine = sourceText != null ? (dateText + "  ·  " + sourceText) : dateText;

        float maxMetaW = Math.max(160f, badgeRect.left - metaLeft - 20f);
        TextPaint metaPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        metaPaint.setColor(palette.textSecondary);
        metaPaint.setTextSize(25f);
        CharSequence ellipsizedMeta = TextUtils.ellipsize(
                metaLine, metaPaint, maxMetaW, TextUtils.TruncateAt.END);
        Paint.FontMetrics metaFm = metaPaint.getFontMetrics();
        float metaBaseline = badgeRect.centerY() - (metaFm.ascent + metaFm.descent) * 0.5f;
        canvas.drawText(ellipsizedMeta, 0, ellipsizedMeta.length(), metaLeft, metaBaseline, metaPaint);

        return out;
    }

    private static void drawRoundedPanel(
            @NonNull Canvas canvas,
            @NonNull RectF rect,
            float cornerRadius,
            @NonNull Paint bgPaint,
            @NonNull Paint borderPaint,
            @NonNull Runnable contentDrawer
    ) {
        Path clip = new Path();
        clip.addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        canvas.drawRect(rect, bgPaint);
        contentDrawer.run();
        canvas.restore();
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint);
    }

    private static void drawFilmstripPanel(
            @NonNull Canvas canvas,
            @NonNull RectF filmRect,
            @NonNull ExportRequest request,
            @NonNull Paint bmpPaint
    ) {
        // Dark cinema 35mm film base with subtle warm charcoal sheen
        Paint filmBase = new Paint(Paint.ANTI_ALIAS_FLAG);
        filmBase.setColor(Color.parseColor("#111522"));
        canvas.drawRoundRect(filmRect, 24f, 24f, filmBase);

        Paint filmBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        filmBorder.setStyle(Paint.Style.STROKE);
        filmBorder.setStrokeWidth(2f);
        filmBorder.setColor(Color.parseColor("#2E3754"));
        canvas.drawRoundRect(filmRect, 24f, 24f, filmBorder);

        // 35mm sprocket perforations on left & right rails
        Paint sprocketPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        sprocketPaint.setColor(Color.parseColor("#E6EAF5"));
        float railOffset = 18f;
        float holeW = 24f;
        float holeH = 34f;
        float pitch = 68f;
        for (float y = filmRect.top + 32f; y + holeH <= filmRect.bottom - 24f; y += pitch) {
            RectF leftHole = new RectF(filmRect.left + railOffset, y, filmRect.left + railOffset + holeW, y + holeH);
            RectF rightHole = new RectF(filmRect.right - railOffset - holeW, y, filmRect.right - railOffset, y + holeH);
            canvas.drawRoundRect(leftHole, 6f, 6f, sprocketPaint);
            canvas.drawRoundRect(rightHole, 6f, 6f, sprocketPaint);
        }

        // 3 stacked cinema frames: 01A Reference, 02A Diagonal Synthesis, 03A Real Shot
        float padH = 58f;
        float padV = 44f;
        float gap = 36f;
        float frameW = filmRect.width() - padH * 2f;
        float frameH = (filmRect.height() - padV * 2f - gap * 2f) / 3f;

        Paint frameCodePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        frameCodePaint.setColor(Color.parseColor("#F5C469"));
        frameCodePaint.setTextSize(20f);
        frameCodePaint.setFakeBoldText(true);

        Paint frameStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        frameStroke.setStyle(Paint.Style.STROKE);
        frameStroke.setStrokeWidth(2f);
        frameStroke.setColor(Color.parseColor("#3E4A70"));

        String[] codes = { "01A  ·  ANIME FRAME", "02A  ·  TIME-WARP SPLIT", "03A  ·  PILGRIM SHOT" };
        String[] tags = { "动画原片", "时空斜切", "实拍巡礼" };

        for (int i = 0; i < 3; i++) {
            float top = filmRect.top + padV + i * (frameH + gap);
            RectF fRect = new RectF(filmRect.left + padH, top, filmRect.left + padH + frameW, top + frameH);
            canvas.drawText(codes[i], fRect.left + 6f, top - 10f, frameCodePaint);

            final int frameIdx = i;
            drawRoundedPanel(canvas, fRect, 14f, filmBase, frameStroke, () -> {
                if (frameIdx == 0) {
                    SceneCompareView.drawAlignedCenterCrop(
                            canvas, request.animeBitmap, fRect, 1f, 0f, 0f, bmpPaint);
                } else if (frameIdx == 1) {
                    SceneCompareView.renderCompositeToRect(
                            canvas,
                            fRect,
                            request.animeBitmap,
                            request.realBitmap,
                            SceneCompareView.MODE_DIAGONAL,
                            0.5f,
                            request.overlayAlpha,
                            request.realScale,
                            request.realOffsetXFraction,
                            request.realOffsetYFraction,
                            false,
                            null,
                            null
                    );
                } else {
                    SceneCompareView.drawAlignedCenterCrop(
                            canvas,
                            request.realBitmap,
                            fRect,
                            request.realScale,
                            request.realOffsetXFraction,
                            request.realOffsetYFraction,
                            bmpPaint
                    );
                }
                drawPanelTag(canvas, tags[frameIdx], fRect.right - 18f, fRect.top + 18f, true);
            });
        }
    }

    private static void drawPanelTag(
            @NonNull Canvas canvas,
            @NonNull String label,
            float anchorX,
            float topY,
            boolean alignRight
    ) {
        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(26f);
        textPaint.setFakeBoldText(true);
        float textW = textPaint.measureText(label);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textH = fm.descent - fm.ascent;
        float padH = 22f;
        float padV = 11f;
        float boxW = textW + padH * 2f;
        float boxH = textH + padV * 2f;
        float left = alignRight ? anchorX - boxW : anchorX;
        RectF pill = new RectF(left, topY, left + boxW, topY + boxH);

        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(Color.parseColor("#B8131830"));
        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(2f);
        stroke.setColor(Color.parseColor("#4DFFFFFF"));
        canvas.drawRoundRect(pill, boxH * 0.5f, boxH * 0.5f, bg);
        canvas.drawRoundRect(pill, boxH * 0.5f, boxH * 0.5f, stroke);
        canvas.drawText(label, left + padH, topY + padV - fm.ascent, textPaint);
    }

    private static int blendColors(int baseColor, int tintColor, float ratio) {
        float clamped = Math.max(0f, Math.min(1f, ratio));
        float inv = 1f - clamped;
        int r = Math.round(Color.red(baseColor) * inv + Color.red(tintColor) * clamped);
        int g = Math.round(Color.green(baseColor) * inv + Color.green(tintColor) * clamped);
        int b = Math.round(Color.blue(baseColor) * inv + Color.blue(tintColor) * clamped);
        return Color.rgb(r, g, b);
    }

    @NonNull
    public static File saveBitmapToShareCache(@NonNull Context context, @NonNull Bitmap bitmap) throws IOException {
        File exportDir = new File(context.getCacheDir(), "exports");
        if (!exportDir.exists() && !exportDir.mkdirs()) {
            throw new IOException("Unable to create share export directory");
        }
        File outFile = new File(exportDir, "scene_compare_" + System.currentTimeMillis() + ".png");
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)) {
                throw new IOException("Failed to encode comparison PNG");
            }
            fos.flush();
        }
        return outFile;
    }

    @NonNull
    public static Intent createShareIntent(
            @NonNull Context context,
            @NonNull File imageFile,
            @Nullable String title
    ) {
        Uri fileUri = FileProvider.getUriForFile(
                context,
                context.getPackageName() + ".fileprovider",
                imageFile
        );
        String subject = sanitizeDisplayTitle(title) + " · 圣地巡礼对照图";
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("image/png");
        shareIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, subject);
        shareIntent.setClipData(ClipData.newRawUri(subject, fileUri));
        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return Intent.createChooser(shareIntent, "分享圣地巡礼对照图");
    }

    @NonNull
    public static Uri saveBitmapToGallery(
            @NonNull Context context,
            @NonNull Bitmap bitmap,
            @Nullable String titlePrefix
    ) throws IOException {
        String safePrefix = sanitizeFileSegment(titlePrefix);
        return MediaStoreSaveHelper.saveBitmapToSystemAlbum(
                context,
                bitmap,
                "pilgrim_compare_" + safePrefix
        );
    }

    @NonNull
    private static String sanitizeFileSegment(@Nullable String value) {
        if (value == null) {
            return "scene";
        }
        String cleaned = value.trim().replaceAll("[^a-zA-Z0-9\\u4e00-\\u9fa5_-]+", "_");
        if (cleaned.length() > 24) {
            cleaned = cleaned.substring(0, 24);
        }
        return cleaned.isEmpty() ? "scene" : cleaned;
    }
}
