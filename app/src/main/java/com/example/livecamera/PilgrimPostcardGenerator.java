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
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Pilgrim Postcard 2.0 multi-template generator supporting 4 distinct visual styles,
 * 5-theme palette adaptation, live 540x720 preview rendering, PNG export, and gallery saving.
 */
public final class PilgrimPostcardGenerator {

    public static final int FULL_WIDTH = 1080;
    public static final int FULL_HEIGHT = 1440;
    public static final int PREVIEW_WIDTH = 540;
    public static final int PREVIEW_HEIGHT = 720;

    static final String FALLBACK_DATE_LABEL = "手帐纪念日";

    private static final String[] OVERSEAS_ANIME_KEYWORDS = {
            "日本", "东京", "京都", "大阪", "镰仓", "神奈川", "北海道", "秋叶原", "江之岛", "新宿", "涩谷"
    };

    private static final String[] DOMESTIC_LOCATION_KEYWORDS = {
            "中国", "浙江", "杭州", "西湖", "北京", "上海", "苏州", "成都", "西安",
            "南京", "广州", "深圳", "重庆", "武汉", "厦门", "青岛", "大理", "丽江",
            "桂林", "黄山", "故宫", "长城", "西藏", "拉萨", "新疆", "三亚", "长沙",
            "天津", "哈尔滨", "张家界", "九寨沟", "敦煌", "泰山", "峨眉山", "乌镇",
            "鼓浪屿", "外滩", "颐和园", "天坛", "兵马俑", "洪崖洞", "省", "市"
    };

    private static final String[] DOMESTIC_DESC_KEYWORDS = {
            "国内", "景点", "导览", "景区", "古镇", "博物院", "博物馆"
    };

    private static final String[] ANIME_DESC_KEYWORDS = {
            "动漫", "动画", "番剧", "圣地", "巡礼", "分镜", "剧集", "原作", "二次元", "角色", "anime"
    };

    public enum PostcardTemplate {
        SKY_POLAROID("sky_polaroid", "晴空拍立得", "晴空渐变 · 拍立得票根"),
        FILM_TICKET("film_ticket", "胶片票根", "电影齿孔 · 帧号日期印"),
        JAPAN_STAMP("japan_stamp", "日系集章车票", "车站切符 · 巡礼済朱印"),
        STARLIGHT_DARK("starlight_dark", "星夜黑金", "深靛星夜 · 鎏金樱粉点缀");

        public final String key;
        public final String displayName;
        public final String subtitle;

        PostcardTemplate(@NonNull String key, @NonNull String displayName, @NonNull String subtitle) {
            this.key = key;
            this.displayName = displayName;
            this.subtitle = subtitle;
        }

        @NonNull
        public static PostcardTemplate fromKey(@Nullable String rawKey) {
            if (rawKey == null || rawKey.trim().isEmpty()) {
                return SKY_POLAROID;
            }
            String normalized = rawKey.trim().toLowerCase(Locale.ROOT);
            for (PostcardTemplate item : values()) {
                if (item.key.equals(normalized) || item.name().toLowerCase(Locale.ROOT).equals(normalized)) {
                    return item;
                }
            }
            return SKY_POLAROID;
        }
    }

    public enum RecordMode {
        ANIME_PILGRIMAGE(
                "✦ 巡礼纪念卡",
                "巡礼済",
                "✦ 圣地巡礼认证 ✦",
                "巡礼相机 · 圣地记忆留档",
                "圣地巡礼记录",
                "现实取景坐标",
                "在现实世界的坐标里，邂逅与故事重合的瞬间。",
                "✦ 巡礼记忆画幅 ✦"
        ),
        SPOT_CHECKIN(
                "✦ 圣地打卡",
                "打卡済",
                "✦ 圣地打卡认证 ✦",
                "巡礼相机 · 实景打卡档案",
                "圣地打卡记录",
                "现场打卡坐标",
                "定格镜头与现实交汇的这一刻，留下专属打卡印记。",
                "✦ 实景打卡画幅 ✦"
        ),
        DOMESTIC_TRAVEL(
                "✦ 旅行纪念卡",
                "旅途済",
                "✦ 旅途风景留念 ✦",
                "巡礼相机 · 旅途风景手帐",
                "旅途风景记录",
                "旅途取景地",
                "沿着沿途风景，记下这一程的晴空与微风。",
                "✦ 旅途风景画幅 ✦"
        );

        public final String badgeText;
        public final String stampKanji;
        public final String stampBanner;
        public final String footerText;
        public final String defaultTitle;
        public final String defaultLocation;
        public final String defaultDescription;
        public final String photoPlaceholder;

        RecordMode(
                @NonNull String badgeText,
                @NonNull String stampKanji,
                @NonNull String stampBanner,
                @NonNull String footerText,
                @NonNull String defaultTitle,
                @NonNull String defaultLocation,
                @NonNull String defaultDescription,
                @NonNull String photoPlaceholder
        ) {
            this.badgeText = badgeText;
            this.stampKanji = stampKanji;
            this.stampBanner = stampBanner;
            this.footerText = footerText;
            this.defaultTitle = defaultTitle;
            this.defaultLocation = defaultLocation;
            this.defaultDescription = defaultDescription;
            this.photoPlaceholder = photoPlaceholder;
        }
    }

    public static final class PostcardOptions {
        @NonNull
        public final PostcardTemplate template;
        @NonNull
        public final String themeKey;
        @Nullable
        public final AppThemeStyler.Palette palette;
        public final boolean showLocation;
        public final boolean showCommentary;
        public final boolean showDate;
        public final boolean showColorPalette;

        public PostcardOptions(
                @Nullable PostcardTemplate template,
                @Nullable String themeKey,
                @Nullable AppThemeStyler.Palette palette,
                boolean showLocation,
                boolean showCommentary,
                boolean showDate
        ) {
            this(template, themeKey, palette, showLocation, showCommentary, showDate, true);
        }

        public PostcardOptions(
                @Nullable PostcardTemplate template,
                @Nullable String themeKey,
                @Nullable AppThemeStyler.Palette palette,
                boolean showLocation,
                boolean showCommentary,
                boolean showDate,
                boolean showColorPalette
        ) {
            this.template = template == null ? PostcardTemplate.SKY_POLAROID : template;
            this.palette = palette;
            String resolvedKey = themeKey;
            if ((resolvedKey == null || resolvedKey.trim().isEmpty()) && palette != null) {
                resolvedKey = palette.key;
            }
            this.themeKey = normalizeThemeKey(resolvedKey);
            this.showLocation = showLocation;
            this.showCommentary = showCommentary;
            this.showDate = showDate;
            this.showColorPalette = showColorPalette;
        }

        @NonNull
        public static PostcardOptions defaults() {
            return new PostcardOptions(
                    PostcardTemplate.SKY_POLAROID,
                    AppThemeStyler.THEME_DEFAULT,
                    null,
                    true,
                    true,
                    true,
                    true
            );
        }

        @NonNull
        public static PostcardOptions defaults(@NonNull Context context) {
            AppThemeStyler.Palette activePalette = AppThemeStyler.resolvePalette(context);
            return new PostcardOptions(
                    PostcardTemplate.SKY_POLAROID,
                    activePalette.key,
                    activePalette,
                    true,
                    true,
                    true,
                    true
            );
        }

        @NonNull
        public PostcardOptions withTemplate(@NonNull PostcardTemplate newTemplate) {
            return new PostcardOptions(newTemplate, themeKey, palette, showLocation, showCommentary, showDate, showColorPalette);
        }

        @NonNull
        public PostcardOptions withThemeKey(@Nullable String newThemeKey) {
            return new PostcardOptions(template, newThemeKey, null, showLocation, showCommentary, showDate, showColorPalette);
        }

        @NonNull
        public PostcardOptions withPalette(@Nullable AppThemeStyler.Palette newPalette) {
            return new PostcardOptions(
                    template,
                    newPalette != null ? newPalette.key : themeKey,
                    newPalette,
                    showLocation,
                    showCommentary,
                    showDate,
                    showColorPalette
            );
        }

        @NonNull
        public PostcardOptions withShowLocation(boolean value) {
            return new PostcardOptions(template, themeKey, palette, value, showCommentary, showDate, showColorPalette);
        }

        @NonNull
        public PostcardOptions withShowCommentary(boolean value) {
            return new PostcardOptions(template, themeKey, palette, showLocation, value, showDate, showColorPalette);
        }

        @NonNull
        public PostcardOptions withShowDate(boolean value) {
            return new PostcardOptions(template, themeKey, palette, showLocation, showCommentary, value, showColorPalette);
        }

        @NonNull
        public PostcardOptions withShowColorPalette(boolean value) {
            return new PostcardOptions(template, themeKey, palette, showLocation, showCommentary, showDate, value);
        }
    }

    /**
     * Pure-Java resolved textual payload for deterministic rendering and unit testing.
     */
    public static final class ResolvedCardContent {
        @NonNull public final RecordMode mode;
        @NonNull public final String badgeText;
        @NonNull public final String title;
        @NonNull public final String location;
        @NonNull public final String description;
        @NonNull public final String dateTimeText;
        @NonNull public final String shortDateText;
        @NonNull public final String frameNumber;
        @NonNull public final String ticketSerial;
        @NonNull public final String stampKanji;
        @NonNull public final String stampBanner;
        @NonNull public final String footerText;
        @NonNull public final String photoPlaceholder;

