package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;

public class PilgrimSolarHelperTest {

    @Test
    public void computeInitialBearingDegrees_cardinalAndIntercardinalDirections() {
        // Due North
        assertEquals(0.0, PilgrimSolarHelper.computeInitialBearingDegrees(0.0, 0.0, 1.0, 0.0), 0.1);
        // Due East
        assertEquals(90.0, PilgrimSolarHelper.computeInitialBearingDegrees(0.0, 0.0, 0.0, 1.0), 0.1);
        // Due South
        assertEquals(180.0, PilgrimSolarHelper.computeInitialBearingDegrees(1.0, 0.0, 0.0, 0.0), 0.1);
        // Due West
        assertEquals(270.0, PilgrimSolarHelper.computeInitialBearingDegrees(0.0, 1.0, 0.0, 0.0), 0.1);
        // Northeast & Southwest
        double ne = PilgrimSolarHelper.computeInitialBearingDegrees(0.0, 0.0, 1.0, 1.0);
        assertTrue("Expected NE near 45 deg, got " + ne, Math.abs(ne - 45.0) < 0.5);
        double sw = PilgrimSolarHelper.computeInitialBearingDegrees(1.0, 1.0, 0.0, 0.0);
        assertTrue("Expected SW near 225 deg, got " + sw, Math.abs(sw - 225.0) < 0.5);
        // Same point returns 0.0 cleanly
        assertEquals(0.0, PilgrimSolarHelper.computeInitialBearingDegrees(35.6297, 139.7939, 35.6297, 139.7939), 1e-6);
    }

    @Test
    public void computeRelativeTurnDegrees_handlesWraparoundAndAlignmentTolerance() {
        assertEquals(15.0f, PilgrimSolarHelper.computeRelativeTurnDegrees(355.0f, 10.0), 0.001f);
        assertEquals(-15.0f, PilgrimSolarHelper.computeRelativeTurnDegrees(10.0f, 355.0), 0.001f);
        assertEquals(180.0f, PilgrimSolarHelper.computeRelativeTurnDegrees(0.0f, 180.0), 0.001f);
        assertEquals(180.0f, PilgrimSolarHelper.computeRelativeTurnDegrees(180.0f, 0.0), 0.001f);
        assertEquals(2.0f, PilgrimSolarHelper.computeRelativeTurnDegrees(359.0f, 1.0), 0.001f);
        assertEquals(-2.0f, PilgrimSolarHelper.computeRelativeTurnDegrees(1.0f, 359.0), 0.001f);
        assertEquals(0.0f, PilgrimSolarHelper.computeRelativeTurnDegrees(90.0f, 90.0), 0.001f);

        assertEquals(12.0f, PilgrimSolarHelper.TARGET_ALIGNMENT_TOLERANCE_DEGREES, 0.001f);
        assertTrue(PilgrimSolarHelper.isAlignedWithTarget(0.0f));
        assertTrue(PilgrimSolarHelper.isAlignedWithTarget(12.0f));
        assertTrue(PilgrimSolarHelper.isAlignedWithTarget(-12.0f));
        assertFalse(PilgrimSolarHelper.isAlignedWithTarget(12.1f));
        assertFalse(PilgrimSolarHelper.isAlignedWithTarget(-12.1f));
        assertFalse(PilgrimSolarHelper.isAlignedWithTarget(180.0f));
    }

    @Test
    public void formatTurnGuidance_coversAllFourQuadrantsAndDistanceFormatting() {
        assertEquals("↑ 正对机位 · 前方 85m", PilgrimSolarHelper.formatTurnGuidance(0.0f, 85.0));
        assertEquals("↑ 正对机位 · 前方 <10m", PilgrimSolarHelper.formatTurnGuidance(-12.0f, 4.2));
        assertEquals("↗ 右转 24° · 前方 85m", PilgrimSolarHelper.formatTurnGuidance(24.0f, 85.0));
        assertEquals("↖ 左转 32° · 前方 85m", PilgrimSolarHelper.formatTurnGuidance(-32.0f, 85.0));
        assertEquals("↓ 机位在身后 · 距 85m", PilgrimSolarHelper.formatTurnGuidance(165.0f, 85.0));
        assertEquals("↓ 机位在身后 · 距 1.3km", PilgrimSolarHelper.formatTurnGuidance(-150.0f, 1260.0));
        assertEquals("↗ 右转 90° · 前方 2.4km", PilgrimSolarHelper.formatTurnGuidance(90.0f, 2350.0));
        assertEquals("↖ 左转 90° · 前方 120km", PilgrimSolarHelper.formatTurnGuidance(-90.0f, 120_400.0));
    }

