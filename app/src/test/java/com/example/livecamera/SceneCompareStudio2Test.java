package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SceneCompareStudio2Test {

    @Test
    public void computeDiagonalLineEndpoints_tiltsSymmetricallyAroundSplitCenter() {
        float[] pts = SceneCompareView.computeDiagonalLineEndpoints(0f, 0f, 1000f, 500f, 0.5f);
        assertEquals(4, pts.length);
        // centerX = 500, dx = 500 * 0.20 = 100 -> topX = 600, bottomX = 400
        assertEquals(600f, pts[0], 0.01f);
        assertEquals(0f, pts[1], 0.01f);
        assertEquals(400f, pts[2], 0.01f);
        assertEquals(500f, pts[3], 0.01f);

        // Clamped extremes remain finite
        float[] leftEdge = SceneCompareView.computeDiagonalLineEndpoints(0f, 0f, 1000f, 500f, -0.5f);
        assertEquals(150f, leftEdge[0], 0.01f);
        assertEquals(-50f, leftEdge[2], 0.01f);
    }

    @Test
    public void exportLayoutMetrics_supportsDiagonalAndFilmstripLayouts() {
        assertEquals("时空斜切", SceneCompareExportHelper.layoutLabel(SceneCompareExportHelper.LAYOUT_DIAGONAL));
        assertEquals("35mm 胶片", SceneCompareExportHelper.layoutLabel(SceneCompareExportHelper.LAYOUT_FILMSTRIP));

        SceneCompareExportHelper.CompositeLayoutMetrics diag =
                SceneCompareExportHelper.computeLayout(SceneCompareExportHelper.LAYOUT_DIAGONAL, 1920, 1080);
        assertEquals(SceneCompareExportHelper.LAYOUT_DIAGONAL, diag.layoutMode);
        assertEquals(SceneCompareExportHelper.EXPORT_WIDTH, diag.canvasWidth);
        assertNull(diag.secondaryPanelBox);
        assertTrue(diag.primaryPanelBox.height() > 500f);

        SceneCompareExportHelper.CompositeLayoutMetrics film =
                SceneCompareExportHelper.computeLayout(SceneCompareExportHelper.LAYOUT_FILMSTRIP, 1920, 1080);
        assertEquals(SceneCompareExportHelper.LAYOUT_FILMSTRIP, film.layoutMode);
        assertEquals(SceneCompareExportHelper.EXPORT_WIDTH, film.canvasWidth);
        assertNull(film.secondaryPanelBox);
        assertTrue("3-frame filmstrip should be substantially taller than single curtain panel",
                film.canvasHeight > diag.canvasHeight * 2);
    }
}
