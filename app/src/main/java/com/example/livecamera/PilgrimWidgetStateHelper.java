package com.example.livecamera;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Resolves 4x2 Home Screen Widget display state and manages the cached local diary
 * summary snapshot for {@link PilgrimAppWidgetProvider}.
 */
public final class PilgrimWidgetStateHelper {

    public static final String PREFS_NAME = "livecamera_widget_state";

    private static final String KEY_DIARY_TOTAL_RECORDS = "diary_total_records";
    private static final String KEY_DIARY_DISTINCT_WORKS = "diary_distinct_works";
    private static final String KEY_DIARY_LATEST_TITLE = "diary_latest_title";
    private static final String KEY_DIARY_LATEST_LOCATION = "diary_latest_location";
    private static final String KEY_DIARY_LATEST_PHOTO_URI = "diary_latest_photo_uri";
    private static final String KEY_DIARY_LATEST_TIMESTAMP_MS = "diary_latest_timestamp_ms";

    public static final String EYEBROW_ACTIVE_TRIP = "出发进行中";
    public static final String EYEBROW_DIARY_FOOTPRINT = "巡礼足迹";
    public static final String EYEBROW_RECENT_RECOGNITION = "最近识别";
    public static final String EYEBROW_EMPTY_GUIDE = "晴空手帐";

    public static final String SUBTITLE_ACTIVE_TRIP_FALLBACK = "继续你的巡礼路线";
    public static final String SUBTITLE_RECENT_RECOGNITION = "点此回看或记录巡礼手帐";
    public static final String TITLE_DIARY_FALLBACK = "我的巡礼足迹";
    public static final String TITLE_EMPTY_GUIDE = "开启你的第一站巡礼";
    public static final String SUBTITLE_EMPTY_GUIDE = "随手拍下街景，识别动漫圣地与沿途风光";

    public enum Mode {
        ACTIVE_TRIP,
        RECENT_FOOTPRINT,
        EMPTY_GUIDE
    }

    public static final class DiarySummarySnapshot {
        public final int totalRecords;
        public final int distinctWorks;
        @NonNull
        public final String latestTitle;
        @NonNull
        public final String latestLocation;
        @NonNull
        public final String latestPhotoUri;
        public final long latestTimestampMs;

        public DiarySummarySnapshot(
                int totalRecords,
                int distinctWorks,
                @Nullable String latestTitle,
                @Nullable String latestLocation,
                @Nullable String latestPhotoUri,
                long latestTimestampMs
        ) {
            this.totalRecords = Math.max(0, totalRecords);
            this.distinctWorks = Math.max(0, distinctWorks);
            this.latestTitle = clean(latestTitle);
            this.latestLocation = clean(latestLocation);
            this.latestPhotoUri = clean(latestPhotoUri);
            this.latestTimestampMs = Math.max(0L, latestTimestampMs);
        }

        public boolean hasRecords() {
            return totalRecords > 0;
        }
    }

    public static final class WidgetState {
        @NonNull
        public final Mode mode;
        @NonNull
        public final String eyebrow;
        @NonNull
        public final String title;
        @NonNull
        public final String subtitle;
        @NonNull
        public final String progressText;
        public final int progressPercent;
        public final int planId;
        @NonNull
        public final String photoUri;
        public final boolean isDarkTheme;
        @NonNull
        public final String themeKey;

        public WidgetState(
                @NonNull Mode mode,
                @Nullable String eyebrow,
                @Nullable String title,
                @Nullable String subtitle,
                @Nullable String progressText,
                int progressPercent,
                int planId,
                @Nullable String photoUri,
                boolean isDarkTheme,
                @Nullable String themeKey
        ) {
            this.mode = mode == null ? Mode.EMPTY_GUIDE : mode;
            this.eyebrow = clean(eyebrow);
            this.title = clean(title);
            this.subtitle = clean(subtitle);
            this.progressText = clean(progressText);
            this.progressPercent = clampPercent(progressPercent);
            this.planId = Math.max(0, planId);
            this.photoUri = clean(photoUri);
            this.isDarkTheme = isDarkTheme;
            String normalizedTheme = clean(themeKey);
            this.themeKey = normalizedTheme.isEmpty()
                    ? AppThemeStyler.THEME_DEFAULT
                    : normalizedTheme;
        }
    }

    private PilgrimWidgetStateHelper() {
    }

    public static void saveDiarySummarySnapshot(
            @Nullable Context context,
            int totalRecords,
            int distinctWorks,
            @Nullable String latestTitle,
            @Nullable String latestLocation,
            @Nullable String latestPhotoUri,
            long latestTimestampMs
    ) {
        if (context == null) {
            return;
        }
        saveDiarySummarySnapshot(
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
                totalRecords,
                distinctWorks,
                latestTitle,
                latestLocation,
                latestPhotoUri,
                latestTimestampMs
        );
    }

