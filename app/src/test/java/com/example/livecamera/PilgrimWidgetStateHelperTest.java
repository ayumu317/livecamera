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

public class PilgrimWidgetStateHelperTest {

    @Test
    public void activeTripTakesPriorityWhenPlanIsIncomplete() {
        PilgrimShortcutHelper.ActivePlanSnapshot plan = new PilgrimShortcutHelper.ActivePlanSnapshot(
                27,
                "湘南海岸一日巡礼",
                "镰仓高校前站",
                2,
                5,
                1_750_000_000_000L
        );
        PilgrimWidgetStateHelper.DiarySummarySnapshot diary =
                new PilgrimWidgetStateHelper.DiarySummarySnapshot(
                        8,
                        3,
                        "灌篮高手",
                        "江之岛电铁",
                        "file:///private/diary_cover.jpg",
                        1_750_000_000_100L
                );
        RecentRecognitionHelper.Snapshot recent = new RecentRecognitionHelper.Snapshot(
                "content://recent/photo/1",
                "孤独摇滚！",
                "下北泽",
                "Live House 门口",
                "ANIME",
                1_750_000_000_200L
        );

        PilgrimWidgetStateHelper.WidgetState state = PilgrimWidgetStateHelper.resolveState(
                plan,
                diary,
                recent,
                false,
                AppThemeStyler.THEME_DEFAULT
        );

        assertEquals(PilgrimWidgetStateHelper.Mode.ACTIVE_TRIP, state.mode);
        assertEquals("出发进行中", state.eyebrow);
        assertEquals("湘南海岸一日巡礼", state.title);
        assertEquals("下一站：镰仓高校前站", state.subtitle);
        assertEquals("已打卡 2/5 站", state.progressText);
        assertEquals(40, state.progressPercent);
        assertEquals(27, state.planId);
        assertEquals("file:///private/diary_cover.jpg", state.photoUri);
        assertFalse(state.isDarkTheme);
        assertEquals(AppThemeStyler.THEME_DEFAULT, state.themeKey);
    }

    @Test
    public void activeTripUsesFallbackSubtitleAndRecentRecognitionPhotoWhenDiaryPhotoEmpty() {
        PilgrimShortcutHelper.ActivePlanSnapshot plan = new PilgrimShortcutHelper.ActivePlanSnapshot(
                9,
                "台场巡礼路线",
                "   ",
                1,
                3,
                1_750_000_000_000L
        );
        PilgrimWidgetStateHelper.DiarySummarySnapshot diaryWithoutPhoto =
                new PilgrimWidgetStateHelper.DiarySummarySnapshot(
                        2,
                        1,
                        "虹咲学园",
                        "台场",
                        "",
                        1_750_000_000_100L
                );
        RecentRecognitionHelper.Snapshot recent = new RecentRecognitionHelper.Snapshot(
                "content://recent/photo/99",
                "虹咲学园",
                "DiverCity 东京",
                "广场阶梯",
                "ANIME",
                1_750_000_000_200L
        );

        PilgrimWidgetStateHelper.WidgetState state = PilgrimWidgetStateHelper.resolveState(
                plan,
                diaryWithoutPhoto,
                recent,
                true,
                AppThemeStyler.THEME_DARK
        );

        assertEquals(PilgrimWidgetStateHelper.Mode.ACTIVE_TRIP, state.mode);
        assertEquals("继续你的巡礼路线", state.subtitle);
        assertEquals("已打卡 1/3 站", state.progressText);
        assertEquals(33, state.progressPercent);
        assertEquals("content://recent/photo/99", state.photoUri);
        assertTrue(state.isDarkTheme);
        assertEquals(AppThemeStyler.THEME_DARK, state.themeKey);
    }

    @Test
    public void completedTripFallsBackToRecentFootprintFromDiary() {
        PilgrimShortcutHelper.ActivePlanSnapshot completedPlan =
                new PilgrimShortcutHelper.ActivePlanSnapshot(
                        15,
                        "宇治圣地巡礼",
                        "宇治神社",
                        4,
                        4,
                        1_750_000_000_000L
                );
        PilgrimWidgetStateHelper.DiarySummarySnapshot diary =
                new PilgrimWidgetStateHelper.DiarySummarySnapshot(
                        12,
                        5,
                        "吹响！上低音号",
                        "宇治桥",
                        "file:///private/uji.jpg",
                        1_750_000_000_500L
                );

        PilgrimWidgetStateHelper.WidgetState state = PilgrimWidgetStateHelper.resolveState(
                completedPlan,
                diary,
                null,
                false,
                AppThemeStyler.THEME_MINT
        );

        assertEquals(PilgrimWidgetStateHelper.Mode.RECENT_FOOTPRINT, state.mode);
        assertEquals("巡礼足迹", state.eyebrow);
        assertEquals("吹响！上低音号 · 宇治桥", state.title);
        assertEquals("已打卡 12 站 · 5 部作品", state.subtitle);
        assertEquals("", state.progressText);
        assertEquals(0, state.progressPercent);
        assertEquals(0, state.planId);
        assertEquals("file:///private/uji.jpg", state.photoUri);
        assertEquals(AppThemeStyler.THEME_MINT, state.themeKey);
    }