        ResolvedCardContent(
                @NonNull RecordMode mode,
                @NonNull String badgeText,
                @NonNull String title,
                @NonNull String location,
                @NonNull String description,
                @NonNull String dateTimeText,
                @NonNull String shortDateText,
                @NonNull String frameNumber,
                @NonNull String ticketSerial,
                @NonNull String stampKanji,
                @NonNull String stampBanner,
                @NonNull String footerText,
                @NonNull String photoPlaceholder
        ) {
            this.mode = mode;
            this.badgeText = badgeText;
            this.title = title;
            this.location = location;
            this.description = description;
            this.dateTimeText = dateTimeText;
            this.shortDateText = shortDateText;
            this.frameNumber = frameNumber;
            this.ticketSerial = ticketSerial;
            this.stampKanji = stampKanji;
            this.stampBanner = stampBanner;
            this.footerText = footerText;
            this.photoPlaceholder = photoPlaceholder;
        }
    }

    private static final class CardVisualScheme {
        final int skyStart;
        final int skyMid;
        final int skyEnd;
        final int cardBg;
        final int cardElevated;
        final int cardStroke;
        final int primary;
        final int primarySolid;
        final int primarySolidFg;
        final int secondary;
        final int softAccentBg;
        final int textPrimary;
        final int textBody;
        final int textMuted;
        final int filmFrameBg;
        final int filmStubBg;
        final int filmSprocket;
        final int filmAccent;
        final int ticketBackdrop;
        final int ticketPaper;
        final int ticketRule;
        final int ticketStamp;
        final int starGold;
        final int starSecondary;
        final boolean isDark;

        CardVisualScheme(
                int skyStart,
                int skyMid,
                int skyEnd,
                int cardBg,
                int cardElevated,
                int cardStroke,
                int primary,
                int primarySolid,
                int primarySolidFg,
                int secondary,
                int softAccentBg,
                int textPrimary,
                int textBody,
                int textMuted,
                int filmFrameBg,
                int filmStubBg,
                int filmSprocket,
                int filmAccent,
                int ticketBackdrop,
                int ticketPaper,
                int ticketRule,
                int ticketStamp,
                int starGold,
                int starSecondary,
                boolean isDark
        ) {
            this.skyStart = skyStart;
            this.skyMid = skyMid;
            this.skyEnd = skyEnd;
            this.cardBg = cardBg;
            this.cardElevated = cardElevated;
            this.cardStroke = cardStroke;
            this.primary = primary;
            this.primarySolid = primarySolid;
            this.primarySolidFg = primarySolidFg;
            this.secondary = secondary;
            this.softAccentBg = softAccentBg;
            this.textPrimary = textPrimary;
            this.textBody = textBody;
            this.textMuted = textMuted;
            this.filmFrameBg = filmFrameBg;
            this.filmStubBg = filmStubBg;
            this.filmSprocket = filmSprocket;
            this.filmAccent = filmAccent;
            this.ticketBackdrop = ticketBackdrop;
            this.ticketPaper = ticketPaper;
            this.ticketRule = ticketRule;
            this.ticketStamp = ticketStamp;
            this.starGold = starGold;
            this.starSecondary = starSecondary;
            this.isDark = isDark;
        }
    }

    private PilgrimPostcardGenerator() {
    }

    /**
     * Backward-compatible entry point: renders SKY_POLAROID with current app theme at 1080x1440.
     */
    @NonNull
    public static File generatePostcardPng(@NonNull Context context, @NonNull PilgrimRecord record) throws Exception {
        return generatePostcardPng(context, record, PostcardOptions.defaults(context));
    }

    @NonNull
    public static File generatePostcardPng(
            @NonNull Context context,
            @NonNull PilgrimRecord record,
            @Nullable PostcardOptions options
    ) throws Exception {
        PostcardOptions safeOptions = options == null ? PostcardOptions.defaults(context) : options;
        Bitmap out = renderPostcardBitmap(context, record, safeOptions);
        File exportDir = new File(context.getCacheDir(), "exports");
        if (!exportDir.exists() && !exportDir.mkdirs()) {
            out.recycle();
            throw new IllegalStateException("Unable to create export directory");
        }
        String fileName = "pilgrim_card_" + safeOptions.template.key + "_" + System.currentTimeMillis() + ".png";
        File file = new File(exportDir, fileName);
        try (FileOutputStream fos = new FileOutputStream(file)) {
            out.compress(Bitmap.CompressFormat.PNG, 96, fos);
        } finally {
            out.recycle();
        }
        return file;
    }

    /**
     * Saves a rendered 1080x1440 postcard PNG into the user's system gallery ({@code Pictures/巡礼相机}) via MediaStore.
     */
    @NonNull
    public static Uri savePostcardToGallery(
            @NonNull Context context,
            @NonNull PilgrimRecord record,
            @Nullable PostcardOptions options
    ) throws Exception {
        PostcardOptions safeOptions = options == null ? PostcardOptions.defaults(context) : options;
        Bitmap out = renderPostcardBitmap(context, record, safeOptions);
        try {
            return MediaStoreSaveHelper.saveBitmapToSystemAlbum(
                    context,
                    out,
                    "pilgrim_postcard_" + safeOptions.template.key
            );
        } finally {
            out.recycle();
        }
    }

    /**
     * Renders a full 1080x1440 postcard bitmap.
     */
    @NonNull
    public static Bitmap renderPostcardBitmap(
            @NonNull Context context,
            @NonNull PilgrimRecord record,
            @Nullable PostcardOptions options
    ) {
        PostcardOptions safeOptions = options == null ? PostcardOptions.defaults(context) : options;
        Bitmap photo = loadRecordBitmap(context, record.localImageUri, FULL_WIDTH);
        try {
            return renderBitmapAtSize(context, record, safeOptions, FULL_WIDTH, FULL_HEIGHT, photo);
        } finally {
            if (photo != null) {
                photo.recycle();
            }
        }
    }

    /**
     * Renders a lightweight 540x720 preview bitmap for instant UI previews without lag.
     */
    @NonNull
    public static Bitmap renderPostcardPreviewBitmap(
            @NonNull Context context,
            @NonNull PilgrimRecord record,
            @Nullable PostcardOptions options
    ) {
        PostcardOptions safeOptions = options == null ? PostcardOptions.defaults(context) : options;
        Bitmap photo = loadRecordBitmap(context, record.localImageUri, PREVIEW_HEIGHT);
        try {
            return renderBitmapAtSize(context, record, safeOptions, PREVIEW_WIDTH, PREVIEW_HEIGHT, photo);
        } finally {
            if (photo != null) {
                photo.recycle();
            }
        }
    }

    /**
     * Renders a lightweight 540x720 preview bitmap reusing an already decoded photo bitmap.
     * Caller retains ownership of {@code reusablePhoto}.
     */
    @NonNull
    public static Bitmap renderPostcardPreviewBitmap(
            @NonNull Context context,
            @NonNull PilgrimRecord record,
            @Nullable PostcardOptions options,
            @Nullable Bitmap reusablePhoto
    ) {
        PostcardOptions safeOptions = options == null ? PostcardOptions.defaults(context) : options;
        return renderBitmapAtSize(context, record, safeOptions, PREVIEW_WIDTH, PREVIEW_HEIGHT, reusablePhoto);
    }

    /**
     * Decodes a preview-sized photo bitmap once so interactive sheet switches remain instant.
     */
    @Nullable
    public static Bitmap loadPreviewPhoto(@NonNull Context context, @Nullable PilgrimRecord record) {
        if (record == null) {
            return null;
        }
        return loadRecordBitmap(context, record.localImageUri, PREVIEW_HEIGHT);
    }

    @NonNull
    public static String normalizeThemeKey(@Nullable String rawKey) {
        if (rawKey == null || rawKey.trim().isEmpty()) {
            return AppThemeStyler.THEME_DEFAULT;
        }
        String lowered = rawKey.trim().toLowerCase(Locale.ROOT);
        if (AppThemeStyler.THEME_SYSTEM.equals(lowered)
                || AppThemeStyler.THEME_MINT.equals(lowered)
                || AppThemeStyler.THEME_WARM.equals(lowered)
                || AppThemeStyler.THEME_DARK.equals(lowered)) {
            return lowered;
        }
        return AppThemeStyler.THEME_DEFAULT;
    }

    @NonNull
    public static RecordMode resolveRecordMode(@Nullable PilgrimRecord record) {
        if (record == null) {
            return RecordMode.ANIME_PILGRIMAGE;
        }
        if (isDomesticRecord(record)) {
            return RecordMode.DOMESTIC_TRAVEL;
        }
        boolean hasRefImage = !isBlank(record.referenceImageUrl);
        String anime = safeText(record.animeName, "");
        String location = safeText(record.locationName, "");
        String desc = safeText(record.description, "");
        String combinedLower = (anime + " " + location + " " + desc).toLowerCase(Locale.ROOT);
        if (hasRefImage || containsAnyKeyword(combinedLower, ANIME_DESC_KEYWORDS)) {
            return RecordMode.ANIME_PILGRIMAGE;
        }
        if (!anime.isEmpty() && !anime.equals(location)) {
            return RecordMode.ANIME_PILGRIMAGE;
        }
        if (!location.isEmpty()) {
            return RecordMode.SPOT_CHECKIN;
        }
        return RecordMode.ANIME_PILGRIMAGE;
    }

