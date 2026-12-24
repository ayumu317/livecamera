package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import org.junit.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class ShareIntentHelperTest {

    @Test
    public void normalizeQuickLaunchTargetAcceptsKnownTargetsOnly() {
        assertEquals("camera", ShareIntentHelper.normalizeQuickLaunchTarget("  CAMERA "));
        assertEquals("diary", ShareIntentHelper.normalizeQuickLaunchTarget("diary"));
        assertEquals("agent", ShareIntentHelper.normalizeQuickLaunchTarget("Agent"));
        assertEquals("travel_plan", ShareIntentHelper.normalizeQuickLaunchTarget("travel_plan"));
        assertEquals("", ShareIntentHelper.normalizeQuickLaunchTarget("unknown"));
        assertEquals("", ShareIntentHelper.normalizeQuickLaunchTarget(null));
    }

    @Test
    public void mimeChecksClassifyImageAndTextAccurately() {
        assertTrue(ShareIntentHelper.isShareImageMime("image/jpeg"));
        assertTrue(ShareIntentHelper.isShareImageMime("IMAGE/PNG"));
        assertTrue(ShareIntentHelper.isShareImageMime("*/*"));
        assertFalse(ShareIntentHelper.isShareImageMime("text/plain"));
        assertFalse(ShareIntentHelper.isShareImageMime(null));

        assertTrue(ShareIntentHelper.isShareTextMime("text/plain"));
        assertTrue(ShareIntentHelper.isShareTextMime("TEXT/HTML"));
        assertFalse(ShareIntentHelper.isShareTextMime("image/webp"));
        assertFalse(ShareIntentHelper.isShareTextMime(null));
    }

    @Test
    public void buildSharedTextAgentPromptCombinesSubjectAndTruncatesLongInput() {
        assertEquals("", ShareIntentHelper.buildSharedTextAgentPrompt("  ", null));

        String combined = ShareIntentHelper.buildSharedTextAgentPrompt(
                "台场巡礼笔记",
                "https://www.anitabi.cn/map?bangumiId=296659"
        );
        assertTrue(combined.contains("台场巡礼笔记"));
        assertTrue(combined.contains("https://www.anitabi.cn/map?bangumiId=296659"));

        String deduped = ShareIntentHelper.buildSharedTextAgentPrompt(
                "镰仓高校前",
                "镰仓高校前江之电打卡攻略"
        );
        assertEquals(
                deduped.indexOf("镰仓高校前"),
                deduped.lastIndexOf("镰仓高校前")
        );

        StringBuilder veryLong = new StringBuilder();
        for (int i = 0; i < 1500; i++) {
            veryLong.append('A');
        }
        String truncated = ShareIntentHelper.buildSharedTextAgentPrompt(null, veryLong.toString());
        assertTrue(truncated.endsWith("…"));
        assertTrue(truncated.length() < 1300);
    }

    @Test
    public void preferenceDefaultsAndUpdatesWork() {
        InMemoryPrefs prefs = new InMemoryPrefs();
        assertFalse(ShareIntentHelper.isAutoIdentifyOnShareEnabled(prefs));
        assertTrue(ShareIntentHelper.isRecentScreenshotBannerEnabled(prefs));

        ShareIntentHelper.setAutoIdentifyOnShareEnabled(prefs, true);
        ShareIntentHelper.setRecentScreenshotBannerEnabled(prefs, false);

        assertTrue(ShareIntentHelper.isAutoIdentifyOnShareEnabled(prefs));
        assertFalse(ShareIntentHelper.isRecentScreenshotBannerEnabled(prefs));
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
