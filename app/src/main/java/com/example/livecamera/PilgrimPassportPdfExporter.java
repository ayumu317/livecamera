package com.example.livecamera;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Stage 6C pure-Android {@link PdfDocument} multi-page pilgrimage passport souvenir book exporter.
 * Zero third-party PDF dependencies, zero storage permissions (uses SAF OutputStream / Uri), and
 * pure-Java pagination planner tested directly on JVM.
 */
public final class PilgrimPassportPdfExporter {

    public static final String MIME_PDF = "application/pdf";
    public static final int PAGE_WIDTH_PT = 595;
    public static final int PAGE_HEIGHT_PT = 842;
    public static final int MAX_RECORDS_PER_EXPORT = 40;
    public static final int RECORDS_PER_SPREAD_PAGE = 2;

    private static final int MAX_PHOTO_DECODE_EDGE = 760;

    public interface ProgressListener {
        void onProgress(int completedPages, int totalPages);
    }

    public static final class PageSpread {
        public final int pageNumber;
        @NonNull
        public final List<PilgrimRecord> records;

        public PageSpread(int pageNumber, @NonNull List<PilgrimRecord> records) {
            this.pageNumber = pageNumber;
            this.records = Collections.unmodifiableList(new ArrayList<>(records));
        }
    }

    public static final class ExportPlan {
        @NonNull
        public final String passportCode;
        @NonNull
        public final String rankTitle;
        @NonNull
        public final String generatedDateLabel;
        @NonNull
        public final String suggestedFileName;
        public final int totalCheckIns;
        public final int uniqueWorksCount;
        public final int unlockedStampsCount;
        public final int totalStampsCount;
        public final int includedRecordCount;
        public final int omittedRecordCount;
        public final int totalPages;
        @NonNull
        public final List<PilgrimAchievementHelper.StampAchievement> unlockedStamps;
        @NonNull
        public final List<PageSpread> spreads;

        public ExportPlan(
                @NonNull String passportCode,
                @NonNull String rankTitle,
                @NonNull String generatedDateLabel,
                @NonNull String suggestedFileName,
                int totalCheckIns,
                int uniqueWorksCount,
                int unlockedStampsCount,
                int totalStampsCount,
                int includedRecordCount,
                int omittedRecordCount,
                int totalPages,
                @NonNull List<PilgrimAchievementHelper.StampAchievement> unlockedStamps,
                @NonNull List<PageSpread> spreads
        ) {
            this.passportCode = passportCode;
            this.rankTitle = rankTitle;
            this.generatedDateLabel = generatedDateLabel;
            this.suggestedFileName = suggestedFileName;
            this.totalCheckIns = Math.max(0, totalCheckIns);
            this.uniqueWorksCount = Math.max(0, uniqueWorksCount);
            this.unlockedStampsCount = Math.max(0, unlockedStampsCount);
            this.totalStampsCount = Math.max(1, totalStampsCount);
            this.includedRecordCount = Math.max(0, includedRecordCount);
            this.omittedRecordCount = Math.max(0, omittedRecordCount);
            this.totalPages = Math.max(1, totalPages);
            this.unlockedStamps = Collections.unmodifiableList(new ArrayList<>(unlockedStamps));
            this.spreads = Collections.unmodifiableList(new ArrayList<>(spreads));
        }
    }

    private PilgrimPassportPdfExporter() {
    }

    @NonNull
    public static String buildSuggestedFileName(long epochMillis) {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyyMMdd", Locale.US);
        fmt.setTimeZone(TimeZone.getDefault());
        return "pilgrim_passport_" + fmt.format(new Date(epochMillis > 0L ? epochMillis : System.currentTimeMillis())) + ".pdf";
    }

    @NonNull
    public static String buildPassportCode(int totalCheckIns, int uniqueWorksCount, long latestTs) {
        int year = 2027;
        try {
            SimpleDateFormat yFmt = new SimpleDateFormat("yyyy", Locale.US);
            yFmt.setTimeZone(TimeZone.getDefault());
            year = Integer.parseInt(yFmt.format(new Date(latestTs > 0L ? latestTs : System.currentTimeMillis())));
        } catch (Exception ignored) {
            // Default fallback year
        }
        int serial = Math.abs((totalCheckIns * 31 + uniqueWorksCount * 97 + (int) (latestTs % 1000L))) % 9000 + 1000;
        return String.format(Locale.US, "XUNLI-%04d-%04d", year, serial);
    }

