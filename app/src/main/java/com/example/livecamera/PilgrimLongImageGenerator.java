package com.example.livecamera;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Editorial 1080px Clear-Sky Journal vertical long-image renderer for both
 * Pilgrim Diary achievement summaries and Travel Plan roadbooks.
 */
public final class PilgrimLongImageGenerator {

    public static final int EXPORT_WIDTH = 1080;
    public static final int MAX_FEATURED_STOPS = 12;
    public static final int MAX_CANVAS_HEIGHT = 9600;

    public static final int MAX_ITINERARY_STOPS = 16;
    public static final int TOPOLOGY_CARD_HEIGHT = 420;
    public static final int MAX_THUMB_DIMENSION_PX = 320;
    public static final String FOOTER_POSTMARK = "✦ 巡礼相机 · 圣地与沿途风景手帐";

    private static final float OUTER_MARGIN_X = 44f;
    private static final float OUTER_MARGIN_TOP = 44f;
    private static final float OUTER_MARGIN_BOTTOM = 48f;
    private static final float CARD_PAD_X = 36f;
    private static final float CARD_PAD_TOP = 38f;
    private static final float CARD_PAD_BOTTOM = 38f;

    private static final float CONTENT_LEFT = OUTER_MARGIN_X + CARD_PAD_X; // 80f
    private static final float CONTENT_RIGHT = EXPORT_WIDTH - OUTER_MARGIN_X - CARD_PAD_X; // 1000f
    private static final float CONTENT_WIDTH = CONTENT_RIGHT - CONTENT_LEFT; // 920f

    private static final int HEIGHT_HEADER_BLOCK = 216;
    private static final int HEIGHT_KPI_BLOCK = 172;
    private static final int HEIGHT_TOPOLOGY_SECTION_TITLE = 40;
    private static final int HEIGHT_TOPOLOGY_GAP = 28;
    private static final int HEIGHT_TOPOLOGY_BLOCK =
            HEIGHT_TOPOLOGY_SECTION_TITLE + TOPOLOGY_CARD_HEIGHT + HEIGHT_TOPOLOGY_GAP; // 488
    private static final int HEIGHT_STOPS_HEADER = 52;
    private static final int HEIGHT_EMPTY_STOP_BLOCK = 188;
    private static final int DIARY_STOP_CARD_HEIGHT = 252;
    private static final int DIARY_STOP_GAP = 20;
    private static final int DIARY_STOP_STRIDE = DIARY_STOP_CARD_HEIGHT + DIARY_STOP_GAP; // 272
    private static final int TRAVEL_STOP_CARD_HEIGHT = 148;
    private static final int TRAVEL_STOP_GAP = 16;
    private static final int TRAVEL_STOP_STRIDE = TRAVEL_STOP_CARD_HEIGHT + TRAVEL_STOP_GAP; // 164
    private static final int HEIGHT_OVERFLOW_BLOCK = 80;
    private static final int HEIGHT_FOOTER_BLOCK = 108;

    private static final float TOPOLOGY_CANVAS_DENSITY = 2.5f;

    private static final class JournalScheme {
        final int skyStart;
        final int skyMid;
        final int skyEnd;
        final int sheetBg;
        final int cardElevated;
        final int stroke;
        final int primaryAccent;
        final int primarySolid;
        final int primarySolidFg;
        final int secondaryAccent;
        final int softPrimaryBg;
        final int textPrimary;
        final int textBody;
        final int textMuted;
        final int emeraldSolid;
        final int emeraldSoftBg;
        final int emeraldText;
        final int stampSeal;
        final boolean isDark;

        JournalScheme(
                int skyStart,
                int skyMid,
                int skyEnd,
                int sheetBg,
                int cardElevated,
                int stroke,
                int primaryAccent,
                int primarySolid,
                int primarySolidFg,
                int secondaryAccent,
                int softPrimaryBg,
                int textPrimary,
                int textBody,
                int textMuted,
                int emeraldSolid,
                int emeraldSoftBg,
                int emeraldText,
                int stampSeal,
                boolean isDark
        ) {
            this.skyStart = skyStart;
            this.skyMid = skyMid;
            this.skyEnd = skyEnd;
            this.sheetBg = sheetBg;
            this.cardElevated = cardElevated;
            this.stroke = stroke;
            this.primaryAccent = primaryAccent;
            this.primarySolid = primarySolid;
            this.primarySolidFg = primarySolidFg;
            this.secondaryAccent = secondaryAccent;
            this.softPrimaryBg = softPrimaryBg;
            this.textPrimary = textPrimary;
            this.textBody = textBody;
            this.textMuted = textMuted;
            this.emeraldSolid = emeraldSolid;
            this.emeraldSoftBg = emeraldSoftBg;
            this.emeraldText = emeraldText;
            this.stampSeal = stampSeal;
            this.isDark = isDark;
        }
    }

    private PilgrimLongImageGenerator() {
    }

    /**
     * Pure JVM-testable canvas height calculator for Diary achievement long images.
     */
    public static int computeCanvasHeight(int totalItems, boolean includeTopology) {
        int safeCount = Math.max(0, totalItems);
        int baseHeight = Math.round(OUTER_MARGIN_TOP + CARD_PAD_TOP + CARD_PAD_BOTTOM + OUTER_MARGIN_BOTTOM)
                + HEIGHT_HEADER_BLOCK
                + HEIGHT_KPI_BLOCK
                + (includeTopology ? HEIGHT_TOPOLOGY_BLOCK : 0)
                + HEIGHT_STOPS_HEADER
                + HEIGHT_FOOTER_BLOCK;

        int listHeight;
        if (safeCount == 0) {
            listHeight = HEIGHT_EMPTY_STOP_BLOCK;
        } else {
            int featured = Math.min(safeCount, MAX_FEATURED_STOPS);
            listHeight = featured * DIARY_STOP_STRIDE;
            if (safeCount > MAX_FEATURED_STOPS) {
                listHeight += HEIGHT_OVERFLOW_BLOCK;
            }
        }
        return Math.min(MAX_CANVAS_HEIGHT, baseHeight + listHeight);
    }

    /**
     * Pure JVM-testable canvas height calculator for Travel Roadbook long images.
     */
    public static int computeTravelCanvasHeight(int totalStops, boolean includeTopology) {
        int safeCount = Math.max(0, totalStops);
        int baseHeight = Math.round(OUTER_MARGIN_TOP + CARD_PAD_TOP + CARD_PAD_BOTTOM + OUTER_MARGIN_BOTTOM)
                + HEIGHT_HEADER_BLOCK
                + HEIGHT_KPI_BLOCK
                + (includeTopology ? HEIGHT_TOPOLOGY_BLOCK : 0)
                + HEIGHT_STOPS_HEADER
                + HEIGHT_FOOTER_BLOCK;

        int listHeight;
        if (safeCount == 0) {
            listHeight = HEIGHT_EMPTY_STOP_BLOCK;
        } else {
            int featured = Math.min(safeCount, MAX_ITINERARY_STOPS);
            listHeight = featured * TRAVEL_STOP_STRIDE;
            if (safeCount > MAX_ITINERARY_STOPS) {
                listHeight += HEIGHT_OVERFLOW_BLOCK;
            }
        }
        return Math.min(MAX_CANVAS_HEIGHT, baseHeight + listHeight);
    }