    @Test
    public void zeroTotalStopsPlanFallsBackToDiaryAndHandlesHeadlineVariants() {
        PilgrimShortcutHelper.ActivePlanSnapshot emptyStopsPlan =
                new PilgrimShortcutHelper.ActivePlanSnapshot(
                        16,
                        "待补充路线",
                        "",
                        0,
                        0,
                        1_750_000_000_000L
                );
        PilgrimWidgetStateHelper.DiarySummarySnapshot duplicateTitleDiary =
                new PilgrimWidgetStateHelper.DiarySummarySnapshot(
                        3,
                        1,
                        "杭州西湖",
                        "杭州西湖",
                        "",
                        1_750_000_000_500L
                );

        PilgrimWidgetStateHelper.WidgetState dupState = PilgrimWidgetStateHelper.resolveState(
                emptyStopsPlan,
                duplicateTitleDiary,
                null,
                false,
                AppThemeStyler.THEME_WARM
        );
        assertEquals(PilgrimWidgetStateHelper.Mode.RECENT_FOOTPRINT, dupState.mode);
        assertEquals("杭州西湖", dupState.title);
        assertEquals("已打卡 3 站 · 1 部作品", dupState.subtitle);

        PilgrimWidgetStateHelper.DiarySummarySnapshot blankDiary =
                new PilgrimWidgetStateHelper.DiarySummarySnapshot(
                        1,
                        1,
                        "  ",
                        "",
                        "",
                        1_750_000_000_500L
                );
        PilgrimWidgetStateHelper.WidgetState fallbackTitleState = PilgrimWidgetStateHelper.resolveState(
                null,
                blankDiary,
                null,
                false,
                AppThemeStyler.THEME_DEFAULT
        );
        assertEquals("我的巡礼足迹", fallbackTitleState.title);
    }

    @Test
    public void recentRecognitionFallbackWhenNoActiveTripOrDiary() {
        PilgrimShortcutHelper.ActivePlanSnapshot completedPlan =
                new PilgrimShortcutHelper.ActivePlanSnapshot(
                        20,
                        "京都巡礼",
                        "",
                        3,
                        3,
                        1_750_000_000_000L
                );
        RecentRecognitionHelper.Snapshot recent = new RecentRecognitionHelper.Snapshot(
                "content://media/external/images/media/108",
                "孤独摇滚！",
                "下北泽 SHELTER",
                "动画同款台阶机位",
                "ANIME",
                1_750_000_000_800L
        );

        PilgrimWidgetStateHelper.WidgetState state = PilgrimWidgetStateHelper.resolveState(
                completedPlan,
                null,
                recent,
                false,
                AppThemeStyler.THEME_DEFAULT
        );

        assertEquals(PilgrimWidgetStateHelper.Mode.RECENT_FOOTPRINT, state.mode);
        assertEquals("最近识别", state.eyebrow);
        assertEquals(RecentRecognitionHelper.buildDisplaySummary(recent), state.title);
        assertEquals("点此回看或记录巡礼手帐", state.subtitle);
        assertEquals("", state.progressText);
        assertEquals(0, state.progressPercent);
        assertEquals(0, state.planId);
        assertEquals("content://media/external/images/media/108", state.photoUri);
    }

    @Test
    public void emptyGuideFallbackWhenNoDataExists() {
        PilgrimWidgetStateHelper.WidgetState state = PilgrimWidgetStateHelper.resolveState(
                null,
                null,
                null,
                false,
                null
        );

        assertEquals(PilgrimWidgetStateHelper.Mode.EMPTY_GUIDE, state.mode);
        assertEquals("晴空手帐", state.eyebrow);
        assertEquals("开启你的第一站巡礼", state.title);
        assertEquals("随手拍下街景，识别动漫圣地与沿途风光", state.subtitle);
        assertEquals("", state.progressText);
        assertEquals(0, state.progressPercent);
        assertEquals(0, state.planId);
        assertEquals("", state.photoUri);
        assertEquals(AppThemeStyler.THEME_DEFAULT, state.themeKey);
    }

