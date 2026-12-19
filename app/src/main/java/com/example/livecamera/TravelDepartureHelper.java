package com.example.livecamera;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure, unit-testable helper for Travel Plan Departure Mode:
 * per-plan stop check-ins, local stop order persistence, progress calculation,
 * and greedy nearest-neighbor Haversine sorting.
 */
public class TravelDepartureHelper {

    public static final String PREFS_NAME = "travel_plan_departure_state";
    private static final String KEY_CHECKED_PREFIX = "checked_stops_plan_";
    private static final String KEY_ORDER_PREFIX = "stop_order_plan_";
    private static final double EARTH_RADIUS_METERS = 6_371_000.0;
    private static final Gson GSON = new Gson();

    private final Storage storage;

    public TravelDepartureHelper(@NonNull Context context) {
        this(new SharedPreferencesStorage(
                context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        ));
    }

    TravelDepartureHelper(@NonNull Storage storage) {
        this.storage = storage;
    }

    public static final class ProgressSummary {
        public final int completedCount;
        public final int totalCount;
        public final int progressPercent;
        public final boolean isAllCompleted;

        public ProgressSummary(int completedCount, int totalCount, int progressPercent, boolean isAllCompleted) {
            this.completedCount = completedCount;
            this.totalCount = totalCount;
            this.progressPercent = progressPercent;
            this.isAllCompleted = isAllCompleted;
        }
    }

    @NonNull
    public static String buildStopKey(@Nullable TourTravelAttractionResult attraction) {
        if (attraction == null) {
            return "";
        }
        if (attraction.getId() > 0) {
            return "id:" + attraction.getId();
        }
        String name = normalizeKeySegment(attraction.getAttractionName());
        String address = normalizeKeySegment(attraction.getAddress());
        String coords = hasValidCoordinates(attraction)
                ? String.format(Locale.US, "%.4f,%.4f", attraction.getLatitude(), attraction.getLongitude())
                : "";
        if (!name.isEmpty() || !address.isEmpty() || !coords.isEmpty()) {
            return "stop:" + name + "|" + address + "|" + coords;
        }
        return "sort:" + attraction.getSortOrder();
    }

    public static boolean hasValidCoordinates(@Nullable TourTravelAttractionResult attraction) {
        if (attraction == null) {
            return false;
        }
        return isValidCoordinatePair(attraction.getLatitude(), attraction.getLongitude());
    }

    public static boolean isValidCoordinatePair(@Nullable Double latitude, @Nullable Double longitude) {
        if (latitude == null || longitude == null) {
            return false;
        }
        double lat = latitude;
        double lng = longitude;
        if (Double.isNaN(lat) || Double.isInfinite(lat) || Double.isNaN(lng) || Double.isInfinite(lng)) {
            return false;
        }
        if (lat < -90.0 || lat > 90.0 || lng < -180.0 || lng > 180.0) {
            return false;
        }
        return Math.abs(lat) >= 1e-6 || Math.abs(lng) >= 1e-6;
    }

    public static int countStopsWithCoordinates(@Nullable List<TourTravelAttractionResult> stops) {
        if (stops == null || stops.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (TourTravelAttractionResult stop : stops) {
            if (hasValidCoordinates(stop)) {
                count++;
            }
        }
        return count;
    }

    public static double haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double radLat1 = Math.toRadians(lat1);
        double radLat2 = Math.toRadians(lat2);
        double sinLat = Math.sin(dLat / 2.0);
        double sinLng = Math.sin(dLng / 2.0);
        double a = sinLat * sinLat + Math.cos(radLat1) * Math.cos(radLat2) * sinLng * sinLng;
        double clampedA = Math.max(0.0, Math.min(1.0, a));
        double c = 2.0 * Math.atan2(Math.sqrt(clampedA), Math.sqrt(1.0 - clampedA));
        return EARTH_RADIUS_METERS * c;
    }

    @NonNull
    public Set<String> getCheckedStopKeys(int planId) {
        if (planId <= 0) {
            return new LinkedHashSet<>();
        }
        return new LinkedHashSet<>(readStringList(KEY_CHECKED_PREFIX + planId));
    }

    public boolean isStopChecked(int planId, @Nullable String stopKey) {
        if (planId <= 0 || isBlank(stopKey)) {
            return false;
        }
        return getCheckedStopKeys(planId).contains(stopKey.trim());
    }

