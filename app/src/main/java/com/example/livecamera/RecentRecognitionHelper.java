package com.example.livecamera;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Pure helper for persisting, loading, and formatting the latest recognition snapshot
 * shown in the Home screen quick-resume strip.
 */
public final class RecentRecognitionHelper {

    public static final String PREFS_NAME = "livecamera_recent_recognition";
    public static final String KEY_SNAPSHOT = "recent_recognition_snapshot_v1";

    private static final long ONE_MINUTE_MS = 60_000L;
    private static final long ONE_HOUR_MS = 60L * ONE_MINUTE_MS;
    private static final long ONE_DAY_MS = 24L * ONE_HOUR_MS;
    private static final long TWO_DAYS_MS = 48L * ONE_HOUR_MS;
    private static final String DEFAULT_SUMMARY_FALLBACK = "最近一次巡礼识别";

    public static final class Snapshot {
        @NonNull
        public final String photoUri;
        @NonNull
        public final String title;
        @NonNull
        public final String locationName;
        @NonNull
        public final String commentarySummary;
        @NonNull
        public final String identifyMode;
        public final long timestampMs;

        public Snapshot(
                @Nullable String photoUri,
                @Nullable String title,
                @Nullable String locationName,
                @Nullable String commentarySummary,
                @Nullable String identifyMode,
                long timestampMs
        ) {
            this.photoUri = clean(photoUri);
            this.title = clean(title);
            this.locationName = clean(locationName);
            this.commentarySummary = clean(commentarySummary);
            this.identifyMode = normalizeMode(identifyMode);
            this.timestampMs = Math.max(0L, timestampMs);
        }

        public boolean hasDisplayContent() {
            return !title.isEmpty() || !locationName.isEmpty();
        }
    }

    @Nullable
    private static SharedPreferences ownerPreferences(Context context) {
        String owner = new TourAuthSession(context).recentOwner();
        return owner == null ? null : context.getSharedPreferences(PREFS_NAME+"_"+owner, Context.MODE_PRIVATE);
    }

    private RecentRecognitionHelper() {
    }

    public static boolean save(@Nullable Context context, @Nullable Snapshot snapshot) {
        if (context == null) {
            return false;
        }
        return save(ownerPreferences(context), snapshot);
    }

    public static boolean save(@Nullable SharedPreferences prefs, @Nullable Snapshot snapshot) {
        if (prefs == null || snapshot == null || !snapshot.hasDisplayContent()) {
            return false;
        }
        long safeTimestamp = snapshot.timestampMs > 0L
                ? snapshot.timestampMs
                : System.currentTimeMillis();
        JsonObject root = new JsonObject();
        root.addProperty("photo_uri", snapshot.photoUri);
        root.addProperty("title", snapshot.title);
        root.addProperty("location_name", snapshot.locationName);
        root.addProperty("commentary_summary", snapshot.commentarySummary);
        root.addProperty("identify_mode", snapshot.identifyMode);
        root.addProperty("timestamp_ms", safeTimestamp);
        prefs.edit().putString(KEY_SNAPSHOT, root.toString()).apply();
        return true;
    }

    @Nullable
    public static Snapshot load(@Nullable Context context) {
        if (context == null) {
            return null;
        }
        return load(ownerPreferences(context));
    }

    @Nullable
    public static Snapshot load(@Nullable SharedPreferences prefs) {
        if (prefs == null) {
            return null;
        }
        String raw;
        try {
            raw = prefs.getString(KEY_SNAPSHOT, null);
        } catch (RuntimeException ignored) {
            return null;
        }
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            JsonElement parsed = JsonParser.parseString(raw);
            if (parsed == null || !parsed.isJsonObject()) {
                return null;
            }
            JsonObject obj = parsed.getAsJsonObject();
            String photoUri = readString(obj, "photo_uri");
            String title = readString(obj, "title");
            String locationName = readString(obj, "location_name");
            String commentarySummary = readString(obj, "commentary_summary");
            String identifyMode = readString(obj, "identify_mode");
            long timestampMs = readLong(obj, "timestamp_ms");
            Snapshot snapshot = new Snapshot(
                    photoUri,
                    title,
                    locationName,
                    commentarySummary,
                    identifyMode,
                    timestampMs
            );
            if (!snapshot.hasDisplayContent() || snapshot.timestampMs <= 0L) {
                return null;
            }
            return snapshot;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    public static void clear(@Nullable Context context) {
        if (context == null) {
            return;
        }
        clear(ownerPreferences(context));
    }

    public static void clear(@Nullable SharedPreferences prefs) {
        if (prefs == null) {
            return;
        }
        prefs.edit().remove(KEY_SNAPSHOT).apply();
    }

    @NonNull
    public static String formatRelativeTime(long timestampMs, long nowMs) {
        return formatRelativeTime(timestampMs, nowMs, TimeZone.getDefault());
    }

    @NonNull
    public static String formatRelativeTime(long timestampMs, long nowMs, @Nullable TimeZone timeZone) {
        if (timestampMs <= 0L) {
            return "";
        }
        long elapsedMs = nowMs - timestampMs;
        if (elapsedMs < ONE_MINUTE_MS) {
            return "刚刚";
        }
        if (elapsedMs < ONE_HOUR_MS) {
            long minutes = elapsedMs / ONE_MINUTE_MS;
            return minutes + " 分钟前";
        }
        if (elapsedMs < ONE_DAY_MS) {
            long hours = elapsedMs / ONE_HOUR_MS;
            return hours + " 小时前";
        }
        if (elapsedMs < TWO_DAYS_MS) {
            return "昨天";
        }
        SimpleDateFormat formatter = new SimpleDateFormat("MM-dd", Locale.US);
        if (timeZone != null) {
            formatter.setTimeZone(timeZone);
        }
        return formatter.format(new Date(timestampMs));
    }

    @NonNull
    public static String buildDisplaySummary(@Nullable Snapshot snapshot) {
        if (snapshot == null) {
            return DEFAULT_SUMMARY_FALLBACK;
        }
        return buildDisplaySummary(snapshot.title, snapshot.locationName);
    }

    @NonNull
    public static String buildDisplaySummary(@Nullable String title, @Nullable String locationName) {
        String safeTitle = collapseWhitespace(title);
        String safeLocation = collapseWhitespace(locationName);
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
        return DEFAULT_SUMMARY_FALLBACK;
    }

    @NonNull
    public static String formatModeLabel(@Nullable String identifyMode) {
        String normalized = normalizeMode(identifyMode);
        if ("ANIME".equals(normalized)) {
            return "动漫巡礼";
        }
        if ("DOMESTIC".equals(normalized)) {
            return "国内旅行";
        }
        return "智能识别";
    }

    @NonNull
    private static String normalizeMode(@Nullable String rawMode) {
        String value = clean(rawMode).toUpperCase(Locale.ROOT);
        if ("ANIME".equals(value) || "DOMESTIC".equals(value)) {
            return value;
        }
        return "AUTO";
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