    @NonNull
    public static ResolvedCardContent resolveContent(
            @Nullable PilgrimRecord record,
            @Nullable PostcardOptions options
    ) {
        PostcardOptions safeOptions = options == null ? PostcardOptions.defaults() : options;
        RecordMode mode = resolveRecordMode(record);
        String rawAnime = record == null ? null : record.animeName;
        String rawLocation = record == null ? null : record.locationName;
        String rawDescription = record == null ? null : record.description;
        long timestamp = record == null ? 0L : record.timestamp;
        long recordId = record == null ? 0L : record.id;

        String title = safeText(rawAnime, safeText(rawLocation, mode.defaultTitle));
        String location = safeOptions.showLocation ? safeText(rawLocation, mode.defaultLocation) : "";
        String description = safeOptions.showCommentary ? safeText(rawDescription, mode.defaultDescription) : "";
        String dateTimeText = safeOptions.showDate ? formatDateTime(timestamp) : "";
        String shortDateText = safeOptions.showDate ? formatShortDate(timestamp) : "";
        String frameNumber = formatFrameNumber(recordId, timestamp);
        String ticketSerial = formatTicketSerial(recordId, timestamp);

        return new ResolvedCardContent(
                mode,
                mode.badgeText,
                title,
                location,
                description,
                dateTimeText,
                shortDateText,
                frameNumber,
                ticketSerial,
                mode.stampKanji,
                mode.stampBanner,
                mode.footerText,
                mode.photoPlaceholder
        );
    }