    @Test
    public void progressCalculationAndWidgetStateClamping() {
        assertEquals(0, PilgrimWidgetStateHelper.calculateProgressPercent(0, 0));
        assertEquals(0, PilgrimWidgetStateHelper.calculateProgressPercent(2, -4));
        assertEquals(0, PilgrimWidgetStateHelper.calculateProgressPercent(-3, 5));
        assertEquals(33, PilgrimWidgetStateHelper.calculateProgressPercent(1, 3));
        assertEquals(67, PilgrimWidgetStateHelper.calculateProgressPercent(2, 3));
        assertEquals(100, PilgrimWidgetStateHelper.calculateProgressPercent(9, 5));

        PilgrimWidgetStateHelper.WidgetState low = new PilgrimWidgetStateHelper.WidgetState(
                PilgrimWidgetStateHelper.Mode.ACTIVE_TRIP,
                "出发进行中",
                "测试",
                "副标题",
                "已打卡 0/5 站",
                -25,
                -3,
                null,
                false,
                ""
        );
        assertEquals(0, low.progressPercent);
        assertEquals(0, low.planId);
        assertEquals(AppThemeStyler.THEME_DEFAULT, low.themeKey);

        PilgrimWidgetStateHelper.WidgetState high = new PilgrimWidgetStateHelper.WidgetState(
                PilgrimWidgetStateHelper.Mode.ACTIVE_TRIP,
                "出发进行中",
                "测试",
                "副标题",
                "已打卡 5/5 站",
                145,
                12,
                null,
                true,
                AppThemeStyler.THEME_DARK
        );
        assertEquals(100, high.progressPercent);
        assertEquals(12, high.planId);
    }

    @Test
    public void diarySummarySnapshotRoundTripAndClearOnZeroRecords() {
        InMemoryPrefs prefs = new InMemoryPrefs();
        assertNull(PilgrimWidgetStateHelper.loadDiarySummarySnapshot(prefs));

        PilgrimWidgetStateHelper.saveDiarySummarySnapshot(
                prefs,
                7,
                4,
                "  你的名字。  ",
                "  须贺神社阶梯 ",
                " file:///storage/suga.jpg ",
                1_750_123_456_000L
        );

        PilgrimWidgetStateHelper.DiarySummarySnapshot loaded =
                PilgrimWidgetStateHelper.loadDiarySummarySnapshot(prefs);
        assertNotNull(loaded);
        assertTrue(loaded.hasRecords());
        assertEquals(7, loaded.totalRecords);
        assertEquals(4, loaded.distinctWorks);
        assertEquals("你的名字。", loaded.latestTitle);
        assertEquals("须贺神社阶梯", loaded.latestLocation);
        assertEquals("file:///storage/suga.jpg", loaded.latestPhotoUri);
        assertEquals(1_750_123_456_000L, loaded.latestTimestampMs);

        // Deleting all records resets cached diary summary cleanly
        PilgrimWidgetStateHelper.saveDiarySummarySnapshot(prefs, 0, 0, "", "", "", 0L);
        assertNull(PilgrimWidgetStateHelper.loadDiarySummarySnapshot(prefs));
    }

    @Test
    public void resolveIsDarkThemeRespectsDarkAndSystemNightMode() {
        assertTrue(PilgrimWidgetStateHelper.resolveIsDarkTheme(AppThemeStyler.THEME_DARK, false));
        assertTrue(PilgrimWidgetStateHelper.resolveIsDarkTheme(AppThemeStyler.THEME_DARK, true));
        assertTrue(PilgrimWidgetStateHelper.resolveIsDarkTheme(AppThemeStyler.THEME_SYSTEM, true));
        assertFalse(PilgrimWidgetStateHelper.resolveIsDarkTheme(AppThemeStyler.THEME_SYSTEM, false));
        assertFalse(PilgrimWidgetStateHelper.resolveIsDarkTheme(AppThemeStyler.THEME_DEFAULT, true));
        assertFalse(PilgrimWidgetStateHelper.resolveIsDarkTheme(AppThemeStyler.THEME_MINT, true));
        assertFalse(PilgrimWidgetStateHelper.resolveIsDarkTheme(AppThemeStyler.THEME_WARM, true));
        assertFalse(PilgrimWidgetStateHelper.resolveIsDarkTheme(null, true));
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
