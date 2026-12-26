package com.example.livecamera;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Pure helper for persisting, cycling, and resolving display state for the 2x2
 * Home Screen Polaroid widget ({@link PilgrimPolaroidWidgetProvider}).
 */
public final class PilgrimPolaroidWidgetHelper {

    public static final String KEY_POLAROID_ENTRIES_JSON = "polaroid_entries_json";
    public static final String KEY_POLAROID_CURRENT_INDEX = "polaroid_current_index";
    public static final int MAX_ENTRIES = 20;

    public static final String EMPTY_TITLE = "圣地拍立得";
    public static final String EMPTY_CAPTION = "拍下你的第一张巡礼照片";
    public static final String EMPTY_DATE_STAMP = "晴空手帐";
    public static final String FALLBACK_DATE_STAMP = "巡礼足迹";
    public static final String FALLBACK_TITLE = "我的巡礼手帐";
    public static final String RECENT_RECOGNITION_CAPTION = "最近识别";

    public static final class PolaroidEntry {
        @NonNull
        public final String title;
        @NonNull
        public final String location;
        @NonNull
        public final String photoUri;
        public final long timestampMs;

        public PolaroidEntry(
                @Nullable String title,
                @Nullable String location,
                @Nullable String photoUri,
                long timestampMs
        ) {
            this.title = collapseWhitespace(title);
            this.location = collapseWhitespace(location);
            this.photoUri = clean(photoUri);
            this.timestampMs = Math.max(0L, timestampMs);
        }

        public boolean hasPhoto() {
            return !photoUri.isEmpty();
        }

        public boolean hasDisplayContent() {
            return !title.isEmpty() || !location.isEmpty() || !photoUri.isEmpty();
        }
    }

    public static final class PolaroidState {
        public final boolean hasContent;
        @NonNull
        public final String title;
        @NonNull
        public final String caption;
        @NonNull
        public final String dateStamp;
        @NonNull
        public final String photoUri;
        public final int currentIndex;
        public final int totalCount;
        public final boolean isDarkTheme;
        @NonNull
        public final String themeKey;

        public PolaroidState(
                boolean hasContent,
                @Nullable String title,
                @Nullable String caption,
                @Nullable String dateStamp,
                @Nullable String photoUri,
                int currentIndex,
                int totalCount,
                boolean isDarkTheme,
                @Nullable String themeKey
        ) {
            this.hasContent = hasContent;
            this.title = clean(title);
            this.caption = clean(caption);
            this.dateStamp = clean(dateStamp);
            this.photoUri = clean(photoUri);
            this.totalCount = Math.max(0, totalCount);
            this.currentIndex = this.totalCount <= 0
                    ? 0
                    : Math.max(0, Math.min(currentIndex, this.totalCount - 1));
            this.isDarkTheme = isDarkTheme;
            this.themeKey = normalizeThemeKey(themeKey);
        }
    }

    private PilgrimPolaroidWidgetHelper() {
    }

    public static void savePolaroidEntries(
            @Nullable Context context,
            @Nullable List<PilgrimRecord> records
    ) {
        if (context == null) {
            return;
        }
        savePolaroidEntries(
                context.getSharedPreferences(PilgrimWidgetStateHelper.PREFS_NAME, Context.MODE_PRIVATE),
                records
        );
    }

    public static void savePolaroidEntries(
            @Nullable SharedPreferences prefs,
            @Nullable List<PilgrimRecord> records
    ) {
        if (prefs == null) {
            return;
        }
        List<PolaroidEntry> selected = extractPolaroidEntries(records);
        if (selected.isEmpty()) {
            prefs.edit()
                    .remove(KEY_POLAROID_ENTRIES_JSON)
                    .putInt(KEY_POLAROID_CURRENT_INDEX, 0)
                    .apply();
            return;
        }

        JsonArray array = new JsonArray();
        for (PolaroidEntry entry : selected) {
            JsonObject obj = new JsonObject();
            obj.addProperty("title", entry.title);
            obj.addProperty("location", entry.location);
            obj.addProperty("photo_uri", entry.photoUri);
            obj.addProperty("timestamp_ms", entry.timestampMs);
            array.add(obj);
        }

        int existingIndex = readSavedIndex(prefs);
        int clampedIndex = Math.max(0, Math.min(existingIndex, selected.size() - 1));
        prefs.edit()
                .putString(KEY_POLAROID_ENTRIES_JSON, array.toString())
                .putInt(KEY_POLAROID_CURRENT_INDEX, clampedIndex)
                .apply();
    }