    @NonNull
    static String formatDiaryOverflowSummary(int extraStops) {
        int safeExtra = Math.max(1, extraStops);
        return "… 及另外 " + safeExtra + " 站珍藏巡礼足迹";
    }

    @NonNull
    static String formatTravelOverflowSummary(int extraStops) {
        int safeExtra = Math.max(1, extraStops);
        return "… 及另外 " + safeExtra + " 站行程节点";
    }

    @NonNull
    static String resolveDiarySubtitle(@Nullable String filterSubtitle, int totalCount) {
        if (!isBlank(filterSubtitle)) {
            return filterSubtitle.trim();
        }
        if (totalCount <= 0) {
            return "全部时间 · 巡礼手帐珍藏留档";
        }
        return "全部时间 · 共收录 " + totalCount + " 站巡礼足迹";
    }

    @NonNull
    static String resolveTravelTitle(@Nullable String planTitle) {
        return isBlank(planTitle) ? "圣地巡礼出行计划" : planTitle.trim();
    }

    @NonNull
    static String resolveTravelSubtitle(@Nullable String planMeta, int totalCount, int completedCount) {
        if (!isBlank(planMeta)) {
            return planMeta.trim();
        }
        if (totalCount <= 0) {
            return "行前路线规划与巡礼打卡清单";
        }
        return "共规划 " + totalCount + " 站 · 已完成 " + completedCount + " 站打卡";
    }

    @NonNull
    public static Bitmap renderDiaryLongBitmap(
            @NonNull Context context,
            @Nullable String filterSubtitle,
            @Nullable List<PilgrimRecord> records,
            @Nullable RouteTopologyHelper.TopologyModel topology,
            @NonNull AppThemeStyler.Palette palette
    ) {
        List<PilgrimRecord> validRecords = filterNonNullRecords(records);
        boolean hasTopology = topology != null && !topology.isEmpty();
        int canvasHeight = computeCanvasHeight(validRecords.size(), hasTopology);
        JournalScheme scheme = buildScheme(palette);

        Bitmap bitmap = Bitmap.createBitmap(EXPORT_WIDTH, canvasHeight, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        RectF sheetRect = new RectF(
                OUTER_MARGIN_X,
                OUTER_MARGIN_TOP,
                EXPORT_WIDTH - OUTER_MARGIN_X,
                canvasHeight - OUTER_MARGIN_BOTTOM
        );
        drawSkyJournalBackdrop(canvas, EXPORT_WIDTH, canvasHeight, sheetRect, scheme);

        float cursorY = OUTER_MARGIN_TOP + CARD_PAD_TOP;
        String dateLabel = formatTodayDate(System.currentTimeMillis());

        // 1. Header Ticket Banner
        drawHeaderBanner(
                canvas,
                scheme,
                sheetRect,
                cursorY,
                "✦ 巡礼纪念手帐",
                "巡礼战绩手帐",
                resolveDiarySubtitle(filterSubtitle, validRecords.size()),
                "留档 " + dateLabel
        );
        cursorY += HEIGHT_HEADER_BLOCK;

        // 2. 3 KPI Tiles via PilgrimPassportHelper.computeStats
        PilgrimPassportHelper.PassportStats stats = PilgrimPassportHelper.computeStats(validRecords);
        drawThreeKpiTiles(
                canvas,
                scheme,
                cursorY,
                "总打卡",
                stats.totalCheckIns + " 次",
                "已点亮作品",
                stats.uniqueWorksCount + " 部",
                "足迹地点",
                stats.uniqueLocationsCount + " 处"
        );
        cursorY += HEIGHT_KPI_BLOCK;

        // 3. Optional Route Topology Visual Card
        if (hasTopology) {
            drawTopologySection(context, canvas, scheme, palette, topology, cursorY, "✦ 足迹路线拓扑");
            cursorY += HEIGHT_TOPOLOGY_BLOCK;
        }

        // 4. Featured Stops Section Header
        int totalCount = validRecords.size();
        int featuredCount = Math.min(totalCount, MAX_FEATURED_STOPS);
        String countBadge = totalCount > MAX_FEATURED_STOPS
                ? ("精选 " + featuredCount + " / " + totalCount + " 站")
                : ("共 " + totalCount + " 站");
        drawSectionHeader(canvas, scheme, cursorY, "✦ 巡礼足迹留影", countBadge);
        cursorY += HEIGHT_STOPS_HEADER;

        // 5. Up to 12 Polaroid Stop Rows + Optional Overflow Summary Bar
        if (totalCount == 0) {
            drawEmptyPlaceholderCard(
                    canvas,
                    scheme,
                    cursorY,
                    "暂未收录巡礼足迹",
                    "前往首页识别圣地分镜或拍照打卡，点亮你的第一站巡礼印记。"
            );
            cursorY += HEIGHT_EMPTY_STOP_BLOCK;
        } else {
            for (int i = 0; i < featuredCount; i++) {
                PilgrimRecord item = validRecords.get(i);
                Bitmap thumb = decodeBoundedThumbnail(context, item.localImageUri, MAX_THUMB_DIMENSION_PX);
                try {
                    drawDiaryPolaroidStopRow(canvas, scheme, item, i + 1, cursorY, thumb);
                } finally {
                    if (thumb != null && !thumb.isRecycled()) {
                        thumb.recycle();
                    }
                }
                cursorY += DIARY_STOP_STRIDE;
            }
            if (totalCount > MAX_FEATURED_STOPS) {
                drawOverflowSummaryBar(
                        canvas,
                        scheme,
                        cursorY,
                        formatDiaryOverflowSummary(totalCount - MAX_FEATURED_STOPS)
                );
                cursorY += HEIGHT_OVERFLOW_BLOCK;
            }
        }

        // 6. Souvenir Postmark Footer
        drawPostmarkFooter(canvas, scheme, cursorY, "巡礼済", dateLabel);
        return bitmap;
    }

    @NonNull
    public static Bitmap renderTravelItineraryBitmap(
            @NonNull Context context,
            @Nullable String planTitle,
            @Nullable String planMeta,
            @Nullable List<RouteTopologyHelper.TopologyStop> stops,
            @Nullable RouteTopologyHelper.TopologyModel topology,
            @NonNull AppThemeStyler.Palette palette
    ) {
        List<RouteTopologyHelper.TopologyStop> validStops = filterNonNullStops(stops);
        boolean hasTopology = topology != null && !topology.isEmpty();
        int canvasHeight = computeTravelCanvasHeight(validStops.size(), hasTopology);
        JournalScheme scheme = buildScheme(palette);

        Bitmap bitmap = Bitmap.createBitmap(EXPORT_WIDTH, canvasHeight, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        RectF sheetRect = new RectF(
                OUTER_MARGIN_X,
                OUTER_MARGIN_TOP,
                EXPORT_WIDTH - OUTER_MARGIN_X,
                canvasHeight - OUTER_MARGIN_BOTTOM
        );
        drawSkyJournalBackdrop(canvas, EXPORT_WIDTH, canvasHeight, sheetRect, scheme);

        float cursorY = OUTER_MARGIN_TOP + CARD_PAD_TOP;
        String dateLabel = formatTodayDate(System.currentTimeMillis());

        int totalStopsCount = (topology != null && topology.totalCount > 0)
                ? topology.totalCount
                : validStops.size();
        int completedCount = (topology != null && topology.totalCount > 0)
                ? topology.completedCount
                : countCompletedStops(validStops);
        String spanValue = (topology != null && !isBlank(topology.spanBadgeText))
                ? topology.spanBadgeText.trim()
                : ("共 " + totalStopsCount + " 站");

        // 1. Header Ticket Banner ("巡礼出行路书" + planTitle + planMeta)
        drawHeaderBanner(
                canvas,
                scheme,
                sheetRect,
                cursorY,
                "✦ 巡礼出行路书",
                resolveTravelTitle(planTitle),
                resolveTravelSubtitle(planMeta, totalStopsCount, completedCount),
                "制表 " + dateLabel
        );
        cursorY += HEIGHT_HEADER_BLOCK;

        // 2. 3 KPI Tiles ("总站数 / 已打卡 / 拓扑跨度")
        drawThreeKpiTiles(
                canvas,
                scheme,
                cursorY,
                "总站数",
                totalStopsCount + " 站",
                "已打卡",
                completedCount + " 站",
                "拓扑跨度",
                spanValue
        );
        cursorY += HEIGHT_KPI_BLOCK;

        // 3. Optional Route Topology Block
        if (hasTopology) {
            drawTopologySection(context, canvas, scheme, palette, topology, cursorY, "✦ 路线拓扑总览");
            cursorY += HEIGHT_TOPOLOGY_BLOCK;
        }

        // 4. Numbered Stop Cards Header
        int listSize = validStops.size();
        int featuredCount = Math.min(listSize, MAX_ITINERARY_STOPS);
        String countBadge = listSize > MAX_ITINERARY_STOPS
                ? ("展示前 " + featuredCount + " / " + listSize + " 站")
                : ("共 " + listSize + " 站");
        drawSectionHeader(canvas, scheme, cursorY, "✦ 巡礼行程站点", countBadge);
        cursorY += HEIGHT_STOPS_HEADER;

        // 5. Numbered Stop Cards 01..N (up to 16 stops)
        if (listSize == 0) {
            drawEmptyPlaceholderCard(
                    canvas,
                    scheme,
                    cursorY,
                    "当前路书暂无巡礼站点",
                    "在出行规划页面添加巡礼取景地后，即可一键生成完整出行路书。"
            );
            cursorY += HEIGHT_EMPTY_STOP_BLOCK;
        } else {
            for (int i = 0; i < featuredCount; i++) {
                drawTravelStopCard(canvas, scheme, validStops.get(i), i + 1, cursorY);
                cursorY += TRAVEL_STOP_STRIDE;
            }
            if (listSize > MAX_ITINERARY_STOPS) {
                drawOverflowSummaryBar(
                        canvas,
                        scheme,
                        cursorY,
                        formatTravelOverflowSummary(listSize - MAX_ITINERARY_STOPS)
                );
                cursorY += HEIGHT_OVERFLOW_BLOCK;
            }
        }

        // 6. Souvenir Postmark Footer
        drawPostmarkFooter(canvas, scheme, cursorY, "路书印", dateLabel);
        return bitmap;
    }

    /**
     * Writes a long-image bitmap into {@code cacheDir/exports/} so {@code FileProvider}
     * ({@code diary_exports} in {@code res/xml/file_paths.xml}) can share it directly.
     */
    @NonNull
    public static File writeLongImageTempPng(
            @NonNull Context context,
            @NonNull Bitmap bitmap,
            @Nullable String prefix
    ) throws IOException {
        if (bitmap.isRecycled()) {
            throw new IOException("Cannot write a recycled long-image bitmap");
        }
        File exportDir = new File(context.getCacheDir(), "exports");
        if (!exportDir.exists() && !exportDir.mkdirs()) {
            throw new IOException("Unable to create cache/exports directory");
        }
        String effectivePrefix = isBlank(prefix) ? "pilgrim_long" : prefix.trim();
        String displayName = MediaStoreSaveHelper.buildExportDisplayName(
                effectivePrefix,
                System.currentTimeMillis()
        );
        File targetFile = new File(exportDir, displayName);
        try (FileOutputStream fos = new FileOutputStream(targetFile)) {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)) {
                throw new IOException("Failed to compress long-image PNG");
            }
            fos.flush();
        }
        return targetFile;
    }

