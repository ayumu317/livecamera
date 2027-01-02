package com.example.livecamera;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Stage 6D pure-Java per-plan Pre-Trip & Shot Checklist engine persisted in local JSON
 * SharedPreferences (zero Room schema changes, zero network writes, zero extra permissions).
 * Auto-seeds pre-trip gear presets and per-stop shot items, supports custom items, and
 * formats compact progress badges for {@link DepartureNotificationHelper}.
 */
public final class TravelChecklistHelper {

    public static final String PREFS_NAME = "livecamera_travel_checklists";
    private static final String KEY_PLAN_PREFIX = "checklist_plan_v1_";

    public static final String CATEGORY_PRE_TRIP = "pre_trip";
    public static final String CATEGORY_SHOT = "shot";

    public static final int MAX_ITEMS_PER_PLAN = 60;
    public static final int MAX_LABEL_LENGTH = 80;

    private static final Gson GSON = new Gson();

    private static final String[][] DEFAULT_PRE_TRIP_ITEMS = {
            { "gear_passport", "护照 / 证件与交通卡（Suica / 实体票）" },
            { "gear_power", "充电宝、数据线与备用储存空间" },
            { "gear_offline", "已缓存本行程「离线急救包」与底图" },
            { "gear_frames", "核对关键机位的动画原片参考截图" },
            { "gear_weather", "确认当日天气、雨具与步行舒适装备" }
    };

    public static final class ChecklistItem {
        @NonNull
        public final String id;
        @NonNull
        public final String category;
        @NonNull
        public final String title;
        @NonNull
        public final String stopKey;
        public final boolean checked;
        public final boolean custom;

        public ChecklistItem(
                @NonNull String id,
                @NonNull String category,
                @NonNull String title,
                @Nullable String stopKey,
                boolean checked,
                boolean custom
        ) {
            this.id = clean(id);
            this.category = CATEGORY_SHOT.equals(category) ? CATEGORY_SHOT : CATEGORY_PRE_TRIP;
            this.title = trimToMax(clean(title), MAX_LABEL_LENGTH);
            this.stopKey = clean(stopKey);
            this.checked = checked;
            this.custom = custom;
        }

        @NonNull
        public ChecklistItem withChecked(boolean nextChecked) {
            return new ChecklistItem(id, category, title, stopKey, nextChecked, custom);
        }
    }

    public static final class ChecklistProgress {
        public final int checkedCount;
        public final int totalCount;
        public final int preTripChecked;
        public final int preTripTotal;
        public final int shotChecked;
        public final int shotTotal;
        public final int percent;

        public ChecklistProgress(
                int checkedCount,
                int totalCount,
                int preTripChecked,
                int preTripTotal,
                int shotChecked,
                int shotTotal
        ) {
            this.totalCount = Math.max(0, totalCount);
            this.checkedCount = Math.max(0, Math.min(checkedCount, this.totalCount));
            this.preTripTotal = Math.max(0, preTripTotal);
            this.preTripChecked = Math.max(0, Math.min(preTripChecked, this.preTripTotal));
            this.shotTotal = Math.max(0, shotTotal);
            this.shotChecked = Math.max(0, Math.min(shotChecked, this.shotTotal));
            this.percent = this.totalCount <= 0
                    ? 0
                    : Math.max(0, Math.min(100, Math.round((this.checkedCount * 100f) / this.totalCount)));
        }

        public boolean isAllDone() {
            return totalCount > 0 && checkedCount >= totalCount;
        }
    }

    private TravelChecklistHelper() {
    }

    @NonNull
    public static List<ChecklistItem> buildDefaultItems(@Nullable List<DepartureNotificationHelper.StopEntry> stops) {
        List<ChecklistItem> items = new ArrayList<>();
        for (String[] preset : DEFAULT_PRE_TRIP_ITEMS) {
            items.add(new ChecklistItem(preset[0], CATEGORY_PRE_TRIP, preset[1], "", false, false));
        }
        if (stops != null) {
            Set<String> seenStops = new HashSet<>();
            for (DepartureNotificationHelper.StopEntry stop : stops) {
                if (stop == null) continue;
                String name = !stop.name.isEmpty() ? stop.name : stop.address;
                if (name.isEmpty()) continue;
                String key = !stop.stopKey.isEmpty() ? stop.stopKey : ("name:" + name);
                if (!seenStops.add(key)) continue;
                if (items.size() >= MAX_ITEMS_PER_PLAN) break;
                items.add(new ChecklistItem(
                        "shot_" + Math.abs(key.hashCode()),
                        CATEGORY_SHOT,
                        "必拍机位 · " + name,
                        key,
                        false,
                        false
                ));
            }
        }
        return items;
    }