    @NonNull
    public static List<PolaroidEntry> loadPolaroidEntries(@Nullable Context context) {
        if (context == null) {
            return Collections.emptyList();
        }
        return loadPolaroidEntries(
                context.getSharedPreferences(PilgrimWidgetStateHelper.PREFS_NAME, Context.MODE_PRIVATE)
        );
    }

    @NonNull
    public static List<PolaroidEntry> loadPolaroidEntries(@Nullable SharedPreferences prefs) {
        if (prefs == null) {
            return Collections.emptyList();
        }
        String raw;
        try {
            raw = prefs.getString(KEY_POLAROID_ENTRIES_JSON, null);
        } catch (RuntimeException ignored) {
            return Collections.emptyList();
        }
        if (raw == null || raw.trim().isEmpty()) {
            return Collections.emptyList();
        }
        try {
            JsonElement parsed = JsonParser.parseString(raw);
            if (parsed == null || !parsed.isJsonArray()) {
                return Collections.emptyList();
            }
            JsonArray array = parsed.getAsJsonArray();
            List<PolaroidEntry> result = new ArrayList<>(Math.min(array.size(), MAX_ENTRIES));
            for (int i = 0; i < array.size() && result.size() < MAX_ENTRIES; i++) {
                JsonElement item = array.get(i);
                if (item == null || !item.isJsonObject()) {
                    continue;
                }
                JsonObject obj = item.getAsJsonObject();
                PolaroidEntry entry = new PolaroidEntry(
                        readString(obj, "title"),
                        readString(obj, "location"),
                        readString(obj, "photo_uri"),
                        readLong(obj, "timestamp_ms")
                );
                if (entry.hasDisplayContent()) {
                    result.add(entry);
                }
            }
            return Collections.unmodifiableList(result);
        } catch (RuntimeException ignored) {
            return Collections.emptyList();
        }
    }

    public static int loadCurrentIndex(@Nullable Context context) {
        if (context == null) {
            return 0;
        }
        return loadCurrentIndex(
                context.getSharedPreferences(PilgrimWidgetStateHelper.PREFS_NAME, Context.MODE_PRIVATE)
        );
    }

    public static int loadCurrentIndex(@Nullable SharedPreferences prefs) {
        return readSavedIndex(prefs);
    }

    public static int advanceIndex(@Nullable Context context) {
        if (context == null) {
            return 0;
        }
        return advanceIndex(
                context.getSharedPreferences(PilgrimWidgetStateHelper.PREFS_NAME, Context.MODE_PRIVATE)
        );
    }

    public static int advanceIndex(@Nullable SharedPreferences prefs) {
        if (prefs == null) {
            return 0;
        }
        List<PolaroidEntry> entries = loadPolaroidEntries(prefs);
        int size = entries.size();
        if (size <= 1) {
            prefs.edit().putInt(KEY_POLAROID_CURRENT_INDEX, 0).apply();
            return 0;
        }
        int current = readSavedIndex(prefs);
        int next = (current + 1) % size;
        prefs.edit().putInt(KEY_POLAROID_CURRENT_INDEX, next).apply();
        return next;
    }