    @NonNull
    public static String formatDateTime(long timestamp) {
        if (timestamp <= 0L) {
            return FALLBACK_DATE_LABEL;
        }
        return new SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.CHINA).format(new Date(timestamp));
    }

    @NonNull
    public static String formatShortDate(long timestamp) {
        if (timestamp <= 0L) {
            return FALLBACK_DATE_LABEL;
        }
        return new SimpleDateFormat("yyyy.MM.dd", Locale.CHINA).format(new Date(timestamp));
    }

    @NonNull
    static String formatFrameNumber(long recordId, long timestamp) {
        long seed = recordId > 0L ? recordId : (timestamp > 0L ? Math.abs(timestamp / 1000L) : 1L);
        long num = (seed % 99L) + 1L;
        return String.format(Locale.US, "FRAME %02dA", num);
    }

    @NonNull
    static String formatTicketSerial(long recordId, long timestamp) {
        long seed = recordId > 0L ? recordId : (timestamp > 0L ? Math.abs(timestamp / 60000L) : 2026L);
        long num = Math.abs(seed % 9000L) + 1000L;
        return String.format(Locale.US, "NO.%04d", num);
    }

    private static Bitmap renderBitmapAtSize(
            @NonNull Context context,
            @NonNull PilgrimRecord record,
            @NonNull PostcardOptions options,
            int targetWidth,
            int targetHeight,
            @Nullable Bitmap photo
    ) {
        AppThemeStyler.Palette palette = options.palette != null
                ? options.palette
                : AppThemeStyler.paletteForKey(context, options.themeKey);
        CardVisualScheme scheme = buildScheme(palette);
        ResolvedCardContent content = resolveContent(record, options);

        Bitmap out = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        float scaleX = targetWidth / (float) FULL_WIDTH;
        float scaleY = targetHeight / (float) FULL_HEIGHT;
        canvas.save();
        canvas.scale(scaleX, scaleY);

        switch (options.template) {
            case FILM_TICKET:
                drawFilmTicketTemplate(canvas, scheme, content, options, photo);
                break;
            case JAPAN_STAMP:
                drawJapanStampTemplate(canvas, scheme, content, options, photo);
                break;
            case STARLIGHT_DARK:
                drawStarlightDarkTemplate(canvas, scheme, content, options, photo);
                break;
            case SKY_POLAROID:
            default:
                drawSkyPolaroidTemplate(canvas, scheme, content, options, photo);
                break;
        }

        canvas.restore();
        return out;
    }

    // -------------------------------------------------------------------------
    // Template 1: SKY_POLAROID（晴空拍立得）
    // -------------------------------------------------------------------------
    private static void drawSkyPolaroidTemplate(
            @NonNull Canvas canvas,
            @NonNull CardVisualScheme scheme,
            @NonNull ResolvedCardContent content,
            @NonNull PostcardOptions options,
            @Nullable Bitmap photo
    ) {
        // 1. Luminous sky backdrop
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setShader(new LinearGradient(
                0f, 0f, FULL_WIDTH, FULL_HEIGHT,
                new int[] {scheme.skyStart, scheme.skyMid, scheme.skyEnd},
                new float[] {0f, 0.52f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0f, 0f, FULL_WIDTH, FULL_HEIGHT, bgPaint);

        // Soft orbital arc & 4-point sparkles
        Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(3f);
        arcPaint.setColor(withAlpha(scheme.primary, scheme.isDark ? 64 : 44));
        canvas.drawOval(new RectF(-140f, -120f, 640f, 520f), arcPaint);

        Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        starPaint.setColor(withAlpha(scheme.primary, scheme.isDark ? 170 : 135));
        drawFourPointStar(canvas, 108f, 84f, 22f, starPaint);
        starPaint.setColor(withAlpha(scheme.secondary, scheme.isDark ? 180 : 145));
        drawFourPointStar(canvas, 982f, 1344f, 26f, starPaint);
        starPaint.setColor(withAlpha(scheme.primary, scheme.isDark ? 120 : 95));
        drawFourPointStar(canvas, 962f, 106f, 16f, starPaint);

        // 2. Main Polaroid ticket card
        RectF cardRect = new RectF(64f, 68f, FULL_WIDTH - 64f, FULL_HEIGHT - 84f);
        Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardPaint.setColor(scheme.cardBg);
        cardPaint.setShadowLayer(
                32f, 0f, 14f,
                scheme.isDark ? Color.parseColor("#66050814") : Color.parseColor("#2431437A")
        );
        canvas.drawRoundRect(cardRect, 48f, 48f, cardPaint);

        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(3f);
        borderPaint.setColor(scheme.cardStroke);
        canvas.drawRoundRect(cardRect, 48f, 48f, borderPaint);

        // 3. Top pill badge + optional date
        Paint badgeText = createBoldPaint(scheme.primarySolidFg, 25f);
        float badgeTextWidth = badgeText.measureText(content.badgeText);
        RectF badgeRect = new RectF(108f, 110f, 108f + badgeTextWidth + 56f, 164f);
        Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (scheme.isDark) {
            badgePaint.setColor(scheme.primarySolid);
        } else {
            badgePaint.setShader(new LinearGradient(
                    badgeRect.left, badgeRect.top, badgeRect.right, badgeRect.bottom,
                    scheme.primarySolid, darkenColor(scheme.secondary, 0.88f),
                    Shader.TileMode.CLAMP
            ));
        }
        canvas.drawRoundRect(badgeRect, 27f, 27f, badgePaint);
        canvas.drawText(content.badgeText, badgeRect.left + 28f, badgeRect.centerY() + 9f, badgeText);

        if (options.showDate && !content.dateTimeText.isEmpty()) {
            Paint datePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            datePaint.setColor(scheme.textMuted);
            datePaint.setTextSize(25f);
            datePaint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(content.dateTimeText, FULL_WIDTH - 108f, badgeRect.centerY() + 9f, datePaint);
        }

        // 4. Rounded photo window
        RectF photoRect = new RectF(108f, 196f, FULL_WIDTH - 108f, 804f);
        drawPhotoFrame(canvas, photoRect, 34f, photo, content.photoPlaceholder, scheme.cardStroke, scheme.isDark, options.showColorPalette);

        // 5. Dashed ticket divider + punch notches
        float dividerY = 850f;
        Paint dashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dashPaint.setStyle(Paint.Style.STROKE);
        dashPaint.setStrokeWidth(3f);
        dashPaint.setColor(scheme.cardStroke);
        dashPaint.setPathEffect(new DashPathEffect(new float[] {14f, 12f}, 0f));
        canvas.drawLine(108f, dividerY, FULL_WIDTH - 108f, dividerY, dashPaint);

        Paint notchPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        notchPaint.setColor(scheme.skyMid);
        canvas.drawCircle(cardRect.left, dividerY, 20f, notchPaint);
        canvas.drawCircle(cardRect.right, dividerY, 20f, notchPaint);

        // 6. Title, optional Location pill, optional Commentary
        float cursorY = 886f;
        TextPaint titlePaint = createTextPaint(scheme.textPrimary, 46f, true);
        StaticLayout titleLayout = buildStaticLayout(content.title, titlePaint, FULL_WIDTH - 220, 2, 6f);
        drawLayout(canvas, titleLayout, 108f, cursorY);
        cursorY += titleLayout.getHeight() + 24f;

        if (options.showLocation && !content.location.isEmpty()) {
            TextPaint locTextPaint = createTextPaint(scheme.primary, 29f, true);
            String locLine = "📍 " + content.location;
            CharSequence ellipsizedLoc = TextUtils.ellipsize(locLine, locTextPaint, FULL_WIDTH - 252f, TextUtils.TruncateAt.END);
            float pillW = Math.min(FULL_WIDTH - 216f, locTextPaint.measureText(ellipsizedLoc, 0, ellipsizedLoc.length()) + 40f);
            RectF locPill = new RectF(108f, cursorY, 108f + pillW, cursorY + 52f);
            Paint pillBg = new Paint(Paint.ANTI_ALIAS_FLAG);
            pillBg.setColor(scheme.softAccentBg);
            canvas.drawRoundRect(locPill, 26f, 26f, pillBg);
            canvas.drawText(ellipsizedLoc, 0, ellipsizedLoc.length(), locPill.left + 20f, locPill.centerY() + 10f, locTextPaint);
            cursorY += 74f;
        }

        if (options.showCommentary && !content.description.isEmpty()) {
            TextPaint descPaint = createTextPaint(scheme.textBody, 27f, false);
            int maxLines = options.showLocation ? 3 : 5;
            StaticLayout descLayout = buildStaticLayout(content.description, descPaint, FULL_WIDTH - 220, maxLines, 11f);
            drawLayout(canvas, descLayout, 108f, cursorY);
        }

        // 7. Tilted pilgrimage stamp (bottom-right)
        canvas.save();
        canvas.rotate(-9f, FULL_WIDTH - 256f, FULL_HEIGHT - 182f);
        RectF stampRect = new RectF(FULL_WIDTH - 418f, FULL_HEIGHT - 224f, FULL_WIDTH - 108f, FULL_HEIGHT - 142f);
        Paint stampFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        stampFill.setColor(scheme.isDark ? withAlpha(scheme.secondary, 36) : withAlpha(scheme.secondary, 26));
        canvas.drawRoundRect(stampRect, 20f, 20f, stampFill);

        Paint stampStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stampStroke.setStyle(Paint.Style.STROKE);
        stampStroke.setStrokeWidth(3.5f);
        stampStroke.setColor(scheme.secondary);
        canvas.drawRoundRect(stampRect, 20f, 20f, stampStroke);

        Paint stampText = createBoldPaint(scheme.isDark ? scheme.secondary : darkenColor(scheme.secondary, 0.80f), 25f);
        stampText.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(content.stampBanner, stampRect.centerX(), stampRect.centerY() + 9f, stampText);
        canvas.restore();

        // Footer watermark
        Paint footerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        footerPaint.setColor(scheme.textMuted);
        footerPaint.setTextSize(22f);
        canvas.drawText(content.footerText, 108f, FULL_HEIGHT - 146f, footerPaint);
    }

    // -------------------------------------------------------------------------
    // Template 2: FILM_TICKET（胶片票根）
    // -------------------------------------------------------------------------
    private static void drawFilmTicketTemplate(
            @NonNull Canvas canvas,
            @NonNull CardVisualScheme scheme,
            @NonNull ResolvedCardContent content,
            @NonNull PostcardOptions options,
            @Nullable Bitmap photo
    ) {
        // 1. Cinema celluloid dark-tinted backdrop
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setShader(new LinearGradient(
                0f, 0f, FULL_WIDTH, FULL_HEIGHT,
                scheme.filmFrameBg,
                darkenColor(scheme.filmFrameBg, 0.78f),
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0f, 0f, FULL_WIDTH, FULL_HEIGHT, bgPaint);

        // Side vertical rail hairlines
        Paint railPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        railPaint.setColor(withAlpha(scheme.filmAccent, 48));
        railPaint.setStrokeWidth(2f);
        canvas.drawLine(86f, 36f, 86f, FULL_HEIGHT - 36f, railPaint);
        canvas.drawLine(FULL_WIDTH - 86f, 36f, FULL_WIDTH - 86f, FULL_HEIGHT - 36f, railPaint);

        // 2. Crisp 35mm cinema film perforations along left and right edges
        Paint sprocketPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        sprocketPaint.setColor(scheme.filmSprocket);
        Paint sprocketBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        sprocketBorder.setStyle(Paint.Style.STROKE);
        sprocketBorder.setStrokeWidth(1.5f);
        sprocketBorder.setColor(withAlpha(Color.WHITE, 46));

        float holeW = 34f;
        float holeH = 52f;
        float pitch = 94f;
        for (float y = 52f; y < FULL_HEIGHT - 70f; y += pitch) {
            RectF leftHole = new RectF(26f, y, 26f + holeW, y + holeH);
            RectF rightHole = new RectF(FULL_WIDTH - 26f - holeW, y, FULL_WIDTH - 26f, y + holeH);
            canvas.drawRoundRect(leftHole, 9f, 9f, sprocketPaint);
            canvas.drawRoundRect(leftHole, 9f, 9f, sprocketBorder);
            canvas.drawRoundRect(rightHole, 9f, 9f, sprocketPaint);
            canvas.drawRoundRect(rightHole, 9f, 9f, sprocketBorder);
        }

        // 3. Top film header bar: frame number + mode badge
        Paint frameCodePaint = createBoldPaint(scheme.filmAccent, 24f);
        frameCodePaint.setTypeface(Typeface.MONOSPACE);
        canvas.drawText(content.frameNumber + "  ·  35MM 巡礼胶卷", 112f, 94f, frameCodePaint);

        Paint badgeText = createBoldPaint(Color.parseColor("#0B1024"), 23f);
        float badgeW = badgeText.measureText(content.badgeText) + 42f;
        RectF badgeRect = new RectF(FULL_WIDTH - 112f - badgeW, 58f, FULL_WIDTH - 112f, 108f);
        Paint badgeBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        badgeBg.setColor(scheme.filmAccent);
        canvas.drawRoundRect(badgeRect, 25f, 25f, badgeBg);
        canvas.drawText(content.badgeText, badgeRect.left + 21f, badgeRect.centerY() + 8f, badgeText);

        // 4. Cinema photo gate with crisp inner frame & corner viewfinder ticks
        RectF gateOuter = new RectF(108f, 134f, FULL_WIDTH - 108f, 774f);
        Paint gatePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        gatePaint.setColor(Color.parseColor("#090C16"));
        canvas.drawRoundRect(gateOuter, 20f, 20f, gatePaint);

        RectF photoRect = new RectF(122f, 148f, FULL_WIDTH - 122f, 760f);
        drawPhotoFrame(canvas, photoRect, 14f, photo, content.photoPlaceholder, withAlpha(scheme.filmAccent, 110), true, options.showColorPalette);

        // Viewfinder corner brackets inside photo gate
        float gateBottom = (options.showColorPalette && photo != null && !photo.isRecycled())
                ? (photoRect.bottom - PHOTO_PALETTE_BAR_RESERVE)
                : photoRect.bottom;
        drawCornerBrackets(canvas, new RectF(photoRect.left + 16f, photoRect.top + 16f, photoRect.right - 16f, gateBottom - 16f), 26f, withAlpha(Color.WHITE, 170), 3f);

        // 5. Lower cinema ticket stub card
        RectF stubRect = new RectF(108f, 816f, FULL_WIDTH - 108f, FULL_HEIGHT - 72f);
        Paint stubBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        stubBg.setColor(scheme.filmStubBg);
        canvas.drawRoundRect(stubRect, 28f, 28f, stubBg);

        Paint stubBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        stubBorder.setStyle(Paint.Style.STROKE);
        stubBorder.setStrokeWidth(2.5f);
        stubBorder.setColor(withAlpha(scheme.filmAccent, 105));
        canvas.drawRoundRect(stubRect, 28f, 28f, stubBorder);

        // Tear perforation inside stub top
        float tearY = 876f;
        Paint tearDash = new Paint(Paint.ANTI_ALIAS_FLAG);
        tearDash.setStyle(Paint.Style.STROKE);
        tearDash.setStrokeWidth(2.5f);
        tearDash.setColor(withAlpha(scheme.filmAccent, 95));
        tearDash.setPathEffect(new DashPathEffect(new float[] {10f, 10f}, 0f));
        canvas.drawLine(stubRect.left + 26f, tearY, stubRect.right - 26f, tearY, tearDash);

        Paint notchPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        notchPaint.setColor(scheme.filmFrameBg);
        canvas.drawCircle(stubRect.left, tearY, 16f, notchPaint);
        canvas.drawCircle(stubRect.right, tearY, 16f, notchPaint);

        // Stub top label
        Paint stubHeader = createBoldPaint(Color.parseColor("#CBD5F2"), 22f);
        canvas.drawText("影院纪念票根  ·  " + content.ticketSerial, stubRect.left + 36f, 856f, stubHeader);

        // Work title
        float cursorY = 906f;
        TextPaint titlePaint = createTextPaint(Color.parseColor("#F5F7FF"), 44f, true);
        StaticLayout titleLayout = buildStaticLayout(content.title, titlePaint, (int) (stubRect.width() - 72f), 2, 6f);
        drawLayout(canvas, titleLayout, stubRect.left + 36f, cursorY);
        cursorY += titleLayout.getHeight() + 20f;

        if (options.showLocation && !content.location.isEmpty()) {
            TextPaint locPaint = createTextPaint(scheme.filmAccent, 29f, true);
            String locLine = "📍 " + content.location;
            CharSequence clipped = TextUtils.ellipsize(locLine, locPaint, stubRect.width() - 72f, TextUtils.TruncateAt.END);
            canvas.drawText(clipped, 0, clipped.length(), stubRect.left + 36f, cursorY + 26f, locPaint);
            cursorY += 54f;
        }

        if (options.showCommentary && !content.description.isEmpty()) {
            TextPaint descPaint = createTextPaint(Color.parseColor("#CBD5F2"), 26f, false);
            int maxLines = options.showLocation ? 3 : 4;
            StaticLayout descLayout = buildStaticLayout(content.description, descPaint, (int) (stubRect.width() - 72f), maxLines, 10f);
            drawLayout(canvas, descLayout, stubRect.left + 36f, cursorY);
        }

        // Bottom row: minimalist ticket barcode + footer left, stamped date seal right
        float bottomLineY = stubRect.bottom - 108f;
        Paint dividerLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        dividerLine.setColor(withAlpha(Color.WHITE, 36));
        dividerLine.setStrokeWidth(2f);
        canvas.drawLine(stubRect.left + 36f, bottomLineY, stubRect.right - 36f, bottomLineY, dividerLine);

        drawMinimalBarcode(canvas, stubRect.left + 36f, bottomLineY + 20f, 180f, 36f, withAlpha(Color.WHITE, 145));
        Paint footerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        footerPaint.setColor(Color.parseColor("#9BA7C9"));
        footerPaint.setTextSize(21f);
        canvas.drawText(content.footerText, stubRect.left + 36f, stubRect.bottom - 22f, footerPaint);

        // Stamped date seal (bottom-right)
        String sealDate = (options.showDate && !content.shortDateText.isEmpty())
                ? content.shortDateText
                : content.stampKanji;
        RectF dateSeal = new RectF(stubRect.right - 296f, bottomLineY + 18f, stubRect.right - 34f, stubRect.bottom - 22f);
        Paint sealBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        sealBg.setColor(withAlpha(scheme.filmAccent, 28));
        canvas.drawRoundRect(dateSeal, 14f, 14f, sealBg);
        Paint sealStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        sealStroke.setStyle(Paint.Style.STROKE);
        sealStroke.setStrokeWidth(2.5f);
        sealStroke.setColor(scheme.filmAccent);
        canvas.drawRoundRect(dateSeal, 14f, 14f, sealStroke);

        Paint sealLabel = createBoldPaint(scheme.filmAccent, 18f);
        sealLabel.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(content.stampKanji + " · 放映留念", dateSeal.centerX(), dateSeal.top + 27f, sealLabel);

        Paint sealDatePaint = createBoldPaint(Color.parseColor("#F5F7FF"), 24f);
        sealDatePaint.setTypeface(Typeface.MONOSPACE);
        sealDatePaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(sealDate, dateSeal.centerX(), dateSeal.bottom - 15f, sealDatePaint);
    }

    // -------------------------------------------------------------------------
    // Template 3: JAPAN_STAMP（日系集章车票）
    // -------------------------------------------------------------------------
    private static void drawJapanStampTemplate(
            @NonNull Canvas canvas,
            @NonNull CardVisualScheme scheme,
            @NonNull ResolvedCardContent content,
            @NonNull PostcardOptions options,
            @Nullable Bitmap photo
    ) {
        // 1. Washi / railway stationery backdrop
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setColor(scheme.ticketBackdrop);
        canvas.drawRect(0f, 0f, FULL_WIDTH, FULL_HEIGHT, bgPaint);

        // Subtle security-dot grid in backdrop
        Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotPaint.setColor(withAlpha(scheme.ticketRule, scheme.isDark ? 36 : 28));
        for (float gx = 36f; gx < FULL_WIDTH; gx += 48f) {
            for (float gy = 36f; gy < FULL_HEIGHT; gy += 48f) {
                canvas.drawCircle(gx, gy, 2.2f, dotPaint);
            }
        }

        // 2. Kippu / Goshuincho ticket body with 4 concave corner notches
        RectF ticketRect = new RectF(66f, 70f, FULL_WIDTH - 66f, FULL_HEIGHT - 74f);
        Path ticketPath = buildCornerNotchedPath(ticketRect, 34f);

        Paint ticketShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        ticketShadow.setColor(scheme.ticketPaper);
        ticketShadow.setShadowLayer(
                24f, 0f, 10f,
                scheme.isDark ? Color.parseColor("#55050814") : Color.parseColor("#1F2A334D")
        );
        canvas.drawPath(ticketPath, ticketShadow);

        Paint outerRule = new Paint(Paint.ANTI_ALIAS_FLAG);
        outerRule.setStyle(Paint.Style.STROKE);
        outerRule.setStrokeWidth(3.5f);
        outerRule.setColor(scheme.ticketRule);
        canvas.drawPath(ticketPath, outerRule);

        // Inner fine frame
        RectF innerFrame = new RectF(ticketRect.left + 18f, ticketRect.top + 18f, ticketRect.right - 18f, ticketRect.bottom - 18f);
        Paint innerRule = new Paint(Paint.ANTI_ALIAS_FLAG);
        innerRule.setStyle(Paint.Style.STROKE);
        innerRule.setStrokeWidth(1.5f);
        innerRule.setColor(withAlpha(scheme.ticketRule, 140));
        canvas.drawRect(innerFrame, innerRule);

        // 3. Top railway header strip
        RectF headerBar = new RectF(innerFrame.left, innerFrame.top, innerFrame.right, innerFrame.top + 84f);
        Paint headerFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        headerFill.setColor(scheme.primarySolid);
        canvas.drawRect(headerBar, headerFill);

        Paint headerBadge = createBoldPaint(scheme.primarySolidFg, 27f);
        canvas.drawText(content.badgeText + "  ·  纪念切符", headerBar.left + 28f, headerBar.centerY() + 10f, headerBadge);

        Paint serialPaint = createBoldPaint(scheme.primarySolidFg, 24f);
        serialPaint.setTypeface(Typeface.MONOSPACE);
        serialPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(content.ticketSerial, headerBar.right - 28f, headerBar.centerY() + 9f, serialPaint);

        // 4. Framed photo window
        RectF photoRect = new RectF(innerFrame.left + 28f, headerBar.bottom + 28f, innerFrame.right - 28f, headerBar.bottom + 584f);
        drawPhotoFrame(canvas, photoRect, 14f, photo, content.photoPlaceholder, scheme.ticketRule, scheme.isDark, options.showColorPalette);

        // 5. Title row beneath photo
        float cursorY = photoRect.bottom + 30f;
        TextPaint titlePaint = createTextPaint(scheme.textPrimary, 44f, true);
        StaticLayout titleLayout = buildStaticLayout(content.title, titlePaint, (int) (innerFrame.width() - 56f), 2, 4f);
        drawLayout(canvas, titleLayout, innerFrame.left + 28f, cursorY);
        cursorY += titleLayout.getHeight() + 22f;

        // 6. Spot & Timestamp Grid (classic Japanese ticket tabular block)
        boolean showLocCell = options.showLocation && !content.location.isEmpty();
        boolean showDateCell = options.showDate && !content.shortDateText.isEmpty();
        if (showLocCell || showDateCell) {
            RectF gridRect = new RectF(innerFrame.left + 28f, cursorY, innerFrame.right - 28f, cursorY + 114f);
            Paint gridBg = new Paint(Paint.ANTI_ALIAS_FLAG);
            gridBg.setColor(scheme.cardElevated);
            canvas.drawRoundRect(gridRect, 12f, 12f, gridBg);

            Paint gridStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            gridStroke.setStyle(Paint.Style.STROKE);
            gridStroke.setStrokeWidth(2f);
            gridStroke.setColor(withAlpha(scheme.ticketRule, 165));
            canvas.drawRoundRect(gridRect, 12f, 12f, gridStroke);

            Paint cellLabelPaint = createBoldPaint(scheme.textMuted, 20f);
            TextPaint cellValuePaint = createTextPaint(scheme.textPrimary, 28f, true);

            if (showLocCell && showDateCell) {
                float splitX = gridRect.left + gridRect.width() * 0.62f;
                canvas.drawLine(splitX, gridRect.top + 14f, splitX, gridRect.bottom - 14f, gridStroke);

                canvas.drawText("取景地点", gridRect.left + 22f, gridRect.top + 36f, cellLabelPaint);
                CharSequence locVal = TextUtils.ellipsize(content.location, cellValuePaint, (splitX - gridRect.left) - 42f, TextUtils.TruncateAt.END);
                canvas.drawText(locVal, 0, locVal.length(), gridRect.left + 22f, gridRect.bottom - 26f, cellValuePaint);

                canvas.drawText("巡礼日期", splitX + 22f, gridRect.top + 36f, cellLabelPaint);
                CharSequence dateVal = TextUtils.ellipsize(content.shortDateText, cellValuePaint, (gridRect.right - splitX) - 36f, TextUtils.TruncateAt.END);
                canvas.drawText(dateVal, 0, dateVal.length(), splitX + 22f, gridRect.bottom - 26f, cellValuePaint);
            } else if (showLocCell) {
                canvas.drawText("取景地点", gridRect.left + 22f, gridRect.top + 36f, cellLabelPaint);
                CharSequence locVal = TextUtils.ellipsize(content.location, cellValuePaint, gridRect.width() - 44f, TextUtils.TruncateAt.END);
                canvas.drawText(locVal, 0, locVal.length(), gridRect.left + 22f, gridRect.bottom - 26f, cellValuePaint);
            } else {
                canvas.drawText("巡礼日期", gridRect.left + 22f, gridRect.top + 36f, cellLabelPaint);
                CharSequence dateVal = TextUtils.ellipsize(content.dateTimeText, cellValuePaint, gridRect.width() - 44f, TextUtils.TruncateAt.END);
                canvas.drawText(dateVal, 0, dateVal.length(), gridRect.left + 22f, gridRect.bottom - 26f, cellValuePaint);
            }
            cursorY = gridRect.bottom + 24f;
        }

        // 7. Travelogue commentary on left (leaves room for circular stamp on bottom-right)
        if (options.showCommentary && !content.description.isEmpty()) {
            TextPaint descPaint = createTextPaint(scheme.textBody, 26f, false);
            int maxWidth = (int) (innerFrame.width() - 270f);
            StaticLayout descLayout = buildStaticLayout(content.description, descPaint, Math.max(360, maxWidth), 4, 10f);
            drawLayout(canvas, descLayout, innerFrame.left + 28f, cursorY);
        }

        // 8. Circular commemorative goshuin / station seal (`巡礼済` / `打卡済` / `旅途済`)
        drawCircularStationStamp(
                canvas,
                innerFrame.right - 138f,
                innerFrame.bottom - 134f,
                92f,
                scheme.ticketStamp,
                content.stampKanji,
                options.showDate && !content.shortDateText.isEmpty() ? content.shortDateText : "巡礼相机"
        );

        // Footer caption
        Paint footerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        footerPaint.setColor(scheme.textMuted);
        footerPaint.setTextSize(22f);
        canvas.drawText(content.footerText, innerFrame.left + 28f, innerFrame.bottom - 28f, footerPaint);
    }

    // -------------------------------------------------------------------------
    // Template 4: STARLIGHT_DARK（星夜黑金）
    // -------------------------------------------------------------------------
    private static void drawStarlightDarkTemplate(
            @NonNull Canvas canvas,
            @NonNull CardVisualScheme scheme,
            @NonNull ResolvedCardContent content,
            @NonNull PostcardOptions options,
            @Nullable Bitmap photo
    ) {
        // 1. Deep indigo #0E1324 starlight canvas
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setShader(new LinearGradient(
                0f, 0f, FULL_WIDTH, FULL_HEIGHT,
                new int[] {
                        Color.parseColor("#0E1324"),
                        Color.parseColor("#141C36"),
                        Color.parseColor("#0B1020")
                },
                new float[] {0f, 0.50f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0f, 0f, FULL_WIDTH, FULL_HEIGHT, bgPaint);

        // Subtle starfield + gold & sakura micro-accents
        Paint twinklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        float[][] microStars = {
                {84f, 64f, 3.2f}, {228f, 44f, 2.2f}, {410f, 52f, 2.6f}, {742f, 46f, 2.4f},
                {964f, 68f, 3.4f}, {1018f, 240f, 2.5f}, {48f, 412f, 2.4f}, {1032f, 712f, 2.8f},
                {52f, 1086f, 2.6f}, {996f, 1290f, 3.2f}, {182f, 1396f, 2.4f}, {814f, 1388f, 2.2f}
        };
        for (int i = 0; i < microStars.length; i++) {
            twinklePaint.setColor(withAlpha(i % 3 == 0 ? scheme.starSecondary : scheme.starGold, i % 2 == 0 ? 185 : 120));
            canvas.drawCircle(microStars[i][0], microStars[i][1], microStars[i][2], twinklePaint);
        }
        twinklePaint.setColor(withAlpha(scheme.starGold, 210));
        drawFourPointStar(canvas, 96f, 92f, 20f, twinklePaint);
        twinklePaint.setColor(withAlpha(scheme.starSecondary, 200));
        drawFourPointStar(canvas, 984f, 1348f, 24f, twinklePaint);

        // 2. Deep indigo editorial frame with gold hairline border
        RectF cardRect = new RectF(66f, 74f, FULL_WIDTH - 66f, FULL_HEIGHT - 82f);
        Paint cardBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardBg.setColor(Color.parseColor("#171E35"));
        canvas.drawRoundRect(cardRect, 40f, 40f, cardBg);

        Paint goldBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        goldBorder.setStyle(Paint.Style.STROKE);
        goldBorder.setStrokeWidth(2.6f);
        goldBorder.setShader(new LinearGradient(
                cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                withAlpha(scheme.starGold, 195),
                withAlpha(scheme.starSecondary, 165),
                Shader.TileMode.CLAMP
        ));
        canvas.drawRoundRect(cardRect, 40f, 40f, goldBorder);

        // Corner filigree brackets
        drawCornerBrackets(canvas, new RectF(cardRect.left + 20f, cardRect.top + 20f, cardRect.right - 20f, cardRect.bottom - 20f), 28f, withAlpha(scheme.starGold, 130), 2f);

        // 3. Top editorial badge & optional date
        Paint badgeText = createBoldPaint(scheme.starGold, 25f);
        float badgeW = badgeText.measureText(content.badgeText) + 46f;
        RectF badgeRect = new RectF(112f, 118f, 112f + badgeW, 170f);
        Paint badgeFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        badgeFill.setColor(withAlpha(scheme.starGold, 24));
        canvas.drawRoundRect(badgeRect, 26f, 26f, badgeFill);
        Paint badgeStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        badgeStroke.setStyle(Paint.Style.STROKE);
        badgeStroke.setStrokeWidth(2f);
        badgeStroke.setColor(withAlpha(scheme.starGold, 150));
        canvas.drawRoundRect(badgeRect, 26f, 26f, badgeStroke);
        canvas.drawText(content.badgeText, badgeRect.left + 23f, badgeRect.centerY() + 9f, badgeText);

        if (options.showDate && !content.dateTimeText.isEmpty()) {
            Paint datePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            datePaint.setColor(Color.parseColor("#9BA7C9"));
            datePaint.setTextSize(24f);
            datePaint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(content.dateTimeText, FULL_WIDTH - 112f, badgeRect.centerY() + 8f, datePaint);
        }

        // 4. Photo window with gold hairline mount
        RectF photoRect = new RectF(112f, 204f, FULL_WIDTH - 112f, 804f);
        drawPhotoFrame(canvas, photoRect, 26f, photo, content.photoPlaceholder, withAlpha(scheme.starGold, 130), true, options.showColorPalette);

        // 5. Luminous gold/sakura diamond divider
        float divY = 848f;
        Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        linePaint.setStrokeWidth(2f);
        linePaint.setShader(new LinearGradient(
                112f, divY, FULL_WIDTH - 112f, divY,
                new int[] {withAlpha(scheme.starGold, 25), withAlpha(scheme.starGold, 180), withAlpha(scheme.starSecondary, 180), withAlpha(scheme.starSecondary, 25)},
                new float[] {0f, 0.38f, 0.62f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawLine(112f, divY, FULL_WIDTH * 0.5f - 28f, divY, linePaint);
        canvas.drawLine(FULL_WIDTH * 0.5f + 28f, divY, FULL_WIDTH - 112f, divY, linePaint);

        Paint diamondPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        diamondPaint.setColor(scheme.starGold);
        drawFourPointStar(canvas, FULL_WIDTH * 0.5f, divY, 13f, diamondPaint);

        // 6. Editorial typography
        float cursorY = 884f;
        TextPaint titlePaint = createTextPaint(Color.parseColor("#F5F7FF"), 47f, true);
        StaticLayout titleLayout = buildStaticLayout(content.title, titlePaint, FULL_WIDTH - 224, 2, 6f);
        drawLayout(canvas, titleLayout, 112f, cursorY);
        cursorY += titleLayout.getHeight() + 20f;

        if (options.showLocation && !content.location.isEmpty()) {
            TextPaint locPaint = createTextPaint(scheme.starGold, 30f, true);
            String locLine = "✦ " + content.location;
            CharSequence clippedLoc = TextUtils.ellipsize(locLine, locPaint, FULL_WIDTH - 224f, TextUtils.TruncateAt.END);
            canvas.drawText(clippedLoc, 0, clippedLoc.length(), 112f, cursorY + 28f, locPaint);
            cursorY += 58f;
        }

        if (options.showCommentary && !content.description.isEmpty()) {
            TextPaint descPaint = createTextPaint(Color.parseColor("#CBD5F2"), 27f, false);
            int maxLines = options.showLocation ? 3 : 5;
            StaticLayout descLayout = buildStaticLayout(content.description, descPaint, FULL_WIDTH - 224, maxLines, 11f);
            drawLayout(canvas, descLayout, 112f, cursorY);
        }

        // 7. Embossed gold-foil badge bottom-right + footer left
        RectF foilRect = new RectF(FULL_WIDTH - 364f, FULL_HEIGHT - 206f, FULL_WIDTH - 112f, FULL_HEIGHT - 134f);
        Paint foilFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        foilFill.setColor(withAlpha(scheme.starSecondary, 30));
        canvas.drawRoundRect(foilRect, 18f, 18f, foilFill);
        Paint foilStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        foilStroke.setStyle(Paint.Style.STROKE);
        foilStroke.setStrokeWidth(2.4f);
        foilStroke.setColor(scheme.starGold);
        canvas.drawRoundRect(foilRect, 18f, 18f, foilStroke);

        Paint foilText = createBoldPaint(scheme.starGold, 24f);
        foilText.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("✦ " + content.stampKanji + " · 星夜纪念", foilRect.centerX(), foilRect.centerY() + 8f, foilText);

        Paint footerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        footerPaint.setColor(Color.parseColor("#9BA7C9"));
        footerPaint.setTextSize(22f);
        canvas.drawText(content.footerText, 112f, FULL_HEIGHT - 154f, footerPaint);
    }

    // -------------------------------------------------------------------------
    // Shared Drawing Primitives
    // -------------------------------------------------------------------------
    private static final float PHOTO_PALETTE_BAR_RESERVE = 78f;

    private static void drawPhotoFrame(
            @NonNull Canvas canvas,
            @NonNull RectF photoRect,
            float radius,
            @Nullable Bitmap photo,
            @NonNull String placeholderText,
            int borderColor,
            boolean darkStyle,
            boolean showColorPalette
    ) {
        boolean renderPaletteBar = showColorPalette && photo != null && !photo.isRecycled();
        RectF imageRect = renderPaletteBar
                ? new RectF(photoRect.left, photoRect.top, photoRect.right, photoRect.bottom - PHOTO_PALETTE_BAR_RESERVE)
                : photoRect;

        Path photoClip = new Path();
        photoClip.addRoundRect(imageRect, radius, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(photoClip);
        if (photo != null && !photo.isRecycled()) {
            drawBitmapCenterCrop(canvas, photo, imageRect);
        } else {
            Paint placeholder = new Paint(Paint.ANTI_ALIAS_FLAG);
            placeholder.setShader(new LinearGradient(
                    imageRect.left, imageRect.top, imageRect.right, imageRect.bottom,
                    darkStyle ? Color.parseColor("#182140") : Color.parseColor("#212B52"),
                    darkStyle ? Color.parseColor("#2B234F") : Color.parseColor("#3B3068"),
                    Shader.TileMode.CLAMP
            ));
            canvas.drawRect(imageRect, placeholder);
            Paint phText = createBoldPaint(Color.parseColor("#E2E8FF"), 32f);
            phText.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(placeholderText, imageRect.centerX(), imageRect.centerY() + 10f, phText);
        }
        canvas.restore();

        Paint frameBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        frameBorder.setStyle(Paint.Style.STROKE);
        frameBorder.setStrokeWidth(2.5f);
        frameBorder.setColor(borderColor);
        canvas.drawRoundRect(imageRect, radius, radius, frameBorder);

        if (renderPaletteBar) {
            int[] filmColors = SceneCompositionAnalyzer.extractCinemaPalette(photo, null);
            RectF barRect = new RectF(
                    photoRect.left,
                    imageRect.bottom + 14f,
                    photoRect.right,
                    photoRect.bottom
            );
            drawEditorialCinemaPaletteStrip(canvas, barRect, filmColors, darkStyle);
        }
    }

    /**
     * Draws a non-occluding, Pantone-inspired 5-swatch cinema palette strip directly beneath
     * the photo window with crisp monospace HEX captions and subtle hairline framing.
     */
    private static void drawEditorialCinemaPaletteStrip(
            @NonNull Canvas canvas,
            @NonNull RectF barRect,
            @NonNull int[] filmColors,
            boolean darkStyle
    ) {
        if (filmColors.length == 0 || barRect.width() <= 0f || barRect.height() <= 0f) {
            return;
        }
        int count = Math.min(5, filmColors.length);
        float gap = 12f;
        float tileW = (barRect.width() - gap * (count - 1)) / count;
        float colorH = 38f;

        Paint swatchPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint swatchBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        swatchBorder.setStyle(Paint.Style.STROKE);
        swatchBorder.setStrokeWidth(1.6f);
        swatchBorder.setColor(darkStyle ? Color.parseColor("#4DFFFFFF") : Color.parseColor("#2E181D31"));

        Paint hexPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        hexPaint.setTypeface(Typeface.MONOSPACE);
        hexPaint.setTextSize(15.5f);
        hexPaint.setFakeBoldText(true);
        hexPaint.setTextAlign(Paint.Align.CENTER);
        hexPaint.setColor(darkStyle ? Color.parseColor("#B6C2E2") : Color.parseColor("#56627F"));

        for (int i = 0; i < count; i++) {
            float left = barRect.left + i * (tileW + gap);
            float right = left + tileW;
            RectF colorRect = new RectF(left, barRect.top, right, barRect.top + colorH);
            int swatchColor = filmColors[i] | 0xFF000000;

            swatchPaint.setColor(swatchColor);
            canvas.drawRoundRect(colorRect, 11f, 11f, swatchPaint);
            canvas.drawRoundRect(colorRect, 11f, 11f, swatchBorder);

            // Delicate top specular sheen inside each swatch for crisp film-chip finish
            Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            sheenPaint.setShader(new LinearGradient(
                    colorRect.left, colorRect.top, colorRect.left, colorRect.top + 14f,
                    Color.parseColor("#2EFFFFFF"), Color.TRANSPARENT, Shader.TileMode.CLAMP
            ));
            canvas.drawRoundRect(colorRect, 11f, 11f, sheenPaint);

            String hex = SceneCompositionAnalyzer.toHexColor(swatchColor);
            canvas.drawText(hex, colorRect.centerX(), colorRect.bottom + 20f, hexPaint);
        }
    }

    private static void drawCircularStationStamp(
            @NonNull Canvas canvas,
            float cx,
            float cy,
            float radius,
            int stampColor,
            @NonNull String kanji,
            @NonNull String subDate
    ) {
        canvas.save();
        canvas.rotate(-11f, cx, cy);

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(withAlpha(stampColor, 20));
        canvas.drawCircle(cx, cy, radius, fill);

        Paint ringOuter = new Paint(Paint.ANTI_ALIAS_FLAG);
        ringOuter.setStyle(Paint.Style.STROKE);
        ringOuter.setStrokeWidth(5f);
        ringOuter.setColor(stampColor);
        canvas.drawCircle(cx, cy, radius, ringOuter);

        Paint ringInner = new Paint(Paint.ANTI_ALIAS_FLAG);
        ringInner.setStyle(Paint.Style.STROKE);
        ringInner.setStrokeWidth(2f);
        ringInner.setColor(withAlpha(stampColor, 190));
        canvas.drawCircle(cx, cy, radius - 10f, ringInner);

        // Two horizontal seal bars
        float barHalfW = radius * 0.78f;
        canvas.drawLine(cx - barHalfW, cy - 28f, cx + barHalfW, cy - 28f, ringInner);
        canvas.drawLine(cx - barHalfW, cy + 28f, cx + barHalfW, cy + 28f, ringInner);

        Paint topLabel = createBoldPaint(stampColor, 17f);
        topLabel.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("巡礼記念", cx, cy - 39f, topLabel);

        Paint centerKanji = createBoldPaint(stampColor, 34f);
        centerKanji.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(kanji, cx, cy + 12f, centerKanji);

        Paint bottomDate = createBoldPaint(stampColor, 16f);
        bottomDate.setTypeface(Typeface.MONOSPACE);
        bottomDate.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(subDate, cx, cy + 52f, bottomDate);

        canvas.restore();
    }

    private static Path buildCornerNotchedPath(@NonNull RectF rect, float notchRadius) {
        Path p = new Path();
        p.moveTo(rect.left + notchRadius, rect.top);
        p.lineTo(rect.right - notchRadius, rect.top);
        p.arcTo(new RectF(rect.right - notchRadius, rect.top - notchRadius, rect.right + notchRadius, rect.top + notchRadius), 180f, -90f);
        p.lineTo(rect.right, rect.bottom - notchRadius);
        p.arcTo(new RectF(rect.right - notchRadius, rect.bottom - notchRadius, rect.right + notchRadius, rect.bottom + notchRadius), 270f, -90f);
        p.lineTo(rect.left + notchRadius, rect.bottom);
        p.arcTo(new RectF(rect.left - notchRadius, rect.bottom - notchRadius, rect.left + notchRadius, rect.bottom + notchRadius), 0f, -90f);
        p.lineTo(rect.left, rect.top + notchRadius);
        p.arcTo(new RectF(rect.left - notchRadius, rect.top - notchRadius, rect.left + notchRadius, rect.top + notchRadius), 90f, -90f);
        p.close();
        return p;
    }

    private static void drawCornerBrackets(
            @NonNull Canvas canvas,
            @NonNull RectF rect,
            float arm,
            int color,
            float strokeWidth
    ) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(strokeWidth);
        p.setColor(color);
        p.setStrokeCap(Paint.Cap.ROUND);
        // Top-left
        canvas.drawLine(rect.left, rect.top + arm, rect.left, rect.top, p);
        canvas.drawLine(rect.left, rect.top, rect.left + arm, rect.top, p);
        // Top-right
        canvas.drawLine(rect.right - arm, rect.top, rect.right, rect.top, p);
        canvas.drawLine(rect.right, rect.top, rect.right, rect.top + arm, p);
        // Bottom-left
        canvas.drawLine(rect.left, rect.bottom - arm, rect.left, rect.bottom, p);
        canvas.drawLine(rect.left, rect.bottom, rect.left + arm, rect.bottom, p);
        // Bottom-right
        canvas.drawLine(rect.right - arm, rect.bottom, rect.right, rect.bottom, p);
        canvas.drawLine(rect.right, rect.bottom, rect.right, rect.bottom - arm, p);
    }

    private static void drawMinimalBarcode(
            @NonNull Canvas canvas,
            float left,
            float top,
            float width,
            float height,
            int color
    ) {
        Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
        bar.setColor(color);
        int[] weights = {3, 1, 2, 1, 4, 2, 1, 3, 1, 2, 2, 1, 3, 2, 1, 2, 4, 1, 2, 3};
        float x = left;
        for (int i = 0; i < weights.length && x < left + width; i++) {
            float w = weights[i] * 3.1f;
            if (i % 2 == 0) {
                canvas.drawRect(x, top, Math.min(x + w, left + width), top + height, bar);
            }
            x += w + 2.5f;
        }
    }

    private static CardVisualScheme buildScheme(@NonNull AppThemeStyler.Palette palette) {
        if (AppThemeStyler.THEME_MINT.equals(palette.key)) {
            return new CardVisualScheme(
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
                    Color.parseColor("#0F2427"),
                    Color.parseColor("#143136"),
                    Color.parseColor("#E6F7F5"),
                    Color.parseColor("#5EEAD4"),
                    Color.parseColor("#E4F5F3"),
                    Color.parseColor("#FCFFFE"),
                    Color.parseColor("#0B7A74"),
                    Color.parseColor("#D94841"),
                    Color.parseColor("#F2C97D"),
                    Color.parseColor("#5EEAD4"),
                    false
            );
        }
        if (AppThemeStyler.THEME_WARM.equals(palette.key)) {
            return new CardVisualScheme(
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
                    Color.parseColor("#241712"),
                    Color.parseColor("#322018"),
                    Color.parseColor("#FBF1E6"),
                    Color.parseColor("#FDBA74"),
                    Color.parseColor("#F5EBDD"),
                    Color.parseColor("#FFFCF7"),
                    Color.parseColor("#BA4A1B"),
                    Color.parseColor("#C83228"),
                    Color.parseColor("#F2C97D"),
                    Color.parseColor("#FB923C"),
                    false
            );
        }
        if (palette.isDark) {
            return new CardVisualScheme(
                    Color.parseColor("#0C1226"),
                    Color.parseColor("#161E3B"),
                    Color.parseColor("#1B1A38"),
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
                    Color.parseColor("#0E1324"),
                    Color.parseColor("#171E35"),
                    Color.parseColor("#293459"),
                    Color.parseColor("#9AA7FF"),
                    Color.parseColor("#0E1324"),
                    Color.parseColor("#171E35"),
                    Color.parseColor("#7C8CFF"),
                    Color.parseColor("#FF7AB6"),
                    Color.parseColor("#F2C97D"),
                    Color.parseColor("#FF7AB6"),
                    true
            );
        }
        return new CardVisualScheme(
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
                Color.parseColor("#13182B"),
                Color.parseColor("#1B223C"),
                Color.parseColor("#E8EDFF"),
                Color.parseColor("#9AA7FF"),
                Color.parseColor("#EDF1FF"),
                Color.parseColor("#FFFFFF"),
                Color.parseColor("#4758EB"),
                Color.parseColor("#D93860"),
                Color.parseColor("#F2C97D"),
                Color.parseColor("#FF7AB6"),
                false
        );
    }

    @Nullable
    private static Bitmap loadRecordBitmap(
            @NonNull Context context,
            @Nullable String uriString,
            int maxDimension
    ) {
        if (uriString == null || uriString.trim().isEmpty()) {
            return null;
        }
        Uri uri = Uri.parse(uriString.trim());
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream probe = context.getContentResolver().openInputStream(uri)) {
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
            while ((longest / sampleSize) > maxDimension * 2) {
                sampleSize *= 2;
            }
            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = sampleSize;
            Bitmap decoded;
            try (InputStream is = context.getContentResolver().openInputStream(uri)) {
                if (is == null) {
                    return null;
                }
                decoded = BitmapFactory.decodeStream(is, null, decodeOpts);
            }
            if (decoded == null) {
                return null;
            }
            int rotation = readExifRotationDegrees(context, uri);
            if (rotation != 0) {
                Matrix matrix = new Matrix();
                matrix.postRotate(rotation);
                Bitmap rotated = Bitmap.createBitmap(
                        decoded, 0, 0, decoded.getWidth(), decoded.getHeight(), matrix, true
                );
                if (rotated != decoded) {
                    decoded.recycle();
                }
                return rotated;
            }
            return decoded;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static int readExifRotationDegrees(@NonNull Context context, @NonNull Uri uri) {
        try (InputStream is = context.getContentResolver().openInputStream(uri)) {
            if (is == null) {
                return 0;
            }
            ExifInterface exif = new ExifInterface(is);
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

    private static void drawBitmapCenterCrop(@NonNull Canvas canvas, @NonNull Bitmap bmp, @NonNull RectF dest) {
        float scale = Math.max(dest.width() / bmp.getWidth(), dest.height() / bmp.getHeight());
        float dx = dest.left + (dest.width() - bmp.getWidth() * scale) * 0.5f;
        float dy = dest.top + (dest.height() - bmp.getHeight() * scale) * 0.5f;
        Matrix m = new Matrix();
        m.setScale(scale, scale);
        m.postTranslate(dx, dy);
        canvas.drawBitmap(bmp, m, new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
    }

    private static void drawFourPointStar(@NonNull Canvas canvas, float cx, float cy, float r, @NonNull Paint paint) {
        float inner = r * 0.25f;
        Path p = new Path();
        p.moveTo(cx, cy - r);
        p.lineTo(cx + inner, cy - inner);
        p.lineTo(cx + r, cy);
        p.lineTo(cx + inner, cy + inner);
        p.lineTo(cx, cy + r);
        p.lineTo(cx - inner, cy + inner);
        p.lineTo(cx - r, cy);
        p.lineTo(cx - inner, cy - inner);
        p.close();
        canvas.drawPath(p, paint);
    }

    private static Paint createBoldPaint(int color, float size) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        paint.setTextSize(size);
        paint.setFakeBoldText(true);
        return paint;
    }

    private static TextPaint createTextPaint(int color, float size, boolean bold) {
        TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        paint.setTextSize(size);
        paint.setFakeBoldText(bold);
        return paint;
    }

    private static StaticLayout buildStaticLayout(
            @NonNull String text,
            @NonNull TextPaint paint,
            int width,
            int maxLines,
            float lineSpacingExtra
    ) {
        return StaticLayout.Builder
                .obtain(text, 0, text.length(), paint, Math.max(100, width))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(lineSpacingExtra, 1.0f)
                .setMaxLines(maxLines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build();
    }

    private static void drawLayout(@NonNull Canvas canvas, @NonNull StaticLayout layout, float x, float y) {
        canvas.save();
        canvas.translate(x, y);
        layout.draw(canvas);
        canvas.restore();
    }

    private static boolean isDomesticRecord(@NonNull PilgrimRecord record) {
        if (!isBlank(record.referenceImageUrl)) {
            return false;
        }
        String titleAndLocation = (safeText(record.animeName, "") + " " + safeText(record.locationName, "")).trim();
        String description = safeText(record.description, "");
        if (containsAnyKeyword(titleAndLocation, OVERSEAS_ANIME_KEYWORDS)) {
            return false;
        }
        if (containsAnyKeyword(titleAndLocation, DOMESTIC_LOCATION_KEYWORDS)) {
            return true;
        }
        String combinedLower = (titleAndLocation + " " + description).toLowerCase(Locale.ROOT);
        return !containsAnyKeyword(combinedLower, ANIME_DESC_KEYWORDS)
                && containsAnyKeyword(description, DOMESTIC_DESC_KEYWORDS);
    }

    private static boolean containsAnyKeyword(@Nullable String text, @NonNull String[] keywords) {
        if (isBlank(text)) {
            return false;
        }
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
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

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }

    @NonNull
    static String safeText(@Nullable String value, @NonNull String fallback) {
        return isBlank(value) ? fallback : value.trim();
    }
}
