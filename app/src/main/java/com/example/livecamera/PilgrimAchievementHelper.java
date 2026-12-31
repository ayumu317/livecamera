package com.example.livecamera;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pure-Java 12-stamp Japanese shrine / station achievement engine computed live from
 * {@link PilgrimRecord} lists with zero Room schema changes, featuring 5 authentic stamp
 * silhouettes, 4 themed 900x1200 collectible souvenir card styles, and FileProvider sharing.
 */
public final class PilgrimAchievementHelper {

    public static final int TOTAL_STAMPS = 12;
    public static final int SHARE_CARD_WIDTH = 900;
    public static final int SHARE_CARD_HEIGHT = 1200;
    static final int PREVIEW_CARD_WIDTH = 450;
    static final int PREVIEW_CARD_HEIGHT = 600;

    private static final String RANK_APPRENTICE = "见习巡礼官";
    private static final String RANK_EXPLORER = "圣地探索家";
    private static final String RANK_MASTER = "高阶巡礼师";
    private static final String RANK_LEGEND = "殿堂级制霸者";

    private static final ExecutorService SHARE_EXECUTOR = Executors.newSingleThreadExecutor();

    public enum StampPalette {
        CRIMSON,
        INDIGO,
        EMERALD,
        AMBER,
        SAKURA
    }

    public enum StampShape {
        CIRCULAR_SHRINE("神社圆印", -8f),
        SQUARE_HANKO("古风方印", -4f),
        OCTAGON_STATION("铁道站章", 5f),
        PETAL_SAKURA("花瓣御印", -6f),
        DIAMOND_CREST("星纹徽印", 4f);

        @NonNull
        public final String displayLabel;
        public final float tiltDegrees;

        StampShape(@NonNull String displayLabel, float tiltDegrees) {
            this.displayLabel = displayLabel;
            this.tiltDegrees = tiltDegrees;
        }
    }

    public enum CardStyle {
        WASHI_GOSHUIN("和纸御朱印", "#C82838"),
        JR_TICKET("铁道车票", "#1B5E4B"),
        MIDNIGHT_GOLD("黑金星夜", "#D4A853"),
        SAKURA_GLASS("晴空手帐", "#5B6CFF");

        @NonNull
        public final String displayLabel;
        @NonNull
        public final String swatchHex;

        CardStyle(@NonNull String displayLabel, @NonNull String swatchHex) {
            this.displayLabel = displayLabel;
            this.swatchHex = swatchHex;
        }
    }

    public static final class StampAchievement {
        @NonNull
        public final String id;
        @NonNull
        public final String title;
        @NonNull
        public final String kanjiSeal;
        @NonNull
        public final String subtitle;
        @NonNull
        public final StampPalette palette;
        @NonNull
        public final StampShape shape;
        @NonNull
        public final CardStyle defaultCardStyle;
        public final int currentProgress;
        public final int targetProgress;
        public final boolean unlocked;
        public final long unlockedTimestamp;
        @NonNull
        public final String formattedUnlockDate;
        public final float progressFraction;

        public StampAchievement(
                @NonNull String id,
                @NonNull String title,
                @NonNull String kanjiSeal,
                @NonNull String subtitle,
                @NonNull StampPalette palette,
                int currentProgress,
                int targetProgress,
                boolean unlocked,
                long unlockedTimestamp,
                @NonNull String formattedUnlockDate,
                float progressFraction
        ) {
            this(
                    id, title, kanjiSeal, subtitle, palette,
                    StampShape.CIRCULAR_SHRINE, CardStyle.WASHI_GOSHUIN,
                    currentProgress, targetProgress, unlocked,
                    unlockedTimestamp, formattedUnlockDate, progressFraction
            );
        }

        public StampAchievement(
                @NonNull String id,
                @NonNull String title,
                @NonNull String kanjiSeal,
                @NonNull String subtitle,
                @NonNull StampPalette palette,
                @NonNull StampShape shape,
                @NonNull CardStyle defaultCardStyle,
                int currentProgress,
                int targetProgress,
                boolean unlocked,
                long unlockedTimestamp,
                @NonNull String formattedUnlockDate,
                float progressFraction
        ) {
            this.id = id;
            this.title = title;
            this.kanjiSeal = kanjiSeal;
            this.subtitle = subtitle;
            this.palette = palette;
            this.shape = shape;
            this.defaultCardStyle = defaultCardStyle;
            this.currentProgress = Math.max(0, currentProgress);
            this.targetProgress = Math.max(1, targetProgress);
            this.unlocked = unlocked;
            this.unlockedTimestamp = Math.max(0L, unlockedTimestamp);
            this.formattedUnlockDate = formattedUnlockDate;
            this.progressFraction = clampUnit(progressFraction);
        }
    }

    public static final class AchievementSummary {
        public final int unlockedCount;
        public final int totalCount;
        public final int completionPercent;
        @NonNull
        public final String rankTitle;
        @NonNull
        public final List<StampAchievement> achievements;

        public AchievementSummary(
                int unlockedCount,
                int totalCount,
                int completionPercent,
                @NonNull String rankTitle,
                @NonNull List<StampAchievement> achievements
        ) {
            this.unlockedCount = Math.max(0, unlockedCount);
            this.totalCount = Math.max(1, totalCount);
            this.completionPercent = Math.max(0, Math.min(100, completionPercent));
            this.rankTitle = rankTitle;
            this.achievements = Collections.unmodifiableList(new ArrayList<>(achievements));
        }
    }

    private PilgrimAchievementHelper() {
    }

    @NonNull
    public static AchievementSummary evaluate(@Nullable List<PilgrimRecord> records) {
        return evaluate(records, TimeZone.getDefault());
    }