    // -------------------------------------------------------------------------
    // Drawing Sections
    // -------------------------------------------------------------------------

    private static void drawSkyJournalBackdrop(
            @NonNull Canvas canvas,
            int width,
            int height,
            @NonNull RectF sheetRect,
            @NonNull JournalScheme scheme
    ) {
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setShader(new LinearGradient(
                0f, 0f, width, Math.min(height, 2400f),
                new int[] {scheme.skyStart, scheme.skyMid, scheme.skyEnd},
                new float[] {0f, 0.52f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0f, 0f, width, height, bgPaint);

        // Soft decorative sky arc & corner sparkles
        Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(2.5f);
        arcPaint.setColor(withAlpha(scheme.primaryAccent, scheme.isDark ? 56 : 38));
        canvas.drawOval(new RectF(-160f, -120f, 640f, 440f), arcPaint);

        Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        starPaint.setColor(withAlpha(scheme.primaryAccent, scheme.isDark ? 155 : 120));
        drawFourPointStar(canvas, 86f, 30f, 14f, starPaint);
        starPaint.setColor(withAlpha(scheme.secondaryAccent, scheme.isDark ? 165 : 130));
        drawFourPointStar(canvas, width - 86f, height - 28f, 15f, starPaint);

        // Main journal paper sheet
        Paint sheetPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        sheetPaint.setColor(scheme.sheetBg);
        canvas.drawRoundRect(sheetRect, 42f, 42f, sheetPaint);

        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(2.5f);
        borderPaint.setColor(scheme.stroke);
        canvas.drawRoundRect(sheetRect, 42f, 42f, borderPaint);
    }

    private static void drawHeaderBanner(
            @NonNull Canvas canvas,
            @NonNull JournalScheme scheme,
            @NonNull RectF sheetRect,
            float topY,
            @NonNull String badgeLabel,
            @NonNull String mainTitle,
            @NonNull String subtitle,
            @NonNull String dateCaption
    ) {
        // Top pill badge + right date label
        Paint badgeTextPaint = createBoldPaint(scheme.primarySolidFg, 23f);
        float badgeTextWidth = badgeTextPaint.measureText(badgeLabel);
        RectF badgeRect = new RectF(
                CONTENT_LEFT,
                topY,
                CONTENT_LEFT + badgeTextWidth + 46f,
                topY + 48f
        );
        Paint badgeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (scheme.isDark) {
            badgeBgPaint.setColor(scheme.primarySolid);
        } else {
            badgeBgPaint.setShader(new LinearGradient(
                    badgeRect.left, badgeRect.top, badgeRect.right, badgeRect.bottom,
                    scheme.primarySolid,
                    darkenColor(scheme.secondaryAccent, 0.90f),
                    Shader.TileMode.CLAMP
            ));
        }
        canvas.drawRoundRect(badgeRect, 24f, 24f, badgeBgPaint);
        Paint.FontMetrics badgeFm = badgeTextPaint.getFontMetrics();
        float badgeBaseline = badgeRect.centerY() - (badgeFm.ascent + badgeFm.descent) * 0.5f;
        canvas.drawText(badgeLabel, badgeRect.left + 23f, badgeBaseline, badgeTextPaint);

        Paint datePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        datePaint.setColor(scheme.textMuted);
        datePaint.setTextSize(23f);
        datePaint.setFakeBoldText(true);
        datePaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(dateCaption, CONTENT_RIGHT, badgeBaseline, datePaint);

        // Main editorial title
        TextPaint titlePaint = createTextPaint(scheme.textPrimary, 46f, true);
        CharSequence clippedTitle = TextUtils.ellipsize(
                mainTitle, titlePaint, CONTENT_WIDTH, TextUtils.TruncateAt.END
        );
        Paint.FontMetrics titleFm = titlePaint.getFontMetrics();
        canvas.drawText(
                clippedTitle, 0, clippedTitle.length(),
                CONTENT_LEFT,
                topY + 64f - titleFm.ascent,
                titlePaint
        );

        // Filter / plan subtitle
        TextPaint subPaint = createTextPaint(scheme.textMuted, 26f, false);
        CharSequence clippedSub = TextUtils.ellipsize(
                subtitle, subPaint, CONTENT_WIDTH, TextUtils.TruncateAt.END
        );
        Paint.FontMetrics subFm = subPaint.getFontMetrics();
        canvas.drawText(
                clippedSub, 0, clippedSub.length(),
                CONTENT_LEFT,
                topY + 128f - subFm.ascent,
                subPaint
        );

        // Ticket perforation tear line + side punch notches
        float tearY = topY + 188f;
        Paint dashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dashPaint.setStyle(Paint.Style.STROKE);
        dashPaint.setStrokeWidth(2.5f);
        dashPaint.setColor(scheme.stroke);
        dashPaint.setPathEffect(new DashPathEffect(new float[] {14f, 11f}, 0f));
        canvas.drawLine(CONTENT_LEFT, tearY, CONTENT_RIGHT, tearY, dashPaint);

        Paint notchFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        notchFill.setColor(scheme.skyMid);
        canvas.drawCircle(sheetRect.left, tearY, 17f, notchFill);
        canvas.drawCircle(sheetRect.right, tearY, 17f, notchFill);

        Paint notchStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        notchStroke.setStyle(Paint.Style.STROKE);
        notchStroke.setStrokeWidth(2f);
        notchStroke.setColor(scheme.stroke);
        canvas.drawArc(
                new RectF(sheetRect.left - 17f, tearY - 17f, sheetRect.left + 17f, tearY + 17f),
                -90f, 180f, false, notchStroke
        );
        canvas.drawArc(
                new RectF(sheetRect.right - 17f, tearY - 17f, sheetRect.right + 17f, tearY + 17f),
                90f, 180f, false, notchStroke
        );
    }

    private static void drawThreeKpiTiles(
            @NonNull Canvas canvas,
            @NonNull JournalScheme scheme,
            float topY,
            @NonNull String label1,
            @NonNull String value1,
            @NonNull String label2,
            @NonNull String value2,
            @NonNull String label3,
            @NonNull String value3
    ) {
        float gap = 18f;
        float tileWidth = (CONTENT_WIDTH - gap * 2f) / 3f;
        float tileHeight = 144f;

        String[] labels = {label1, label2, label3};
        String[] values = {value1, value2, value3};
        int[] valueColors = {
                scheme.primaryAccent,
                scheme.isDark ? scheme.secondaryAccent : scheme.primaryAccent,
                scheme.emeraldText
        };

        Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillPaint.setColor(scheme.cardElevated);
        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(2f);
        borderPaint.setColor(scheme.stroke);

        TextPaint labelPaint = createTextPaint(scheme.textMuted, 23f, true);
        labelPaint.setTextAlign(Paint.Align.CENTER);

        for (int i = 0; i < 3; i++) {
            float left = CONTENT_LEFT + i * (tileWidth + gap);
            RectF tileRect = new RectF(left, topY, left + tileWidth, topY + tileHeight);
            canvas.drawRoundRect(tileRect, 24f, 24f, fillPaint);
            canvas.drawRoundRect(tileRect, 24f, 24f, borderPaint);

            // Subtle top accent bar inside tile
            Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            barPaint.setColor(withAlpha(valueColors[i], scheme.isDark ? 185 : 145));
            RectF barRect = new RectF(
                    tileRect.centerX() - 28f,
                    tileRect.top + 14f,
                    tileRect.centerX() + 28f,
                    tileRect.top + 20f
            );
            canvas.drawRoundRect(barRect, 3f, 3f, barPaint);

            // KPI Value (auto-fitted if long span string like "全程 128.5 km")
            String rawVal = values[i];
            float textSize = rawVal.length() >= 7 ? 31f : 38f;
            TextPaint valPaint = createTextPaint(valueColors[i], textSize, true);
            CharSequence clippedVal = TextUtils.ellipsize(
                    rawVal, valPaint, tileWidth - 26f, TextUtils.TruncateAt.END
            );
            float measuredW = valPaint.measureText(clippedVal, 0, clippedVal.length());
            Paint.FontMetrics valFm = valPaint.getFontMetrics();
            canvas.drawText(
                    clippedVal, 0, clippedVal.length(),
                    tileRect.centerX() - measuredW * 0.5f,
                    tileRect.top + 36f - valFm.ascent,
                    valPaint
            );

            canvas.drawText(labels[i], tileRect.centerX(), tileRect.bottom - 20f, labelPaint);
        }
    }

    private static void drawTopologySection(
            @NonNull Context context,
            @NonNull Canvas canvas,
            @NonNull JournalScheme scheme,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull RouteTopologyHelper.TopologyModel topology,
            float topY,
            @NonNull String title
    ) {
        String badgeInfo = "";
        if (!isBlank(topology.modeBadgeText) && !isBlank(topology.spanBadgeText)) {
            badgeInfo = topology.modeBadgeText.trim() + " · " + topology.spanBadgeText.trim();
        } else if (!isBlank(topology.spanBadgeText)) {
            badgeInfo = topology.spanBadgeText.trim();
        }
        drawSectionHeader(canvas, scheme, topY, title, badgeInfo);

        float topoW = CONTENT_WIDTH;
        float topoH = TOPOLOGY_CARD_HEIGHT;
        RouteMapTileLoader.MapBackdropResult backdropResult = null;
        if (topology.isGeographic) {
            RouteTopologyHelper.MapViewport viewport = RouteTopologyHelper.computeWebMercatorViewport(
                    topology,
                    topoW,
                    topoH
            );
            if (viewport != null) {
                backdropResult = RouteMapTileLoader.loadBackdropBitmapSync(
                        context,
                        viewport,
                        Math.round(topoW),
                        Math.round(topoH),
                        palette.isDark
                );
            }
        }

        Bitmap backdropBitmap = (backdropResult != null
                && backdropResult.bitmap != null
                && !backdropResult.bitmap.isRecycled())
                ? backdropResult.bitmap
                : null;
        String attributionText = backdropResult != null ? backdropResult.attribution : null;

        float boxTop = topY + HEIGHT_TOPOLOGY_SECTION_TITLE;
        canvas.save();
        try {
            canvas.translate(CONTENT_LEFT, boxTop);
            RouteTopologyHelper.drawTopologyOnCanvas(
                    canvas,
                    topoW,
                    topoH,
                    topology,
                    palette,
                    -1,
                    TOPOLOGY_CANVAS_DENSITY,
                    backdropBitmap,
                    attributionText
            );
        } finally {
            canvas.restore();
            if (backdropBitmap != null && !backdropBitmap.isRecycled()) {
                backdropBitmap.recycle();
            }
        }
    }

    private static void drawSectionHeader(
            @NonNull Canvas canvas,
            @NonNull JournalScheme scheme,
            float topY,
            @NonNull String leftTitle,
            @NonNull String rightMeta
    ) {
        Paint titlePaint = createBoldPaint(scheme.textPrimary, 26f);
        Paint.FontMetrics fm = titlePaint.getFontMetrics();
        float baseline = topY + 26f;
        canvas.drawText(leftTitle, CONTENT_LEFT, baseline, titlePaint);

        if (!isBlank(rightMeta)) {
            Paint metaPaint = createBoldPaint(scheme.primaryAccent, 22f);
            metaPaint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(rightMeta, CONTENT_RIGHT, baseline + (fm.descent * 0.1f), metaPaint);
        }
    }

    private static void drawDiaryPolaroidStopRow(
            @NonNull Canvas canvas,
            @NonNull JournalScheme scheme,
            @NonNull PilgrimRecord record,
            int displayIndex,
            float topY,
            @Nullable Bitmap thumbnail
    ) {
        RectF rowRect = new RectF(
                CONTENT_LEFT,
                topY,
                CONTENT_RIGHT,
                topY + DIARY_STOP_CARD_HEIGHT
        );
        Paint cardFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardFill.setColor(scheme.cardElevated);
        canvas.drawRoundRect(rowRect, 28f, 28f, cardFill);

        Paint cardBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardBorder.setStyle(Paint.Style.STROKE);
        cardBorder.setStrokeWidth(2f);
        cardBorder.setColor(scheme.stroke);
        canvas.drawRoundRect(rowRect, 28f, 28f, cardBorder);

        // Polaroid frame on the left
        RectF polaroidMat = new RectF(
                rowRect.left + 18f,
                rowRect.top + 18f,
                rowRect.left + 234f,
                rowRect.bottom - 18f
        );
        Paint matFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        matFill.setColor(scheme.sheetBg);
        canvas.drawRoundRect(polaroidMat, 20f, 20f, matFill);

        Paint matStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        matStroke.setStyle(Paint.Style.STROKE);
        matStroke.setStrokeWidth(1.5f);
        matStroke.setColor(scheme.stroke);
        canvas.drawRoundRect(polaroidMat, 20f, 20f, matStroke);

        RectF photoRect = new RectF(
                polaroidMat.left + 10f,
                polaroidMat.top + 10f,
                polaroidMat.right - 10f,
                polaroidMat.bottom - 36f
        );
        drawPolaroidPhotoOrSkyPlaceholder(canvas, scheme, photoRect, 14f, thumbnail);

        Paint serialPaint = createBoldPaint(scheme.textMuted, 18f);
        serialPaint.setTypeface(Typeface.MONOSPACE);
        serialPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(
                String.format(Locale.US, "NO.%02d", displayIndex),
                polaroidMat.centerX(),
                polaroidMat.bottom - 11f,
                serialPaint
        );

        // Metadata column on the right
        float colLeft = polaroidMat.right + 24f;
        float colRight = rowRect.right - 22f;
        float colWidth = colRight - colLeft;

        // Row 1: Anime/Work pill + formatted date
        String dateText = record.timestamp > 0L
                ? PilgrimPostcardGenerator.formatShortDate(record.timestamp)
                : "手帐留档";
        Paint datePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        datePaint.setColor(scheme.textMuted);
        datePaint.setTextSize(22f);
        datePaint.setFakeBoldText(true);
        datePaint.setTextAlign(Paint.Align.RIGHT);
        float dateWidth = datePaint.measureText(dateText);

        String workLabel = resolveDiaryWorkPillText(record);
        TextPaint pillTextPaint = createTextPaint(scheme.primaryAccent, 22f, true);
        float maxPillTextW = Math.max(140f, colWidth - dateWidth - 58f);
        CharSequence clippedWork = TextUtils.ellipsize(
                workLabel, pillTextPaint, maxPillTextW, TextUtils.TruncateAt.END
        );
        float pillW = pillTextPaint.measureText(clippedWork, 0, clippedWork.length()) + 32f;
        RectF pillRect = new RectF(colLeft, rowRect.top + 22f, colLeft + pillW, rowRect.top + 64f);

        Paint pillBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        pillBg.setColor(scheme.softPrimaryBg);
        canvas.drawRoundRect(pillRect, 21f, 21f, pillBg);

        Paint.FontMetrics pillFm = pillTextPaint.getFontMetrics();
        float pillBaseline = pillRect.centerY() - (pillFm.ascent + pillFm.descent) * 0.5f;
        canvas.drawText(clippedWork, 0, clippedWork.length(), pillRect.left + 16f, pillBaseline, pillTextPaint);
        canvas.drawText(dateText, colRight, pillBaseline, datePaint);

        // Row 2: Location title
        String rawLocation = !isBlank(record.locationName)
                ? record.locationName.trim()
                : (!isBlank(record.animeName) ? record.animeName.trim() : "现实巡礼坐标");
        TextPaint locPaint = createTextPaint(scheme.textPrimary, 30f, true);
        CharSequence clippedLoc = TextUtils.ellipsize(
                "📍 " + rawLocation, locPaint, colWidth, TextUtils.TruncateAt.END
        );
        Paint.FontMetrics locFm = locPaint.getFontMetrics();
        canvas.drawText(
                clippedLoc, 0, clippedLoc.length(),
                colLeft,
                rowRect.top + 80f - locFm.ascent,
                locPaint
        );

        // Row 3: Up to 2 lines of description
        String descText = !isBlank(record.description)
                ? record.description.trim()
                : "定格镜头与故事交汇的现实坐标，珍藏这一刻的晴空与微风。";
        TextPaint descPaint = createTextPaint(scheme.textBody, 24f, false);
        StaticLayout descLayout = StaticLayout.Builder
                .obtain(descText, 0, descText.length(), descPaint, Math.max(120, (int) colWidth))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(5f, 1.0f)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build();
        canvas.save();
        canvas.translate(colLeft, rowRect.top + 134f);
        descLayout.draw(canvas);
        canvas.restore();
    }

    private static void drawPolaroidPhotoOrSkyPlaceholder(
            @NonNull Canvas canvas,
            @NonNull JournalScheme scheme,
            @NonNull RectF photoRect,
            float cornerRadius,
            @Nullable Bitmap thumbnail
    ) {
        Path clipPath = new Path();
        clipPath.addRoundRect(photoRect, cornerRadius, cornerRadius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clipPath);

        if (thumbnail != null && !thumbnail.isRecycled()
                && thumbnail.getWidth() > 0 && thumbnail.getHeight() > 0) {
            float scale = Math.max(
                    photoRect.width() / (float) thumbnail.getWidth(),
                    photoRect.height() / (float) thumbnail.getHeight()
            );
            float dx = photoRect.left + (photoRect.width() - thumbnail.getWidth() * scale) * 0.5f;
            float dy = photoRect.top + (photoRect.height() - thumbnail.getHeight() * scale) * 0.5f;
            Matrix matrix = new Matrix();
            matrix.setScale(scale, scale);
            matrix.postTranslate(dx, dy);
            canvas.drawBitmap(thumbnail, matrix, new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
        } else {
            // Editorial Clear-Sky fallback placeholder
            Paint skyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            int topSky = scheme.isDark ? Color.parseColor("#1D284D") : scheme.softPrimaryBg;
            int bottomSky = scheme.isDark
                    ? Color.parseColor("#2A2450")
                    : blendColors(scheme.softPrimaryBg, scheme.secondaryAccent, 0.20f);
            skyPaint.setShader(new LinearGradient(
                    photoRect.left, photoRect.top, photoRect.right, photoRect.bottom,
                    topSky, bottomSky, Shader.TileMode.CLAMP
            ));
            canvas.drawRect(photoRect, skyPaint);

            // Soft horizon hills & sun/sparkle silhouette
            Paint sunPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            sunPaint.setColor(withAlpha(scheme.secondaryAccent, scheme.isDark ? 150 : 120));
            canvas.drawCircle(photoRect.right - 44f, photoRect.top + 42f, 18f, sunPaint);

            Path hill = new Path();
            hill.moveTo(photoRect.left, photoRect.bottom);
            hill.lineTo(photoRect.left, photoRect.bottom - 44f);
            hill.quadTo(
                    photoRect.left + photoRect.width() * 0.36f,
                    photoRect.bottom - 76f,
                    photoRect.right,
                    photoRect.bottom - 28f
            );
            hill.lineTo(photoRect.right, photoRect.bottom);
            hill.close();
            Paint hillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            hillPaint.setColor(withAlpha(scheme.primaryAccent, scheme.isDark ? 85 : 55));
            canvas.drawPath(hill, hillPaint);

            Paint phText = createBoldPaint(scheme.primaryAccent, 21f);
            phText.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("✦ 巡礼留影", photoRect.centerX(), photoRect.centerY() + 6f, phText);
        }

        canvas.restore();

        Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(1.5f);
        border.setColor(scheme.stroke);
        canvas.drawRoundRect(photoRect, cornerRadius, cornerRadius, border);
    }

    private static void drawTravelStopCard(
            @NonNull Canvas canvas,
            @NonNull JournalScheme scheme,
            @NonNull RouteTopologyHelper.TopologyStop stop,
            int stopNumber,
            float topY
    ) {
        RectF cardRect = new RectF(
                CONTENT_LEFT,
                topY,
                CONTENT_RIGHT,
                topY + TRAVEL_STOP_CARD_HEIGHT
        );
        Paint cardFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardFill.setColor(scheme.cardElevated);
        canvas.drawRoundRect(cardRect, 24f, 24f, cardFill);

        Paint cardBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardBorder.setStyle(Paint.Style.STROKE);
        cardBorder.setStrokeWidth(2f);
        cardBorder.setColor(stop.completed ? withAlpha(scheme.emeraldSolid, 150) : scheme.stroke);
        canvas.drawRoundRect(cardRect, 24f, 24f, cardBorder);

        // Numbered badge 01..N
        float badgeCx = cardRect.left + 56f;
        float badgeCy = cardRect.centerY();
        float badgeRadius = 31f;
        Paint numBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (stop.completed) {
            numBg.setColor(scheme.emeraldSolid);
            canvas.drawCircle(badgeCx, badgeCy, badgeRadius, numBg);
        } else {
            numBg.setColor(scheme.softPrimaryBg);
            canvas.drawCircle(badgeCx, badgeCy, badgeRadius, numBg);
            Paint numRing = new Paint(Paint.ANTI_ALIAS_FLAG);
            numRing.setStyle(Paint.Style.STROKE);
            numRing.setStrokeWidth(2.5f);
            numRing.setColor(scheme.primaryAccent);
            canvas.drawCircle(badgeCx, badgeCy, badgeRadius, numRing);
        }

        String numText = String.format(Locale.US, "%02d", stopNumber);
        Paint numTextPaint = createBoldPaint(
                stop.completed ? Color.WHITE : scheme.primaryAccent,
                25f
        );
        numTextPaint.setTypeface(Typeface.MONOSPACE);
        numTextPaint.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics numFm = numTextPaint.getFontMetrics();
        canvas.drawText(
                numText,
                badgeCx,
                badgeCy - (numFm.ascent + numFm.descent) * 0.5f,
                numTextPaint
        );

        // Status pill on top-right
        String statusLabel = stop.completed ? "✓ 已打卡" : "待前往";
        Paint statusTextPaint = createBoldPaint(
                stop.completed ? scheme.emeraldText : scheme.primaryAccent,
                22f
        );
        float statusW = statusTextPaint.measureText(statusLabel) + 34f;
        RectF statusRect = new RectF(
                cardRect.right - 22f - statusW,
                cardRect.top + 26f,
                cardRect.right - 22f,
                cardRect.top + 68f
        );
        Paint statusBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        statusBg.setColor(stop.completed ? scheme.emeraldSoftBg : scheme.softPrimaryBg);
        canvas.drawRoundRect(statusRect, 21f, 21f, statusBg);

        Paint.FontMetrics statusFm = statusTextPaint.getFontMetrics();
        canvas.drawText(
                statusLabel,
                statusRect.left + 17f,
                statusRect.centerY() - (statusFm.ascent + statusFm.descent) * 0.5f,
                statusTextPaint
        );

        // Stop title + sublabel/address
        float textLeft = cardRect.left + 108f;
        float maxTitleW = Math.max(180f, statusRect.left - textLeft - 18f);
        String stopTitle = !isBlank(stop.label) ? stop.label.trim() : ("巡礼站点 #" + numText);
        TextPaint titlePaint = createTextPaint(scheme.textPrimary, 31f, true);
        CharSequence clippedTitle = TextUtils.ellipsize(
                stopTitle, titlePaint, maxTitleW, TextUtils.TruncateAt.END
        );
        Paint.FontMetrics titleFm = titlePaint.getFontMetrics();
        canvas.drawText(
                clippedTitle, 0, clippedTitle.length(),
                textLeft,
                cardRect.top + 28f - titleFm.ascent,
                titlePaint
        );

        String sublabel = resolveTravelStopSublabel(stop);
        float maxSubW = Math.max(220f, cardRect.right - 24f - textLeft);
        TextPaint subPaint = createTextPaint(scheme.textMuted, 24f, false);
        CharSequence clippedSub = TextUtils.ellipsize(
                sublabel, subPaint, maxSubW, TextUtils.TruncateAt.END
        );
        Paint.FontMetrics subFm = subPaint.getFontMetrics();
        canvas.drawText(
                clippedSub, 0, clippedSub.length(),
                textLeft,
                cardRect.top + 86f - subFm.ascent,
                subPaint
        );
    }

    private static void drawEmptyPlaceholderCard(
            @NonNull Canvas canvas,
            @NonNull JournalScheme scheme,
            float topY,
            @NonNull String headline,
            @NonNull String hint
    ) {
        RectF box = new RectF(CONTENT_LEFT, topY, CONTENT_RIGHT, topY + 168f);
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(scheme.cardElevated);
        canvas.drawRoundRect(box, 26f, 26f, bg);

        Paint dashBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        dashBorder.setStyle(Paint.Style.STROKE);
        dashBorder.setStrokeWidth(2f);
        dashBorder.setColor(scheme.stroke);
        dashBorder.setPathEffect(new DashPathEffect(new float[] {12f, 10f}, 0f));
        canvas.drawRoundRect(box, 26f, 26f, dashBorder);

        Paint headPaint = createBoldPaint(scheme.textPrimary, 28f);
        headPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(headline, box.centerX(), box.top + 70f, headPaint);

        TextPaint hintPaint = createTextPaint(scheme.textMuted, 23f, false);
        CharSequence clippedHint = TextUtils.ellipsize(
                hint, hintPaint, CONTENT_WIDTH - 64f, TextUtils.TruncateAt.END
        );
        float hintW = hintPaint.measureText(clippedHint, 0, clippedHint.length());
        canvas.drawText(
                clippedHint, 0, clippedHint.length(),
                box.centerX() - hintW * 0.5f,
                box.top + 116f,
                hintPaint
        );
    }

    private static void drawOverflowSummaryBar(
            @NonNull Canvas canvas,
            @NonNull JournalScheme scheme,
            float topY,
            @NonNull String summaryText
    ) {
        RectF bar = new RectF(CONTENT_LEFT, topY, CONTENT_RIGHT, topY + 60f);
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(scheme.softPrimaryBg);
        canvas.drawRoundRect(bar, 30f, 30f, bg);

        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(1.8f);
        stroke.setColor(withAlpha(scheme.primaryAccent, scheme.isDark ? 120 : 85));
        canvas.drawRoundRect(bar, 30f, 30f, stroke);

        Paint textPaint = createBoldPaint(scheme.primaryAccent, 24f);
        textPaint.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        canvas.drawText(
                summaryText,
                bar.centerX(),
                bar.centerY() - (fm.ascent + fm.descent) * 0.5f,
                textPaint
        );
    }

    private static void drawPostmarkFooter(
            @NonNull Canvas canvas,
            @NonNull JournalScheme scheme,
            float topY,
            @NonNull String stampKanji,
            @NonNull String dateLabel
    ) {
        Paint divider = new Paint(Paint.ANTI_ALIAS_FLAG);
        divider.setColor(scheme.stroke);
        divider.setStrokeWidth(2f);
        canvas.drawLine(CONTENT_LEFT, topY + 10f, CONTENT_RIGHT, topY + 10f, divider);

        Paint brandPaint = createBoldPaint(scheme.primaryAccent, 26f);
        canvas.drawText(FOOTER_POSTMARK, CONTENT_LEFT, topY + 56f, brandPaint);

        Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        subPaint.setColor(scheme.textMuted);
        subPaint.setTextSize(21f);
        canvas.drawText("高清竖版纪念手帐 · 系统相册「巡礼相机」珍藏", CONTENT_LEFT, topY + 90f, subPaint);

        // Postmark seal pill on the right
        RectF sealRect = new RectF(CONTENT_RIGHT - 216f, topY + 28f, CONTENT_RIGHT, topY + 96f);
        Paint sealFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        sealFill.setColor(withAlpha(scheme.stampSeal, 22));
        canvas.drawRoundRect(sealRect, 16f, 16f, sealFill);

        Paint sealBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        sealBorder.setStyle(Paint.Style.STROKE);
        sealBorder.setStrokeWidth(2.2f);
        sealBorder.setColor(withAlpha(scheme.stampSeal, 195));
        canvas.drawRoundRect(sealRect, 16f, 16f, sealBorder);

        Paint sealTitle = createBoldPaint(scheme.stampSeal, 22f);
        sealTitle.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("✦ " + stampKanji + " ✦", sealRect.centerX(), sealRect.top + 29f, sealTitle);

        Paint sealDate = createBoldPaint(scheme.stampSeal, 18f);
        sealDate.setTypeface(Typeface.MONOSPACE);
        sealDate.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(dateLabel, sealRect.centerX(), sealRect.bottom - 12f, sealDate);
    }

    // -------------------------------------------------------------------------
    // Safe Bounded Thumbnail Decoder (<= 320px)
    // -------------------------------------------------------------------------

    @Nullable
    private static Bitmap decodeBoundedThumbnail(
            @NonNull Context context,
            @Nullable String rawUri,
            int maxDimensionPx
    ) {
        if (isBlank(rawUri) || maxDimensionPx <= 0) {
            return null;
        }
        String trimmed = rawUri.trim();
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream probe = openUriOrFileStream(context, trimmed)) {
                if (probe == null) {
                    return null;
                }
                BitmapFactory.decodeStream(probe, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }

            int sampleSize = 1;
            int longest = Math.max(bounds.outWidth, bounds.outHeight);
            while ((longest / sampleSize) > maxDimensionPx * 2) {
                sampleSize *= 2;
            }

            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = sampleSize;
            decodeOpts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap decoded;
            try (InputStream stream = openUriOrFileStream(context, trimmed)) {
                if (stream == null) {
                    return null;
                }
                decoded = BitmapFactory.decodeStream(stream, null, decodeOpts);
            }
            if (decoded == null) {
                return null;
            }

            int rotation = readExifRotationDegrees(context, trimmed);
            if (rotation != 0) {
                Matrix matrix = new Matrix();
                matrix.postRotate(rotation);
                Bitmap rotated = Bitmap.createBitmap(
                        decoded, 0, 0, decoded.getWidth(), decoded.getHeight(), matrix, true
                );
                if (rotated != decoded) {
                    decoded.recycle();
                }
                decoded = rotated;
            }

            int curLongest = Math.max(decoded.getWidth(), decoded.getHeight());
            if (curLongest > maxDimensionPx) {
                float ratio = maxDimensionPx / (float) curLongest;
                int targetW = Math.max(1, Math.round(decoded.getWidth() * ratio));
                int targetH = Math.max(1, Math.round(decoded.getHeight() * ratio));
                Bitmap scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true);
                if (scaled != decoded) {
                    decoded.recycle();
                }
                return scaled;
            }
            return decoded;
        } catch (Exception ignored) {
            return null;
        }
    }

    @Nullable
    private static InputStream openUriOrFileStream(
            @NonNull Context context,
            @NonNull String rawUriOrPath
    ) throws IOException {
        Uri parsed = Uri.parse(rawUriOrPath);
        String scheme = parsed.getScheme();
        if (scheme == null || scheme.isEmpty()) {
            File localFile = new File(rawUriOrPath);
            return localFile.exists() ? new FileInputStream(localFile) : null;
        }
        if ("file".equalsIgnoreCase(scheme) && parsed.getPath() != null) {
            File localFile = new File(parsed.getPath());
            if (localFile.exists()) {
                return new FileInputStream(localFile);
            }
        }
        return context.getContentResolver().openInputStream(parsed);
    }

    private static int readExifRotationDegrees(
            @NonNull Context context,
            @NonNull String rawUriOrPath
    ) {
        try (InputStream stream = openUriOrFileStream(context, rawUriOrPath)) {
            if (stream == null) {
                return 0;
            }
            ExifInterface exif = new ExifInterface(stream);
            int orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
            );
            switch (orientation) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    return 90;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    return 180;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    return 270;
                default:
                    return 0;
            }
        } catch (Exception ignored) {
            return 0;
        }
    }

    // -------------------------------------------------------------------------
    // Pure Data & Styling Helpers
    // -------------------------------------------------------------------------

    @NonNull
    private static JournalScheme buildScheme(@NonNull AppThemeStyler.Palette palette) {
        if (AppThemeStyler.THEME_MINT.equals(palette.key)) {
            return new JournalScheme(
                    Color.parseColor("#DFF8F5"),
                    Color.parseColor("#EDF9FF"),
                    Color.parseColor("#E4F8EF"),
                    palette.surface,
                    palette.surfaceElevated,
                    palette.stroke,
                    Color.parseColor("#0B7A74"),
                    palette.primaryButtonBg,
                    palette.primaryButtonFg,
                    Color.parseColor("#0284C7"),
                    palette.softPrimaryBg,
                    palette.textPrimary,
                    palette.textBody,
                    palette.textSecondary,
                    Color.parseColor("#10B981"),
                    Color.parseColor("#DCFCE7"),
                    Color.parseColor("#047857"),
                    Color.parseColor("#D94841"),
                    false
            );
        }
        if (AppThemeStyler.THEME_WARM.equals(palette.key)) {
            return new JournalScheme(
                    Color.parseColor("#FFF0E4"),
                    Color.parseColor("#FDECE9"),
                    Color.parseColor("#FFF7DF"),
                    palette.surface,
                    palette.surfaceElevated,
                    palette.stroke,
                    Color.parseColor("#BA4A1B"),
                    palette.primaryButtonBg,
                    palette.primaryButtonFg,
                    Color.parseColor("#D97706"),
                    palette.softPrimaryBg,
                    palette.textPrimary,
                    palette.textBody,
                    palette.textSecondary,
                    Color.parseColor("#10B981"),
                    Color.parseColor("#DCFCE7"),
                    Color.parseColor("#047857"),
                    Color.parseColor("#C83228"),
                    false
            );
        }
        if (palette.isDark) {
            return new JournalScheme(
                    Color.parseColor("#0C1226"),
                    Color.parseColor("#141C38"),
                    Color.parseColor("#1A1A36"),
                    palette.surface,
                    palette.surfaceElevated,
                    palette.stroke,
                    palette.primary,
                    palette.primaryButtonBg,
                    palette.primaryButtonFg,
                    palette.secondaryAccent,
                    palette.softPrimaryBg,
                    palette.textPrimary,
                    palette.textBody,
                    palette.textSecondary,
                    Color.parseColor("#10B981"),
                    Color.parseColor("#14382F"),
                    Color.parseColor("#34D399"),
                    Color.parseColor("#FF7AB6"),
                    true
            );
        }
        return new JournalScheme(
                Color.parseColor("#E8EDFF"),
                Color.parseColor("#FBEBF5"),
                Color.parseColor("#E3F7F4"),
                palette.surface,
                palette.surfaceElevated,
                palette.stroke,
                Color.parseColor("#4758EB"),
                palette.primaryButtonBg,
                palette.primaryButtonFg,
                palette.secondaryAccent,
                palette.softPrimaryBg,
                palette.textPrimary,
                palette.textBody,
                palette.textSecondary,
                Color.parseColor("#10B981"),
                Color.parseColor("#DCFCE7"),
                Color.parseColor("#047857"),
                Color.parseColor("#D93860"),
                false
        );
    }

    @NonNull
    private static String resolveDiaryWorkPillText(@NonNull PilgrimRecord record) {
        if (!isBlank(record.animeName)) {
            return "✦ " + record.animeName.trim();
        }
        if (PilgrimPassportHelper.isDomesticRecord(record)) {
            return "✦ 旅途风景";
        }
        return "✦ 圣地打卡";
    }

    @NonNull
    static String resolveTravelStopSublabel(@NonNull RouteTopologyHelper.TopologyStop stop) {
        if (!isBlank(stop.sublabel)) {
            return stop.sublabel.trim();
        }
        if (stop.hasCoordinates) {
            return String.format(Locale.US, "坐标 %.4f, %.4f", stop.latitude, stop.longitude);
        }
        return stop.completed ? "已完成现场巡礼打卡" : "待前往现场巡礼打卡";
    }

    @NonNull
    private static List<PilgrimRecord> filterNonNullRecords(@Nullable List<PilgrimRecord> raw) {
        if (raw == null || raw.isEmpty()) {
            return Collections.emptyList();
        }
        List<PilgrimRecord> result = new ArrayList<>(raw.size());
        for (PilgrimRecord item : raw) {
            if (item != null) {
                result.add(item);
            }
        }
        return result;
    }

    @NonNull
    private static List<RouteTopologyHelper.TopologyStop> filterNonNullStops(
            @Nullable List<RouteTopologyHelper.TopologyStop> raw
    ) {
        if (raw == null || raw.isEmpty()) {
            return Collections.emptyList();
        }
        List<RouteTopologyHelper.TopologyStop> result = new ArrayList<>(raw.size());
        for (RouteTopologyHelper.TopologyStop item : raw) {
            if (item != null) {
                result.add(item);
            }
        }
        return result;
    }

    private static int countCompletedStops(@NonNull List<RouteTopologyHelper.TopologyStop> stops) {
        int completed = 0;
        for (RouteTopologyHelper.TopologyStop stop : stops) {
            if (stop.completed) {
                completed++;
            }
        }
        return completed;
    }

    @NonNull
    private static String formatTodayDate(long timestampMs) {
        long safeMs = timestampMs > 0L ? timestampMs : System.currentTimeMillis();
        return new SimpleDateFormat("yyyy.MM.dd", Locale.CHINA).format(new Date(safeMs));
    }

    private static void drawFourPointStar(
            @NonNull Canvas canvas,
            float cx,
            float cy,
            float r,
            @NonNull Paint paint
    ) {
        float inner = r * 0.26f;
        Path path = new Path();
        path.moveTo(cx, cy - r);
        path.lineTo(cx + inner, cy - inner);
        path.lineTo(cx + r, cy);
        path.lineTo(cx + inner, cy + inner);
        path.lineTo(cx, cy + r);
        path.lineTo(cx - inner, cy + inner);
        path.lineTo(cx - r, cy);
        path.lineTo(cx - inner, cy - inner);
        path.close();
        canvas.drawPath(path, paint);
    }

    @NonNull
    private static Paint createBoldPaint(int color, float textSize) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        paint.setTextSize(textSize);
        paint.setFakeBoldText(true);
        return paint;
    }

    @NonNull
    private static TextPaint createTextPaint(int color, float textSize, boolean bold) {
        TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        paint.setTextSize(textSize);
        paint.setFakeBoldText(bold);
        return paint;
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static int darkenColor(int color, float factor) {
        int r = Math.max(0, Math.min(255, Math.round(Color.red(color) * factor)));
        int g = Math.max(0, Math.min(255, Math.round(Color.green(color) * factor)));
        int b = Math.max(0, Math.min(255, Math.round(Color.blue(color) * factor)));
        return Color.argb(Color.alpha(color), r, g, b);
    }

    private static int blendColors(int baseColor, int tintColor, float ratio) {
        float clamped = Math.max(0f, Math.min(1f, ratio));
        float inv = 1f - clamped;
        int r = Math.round(Color.red(baseColor) * inv + Color.red(tintColor) * clamped);
        int g = Math.round(Color.green(baseColor) * inv + Color.green(tintColor) * clamped);
        int b = Math.round(Color.blue(baseColor) * inv + Color.blue(tintColor) * clamped);
        return Color.rgb(r, g, b);
    }

    private static boolean isBlank(@Nullable String text) {
        return text == null || text.trim().isEmpty();
    }
}
