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
import java.util.TimeZone;

public class RecentRecognitionHelperTest {

    @Test
    public void saveLoadAndClearRoundTripPreservesSnapshot() {
        InMemorySharedPreferences prefs = new InMemorySharedPreferences();
        RecentRecognitionHelper.Snapshot snapshot = new RecentRecognitionHelper.Snapshot(
                "content://media/external/images/media/42",
                "  灌篮高手  ",
                " 镰仓高校前站 ",
                " 铁道口与海面交汇的经典片头机位 ",
                "anime",
                1_750_000_000_000L
        );

        assertTrue(RecentRecognitionHelper.save(prefs, snapshot));

        RecentRecognitionHelper.Snapshot loaded = RecentRecognitionHelper.load(prefs);
        assertNotNull(loaded);
        assertEquals("content://media/external/images/media/42", loaded.photoUri);
        assertEquals("灌篮高手", loaded.title);
        assertEquals("镰仓高校前站", loaded.locationName);
        assertEquals("铁道口与海面交汇的经典片头机位", loaded.commentarySummary);
        assertEquals("ANIME", loaded.identifyMode);
        assertEquals(1_750_000_000_000L, loaded.timestampMs);

        RecentRecognitionHelper.clear(prefs);
        assertNull(RecentRecognitionHelper.load(prefs));
    }

    @Test
    public void saveRejectsNullOrEmptyDisplayContent() {
        InMemorySharedPreferences prefs = new InMemorySharedPreferences();

        assertFalse(RecentRecognitionHelper.save((SharedPreferences) null, null));
        assertFalse(RecentRecognitionHelper.save(prefs, null));
        assertFalse(RecentRecognitionHelper.save(prefs, new RecentRecognitionHelper.Snapshot(
                "content://photo/1", "   ", "\t", "仅解说无标题地点", "AUTO", 1_750_000_000_000L
        )));
        assertNull(RecentRecognitionHelper.load(prefs));
    }

    @Test
    public void loadHandlesEmptyAndCorruptedStorageSafely() {
        assertNull(RecentRecognitionHelper.load((SharedPreferences) null));

        InMemorySharedPreferences prefs = new InMemorySharedPreferences();
        assertNull(RecentRecognitionHelper.load(prefs));

        prefs.putRaw(RecentRecognitionHelper.KEY_SNAPSHOT, "");
        assertNull(RecentRecognitionHelper.load(prefs));

        prefs.putRaw(RecentRecognitionHelper.KEY_SNAPSHOT, "{not-valid-json");
        assertNull(RecentRecognitionHelper.load(prefs));

        prefs.putRaw(RecentRecognitionHelper.KEY_SNAPSHOT, "[\"array-instead-of-object\"]");
        assertNull(RecentRecognitionHelper.load(prefs));

        prefs.putRaw(RecentRecognitionHelper.KEY_SNAPSHOT,
                "{\"title\":\"西湖\",\"location_name\":\"杭州\",\"timestamp_ms\":0}");
        assertNull(RecentRecognitionHelper.load(prefs));

        prefs.putRaw(RecentRecognitionHelper.KEY_SNAPSHOT,
                "{\"title\":\"   \",\"location_name\":\"\",\"timestamp_ms\":1750000000000}");
        assertNull(RecentRecognitionHelper.load(prefs));

        prefs.putRaw(RecentRecognitionHelper.KEY_SNAPSHOT,
                "{\"title\":\"西湖\",\"location_name\":\"杭州\",\"timestamp_ms\":\"bad_number\"}");
        assertNull(RecentRecognitionHelper.load(prefs));
    }

    @Test
    public void formatRelativeTimeCoversAllChineseRanges() {
        TimeZone utc = TimeZone.getTimeZone("UTC");
        // 2026-07-15T12:00:00Z
        long nowMs = 1_784_116_800_000L;

        assertEquals("", RecentRecognitionHelper.formatRelativeTime(0L, nowMs, utc));
        assertEquals("", RecentRecognitionHelper.formatRelativeTime(-500L, nowMs, utc));
        assertEquals("刚刚", RecentRecognitionHelper.formatRelativeTime(nowMs + 5_000L, nowMs, utc));
        assertEquals("刚刚", RecentRecognitionHelper.formatRelativeTime(nowMs - 30_000L, nowMs, utc));
        assertEquals("1 分钟前", RecentRecognitionHelper.formatRelativeTime(nowMs - 60_000L, nowMs, utc));
        assertEquals("45 分钟前", RecentRecognitionHelper.formatRelativeTime(nowMs - 45L * 60_000L, nowMs, utc));
        assertEquals("1 小时前", RecentRecognitionHelper.formatRelativeTime(nowMs - 60L * 60_000L, nowMs, utc));
        assertEquals("23 小时前", RecentRecognitionHelper.formatRelativeTime(nowMs - 23L * 3_600_000L, nowMs, utc));
        assertEquals("昨天", RecentRecognitionHelper.formatRelativeTime(nowMs - 24L * 3_600_000L, nowMs, utc));
        assertEquals("昨天", RecentRecognitionHelper.formatRelativeTime(nowMs - 47L * 3_600_000L, nowMs, utc));
        // 3 days earlier -> 2026-07-12
        assertEquals("07-12", RecentRecognitionHelper.formatRelativeTime(nowMs - 72L * 3_600_000L, nowMs, utc));
    }