    @NonNull
    public static AchievementSummary evaluate(
            @Nullable List<PilgrimRecord> records,
            @NonNull TimeZone timeZone
    ) {
        List<PilgrimRecord> ordered = collectChronologicalRecords(records);

        int totalCount = 0;
        long firstStepTs = 0L;
        long threeSpotsTs = 0L;
        long tenSpotsTs = 0L;

        Set<String> uniqueWorkKeys = new HashSet<>();
        long multiWorksTs = 0L;

        Map<String, Integer> workCounts = new HashMap<>();
        int maxSingleWorkCount = 0;
        long workDevoteeTs = 0L;

        int overseasCount = 0;
        long overseasTs = 0L;

        int domesticCount = 0;
        long domesticTs = 0L;

        int dualWorldProgress = 0;
        long dualWorldTs = 0L;

        int nightCount = 0;
        long nightTs = 0L;

        int goldenCount = 0;
        long goldenTs = 0L;

        int photoCount = 0;
        long photoArchivistTs = 0L;

        int referenceCount = 0;
        long referenceMatcherTs = 0L;

        Calendar calendar = Calendar.getInstance(timeZone);

        for (PilgrimRecord record : ordered) {
            long ts = record.timestamp > 0L ? record.timestamp : 0L;

            totalCount++;
            if (totalCount == 1) {
                firstStepTs = ts;
            }
            if (totalCount == 3) {
                threeSpotsTs = ts;
            }
            if (totalCount == 10) {
                tenSpotsTs = ts;
            }

            String trimmedWork = safeTrim(record.animeName);
            if (!trimmedWork.isEmpty()) {
                String workKey = trimmedWork.toLowerCase(Locale.ROOT);
                if (uniqueWorkKeys.add(workKey) && uniqueWorkKeys.size() == 3) {
                    multiWorksTs = ts;
                }
                int nextWorkCount = (workCounts.containsKey(workKey) ? workCounts.get(workKey) : 0) + 1;
                workCounts.put(workKey, nextWorkCount);
                if (nextWorkCount > maxSingleWorkCount) {
                    maxSingleWorkCount = nextWorkCount;
                }
                if (nextWorkCount == 3 && workDevoteeTs == 0L) {
                    workDevoteeTs = ts;
                }
            }

            boolean domestic = PilgrimPassportHelper.isDomesticRecord(record);
            if (domestic) {
                domesticCount++;
                if (domesticCount == 1) {
                    domesticTs = ts;
                }
            } else {
                overseasCount++;
                if (overseasCount == 1) {
                    overseasTs = ts;
                }
            }

            int nextDualWorld = (overseasCount >= 1 ? 1 : 0) + (domesticCount >= 1 ? 1 : 0);
            if (nextDualWorld == 2 && dualWorldProgress < 2) {
                dualWorldTs = ts;
            }
            dualWorldProgress = nextDualWorld;

            if (ts > 0L) {
                calendar.setTimeInMillis(ts);
                int hour = calendar.get(Calendar.HOUR_OF_DAY);
                int minute = calendar.get(Calendar.MINUTE);
                if (isNightHour(hour)) {
                    nightCount++;
                    if (nightCount == 1) {
                        nightTs = ts;
                    }
                }
                if (isGoldenTime(hour, minute)) {
                    goldenCount++;
                    if (goldenCount == 1) {
                        goldenTs = ts;
                    }
                }
            }

            if (!isBlank(record.localImageUri)) {
                photoCount++;
                if (photoCount == 5) {
                    photoArchivistTs = ts;
                }
            }

            if (!isBlank(record.referenceImageUrl)) {
                referenceCount++;
                if (referenceCount == 1) {
                    referenceMatcherTs = ts;
                }
            }
        }

        List<StampAchievement> list = new ArrayList<>(TOTAL_STAMPS);
        list.add(buildAchievement(
                "first_step", "初踏圣地", "初踏", "完成第 1 次巡礼或旅途打卡",
                StampPalette.CRIMSON, StampShape.CIRCULAR_SHRINE, CardStyle.WASHI_GOSHUIN,
                totalCount, 1, firstStepTs, timeZone
        ));
        list.add(buildAchievement(
                "three_spots", "巡礼旅人", "旅人", "累计打卡 3 处圣地或旅途坐标",
                StampPalette.INDIGO, StampShape.CIRCULAR_SHRINE, CardStyle.WASHI_GOSHUIN,
                totalCount, 3, threeSpotsTs, timeZone
        ));
        list.add(buildAchievement(
                "ten_spots", "十景制霸", "十景", "累计收集 10 枚巡礼手帐足迹",
                StampPalette.AMBER, StampShape.OCTAGON_STATION, CardStyle.JR_TICKET,
                totalCount, 10, tenSpotsTs, timeZone
        ));
        list.add(buildAchievement(
                "multi_works", "多番巡礼师", "多番", "打卡足迹跨越 3 部不同作品",
                StampPalette.SAKURA, StampShape.PETAL_SAKURA, CardStyle.SAKURA_GLASS,
                uniqueWorkKeys.size(), 3, multiWorksTs, timeZone
        ));
        list.add(buildAchievement(
                "work_devotee", "真爱深耕", "真爱", "单部作品累计打卡达到 3 次",
                StampPalette.CRIMSON, StampShape.SQUARE_HANKO, CardStyle.WASHI_GOSHUIN,
                maxSingleWorkCount, 3, workDevoteeTs, timeZone
        ));
        list.add(buildAchievement(
                "overseas_pilgrim", "远渡圣地", "圣地", "留下 1 条动漫或海外圣地巡礼记录",
                StampPalette.INDIGO, StampShape.OCTAGON_STATION, CardStyle.JR_TICKET,
                overseasCount, 1, overseasTs, timeZone
        ));
        list.add(buildAchievement(
                "domestic_explorer", "山河行者", "山河", "留下 1 条国内山河风景巡礼记录",
                StampPalette.EMERALD, StampShape.DIAMOND_CREST, CardStyle.WASHI_GOSHUIN,
                domesticCount, 1, domesticTs, timeZone
        ));
        list.add(buildAchievement(
                "dual_world", "双界行旅", "双界", "同时集齐动漫圣地与国内旅途足迹",
                StampPalette.SAKURA, StampShape.PETAL_SAKURA, CardStyle.SAKURA_GLASS,
                dualWorldProgress, 2, dualWorldTs, timeZone
        ));
        list.add(buildAchievement(
                "night_owl", "星夜摄影师", "星夜", "在星夜时段（19:00–04:59）完成打卡",
                StampPalette.INDIGO, StampShape.DIAMOND_CREST, CardStyle.MIDNIGHT_GOLD,
                nightCount, 1, nightTs, timeZone
        ));
        list.add(buildAchievement(
                "golden_hunter", "追光捕手", "追光", "在晨光或暮色黄金时段定格画面",
                StampPalette.AMBER, StampShape.DIAMOND_CREST, CardStyle.MIDNIGHT_GOLD,
                goldenCount, 1, goldenTs, timeZone
        ));
        list.add(buildAchievement(
                "photo_archivist", "实拍档案家", "实拍", "累计归档 5 张现场实拍巡礼照片",
                StampPalette.EMERALD, StampShape.SQUARE_HANKO, CardStyle.WASHI_GOSHUIN,
                photoCount, 5, photoArchivistTs, timeZone
        ));
        list.add(buildAchievement(
                "reference_matcher", "同框复刻师", "同框", "完成 1 次带原画参考图的分镜复刻",
                StampPalette.CRIMSON, StampShape.SQUARE_HANKO, CardStyle.WASHI_GOSHUIN,
                referenceCount, 1, referenceMatcherTs, timeZone
        ));

        int unlockedCount = 0;
        for (StampAchievement item : list) {
            if (item.unlocked) {
                unlockedCount++;
            }
        }
        int completionPercent = Math.round((unlockedCount * 100f) / TOTAL_STAMPS);
        String rankTitle = resolveRankTitle(unlockedCount);

        return new AchievementSummary(unlockedCount, TOTAL_STAMPS, completionPercent, rankTitle, list);
    }

    @NonNull
    static String resolveRankTitle(int unlockedCount) {
        if (unlockedCount >= 10) {
            return RANK_LEGEND;
        }
        if (unlockedCount >= 6) {
            return RANK_MASTER;
        }
        if (unlockedCount >= 3) {
            return RANK_EXPLORER;
        }
        return RANK_APPRENTICE;
    }

    public static int resolveStampInkColor(@NonNull StampPalette palette, boolean isDarkTheme) {
        switch (palette) {
            case CRIMSON:
                return Color.parseColor(isDarkTheme ? "#FF6B7B" : "#C82838");
            case INDIGO:
                return Color.parseColor(isDarkTheme ? "#8B9BFF" : "#4758EB");
            case EMERALD:
                return Color.parseColor(isDarkTheme ? "#3DD6A4" : "#0F7B58");
            case AMBER:
                return Color.parseColor(isDarkTheme ? "#FBBF24" : "#B45309");
            case SAKURA:
            default:
                return Color.parseColor(isDarkTheme ? "#FF7AB6" : "#C81E68");
        }
    }

    public static int resolveStampWashColor(@NonNull StampPalette palette, boolean isDarkTheme) {
        switch (palette) {
            case CRIMSON:
                return Color.parseColor(isDarkTheme ? "#331720" : "#FFF0F2");
            case INDIGO:
                return Color.parseColor(isDarkTheme ? "#1E2547" : "#ECEFFF");
            case EMERALD:
                return Color.parseColor(isDarkTheme ? "#132E28" : "#E3F9F3");
            case AMBER:
                return Color.parseColor(isDarkTheme ? "#332512" : "#FFF7E6");
            case SAKURA:
            default:
                return Color.parseColor(isDarkTheme ? "#33182A" : "#FFF0F6");
        }
    }

    /**
     * Builds the closed outer/inner vector silhouette for any of the 5 {@link StampShape} variants
     * into the caller-supplied {@link Path} without allocating extra paths.
     */
    static void buildStampOutlinePath(
            @NonNull Path targetPath,
            @NonNull StampShape shape,
            float cx,
            float cy,
            float radius
    ) {
        targetPath.reset();
        switch (shape) {
            case CIRCULAR_SHRINE:
                targetPath.addCircle(cx, cy, radius, Path.Direction.CW);
                break;
            case SQUARE_HANKO: {
                float half = radius * 0.87f;
                float corner = radius * 0.16f;
                targetPath.addRoundRect(
                        cx - half, cy - half, cx + half, cy + half,
                        corner, corner, Path.Direction.CW
                );
                break;
            }
            case OCTAGON_STATION: {
                float r = radius * 0.98f;
                for (int i = 0; i < 8; i++) {
                    double angle = Math.toRadians(22.5 + i * 45.0);
                    float x = cx + (float) (r * Math.cos(angle));
                    float y = cy + (float) (r * Math.sin(angle));
                    if (i == 0) {
                        targetPath.moveTo(x, y);
                    } else {
                        targetPath.lineTo(x, y);
                    }
                }
                targetPath.close();
                break;
            }
            case PETAL_SAKURA: {
                int lobes = 8;
                float rValley = radius * 0.82f;
                float rPeak = radius * 1.07f;
                for (int i = 0; i < lobes; i++) {
                    double a0 = Math.toRadians(i * 45.0 - 22.5);
                    double aMid = Math.toRadians(i * 45.0);
                    double a1 = Math.toRadians(i * 45.0 + 22.5);
                    float sx = cx + (float) (rValley * Math.cos(a0));
                    float sy = cy + (float) (rValley * Math.sin(a0));
                    float ctrlX = cx + (float) (rPeak * Math.cos(aMid));
                    float ctrlY = cy + (float) (rPeak * Math.sin(aMid));
                    float ex = cx + (float) (rValley * Math.cos(a1));
                    float ey = cy + (float) (rValley * Math.sin(a1));
                    if (i == 0) {
                        targetPath.moveTo(sx, sy);
                    }
                    targetPath.quadTo(ctrlX, ctrlY, ex, ey);
                }
                targetPath.close();
                break;
            }
            case DIAMOND_CREST: {
                float rx = radius * 0.99f;
                float ry = radius * 0.97f;
                float ctrl = radius * 0.56f;
                targetPath.moveTo(cx, cy - ry);
                targetPath.quadTo(cx + ctrl, cy - ctrl, cx + rx, cy);
                targetPath.quadTo(cx + ctrl, cy + ctrl, cx, cy + ry);
                targetPath.quadTo(cx - ctrl, cy + ctrl, cx - rx, cy);
                targetPath.quadTo(cx - ctrl, cy - ctrl, cx, cy - ry);
                targetPath.close();
                break;
            }
            default:
                targetPath.addCircle(cx, cy, radius, Path.Direction.CW);
                break;
        }
    }

