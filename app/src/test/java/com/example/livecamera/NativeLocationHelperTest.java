package com.example.livecamera;
import org.junit.Test;
import static org.junit.Assert.*;

public class NativeLocationHelperTest {
    @Test public void acceptsFreshEquatorAndPrimeMeridianCoordinates() {
        assertTrue(NativeLocationHelper.usable(0, 0, 20, 1_000_000));
    }
    @Test public void rejectsInvalidStaleAndImprecisePositions() {
        assertFalse(NativeLocationHelper.usable(Double.NaN, 1, 10, 0));
        assertFalse(NativeLocationHelper.usable(91, 1, 10, 0));
        assertFalse(NativeLocationHelper.usable(1, 181, 10, 0));
        assertFalse(NativeLocationHelper.usable(1, 1, Float.NaN, 0));
        assertFalse(NativeLocationHelper.usable(1, 1, 2000, 0));
        assertFalse(NativeLocationHelper.usable(1, 1, 10, 121_000_000_000L));
        assertFalse(NativeLocationHelper.usable(1, 1, 10, -1));
    }
}