    /**
     * Merges any newly added plan stops into an existing saved checklist while preserving
     * user check states and custom items.
     */
    @NonNull
    public static List<ChecklistItem> syncWithStops(
            @Nullable List<ChecklistItem> existing,
            @Nullable List<DepartureNotificationHelper.StopEntry> stops
    ) {
        if (existing == null || existing.isEmpty()) {
            return buildDefaultItems(stops);
        }
        List<ChecklistItem> merged = new ArrayList<>(existing);
        Set<String> existingStopKeys = new HashSet<>();
        Set<String> existingIds = new HashSet<>();
        for (ChecklistItem item : merged) {
            if (item == null) continue;
            existingIds.add(item.id);
            if (!item.stopKey.isEmpty()) {
                existingStopKeys.add(item.stopKey);
            }
        }
        if (stops != null) {
            for (DepartureNotificationHelper.StopEntry stop : stops) {
                if (stop == null || merged.size() >= MAX_ITEMS_PER_PLAN) continue;
                String name = !stop.name.isEmpty() ? stop.name : stop.address;
                if (name.isEmpty()) continue;
                String key = !stop.stopKey.isEmpty() ? stop.stopKey : ("name:" + name);
                if (existingStopKeys.contains(key)) continue;
                String id = "shot_" + Math.abs(key.hashCode());
                if (existingIds.contains(id)) continue;
                existingStopKeys.add(key);
                existingIds.add(id);
                merged.add(new ChecklistItem(id, CATEGORY_SHOT, "必拍机位 · " + name, key, false, false));
            }
        }
        return merged;
    }

    @NonNull
    public static List<ChecklistItem> toggleItem(
            @Nullable List<ChecklistItem> items,
            @Nullable String itemId
    ) {
        if (items == null || items.isEmpty() || itemId == null || itemId.trim().isEmpty()) {
            return items == null ? Collections.emptyList() : new ArrayList<>(items);
        }
        String target = itemId.trim();
        List<ChecklistItem> out = new ArrayList<>(items.size());
        for (ChecklistItem item : items) {
            if (item == null) continue;
            if (target.equals(item.id)) {
                out.add(item.withChecked(!item.checked));
            } else {
                out.add(item);
            }
        }
        return out;
    }

    @NonNull
    public static List<ChecklistItem> addCustomItem(
            @Nullable List<ChecklistItem> items,
            @NonNull String category,
            @Nullable String rawTitle,
            long nowMillis
    ) {
        List<ChecklistItem> out = items == null ? new ArrayList<>() : new ArrayList<>(items);
        String cleanTitle = trimToMax(clean(rawTitle), MAX_LABEL_LENGTH);
        if (cleanTitle.isEmpty() || out.size() >= MAX_ITEMS_PER_PLAN) {
            return out;
        }
        String normCat = CATEGORY_SHOT.equals(category) ? CATEGORY_SHOT : CATEGORY_PRE_TRIP;
        String id = "custom_" + Math.max(1L, nowMillis) + "_" + out.size();
        out.add(new ChecklistItem(id, normCat, cleanTitle, "", false, true));
        return out;
    }

    @NonNull
    public static List<ChecklistItem> removeItem(
            @Nullable List<ChecklistItem> items,
            @Nullable String itemId
    ) {
        if (items == null || items.isEmpty() || itemId == null || itemId.trim().isEmpty()) {
            return items == null ? Collections.emptyList() : new ArrayList<>(items);
        }
        String target = itemId.trim();
        List<ChecklistItem> out = new ArrayList<>(items.size());
        for (ChecklistItem item : items) {
            if (item != null && !target.equals(item.id)) {
                out.add(item);
            }
        }
        return out;
    }

    @NonNull
    public static ChecklistProgress computeProgress(@Nullable List<ChecklistItem> items) {
        if (items == null || items.isEmpty()) {
            return new ChecklistProgress(0, 0, 0, 0, 0, 0);
        }
        int total = 0;
        int checked = 0;
        int preTotal = 0;
        int preChecked = 0;
        int shotTotal = 0;
        int shotChecked = 0;
        for (ChecklistItem item : items) {
            if (item == null) continue;
            total++;
            if (item.checked) checked++;
            if (CATEGORY_SHOT.equals(item.category)) {
                shotTotal++;
                if (item.checked) shotChecked++;
            } else {
                preTotal++;
                if (item.checked) preChecked++;
            }
        }
        return new ChecklistProgress(checked, total, preChecked, preTotal, shotChecked, shotTotal);
    }