    @NonNull
    public static PolaroidState resolveCurrentState(@NonNull Context context) {
        String themeKey = AppThemeStyler.getSavedThemeKey(context);
        boolean isDarkTheme = PilgrimWidgetStateHelper.resolveIsDarkTheme(
                themeKey,
                AppThemeStyler.isSystemNightMode(context)
        );
        List<PolaroidEntry> entries = loadPolaroidEntries(context);
        int currentIndex = loadCurrentIndex(context);
        PilgrimWidgetStateHelper.DiarySummarySnapshot diaryFallback =
                PilgrimWidgetStateHelper.loadDiarySummarySnapshot(context);
        RecentRecognitionHelper.Snapshot recentFallback = RecentRecognitionHelper.load(context);
        return resolveState(entries, currentIndex, diaryFallback, recentFallback, isDarkTheme, themeKey);
    }

    @NonNull
    public static PolaroidState resolveState(
            @Nullable List<PolaroidEntry> entries,
            int currentIndex,
            @Nullable PilgrimWidgetStateHelper.DiarySummarySnapshot diaryFallback,
            @Nullable RecentRecognitionHelper.Snapshot recentFallback,
            boolean isDarkTheme,
            @Nullable String themeKey
    ) {
        String normalizedTheme = normalizeThemeKey(themeKey);

        List<PolaroidEntry> validEntries = filterValidEntries(entries);
        if (!validEntries.isEmpty()) {
            int total = validEntries.size();
            int safeIndex = ((currentIndex % total) + total) % total;
            PolaroidEntry active = validEntries.get(safeIndex);
            String title = resolveHeadline(active.title, active.location);
            String caption = resolveSecondaryCaption(active.title, active.location);
            String dateStamp = formatDateStamp(active.timestampMs);
            return new PolaroidState(
                    true,
                    title,
                    caption,
                    dateStamp,
                    active.photoUri,
                    safeIndex,
                    total,
                    isDarkTheme,
                    normalizedTheme
            );
        }

        if (diaryFallback != null && diaryFallback.hasRecords()) {
            String title = resolveHeadline(diaryFallback.latestTitle, diaryFallback.latestLocation);
            String caption = resolveSecondaryCaption(diaryFallback.latestTitle, diaryFallback.latestLocation);
            if (caption.isEmpty()) {
                caption = "已打卡 " + diaryFallback.totalRecords + " 站";
            }
            String dateStamp = formatDateStamp(diaryFallback.latestTimestampMs);
            return new PolaroidState(
                    true,
                    title,
                    caption,
                    dateStamp,
                    diaryFallback.latestPhotoUri,
                    0,
                    1,
                    isDarkTheme,
                    normalizedTheme
            );
        }

        if (recentFallback != null && recentFallback.hasDisplayContent()) {
            String title = resolveHeadline(recentFallback.title, recentFallback.locationName);
            String caption = resolveSecondaryCaption(recentFallback.title, recentFallback.locationName);
            if (caption.isEmpty()) {
                caption = RECENT_RECOGNITION_CAPTION;
            }
            String dateStamp = formatDateStamp(recentFallback.timestampMs);
            return new PolaroidState(
                    true,
                    title,
                    caption,
                    dateStamp,
                    recentFallback.photoUri,
                    0,
                    1,
                    isDarkTheme,
                    normalizedTheme
            );
        }

        return new PolaroidState(
                false,
                EMPTY_TITLE,
                EMPTY_CAPTION,
                EMPTY_DATE_STAMP,
                "",
                0,
                0,
                isDarkTheme,
                normalizedTheme
        );
    }

    @NonNull
    public static String formatDateStamp(long timestampMs) {
        return formatDateStamp(timestampMs, TimeZone.getDefault());
    }

    @NonNull
    public static String formatDateStamp(long timestampMs, @Nullable TimeZone timeZone) {
        if (timestampMs <= 0L) {
            return FALLBACK_DATE_STAMP;
        }
        SimpleDateFormat formatter = new SimpleDateFormat("yyyy.MM.dd", Locale.US);
        if (timeZone != null) {
            formatter.setTimeZone(timeZone);
        }
        return formatter.format(new Date(timestampMs));
    }

