package com.example.livecamera;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class GhostCamera3ControlsTest {

    @Test
    public void nextTimerSeconds_cyclesZeroThreeFiveZeroAndHandlesBoundaries() {
        assertEquals(3, GhostOverlayCameraActivity.nextTimerSeconds(0));
        assertEquals(5, GhostOverlayCameraActivity.nextTimerSeconds(3));
        assertEquals(0, GhostOverlayCameraActivity.nextTimerSeconds(5));

        // Negative and intermediate boundary values
        assertEquals(3, GhostOverlayCameraActivity.nextTimerSeconds(-1));
        assertEquals(3, GhostOverlayCameraActivity.nextTimerSeconds(Integer.MIN_VALUE));
        assertEquals(5, GhostOverlayCameraActivity.nextTimerSeconds(1));
        assertEquals(5, GhostOverlayCameraActivity.nextTimerSeconds(2));
        assertEquals(0, GhostOverlayCameraActivity.nextTimerSeconds(4));
        assertEquals(0, GhostOverlayCameraActivity.nextTimerSeconds(10));
        assertEquals(0, GhostOverlayCameraActivity.nextTimerSeconds(Integer.MAX_VALUE));

        // Full sequential state loop
        int state = 0;
        state = GhostOverlayCameraActivity.nextTimerSeconds(state);
        assertEquals(3, state);
        state = GhostOverlayCameraActivity.nextTimerSeconds(state);
        assertEquals(5, state);
        state = GhostOverlayCameraActivity.nextTimerSeconds(state);
        assertEquals(0, state);
    }

    @Test
    public void clampZoomRatio_enforcesBoundsAndSanitizesNanInfiniteAndInvalidRanges() {
        // Normal range [1.0, 6.0]
        assertEquals(1.0f, GhostOverlayCameraActivity.clampZoomRatio(1.0f, 1.0f, 6.0f), 0.0001f);
        assertEquals(2.5f, GhostOverlayCameraActivity.clampZoomRatio(2.5f, 1.0f, 6.0f), 0.0001f);
        assertEquals(6.0f, GhostOverlayCameraActivity.clampZoomRatio(6.0f, 1.0f, 6.0f), 0.0001f);
        assertEquals(1.0f, GhostOverlayCameraActivity.clampZoomRatio(0.4f, 1.0f, 6.0f), 0.0001f);
        assertEquals(1.0f, GhostOverlayCameraActivity.clampZoomRatio(-2.0f, 1.0f, 6.0f), 0.0001f);
        assertEquals(6.0f, GhostOverlayCameraActivity.clampZoomRatio(12.0f, 1.0f, 6.0f), 0.0001f);

        // Ultrawide range [0.5, 6.0]
        assertEquals(0.6f, GhostOverlayCameraActivity.clampZoomRatio(0.6f, 0.5f, 6.0f), 0.0001f);
        assertEquals(0.5f, GhostOverlayCameraActivity.clampZoomRatio(0.2f, 0.5f, 6.0f), 0.0001f);

        // NaN & Infinite requested values fall back to safeMin
        assertEquals(1.0f, GhostOverlayCameraActivity.clampZoomRatio(Float.NaN, 1.0f, 6.0f), 0.0001f);
        assertEquals(0.5f, GhostOverlayCameraActivity.clampZoomRatio(Float.NaN, 0.5f, 6.0f), 0.0001f);
        assertEquals(1.0f, GhostOverlayCameraActivity.clampZoomRatio(Float.POSITIVE_INFINITY, 1.0f, 6.0f), 0.0001f);
        assertEquals(1.0f, GhostOverlayCameraActivity.clampZoomRatio(Float.NEGATIVE_INFINITY, 1.0f, 6.0f), 0.0001f);

        // Invalid minZoom (<= 0, NaN, Infinite) falls back to 1.0f
        assertEquals(1.0f, GhostOverlayCameraActivity.clampZoomRatio(0.5f, 0.0f, 4.0f), 0.0001f);
        assertEquals(1.0f, GhostOverlayCameraActivity.clampZoomRatio(0.5f, -1.0f, 4.0f), 0.0001f);
        assertEquals(2.0f, GhostOverlayCameraActivity.clampZoomRatio(2.0f, Float.NaN, 4.0f), 0.0001f);
        assertEquals(2.0f, GhostOverlayCameraActivity.clampZoomRatio(2.0f, Float.POSITIVE_INFINITY, 4.0f), 0.0001f);

        // Invalid maxZoom (< safeMin, NaN, Infinite) clamps to safeMin
        assertEquals(1.5f, GhostOverlayCameraActivity.clampZoomRatio(3.0f, 1.5f, 1.0f), 0.0001f);
        assertEquals(1.5f, GhostOverlayCameraActivity.clampZoomRatio(3.0f, 1.5f, Float.NaN), 0.0001f);
        assertEquals(1.5f, GhostOverlayCameraActivity.clampZoomRatio(3.0f, 1.5f, Float.NEGATIVE_INFINITY), 0.0001f);
        assertEquals(1.0f, GhostOverlayCameraActivity.clampZoomRatio(Float.NaN, Float.NaN, Float.NaN), 0.0001f);
    }

    @Test
    public void formatZoomLabel_formatsOneDecimalAndSanitizesInvalidValues() {
        assertEquals("1.0x", GhostOverlayCameraActivity.formatZoomLabel(1.0f));
        assertEquals("0.6x", GhostOverlayCameraActivity.formatZoomLabel(0.6f));
        assertEquals("2.0x", GhostOverlayCameraActivity.formatZoomLabel(2.0f));
        assertEquals("2.3x", GhostOverlayCameraActivity.formatZoomLabel(2.34f));
        assertEquals("2.4x", GhostOverlayCameraActivity.formatZoomLabel(2.36f));
        assertEquals("6.0x", GhostOverlayCameraActivity.formatZoomLabel(6.0f));

        // NaN, Infinite, zero, and negative fallback to 1.0x
        assertEquals("1.0x", GhostOverlayCameraActivity.formatZoomLabel(Float.NaN));
        assertEquals("1.0x", GhostOverlayCameraActivity.formatZoomLabel(Float.POSITIVE_INFINITY));
        assertEquals("1.0x", GhostOverlayCameraActivity.formatZoomLabel(Float.NEGATIVE_INFINITY));
        assertEquals("1.0x", GhostOverlayCameraActivity.formatZoomLabel(0.0f));
        assertEquals("1.0x", GhostOverlayCameraActivity.formatZoomLabel(-3.2f));
    }

    @Test
    public void nextCycleZoomRatio_cyclesThroughSupportedZoomStops() {
        assertEquals(2.0f, GhostOverlayCameraActivity.nextCycleZoomRatio(1.0f, 1.0f, 6.0f), 0.0001f);
        assertEquals(3.0f, GhostOverlayCameraActivity.nextCycleZoomRatio(2.0f, 1.0f, 6.0f), 0.0001f);
        assertEquals(1.0f, GhostOverlayCameraActivity.nextCycleZoomRatio(3.0f, 1.0f, 6.0f), 0.0001f);

        // Ultrawide returns to 1.0x first
        assertEquals(1.0f, GhostOverlayCameraActivity.nextCycleZoomRatio(0.6f, 0.5f, 6.0f), 0.0001f);

        // Clamped hardware max = 2.5x cycles 1.0 -> 2.0 -> 2.5 -> 1.0
        assertEquals(2.0f, GhostOverlayCameraActivity.nextCycleZoomRatio(1.0f, 1.0f, 2.5f), 0.0001f);
        assertEquals(2.5f, GhostOverlayCameraActivity.nextCycleZoomRatio(2.0f, 1.0f, 2.5f), 0.0001f);
        assertEquals(1.0f, GhostOverlayCameraActivity.nextCycleZoomRatio(2.5f, 1.0f, 2.5f), 0.0001f);

        // Fixed 1.0x hardware stays 1.0x
        assertEquals(1.0f, GhostOverlayCameraActivity.nextCycleZoomRatio(1.0f, 1.0f, 1.0f), 0.0001f);
    }
}