    public boolean isStopChecked(int planId, @Nullable TourTravelAttractionResult stop) {
        return isStopChecked(planId, buildStopKey(stop));
    }

    public boolean setStopChecked(int planId, @Nullable String stopKey, boolean checked) {
        if (planId <= 0 || isBlank(stopKey)) {
            return false;
        }
        String normalizedKey = stopKey.trim();
        Set<String> checkedKeys = getCheckedStopKeys(planId);
        if (checked) {
            checkedKeys.add(normalizedKey);
        } else {
            checkedKeys.remove(normalizedKey);
        }
        if (checkedKeys.isEmpty()) {
            storage.remove(KEY_CHECKED_PREFIX + planId);
        } else {
            writeStringList(KEY_CHECKED_PREFIX + planId, new ArrayList<>(checkedKeys));
        }
        return checked;
    }

    public boolean toggleStopChecked(int planId, @Nullable String stopKey) {
        if (planId <= 0 || isBlank(stopKey)) {
            return false;
        }
        boolean nextState = !isStopChecked(planId, stopKey);
        return setStopChecked(planId, stopKey, nextState);
    }

    public boolean toggleStopChecked(int planId, @Nullable TourTravelAttractionResult stop) {
        return toggleStopChecked(planId, buildStopKey(stop));
    }

    public void clearCheckedStops(int planId) {
        if (planId <= 0) {
            return;
        }
        storage.remove(KEY_CHECKED_PREFIX + planId);
    }

    @NonNull
    public ProgressSummary calculateProgress(
            int planId,
            @Nullable List<TourTravelAttractionResult> stops
    ) {
        return calculateProgress(stops, getCheckedStopKeys(planId));
    }

    @NonNull
    public static ProgressSummary calculateProgress(
            @Nullable List<TourTravelAttractionResult> stops,
            @Nullable Set<String> checkedKeys
    ) {
        List<TourTravelAttractionResult> validStops = filterNonNull(stops);
        int totalCount = validStops.size();
        if (totalCount == 0) {
            return new ProgressSummary(0, 0, 0, false);
        }
        if (checkedKeys == null || checkedKeys.isEmpty()) {
            return new ProgressSummary(0, totalCount, 0, false);
        }
        int completedCount = 0;
        for (TourTravelAttractionResult stop : validStops) {
            String key = buildStopKey(stop);
            if (!key.isEmpty() && checkedKeys.contains(key)) {
                completedCount++;
            }
        }
        int percent = Math.max(0, Math.min(100, Math.round((completedCount * 100f) / totalCount)));
        boolean allCompleted = completedCount >= totalCount;
        return new ProgressSummary(completedCount, totalCount, percent, allCompleted);
    }

    @NonNull
    public List<String> getSavedStopOrder(int planId) {
        if (planId <= 0) {
            return new ArrayList<>();
        }
        return readStringList(KEY_ORDER_PREFIX + planId);
    }

    public boolean hasCustomOrder(int planId) {
        return !getSavedStopOrder(planId).isEmpty();
    }

    public void saveStopOrder(int planId, @Nullable List<TourTravelAttractionResult> orderedStops) {
        if (planId <= 0) {
            return;
        }
        List<TourTravelAttractionResult> validStops = filterNonNull(orderedStops);
        if (validStops.isEmpty()) {
            resetStopOrder(planId);
            return;
        }
        List<String> keys = new ArrayList<>(validStops.size());
        for (TourTravelAttractionResult stop : validStops) {
            String key = buildStopKey(stop);
            if (!key.isEmpty()) {
                keys.add(key);
            }
        }
        saveStopOrderKeys(planId, keys);
    }

    public void saveStopOrderKeys(int planId, @Nullable List<String> orderedKeys) {
        if (planId <= 0) {
            return;
        }
        List<String> cleaned = new ArrayList<>();
        if (orderedKeys != null) {
            for (String key : orderedKeys) {
                if (!isBlank(key)) {
                    cleaned.add(key.trim());
                }
            }
        }
        if (cleaned.isEmpty()) {
            resetStopOrder(planId);
        } else {
            writeStringList(KEY_ORDER_PREFIX + planId, cleaned);
        }
    }

    public void resetStopOrder(int planId) {
        if (planId <= 0) {
            return;
        }
        storage.remove(KEY_ORDER_PREFIX + planId);
    }

