package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GhostCameraSensorHelperTest {

    @Test
    public void computeRollDegrees_uprightPortraitAndFlatHoldAreLevelZero() {
        assertEquals(0f, GhostCameraSensorHelper.computeRollDegrees(0f, 9.81f, 0f), 0.01f);
        assertEquals(0f, GhostCameraSensorHelper.computeRollDegrees(0f, 6.93f, 6.93f), 0.01f);
        assertEquals(0f, GhostCameraSensorHelper.computeRollDegrees(0f, 0f, 9.81f), 0.01f);
        assertEquals(0f, GhostCameraSensorHelper.computeRollDegrees(0f, 0f, 0f), 0.01f);
        assertEquals(0f, GhostCameraSensorHelper.computeRollDegrees(Float.NaN, 9.81f, 0f), 0.01f);
    }

    @Test
    public void computeRollDegrees_tiltedVectorsReturnExpectedSignedAnglesWithinRange() {
        assertEquals(45f, GhostCameraSensorHelper.computeRollDegrees(6.93f, 6.93f, 0f), 0.2f);
        assertEquals(-45f, GhostCameraSensorHelper.computeRollDegrees(-6.93f, 6.93f, 0f), 0.2f);
        assertEquals(30f, GhostCameraSensorHelper.computeRollDegrees(4.905f, 8.496f, 0f), 0.2f);
        assertEquals(-30f, GhostCameraSensorHelper.computeRollDegrees(-4.905f, 8.496f, 0f), 0.2f);
        assertEquals(90f, GhostCameraSensorHelper.computeRollDegrees(9.81f, 0f, 0f), 0.01f);
        assertEquals(-90f, GhostCameraSensorHelper.computeRollDegrees(-9.81f, 0f, 0f), 0.01f);
    }

    @Test
    public void isLevelAligned_respectsToleranceBoundary() {
        assertTrue(GhostCameraSensorHelper.isLevelAligned(0f));
        assertTrue(GhostCameraSensorHelper.isLevelAligned(1.5f));
        assertTrue(GhostCameraSensorHelper.isLevelAligned(-1.5f));
        assertTrue(GhostCameraSensorHelper.isLevelAligned(0.8f));
        assertFalse(GhostCameraSensorHelper.isLevelAligned(1.51f));
        assertFalse(GhostCameraSensorHelper.isLevelAligned(-1.51f));
        assertFalse(GhostCameraSensorHelper.isLevelAligned(15f));
        assertFalse(GhostCameraSensorHelper.isLevelAligned(Float.NaN));
        assertFalse(GhostCameraSensorHelper.isLevelAligned(Float.POSITIVE_INFINITY));
    }

    @Test
    public void normalizeAzimuthDegrees_wrapsAllAnglesIntoZeroToThreeSixtyExclusive() {
        assertEquals(0f, GhostCameraSensorHelper.normalizeAzimuthDegrees(0f), 0.001f);
        assertEquals(0f, GhostCameraSensorHelper.normalizeAzimuthDegrees(-0f), 0.001f);
        assertEquals(0f, GhostCameraSensorHelper.normalizeAzimuthDegrees(360f), 0.001f);
        assertEquals(0f, GhostCameraSensorHelper.normalizeAzimuthDegrees(-360f), 0.001f);
        assertEquals(359f, GhostCameraSensorHelper.normalizeAzimuthDegrees(-1f), 0.001f);
        assertEquals(270f, GhostCameraSensorHelper.normalizeAzimuthDegrees(-90f), 0.001f);
        assertEquals(90f, GhostCameraSensorHelper.normalizeAzimuthDegrees(450f), 0.001f);
        assertEquals(5.5f, GhostCameraSensorHelper.normalizeAzimuthDegrees(725.5f), 0.001f);
        assertEquals(354.5f, GhostCameraSensorHelper.normalizeAzimuthDegrees(-725.5f), 0.001f);
        assertEquals(0f, GhostCameraSensorHelper.normalizeAzimuthDegrees(Float.NaN), 0.001f);

        float tinyNegative = GhostCameraSensorHelper.normalizeAzimuthDegrees(-1e-7f);
        assertTrue(tinyNegative >= 0f && tinyNegative < 360f);
    }

    @Test
    public void smoothAngleDegrees_handlesShortestArcAndWraparound() {
        assertEquals(20f, GhostCameraSensorHelper.smoothAngleDegrees(10f, 30f, 0.5f), 0.01f);
        assertEquals(0f, GhostCameraSensorHelper.smoothAngleDegrees(359f, 1f, 0.5f), 0.01f);
        assertEquals(359.5f, GhostCameraSensorHelper.smoothAngleDegrees(359f, 1f, 0.25f), 0.01f);
        assertEquals(0f, GhostCameraSensorHelper.smoothAngleDegrees(1f, 359f, 0.5f), 0.01f);
        assertEquals(0.5f, GhostCameraSensorHelper.smoothAngleDegrees(1f, 359f, 0.25f), 0.01f);
        assertEquals(0f, GhostCameraSensorHelper.smoothAngleDegrees(350f, 10f, 0.5f), 0.01f);
        assertEquals(359f, GhostCameraSensorHelper.smoothAngleDegrees(359f, 1f, 0f), 0.01f);
        assertEquals(1f, GhostCameraSensorHelper.smoothAngleDegrees(359f, 1f, 1f), 0.01f);
    }

    @Test
    public void formatCompassDirection_formatsAllEightChineseSectorsAndBoundaries() {
        assertEquals("正北 0°", GhostCameraSensorHelper.formatCompassDirection(0f));
        assertEquals("正北 0°", GhostCameraSensorHelper.formatCompassDirection(359.7f));
        assertEquals("正北 359°", GhostCameraSensorHelper.formatCompassDirection(359f));
        assertEquals("正北 22°", GhostCameraSensorHelper.formatCompassDirection(22f));
        assertEquals("东北 23°", GhostCameraSensorHelper.formatCompassDirection(23f));
        assertEquals("东北 45°", GhostCameraSensorHelper.formatCompassDirection(45f));
        assertEquals("正东 90°", GhostCameraSensorHelper.formatCompassDirection(90f));
        assertEquals("东南 132°", GhostCameraSensorHelper.formatCompassDirection(132f));
        assertEquals("正南 180°", GhostCameraSensorHelper.formatCompassDirection(180f));
        assertEquals("西南 225°", GhostCameraSensorHelper.formatCompassDirection(225f));
        assertEquals("正西 270°", GhostCameraSensorHelper.formatCompassDirection(270f));
        assertEquals("西北 315°", GhostCameraSensorHelper.formatCompassDirection(315f));
        assertEquals("西北 315°", GhostCameraSensorHelper.formatCompassDirection(-45f));
        assertEquals("西北 337°", GhostCameraSensorHelper.formatCompassDirection(337f));
        assertEquals("正北 338°", GhostCameraSensorHelper.formatCompassDirection(338f));
    }
}
