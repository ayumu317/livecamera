package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

public class PilgrimPolaroidWidgetHelperTest {

    @Test
    public void jsonRoundTripPrioritizesPhotoRecordsAndClearsOnEmpty() {
        InMemoryPrefs prefs = new InMemoryPrefs();
        assertTrue(PilgrimPolaroidWidgetHelper.loadPolaroidEntries(prefs).isEmpty());

        PilgrimRecord olderPhoto = makeRecord(
                "  灌篮高手  ",
                " 镰仓高校前站 ",
                " file:///diary/slamdunk.jpg ",
                1_750_000_000_000L
        );
        PilgrimRecord textOnly = makeRecord(
                "你的名字。",
                "须贺神社阶梯",
                "   ",
                1_750_000_500_000L
        );
        PilgrimRecord newerPhoto = makeRecord(
                "孤独摇滚！",
                "下北泽 SHELTER",
                "file:///diary/bocchi.jpg",
                1_750_001_000_000L
        );

        PilgrimPolaroidWidgetHelper.savePolaroidEntries(
                prefs,
                Arrays.asList(olderPhoto, textOnly, newerPhoto)
        );

        List<PilgrimPolaroidWidgetHelper.PolaroidEntry> loaded =
                PilgrimPolaroidWidgetHelper.loadPolaroidEntries(prefs);
        assertEquals(2, loaded.size());
        assertEquals("孤独摇滚！", loaded.get(0).title);
        assertEquals("下北泽 SHELTER", loaded.get(0).location);
        assertEquals("file:///diary/bocchi.jpg", loaded.get(0).photoUri);
        assertEquals(1_750_001_000_000L, loaded.get(0).timestampMs);

        assertEquals("灌篮高手", loaded.get(1).title);
        assertEquals("镰仓高校前站", loaded.get(1).location);
        assertEquals("file:///diary/slamdunk.jpg", loaded.get(1).photoUri);

        // Falls back to title/location entries when none have photos
        PilgrimPolaroidWidgetHelper.savePolaroidEntries(prefs, Collections.singletonList(textOnly));
        List<PilgrimPolaroidWidgetHelper.PolaroidEntry> textLoaded =
                PilgrimPolaroidWidgetHelper.loadPolaroidEntries(prefs);
        assertEquals(1, textLoaded.size());
        assertEquals("你的名字。", textLoaded.get(0).title);
        assertEquals("须贺神社阶梯", textLoaded.get(0).location);
        assertEquals("", textLoaded.get(0).photoUri);

        // Empty list clears stored JSON and resets index
        PilgrimPolaroidWidgetHelper.savePolaroidEntries(prefs, Collections.emptyList());
        assertTrue(PilgrimPolaroidWidgetHelper.loadPolaroidEntries(prefs).isEmpty());
        assertEquals(0, PilgrimPolaroidWidgetHelper.loadCurrentIndex(prefs));

        // Corrupt JSON returns empty safely
        prefs.edit().putString(PilgrimPolaroidWidgetHelper.KEY_POLAROID_ENTRIES_JSON, "{not-an-array").apply();
        assertTrue(PilgrimPolaroidWidgetHelper.loadPolaroidEntries(prefs).isEmpty());
    }