    public static void saveDiarySummarySnapshot(
            @Nullable SharedPreferences prefs,
            int totalRecords,
            int distinctWorks,
            @Nullable String latestTitle,
            @Nullable String latestLocation,
            @Nullable String latestPhotoUri,
            long latestTimestampMs
    ) {
        if (prefs == null) {
            return;
        }
        int safeTotal = Math.max(0, totalRecords);
        if (safeTotal <= 0) {
            prefs.edit()
                    .putInt(KEY_DIARY_TOTAL_RECORDS, 0)
                    .putInt(KEY_DIARY_DISTINCT_WORKS, 0)
                    .remove(KEY_DIARY_LATEST_TITLE)
                    .remove(KEY_DIARY_LATEST_LOCATION)
                    .remove(KEY_DIARY_LATEST_PHOTO_URI)
                    .putLong(KEY_DIARY_LATEST_TIMESTAMP_MS, 0L)
                    .apply();
            return;
        }
        prefs.edit()
                .putInt(KEY_DIARY_TOTAL_RECORDS, safeTotal)
                .putInt(KEY_DIARY_DISTINCT_WORKS, Math.max(0, distinctWorks))
                .putString(KEY_DIARY_LATEST_TITLE, clean(latestTitle))
                .putString(KEY_DIARY_LATEST_LOCATION, clean(latestLocation))
                .putString(KEY_DIARY_LATEST_PHOTO_URI, clean(latestPhotoUri))
                .putLong(KEY_DIARY_LATEST_TIMESTAMP_MS, Math.max(0L, latestTimestampMs))
                .apply();
    }

    @Nullable
    public static DiarySummarySnapshot loadDiarySummarySnapshot(@Nullable Context context) {
        if (context == null) {
            return null;
        }
        return loadDiarySummarySnapshot(
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        );
    }

    @Nullable
    public static DiarySummarySnapshot loadDiarySummarySnapshot(@Nullable SharedPreferences prefs) {
        if (prefs == null) {
            return null;
        }
        int totalRecords = prefs.getInt(KEY_DIARY_TOTAL_RECORDS, 0);
        if (totalRecords <= 0) {
            return null;
        }
        return new DiarySummarySnapshot(
                totalRecords,
                prefs.getInt(KEY_DIARY_DISTINCT_WORKS, 0),
                prefs.getString(KEY_DIARY_LATEST_TITLE, ""),
                prefs.getString(KEY_DIARY_LATEST_LOCATION, ""),
                prefs.getString(KEY_DIARY_LATEST_PHOTO_URI, ""),
                prefs.getLong(KEY_DIARY_LATEST_TIMESTAMP_MS, 0L)
        );
    }

    @NonNull
    public static WidgetState resolveCurrentState(@NonNull Context context) {
        String themeKey = AppThemeStyler.getSavedThemeKey(context);
        boolean isDarkTheme = resolveIsDarkTheme(themeKey, AppThemeStyler.isSystemNightMode(context));
        PilgrimShortcutHelper.ActivePlanSnapshot activePlan =
                PilgrimShortcutHelper.loadActivePlanSnapshot(context);
        DiarySummarySnapshot diarySummary = loadDiarySummarySnapshot(context);
        RecentRecognitionHelper.Snapshot recentRecognition = RecentRecognitionHelper.load(context);
        return resolveState(activePlan, diarySummary, recentRecognition, isDarkTheme, themeKey);
    }

