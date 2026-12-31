package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SceneCompositionAnalyzerTest {

    private static final int SIZE = 64;

    @Test
    public void identicalFramesScore99WithSTier() {
        int[] frame = buildArchitecturalScene(SIZE, SIZE, 0, 0, false);
        SceneCompositionAnalyzer.SyncAnalysis result =
                SceneCompositionAnalyzer.analyzeArgbArrays(frame, frame.clone(), SIZE, SIZE);

        assertEquals(99, result.scorePercent);
        assertEquals(SceneCompositionAnalyzer.SyncTier.S, result.tier);
        assertEquals("S级复刻", result.gradeLabel);
        assertEquals("机位同步率 99% · S级复刻", result.formatBadgeText());
    }

    @Test
    public void matchedStructureUnderDifferentTintStillScoresHigh() {
        int[] animeFrame = buildArchitecturalScene(SIZE, SIZE, 0, 0, false);
        int[] tintedRealFrame = buildArchitecturalScene(SIZE, SIZE, 0, 0, true);
        int[] mismatchedFrame = buildCrossDiagonalPattern(SIZE, SIZE);

        SceneCompositionAnalyzer.SyncAnalysis matched =
                SceneCompositionAnalyzer.analyzeArgbArrays(animeFrame, tintedRealFrame, SIZE, SIZE);
        SceneCompositionAnalyzer.SyncAnalysis mismatched =
                SceneCompositionAnalyzer.analyzeArgbArrays(animeFrame, mismatchedFrame, SIZE, SIZE);

        assertTrue("Expected structurally matched scene >= 75, got " + matched.scorePercent,
                matched.scorePercent >= 75);
        assertTrue("Expected matched score (" + matched.scorePercent
                        + ") to exceed mismatched (" + mismatched.scorePercent + ")",
                matched.scorePercent > mismatched.scorePercent + 15);
    }

    @Test
    public void shiftedRealSceneProducesDirectionalAlignmentTip() {
        int[] refFrame = buildArchitecturalScene(SIZE, SIZE, 0, 0, false);
        int[] shiftedRightReal = buildArchitecturalScene(SIZE, SIZE, 4, 0, true);

        SceneCompositionAnalyzer.SyncAnalysis analysis =
                SceneCompositionAnalyzer.analyzeArgbArrays(refFrame, shiftedRightReal, SIZE, SIZE);

        assertNotNull(analysis.alignmentTip);
        assertTrue("Expected left/right directional hint, got: " + analysis.alignmentTip,
                analysis.alignmentTip.contains("左") || analysis.alignmentTip.contains("右"));
    }

    @Test
    public void invalidInputsAndTierClassificationRemainSafe() {
        SceneCompositionAnalyzer.SyncAnalysis invalid =
                SceneCompositionAnalyzer.analyzeArgbArrays(null, null, 0, 0);
        assertEquals(0, invalid.scorePercent);
        assertEquals(SceneCompositionAnalyzer.SyncTier.C, invalid.tier);

        assertEquals(SceneCompositionAnalyzer.SyncTier.S, SceneCompositionAnalyzer.classifyTier(92));
        assertEquals(SceneCompositionAnalyzer.SyncTier.A, SceneCompositionAnalyzer.classifyTier(78));
        assertEquals(SceneCompositionAnalyzer.SyncTier.B, SceneCompositionAnalyzer.classifyTier(60));
        assertEquals(SceneCompositionAnalyzer.SyncTier.C, SceneCompositionAnalyzer.classifyTier(40));
    }

    @Test
    public void cinemaPaletteExtractsFiveDistinctSortedOpaqueSwatches() {
        int[] pixels = new int[500];
        int[] stripes = {
                0xFF18223D, // deep night indigo
                0xFF3A7BD5, // sky blue
                0xFF14A38B, // seaside mint
                0xFFFF7A9E, // sakura pink
                0xFFFFE7B3  // warm sunset glow
        };
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = stripes[i % stripes.length];
        }

        int[] palette = SceneCompositionAnalyzer.extractCinemaPaletteFromPixels(pixels, 5);
        assertEquals(5, palette.length);
        for (int color : palette) {
            assertEquals(0xFF, (color >>> 24) & 0xFF);
            assertTrue(SceneCompositionAnalyzer.toHexColor(color).matches("^#[0-9A-F]{6}$"));
        }

        // Verify luminance ordering from dark anchor to light highlight
        float prevLum = -1f;
        for (int color : palette) {
            float lum = 0.2126f * ((color >>> 16) & 0xFF)
                    + 0.7152f * ((color >>> 8) & 0xFF)
                    + 0.0722f * (color & 0xFF);
            assertTrue("Expected ascending luminance", lum >= prevLum - 0.01f);
            prevLum = lum;
        }
        assertFalse(palette[0] == palette[4]);
    }

    @Test
    public void monochromeAndNullPixelsStillProduceValidFiveColorPalette() {
        int[] mono = new int[100];
        for (int i = 0; i < mono.length; i++) {
            mono[i] = 0xFF5B6CFF;
        }
        int[] monoPalette = SceneCompositionAnalyzer.extractCinemaPaletteFromPixels(mono, 5);
        assertEquals(5, monoPalette.length);

        int[] fallback = SceneCompositionAnalyzer.extractCinemaPaletteFromPixels(null, 5);
        assertEquals(5, fallback.length);
    }

    private static int[] buildArchitecturalScene(int w, int h, int shiftX, int shiftY, boolean warmPhotoTint) {
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            int sy = Math.max(0, Math.min(h - 1, y - shiftY));
            for (int x = 0; x < w; x++) {
                int sx = Math.max(0, Math.min(w - 1, x - shiftX));
                int r;
                int g;
                int b;
                if (sy < h / 2) {
                    // Sky gradient with two bridge towers
                    boolean tower = (sx >= 14 && sx <= 19 && sy >= 10) || (sx >= 44 && sx <= 49 && sy >= 10);
                    boolean cable = Math.abs((sy - 12) - Math.abs(sx - 32) / 2) <= 1 && sy < h / 2;
                    if (tower || cable) {
                        r = 235;
                        g = 240;
                        b = 250;
                    } else {
                        r = 120;
                        g = 178;
                        b = 245;
                    }
                } else if (sy < h / 2 + 5) {
                    // Bridge deck
                    r = 45;
                    g = 52;
                    b = 72;
                } else {
                    // Bay water with reflection bands
                    boolean wave = (sy % 6 == 0) && (sx > 10 && sx < 54);
                    r = wave ? 150 : 48;
                    g = wave ? 185 : 92;
                    b = wave ? 225 : 152;
                }
                if (warmPhotoTint) {
                    r = Math.min(255, Math.round(r * 0.92f + 16));
                    g = Math.min(255, Math.round(g * 0.88f + 10));
                    b = Math.min(255, Math.round(b * 0.78f + 6));
                }
                out[y * w + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
            }
        }
        return out;
    }

    private static int[] buildCrossDiagonalPattern(int w, int h) {
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                boolean stripe = ((x + y) / 6) % 2 == 0;
                out[y * w + x] = stripe ? 0xFF202020 : 0xFFEFEFEF;
            }
        }
        return out;
    }
}