    @Test
    public void buildDisplaySummaryAndModeLabelHandleNullBlankAndDuplicates() {
        assertEquals("灌篮高手 · 镰仓高校前站",
                RecentRecognitionHelper.buildDisplaySummary("  灌篮高手 ", " 镰仓高校前站  "));
        assertEquals("杭州西湖",
                RecentRecognitionHelper.buildDisplaySummary("杭州西湖", "杭州西湖"));
        assertEquals("Tokyo Tower",
                RecentRecognitionHelper.buildDisplaySummary("Tokyo  Tower", "tokyo tower"));
        assertEquals("孤独摇滚！",
                RecentRecognitionHelper.buildDisplaySummary("孤独摇滚！", "   "));
        assertEquals("下北泽 SHELTER",
                RecentRecognitionHelper.buildDisplaySummary(null, "下北泽\nSHELTER"));
        assertEquals("最近一次巡礼识别",
                RecentRecognitionHelper.buildDisplaySummary(null, "   "));
        assertEquals("最近一次巡礼识别",
                RecentRecognitionHelper.buildDisplaySummary((RecentRecognitionHelper.Snapshot) null));

        assertEquals("动漫巡礼", RecentRecognitionHelper.formatModeLabel("ANIME"));
        assertEquals("国内旅行", RecentRecognitionHelper.formatModeLabel("domestic"));
        assertEquals("智能识别", RecentRecognitionHelper.formatModeLabel("AUTO"));
        assertEquals("智能识别", RecentRecognitionHelper.formatModeLabel(null));
        assertEquals("智能识别", RecentRecognitionHelper.formatModeLabel("unknown"));
    }

    private static final class InMemorySharedPreferences implements SharedPreferences {
        private final Map<String, Object> values = new HashMap<>();

        void putRaw(String key, String value) {
            values.put(key, value);
        }

        @Override
        public Map<String, ?> getAll() {
            return new HashMap<>(values);
        }

        @Nullable
        @Override
        public String getString(String key, @Nullable String defValue) {
            Object value = values.get(key);
            return value instanceof String ? (String) value : defValue;
        }

        @Nullable
        @Override
        public Set<String> getStringSet(String key, @Nullable Set<String> defValues) {
            return defValues;
        }

        @Override
        public int getInt(String key, int defValue) {
            Object value = values.get(key);
            return value instanceof Integer ? (Integer) value : defValue;
        }

        @Override
        public long getLong(String key, long defValue) {
            Object value = values.get(key);
            return value instanceof Long ? (Long) value : defValue;
        }

        @Override
        public float getFloat(String key, float defValue) {
            Object value = values.get(key);
            return value instanceof Float ? (Float) value : defValue;
        }

        @Override
        public boolean getBoolean(String key, boolean defValue) {
            Object value = values.get(key);
            return value instanceof Boolean ? (Boolean) value : defValue;
        }

        @Override
        public boolean contains(String key) {
            return values.containsKey(key);
        }

        @Override
        public Editor edit() {
            return new Editor() {
                private final Map<String, Object> pending = new HashMap<>();
                private boolean clearAll;

                @Override
                public Editor putString(String key, @Nullable String value) {
                    pending.put(key, value);
                    return this;
                }

                @Override
                public Editor putStringSet(String key, @Nullable Set<String> value) {
                    pending.put(key, value == null ? null : Collections.unmodifiableSet(value));
                    return this;
                }

                @Override
                public Editor putInt(String key, int value) {
                    pending.put(key, value);
                    return this;
                }

                @Override
                public Editor putLong(String key, long value) {
                    pending.put(key, value);
                    return this;
                }

                @Override
                public Editor putFloat(String key, float value) {
                    pending.put(key, value);
                    return this;
                }

                @Override
                public Editor putBoolean(String key, boolean value) {
                    pending.put(key, value);
                    return this;
                }

                @Override
                public Editor remove(String key) {
                    pending.put(key, null);
                    return this;
                }

                @Override
                public Editor clear() {
                    clearAll = true;
                    return this;
                }

                @Override
                public boolean commit() {
                    apply();
                    return true;
                }

                @Override
                public void apply() {
                    if (clearAll) {
                        values.clear();
                    }
                    for (Map.Entry<String, Object> entry : pending.entrySet()) {
                        if (entry.getValue() == null) {
                            values.remove(entry.getKey());
                        } else {
                            values.put(entry.getKey(), entry.getValue());
                        }
                    }
                }
            };
        }

        @Override
        public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {
        }

        @Override
        public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {
        }
    }
}
