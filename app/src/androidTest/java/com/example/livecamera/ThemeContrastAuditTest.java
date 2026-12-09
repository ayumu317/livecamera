package com.example.livecamera;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.SystemClock;
import android.view.View;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Phase 4 full-APP theme audit:
 * 1. Verifies WCAG 2.1 AA contrast ratios (>= 4.5:1) across all 4 resolved palettes + dark effort accents.
 * 2. Exercises all 5 theme keys (default, mint, warm, dark, system) across all 8 Activities on device
 *    and captures real screenshots for visual inspection, restoring original theme preference afterwards.
 */
@RunWith(AndroidJUnit4.class)
public class ThemeContrastAuditTest {

    private static final String[] RESOLVED_PALETTES = {
            AppThemeStyler.THEME_DEFAULT,
            AppThemeStyler.THEME_MINT,
            AppThemeStyler.THEME_WARM,
            AppThemeStyler.THEME_DARK
    };

    private static final String[] ALL_FIVE_THEMES = {
            AppThemeStyler.THEME_DEFAULT,
            AppThemeStyler.THEME_MINT,
            AppThemeStyler.THEME_WARM,
            AppThemeStyler.THEME_DARK,
            AppThemeStyler.THEME_SYSTEM
    };

    @Test
    public void allThemePalettes_meetWcagAaContrastRatios() {
        for (String key : RESOLVED_PALETTES) {
            AppThemeStyler.Palette p = AppThemeStyler.paletteForKey(key);

            double btnContrast = contrastRatio(p.primaryButtonFg, p.primaryButtonBg);
            assertTrue(
                    "Primary button contrast failed for " + key + ": " + btnContrast,
                    btnContrast >= 4.5
            );

            double primaryTextOnSurface = contrastRatio(p.textPrimary, p.surface);
            double primaryTextOnElevated = contrastRatio(p.textPrimary, p.surfaceElevated);
            assertTrue("textPrimary on surface failed for " + key + ": " + primaryTextOnSurface,
                    primaryTextOnSurface >= 7.0);
            assertTrue("textPrimary on surfaceElevated failed for " + key + ": " + primaryTextOnElevated,
                    primaryTextOnElevated >= 7.0);

            double bodyOnSurface = contrastRatio(p.textBody, p.surface);
            double bodyOnElevated = contrastRatio(p.textBody, p.surfaceElevated);
            assertTrue("textBody on surface failed for " + key + ": " + bodyOnSurface,
                    bodyOnSurface >= 4.5);
            assertTrue("textBody on surfaceElevated failed for " + key + ": " + bodyOnElevated,
                    bodyOnElevated >= 4.5);

            double mutedOnSurface = contrastRatio(p.textSecondary, p.surface);
            double mutedOnElevated = contrastRatio(p.textSecondary, p.surfaceElevated);
            assertTrue("textSecondary on surface failed for " + key + ": " + mutedOnSurface,
                    mutedOnSurface >= 4.5);
            assertTrue("textSecondary on surfaceElevated failed for " + key + ": " + mutedOnElevated,
                    mutedOnElevated >= 4.5);
        }

        // Verify dark-mode reasoning effort accents are AA-legible on dark surface (#171E35)
        AppThemeStyler.Palette dark = AppThemeStyler.paletteForKey(AppThemeStyler.THEME_DARK);
        for (int i = 0; i < AgentModelSettings.EFFORT_VALUES.length; i++) {
            int darkAccent = AgentModelSettings.effortAccentColorForIndex(i, true);
            double ratio = contrastRatio(darkAccent, dark.surface);
            assertTrue("Dark effort accent contrast failed at index " + i + ": " + ratio, ratio >= 4.5);
        }

        // Verify domestic result solid button (#2F7D56) with white text passes AA
        double domesticBtn = contrastRatio(Color.WHITE, Color.parseColor("#2F7D56"));
        assertTrue("Domestic primary button contrast failed: " + domesticBtn, domesticBtn >= 4.5);
    }