    @Test
    public void compute_tokyoSummerAndWinterSolsticeSchedulesAreAccurate() {
        double tokyoLat = 35.6297;
        double tokyoLng = 139.7939;

        // Summer Solstice: 2026-06-21 12:00 JST (sunrise ~04:25, sunset ~19:00)
        long summerNoon = epochMillis("Asia/Tokyo", 2026, 6, 21, 12, 0);
        PilgrimSolarHelper.SolarSchedule summer = PilgrimSolarHelper.compute(tokyoLat, tokyoLng, summerNoon);
        assertEquals("Asia/Tokyo", summer.timeZoneId);
        assertChronologicalOrder(summer);
        assertTimeNear("04:25", summer.sunriseLabel, 5);
        assertTimeNear("19:00", summer.sunsetLabel, 5);
        assertTimeNear("19:30", summer.blueHourEndLabel, 6);
        assertEquals("日间光照", summer.currentPhaseLabel);
        assertFalse(summer.isGoldenOrBlueHour);
        assertTrue("Expected high summer noon elevation, got " + summer.currentElevationDegrees,
                summer.currentElevationDegrees > 74.0 && summer.currentElevationDegrees < 80.0);
        assertTrue(summer.currentAzimuthDegrees >= 0.0 && summer.currentAzimuthDegrees < 360.0);
        assertFalse(summer.lightingAdvice.isEmpty());
        assertFalse(summer.compactBadgeText.isEmpty());

        // Winter Solstice: 2026-12-21 16:10 JST (sunrise ~06:47, evening golden ~15:52-16:32)
        long winterGolden = epochMillis("Asia/Tokyo", 2026, 12, 21, 16, 10);
        PilgrimSolarHelper.SolarSchedule winter = PilgrimSolarHelper.compute(tokyoLat, tokyoLng, winterGolden);
        assertEquals("Asia/Tokyo", winter.timeZoneId);
        assertChronologicalOrder(winter);
        assertTimeNear("06:47", winter.sunriseLabel, 5);
        assertTimeNear("15:52", winter.eveningGoldenStartLabel, 6);
        assertTimeNear("16:32", winter.sunsetLabel, 5);
        assertTimeNear("17:00", winter.blueHourEndLabel, 6);
        assertEquals("傍晚黄金时刻", winter.currentPhaseLabel);
        assertTrue(winter.isGoldenOrBlueHour);
        assertTrue("Expected SW sun azimuth, got " + winter.currentAzimuthDegrees,
                winter.currentAzimuthDegrees > 220.0 && winter.currentAzimuthDegrees < 255.0);
        assertTrue("Expected low golden hour elevation, got " + winter.currentElevationDegrees,
                winter.currentElevationDegrees > 0.0 && winter.currentElevationDegrees < 7.0);
    }

    @Test
    public void compute_hangzhouSummerAndWinterSchedulesAndPhasesAreAccurate() {
        double hangzhouLat = 30.2489;
        double hangzhouLng = 120.1455;

        // Summer morning golden hour: 2026-06-21 05:15 CST (sunrise ~04:58, sunset ~19:04)
        long summerMorning = epochMillis("Asia/Shanghai", 2026, 6, 21, 5, 15);
        PilgrimSolarHelper.SolarSchedule summer = PilgrimSolarHelper.compute(hangzhouLat, hangzhouLng, summerMorning);
        assertEquals("Asia/Shanghai", summer.timeZoneId);
        assertChronologicalOrder(summer);
        assertTimeNear("04:58", summer.sunriseLabel, 5);
        assertTimeNear("19:04", summer.sunsetLabel, 5);
        assertEquals("晨间黄金时刻", summer.currentPhaseLabel);
        assertTrue(summer.isGoldenOrBlueHour);

        // Winter blue hour: 2026-12-21 17:18 CST (sunrise ~06:51, sunset ~17:05, blue end ~17:32)
        long winterBlue = epochMillis("Asia/Shanghai", 2026, 12, 21, 17, 18);
        PilgrimSolarHelper.SolarSchedule blue = PilgrimSolarHelper.compute(hangzhouLat, hangzhouLng, winterBlue);
        assertEquals("Asia/Shanghai", blue.timeZoneId);
        assertChronologicalOrder(blue);
        assertTimeNear("06:51", blue.sunriseLabel, 5);
        assertTimeNear("17:05", blue.sunsetLabel, 5);
        assertTimeNear("17:32", blue.blueHourEndLabel, 6);
        assertEquals("蓝调时刻", blue.currentPhaseLabel);
        assertTrue(blue.isGoldenOrBlueHour);
        assertTrue(blue.currentElevationDegrees < 0.0 && blue.currentElevationDegrees > -6.5);

        // Winter night: 2026-12-21 23:00 CST
        long winterNight = epochMillis("Asia/Shanghai", 2026, 12, 21, 23, 0);
        PilgrimSolarHelper.SolarSchedule night = PilgrimSolarHelper.compute(hangzhouLat, hangzhouLng, winterNight);
        assertEquals("星夜时段", night.currentPhaseLabel);
        assertFalse(night.isGoldenOrBlueHour);
    }