    @NonNull
    public static String serialize(@Nullable List<ChecklistItem> items) {
        JsonArray arr = new JsonArray();
        if (items != null) {
            for (ChecklistItem item : items) {
                if (item == null || item.id.isEmpty() || item.title.isEmpty()) continue;
                JsonObject obj = new JsonObject();
                obj.addProperty("id", item.id);
                obj.addProperty("category", item.category);
                obj.addProperty("title", item.title);
                obj.addProperty("stop_key", item.stopKey);
                obj.addProperty("checked", item.checked);
                obj.addProperty("custom", item.custom);
                arr.add(obj);
            }
        }
        return GSON.toJson(arr);
    }

    @NonNull
    public static List<ChecklistItem> deserialize(@Nullable String rawJson) {
        List<ChecklistItem> result = new ArrayList<>();
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return result;
        }
        try {
            JsonElement parsed = JsonParser.parseString(rawJson);
            if (parsed == null || !parsed.isJsonArray()) {
                return result;
            }
            for (JsonElement elem : parsed.getAsJsonArray()) {
                if (elem == null || !elem.isJsonObject()) continue;
                JsonObject obj = elem.getAsJsonObject();
                String id = readString(obj, "id");
                String title = readString(obj, "title");
                if (id.isEmpty() || title.isEmpty()) continue;
                String category = readString(obj, "category");
                String stopKey = readString(obj, "stop_key");
                boolean checked = readBoolean(obj, "checked");
                boolean custom = readBoolean(obj, "custom");
                result.add(new ChecklistItem(id, category, title, stopKey, checked, custom));
                if (result.size() >= MAX_ITEMS_PER_PLAN) break;
            }
        } catch (RuntimeException ignored) {
            return new ArrayList<>();
        }
        return result;
    }

    @NonNull
    public static List<ChecklistItem> loadOrCreateForPlan(
            @Nullable Context context,
            int planId,
            @Nullable List<DepartureNotificationHelper.StopEntry> stops
    ) {
        if (context == null || planId <= 0) {
            return buildDefaultItems(stops);
        }
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_PLAN_PREFIX + planId, "");
        List<ChecklistItem> loaded = deserialize(raw);
        List<ChecklistItem> synced = syncWithStops(loaded, stops);
        if (raw == null || raw.trim().isEmpty() || synced.size() != loaded.size()) {
            saveForPlan(prefs, planId, synced);
        }
        return synced;
    }

    @Nullable
    public static ChecklistProgress loadSavedProgressIfExists(@Nullable Context context, int planId) {
        if (context == null || planId <= 0) {
            return null;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_PLAN_PREFIX + planId, "");
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        List<ChecklistItem> items = deserialize(raw);
        if (items.isEmpty()) {
            return null;
        }
        return computeProgress(items);
    }

    public static void saveForPlan(
            @Nullable Context context,
            int planId,
            @Nullable List<ChecklistItem> items
    ) {
        if (context == null || planId <= 0) {
            return;
        }
        saveForPlan(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE), planId, items);
    }

    public static void saveForPlan(
            @Nullable SharedPreferences prefs,
            int planId,
            @Nullable List<ChecklistItem> items
    ) {
        if (prefs == null || planId <= 0) {
            return;
        }
        prefs.edit().putString(KEY_PLAN_PREFIX + planId, serialize(items)).apply();
    }

    /**
     * Formats a concise progress suffix appended to the active Departure Companion notification.
     */
    @NonNull
    public static String formatNotificationSuffix(@Nullable ChecklistProgress progress) {
        if (progress == null || progress.totalCount <= 0) {
            return "";
        }
        if (progress.isAllDone()) {
            return "清单已全清 ✓";
        }
        return String.format(Locale.CHINA, "清单 %d/%d", progress.checkedCount, progress.totalCount);
    }

    @NonNull
    public static String formatToolbarBadgeText(@Nullable ChecklistProgress progress) {
        if (progress == null || progress.totalCount <= 0) {
            return "行前清单";
        }
        if (progress.isAllDone()) {
            return "✓ 清单全齐";
        }
        return String.format(Locale.CHINA, "清单 %d/%d", progress.checkedCount, progress.totalCount);
    }

    @NonNull
    private static String readString(@NonNull JsonObject obj, @NonNull String key) {
        JsonElement elem = obj.get(key);
        if (elem == null || elem.isJsonNull() || !elem.isJsonPrimitive()) return "";
        try {
            return clean(elem.getAsString());
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private static boolean readBoolean(@NonNull JsonObject obj, @NonNull String key) {
        JsonElement elem = obj.get(key);
        if (elem == null || elem.isJsonNull() || !elem.isJsonPrimitive()) return false;
        try {
            return elem.getAsBoolean();
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    @NonNull
    private static String clean(@Nullable String value) {
        return value == null ? "" : value.trim();
    }

    @NonNull
    private static String trimToMax(@NonNull String value, int maxLen) {
        if (value.length() <= maxLen) return value;
        return value.substring(0, maxLen).trim();
    }
}
