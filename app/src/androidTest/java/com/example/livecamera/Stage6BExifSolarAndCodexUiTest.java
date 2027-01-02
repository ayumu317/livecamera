package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RemoteViews;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.List;

@RunWith(AndroidJUnit4.class)
public class Stage6BExifSolarAndCodexUiTest {

    @Test
    public void solarWidgetProviderIsRegisteredAndInflatesCleanlyAcrossThemes() {
        Context context = ApplicationProvider.getApplicationContext();
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        assertNotNull(manager);

        ComponentName expected = new ComponentName(context, PilgrimSolarWidgetProvider.class);
        List<AppWidgetProviderInfo> providers = manager.getInstalledProviders();
        boolean registered = false;
        if (providers != null) {
            for (AppWidgetProviderInfo info : providers) {
                if (info != null && expected.equals(info.provider)) {
                    registered = true;
                    break;
                }
            }
        }
        assertTrue("Expected PilgrimSolarWidgetProvider to be registered", registered);

        PilgrimSolarWidgetHelper.TargetSpot spot = new PilgrimSolarWidgetHelper.TargetSpot(
                7,
                "台场一日巡礼",
                "东京国际展示场",
                35.6298,
                139.7942,
                true,
                false
        );
        boolean[] darkModes = new boolean[] { false, true };
        for (boolean dark : darkModes) {
            PilgrimSolarWidgetHelper.SolarWidgetState state = PilgrimSolarWidgetHelper.buildState(
                    spot,
                    1_795_849_800_000L,
                    dark,
                    dark ? AppThemeStyler.THEME_DARK : AppThemeStyler.THEME_DEFAULT
            );
            RemoteViews rv = PilgrimSolarWidgetProvider.buildRemoteViews(context, state);
            assertNotNull(rv);
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                FrameLayout parent = new FrameLayout(context);
                View root = rv.apply(context, parent);
                assertNotNull(root);
                TextView tvSpot = root.findViewById(R.id.tvSolarWidgetSpot);
                TextView tvPhase = root.findViewById(R.id.tvSolarWidgetPhase);
                TextView tvSunTimes = root.findViewById(R.id.tvSolarWidgetSunTimes);
                ProgressBar pbArc = root.findViewById(R.id.pbSolarWidgetArc);
                View btnCamera = root.findViewById(R.id.btnSolarWidgetCamera);
                View btnRefresh = root.findViewById(R.id.btnSolarWidgetRefresh);

                assertNotNull(tvSpot);
                assertNotNull(tvPhase);
                assertNotNull(tvSunTimes);
                assertNotNull(pbArc);
                assertNotNull(btnCamera);
                assertNotNull(btnRefresh);
                assertEquals("东京国际展示场", tvSpot.getText().toString());
            });
        }
    }

    @Test
    public void settingsDisplaysSolarWidgetPinRow() {
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            scenario.onActivity(activity -> {
                View row = activity.findViewById(R.id.rowAddSolarWidget);
                assertNotNull("Expected rowAddSolarWidget in SettingsActivity", row);
                assertEquals(View.VISIBLE, row.getVisibility());
                TextView tvTitle = row.findViewById(R.id.tvSettingTitle);
                TextView tvValue = row.findViewById(R.id.tvSettingValue);
                assertNotNull(tvTitle);
                assertNotNull(tvValue);
                assertEquals("4×2 黄金追光小组件", tvTitle.getText().toString());
                assertEquals("添加到桌面", tvValue.getText().toString());
            });
        }
    }

    @Test
    public void albumExifScannerSheetAndThemedDialogHelperRenderCleanly() {
        AlbumExifFootprintHelper.ScannedPhoto p1 = new AlbumExifFootprintHelper.ScannedPhoto(
                "content://media/external/images/media/1",
                "IMG_1.jpg",
                1_760_100_000_000L,
                "2026-11-28",
                35.6298,
                139.7942,
                "Camera"
        );
        AlbumExifFootprintHelper.ScannedPhoto p2 = new AlbumExifFootprintHelper.ScannedPhoto(
                "content://media/external/images/media/2",
                "IMG_2.jpg",
                1_759_900_000_000L,
                "2026-11-25",
                35.3067,
                139.5005,
                "Camera"
        );
        List<AlbumExifFootprintHelper.FootprintCluster> clusters =
                AlbumExifFootprintHelper.clusterPhotos(Arrays.asList(p1, p2), 5_000.0);
        AlbumExifFootprintHelper.ScanSummary summary =
                new AlbumExifFootprintHelper.ScanSummary(12, 2, clusters, false);

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                BottomSheetDialog sheet = AlbumExifScannerSheet.showWithSummary(activity, summary, null);
                assertNotNull("Expected AlbumExifScannerSheet to show cleanly", sheet);
                assertTrue(sheet.isShowing());
                sheet.dismiss();

                AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
                LinearLayout form = PilgrimThemedDialogHelper.createFormContainer(activity);
                form.addView(PilgrimThemedDialogHelper.createInfoCard(activity, palette, "测试行程信息"));
                EditText input = PilgrimThemedDialogHelper.createRoundedInput(activity, palette, "Asia/Tokyo", "例如 Asia/Tokyo");
                form.addView(input);
                AlertDialog styled = PilgrimThemedDialogHelper.showStyled(
                        activity,
                        PilgrimThemedDialogHelper.createBuilder(activity, "公交与步行比较")
                                .setView(form)
                                .setPositiveButton("查询交通方案", null)
                                .setNegativeButton("取消", null)
                );
                assertNotNull(styled);
                assertTrue(styled.isShowing());
                styled.dismiss();
            });
        }
    }
}
