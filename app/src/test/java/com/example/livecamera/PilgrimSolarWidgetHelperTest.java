package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PilgrimSolarWidgetHelperTest {

    @Test
    public void resolveTargetSpot_prioritizesNextUncheckedPlanStopWithCoords() {
        List<DepartureNotificationHelper.StopEntry> stops = Arrays.asList(
                new DepartureNotificationHelper.StopEntry("stop_1", "上野駅", "东京都台东区", 35.7141, 139.7774, true),
                new DepartureNotificationHelper.StopEntry("stop_2", "秋叶原电气街", "东京都千代田区", 35.6984, 139.7731, true),
                new DepartureNotificationHelper.StopEntry("stop_3", "东京国际展示场", "东京都江东区", 35.6298, 139.7942, true)
        );
        Set<String> checked = new HashSet<>(Collections.singletonList("stop_1"));

        PilgrimSolarWidgetHelper.TargetSpot target = PilgrimSolarWidgetHelper.resolveTargetSpot(
                42,
                "东京圣地巡礼",
                stops,
                checked,
                null,
                null
        );

        assertTrue(target.fromActivePlan);
        assertFalse(target.isDemoFallback);
        assertEquals(42, target.planId);
        assertEquals("秋叶原电气街", target.spotName);
        assertEquals(35.6984, target.latitude, 0.0001);
        assertEquals(139.7731, target.longitude, 0.0001);
    }

    @Test
    public void resolveTargetSpot_fallsBackToDiarySpotThenDemoPreview() {
        PilgrimSolarWidgetHelper.TargetSpot diarySpot = new PilgrimSolarWidgetHelper.TargetSpot(
                0,
                "",
                "镰仓高校前平交道",
                35.3067,
                139.5005,
                false,
                false
        );
        PilgrimSolarWidgetHelper.TargetSpot resolvedDiary = PilgrimSolarWidgetHelper.resolveTargetSpot(
                0,
                "",
                Collections.emptyList(),
                Collections.emptySet(),
                null,
                diarySpot
        );
        assertFalse(resolvedDiary.fromActivePlan);
        assertFalse(resolvedDiary.isDemoFallback);
        assertEquals("镰仓高校前平交道", resolvedDiary.spotName);

        PilgrimSolarWidgetHelper.TargetSpot resolvedDemo = PilgrimSolarWidgetHelper.resolveTargetSpot(
                0,
                "",
                Collections.emptyList(),
                Collections.emptySet(),
                null,
                null
        );
        assertTrue(resolvedDemo.isDemoFallback);
        assertEquals(PilgrimSolarWidgetHelper.DEMO_SPOT_NAME, resolvedDemo.spotName);
        assertTrue(resolvedDemo.hasValidCoordinate());
    }

    @Test
    public void buildState_computesOfflineNoaaScheduleAndThemeTokens() {
        PilgrimSolarWidgetHelper.TargetSpot target = new PilgrimSolarWidgetHelper.TargetSpot(
                18,
                "江之岛一日追光",
                "江之岛展望灯台",
                35.2998,
                139.4785,
                true,
                false
        );
        // 2026-11-28 07:10 UTC = 16:10 JST (near sunset / evening golden hour in Japan winter)
        long epochMillis = 1_795_849_800_000L;

        PilgrimSolarWidgetHelper.SolarWidgetState state = PilgrimSolarWidgetHelper.buildState(
                target,
                epochMillis,
                true,
                AppThemeStyler.THEME_DARK
        );

        assertTrue(state.eyebrow.contains(PilgrimSolarWidgetHelper.EYEBROW_NEXT_STOP));
        assertEquals("江之岛展望灯台", state.spotName);
        assertTrue(state.sunTimesLine.contains("日出"));
        assertTrue(state.sunTimesLine.contains("日落"));
        assertTrue(state.sunTimesLine.contains("蓝调"));
        assertFalse(state.goldenWindowLine.isEmpty());
        assertEquals(18, state.planId);
        assertTrue(state.hasRealTarget);
        assertTrue(state.isDarkTheme);
        assertEquals(AppThemeStyler.THEME_DARK, state.themeKey);
        assertTrue(state.daylightProgressPercent >= 0 && state.daylightProgressPercent <= 100);
    }

    @Test
    public void computeDaylightProgressPercent_tracksHorizonArcMonotonically() {
        assertEquals(0, PilgrimSolarWidgetHelper.computeDaylightProgressPercent("06:30", "17:00", -12.0, 90.0));
        assertEquals(4, PilgrimSolarWidgetHelper.computeDaylightProgressPercent("06:30", "17:00", -2.0, 100.0));
        assertEquals(96, PilgrimSolarWidgetHelper.computeDaylightProgressPercent("06:30", "17:00", -2.0, 260.0));

        int morning = PilgrimSolarWidgetHelper.computeDaylightProgressPercent("06:30", "17:00", 20.0, 120.0);
        int noon = PilgrimSolarWidgetHelper.computeDaylightProgressPercent("06:30", "17:00", 60.0, 175.0);
        int evening = PilgrimSolarWidgetHelper.computeDaylightProgressPercent("06:30", "17:00", 12.0, 245.0);

        assertTrue("Morning progress should be < noon", morning < noon);
        assertTrue("Noon progress should be < evening", noon < evening);
    }
}