    /**
     * Renders a crisp 900x1200 collectible stamp souvenir card in the stamp's default {@link CardStyle}.
     */
    @NonNull
    public static Bitmap renderShareableStampCard(
            @NonNull Context context,
            @NonNull StampAchievement achievement,
            @NonNull AchievementSummary summary
    ) {
        return renderShareableStampCard(context, achievement, summary, achievement.defaultCardStyle);
    }

    /**
     * Renders a crisp 900x1200 collectible stamp souvenir card in the specified {@link CardStyle}.
     */
    @NonNull
    public static Bitmap renderShareableStampCard(
            @NonNull Context context,
            @NonNull StampAchievement achievement,
            @NonNull AchievementSummary summary,
            @NonNull CardStyle cardStyle
    ) {
        return renderCardAtDimensions(
                context, achievement, summary, cardStyle, SHARE_CARD_WIDTH, SHARE_CARD_HEIGHT
        );
    }

    /**
     * Renders a lightweight 450x600 live preview bitmap (exact 3:4 aspect) for the detail sheet.
     */
    @NonNull
    static Bitmap renderStampCardPreview(
            @NonNull Context context,
            @NonNull StampAchievement achievement,
            @NonNull AchievementSummary summary,
            @NonNull CardStyle cardStyle
    ) {
        return renderCardAtDimensions(
                context, achievement, summary, cardStyle, PREVIEW_CARD_WIDTH, PREVIEW_CARD_HEIGHT
        );
    }

    @NonNull
    private static Bitmap renderCardAtDimensions(
            @NonNull Context context,
            @NonNull StampAchievement achievement,
            @NonNull AchievementSummary summary,
            @NonNull CardStyle cardStyle,
            int widthPx,
            int heightPx
    ) {
        Bitmap bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.save();
        canvas.scale(widthPx / (float) SHARE_CARD_WIDTH, heightPx / (float) SHARE_CARD_HEIGHT);

        switch (cardStyle) {
            case JR_TICKET:
                drawJrTicketCard(canvas, achievement, summary);
                break;
            case MIDNIGHT_GOLD:
                drawMidnightGoldCard(canvas, achievement, summary);
                break;
            case SAKURA_GLASS:
                drawSakuraGlassCard(canvas, context, achievement, summary);
                break;
            case WASHI_GOSHUIN:
            default:
                drawWashiGoshuinCard(canvas, achievement, summary);
                break;
        }

        canvas.restore();
        return bitmap;
    }

    /**
     * Shares a 900x1200 PNG stamp souvenir card in the stamp's default {@link CardStyle}.
     */
    public static void shareStampCard(
            @NonNull AppCompatActivity activity,
            @NonNull StampAchievement achievement,
            @NonNull AchievementSummary summary
    ) {
        shareStampCard(activity, achievement, summary, achievement.defaultCardStyle);
    }