    @Test
    public void maxTwentyTruncationAndIndexClampingOnShrink() {
        InMemoryPrefs prefs = new InMemoryPrefs();
        List<PilgrimRecord> twentyFive = new ArrayList<>();
        for (int i = 1; i <= 25; i++) {
            twentyFive.add(makeRecord(
                    "作品 " + i,
                    "地点 " + i,
                    "file:///diary/p" + i + ".jpg",
                    1_700_000_000_000L + (i * 1000L)
            ));
        }

        PilgrimPolaroidWidgetHelper.savePolaroidEntries(prefs, twentyFive);
        List<PilgrimPolaroidWidgetHelper.PolaroidEntry> loaded =
                PilgrimPolaroidWidgetHelper.loadPolaroidEntries(prefs);
        assertEquals(PilgrimPolaroidWidgetHelper.MAX_ENTRIES, loaded.size());
        assertEquals("作品 25", loaded.get(0).title);
        assertEquals("作品 6", loaded.get(19).title);

        // Set index to 15, then shrink list to 3 records -> index clamps cleanly to 2
        prefs.edit().putInt(PilgrimPolaroidWidgetHelper.KEY_POLAROID_CURRENT_INDEX, 15).apply();
        PilgrimPolaroidWidgetHelper.savePolaroidEntries(prefs, twentyFive.subList(0, 3));
        assertEquals(3, PilgrimPolaroidWidgetHelper.loadPolaroidEntries(prefs).size());
        assertEquals(2, PilgrimPolaroidWidgetHelper.loadCurrentIndex(prefs));
    }

    @Test
    public void advanceIndexWrapsAroundAndHandlesSingleOrEmptyEntries() {
        InMemoryPrefs prefs = new InMemoryPrefs();
        assertEquals(0, PilgrimPolaroidWidgetHelper.advanceIndex(prefs));

        PilgrimPolaroidWidgetHelper.savePolaroidEntries(
                prefs,
                Collections.singletonList(makeRecord("吹响！上低音号", "宇治桥", "file:///uji.jpg", 1_750_000_000_000L))
        );
        assertEquals(0, PilgrimPolaroidWidgetHelper.advanceIndex(prefs));
        assertEquals(0, PilgrimPolaroidWidgetHelper.loadCurrentIndex(prefs));

        PilgrimPolaroidWidgetHelper.savePolaroidEntries(
                prefs,
                Arrays.asList(
                        makeRecord("作品A", "地点A", "file:///a.jpg", 3000L),
                        makeRecord("作品B", "地点B", "file:///b.jpg", 2000L),
                        makeRecord("作品C", "地点C", "file:///c.jpg", 1000L)
                )
        );
        assertEquals(1, PilgrimPolaroidWidgetHelper.advanceIndex(prefs));
        assertEquals(2, PilgrimPolaroidWidgetHelper.advanceIndex(prefs));
        assertEquals(0, PilgrimPolaroidWidgetHelper.advanceIndex(prefs));
        assertEquals(1, PilgrimPolaroidWidgetHelper.advanceIndex(prefs));
    }