    @NonNull
    public static WidgetState resolveState(
            @Nullable PilgrimShortcutHelper.ActivePlanSnapshot activePlan,
            @Nullable DiarySummarySnapshot diarySummary,
            @Nullable RecentRecognitionHelper.Snapshot recentRecognition,
            boolean isDarkTheme,
            @Nullable String themeKey
    ) {
        String normalizedTheme = normalizeThemeKey(themeKey);

        if (activePlan != null
                && activePlan.isValid()
                && activePlan.totalCount > 0
                && activePlan.checkedCount < activePlan.totalCount) {
            int safeChecked = Math.max(0, Math.min(activePlan.checkedCount, activePlan.totalCount));
            String subtitle = activePlan.nextStopName.isEmpty()
                    ? SUBTITLE_ACTIVE_TRIP_FALLBACK
                    : "下一站：" + activePlan.nextStopName;
            String progressText = "已打卡 " + safeChecked + "/" + activePlan.totalCount + " 站";
            int progressPercent = calculateProgressPercent(safeChecked, activePlan.totalCount);
            String coverPhotoUri = pickAvailablePhotoUri(diarySummary, recentRecognition);
            return new WidgetState(
                    Mode.ACTIVE_TRIP,
                    EYEBROW_ACTIVE_TRIP,
                    activePlan.planName,
                    subtitle,
                    progressText,
                    progressPercent,
                    activePlan.planId,
                    coverPhotoUri,
                    isDarkTheme,
                    normalizedTheme
            );
        }

        if (diarySummary != null && diarySummary.hasRecords()) {
            String title = formatDiaryHeadline(diarySummary.latestTitle, diarySummary.latestLocation);
            String subtitle = "已打卡 " + diarySummary.totalRecords
                    + " 站 · " + diarySummary.distinctWorks + " 部作品";
            return new WidgetState(
                    Mode.RECENT_FOOTPRINT,
                    EYEBROW_DIARY_FOOTPRINT,
                    title,
                    subtitle,
                    "",
                    0,
                    0,
                    diarySummary.latestPhotoUri,
                    isDarkTheme,
                    normalizedTheme
            );
        }

        if (recentRecognition != null && recentRecognition.hasDisplayContent()) {
            return new WidgetState(
                    Mode.RECENT_FOOTPRINT,
                    EYEBROW_RECENT_RECOGNITION,
                    RecentRecognitionHelper.buildDisplaySummary(recentRecognition),
                    SUBTITLE_RECENT_RECOGNITION,
                    "",
                    0,
                    0,
                    recentRecognition.photoUri,
                    isDarkTheme,
                    normalizedTheme
            );
        }

        return new WidgetState(
                Mode.EMPTY_GUIDE,
                EYEBROW_EMPTY_GUIDE,
                TITLE_EMPTY_GUIDE,
                SUBTITLE_EMPTY_GUIDE,
                "",
                0,
                0,
                "",
                isDarkTheme,
                normalizedTheme
        );
    }

    public static boolean resolveIsDarkTheme(@Nullable String savedThemeKey, boolean systemNightMode) {
        if (AppThemeStyler.THEME_DARK.equals(savedThemeKey)) {
            return true;
        }
        return AppThemeStyler.THEME_SYSTEM.equals(savedThemeKey) && systemNightMode;
    }

    public static int calculateProgressPercent(int checkedCount, int totalCount) {
        if (totalCount <= 0) {
            return 0;
        }
        int safeChecked = Math.max(0, Math.min(checkedCount, totalCount));
        return clampPercent(Math.round((safeChecked * 100f) / (float) totalCount));
    }

    private static int clampPercent(int rawPercent) {
        return Math.max(0, Math.min(100, rawPercent));
    }

    @NonNull
    private static String pickAvailablePhotoUri(
            @Nullable DiarySummarySnapshot diarySummary,
            @Nullable RecentRecognitionHelper.Snapshot recentRecognition
    ) {
        if (diarySummary != null && diarySummary.hasRecords() && !diarySummary.latestPhotoUri.isEmpty()) {
            return diarySummary.latestPhotoUri;
        }
        if (recentRecognition != null && !recentRecognition.photoUri.isEmpty()) {
            return recentRecognition.photoUri;
        }
        return "";
    }

    @NonNull
    private static String formatDiaryHeadline(@Nullable String latestTitle, @Nullable String latestLocation) {
        String safeTitle = collapseWhitespace(latestTitle);
        String safeLocation = collapseWhitespace(latestLocation);
        if (!safeTitle.isEmpty() && !safeLocation.isEmpty()) {
            if (safeTitle.equalsIgnoreCase(safeLocation)) {
                return safeTitle;
            }
            return safeTitle + " · " + safeLocation;
        }
        if (!safeTitle.isEmpty()) {
            return safeTitle;
        }
        if (!safeLocation.isEmpty()) {
            return safeLocation;
        }
        return TITLE_DIARY_FALLBACK;
    }

    @NonNull
    private static String normalizeThemeKey(@Nullable String themeKey) {
        String value = clean(themeKey);
        if (AppThemeStyler.THEME_SYSTEM.equals(value)
                || AppThemeStyler.THEME_MINT.equals(value)
                || AppThemeStyler.THEME_WARM.equals(value)
                || AppThemeStyler.THEME_DARK.equals(value)) {
            return value;
        }
        return AppThemeStyler.THEME_DEFAULT;
    }

    @NonNull
    private static String clean(@Nullable String value) {
        return value == null ? "" : value.trim();
    }

    @NonNull
    private static String collapseWhitespace(@Nullable String value) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        return trimmed.replaceAll("\\s+", " ");
    }
}