    /**
     * Pure-Java pagination & cover metadata planner (fully testable on JVM without Android PDF).
     */
    @NonNull
    public static ExportPlan buildExportPlan(
            @Nullable List<PilgrimRecord> records,
            long nowEpochMillis
    ) {
        List<PilgrimRecord> cleanList = new ArrayList<>();
        if (records != null) {
            for (PilgrimRecord rec : records) {
                if (rec != null) {
                    cleanList.add(rec);
                }
            }
        }
        PilgrimPassportHelper.PassportStats stats = PilgrimPassportHelper.computeStats(cleanList);
        PilgrimAchievementHelper.AchievementSummary ach = PilgrimAchievementHelper.evaluate(cleanList);

        List<PilgrimAchievementHelper.StampAchievement> unlocked = new ArrayList<>();
        for (PilgrimAchievementHelper.StampAchievement item : ach.achievements) {
            if (item != null && item.unlocked) {
                unlocked.add(item);
            }
        }

        int includedCount = Math.min(cleanList.size(), MAX_RECORDS_PER_EXPORT);
        int omittedCount = Math.max(0, cleanList.size() - includedCount);
        List<PageSpread> spreads = new ArrayList<>();
        int pageNum = 2;
        for (int i = 0; i < includedCount; i += RECORDS_PER_SPREAD_PAGE) {
            int end = Math.min(includedCount, i + RECORDS_PER_SPREAD_PAGE);
            spreads.add(new PageSpread(pageNum++, cleanList.subList(i, end)));
        }

        int totalPages = 1 + spreads.size();
        long safeNow = nowEpochMillis > 0L ? nowEpochMillis : System.currentTimeMillis();
        SimpleDateFormat dateFmt = new SimpleDateFormat("yyyy.MM.dd", Locale.US);
        dateFmt.setTimeZone(TimeZone.getDefault());
        String dateLabel = dateFmt.format(new Date(safeNow));
        String code = buildPassportCode(stats.totalCheckIns, stats.uniqueWorksCount, stats.latestTimestamp > 0L ? stats.latestTimestamp : safeNow);

        return new ExportPlan(
                code,
                ach.rankTitle,
                dateLabel,
                buildSuggestedFileName(safeNow),
                stats.totalCheckIns,
                stats.uniqueWorksCount,
                ach.unlockedCount,
                ach.totalCount,
                includedCount,
                omittedCount,
                totalPages,
                unlocked,
                spreads
        );
    }