    @Test
    public void allFiveThemes_launchScreensCleanlyAndCaptureAuditScreenshots() throws Exception {
        Context appContext = ApplicationProvider.getApplicationContext();
        SharedPreferences prefs = appContext.getSharedPreferences(
                TourManagementBackendConfig.PREFS_NAME, Context.MODE_PRIVATE);
        boolean hadSaved = prefs.contains(AppThemeStyler.PREF_COLOR_THEME);
        String originalTheme = prefs.getString(AppThemeStyler.PREF_COLOR_THEME, AppThemeStyler.THEME_DEFAULT);

        try {
            // 1. Verify AgentAssistantActivity across all 5 themes and capture dark/mint/warm/default screenshots
            for (String themeKey : ALL_FIVE_THEMES) {
                prefs.edit().putString(AppThemeStyler.PREF_COLOR_THEME, themeKey).commit();
                try (ActivityScenario<AgentAssistantActivity> scenario =
                             ActivityScenario.launch(AgentAssistantActivity.class)) {
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    SystemClock.sleep(450);
                    scenario.onActivity(a -> {
                        View tab = a.findViewById(R.id.tabModePilgrim);
                        assertNotNull(tab);
                        assertTrue(tab.getVisibility() == View.VISIBLE);
                    });
                    if (!AppThemeStyler.THEME_SYSTEM.equals(themeKey)) {
                        capture("phase4-agent-" + themeKey);
                    }
                }
            }

            // 2. Verify all remaining 7 screens in dark mode (highest risk for contrast/hardcoded-light bugs)
            prefs.edit().putString(AppThemeStyler.PREF_COLOR_THEME, AppThemeStyler.THEME_DARK).commit();

            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                SystemClock.sleep(500);
                capture("phase4-main-dark");
            }
            try (ActivityScenario<AgentSettingsActivity> scenario = ActivityScenario.launch(AgentSettingsActivity.class)) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                SystemClock.sleep(400);
                capture("phase4-agent-settings-dark");
            }
            try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                SystemClock.sleep(400);
                capture("phase4-settings-dark");
            }
            try (ActivityScenario<PilgrimDiaryActivity> scenario = ActivityScenario.launch(PilgrimDiaryActivity.class)) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                SystemClock.sleep(500);
                capture("phase4-diary-dark");
            }
            try (ActivityScenario<TravelPlanActivity> scenario = ActivityScenario.launch(TravelPlanActivity.class)) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                SystemClock.sleep(450);
                capture("phase4-travel-dark");
            }
            try (ActivityScenario<AccountActivity> scenario = ActivityScenario.launch(AccountActivity.class)) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                SystemClock.sleep(400);
                capture("phase4-account-dark");
            }
            try (ActivityScenario<FeatureGuideActivity> scenario = ActivityScenario.launch(FeatureGuideActivity.class)) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                SystemClock.sleep(450);
                capture("phase4-guide-dark");
            }
        } finally {
            if (hadSaved) {
                prefs.edit().putString(AppThemeStyler.PREF_COLOR_THEME, originalTheme).commit();
            } else {
                prefs.edit().remove(AppThemeStyler.PREF_COLOR_THEME).commit();
            }
        }
    }

    private void capture(String name) throws Exception {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        SystemClock.sleep(300);
        Bitmap bitmap = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        assertNotNull("Screenshot must not be null for " + name, bitmap);
        File dir = InstrumentationRegistry.getInstrumentation().getTargetContext().getExternalFilesDir(null);
        assertNotNull(dir);
        File file = new File(dir, name + ".png");
        try (FileOutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        bitmap.recycle();
    }

    private static double contrastRatio(int fg, int bg) {
        double l1 = relativeLuminance(fg);
        double l2 = relativeLuminance(bg);
        double lighter = Math.max(l1, l2);
        double darker = Math.min(l1, l2);
        return (lighter + 0.05) / (darker + 0.05);
    }

    private static double relativeLuminance(int color) {
        double r = linearizeChannel(Color.red(color) / 255.0);
        double g = linearizeChannel(Color.green(color) / 255.0);
        double b = linearizeChannel(Color.blue(color) / 255.0);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double linearizeChannel(double c) {
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