    @NonNull
    public List<TourTravelAttractionResult> applySavedOrder(
            int planId,
            @Nullable List<TourTravelAttractionResult> rawStops
    ) {
        List<TourTravelAttractionResult> validStops = filterNonNull(rawStops);
        if (validStops.size() <= 1 || planId <= 0) {
            return validStops;
        }
        List<String> savedKeys = getSavedStopOrder(planId);
        if (savedKeys.isEmpty()) {
            return validStops;
        }
        boolean[] used = new boolean[validStops.size()];
        List<TourTravelAttractionResult> reordered = new ArrayList<>(validStops.size());
        for (String savedKey : savedKeys) {
            for (int i = 0; i < validStops.size(); i++) {
                if (used[i]) {
                    continue;
                }
                if (savedKey.equals(buildStopKey(validStops.get(i)))) {
                    reordered.add(validStops.get(i));
                    used[i] = true;
                    break;
                }
            }
        }
        for (int i = 0; i < validStops.size(); i++) {
            if (!used[i]) {
                reordered.add(validStops.get(i));
            }
        }
        return reordered;
    }

    @NonNull
    public static <T> List<T> moveStop(@Nullable List<T> stops, int fromIndex, int delta) {
        List<T> result = new ArrayList<>();
        if (stops == null || stops.isEmpty()) {
            return result;
        }
        for (T item : stops) {
            if (item != null) {
                result.add(item);
            }
        }
        int size = result.size();
        if (size <= 1 || fromIndex < 0 || fromIndex >= size || delta == 0) {
            return result;
        }
        int targetIndex = Math.max(0, Math.min(size - 1, fromIndex + delta));
        if (targetIndex == fromIndex) {
            return result;
        }
        if (Math.abs(targetIndex - fromIndex) == 1) {
            Collections.swap(result, fromIndex, targetIndex);
        } else {
            T moved = result.remove(fromIndex);
            result.add(targetIndex, moved);
        }
        return result;
    }

    @NonNull
    public List<TourTravelAttractionResult> moveStopUp(
            int planId,
            @Nullable List<TourTravelAttractionResult> currentStops,
            int index
    ) {
        List<TourTravelAttractionResult> validStops = filterNonNull(currentStops);
        if (index <= 0 || index >= validStops.size()) {
            return validStops;
        }
        List<TourTravelAttractionResult> updated = moveStop(validStops, index, -1);
        saveStopOrder(planId, updated);
        return updated;
    }

    @NonNull
    public List<TourTravelAttractionResult> moveStopDown(
            int planId,
            @Nullable List<TourTravelAttractionResult> currentStops,
            int index
    ) {
        List<TourTravelAttractionResult> validStops = filterNonNull(currentStops);
        if (index < 0 || index >= validStops.size() - 1) {
            return validStops;
        }
        List<TourTravelAttractionResult> updated = moveStop(validStops, index, 1);
        saveStopOrder(planId, updated);
        return updated;
    }

    /**
     * Greedy nearest-neighbor ordering using Haversine distance when >= 2 stops
     * have valid coordinates. Stops without valid coordinates are preserved in their
     * original relative order and appended at the end.
     */
    @NonNull
    public static List<TourTravelAttractionResult> sortStopsByNearestDistance(
            @Nullable List<TourTravelAttractionResult> stops
    ) {
        return sortStopsByNearestDistance(stops, null, null);
    }