    @Test
    public void compute_nonAsiaTimezoneFallbackAndPolarLatitudesHandledGracefully() {
        long equinoxNoonUtc = epochMillis("UTC", 2026, 3, 21, 17, 0);
        PilgrimSolarHelper.SolarSchedule nyc = PilgrimSolarHelper.compute(40.7128, -74.0060, equinoxNoonUtc);
        assertEquals("GMT-5", nyc.timeZoneId);
        assertChronologicalOrder(nyc);

        PilgrimSolarHelper.SolarSchedule london = PilgrimSolarHelper.compute(51.5074, -0.1278, equinoxNoonUtc);
        assertEquals("GMT+0", london.timeZoneId);
        assertChronologicalOrder(london);

        // Svalbard midnight sun (June 21) -> sunrise/sunset do not occur ("--:--")
        long arcticSummer = epochMillis("UTC", 2026, 6, 21, 12, 0);
        PilgrimSolarHelper.SolarSchedule svalbard = PilgrimSolarHelper.compute(78.2232, 15.6267, arcticSummer);
        assertEquals("--:--", svalbard.sunriseLabel);
        assertEquals("--:--", svalbard.sunsetLabel);
        assertEquals("日间光照", svalbard.currentPhaseLabel);
        assertTrue(svalbard.currentElevationDegrees > 10.0);
    }

    @Test
    public void formatLightingRelativeToTarget_classifiesAllRegimesAccurately() {
        // Below or at horizon -> blue hour / night
        assertEquals("蓝调/夜景时段", PilgrimSolarHelper.formatLightingRelativeToTarget(240.0, 240.0, 0.0));
        assertEquals("蓝调/夜景时段", PilgrimSolarHelper.formatLightingRelativeToTarget(240.0, 60.0, -3.5));

        // Backlit (<= 45 deg separation, including wraparound across 0/360)
        assertEquals("逆光剪影", PilgrimSolarHelper.formatLightingRelativeToTarget(180.0, 180.0, 18.0));
        assertEquals("逆光剪影", PilgrimSolarHelper.formatLightingRelativeToTarget(350.0, 10.0, 18.0));
        assertEquals("逆光剪影", PilgrimSolarHelper.formatLightingRelativeToTarget(225.0, 180.0, 18.0));

        // Frontlit (>= 135 deg separation)
        assertEquals("顺光通透", PilgrimSolarHelper.formatLightingRelativeToTarget(0.0, 180.0, 22.0));
        assertEquals("顺光通透", PilgrimSolarHelper.formatLightingRelativeToTarget(45.0, 180.0, 22.0));
        assertEquals("顺光通透", PilgrimSolarHelper.formatLightingRelativeToTarget(160.0, 10.0, 22.0));

        // Sidelit (between 45 and 135 deg)
        assertEquals("侧光立体", PilgrimSolarHelper.formatLightingRelativeToTarget(90.0, 180.0, 25.0));
        assertEquals("侧光立体", PilgrimSolarHelper.formatLightingRelativeToTarget(270.0, 180.0, 25.0));
        assertEquals("侧光立体", PilgrimSolarHelper.formatLightingRelativeToTarget(134.0, 180.0, 25.0));
    }

    @Test
    public void nanAndInvalidCoordinates_returnSafeFallbacksWithoutThrowing() {
        long now = 1_780_000_000_000L;
        PilgrimSolarHelper.SolarSchedule nanLat = PilgrimSolarHelper.compute(Double.NaN, 139.7939, now);
        assertInvalidScheduleFallback(nanLat);

        PilgrimSolarHelper.SolarSchedule infLng = PilgrimSolarHelper.compute(35.6297, Double.POSITIVE_INFINITY, now);
        assertInvalidScheduleFallback(infLng);

        PilgrimSolarHelper.SolarSchedule outOfRangeLat = PilgrimSolarHelper.compute(95.0, 139.7939, now);
        assertInvalidScheduleFallback(outOfRangeLat);

        PilgrimSolarHelper.SolarSchedule outOfRangeLng = PilgrimSolarHelper.compute(35.6297, -185.0, now);
        assertInvalidScheduleFallback(outOfRangeLng);

        assertEquals(0.0, PilgrimSolarHelper.computeInitialBearingDegrees(Double.NaN, 139.0, 35.0, 139.0), 1e-6);
        assertEquals(0.0, PilgrimSolarHelper.computeInitialBearingDegrees(35.0, 139.0, 95.0, 139.0), 1e-6);
        assertEquals(0.0f, PilgrimSolarHelper.computeRelativeTurnDegrees(Float.NaN, 90.0), 1e-6f);
        assertEquals(0.0f, PilgrimSolarHelper.computeRelativeTurnDegrees(45.0f, Double.NaN), 1e-6f);
        assertFalse(PilgrimSolarHelper.isAlignedWithTarget(Float.NaN));
        assertFalse(PilgrimSolarHelper.isAlignedWithTarget(Float.POSITIVE_INFINITY));

        String safeGuidance = PilgrimSolarHelper.formatTurnGuidance(Float.NaN, Double.NaN);
        assertNotNull(safeGuidance);
        assertFalse(safeGuidance.contains("NaN"));
        assertTrue(safeGuidance.contains("--"));

        assertEquals("蓝调/夜景时段", PilgrimSolarHelper.formatLightingRelativeToTarget(Double.NaN, 90.0, Double.NaN));
    }