    @Test
    public void resolveStateFollowsPriorityFallbackChain() {
        List<PilgrimPolaroidWidgetHelper.PolaroidEntry> entries = Arrays.asList(
                new PilgrimPolaroidWidgetHelper.PolaroidEntry("孤独摇滚！", "下北泽", "file:///bocchi.jpg", 1_750_000_000_000L),
                new PilgrimPolaroidWidgetHelper.PolaroidEntry("灌篮高手", "镰仓高校前", "file:///slamdunk.jpg", 1_750_100_000_000L)
        );
        PilgrimWidgetStateHelper.DiarySummarySnapshot diary =
                new PilgrimWidgetStateHelper.DiarySummarySnapshot(
                        5,
                        2,
                        "吹响！上低音号",
                        "宇治神社",
                        "file:///uji.jpg",
                        1_750_200_000_000L
                );
        RecentRecognitionHelper.Snapshot recent = new RecentRecognitionHelper.Snapshot(
                "content://recent/1",
                "你的名字。",
                "飞騨古川站",
                "站台天桥",
                "ANIME",
                1_750_300_000_000L
        );

        // Priority 1: cached entries at index % size (including wrap-around index = 3 -> 1)
        PilgrimPolaroidWidgetHelper.PolaroidState fromEntries =
                PilgrimPolaroidWidgetHelper.resolveState(
                        entries,
                        3,
                        diary,
                        recent,
                        false,
                        AppThemeStyler.THEME_MINT
                );
        assertTrue(fromEntries.hasContent);
        assertEquals("灌篮高手", fromEntries.title);
        assertEquals("镰仓高校前", fromEntries.caption);
        assertEquals("file:///slamdunk.jpg", fromEntries.photoUri);
        assertEquals(1, fromEntries.currentIndex);
        assertEquals(2, fromEntries.totalCount);
        assertFalse(fromEntries.isDarkTheme);
        assertEquals(AppThemeStyler.THEME_MINT, fromEntries.themeKey);

        // Priority 2: diaryFallback when entries empty
        PilgrimPolaroidWidgetHelper.PolaroidState fromDiary =
                PilgrimPolaroidWidgetHelper.resolveState(
                        Collections.emptyList(),
                        0,
                        diary,
                        recent,
                        true,
                        AppThemeStyler.THEME_DARK
                );
        assertTrue(fromDiary.hasContent);
        assertEquals("吹响！上低音号", fromDiary.title);
        assertEquals("宇治神社", fromDiary.caption);
        assertEquals("file:///uji.jpg", fromDiary.photoUri);
        assertEquals(0, fromDiary.currentIndex);
        assertEquals(1, fromDiary.totalCount);
        assertTrue(fromDiary.isDarkTheme);
        assertEquals(AppThemeStyler.THEME_DARK, fromDiary.themeKey);

        // Priority 3: recentFallback when entries & diary empty
        PilgrimPolaroidWidgetHelper.PolaroidState fromRecent =
                PilgrimPolaroidWidgetHelper.resolveState(
                        null,
                        0,
                        null,
                        recent,
                        false,
                        AppThemeStyler.THEME_WARM
                );
        assertTrue(fromRecent.hasContent);
        assertEquals("你的名字。", fromRecent.title);
        assertEquals("飞騨古川站", fromRecent.caption);
        assertEquals("content://recent/1", fromRecent.photoUri);
        assertEquals(0, fromRecent.currentIndex);
        assertEquals(1, fromRecent.totalCount);
        assertEquals(AppThemeStyler.THEME_WARM, fromRecent.themeKey);

        // Priority 4: empty Polaroid invite
        PilgrimPolaroidWidgetHelper.PolaroidState empty =
                PilgrimPolaroidWidgetHelper.resolveState(
                        null,
                        0,
                        null,
                        null,
                        false,
                        null
                );
        assertFalse(empty.hasContent);
        assertEquals("圣地拍立得", empty.title);
        assertEquals("拍下你的第一张巡礼照片", empty.caption);
        assertEquals("晴空手帐", empty.dateStamp);
        assertEquals("", empty.photoUri);
        assertEquals(0, empty.currentIndex);
        assertEquals(0, empty.totalCount);
        assertEquals(AppThemeStyler.THEME_DEFAULT, empty.themeKey);
        assertEquals("拍下你的第一张巡礼照片", PilgrimPolaroidWidgetHelper.buildMetaLine(empty));
    }

    @Test
    public void dateStampFormattingAndMetaLineComposition() {
        TimeZone utc = TimeZone.getTimeZone("UTC");
        // 2025-07-04 00:00:00 UTC = 1751587200000L
        assertEquals("2025.07.04", PilgrimPolaroidWidgetHelper.formatDateStamp(1_751_587_200_000L, utc));
        assertEquals("巡礼足迹", PilgrimPolaroidWidgetHelper.formatDateStamp(0L, utc));
        assertEquals("巡礼足迹", PilgrimPolaroidWidgetHelper.formatDateStamp(-500L, utc));

        PilgrimPolaroidWidgetHelper.PolaroidState withCaption =
                new PilgrimPolaroidWidgetHelper.PolaroidState(
                        true,
                        "灌篮高手",
                        "镰仓高校前",
                        "2025.07.04",
                        "file:///a.jpg",
                        0,
                        2,
                        false,
                        AppThemeStyler.THEME_DEFAULT
                );
        assertEquals("镰仓高校前 · 2025.07.04", PilgrimPolaroidWidgetHelper.buildMetaLine(withCaption));

        PilgrimPolaroidWidgetHelper.PolaroidState dateOnly =
                new PilgrimPolaroidWidgetHelper.PolaroidState(
                        true,
                        "杭州西湖",
                        "",
                        "2025.07.04",
                        "file:///b.jpg",
                        0,
                        1,
                        true,
                        AppThemeStyler.THEME_DARK
                );
        assertEquals("2025.07.04", PilgrimPolaroidWidgetHelper.buildMetaLine(dateOnly));
    }