    @NonNull
    public static List<TourTravelAttractionResult> sortStopsByNearestDistance(
            @Nullable List<TourTravelAttractionResult> stops,
            @Nullable Double startLatitude,
            @Nullable Double startLongitude
    ) {
        List<TourTravelAttractionResult> validStops = filterNonNull(stops);
        if (validStops.size() <= 1) {
            return validStops;
        }

        List<TourTravelAttractionResult> withCoords = new ArrayList<>();
        List<TourTravelAttractionResult> withoutCoords = new ArrayList<>();
        for (TourTravelAttractionResult stop : validStops) {
            if (hasValidCoordinates(stop)) {
                withCoords.add(stop);
            } else {
                withoutCoords.add(stop);
            }
        }

        if (withCoords.size() < 2) {
            return validStops;
        }

        int coordCount = withCoords.size();
        boolean[] visited = new boolean[coordCount];
        List<TourTravelAttractionResult> ordered = new ArrayList<>(validStops.size());

        int currentIdx = 0;
        if (isValidCoordinatePair(startLatitude, startLongitude)) {
            double bestStartDist = Double.MAX_VALUE;
            for (int i = 0; i < coordCount; i++) {
                TourTravelAttractionResult candidate = withCoords.get(i);
                double dist = haversineMeters(
                        startLatitude,
                        startLongitude,
                        candidate.getLatitude(),
                        candidate.getLongitude()
                );
                if (dist < bestStartDist) {
                    bestStartDist = dist;
                    currentIdx = i;
                }
            }
        }

        visited[currentIdx] = true;
        TourTravelAttractionResult current = withCoords.get(currentIdx);
        ordered.add(current);

        for (int step = 1; step < coordCount; step++) {
            int nearestIdx = -1;
            double nearestDist = Double.MAX_VALUE;
            for (int i = 0; i < coordCount; i++) {
                if (visited[i]) {
                    continue;
                }
                TourTravelAttractionResult candidate = withCoords.get(i);
                double dist = haversineMeters(
                        current.getLatitude(),
                        current.getLongitude(),
                        candidate.getLatitude(),
                        candidate.getLongitude()
                );
                if (dist < nearestDist) {
                    nearestDist = dist;
                    nearestIdx = i;
                }
            }
            if (nearestIdx < 0) {
                break;
            }
            visited[nearestIdx] = true;
            current = withCoords.get(nearestIdx);
            ordered.add(current);
        }

        ordered.addAll(withoutCoords);
        return ordered;
    }

    @NonNull
    public List<TourTravelAttractionResult> sortAndSaveNearestOrder(
            int planId,
            @Nullable List<TourTravelAttractionResult> stops
    ) {
        List<TourTravelAttractionResult> validStops = filterNonNull(stops);
        if (countStopsWithCoordinates(validStops) < 2) {
            return validStops;
        }
        List<TourTravelAttractionResult> sorted = sortStopsByNearestDistance(validStops);
        saveStopOrder(planId, sorted);
        return sorted;
    }

    @NonNull
    private static List<TourTravelAttractionResult> filterNonNull(
            @Nullable List<TourTravelAttractionResult> stops
    ) {
        List<TourTravelAttractionResult> result = new ArrayList<>();
        if (stops != null) {
            for (TourTravelAttractionResult stop : stops) {
                if (stop != null) {
                    result.add(stop);
                }
            }
        }
        return result;
    }

    @NonNull
    private List<String> readStringList(@NonNull String key) {
        List<String> result = new ArrayList<>();
        String raw = storage.getString(key);
        if (isBlank(raw)) {
            return result;
        }
        try {
            JsonElement parsed = JsonParser.parseString(raw);
            if (parsed != null && parsed.isJsonArray()) {
                JsonArray array = parsed.getAsJsonArray();
                for (JsonElement element : array) {
                    if (element != null && element.isJsonPrimitive()) {
                        String val = element.getAsString();
                        if (!isBlank(val)) {
                            result.add(val.trim());
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // Ignore corrupted local preference data and fall back cleanly.
        }
        return result;
    }

    private void writeStringList(@NonNull String key, @NonNull List<String> values) {
        JsonArray array = new JsonArray();
        for (String value : values) {
            if (!isBlank(value)) {
                array.add(value.trim());
            }
        }
        storage.putString(key, GSON.toJson(array));
    }

    @NonNull
    private static String normalizeKeySegment(@Nullable String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }

    interface Storage {
        @Nullable
        String getString(@NonNull String key);

        void putString(@NonNull String key, @Nullable String value);

        void remove(@NonNull String key);
    }

    private static final class SharedPreferencesStorage implements Storage {
        private final SharedPreferences preferences;

        private SharedPreferencesStorage(@NonNull SharedPreferences preferences) {
            this.preferences = preferences;
        }

        @Override
        @Nullable
        public String getString(@NonNull String key) {
            return preferences.getString(key, "");
        }

        @Override
        public void putString(@NonNull String key, @Nullable String value) {
            preferences.edit().putString(key, value == null ? "" : value).apply();
        }

        @Override
        public void remove(@NonNull String key) {
            preferences.edit().remove(key).apply();
        }
    }
}
