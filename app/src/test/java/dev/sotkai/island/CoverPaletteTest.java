package dev.sotkai.island;

import org.junit.Test;
import static org.junit.Assert.*;

public class CoverPaletteTest {

    @Test
    public void testNullPixels() {
        assertEquals(0xFFAAAAAA, CoverPalette.choose(null, 0xFFFFFFFF, 0xFFAAAAAA));
    }

    @Test
    public void testEmptyPixels() {
        assertEquals(0xFFBBBBBB, CoverPalette.choose(new int[0], 0xFFFFFFFF, 0xFFBBBBBB));
    }

    @Test
    public void testAllTransparent() {
        int[] pixels = {0x00FF0000, 0x7F00FF00, 0x1F0000FF};
        assertEquals(0xFF999999, CoverPalette.choose(pixels, 0xFFFFFFFF, 0xFF999999));
    }

    @Test
    public void testLowSaturation() {
        int[] pixels = {0xFFCCCCCC, 0xFFBBBBBB, 0xFFAAAAAA};
        assertEquals(0xFF888888, CoverPalette.choose(pixels, 0xFFFFFFFF, 0xFF888888));
    }

    @Test
    public void testLowContrast() {
        int[] pixels = {0xFFFEFEFE, 0xFFFDFDFD, 0xFFFCFCFC};
        assertEquals(0xFF777777, CoverPalette.choose(pixels, 0xFFFFFFFF, 0xFF777777));
    }

    @Test
    public void testSingleViableColor() {
        int[] pixels = {0xFFFF0000, 0x00FFFFFF, 0xFFEEEEEE};
        int result = CoverPalette.choose(pixels, 0xFFFFFFFF, 0xFF000000);
        assertEquals(0xFFFF0000, result);
    }

    @Test
    public void testClusterSelection() {
        int[] pixels = {0xFFFF0000, 0xFFFF1010, 0xFFFF2020, 0xFF0000FF, 0xFF00FF00};
        int result = CoverPalette.choose(pixels, 0xFFFFFFFF, 0xFF000000);
        int r = (result >> 16) & 0xFF;
        assertTrue(r >= 200);
    }

    @Test
    public void testPreferSaturated() {
        int[] pixels = {0xFFFF0000, 0xFF808080};
        int result = CoverPalette.choose(pixels, 0xFFFFFFFF, 0xFF000000);
        assertEquals(0xFFFF0000, result);
    }

    @Test
    public void testOpaqueResult() {
        int[] pixels = {0x80FF0000};
        int result = CoverPalette.choose(pixels, 0xFF000000, 0xFF333333);
        assertEquals(0xFF, (result >> 24) & 0xFF);
    }
}
