package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SceneCompareExportTest {

    @Test
    public void alignmentClampBoundsAndNaNSafety() {
        assertEquals(SceneCompareView.MIN_REAL_SCALE, SceneCompareView.clampScale(0.25f), 1e-4f);
        assertEquals(SceneCompareView.MAX_REAL_SCALE, SceneCompareView.clampScale(4.5f), 1e-4f);
        assertEquals(1.35f, SceneCompareView.clampScale(1.35f), 1e-4f);
        assertEquals(SceneCompareView.DEFAULT_REAL_SCALE, SceneCompareView.clampScale(Float.NaN), 1e-4f);
        assertEquals(SceneCompareView.DEFAULT_REAL_SCALE, SceneCompareView.clampScale(Float.POSITIVE_INFINITY), 1e-4f);

        float limitAtDefault = SceneCompareView.maxOffsetFractionForScale(1.0f);
        float limitAtMaxZoom = SceneCompareView.maxOffsetFractionForScale(SceneCompareView.MAX_REAL_SCALE);
        assertTrue(limitAtDefault > 0.2f);
        assertTrue(limitAtMaxZoom > limitAtDefault);

        assertEquals(limitAtDefault, SceneCompareView.clampOffsetFraction(2.0f, 1.0f), 1e-4f);
        assertEquals(-limitAtDefault, SceneCompareView.clampOffsetFraction(-2.0f, 1.0f), 1e-4f);
        assertEquals(0f, SceneCompareView.clampOffsetFraction(Float.NaN, 1.2f), 1e-4f);
    }

    @Test
    public void alignmentStateTracksCustomChangesAndResetsCleanly() {
        SceneCompareView.AlignmentState state = new SceneCompareView.AlignmentState();
        assertFalse(state.hasCustomAlignment());
        assertEquals(1.0f, state.getScale(), 1e-4f);
        assertEquals(0f, state.getOffsetXFraction(), 1e-4f);
        assertEquals(0f, state.getOffsetYFraction(), 1e-4f);

        state.set(1.45f, 0.18f, -0.12f);
        assertTrue(state.hasCustomAlignment());
        assertEquals(1.45f, state.getScale(), 1e-4f);
        assertEquals(0.18f, state.getOffsetXFraction(), 1e-4f);
        assertEquals(-0.12f, state.getOffsetYFraction(), 1e-4f);

        // Extreme values are clamped cleanly
        state.set(9.0f, 5.0f, -5.0f);
        assertEquals(SceneCompareView.MAX_REAL_SCALE, state.getScale(), 1e-4f);
        float expectedLimit = SceneCompareView.maxOffsetFractionForScale(SceneCompareView.MAX_REAL_SCALE);
        assertEquals(expectedLimit, state.getOffsetXFraction(), 1e-4f);
        assertEquals(-expectedLimit, state.getOffsetYFraction(), 1e-4f);
        assertTrue(state.hasCustomAlignment());

        // Reset restores identity and clears custom flag immediately
        state.reset();
        assertFalse(state.hasCustomAlignment());
        assertEquals(1.0f, state.getScale(), 1e-4f);
        assertEquals(0f, state.getOffsetXFraction(), 1e-4f);
        assertEquals(0f, state.getOffsetYFraction(), 1e-4f);
    }

    @Test
    public void curtainLayoutGeometryProduces1440WideNonOverlappingBands() {
        SceneCompareExportHelper.CompositeLayoutMetrics metrics =
                SceneCompareExportHelper.computeLayout(SceneCompareExportHelper.LAYOUT_CURTAIN, 1920, 1080);

        assertEquals(1440, metrics.canvasWidth);
        assertTrue(metrics.canvasHeight > 900);
        assertNull(metrics.secondaryPanelBox);

        assertTrue(metrics.headerBox.left >= metrics.cardBox.left);
        assertTrue(metrics.headerBox.right <= metrics.cardBox.right);
        assertTrue(metrics.primaryPanelBox.top > metrics.headerBox.bottom);
        assertTrue(metrics.footerBox.top > metrics.primaryPanelBox.bottom);
        assertTrue(metrics.footerBox.bottom < metrics.cardBox.bottom);
        assertTrue(metrics.primaryPanelBox.width() > 1000f);
        assertTrue(metrics.primaryPanelBox.height() > 500f);
    }

    @Test
    public void stackedLayoutGeometryHasEqualVerticalPanelsWithoutOverlap() {
        SceneCompareExportHelper.CompositeLayoutMetrics metrics =
                SceneCompareExportHelper.computeLayout(SceneCompareExportHelper.LAYOUT_STACKED, 1920, 1080);

        assertEquals(1440, metrics.canvasWidth);
        assertNotNull(metrics.secondaryPanelBox);
        assertEquals(metrics.primaryPanelBox.width(), metrics.secondaryPanelBox.width(), 0.5f);
        assertEquals(metrics.primaryPanelBox.height(), metrics.secondaryPanelBox.height(), 0.5f);
        assertTrue(metrics.secondaryPanelBox.top > metrics.primaryPanelBox.bottom);
        assertTrue(metrics.footerBox.top > metrics.secondaryPanelBox.bottom);
    }

    @Test
    public void sideBySideLayoutGeometryHasEqualHorizontalPanelsWithoutOverlap() {
        SceneCompareExportHelper.CompositeLayoutMetrics metrics =
                SceneCompareExportHelper.computeLayout(SceneCompareExportHelper.LAYOUT_SIDE_BY_SIDE, 1600, 1200);

        assertEquals(1440, metrics.canvasWidth);
        assertNotNull(metrics.secondaryPanelBox);
        assertEquals(metrics.primaryPanelBox.width(), metrics.secondaryPanelBox.width(), 0.5f);
        assertEquals(metrics.primaryPanelBox.height(), metrics.secondaryPanelBox.height(), 0.5f);
        assertEquals(metrics.primaryPanelBox.top, metrics.secondaryPanelBox.top, 0.5f);
        assertTrue(metrics.secondaryPanelBox.left > metrics.primaryPanelBox.right);
        assertTrue(metrics.secondaryPanelBox.right <= metrics.cardBox.right);
    }

    @Test
    public void extremeAspectRatiosRemainClampedAndValid() {
        SceneCompareExportHelper.CompositeLayoutMetrics ultraWide =
                SceneCompareExportHelper.computeLayout(SceneCompareExportHelper.LAYOUT_CURTAIN, 4000, 400);
        SceneCompareExportHelper.CompositeLayoutMetrics ultraTall =
                SceneCompareExportHelper.computeLayout(SceneCompareExportHelper.LAYOUT_CURTAIN, 400, 4000);
        SceneCompareExportHelper.CompositeLayoutMetrics zeroDims =
                SceneCompareExportHelper.computeLayout(SceneCompareExportHelper.LAYOUT_STACKED, 0, 0);

        assertEquals(1440, ultraWide.canvasWidth);
        assertEquals(1440, ultraTall.canvasWidth);
        assertEquals(1440, zeroDims.canvasWidth);
        assertTrue(ultraWide.primaryPanelBox.height() >= 600f);
        assertTrue(ultraTall.primaryPanelBox.height() <= 1800f);
        assertNotNull(zeroDims.secondaryPanelBox);
        assertTrue(zeroDims.primaryPanelBox.height() > 0f);
    }

    @Test
    public void titleAndSourceAttributionFormattingRespectsCleanCopy() {
        assertEquals("你的名字。", SceneCompareExportHelper.sanitizeDisplayTitle("✦ 你的名字。"));
        assertEquals("圣地同框对照", SceneCompareExportHelper.sanitizeDisplayTitle("  ✦   "));
        assertEquals("圣地同框对照", SceneCompareExportHelper.sanitizeDisplayTitle(null));

        assertEquals("图源：Anitabi · Google Maps",
                SceneCompareExportHelper.formatSourceAttribution("来源：Anitabi · Google Maps ↗"));
        assertEquals("图源：Anitabi",
                SceneCompareExportHelper.formatSourceAttribution("Anitabi"));
        assertNull(SceneCompareExportHelper.formatSourceAttribution("   "));
        assertNull(SceneCompareExportHelper.formatSourceAttribution(null));
        assertEquals("✦ 巡礼相机", SceneCompareExportHelper.FOOTER_BRAND_BADGE);
    }
}
