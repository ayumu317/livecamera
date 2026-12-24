package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import com.google.gson.Gson;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class DepartureNotificationHelperTest {

    @Test
    public void buildNotificationTitleFormatsProgressAndFallbacks() {
        assertEquals(
                "湘南海岸巡礼 (2/5)",
                DepartureNotificationHelper.buildNotificationTitle("  湘南海岸巡礼 ", 2, 5)
        );
        assertEquals(
                "湘南海岸巡礼 (5/5)",
                DepartureNotificationHelper.buildNotificationTitle("湘南海岸巡礼", 9, 5)
        );
        assertEquals(
                "湘南海岸巡礼 (0/4)",
                DepartureNotificationHelper.buildNotificationTitle("湘南海岸巡礼", -2, 4)
        );
        assertEquals(
                "巡礼行程 (1/3)",
                DepartureNotificationHelper.buildNotificationTitle("   ", 1, 3)
        );
        assertEquals(
                "京都巡礼",
                DepartureNotificationHelper.buildNotificationTitle("京都巡礼", 0, 0)
        );
    }

    @Test
    public void buildNotificationContentHandlesNextStopAndCompletionState() {
        DepartureNotificationHelper.StopEntry withAddress = new DepartureNotificationHelper.StopEntry(
                "id:1", "镰仓高校前站", "神奈川县镰仓市", 35.3067, 139.5005, true
        );
        assertEquals(
                "下一站：镰仓高校前站 · 神奈川县镰仓市",
                DepartureNotificationHelper.buildNotificationContent(withAddress, false)
        );

        DepartureNotificationHelper.StopEntry nameOnly = new DepartureNotificationHelper.StopEntry(
                "id:2", "江之岛弁财天仲见世通", "", 0.0, 0.0, false
        );
        assertEquals(
                "下一站：江之岛弁财天仲见世通",
                DepartureNotificationHelper.buildNotificationContent(nameOnly, false)
        );

        DepartureNotificationHelper.StopEntry duplicateAddress = new DepartureNotificationHelper.StopEntry(
                "id:3", "下北泽 SHELTER", "下北泽 SHELTER", 0.0, 0.0, false
        );
        assertEquals(
                "下一站：下北泽 SHELTER",
                DepartureNotificationHelper.buildNotificationContent(duplicateAddress, false)
        );

        assertEquals(
                "✓ 行程全部打卡完成",
                DepartureNotificationHelper.buildNotificationContent(withAddress, true)
        );
        assertEquals(
                "✓ 行程全部打卡完成",
                DepartureNotificationHelper.buildNotificationContent(null, true)
        );
        assertEquals(
                "点击查看当前巡礼路线与站点清单",
                DepartureNotificationHelper.buildNotificationContent(null, false)
        );
    }

    @Test
    public void findNextUncheckedStopReturnsFirstUncheckedInOrder() {
        DepartureNotificationHelper.StopEntry s1 = new DepartureNotificationHelper.StopEntry(
                "id:10", "第一站", "地址1", 35.1, 139.1, true
        );
        DepartureNotificationHelper.StopEntry s2 = new DepartureNotificationHelper.StopEntry(
                "id:20", "第二站", "地址2", 35.2, 139.2, true
        );
        DepartureNotificationHelper.StopEntry s3 = new DepartureNotificationHelper.StopEntry(
                "id:30", "第三站", "地址3", 35.3, 139.3, true
        );
        List<DepartureNotificationHelper.StopEntry> stops = Arrays.asList(s1, s2, s3);

        DepartureNotificationHelper.StopEntry first =
                DepartureNotificationHelper.findNextUncheckedStop(stops, Collections.emptySet());
        assertNotNull(first);
        assertEquals("id:10", first.stopKey);

        Set<String> checked = new HashSet<>(Collections.singletonList("id:10"));
        DepartureNotificationHelper.StopEntry second =
                DepartureNotificationHelper.findNextUncheckedStop(stops, checked);
        assertNotNull(second);
        assertEquals("id:20", second.stopKey);

        checked.add("id:20");
        checked.add("id:30");
        assertNull(DepartureNotificationHelper.findNextUncheckedStop(stops, checked));
        assertNull(DepartureNotificationHelper.findNextUncheckedStop(null, checked));
        assertEquals(3, DepartureNotificationHelper.countCheckedStops(stops, checked));
    }

    @Test
    public void buildGeoNavigationUriSupportsCoordinatesAndFallbackQueries() {
        DepartureNotificationHelper.StopEntry withCoords = new DepartureNotificationHelper.StopEntry(
                "id:1", "Kamakura High School", "Kamakura", 35.306700, 139.500500, true
        );
        String coordUri = DepartureNotificationHelper.buildGeoNavigationUri(withCoords);
        assertEquals(
                "geo:35.306700,139.500500?q=35.306700,139.500500(Kamakura%20High%20School)",
                coordUri
        );

        DepartureNotificationHelper.StopEntry noCoords = new DepartureNotificationHelper.StopEntry(
                "id:2", "宇治桥", "京都府宇治市", 0.0, 0.0, false
        );
        String queryUri = DepartureNotificationHelper.buildGeoNavigationUri(noCoords);
        assertTrue(queryUri.startsWith("geo:0,0?q="));
        assertFalse(queryUri.contains(" "));

        DepartureNotificationHelper.StopEntry blankStop = new DepartureNotificationHelper.StopEntry(
                "id:3", "  ", "  ", 0.0, 0.0, false
        );
        assertEquals("", DepartureNotificationHelper.buildGeoNavigationUri(blankStop));
        assertEquals("", DepartureNotificationHelper.buildGeoNavigationUri(null));
    }

    @Test
    public void stopEntryRejectsInvalidCoordinates() {
        DepartureNotificationHelper.StopEntry zeroCoords = new DepartureNotificationHelper.StopEntry(
                "id:1", "零坐标点", "地址", 0.0, 0.0, true
        );
        assertFalse(zeroCoords.hasCoords);

        DepartureNotificationHelper.StopEntry outOfRange = new DepartureNotificationHelper.StopEntry(
                "id:2", "越界点", "地址", 95.0, 139.5, true
        );
        assertFalse(outOfRange.hasCoords);

        DepartureNotificationHelper.StopEntry nanCoords = new DepartureNotificationHelper.StopEntry(
                "id:3", "NaN点", "地址", Double.NaN, 139.5, true
        );
        assertFalse(nanCoords.hasCoords);
    }

    @Test
    public void saveAndLoadPlanStopsSnapshotRoundTrip() {
        InMemoryPrefs prefs = new InMemoryPrefs();
        assertEquals(0, DepartureNotificationHelper.getSavedCompanionPlanId(prefs));
        assertEquals("", DepartureNotificationHelper.getSavedCompanionPlanName(prefs));
        assertTrue(DepartureNotificationHelper.loadSavedPlanStops(prefs).isEmpty());

        List<DepartureNotificationHelper.StopEntry> stops = Arrays.asList(
                new DepartureNotificationHelper.StopEntry(
                        "id:101", "镰仓高校前", "神奈川县镰仓市", 35.3067, 139.5005, true
                ),
                new DepartureNotificationHelper.StopEntry(
                        "id:102", "江之岛展望灯台", "神奈川县藤泽市", 35.2999, 139.4783, true
                ),
                new DepartureNotificationHelper.StopEntry(
                        "sort:3", "待定机位", "", 0.0, 0.0, false
                )
        );

        // Invalid planId is ignored
        DepartureNotificationHelper.savePlanStopsSnapshot(prefs, 0, "无效路线", stops);
        assertEquals(0, DepartureNotificationHelper.getSavedCompanionPlanId(prefs));

        // Valid planId persists even before companion notification is enabled
        DepartureNotificationHelper.savePlanStopsSnapshot(prefs, 42, "  湘南一日巡礼 ", stops);
        assertEquals(42, DepartureNotificationHelper.getSavedCompanionPlanId(prefs));
        assertEquals("湘南一日巡礼", DepartureNotificationHelper.getSavedCompanionPlanName(prefs));
        assertFalse(DepartureNotificationHelper.isCompanionActive(prefs));
        assertFalse(DepartureNotificationHelper.isCompanionActiveForPlan(prefs, 42));

        List<DepartureNotificationHelper.StopEntry> loaded =
                DepartureNotificationHelper.loadSavedPlanStops(prefs);
        assertEquals(3, loaded.size());
        assertEquals("id:101", loaded.get(0).stopKey);
        assertEquals("镰仓高校前", loaded.get(0).name);
        assertEquals("神奈川县镰仓市", loaded.get(0).address);
        assertTrue(loaded.get(0).hasCoords);
        assertEquals(35.3067, loaded.get(0).latitude, 1e-6);
        assertEquals(139.5005, loaded.get(0).longitude, 1e-6);
        assertFalse(loaded.get(2).hasCoords);

        // Corrupted JSON recovers cleanly
        prefs.edit().putString("departure_companion_saved_stops_json", "{corrupted").apply();
        assertTrue(DepartureNotificationHelper.loadSavedPlanStops(prefs).isEmpty());
    }

    @Test
    public void fromAttractionsMapsKeysAndCoordinatesCleanly() {
        Gson gson = new Gson();
        TourTravelAttractionResult a1 = gson.fromJson(
                "{\"id\":88,\"attraction_name\":\"须贺神社\",\"address\":\"东京都新宿区\",\"latitude\":35.6852,\"longitude\":139.7224,\"sort_order\":1}",
                TourTravelAttractionResult.class
        );
        TourTravelAttractionResult a2 = gson.fromJson(
                "{\"id\":0,\"attraction_name\":\"信浓町人行天桥\",\"address\":\"新宿区\",\"sort_order\":2}",
                TourTravelAttractionResult.class
        );

        List<DepartureNotificationHelper.StopEntry> entries =
                DepartureNotificationHelper.fromAttractions(Arrays.asList(a1, null, a2));
        assertEquals(2, entries.size());
        assertEquals("id:88", entries.get(0).stopKey);
        assertEquals("须贺神社", entries.get(0).name);
        assertTrue(entries.get(0).hasCoords);
        assertEquals(35.6852, entries.get(0).latitude, 1e-6);
        assertFalse(entries.get(1).hasCoords);
        assertTrue(entries.get(1).stopKey.startsWith("stop:"));
    }

    @Test
    public void hasNotificationPermissionReturnsFalseForNullContext() {
        assertFalse(DepartureNotificationHelper.hasNotificationPermission(null));
    }

    private static final class InMemoryPrefs implements SharedPreferences {
        private final Map<String, Object> values = new HashMap<>();

        @Override public Map<String, ?> getAll() { return new HashMap<>(values); }
        @Nullable @Override public String getString(String key, @Nullable String defValue) {
            Object v = values.get(key);
            return v instanceof String ? (String) v : defValue;
        }
        @Nullable @Override public Set<String> getStringSet(String key, @Nullable Set<String> defValues) {
            return defValues == null ? Collections.emptySet() : defValues;
        }
        @Override public int getInt(String key, int defValue) {
            Object v = values.get(key);
            return v instanceof Integer ? (Integer) v : defValue;
        }
        @Override public long getLong(String key, long defValue) {
            Object v = values.get(key);
            return v instanceof Long ? (Long) v : defValue;
        }
        @Override public float getFloat(String key, float defValue) {
            Object v = values.get(key);
            return v instanceof Float ? (Float) v : defValue;
        }
        @Override public boolean getBoolean(String key, boolean defValue) {
            Object v = values.get(key);
            return v instanceof Boolean ? (Boolean) v : defValue;
        }
        @Override public boolean contains(String key) { return values.containsKey(key); }
        @Override public Editor edit() { return new InMemoryEditor(values); }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
    }

    private static final class InMemoryEditor implements SharedPreferences.Editor {
        private final Map<String, Object> target;
        private final Map<String, Object> staged = new HashMap<>();

        InMemoryEditor(Map<String, Object> target) { this.target = target; }

        @Override public SharedPreferences.Editor putString(String key, @Nullable String value) { staged.put(key, value); return this; }
        @Override public SharedPreferences.Editor putStringSet(String key, @Nullable Set<String> values) { staged.put(key, values); return this; }
        @Override public SharedPreferences.Editor putInt(String key, int value) { staged.put(key, value); return this; }
        @Override public SharedPreferences.Editor putLong(String key, long value) { staged.put(key, value); return this; }
        @Override public SharedPreferences.Editor putFloat(String key, float value) { staged.put(key, value); return this; }
        @Override public SharedPreferences.Editor putBoolean(String key, boolean value) { staged.put(key, value); return this; }
        @Override public SharedPreferences.Editor remove(String key) { staged.remove(key); target.remove(key); return this; }
        @Override public SharedPreferences.Editor clear() { staged.clear(); target.clear(); return this; }
        @Override public boolean commit() { target.putAll(staged); return true; }
        @Override public void apply() { commit(); }
    }
}