    /**
     * Renders and writes a 900x1200 PNG stamp souvenir card in the selected {@link CardStyle}
     * into {@code cacheDir/exports} on a background thread and launches a {@link FileProvider}
     * share chooser.
     */
    public static void shareStampCard(
            @NonNull AppCompatActivity activity,
            @NonNull StampAchievement achievement,
            @NonNull AchievementSummary summary,
            @NonNull CardStyle cardStyle
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        Context appContext = activity.getApplicationContext();
        SHARE_EXECUTOR.execute(() -> {
            Bitmap cardBitmap = null;
            try {
                cardBitmap = renderShareableStampCard(activity, achievement, summary, cardStyle);
                File exportDir = new File(appContext.getCacheDir(), "exports");
                if (!exportDir.exists() && !exportDir.mkdirs()) {
                    throw new IOException("Unable to create exports directory");
                }
                String safeId = achievement.id.replaceAll("[^a-zA-Z0-9_-]", "_");
                String safeStyle = cardStyle.name().toLowerCase(Locale.US);
                String fileName = "pilgrim_stamp_" + safeId + "_" + safeStyle + "_"
                        + System.currentTimeMillis() + ".png";
                File outFile = new File(exportDir, fileName);
                try (FileOutputStream out = new FileOutputStream(outFile)) {
                    if (!cardBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        throw new IOException("Failed to compress stamp card bitmap");
                    }
                    out.flush();
                }

                Uri fileUri = FileProvider.getUriForFile(
                        activity,
                        activity.getPackageName() + ".fileprovider",
                        outFile
                );
                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                shareIntent.setType("image/png");
                shareIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
                shareIntent.putExtra(
                        Intent.EXTRA_SUBJECT,
                        "巡礼护照 · " + achievement.title + "（" + cardStyle.displayLabel + "）"
                );
                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) {
                        return;
                    }
                    try {
                        activity.startActivity(Intent.createChooser(shareIntent, "分享朱印成就卡"));
                    } catch (Exception launchError) {
                        Toast.makeText(activity, "未找到可用的图片分享应用", Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception error) {
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing() && !activity.isDestroyed()) {
                        Toast.makeText(activity, "朱印成就卡生成失败，请稍后重试", Toast.LENGTH_SHORT).show();
                    }
                });
            } finally {
                if (cardBitmap != null && !cardBitmap.isRecycled()) {
                    cardBitmap.recycle();
                }
            }
        });
    }

    // =========================================================================
    // Card Style 1: WASHI_GOSHUIN ("和纸御朱印")
    // =========================================================================

    private static void drawWashiGoshuinCard(
            @NonNull Canvas canvas,
            @NonNull StampAchievement achievement,
            @NonNull AchievementSummary summary
    ) {
        int inkColor = resolveStampInkColor(achievement.palette, false);
        int washColor = resolveStampWashColor(achievement.palette, false);
        int goldColor = Color.parseColor("#C6A15B");
        int charcoal = Color.parseColor("#241C17");
        int warmMuted = Color.parseColor("#716255");

        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setShader(new LinearGradient(
                0f, 0f, SHARE_CARD_WIDTH, SHARE_CARD_HEIGHT,
                Color.parseColor("#FCF8F0"), Color.parseColor("#F4ECDC"), Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0f, 0f, SHARE_CARD_WIDTH, SHARE_CARD_HEIGHT, bgPaint);

        // Subtle organic washi mulberry fibers
        Paint fiberPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fiberPaint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 65; i++) {
            float fx = ((i * 137 + 41) % 860) + 20f;
            float fy = ((i * 223 + 73) % 1140) + 30f;
            float len = 14f + (i % 5) * 7f;
            float dy = ((i % 3) - 1) * 5f;
            fiberPaint.setColor(i % 2 == 0
                    ? withAlpha(goldColor, 42)
                    : withAlpha(Color.parseColor("#BFA98E"), 36));
            fiberPaint.setStrokeWidth(i % 4 == 0 ? 2.2f : 1.3f);
            canvas.drawLine(fx, fy, fx + len, fy + dy, fiberPaint);
        }

        // Outer paper border + double vermilion/gold hairline frame
        RectF outerBorder = new RectF(44f, 44f, SHARE_CARD_WIDTH - 44f, SHARE_CARD_HEIGHT - 44f);
        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(3.2f);
        borderPaint.setColor(withAlpha(goldColor, 185));
        canvas.drawRoundRect(outerBorder, 14f, 14f, borderPaint);

        RectF innerBorder = new RectF(64f, 64f, SHARE_CARD_WIDTH - 64f, SHARE_CARD_HEIGHT - 64f);
        borderPaint.setStrokeWidth(2.0f);
        borderPaint.setColor(withAlpha(inkColor, 130));
        canvas.drawRoundRect(innerBorder, 10f, 10f, borderPaint);
        drawCornerAccents(canvas, innerBorder, withAlpha(inkColor, 185));

        // Top shrine book header
        drawPill(canvas, 96f, 96f, "✦ 御朱印帳 · " + achievement.shape.displayLabel,
                washColor, withAlpha(inkColor, 110), inkColor, 23f, false);
        drawPill(canvas, SHARE_CARD_WIDTH - 96f, 96f, summary.rankTitle,
                Color.parseColor("#F5EBDA"), withAlpha(goldColor, 165),
                Color.parseColor("#7A5520"), 23f, true);

        Paint hairline = new Paint(Paint.ANTI_ALIAS_FLAG);
        hairline.setColor(withAlpha(goldColor, 120));
        hairline.setStrokeWidth(1.5f);
        canvas.drawLine(96f, 174f, SHARE_CARD_WIDTH - 96f, 174f, hairline);

        // Vertical calligraphy accent on the right margin ("巡礼記念")
        Paint vertPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        vertPaint.setColor(withAlpha(charcoal, 115));
        vertPaint.setTextSize(34f);
        vertPaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        vertPaint.setTextAlign(Paint.Align.CENTER);
        String[] vertChars = {"巡", "礼", "記", "念"};
        for (int i = 0; i < vertChars.length; i++) {
            canvas.drawText(vertChars[i], SHARE_CARD_WIDTH - 122f, 270f + i * 52f, vertPaint);
        }
        Paint tinySeal = new Paint(Paint.ANTI_ALIAS_FLAG);
        tinySeal.setStyle(Paint.Style.STROKE);
        tinySeal.setStrokeWidth(2.2f);
        tinySeal.setColor(withAlpha(inkColor, 160));
        canvas.drawRoundRect(new RectF(SHARE_CARD_WIDTH - 138f, 444f, SHARE_CARD_WIDTH - 106f, 476f),
                5f, 5f, tinySeal);
        Paint tinySealText = new Paint(Paint.ANTI_ALIAS_FLAG);
        tinySealText.setColor(withAlpha(inkColor, 185));
        tinySealText.setTextSize(18f);
        tinySealText.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        tinySealText.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("印", SHARE_CARD_WIDTH - 122f, 466f, tinySealText);

        // Centerpiece stamp in its real shape
        float stampCx = SHARE_CARD_WIDTH * 0.5f - 10f;
        float stampCy = 445f;
        drawCenterStamp(canvas, stampCx, stampCy, 198f, achievement, inkColor, washColor, false);

        // Title, subtitle & date
        drawTitleAndSubtitleBlock(
                canvas, SHARE_CARD_WIDTH * 0.5f, 728f, achievement,
                charcoal, warmMuted, washColor, withAlpha(inkColor, 120), inkColor, Typeface.SERIF
        );

        // Warm ivory passport summary panel
        drawProgressSummaryBox(
                canvas, 98f, 938f, SHARE_CARD_WIDTH - 98f, 1044f,
                summary,
                Color.parseColor("#FBF4E7"),
                withAlpha(goldColor, 140),
                charcoal,
                inkColor,
                Color.parseColor("#EAE0CE"),
                inkColor,
                goldColor
        );

        drawCardFooter(canvas, 1098f, charcoal, warmMuted, "巡礼相机 · 晴空手帐", "和纸御朱印 · 圣地记忆");
    }

    // =========================================================================
    // Card Style 2: JR_TICKET ("铁道车票")
    // =========================================================================

    private static void drawJrTicketCard(
            @NonNull Canvas canvas,
            @NonNull StampAchievement achievement,
            @NonNull AchievementSummary summary
    ) {
        int railGreen = Color.parseColor("#1B5E4B");
        int railInk = Color.parseColor("#162822");
        int railMuted = Color.parseColor("#516C62");
        int stampInk = resolveStampInkColor(achievement.palette, false);
        int stampWash = resolveStampWashColor(achievement.palette, false);

        // Outer subtle slate backdrop so the notched ticket silhouette pops
        Paint outerBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        outerBg.setShader(new LinearGradient(
                0f, 0f, SHARE_CARD_WIDTH, SHARE_CARD_HEIGHT,
                Color.parseColor("#DCE7E1"), Color.parseColor("#C9DAD2"), Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0f, 0f, SHARE_CARD_WIDTH, SHARE_CARD_HEIGHT, outerBg);

        // Ticket body path with left & right semicircular notches at y = 835
        float left = 48f;
        float top = 48f;
        float right = SHARE_CARD_WIDTH - 48f;
        float bottom = SHARE_CARD_HEIGHT - 48f;
        float notchY = 836f;
        float notchR = 28f;

        Path ticketPath = new Path();
        ticketPath.moveTo(left + 26f, top);
        ticketPath.lineTo(right - 26f, top);
        ticketPath.quadTo(right, top, right, top + 26f);
        ticketPath.lineTo(right, notchY - notchR);
        ticketPath.arcTo(new RectF(right - notchR, notchY - notchR, right + notchR, notchY + notchR),
                -90f, -180f, false);
        ticketPath.lineTo(right, bottom - 26f);
        ticketPath.quadTo(right, bottom, right - 26f, bottom);
        ticketPath.lineTo(left + 26f, bottom);
        ticketPath.quadTo(left, bottom, left, bottom - 26f);
        ticketPath.lineTo(left, notchY + notchR);
        ticketPath.arcTo(new RectF(left - notchR, notchY - notchR, left + notchR, notchY + notchR),
                90f, -180f, false);
        ticketPath.lineTo(left, top + 26f);
        ticketPath.quadTo(left, top, left + 26f, top);
        ticketPath.close();

        Paint ticketFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        ticketFill.setShader(new LinearGradient(
                0f, top, 0f, bottom,
                Color.parseColor("#F5FAF7"), Color.parseColor("#E9F2EC"), Shader.TileMode.CLAMP
        ));
        canvas.drawPath(ticketPath, ticketFill);

        // Clip inside ticket for diagonal railway security micro-grid & top band
        canvas.save();
        canvas.clipPath(ticketPath);

        Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        gridPaint.setColor(withAlpha(railGreen, 20));
        gridPaint.setStrokeWidth(1.4f);
        for (float offset = -SHARE_CARD_HEIGHT; offset < SHARE_CARD_WIDTH + SHARE_CARD_HEIGHT; offset += 28f) {
            canvas.drawLine(offset, top, offset + SHARE_CARD_HEIGHT * 0.55f, bottom, gridPaint);
            canvas.drawLine(offset, bottom, offset + SHARE_CARD_HEIGHT * 0.55f, top, gridPaint);
        }

        // Top railway header band
        Paint bandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bandPaint.setColor(railGreen);
        canvas.drawRect(left, top, right, top + 114f, bandPaint);

        // Accent stripe right under header band
        Paint stripePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        stripePaint.setColor(stampInk);
        canvas.drawRect(left, top + 114f, right, top + 122f, stripePaint);

        Paint headerTitle = new Paint(Paint.ANTI_ALIAS_FLAG);
        headerTitle.setColor(Color.parseColor("#F6FBF8"));
        headerTitle.setTextSize(30f);
        headerTitle.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        headerTitle.setLetterSpacing(0.08f);
        canvas.drawText("記念乗車券 · PILGRIM RAIL", left + 36f, top + 56f, headerTitle);

        Paint headerSub = new Paint(Paint.ANTI_ALIAS_FLAG);
        headerSub.setColor(Color.parseColor("#BFE3D5"));
        headerSub.setTextSize(20f);
        headerSub.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        int stampOrder = resolveStampOrderNumber(achievement, summary);
        canvas.drawText(
                String.format(Locale.US, "NO. 2026-%02d  ·  %s", stampOrder, achievement.shape.displayLabel),
                left + 36f,
                top + 92f,
                headerSub
        );

        // Right rank badge in header band
        drawPill(canvas, right - 32f, top + 30f, summary.rankTitle,
                withAlpha(Color.WHITE, 36), withAlpha(Color.WHITE, 120),
                Color.WHITE, 22f, true);

        // Route strip under band
        Paint routePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        routePaint.setColor(railMuted);
        routePaint.setTextSize(21f);
        routePaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        canvas.drawText("FROM: 现实坐标", left + 38f, top + 168f, routePaint);
        routePaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText("TO: 圣地巡礼档案", right - 38f, top + 168f, routePaint);
        routePaint.setTextAlign(Paint.Align.CENTER);
        routePaint.setColor(railGreen);
        canvas.drawText("━━━━━━▶", SHARE_CARD_WIDTH * 0.5f, top + 168f, routePaint);

        // Centerpiece station stamp
        drawCenterStamp(canvas, SHARE_CARD_WIDTH * 0.5f, 434f, 186f, achievement, stampInk, stampWash, false);

        // Title & subtitle above perforation
        drawTitleAndSubtitleBlock(
                canvas, SHARE_CARD_WIDTH * 0.5f, 692f, achievement,
                railInk, railMuted, stampWash, withAlpha(stampInk, 120), stampInk, Typeface.DEFAULT
        );

        // Perforated stub divider line
        Paint dashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dashPaint.setColor(withAlpha(railGreen, 130));
        dashPaint.setStrokeWidth(2.6f);
        dashPaint.setPathEffect(new DashPathEffect(new float[] {14f, 10f}, 0f));
        canvas.drawLine(left + notchR + 12f, notchY, right - notchR - 12f, notchY, dashPaint);

        // Lower ticket stub: progress bar + railway station ticks
        drawProgressSummaryBox(
                canvas, left + 38f, 882f, right - 38f, 996f,
                summary,
                Color.parseColor("#FFFFFF"),
                withAlpha(railGreen, 78),
                railInk,
                railGreen,
                Color.parseColor("#DCEAE3"),
                railGreen,
                stampInk
        );

        // Decorative rail ticket barcode bars in stub footer
        Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        barPaint.setColor(withAlpha(railInk, 165));
        float barX = left + 40f;
        int[] widths = {4, 2, 6, 3, 2, 5, 2, 4, 7, 2, 3, 5, 2, 4, 2, 6, 3, 4};
        for (int i = 0; i < widths.length; i++) {
            canvas.drawRect(barX, 1032f, barX + widths[i], 1084f, barPaint);
            barX += widths[i] + 5f;
        }

        Paint stubLabel = new Paint(Paint.ANTI_ALIAS_FLAG);
        stubLabel.setColor(railInk);
        stubLabel.setTextSize(22f);
        stubLabel.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        stubLabel.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText("巡礼相机 · 铁道纪念券", right - 40f, 1054f, stubLabel);

        Paint stubSub = new Paint(Paint.ANTI_ALIAS_FLAG);
        stubSub.setColor(railMuted);
        stubSub.setTextSize(19f);
        stubSub.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
        stubSub.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText("VALID FOR ALL PILGRIM ROUTES", right - 40f, 1084f, stubSub);

        canvas.restore();

        // Crisp ticket outline stroke
        Paint ticketStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        ticketStroke.setStyle(Paint.Style.STROKE);
        ticketStroke.setStrokeWidth(2.6f);
        ticketStroke.setColor(withAlpha(railGreen, 140));
        canvas.drawPath(ticketPath, ticketStroke);
    }

    // =========================================================================
    // Card Style 3: MIDNIGHT_GOLD ("黑金星夜")
    // =========================================================================

    private static void drawMidnightGoldCard(
            @NonNull Canvas canvas,
            @NonNull StampAchievement achievement,
            @NonNull AchievementSummary summary
    ) {
        int gold = Color.parseColor("#E8C57B");
        int goldBright = Color.parseColor("#F7E2AF");
        int ivoryText = Color.parseColor("#FAF6EE");
        int mutedStar = Color.parseColor("#A6B3D6");
        int inkColor = resolveStampInkColor(achievement.palette, true);
        int washColor = resolveStampWashColor(achievement.palette, true);

        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setShader(new LinearGradient(
                0f, 0f, SHARE_CARD_WIDTH, SHARE_CARD_HEIGHT,
                Color.parseColor("#0B1022"), Color.parseColor("#172042"), Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0f, 0f, SHARE_CARD_WIDTH, SHARE_CARD_HEIGHT, bgPaint);

        // Luminous golden halo behind stamp
        Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        haloPaint.setColor(withAlpha(gold, 26));
        canvas.drawCircle(SHARE_CARD_WIDTH * 0.5f, 455f, 305f, haloPaint);
        haloPaint.setColor(withAlpha(inkColor, 30));
        canvas.drawCircle(SHARE_CARD_WIDTH * 0.5f, 455f, 225f, haloPaint);

        // Deterministic starfield dots & 4-point sparkles
        Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < 48; i++) {
            float sx = ((i * 173 + 67) % 820) + 40f;
            float sy = ((i * 251 + 59) % 1080) + 60f;
            float r = (i % 5 == 0) ? 3.2f : ((i % 2 == 0) ? 2.0f : 1.3f);
            starPaint.setColor(withAlpha(i % 3 == 0 ? goldBright : Color.WHITE, 90 + (i % 4) * 35));
            canvas.drawCircle(sx, sy, r, starPaint);
        }
        drawFourPointStar(canvas, 132f, 268f, 16f, withAlpha(gold, 200));
        drawFourPointStar(canvas, 772f, 294f, 14f, withAlpha(goldBright, 190));
        drawFourPointStar(canvas, 152f, 650f, 11f, withAlpha(gold, 155));
        drawFourPointStar(canvas, 750f, 624f, 13f, withAlpha(gold, 165));

        // Double champagne-gold foil frame
        RectF outerGold = new RectF(46f, 46f, SHARE_CARD_WIDTH - 46f, SHARE_CARD_HEIGHT - 46f);
        Paint goldStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        goldStroke.setStyle(Paint.Style.STROKE);
        goldStroke.setStrokeWidth(3.0f);
        goldStroke.setShader(new LinearGradient(
                outerGold.left, outerGold.top, outerGold.right, outerGold.bottom,
                goldBright, Color.parseColor("#B68A41"), Shader.TileMode.CLAMP
        ));
        canvas.drawRoundRect(outerGold, 28f, 28f, goldStroke);

        RectF innerGold = new RectF(66f, 66f, SHARE_CARD_WIDTH - 66f, SHARE_CARD_HEIGHT - 66f);
        Paint innerStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        innerStroke.setStyle(Paint.Style.STROKE);
        innerStroke.setStrokeWidth(1.5f);
        innerStroke.setColor(withAlpha(gold, 130));
        canvas.drawRoundRect(innerGold, 20f, 20f, innerStroke);
        drawCornerAccents(canvas, innerGold, gold);

        // Header pills
        drawPill(canvas, 98f, 98f, "✦ 星夜巡礼 · " + achievement.shape.displayLabel,
                Color.parseColor("#1D2748"), withAlpha(gold, 155), goldBright, 23f, false);
        drawPill(canvas, SHARE_CARD_WIDTH - 98f, 98f, summary.rankTitle,
                withAlpha(gold, 34), withAlpha(gold, 175), goldBright, 23f, true);

        // Centerpiece luminous stamp
        drawCenterStamp(canvas, SHARE_CARD_WIDTH * 0.5f, 452f, 200f, achievement, inkColor, washColor, true);

        // Warm ivory title & champagne-gold pill
        drawTitleAndSubtitleBlock(
                canvas, SHARE_CARD_WIDTH * 0.5f, 732f, achievement,
                ivoryText, mutedStar, Color.parseColor("#1E284A"), withAlpha(gold, 165), goldBright, Typeface.SERIF
        );

        // Deep midnight summary bar
        drawProgressSummaryBox(
                canvas, 98f, 938f, SHARE_CARD_WIDTH - 98f, 1044f,
                summary,
                Color.parseColor("#131B36"),
                withAlpha(gold, 135),
                ivoryText,
                goldBright,
                Color.parseColor("#243056"),
                gold,
                inkColor
        );

        drawCardFooter(canvas, 1098f, goldBright, mutedStar, "巡礼相机 · 黑金星夜", "STARLIGHT PILGRIM ARCHIVE");
    }

    // =========================================================================
    // Card Style 4: SAKURA_GLASS ("晴空手帐")
    // =========================================================================

    private static void drawSakuraGlassCard(
            @NonNull Canvas canvas,
            @NonNull Context context,
            @NonNull StampAchievement achievement,
            @NonNull AchievementSummary summary
    ) {
        AppThemeStyler.Palette theme = AppThemeStyler.resolvePalette(context);
        int inkColor = resolveStampInkColor(achievement.palette, false);
        int washColor = resolveStampWashColor(achievement.palette, false);
        int navy = Color.parseColor("#181D31");
        int muted = Color.parseColor("#56627F");
        int indigo = Color.parseColor("#4758EB");
        int sakura = Color.parseColor("#FF6B9D");

        // Pastel sky-indigo to cherry-blossom background gradient
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setShader(new LinearGradient(
                0f, 0f, SHARE_CARD_WIDTH, SHARE_CARD_HEIGHT,
                new int[] {
                        Color.parseColor("#E6EEFF"),
                        Color.parseColor("#F4F3FF"),
                        Color.parseColor("#FFEBF4")
                },
                new float[] {0f, 0.52f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0f, 0f, SHARE_CARD_WIDTH, SHARE_CARD_HEIGHT, bgPaint);

        // Soft pastel bokeh halos
        Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
        halo.setColor(withAlpha(Color.parseColor("#7C8CFF"), 42));
        canvas.drawCircle(150f, 175f, 220f, halo);
        halo.setColor(withAlpha(sakura, 44));
        canvas.drawCircle(770f, 990f, 250f, halo);
        halo.setColor(withAlpha(Color.WHITE, 130));
        canvas.drawCircle(SHARE_CARD_WIDTH * 0.5f, 456f, 270f, halo);

        // Drifting sakura petals
        drawSakuraPetal(canvas, 118f, 198f, 28f, -24f, withAlpha(sakura, 110));
        drawSakuraPetal(canvas, 782f, 240f, 24f, 38f, withAlpha(sakura, 125));
        drawSakuraPetal(canvas, 146f, 740f, 22f, 52f, withAlpha(sakura, 95));
        drawSakuraPetal(canvas, 774f, 706f, 26f, -42f, withAlpha(sakura, 115));
        drawSakuraPetal(canvas, 718f, 148f, 18f, 16f, withAlpha(indigo, 70));

        // Translucent frosted liquid-glass inner card
        RectF glassRect = new RectF(50f, 50f, SHARE_CARD_WIDTH - 50f, SHARE_CARD_HEIGHT - 50f);
        Paint glassFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        glassFill.setColor(withAlpha(Color.WHITE, 214));
        canvas.drawRoundRect(glassRect, 38f, 38f, glassFill);

        // Subtle glass sheen diagonal band
        canvas.save();
        Path glassClip = new Path();
        glassClip.addRoundRect(glassRect, 38f, 38f, Path.Direction.CW);
        canvas.clipPath(glassClip);
        Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        sheenPaint.setShader(new LinearGradient(
                0f, 0f, SHARE_CARD_WIDTH, 500f,
                withAlpha(Color.WHITE, 115), withAlpha(Color.WHITE, 0), Shader.TileMode.CLAMP
        ));
        canvas.drawRect(glassRect.left, glassRect.top, glassRect.right, 520f, sheenPaint);
        canvas.restore();

        Paint glassBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        glassBorder.setStyle(Paint.Style.STROKE);
        glassBorder.setStrokeWidth(2.6f);
        glassBorder.setColor(Color.parseColor("#DCE3FA"));
        canvas.drawRoundRect(glassRect, 38f, 38f, glassBorder);

        // Sparkles
        drawFourPointStar(canvas, 134f, 336f, 13f, withAlpha(indigo, 130));
        drawFourPointStar(canvas, 766f, 356f, 15f, withAlpha(sakura, 150));

        // Header pills
        drawPill(canvas, 94f, 94f, "✦ 晴空手帐 · " + achievement.shape.displayLabel,
                Color.parseColor("#ECEFFF"), withAlpha(indigo, 75), indigo, 23f, false);
        drawPill(canvas, SHARE_CARD_WIDTH - 94f, 94f, summary.rankTitle,
                Color.parseColor("#FFF0F6"), withAlpha(sakura, 95),
                Color.parseColor("#C81E68"), 23f, true);

        // Centerpiece stamp
        drawCenterStamp(canvas, SHARE_CARD_WIDTH * 0.5f, 452f, 200f, achievement, inkColor, washColor, false);

        // Editorial typography block
        drawTitleAndSubtitleBlock(
                canvas, SHARE_CARD_WIDTH * 0.5f, 732f, achievement,
                navy, muted, washColor, withAlpha(inkColor, 95), inkColor, Typeface.DEFAULT
        );

        // Frosted passport progress box
        drawProgressSummaryBox(
                canvas, 94f, 938f, SHARE_CARD_WIDTH - 94f, 1044f,
                summary,
                Color.parseColor("#F8FAFF"),
                Color.parseColor("#DCE3FA"),
                navy,
                indigo,
                Color.parseColor("#E9EEFB"),
                theme.isDark ? indigo : theme.primary,
                sakura
        );

        drawCardFooter(canvas, 1098f, navy, muted, "巡礼相机 · 晴空手帐", "圣地巡礼 · 御朱印收藏夹");
    }

    // =========================================================================
    // Shared Multi-Shape Stamp & Card Sub-Components
    // =========================================================================

    private static void drawCenterStamp(
            @NonNull Canvas canvas,
            float cx,
            float cy,
            float radius,
            @NonNull StampAchievement achievement,
            int inkColor,
            int washColor,
            boolean dark
    ) {
        StampShape shape = achievement.shape;
        canvas.save();
        canvas.rotate(shape.tiltDegrees, cx, cy);

        Path outerPath = new Path();
        Path innerPath = new Path();
        buildStampOutlinePath(outerPath, shape, cx, cy, radius - 5f);
        if (shape == StampShape.PETAL_SAKURA) {
            innerPath.addCircle(cx, cy, radius * 0.75f, Path.Direction.CW);
        } else {
            buildStampOutlinePath(innerPath, shape, cx, cy, radius * 0.855f);
        }

        // Backdrop wash fill
        Paint washPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        washPaint.setStyle(Paint.Style.FILL);
        washPaint.setColor(withAlpha(washColor, dark ? 215 : 210));
        canvas.drawPath(outerPath, washPaint);

        // Outer solid thick frame
        Paint outerRing = new Paint(Paint.ANTI_ALIAS_FLAG);
        outerRing.setStyle(Paint.Style.STROKE);
        outerRing.setStrokeWidth(9.0f);
        outerRing.setStrokeJoin(Paint.Join.ROUND);
        outerRing.setColor(inkColor);
        canvas.drawPath(outerPath, outerRing);

        // Optional middle dashed accent ring for circular/petal/octagon
        if (shape == StampShape.CIRCULAR_SHRINE) {
            Paint dashedRing = new Paint(Paint.ANTI_ALIAS_FLAG);
            dashedRing.setStyle(Paint.Style.STROKE);
            dashedRing.setStrokeWidth(2.4f);
            dashedRing.setColor(withAlpha(inkColor, 165));
            dashedRing.setPathEffect(new DashPathEffect(new float[] {8f, 6f}, 0f));
            canvas.drawCircle(cx, cy, radius - 19f, dashedRing);
        }

        // Inner frame
        Paint innerRing = new Paint(Paint.ANTI_ALIAS_FLAG);
        innerRing.setStyle(Paint.Style.STROKE);
        innerRing.setStrokeWidth(3.4f);
        innerRing.setStrokeJoin(Paint.Join.ROUND);
        innerRing.setColor(withAlpha(inkColor, 215));
        canvas.drawPath(innerPath, innerRing);

        // Shape-specific ornaments & header text
        Paint topTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        topTextPaint.setColor(inkColor);
        topTextPaint.setLetterSpacing(0.16f);
        topTextPaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        topTextPaint.setTextAlign(Paint.Align.CENTER);

        Paint ornamentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ornamentPaint.setColor(withAlpha(inkColor, 170));
        ornamentPaint.setStrokeWidth(2.4f);
        ornamentPaint.setStyle(Paint.Style.STROKE);

        Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(inkColor);

        switch (shape) {
            case CIRCULAR_SHRINE: {
                float arcR = radius - 56f;
                RectF arcRect = new RectF(cx - arcR, cy - arcR, cx + arcR, cy + arcR);
                Path topArc = new Path();
                topArc.addArc(arcRect, 204f, 132f);
                topTextPaint.setTextSize(25f);
                canvas.drawTextOnPath("巡礼記念", topArc, 0f, 0f, topTextPaint);
                float barHalf = radius * 0.60f;
                canvas.drawLine(cx - barHalf, cy - 64f, cx + barHalf, cy - 64f, ornamentPaint);
                canvas.drawLine(cx - barHalf, cy + 66f, cx + barHalf, cy + 66f, ornamentPaint);
                canvas.drawCircle(cx - radius + 46f, cy, 4.5f, dotPaint);
                canvas.drawCircle(cx + radius - 46f, cy, 4.5f, dotPaint);
                break;
            }
            case SQUARE_HANKO: {
                float h = radius * 0.67f;
                // Carved vertical framing bars & corner ticks
                canvas.drawLine(cx - h * 0.88f, cy - 58f, cx - h * 0.88f, cy + 58f, ornamentPaint);
                canvas.drawLine(cx + h * 0.88f, cy - 58f, cx + h * 0.88f, cy + 58f, ornamentPaint);
                canvas.drawLine(cx - h * 0.72f, cy - 64f, cx + h * 0.72f, cy - 64f, ornamentPaint);
                canvas.drawLine(cx - h * 0.72f, cy + 66f, cx + h * 0.72f, cy + 66f, ornamentPaint);
                topTextPaint.setTextSize(24f);
                canvas.drawText("巡礼記念", cx, cy - 86f, topTextPaint);
                break;
            }
            case OCTAGON_STATION: {
                // Railway top/bottom ticks + left/right diamond pips
                for (int i = -2; i <= 2; i++) {
                    float tx = cx + i * 20f;
                    canvas.drawLine(tx, cy - radius * 0.78f, tx, cy - radius * 0.70f, ornamentPaint);
                    canvas.drawLine(tx, cy + radius * 0.70f, tx, cy + radius * 0.78f, ornamentPaint);
                }
                drawSmallDiamond(canvas, cx - radius * 0.72f, cy, 7f, dotPaint);
                drawSmallDiamond(canvas, cx + radius * 0.72f, cy, 7f, dotPaint);
                canvas.drawLine(cx - radius * 0.56f, cy - 60f, cx + radius * 0.56f, cy - 60f, ornamentPaint);
                canvas.drawLine(cx - radius * 0.56f, cy + 62f, cx + radius * 0.56f, cy + 62f, ornamentPaint);
                topTextPaint.setTextSize(23f);
                canvas.drawText("巡礼記念", cx, cy - 82f, topTextPaint);
                break;
            }
            case PETAL_SAKURA: {
                // 8 petal dots tucked inside each sakura lobe
                float dotR = radius * 0.845f;
                for (int i = 0; i < 8; i++) {
                    double angle = Math.toRadians(i * 45.0);
                    float px = cx + (float) (dotR * Math.cos(angle));
                    float py = cy + (float) (dotR * Math.sin(angle));
                    canvas.drawCircle(px, py, 4.2f, dotPaint);
                }
                topTextPaint.setTextSize(22f);
                canvas.drawText("巡礼記念", cx, cy - 76f, topTextPaint);
                canvas.drawLine(cx - radius * 0.48f, cy - 58f, cx + radius * 0.48f, cy - 58f, ornamentPaint);
                canvas.drawLine(cx - radius * 0.48f, cy + 60f, cx + radius * 0.48f, cy + 60f, ornamentPaint);
                break;
            }
            case DIAMOND_CREST: {
                // Four-point star pips inside N/S/E/W crest tips
                drawFourPointStar(canvas, cx, cy - radius * 0.74f, 8.5f, inkColor);
                drawFourPointStar(canvas, cx, cy + radius * 0.74f, 8.5f, inkColor);
                drawFourPointStar(canvas, cx - radius * 0.74f, cy, 8.5f, inkColor);
                drawFourPointStar(canvas, cx + radius * 0.74f, cy, 8.5f, inkColor);
                topTextPaint.setTextSize(21f);
                canvas.drawText("巡礼記念", cx, cy - 72f, topTextPaint);
                canvas.drawLine(cx - radius * 0.46f, cy - 54f, cx + radius * 0.46f, cy - 54f, ornamentPaint);
                canvas.drawLine(cx - radius * 0.46f, cy + 56f, cx + radius * 0.46f, cy + 56f, ornamentPaint);
                break;
            }
            default:
                break;
        }

        // Bold centered 2-char kanji seal
        Paint sealPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        sealPaint.setColor(inkColor);
        sealPaint.setTextSize(shape == StampShape.PETAL_SAKURA || shape == StampShape.DIAMOND_CREST ? 84f : 94f);
        sealPaint.setLetterSpacing(0.08f);
        sealPaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        sealPaint.setTextAlign(Paint.Align.CENTER);
        float baseline = cy - (sealPaint.descent() + sealPaint.ascent()) * 0.5f;
        canvas.drawText(achievement.kanjiSeal, cx, baseline, sealPaint);

        // Bottom unlock date or status
        String bottomText = achievement.unlocked
                ? (achievement.formattedUnlockDate.isEmpty() ? "巡礼済" : achievement.formattedUnlockDate)
                : "未解锁";
        Paint bottomTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bottomTextPaint.setColor(inkColor);
        bottomTextPaint.setTextSize(shape == StampShape.DIAMOND_CREST ? 21f : 23f);
        bottomTextPaint.setLetterSpacing(0.06f);
        bottomTextPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        bottomTextPaint.setTextAlign(Paint.Align.CENTER);
        float bottomY = shape == StampShape.DIAMOND_CREST ? (cy + 96f) : (cy + 106f);
        canvas.drawText(bottomText, cx, bottomY, bottomTextPaint);

        canvas.restore();
    }

    private static void drawTitleAndSubtitleBlock(
            @NonNull Canvas canvas,
            float centerX,
            float titleBaselineY,
            @NonNull StampAchievement achievement,
            int titleColor,
            int subtitleColor,
            int pillFillColor,
            int pillStrokeColor,
            int pillTextColor,
            @NonNull Typeface titleFamily
    ) {
        Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(titleColor);
        titlePaint.setTextSize(48f);
        titlePaint.setTypeface(Typeface.create(titleFamily, Typeface.BOLD));
        titlePaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(achievement.title, centerX, titleBaselineY, titlePaint);

        TextPaint subPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        subPaint.setColor(subtitleColor);
        subPaint.setTextSize(26f);
        StaticLayout subLayout = StaticLayout.Builder
                .obtain(achievement.subtitle, 0, achievement.subtitle.length(), subPaint, 640)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(5f, 1f)
                .setMaxLines(2)
                .build();
        canvas.save();
        canvas.translate(centerX - 320f, titleBaselineY + 20f);
        subLayout.draw(canvas);
        canvas.restore();

        String dateLabel = achievement.unlocked
                ? (achievement.formattedUnlockDate.isEmpty()
                ? "✦ 御朱印已点亮"
                : "✦ 落印日期 · " + achievement.formattedUnlockDate)
                : ("进度 · " + Math.min(achievement.currentProgress, achievement.targetProgress)
                + " / " + achievement.targetProgress);
        drawCenteredPill(
                canvas, centerX, titleBaselineY + 114f, dateLabel,
                pillFillColor, pillStrokeColor, pillTextColor, 23f
        );
    }

    private static void drawProgressSummaryBox(
            @NonNull Canvas canvas,
            float left,
            float top,
            float right,
            float bottom,
            @NonNull AchievementSummary summary,
            int fillColor,
            int strokeColor,
            int textColor,
            int percentColor,
            int trackColor,
            int fillStartColor,
            int fillEndColor
    ) {
        RectF summaryBox = new RectF(left, top, right, bottom);
        Paint boxFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        boxFill.setColor(fillColor);
        canvas.drawRoundRect(summaryBox, 22f, 22f, boxFill);
        Paint boxStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        boxStroke.setStyle(Paint.Style.STROKE);
        boxStroke.setStrokeWidth(1.6f);
        boxStroke.setColor(strokeColor);
        canvas.drawRoundRect(summaryBox, 22f, 22f, boxStroke);

        Paint leftStatPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        leftStatPaint.setColor(textColor);
        leftStatPaint.setTextSize(24f);
        leftStatPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText(
                "已点亮 " + summary.unlockedCount + " / " + summary.totalCount + " 枚朱印",
                summaryBox.left + 28f,
                summaryBox.top + 42f,
                leftStatPaint
        );

        Paint rightStatPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rightStatPaint.setColor(percentColor);
        rightStatPaint.setTextSize(24f);
        rightStatPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        rightStatPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(
                summary.completionPercent + "%",
                summaryBox.right - 28f,
                summaryBox.top + 42f,
                rightStatPaint
        );

        RectF trackRect = new RectF(
                summaryBox.left + 28f,
                summaryBox.top + 64f,
                summaryBox.right - 28f,
                summaryBox.top + 82f
        );
        Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        trackPaint.setColor(trackColor);
        canvas.drawRoundRect(trackRect, 9f, 9f, trackPaint);

        float ratio = clampUnit((float) summary.unlockedCount / (float) summary.totalCount);
        if (ratio > 0f) {
            float fillRight = trackRect.left + Math.max(18f, trackRect.width() * ratio);
            RectF fillRect = new RectF(
                    trackRect.left, trackRect.top, Math.min(trackRect.right, fillRight), trackRect.bottom
            );
            Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            fillPaint.setShader(new LinearGradient(
                    fillRect.left, fillRect.top, fillRect.right, fillRect.top,
                    fillStartColor, fillEndColor, Shader.TileMode.CLAMP
            ));
            canvas.drawRoundRect(fillRect, 9f, 9f, fillPaint);
        }
    }

    private static void drawCardFooter(
            @NonNull Canvas canvas,
            float baselineY,
            int leftColor,
            int rightColor,
            @NonNull String leftText,
            @NonNull String rightText
    ) {
        Paint footerLeft = new Paint(Paint.ANTI_ALIAS_FLAG);
        footerLeft.setColor(leftColor);
        footerLeft.setTextSize(22f);
        footerLeft.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText(leftText, 100f, baselineY, footerLeft);

        Paint footerRight = new Paint(Paint.ANTI_ALIAS_FLAG);
        footerRight.setColor(rightColor);
        footerRight.setTextSize(20f);
        footerRight.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(rightText, SHARE_CARD_WIDTH - 100f, baselineY, footerRight);
    }

    private static void drawCornerAccents(@NonNull Canvas canvas, @NonNull RectF frame, int color) {
        Paint cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        cornerPaint.setStyle(Paint.Style.STROKE);
        cornerPaint.setStrokeWidth(4.2f);
        cornerPaint.setStrokeCap(Paint.Cap.ROUND);
        cornerPaint.setColor(color);
        float len = 24f;
        float inset = 14f;

        float l = frame.left + inset;
        float t = frame.top + inset;
        float r = frame.right - inset;
        float b = frame.bottom - inset;

        canvas.drawLine(l, t + len, l, t, cornerPaint);
        canvas.drawLine(l, t, l + len, t, cornerPaint);

        canvas.drawLine(r - len, t, r, t, cornerPaint);
        canvas.drawLine(r, t, r, t + len, cornerPaint);

        canvas.drawLine(l, b - len, l, b, cornerPaint);
        canvas.drawLine(l, b, l + len, b, cornerPaint);

        canvas.drawLine(r - len, b, r, b, cornerPaint);
        canvas.drawLine(r, b, r, b - len, cornerPaint);
    }

    private static void drawFourPointStar(@NonNull Canvas canvas, float cx, float cy, float size, int color) {
        Path star = new Path();
        float inner = size * 0.28f;
        star.moveTo(cx, cy - size);
        star.lineTo(cx + inner, cy - inner);
        star.lineTo(cx + size, cy);
        star.lineTo(cx + inner, cy + inner);
        star.lineTo(cx, cy + size);
        star.lineTo(cx - inner, cy + inner);
        star.lineTo(cx - size, cy);
        star.lineTo(cx - inner, cy - inner);
        star.close();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        canvas.drawPath(star, p);
    }

    private static void drawSmallDiamond(@NonNull Canvas canvas, float cx, float cy, float size, @NonNull Paint paint) {
        Path diamond = new Path();
        diamond.moveTo(cx, cy - size);
        diamond.lineTo(cx + size, cy);
        diamond.lineTo(cx, cy + size);
        diamond.lineTo(cx - size, cy);
        diamond.close();
        canvas.drawPath(diamond, paint);
    }

    private static void drawSakuraPetal(
            @NonNull Canvas canvas,
            float cx,
            float cy,
            float size,
            float rotationDeg,
            int color
    ) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(rotationDeg);
        Path petal = new Path();
        petal.moveTo(0f, -size);
        petal.cubicTo(size * 0.72f, -size * 0.55f, size * 0.65f, size * 0.65f, 0f, size);
        petal.cubicTo(-size * 0.65f, size * 0.65f, -size * 0.72f, -size * 0.55f, 0f, -size);
        petal.close();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        canvas.drawPath(petal, p);
        canvas.restore();
    }

    private static int resolveStampOrderNumber(
            @NonNull StampAchievement achievement,
            @NonNull AchievementSummary summary
    ) {
        for (int i = 0; i < summary.achievements.size(); i++) {
            if (summary.achievements.get(i).id.equals(achievement.id)) {
                return i + 1;
            }
        }
        return 1;
    }

    private static void drawPill(
            @NonNull Canvas canvas,
            float anchorX,
            float topY,
            @NonNull String text,
            int fillColor,
            int strokeColor,
            int textColor,
            float textSize,
            boolean alignRight
    ) {
        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(textColor);
        textPaint.setTextSize(textSize);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        float textWidth = textPaint.measureText(text);
        float padX = 24f;
        float height = 50f;
        float width = textWidth + padX * 2f;
        float left = alignRight ? (anchorX - width) : anchorX;
        RectF rect = new RectF(left, topY, left + width, topY + height);

        Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillPaint.setColor(fillColor);
        canvas.drawRoundRect(rect, height * 0.5f, height * 0.5f, fillPaint);

        Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(1.8f);
        strokePaint.setColor(strokeColor);
        canvas.drawRoundRect(rect, height * 0.5f, height * 0.5f, strokePaint);

        float baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) * 0.5f;
        canvas.drawText(text, rect.left + padX, baseline, textPaint);
    }

    private static void drawCenteredPill(
            @NonNull Canvas canvas,
            float centerX,
            float topY,
            @NonNull String text,
            int fillColor,
            int strokeColor,
            int textColor,
            float textSize
    ) {
        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(textColor);
        textPaint.setTextSize(textSize);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        float textWidth = textPaint.measureText(text);
        float padX = 26f;
        float height = 46f;
        float width = textWidth + padX * 2f;
        RectF rect = new RectF(centerX - width * 0.5f, topY, centerX + width * 0.5f, topY + height);

        Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillPaint.setColor(fillColor);
        canvas.drawRoundRect(rect, height * 0.5f, height * 0.5f, fillPaint);

        Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(1.6f);
        strokePaint.setColor(strokeColor);
        canvas.drawRoundRect(rect, height * 0.5f, height * 0.5f, strokePaint);

        float baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) * 0.5f;
        canvas.drawText(text, rect.left + padX, baseline, textPaint);
    }

    @NonNull
    private static StampAchievement buildAchievement(
            @NonNull String id,
            @NonNull String title,
            @NonNull String kanjiSeal,
            @NonNull String subtitle,
            @NonNull StampPalette palette,
            @NonNull StampShape shape,
            @NonNull CardStyle defaultCardStyle,
            int currentProgress,
            int targetProgress,
            long unlockedTimestamp,
            @NonNull TimeZone timeZone
    ) {
        int safeProgress = Math.max(0, currentProgress);
        int safeTarget = Math.max(1, targetProgress);
        boolean unlocked = safeProgress >= safeTarget;
        long effectiveTs = unlocked && unlockedTimestamp > 0L ? unlockedTimestamp : 0L;
        String formattedDate = (unlocked && effectiveTs > 0L)
                ? formatDate(effectiveTs, timeZone)
                : "";
        float fraction = clampUnit((float) safeProgress / (float) safeTarget);
        return new StampAchievement(
                id,
                title,
                kanjiSeal,
                subtitle,
                palette,
                shape,
                defaultCardStyle,
                safeProgress,
                safeTarget,
                unlocked,
                effectiveTs,
                formattedDate,
                fraction
        );
    }

    @NonNull
    private static List<PilgrimRecord> collectChronologicalRecords(@Nullable List<PilgrimRecord> records) {
        if (records == null || records.isEmpty()) {
            return Collections.emptyList();
        }
        List<IndexedRecord> indexed = new ArrayList<>(records.size());
        for (int i = 0; i < records.size(); i++) {
            PilgrimRecord record = records.get(i);
            if (record != null) {
                indexed.add(new IndexedRecord(record, i));
            }
        }
        if (indexed.isEmpty()) {
            return Collections.emptyList();
        }
        Collections.sort(indexed, (left, right) -> {
            long lt = left.record.timestamp;
            long rt = right.record.timestamp;
            boolean leftValid = lt > 0L;
            boolean rightValid = rt > 0L;
            if (leftValid && rightValid) {
                int cmp = Long.compare(lt, rt);
                if (cmp != 0) {
                    return cmp;
                }
                return Integer.compare(left.originalIndex, right.originalIndex);
            }
            if (leftValid) {
                return -1;
            }
            if (rightValid) {
                return 1;
            }
            return Integer.compare(left.originalIndex, right.originalIndex);
        });
        List<PilgrimRecord> ordered = new ArrayList<>(indexed.size());
        for (IndexedRecord item : indexed) {
            ordered.add(item.record);
        }
        return ordered;
    }

    private static boolean isNightHour(int hourOfDay) {
        return hourOfDay >= 19 || hourOfDay <= 4;
    }

    private static boolean isGoldenTime(int hourOfDay, int minuteOfHour) {
        int minutesOfDay = hourOfDay * 60 + minuteOfHour;
        boolean morningGolden = minutesOfDay >= (5 * 60 + 30) && minutesOfDay <= (8 * 60);
        boolean eveningGolden = minutesOfDay >= (16 * 60) && minutesOfDay <= (19 * 60);
        return morningGolden || eveningGolden;
    }

    @NonNull
    private static String formatDate(long timestamp, @NonNull TimeZone timeZone) {
        if (timestamp <= 0L) {
            return "";
        }
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy.MM.dd", Locale.US);
        sdf.setTimeZone(timeZone);
        return sdf.format(new Date(timestamp));
    }

    private static float clampUnit(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return 0f;
        }
        return Math.max(0f, Math.min(1f, value));
    }

    @NonNull
    private static String safeTrim(@Nullable String value) {
        return value == null ? "" : value.trim();
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static final class IndexedRecord {
        final PilgrimRecord record;
        final int originalIndex;

        IndexedRecord(@NonNull PilgrimRecord record, int originalIndex) {
            this.record = record;
            this.originalIndex = originalIndex;
        }
    }
}
