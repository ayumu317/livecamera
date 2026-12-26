package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;

import com.example.livecamera.DeletterboxCropHelper.CropRect;

import org.junit.Test;

public class DeletterboxCropHelperTest {

    private static final float EPS = 0.015f;

    @Test
    public void topAndBottomLetterboxBarsTrimmedAccurately() {
        // 160x160 frame with 16:9 content (height 90) centered -> 35px black bars top and bottom
        int width = 160;
        int height = 160;
        int topBar = 35;
        int bottomStart = 125;
        int[] pixels = new int[width * height];

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (y < topBar || y >= bottomStart) {
                    // Slight realistic dark compression variation inside black bar
                    int shade = (x + y) % 5;
                    pixels[y * width + x] = argb(shade, shade, shade + 1);
                } else {
                    int r = 100 + (x * 120) / width;
                    int g = 140 + ((y - topBar) * 80) / (bottomStart - topBar);
                    int b = 210;
                    pixels[y * width + x] = argb(r, g, b);
                }
            }
        }

        CropRect result = DeletterboxCropHelper.detectContentBounds(pixels, width, height);
        assertTrue(result.hasTrim);
        assertEquals(0f, result.left, EPS);
        assertEquals(1f, result.right, EPS);
        assertEquals((float) topBar / height, result.top, EPS);
        assertEquals((float) bottomStart / height, result.bottom, EPS);
        assertTrue(result.width() >= 0.35f);
        assertTrue(result.height() >= 0.35f);
    }

    @Test
    public void leftAndRightPillarboxBarsTrimmedAccurately() {
        int width = 200;
        int height = 120;
        int leftBar = 36;
        int rightStart = 164;
        int[] pixels = new int[width * height];

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (x < leftBar || x >= rightStart) {
                    // Near-uniform dark gray pillarbox bars
                    pixels[y * width + x] = argb(12, 13, 15);
                } else {
                    int r = 180;
                    int g = 90 + (y * 120) / height;
                    int b = 70 + ((x - leftBar) * 140) / (rightStart - leftBar);
                    pixels[y * width + x] = argb(r, g, b);
                }
            }
        }

        CropRect result = DeletterboxCropHelper.detectContentBounds(pixels, width, height);
        assertTrue(result.hasTrim);
        assertEquals((float) leftBar / width, result.left, EPS);
        assertEquals((float) rightStart / width, result.right, EPS);
        assertEquals(0f, result.top, EPS);
        assertEquals(1f, result.bottom, EPS);
        assertTrue(result.width() >= 0.35f);
        assertTrue(result.height() >= 0.35f);
    }

    @Test
    public void uniformDarkNightPhotoPreservedAsFull() {
        int width = 120;
        int height = 100;
        int[] pixels = new int[width * height];

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int r = 6 + (x % 4);
                int g = 8 + (y % 4);
                int b = 14 + ((x + y) % 5);
                pixels[y * width + x] = argb(r, g, b);
            }
        }

        CropRect result = DeletterboxCropHelper.detectContentBounds(pixels, width, height);
        assertEquals(CropRect.full(), result);
        assertFalse(result.hasTrim);
    }

    @Test
    public void mostlyDarkNightPhotoWithTinyBrightSpotTriggersSafetyGuard() {
        // Content area is only 20% tall -> below 35% safety threshold -> must return full()
        int width = 100;
        int height = 100;
        int[] pixels = new int[width * height];

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (y >= 40 && y < 60 && x >= 40 && x < 60) {
                    pixels[y * width + x] = argb(230, 220, 180);
                } else {
                    pixels[y * width + x] = argb(5, 6, 10);
                }
            }
        }

        CropRect result = DeletterboxCropHelper.detectContentBounds(pixels, width, height);
        assertEquals(CropRect.full(), result);
        assertFalse(result.hasTrim);
    }

    @Test
    public void borderlessBrightPhotoPreservedAsFull() {
        int width = 120;
        int height = 90;
        int[] pixels = new int[width * height];

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int r = 90 + (x * 130) / width;
                int g = 130 + (y * 100) / height;
                int b = 220;
                pixels[y * width + x] = argb(r, g, b);
            }
        }

        CropRect result = DeletterboxCropHelper.detectContentBounds(pixels, width, height);
        assertEquals(CropRect.full(), result);
        assertFalse(result.hasTrim);
    }

    @Test
    public void subThreePercentDarkEdgeDoesNotTriggerTrim() {
        // Only 2 rows out of 100 (2%) are dark -> below 3% threshold -> full()
        int width = 100;
        int height = 100;
        int[] pixels = new int[width * height];

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (y < 2 || y >= 98) {
                    pixels[y * width + x] = argb(0, 0, 0);
                } else {
                    pixels[y * width + x] = argb(180, 190, 200);
                }
            }
        }

        CropRect result = DeletterboxCropHelper.detectContentBounds(pixels, width, height);
        assertEquals(CropRect.full(), result);
        assertFalse(result.hasTrim);
    }

    @Test
    public void nullEmptyAndInvalidInputsAreSafe() {
        assertEquals(CropRect.full(), DeletterboxCropHelper.detectContentBounds((Bitmap) null));
        assertEquals(CropRect.full(), DeletterboxCropHelper.detectContentBounds(null, 100, 100));
        assertEquals(CropRect.full(), DeletterboxCropHelper.detectContentBounds(new int[0], 0, 0));
        assertEquals(CropRect.full(), DeletterboxCropHelper.detectContentBounds(new int[10], -5, 10));
        assertEquals(CropRect.full(), DeletterboxCropHelper.detectContentBounds(new int[10], 10, -5));
        assertEquals(CropRect.full(), DeletterboxCropHelper.detectContentBounds(new int[10], 50, 50));
        assertEquals(CropRect.full(), DeletterboxCropHelper.detectContentBounds(new int[9], 3, 3));
    }

    @Test
    public void windowboxBarsTrimmedOnAllFourSides() {
        int width = 160;
        int height = 160;
        int topBar = 24;
        int bottomStart = 136;
        int leftBar = 20;
        int rightStart = 140;
        int[] pixels = new int[width * height];

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                boolean inside = y >= topBar && y < bottomStart && x >= leftBar && x < rightStart;
                if (inside) {
                    pixels[y * width + x] = argb(140, 190, 230);
                } else {
                    pixels[y * width + x] = argb(6, 6, 8);
                }
            }
        }

        CropRect result = DeletterboxCropHelper.detectContentBounds(pixels, width, height);
        assertTrue(result.hasTrim);
        assertEquals((float) leftBar / width, result.left, EPS);
        assertEquals((float) topBar / height, result.top, EPS);
        assertEquals((float) rightStart / width, result.right, EPS);
        assertEquals((float) bottomStart / height, result.bottom, EPS);
    }

    @Test
    public void cropRectHelpersComputeDimensionsAndClampSafely() {
        CropRect full = CropRect.full();
        assertEquals(0f, full.left, 0f);
        assertEquals(0f, full.top, 0f);
        assertEquals(1f, full.right, 0f);
        assertEquals(1f, full.bottom, 0f);
        assertEquals(1f, full.width(), 0f);
        assertEquals(1f, full.height(), 0f);
        assertFalse(full.hasTrim);

        CropRect trimmed = new CropRect(0.1f, 0.2f, 0.9f, 0.7f, true);
        assertEquals(0.8f, trimmed.width(), 0.0001f);
        assertEquals(0.5f, trimmed.height(), 0.0001f);
        assertTrue(trimmed.hasTrim);

        CropRect inverted = new CropRect(0.8f, 0.7f, 0.2f, 0.1f, true);
        assertEquals(0f, inverted.width(), 0f);
        assertEquals(0f, inverted.height(), 0f);
    }

    private static int argb(int r, int g, int b) {
        return (0xFF << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }
}
