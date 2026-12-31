package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

public class SceneCurtainVideoExporterTest {

    @Test
    public void timelineCurveSweepsSmoothlyAndEndsOnHalfSplitWithSeal() {
        int total = SceneCurtainVideoExporter.DEFAULT_TOTAL_FRAMES;

        SceneCurtainVideoExporter.TimelineFrameState start =
                SceneCurtainVideoExporter.evaluateTimeline(0, total);
        assertEquals(1.0f, start.curtainFraction, 1e-4f);
        assertEquals(0.0f, start.stampAlpha, 1e-4f);
        assertEquals("原片定格", start.phaseLabel);

        // Mid-sweep should smoothly decrease from 1.0 -> 0.0
        SceneCurtainVideoExporter.TimelineFrameState sweepEarly =
                SceneCurtainVideoExporter.evaluateTimeline(24, total);
        SceneCurtainVideoExporter.TimelineFrameState sweepMid =
                SceneCurtainVideoExporter.evaluateTimeline(40, total);
        SceneCurtainVideoExporter.TimelineFrameState sweepLate =
                SceneCurtainVideoExporter.evaluateTimeline(56, total);
        assertTrue(sweepEarly.curtainFraction > sweepMid.curtainFraction);
        assertTrue(sweepMid.curtainFraction > sweepLate.curtainFraction);
        assertEquals("拉帘穿梭", sweepMid.phaseLabel);

        // Real-shot hold shows full real photo (curtain == 0) while seal fades in
        SceneCurtainVideoExporter.TimelineFrameState realHold =
                SceneCurtainVideoExporter.evaluateTimeline(74, total);
        assertEquals(0.0f, realHold.curtainFraction, 1e-4f);
        assertTrue(realHold.stampAlpha > 0.5f);
        assertEquals("实拍定格", realHold.phaseLabel);

        // Finale settles cleanly at 50/50 split with full seal opacity
        SceneCurtainVideoExporter.TimelineFrameState end =
                SceneCurtainVideoExporter.evaluateTimeline(total - 1, total);
        assertEquals(0.50f, end.curtainFraction, 1e-4f);
        assertEquals(1.0f, end.stampAlpha, 1e-4f);
        assertEquals(1.0f, end.stampScale, 1e-4f);
        assertEquals("双景同框", end.phaseLabel);
    }

    @Test
    public void timelineHandlesOutOfBoundsIndicesSafely() {
        SceneCurtainVideoExporter.TimelineFrameState negative =
                SceneCurtainVideoExporter.evaluateTimeline(-5, 60);
        SceneCurtainVideoExporter.TimelineFrameState overflow =
                SceneCurtainVideoExporter.evaluateTimeline(999, 60);
        SceneCurtainVideoExporter.TimelineFrameState tiny =
                SceneCurtainVideoExporter.evaluateTimeline(0, 1);

        assertEquals(1.0f, negative.curtainFraction, 1e-4f);
        assertEquals(0.50f, overflow.curtainFraction, 1e-4f);
        assertEquals(1.0f, tiny.curtainFraction, 1e-4f);
    }

    @Test
    public void presentationTimestampsAdvanceMonotonicallyAt30Fps() {
        assertEquals(0L, SceneCurtainVideoExporter.computePresentationTimeUs(0, 30));
        assertEquals(33_333L, SceneCurtainVideoExporter.computePresentationTimeUs(1, 30));
        assertEquals(1_000_000L, SceneCurtainVideoExporter.computePresentationTimeUs(30, 30));
        assertEquals(4_000_000L, SceneCurtainVideoExporter.computePresentationTimeUs(120, 30));
    }

    @Test
    public void mediaStoreVideoHelperFormatsMoviesPilgrimCameraMp4Names() {
        assertEquals("Movies/巡礼相机", MediaStoreSaveHelper.VIDEO_ALBUM_RELATIVE_PATH);

        TimeZone shanghai = TimeZone.getTimeZone("Asia/Shanghai");
        Calendar cal = Calendar.getInstance(shanghai);
        cal.clear();
        cal.set(2026, Calendar.DECEMBER, 31, 12, 5, 9);
        long fixedMs = cal.getTimeInMillis();

        assertEquals(
                "pilgrim_curtain_台场_20261231_120509.mp4",
                MediaStoreSaveHelper.buildVideoExportDisplayName("pilgrim_curtain_台场.mp4", fixedMs, shanghai)
        );
    }
}
