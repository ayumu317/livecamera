package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.RemoteViews;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;

@RunWith(AndroidJUnit4.class)
public class MobileIntegrationS2Test {

    @Test
    public void appWidgetProviderIsRegisteredInSystem() {
        Context context = ApplicationProvider.getApplicationContext();
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        assertNotNull(manager);

        ComponentName expectedProvider = new ComponentName(context, PilgrimAppWidgetProvider.class);
        List<AppWidgetProviderInfo> providers = manager.getInstalledProviders();
        assertNotNull(providers);

        boolean found = false;
        for (AppWidgetProviderInfo info : providers) {
            if (info != null && expectedProvider.equals(info.provider)) {
                found = true;
                break;
            }
        }
        assertTrue(
                "Expected PilgrimAppWidgetProvider to be registered in AppWidgetManager",
                found
        );
    }

    @Test
    public void widgetRemoteViewsInflateCleanlyAcrossAllModesAndThemes() {
        Context context = ApplicationProvider.getApplicationContext();
        boolean[] themeModes = new boolean[] {false, true};

        for (boolean isDark : themeModes) {
            String themeKey = isDark ? AppThemeStyler.THEME_DARK : AppThemeStyler.THEME_DEFAULT;

            PilgrimWidgetStateHelper.WidgetState activeTripState =
                    new PilgrimWidgetStateHelper.WidgetState(
                            PilgrimWidgetStateHelper.Mode.ACTIVE_TRIP,
                            PilgrimWidgetStateHelper.EYEBROW_ACTIVE_TRIP,
                            "镰仓江之岛巡礼一日线",
                            "下一站：镰仓高校前平交道",
                            "已打卡 2/5 站",
                            40,
                            18,
                            "",
                            isDark,
                            themeKey
                    );
            assertRemoteViewsInflates(context, activeTripState, View.VISIBLE);

            PilgrimWidgetStateHelper.WidgetState footprintState =
                    new PilgrimWidgetStateHelper.WidgetState(
                            PilgrimWidgetStateHelper.Mode.RECENT_FOOTPRINT,
                            PilgrimWidgetStateHelper.EYEBROW_DIARY_FOOTPRINT,
                            "孤独摇滚！ · 下北泽 SHELTER",
                            "已打卡 6 站 · 3 部作品",
                            "",
                            0,
                            0,
                            "",
                            isDark,
                            themeKey
                    );
            assertRemoteViewsInflates(context, footprintState, View.GONE);

            PilgrimWidgetStateHelper.WidgetState emptyGuideState =
                    new PilgrimWidgetStateHelper.WidgetState(
                            PilgrimWidgetStateHelper.Mode.EMPTY_GUIDE,
                            PilgrimWidgetStateHelper.EYEBROW_EMPTY_GUIDE,
                            PilgrimWidgetStateHelper.TITLE_EMPTY_GUIDE,
                            PilgrimWidgetStateHelper.SUBTITLE_EMPTY_GUIDE,
                            "",
                            0,
                            0,
                            "",
                            isDark,
                            themeKey
                    );
            assertRemoteViewsInflates(context, emptyGuideState, View.GONE);
        }
    }

    @Test
    public void settingsDisplaysAddHomeWidgetRow() {
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            scenario.onActivity(activity -> {
                View row = activity.findViewById(R.id.rowAddHomeWidget);
                assertNotNull(row);
                assertEquals(View.VISIBLE, row.getVisibility());

                TextView tvTitle = row.findViewById(R.id.tvSettingTitle);
                TextView tvValue = row.findViewById(R.id.tvSettingValue);
                TextView tvBadge = row.findViewById(R.id.tvSettingBadge);
                assertNotNull(tvTitle);
                assertNotNull(tvValue);
                assertNotNull(tvBadge);
                assertEquals("4×2 晴空桌面小组件", tvTitle.getText().toString());
                assertEquals("添加到桌面", tvValue.getText().toString());
                assertEquals(View.VISIBLE, tvBadge.getVisibility());
                assertEquals("新", tvBadge.getText().toString());
            });
        }
    }

    private static void assertRemoteViewsInflates(
            Context context,
            PilgrimWidgetStateHelper.WidgetState state,
            int expectedProgressVisibility
    ) {
        RemoteViews rv = PilgrimAppWidgetProvider.buildRemoteViews(context, state);
        assertNotNull(rv);

        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            FrameLayout parent = new FrameLayout(context);
            View root = rv.apply(context, parent);
            assertNotNull("Inflated widget root must not be null", root);

            TextView tvEyebrow = root.findViewById(R.id.tvWidgetEyebrow);
            TextView tvTitle = root.findViewById(R.id.tvWidgetTitle);
            TextView tvSubtitle = root.findViewById(R.id.tvWidgetSubtitle);
            View layoutProgress = root.findViewById(R.id.layoutWidgetProgress);
            TextView tvProgressText = root.findViewById(R.id.tvWidgetProgressText);
            ProgressBar pbProgress = root.findViewById(R.id.pbWidgetProgress);
            View btnCamera = root.findViewById(R.id.btnWidgetCamera);
            View btnDiary = root.findViewById(R.id.btnWidgetDiary);
            View btnAgent = root.findViewById(R.id.btnWidgetAgent);

            assertNotNull(tvEyebrow);
            assertNotNull(tvTitle);
            assertNotNull(tvSubtitle);
            assertNotNull(layoutProgress);
            assertNotNull(tvProgressText);
            assertNotNull(pbProgress);
            assertNotNull(btnCamera);
            assertNotNull(btnDiary);
            assertNotNull(btnAgent);

            assertEquals(state.eyebrow, tvEyebrow.getText().toString());
            assertEquals(state.title, tvTitle.getText().toString());
            assertEquals(state.subtitle, tvSubtitle.getText().toString());
            assertEquals(expectedProgressVisibility, layoutProgress.getVisibility());

            if (expectedProgressVisibility == View.VISIBLE) {
                assertEquals(state.progressText, tvProgressText.getText().toString());
                assertEquals(state.progressPercent, pbProgress.getProgress());
            }

            assertEquals(View.VISIBLE, btnCamera.getVisibility());
            assertEquals(View.VISIBLE, btnDiary.getVisibility());
            assertEquals(View.VISIBLE, btnAgent.getVisibility());
        });
    }
}
