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

public class RecentScreenshotDetectorTest {

    @Test
    public void screenshotPathAndNameMatchingCoversAndroidAndColorOsPatterns() {
        assertTrue(RecentScreenshotDetector.isScreenshotPathOrName(
                "Screenshot_2026-12-24-13-10-00.png", "Pictures/Screenshots/", "Screenshots"));
        assertTrue(RecentScreenshotDetector.isScreenshotPathOrName(
                "IMG_1024.png", "DCIM/Screenshots/", "Screenshots"));
        assertTrue(RecentScreenshotDetector.isScreenshotPathOrName(
                "截屏_20261224.jpg", "Pictures/", "相册"));
        assertTrue(RecentScreenshotDetector.isScreenshotPathOrName(
                "temp.png", "Pictures/截图/", "截图"));

        assertFalse(RecentScreenshotDetector.isScreenshotPathOrName(
                ".pending-123-Screenshot.png", "Pictures/Screenshots/", "Screenshots"));
        assertFalse(RecentScreenshotDetector.isScreenshotPathOrName(
                "IMG_20261224_131000.jpg", "DCIM/Camera/", "Camera"));
    }

    @Test
    public void eligibilityChecksWindowPendingTrashedAndHandledId() {
        long nowMs = 1_750_000_100_000L;
        long recentSec = (nowMs - 15_000L) / 1000L;
        long staleSec = (nowMs - 120_000L) / 1000L;

        assertTrue(RecentScreenshotDetector.isEligibleCandidate(
                105L, 100L, "Screenshot_1.png", "Pictures/Screenshots/", "Screenshots",
                recentSec, recentSec, false, false, nowMs, RecentScreenshotDetector.DEFAULT_WINDOW_MS
        ));
        assertFalse(RecentScreenshotDetector.isEligibleCandidate(
                100L, 100L, "Screenshot_1.png", "Pictures/Screenshots/", "Screenshots",
                recentSec, recentSec, false, false, nowMs, RecentScreenshotDetector.DEFAULT_WINDOW_MS
        ));
        assertFalse(RecentScreenshotDetector.isEligibleCandidate(
                106L, 100L, "Screenshot_1.png", "Pictures/Screenshots/", "Screenshots",
                staleSec, staleSec, false, false, nowMs, RecentScreenshotDetector.DEFAULT_WINDOW_MS
        ));
        assertFalse(RecentScreenshotDetector.isEligibleCandidate(
                107L, 100L, "Screenshot_1.png", "Pictures/Screenshots/", "Screenshots",
                recentSec, recentSec, true, false, nowMs, RecentScreenshotDetector.DEFAULT_WINDOW_MS
        ));
        assertFalse(RecentScreenshotDetector.isEligibleCandidate(
                108L, 100L, "Screenshot_1.png", "Pictures/Screenshots/", "Screenshots",
                recentSec, recentSec, false, true, nowMs, RecentScreenshotDetector.DEFAULT_WINDOW_MS
        ));
        assertFalse(RecentScreenshotDetector.isEligibleCandidate(
                109L, 100L, "IMG_001.jpg", "DCIM/Camera/", "Camera",
                recentSec, recentSec, false, false, nowMs, RecentScreenshotDetector.DEFAULT_WINDOW_MS
        ));
    }

    @Test
    public void relativeAgeTextAndMonotonicHandledIdWork() {
        long nowMs = 1_750_000_100_000L;
        assertEquals("刚刚截屏 · 一键载入识图", RecentScreenshotDetector.formatRelativeAgeText(nowMs - 4_000L, nowMs));
        assertEquals("25 秒前截屏 · 一键载入识图", RecentScreenshotDetector.formatRelativeAgeText(nowMs - 25_000L, nowMs));
        assertEquals("1 分钟前截屏 · 一键载入识图", RecentScreenshotDetector.formatRelativeAgeText(nowMs - 70_000L, nowMs));

        InMemoryPrefs prefs = new InMemoryPrefs();
        assertEquals(0L, RecentScreenshotDetector.getLastHandledMediaId(prefs));
        RecentScreenshotDetector.markMediaIdHandled(prefs, 50L);
        assertEquals(50L, RecentScreenshotDetector.getLastHandledMediaId(prefs));
        RecentScreenshotDetector.markMediaIdHandled(prefs, 42L);
        assertEquals(50L, RecentScreenshotDetector.getLastHandledMediaId(prefs));
        RecentScreenshotDetector.markMediaIdHandled(prefs, 88L);
        assertEquals(88L, RecentScreenshotDetector.getLastHandledMediaId(prefs));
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
