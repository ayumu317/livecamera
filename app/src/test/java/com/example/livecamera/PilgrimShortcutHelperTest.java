package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import org.junit.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class PilgrimShortcutHelperTest {

    @Test
    public void labelFormattersTruncateAndIncludeProgress() {
        assertEquals("继续行程", PilgrimShortcutHelper.formatShortPlanLabel("   "));
        assertEquals("台场巡礼路线", PilgrimShortcutHelper.formatShortPlanLabel("台场巡礼路线"));
        assertEquals("虹咲学园台场全线…", PilgrimShortcutHelper.formatShortPlanLabel("虹咲学园台场全线圣地巡礼"));

        assertEquals(
                "继续行程 · 台场巡礼 (3/6)",
                PilgrimShortcutHelper.formatLongPlanLabel("台场巡礼", 3, 6)
        );
        assertEquals(
                "继续行程 · 台场巡礼 (6/6)",
                PilgrimShortcutHelper.formatLongPlanLabel("台场巡礼", 9, 6)
        );
        assertEquals(
                "继续行程 · 镰仓一日游",
                PilgrimShortcutHelper.formatLongPlanLabel("镰仓一日游", 0, 0)
        );
        assertEquals("pinned_travel_plan_42", PilgrimShortcutHelper.buildPinnedShortcutId(42));
    }

    @Test
    public void saveAndLoadActivePlanSnapshotRoundTrip() {
        InMemoryPrefs prefs = new InMemoryPrefs();
        assertNull(PilgrimShortcutHelper.loadActivePlanSnapshot(prefs));

        PilgrimShortcutHelper.ActivePlanSnapshot invalid = new PilgrimShortcutHelper.ActivePlanSnapshot(
                0, "无ID路线", "下一站", 1, 3, 1_750_000_000_000L
        );
        assertFalse(invalid.isValid());
        PilgrimShortcutHelper.saveActivePlanSnapshot(prefs, invalid);
        assertNull(PilgrimShortcutHelper.loadActivePlanSnapshot(prefs));

        PilgrimShortcutHelper.ActivePlanSnapshot valid = new PilgrimShortcutHelper.ActivePlanSnapshot(
                18,
                "  台场巡礼路线 ",
                " DiverCity 东京 ",
                3,
                6,
                1_750_000_000_000L
        );
        assertTrue(valid.isValid());
        PilgrimShortcutHelper.saveActivePlanSnapshot(prefs, valid);

        PilgrimShortcutHelper.ActivePlanSnapshot loaded = PilgrimShortcutHelper.loadActivePlanSnapshot(prefs);
        assertNotNull(loaded);
        assertEquals(18, loaded.planId);
        assertEquals("台场巡礼路线", loaded.planName);
        assertEquals("DiverCity 东京", loaded.nextStopName);
        assertEquals(3, loaded.checkedCount);
        assertEquals(6, loaded.totalCount);
        assertEquals(1_750_000_000_000L, loaded.updatedMs);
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