    /**
     * Exports a multi-page pilgrimage passport PDF directly to a SAF {@link Uri}.
     */
    @NonNull
    public static ExportPlan exportToUri(
            @NonNull Context context,
            @Nullable List<PilgrimRecord> records,
            @NonNull Uri targetUri,
            @Nullable ProgressListener progressListener
    ) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        if (resolver == null) {
            throw new IOException("ContentResolver unavailable");
        }
        try (OutputStream out = resolver.openOutputStream(targetUri)) {
            if (out == null) {
                throw new IOException("Unable to open PDF output stream");
            }
            return exportToOutputStream(context, records, out, progressListener);
        }
    }

    /**
     * Renders and writes the multi-page A4 pilgrimage passport PDF into {@code outputStream}.
     */
    @NonNull
    public static ExportPlan exportToOutputStream(
            @NonNull Context context,
            @Nullable List<PilgrimRecord> records,
            @NonNull OutputStream outputStream,
            @Nullable ProgressListener progressListener
    ) throws IOException {
        ExportPlan plan = buildExportPlan(records, System.currentTimeMillis());
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(context);

        PdfDocument pdf = new PdfDocument();
        try {
            // Page 1: Embossed Cover + Passport Stats + Unlocked Shrine Stamps Spread
            PdfDocument.PageInfo coverInfo = new PdfDocument.PageInfo.Builder(
                    PAGE_WIDTH_PT, PAGE_HEIGHT_PT, 1).create();
            PdfDocument.Page coverPage = pdf.startPage(coverInfo);
            drawCoverAndStampsPage(coverPage.getCanvas(), plan, palette);
            pdf.finishPage(coverPage);
            if (progressListener != null) {
                progressListener.onProgress(1, plan.totalPages);
            }

            // Pages 2..N: Editorial Pilgrim Record Spreads (2 per A4 page)
            for (int i = 0; i < plan.spreads.size(); i++) {
                PageSpread spread = plan.spreads.get(i);
                PdfDocument.PageInfo spreadInfo = new PdfDocument.PageInfo.Builder(
                        PAGE_WIDTH_PT, PAGE_HEIGHT_PT, spread.pageNumber).create();
                PdfDocument.Page page = pdf.startPage(spreadInfo);
                drawRecordSpreadPage(context, page.getCanvas(), spread, plan, palette);
                pdf.finishPage(page);
                if (progressListener != null) {
                    progressListener.onProgress(i + 2, plan.totalPages);
                }
            }

            pdf.writeTo(outputStream);
            outputStream.flush();
            return plan;
        } finally {
            pdf.close();
        }
    }

    private static void drawCoverAndStampsPage(
            @NonNull Canvas canvas,
            @NonNull ExportPlan plan,
            @NonNull AppThemeStyler.Palette palette
    ) {
        // Warm luminous washi / sky paper background (print-friendly light aesthetic)
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setShader(new LinearGradient(
                0f, 0f, PAGE_WIDTH_PT, PAGE_HEIGHT_PT,
                Color.parseColor("#F5F8FF"), Color.parseColor("#FFF9F2"),
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0f, 0f, PAGE_WIDTH_PT, PAGE_HEIGHT_PT, bg);

        int accent = palette.isDark ? Color.parseColor("#4758EB") : palette.primaryButtonBg;
        int inkPrimary = Color.parseColor("#181D31");
        int inkSecondary = Color.parseColor("#56627F");
        int strokeColor = Color.parseColor("#D5DFF5");

        // Embossed passport cover header card
        RectF coverRect = new RectF(36f, 38f, PAGE_WIDTH_PT - 36f, 332f);
        Paint coverBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        coverBg.setShader(new LinearGradient(
                coverRect.left, coverRect.top, coverRect.right, coverRect.bottom,
                Color.parseColor("#1A2242"), Color.parseColor("#2A3566"),
                Shader.TileMode.CLAMP
        ));
        canvas.drawRoundRect(coverRect, 22f, 22f, coverBg);

        // Inner gold passport frame border
        RectF goldFrame = new RectF(coverRect.left + 14f, coverRect.top + 14f,
                coverRect.right - 14f, coverRect.bottom - 14f);
        Paint goldStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        goldStroke.setStyle(Paint.Style.STROKE);
        goldStroke.setStrokeWidth(1.5f);
        goldStroke.setColor(Color.parseColor("#D9B66C"));
        canvas.drawRoundRect(goldFrame, 14f, 14f, goldStroke);

        // Eyebrow & Title
        Paint goldText = new Paint(Paint.ANTI_ALIAS_FLAG);
        goldText.setColor(Color.parseColor("#F3D99B"));
        goldText.setTextSize(11f);
        goldText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        goldText.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("PILGRIM JOURNEY PASSPORT  ·  圣地巡礼电子护照", PAGE_WIDTH_PT * 0.5f, 82f, goldText);

        Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(Color.WHITE);
        titlePaint.setTextSize(28f);
        titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        titlePaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("巡礼手帐纪念本", PAGE_WIDTH_PT * 0.5f, 130f, titlePaint);

        // Circular gold emblem seal
        float cx = PAGE_WIDTH_PT * 0.5f;
        float cy = 196f;
        Paint sealOuter = new Paint(Paint.ANTI_ALIAS_FLAG);
        sealOuter.setStyle(Paint.Style.STROKE);
        sealOuter.setStrokeWidth(2f);
        sealOuter.setColor(Color.parseColor("#E6C378"));
        canvas.drawCircle(cx, cy, 38f, sealOuter);
        Paint sealInner = new Paint(Paint.ANTI_ALIAS_FLAG);
        sealInner.setStyle(Paint.Style.STROKE);
        sealInner.setStrokeWidth(1f);
        sealInner.setPathEffect(new DashPathEffect(new float[] {4f, 3f}, 0f));
        sealInner.setColor(Color.parseColor("#B5D9B66C"));
        canvas.drawCircle(cx, cy, 31f, sealInner);

        Paint sealKanji = new Paint(Paint.ANTI_ALIAS_FLAG);
        sealKanji.setColor(Color.parseColor("#F7E4B2"));
        sealKanji.setTextSize(16f);
        sealKanji.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        sealKanji.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("巡礼済", cx, cy + 6f, sealKanji);

        // Rank + Serial Code
        Paint rankPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rankPaint.setColor(Color.parseColor("#E8EEFF"));
        rankPaint.setTextSize(14f);
        rankPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        rankPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("✦ " + plan.rankTitle + " ✦", cx, 266f, rankPaint);

        Paint codePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        codePaint.setColor(Color.parseColor("#A5B4D8"));
        codePaint.setTextSize(10.5f);
        codePaint.setTypeface(Typeface.MONOSPACE);
        codePaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("NO. " + plan.passportCode + "   ·   签发 " + plan.generatedDateLabel, cx, 294f, codePaint);

        // 3 KPI tiles row
        float kpiTop = 354f;
        float kpiH = 74f;
        float gap = 14f;
        float kpiW = (PAGE_WIDTH_PT - 72f - gap * 2f) / 3f;
        drawPdfKpiTile(canvas, 36f, kpiTop, kpiW, kpiH, String.valueOf(plan.totalCheckIns), "累计巡礼打卡", accent, inkSecondary, strokeColor);
        drawPdfKpiTile(canvas, 36f + kpiW + gap, kpiTop, kpiW, kpiH, String.valueOf(plan.uniqueWorksCount), "涵盖作品数", accent, inkSecondary, strokeColor);
        drawPdfKpiTile(canvas, 36f + (kpiW + gap) * 2f, kpiTop, kpiW, kpiH,
                plan.unlockedStampsCount + "/" + plan.totalStampsCount, "已解锁朱印", accent, inkSecondary, strokeColor);

        // Shrine Stamp Visa Section
        float stampSecTop = 452f;
        Paint secTitle = new Paint(Paint.ANTI_ALIAS_FLAG);
        secTitle.setColor(inkPrimary);
        secTitle.setTextSize(14.5f);
        secTitle.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("✦ 御朱印与铁道纪念章", 36f, stampSecTop, secTitle);

        RectF stampBox = new RectF(36f, stampSecTop + 12f, PAGE_WIDTH_PT - 36f, 766f);
        Paint boxFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        boxFill.setColor(Color.WHITE);
        canvas.drawRoundRect(stampBox, 16f, 16f, boxFill);
        Paint boxStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        boxStroke.setStyle(Paint.Style.STROKE);
        boxStroke.setStrokeWidth(1.2f);
        boxStroke.setColor(strokeColor);
        canvas.drawRoundRect(stampBox, 16f, 16f, boxStroke);

        if (plan.unlockedStamps.isEmpty()) {
            Paint emptyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            emptyPaint.setColor(inkSecondary);
            emptyPaint.setTextSize(12.5f);
            emptyPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("完成首次打卡即可在护照本上加盖专属日式朱印", PAGE_WIDTH_PT * 0.5f, stampBox.centerY(), emptyPaint);
        } else {
            int maxShow = Math.min(plan.unlockedStamps.size(), 6);
            int cols = 3;
            float cellW = stampBox.width() / cols;
            float cellH = stampBox.height() / 2f;
            for (int i = 0; i < maxShow; i++) {
                PilgrimAchievementHelper.StampAchievement stamp = plan.unlockedStamps.get(i);
                int col = i % cols;
                int row = i / cols;
                float scx = stampBox.left + cellW * (col + 0.5f);
                float scy = stampBox.top + cellH * (row + 0.44f);
                drawPdfMiniStamp(canvas, scx, scy, 40f, stamp);

                Paint stTitle = new Paint(Paint.ANTI_ALIAS_FLAG);
                stTitle.setColor(inkPrimary);
                stTitle.setTextSize(10.5f);
                stTitle.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                stTitle.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(stamp.title, scx, scy + 56f, stTitle);

                Paint stDate = new Paint(Paint.ANTI_ALIAS_FLAG);
                stDate.setColor(inkSecondary);
                stDate.setTextSize(9f);
                stDate.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(
                        stamp.formattedUnlockDate.isEmpty() ? "已解锁" : stamp.formattedUnlockDate,
                        scx, scy + 70f, stDate
                );
            }
        }

        drawPageFooter(canvas, 1, plan.totalPages, plan.passportCode, inkSecondary, strokeColor);
    }

    private static void drawPdfKpiTile(
            @NonNull Canvas canvas,
            float left,
            float top,
            float width,
            float height,
            @NonNull String value,
            @NonNull String label,
            int accentColor,
            int labelColor,
            int strokeColor
    ) {
        RectF r = new RectF(left, top, left + width, top + height);
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(Color.WHITE);
        canvas.drawRoundRect(r, 14f, 14f, bg);
        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(1.2f);
        stroke.setColor(strokeColor);
        canvas.drawRoundRect(r, 14f, 14f, stroke);

        Paint valPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        valPaint.setColor(accentColor);
        valPaint.setTextSize(22f);
        valPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        valPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(value, r.centerX(), top + 38f, valPaint);

        Paint labPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labPaint.setColor(labelColor);
        labPaint.setTextSize(10.5f);
        labPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(label, r.centerX(), top + 58f, labPaint);
    }

    private static void drawPdfMiniStamp(
            @NonNull Canvas canvas,
            float cx,
            float cy,
            float radius,
            @NonNull PilgrimAchievementHelper.StampAchievement stamp
    ) {
        int ink = resolveStampInkColor(stamp.palette);
        canvas.save();
        canvas.rotate(stamp.shape.tiltDegrees, cx, cy);

        Paint wash = new Paint(Paint.ANTI_ALIAS_FLAG);
        wash.setColor(Color.argb(26, Color.red(ink), Color.green(ink), Color.blue(ink)));
        Paint outer = new Paint(Paint.ANTI_ALIAS_FLAG);
        outer.setStyle(Paint.Style.STROKE);
        outer.setStrokeWidth(2.4f);
        outer.setColor(ink);
        Paint inner = new Paint(Paint.ANTI_ALIAS_FLAG);
        inner.setStyle(Paint.Style.STROKE);
        inner.setStrokeWidth(1.0f);
        inner.setColor(ink);

        if (stamp.shape == PilgrimAchievementHelper.StampShape.SQUARE_HANKO) {
            RectF box = new RectF(cx - radius * 0.9f, cy - radius * 0.9f, cx + radius * 0.9f, cy + radius * 0.9f);
            canvas.drawRoundRect(box, 6f, 6f, wash);
            canvas.drawRoundRect(box, 6f, 6f, outer);
            RectF inBox = new RectF(box.left + 4f, box.top + 4f, box.right - 4f, box.bottom - 4f);
            canvas.drawRoundRect(inBox, 4f, 4f, inner);
        } else if (stamp.shape == PilgrimAchievementHelper.StampShape.DIAMOND_CREST) {
            Path p = new Path();
            p.moveTo(cx, cy - radius);
            p.lineTo(cx + radius, cy);
            p.lineTo(cx, cy + radius);
            p.lineTo(cx - radius, cy);
            p.close();
            canvas.drawPath(p, wash);
            canvas.drawPath(p, outer);
        } else {
            canvas.drawCircle(cx, cy, radius, wash);
            canvas.drawCircle(cx, cy, radius, outer);
            canvas.drawCircle(cx, cy, radius * 0.82f, inner);
        }

        Paint kanji = new Paint(Paint.ANTI_ALIAS_FLAG);
        kanji.setColor(ink);
        kanji.setTextSize(15f);
        kanji.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        kanji.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(stamp.kanjiSeal, cx, cy + 5.5f, kanji);
        canvas.restore();
    }

    private static void drawRecordSpreadPage(
            @NonNull Context context,
            @NonNull Canvas canvas,
            @NonNull PageSpread spread,
            @NonNull ExportPlan plan,
            @NonNull AppThemeStyler.Palette palette
    ) {
        canvas.drawColor(Color.parseColor("#FAFBFD"));
        int accent = palette.isDark ? Color.parseColor("#4758EB") : palette.primaryButtonBg;
        int inkPrimary = Color.parseColor("#181D31");
        int inkBody = Color.parseColor("#3E4863");
        int inkSecondary = Color.parseColor("#56627F");
        int strokeColor = Color.parseColor("#DCE3FA");

        // Header line
        Paint headPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        headPaint.setColor(inkSecondary);
        headPaint.setTextSize(10.5f);
        headPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("✦ 巡礼护照足迹页  ·  " + plan.passportCode, 36f, 36f, headPaint);

        float cardTop = 52f;
        float cardH = 352f;
        float cardGap = 18f;
        for (int i = 0; i < spread.records.size(); i++) {
            PilgrimRecord rec = spread.records.get(i);
            float top = cardTop + i * (cardH + cardGap);
            drawRecordCardOnPdf(context, canvas, rec, new RectF(36f, top, PAGE_WIDTH_PT - 36f, top + cardH),
                    accent, inkPrimary, inkBody, inkSecondary, strokeColor);
        }

        drawPageFooter(canvas, spread.pageNumber, plan.totalPages, plan.passportCode, inkSecondary, strokeColor);
    }

    private static void drawRecordCardOnPdf(
            @NonNull Context context,
            @NonNull Canvas canvas,
            @NonNull PilgrimRecord record,
            @NonNull RectF cardRect,
            int accentColor,
            int inkPrimary,
            int inkBody,
            int inkSecondary,
            int strokeColor
    ) {
        Paint cardBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardBg.setColor(Color.WHITE);
        canvas.drawRoundRect(cardRect, 16f, 16f, cardBg);

        Paint cardStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardStroke.setStyle(Paint.Style.STROKE);
        cardStroke.setStrokeWidth(1.2f);
        cardStroke.setColor(strokeColor);
        canvas.drawRoundRect(cardRect, 16f, 16f, cardStroke);

        float pad = 16f;
        RectF photoRect = new RectF(
                cardRect.left + pad,
                cardRect.top + pad,
                cardRect.right - pad,
                cardRect.top + pad + 188f
        );
        Paint photoBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        photoBg.setColor(Color.parseColor("#EEF2FB"));

        Path clip = new Path();
        clip.addRoundRect(photoRect, 12f, 12f, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        canvas.drawRect(photoRect, photoBg);

        Bitmap photo = decodeRecordBitmap(context, record.localImageUri);
        if (photo != null) {
            try {
                Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                SceneCompareView.drawAlignedCenterCrop(canvas, photo, photoRect, 1f, 0f, 0f, bmpPaint);
            } finally {
                photo.recycle();
            }
        } else {
            Paint placeholderText = new Paint(Paint.ANTI_ALIAS_FLAG);
            placeholderText.setColor(inkSecondary);
            placeholderText.setTextSize(12f);
            placeholderText.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("巡礼实拍纪念", photoRect.centerX(), photoRect.centerY() + 4f, placeholderText);
        }
        canvas.restore();

        // Postmark date pill on top-right of photo
        String dateText = formatRecordDate(record.timestamp);
        if (!dateText.isEmpty()) {
            Paint pillBg = new Paint(Paint.ANTI_ALIAS_FLAG);
            pillBg.setColor(Color.parseColor("#CC141B34"));
            Paint pillTxt = new Paint(Paint.ANTI_ALIAS_FLAG);
            pillTxt.setColor(Color.WHITE);
            pillTxt.setTextSize(9.5f);
            pillTxt.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            float tw = pillTxt.measureText(dateText);
            RectF pill = new RectF(photoRect.right - tw - 24f, photoRect.top + 10f, photoRect.right - 10f, photoRect.top + 28f);
            canvas.drawRoundRect(pill, 9f, 9f, pillBg);
            canvas.drawText(dateText, pill.left + 7f, pill.top + 12.5f, pillTxt);
        }

        // Title + Location
        float textTop = photoRect.bottom + 14f;
        float textW = cardRect.width() - pad * 2f;
        TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(inkPrimary);
        titlePaint.setTextSize(15f);
        titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        String title = safeOrFallback(record.animeName, "巡礼记录");
        CharSequence ellipTitle = TextUtils.ellipsize(title, titlePaint, textW, TextUtils.TruncateAt.END);
        canvas.drawText(ellipTitle, 0, ellipTitle.length(), cardRect.left + pad, textTop + 14f, titlePaint);

        TextPaint locPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        locPaint.setColor(accentColor);
        locPaint.setTextSize(11.5f);
        locPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        String loc = "📍 " + safeOrFallback(record.locationName, "实地巡礼点");
        CharSequence ellipLoc = TextUtils.ellipsize(loc, locPaint, textW, TextUtils.TruncateAt.END);
        canvas.drawText(ellipLoc, 0, ellipLoc.length(), cardRect.left + pad, textTop + 34f, locPaint);

        // Commentary excerpt (up to 3 lines)
        String desc = safeOrFallback(record.description, "已盖章收录至巡礼电子护照本。").replace('\n', ' ');
        TextPaint bodyPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        bodyPaint.setColor(inkBody);
        bodyPaint.setTextSize(10.5f);
        StaticLayout bodyLayout = StaticLayout.Builder.obtain(desc, 0, desc.length(), bodyPaint, (int) textW)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2.5f, 1f)
                .setMaxLines(3)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build();
        canvas.save();
        canvas.translate(cardRect.left + pad, textTop + 44f);
        bodyLayout.draw(canvas);
        canvas.restore();
    }

    private static void drawPageFooter(
            @NonNull Canvas canvas,
            int pageNum,
            int totalPages,
            @NonNull String code,
            int textColor,
            int strokeColor
    ) {
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(strokeColor);
        line.setStrokeWidth(1f);
        canvas.drawLine(36f, PAGE_HEIGHT_PT - 48f, PAGE_WIDTH_PT - 36f, PAGE_HEIGHT_PT - 48f, line);

        Paint left = new Paint(Paint.ANTI_ALIAS_FLAG);
        left.setColor(textColor);
        left.setTextSize(9.5f);
        canvas.drawText("✦ 巡礼相机 · " + code, 36f, PAGE_HEIGHT_PT - 28f, left);

        Paint right = new Paint(Paint.ANTI_ALIAS_FLAG);
        right.setColor(textColor);
        right.setTextSize(9.5f);
        right.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText("Page " + pageNum + " / " + totalPages, PAGE_WIDTH_PT - 36f, PAGE_HEIGHT_PT - 28f, right);
    }

    @Nullable
    private static Bitmap decodeRecordBitmap(@NonNull Context context, @Nullable String rawUri) {
        if (rawUri == null || rawUri.trim().isEmpty()) {
            return null;
        }
        Uri uri;
        String trimmed = rawUri.trim();
        try {
            uri = trimmed.startsWith("/") ? Uri.fromFile(new File(trimmed)) : Uri.parse(trimmed);
        } catch (Exception ignored) {
            return null;
        }
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream s = openStream(context, uri)) {
                if (s == null) return null;
                BitmapFactory.decodeStream(s, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            int sample = 1;
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxDim / (sample * 2) >= MAX_PHOTO_DECODE_EDGE) {
                sample *= 2;
            }
            opts.inSampleSize = Math.max(1, sample);
            try (InputStream s = openStream(context, uri)) {
                if (s == null) return null;
                return BitmapFactory.decodeStream(s, null, opts);
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Nullable
    private static InputStream openStream(@NonNull Context context, @NonNull Uri uri) throws IOException {
        if ("file".equalsIgnoreCase(uri.getScheme())) {
            String path = uri.getPath();
            if (path == null) return null;
            File file = new File(path);
            return (file.exists() && file.canRead()) ? new FileInputStream(file) : null;
        }
        if ("content".equalsIgnoreCase(uri.getScheme()) && context.getContentResolver() != null) {
            return context.getContentResolver().openInputStream(uri);
        }
        return null;
    }

    private static int resolveStampInkColor(@NonNull PilgrimAchievementHelper.StampPalette p) {
        switch (p) {
            case INDIGO:
                return Color.parseColor("#3B4FD8");
            case EMERALD:
                return Color.parseColor("#0F7B58");
            case AMBER:
                return Color.parseColor("#B45309");
            case SAKURA:
                return Color.parseColor("#C81E68");
            case CRIMSON:
            default:
                return Color.parseColor("#C82838");
        }
    }

    @NonNull
    private static String formatRecordDate(long timestampMs) {
        if (timestampMs <= 0L) {
            return "";
        }
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy.MM.dd", Locale.US);
        fmt.setTimeZone(TimeZone.getDefault());
        return fmt.format(new Date(timestampMs));
    }

    @NonNull
    private static String safeOrFallback(@Nullable String val, @NonNull String fallback) {
        if (val == null) return fallback;
        String t = val.trim();
        return t.isEmpty() ? fallback : t;
    }
}