    @NonNull
    public static String buildMetaLine(@Nullable PolaroidState state) {
        if (state == null) {
            return EMPTY_CAPTION;
        }
        if (!state.hasContent) {
            return state.caption.isEmpty() ? EMPTY_CAPTION : state.caption;
        }
        if (!state.caption.isEmpty() && !state.dateStamp.isEmpty()) {
            return state.caption + " · " + state.dateStamp;
        }
        if (!state.caption.isEmpty()) {
            return state.caption;
        }
        if (!state.dateStamp.isEmpty()) {
            return state.dateStamp;
        }
        return FALLBACK_DATE_STAMP;
    }

    @NonNull
    private static List<PolaroidEntry> extractPolaroidEntries(@Nullable List<PilgrimRecord> records) {
        if (records == null || records.isEmpty()) {
            return Collections.emptyList();
        }
        List<PilgrimRecord> sorted = new ArrayList<>(records.size());
        for (PilgrimRecord record : records) {
            if (record != null) {
                sorted.add(record);
            }
        }
        if (sorted.isEmpty()) {
            return Collections.emptyList();
        }
        sorted.sort((left, right) -> Long.compare(right.timestamp, left.timestamp));

        List<PolaroidEntry> withPhoto = new ArrayList<>();
        List<PolaroidEntry> withoutPhoto = new ArrayList<>();
        for (PilgrimRecord record : sorted) {
            PolaroidEntry entry = new PolaroidEntry(
                    record.animeName,
                    record.locationName,
                    record.localImageUri,
                    record.timestamp
            );
            if (entry.hasPhoto()) {
                if (withPhoto.size() < MAX_ENTRIES) {
                    withPhoto.add(entry);
                }
            } else if (!entry.title.isEmpty() || !entry.location.isEmpty()) {
                if (withoutPhoto.size() < MAX_ENTRIES) {
                    withoutPhoto.add(entry);
                }
            }
        }
        return !withPhoto.isEmpty() ? withPhoto : withoutPhoto;
    }

    @NonNull
    private static List<PolaroidEntry> filterValidEntries(@Nullable List<PolaroidEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            return Collections.emptyList();
        }
        List<PolaroidEntry> valid = new ArrayList<>(entries.size());
        for (PolaroidEntry entry : entries) {
            if (entry != null && entry.hasDisplayContent()) {
                valid.add(entry);
            }
        }
        return valid;
    }

    private static int readSavedIndex(@Nullable SharedPreferences prefs) {
        if (prefs == null) {
            return 0;
        }
        try {
            return Math.max(0, prefs.getInt(KEY_POLAROID_CURRENT_INDEX, 0));
        } catch (RuntimeException ignored) {
            return 0;
        }
    }

    @NonNull
    private static String resolveHeadline(@Nullable String title, @Nullable String location) {
        String safeTitle = collapseWhitespace(title);
        if (!safeTitle.isEmpty()) {
            return safeTitle;
        }
        String safeLocation = collapseWhitespace(location);
        if (!safeLocation.isEmpty()) {
            return safeLocation;
        }
        return FALLBACK_TITLE;
    }

    @NonNull
    private static String resolveSecondaryCaption(@Nullable String title, @Nullable String location) {
        String safeTitle = collapseWhitespace(title);
        String safeLocation = collapseWhitespace(location);
        if (!safeTitle.isEmpty() && !safeLocation.isEmpty() && !safeTitle.equalsIgnoreCase(safeLocation)) {
            return safeLocation;
        }
        return "";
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
    private static String readString(@NonNull JsonObject obj, @NonNull String key) {
        JsonElement elem = obj.get(key);
        if (elem == null || elem.isJsonNull() || !elem.isJsonPrimitive()) {
            return "";
        }
        try {
            return clean(elem.getAsString());
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private static long readLong(@NonNull JsonObject obj, @NonNull String key) {
        JsonElement elem = obj.get(key);
        if (elem == null || elem.isJsonNull() || !elem.isJsonPrimitive()) {
            return 0L;
        }
        try {
            return elem.getAsLong();
        } catch (RuntimeException ignored) {
            return 0L;
        }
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