    @Test
    public void bearingDialView_tracksDeterministicTurnDegreesAndSanitizesEdgeAngles() {
        PilgrimBearingDialView dial = new PilgrimBearingDialView(null);
        assertEquals(0.0f, dial.getDisplayedTurnDegrees(), 0.001f);

        dial.setTargetState(24.5f, false);
        assertEquals(24.5f, dial.getDisplayedTurnDegrees(), 0.001f);

        dial.setTargetState(-180.0f, false);
        assertEquals(180.0f, dial.getDisplayedTurnDegrees(), 0.001f);

        dial.setTargetState(375.0f, false);
        assertEquals(15.0f, dial.getDisplayedTurnDegrees(), 0.001f);

        dial.setTargetState(Float.NaN, true);
        assertEquals(0.0f, dial.getDisplayedTurnDegrees(), 0.001f);

        dial.setSunRelativeAngle(-45.0f, true);
        dial.setThemeColors(0xFF5B6CFF, 0xFF10B981, 0xCC0E1324, 0x66DCE3FA);
    }

    private static void assertInvalidScheduleFallback(PilgrimSolarHelper.SolarSchedule schedule) {
        assertNotNull(schedule);
        assertEquals("--:--", schedule.sunriseLabel);
        assertEquals("--:--", schedule.morningGoldenEndLabel);
        assertEquals("--:--", schedule.eveningGoldenStartLabel);
        assertEquals("--:--", schedule.sunsetLabel);
        assertEquals("--:--", schedule.blueHourEndLabel);
        assertFalse(schedule.isGoldenOrBlueHour);
        assertNotNull(schedule.currentPhaseLabel);
        assertNotNull(schedule.lightingAdvice);
        assertNotNull(schedule.compactBadgeText);
    }

    private static void assertChronologicalOrder(PilgrimSolarHelper.SolarSchedule schedule) {
        int sunrise = parseMinutes(schedule.sunriseLabel);
        int morningGoldenEnd = parseMinutes(schedule.morningGoldenEndLabel);
        int eveningGoldenStart = parseMinutes(schedule.eveningGoldenStartLabel);
        int sunset = parseMinutes(schedule.sunsetLabel);
        int blueHourEnd = parseMinutes(schedule.blueHourEndLabel);

        assertTrue("Expected sunrise < morningGoldenEnd: " + schedule.sunriseLabel + " vs " + schedule.morningGoldenEndLabel,
                sunrise < morningGoldenEnd);
        assertTrue("Expected morningGoldenEnd < eveningGoldenStart: " + schedule.morningGoldenEndLabel + " vs " + schedule.eveningGoldenStartLabel,
                morningGoldenEnd < eveningGoldenStart);
        assertTrue("Expected eveningGoldenStart < sunset: " + schedule.eveningGoldenStartLabel + " vs " + schedule.sunsetLabel,
                eveningGoldenStart < sunset);
        assertTrue("Expected sunset < blueHourEnd: " + schedule.sunsetLabel + " vs " + schedule.blueHourEndLabel,
                sunset < blueHourEnd);
    }

    private static void assertTimeNear(String expectedHhMm, String actualHhMm, int toleranceMinutes) {
        int expected = parseMinutes(expectedHhMm);
        int actual = parseMinutes(actualHhMm);
        int diff = Math.abs(actual - expected);
        assertTrue(
                "Expected time near " + expectedHhMm + " (+/-" + toleranceMinutes + "m), got " + actualHhMm,
                diff <= toleranceMinutes
        );
    }

    private static int parseMinutes(String hhMm) {
        assertNotNull(hhMm);
        assertTrue("Invalid HH:mm label: " + hhMm, hhMm.matches("\\d{2}:\\d{2}"));
        String[] parts = hhMm.split(":");
        return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
    }

    private static long epochMillis(String tzId, int year, int month1Based, int day, int hour, int minute) {
        GregorianCalendar cal = new GregorianCalendar(TimeZone.getTimeZone(tzId), Locale.US);
        cal.set(year, month1Based - 1, day, hour, minute, 0);
        cal.set(GregorianCalendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }
}