    private static PilgrimRecord makeRecord(
            String animeName,
            String locationName,
            String localImageUri,
            long timestamp
    ) {
        PilgrimRecord record = new PilgrimRecord();
        record.animeName = animeName;
        record.locationName = locationName;
        record.localImageUri = localImageUri;
        record.timestamp = timestamp;
        return record;
    }

    private static final class InMemoryPrefs implements SharedPreferences {
        private final Map<String, Object> values = new HashMap<>();

        @Override
        public Map<String, ?> getAll() {
            return new HashMap<>(values);
        }

        @Nullable
        @Override
        public String getString(String key, @Nullable String defValue) {
            Object v = values.get(key);
            return v instanceof String ? (String) v : defValue;
        }

        @Nullable
        @Override
        public Set<String> getStringSet(String key, @Nullable Set<String> defValues) {
            return defValues == null ? Collections.emptySet() : defValues;
        }

        @Override
        public int getInt(String key, int defValue) {
            Object v = values.get(key);
            return v instanceof Integer ? (Integer) v : defValue;
        }

        @Override
        public long getLong(String key, long defValue) {
            Object v = values.get(key);
            return v instanceof Long ? (Long) v : defValue;
        }

        @Override
        public float getFloat(String key, float defValue) {
            Object v = values.get(key);
            return v instanceof Float ? (Float) v : defValue;
        }

        @Override
        public boolean getBoolean(String key, boolean defValue) {
            Object v = values.get(key);
            return v instanceof Boolean ? (Boolean) v : defValue;
        }

        @Override
        public boolean contains(String key) {
            return values.containsKey(key);
        }

        @Override
        public Editor edit() {
            return new InMemoryEditor(values);
        }

        @Override
        public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {
        }

        @Override
        public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {
        }
    }

    private static final class InMemoryEditor implements SharedPreferences.Editor {
        private final Map<String, Object> target;
        private final Map<String, Object> staged = new HashMap<>();

        InMemoryEditor(Map<String, Object> target) {
            this.target = target;
        }

        @Override
        public SharedPreferences.Editor putString(String key, @Nullable String value) {
            staged.put(key, value);
            return this;
        }

        @Override
        public SharedPreferences.Editor putStringSet(String key, @Nullable Set<String> values) {
            staged.put(key, values);
            return this;
        }

        @Override
        public SharedPreferences.Editor putInt(String key, int value) {
            staged.put(key, value);
            return this;
        }

        @Override
        public SharedPreferences.Editor putLong(String key, long value) {
            staged.put(key, value);
            return this;
        }

        @Override
        public SharedPreferences.Editor putFloat(String key, float value) {
            staged.put(key, value);
            return this;
        }

        @Override
        public SharedPreferences.Editor putBoolean(String key, boolean value) {
            staged.put(key, value);
            return this;
        }

        @Override
        public SharedPreferences.Editor remove(String key) {
            staged.remove(key);
            target.remove(key);
            return this;
        }

        @Override
        public SharedPreferences.Editor clear() {
            staged.clear();
            target.clear();
            return this;
        }

        @Override
        public boolean commit() {
            target.putAll(staged);
            return true;
        }

        @Override
        public void apply() {
            commit();
        }
    }
}
