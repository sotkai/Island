package dev.sotkai.island;

import org.junit.Test;
import static org.junit.Assert.*;

public class LensGeometryTest {
    @Test public void ultraKeepsManualCenterAfterResetEvenWithoutCutoutMetrics() {
        for (String model : new String[]{"SM-S948B", "SM-S948U1", "SM-S948N", "SM-S9480"}) {
            int mode = LensGeometry.defaultMode("samsung", model);
            assertEquals(2, mode);
            LensGeometry g = LensGeometry.compute(1440, 3120, 0, 108, 1440,
                    108, null, mode, 0, 32, 3, 1);
            assertTrue(g.active);
            assertEquals(720, g.centerX);
            assertEquals(96, g.gapPx);
        }
    }

    @Test public void otherModelsStillUseAutomaticCutoutDetection() {
        assertEquals(1, LensGeometry.defaultMode("Samsung", "SM-S938U"));
        assertEquals(1, LensGeometry.defaultMode("other", "SM-S948B"));
        assertEquals(1, LensGeometry.defaultMode(null, null));
    }

    private static final float D_420 = 420f / 160f;
    private static final float D_440 = 440f / 160f;
    private static final float D_480 = 480f / 160f;
    private static final float D_560 = 560f / 160f;

    @Test
    public void mode0_alwaysInactive() {
        LensGeometry g = LensGeometry.compute(1080, 2340, 0, 100, 1080, 100,
            new LensGeometry.Cutout(495, 0, 585, 100), 0, 0, 36, D_440, 1.0f);
        assertFalse(g.active);
        assertEquals(100, g.safeTop);
    }

    @Test
    public void landscape_neverActivates() {
        LensGeometry g = LensGeometry.compute(2340, 1080, 0, 80, 2340, 80,
            new LensGeometry.Cutout(1125, 0, 1215, 80), 1, 0, 36, D_440, 1.0f);
        assertFalse(g.active);
    }

    @Test
    public void mode1_noCutout_fallback() {
        LensGeometry g = LensGeometry.compute(1080, 2340, 0, 100, 1080, 100, null, 1, 0, 36, D_440, 1.0f);
        assertFalse(g.active);
    }

    @Test
    public void mode1_offCenter_fallback() {
        LensGeometry g = LensGeometry.compute(1080, 2340, 0, 100, 1080, 100,
            new LensGeometry.Cutout(300, 0, 383, 83), 1, 0, 36, D_440, 1.0f);
        assertFalse(g.active);
    }

    @Test
    public void mode1_tooWide_fallback() {
        int w = Math.round(55 * D_440);
        LensGeometry g = LensGeometry.compute(1080, 2340, 0, 100, 1080, 100,
            new LensGeometry.Cutout(540 - w / 2, 0, 540 + w / 2, 100), 1, 0, 36, D_440, 1.0f);
        assertFalse(g.active);
    }

    @Test
    public void mode1_centered30dp_1080x2340_440dpi() {
        int punchPx = Math.round(30 * D_440);
        int left = 540 - punchPx / 2;
        LensGeometry g = LensGeometry.compute(1080, 2340, 0, 100, 1080, 100,
            new LensGeometry.Cutout(left, 0, left + punchPx, 100), 1, 0, 36, D_440, 1.0f);
        assertTrue(g.active);
        assertEquals(540, g.centerX);
        assertEquals(50, g.centerY);
        int minGap = punchPx + Math.round(6 * D_440);
        assertTrue(g.gapPx >= minGap);
        int halfGap = g.gapPx / 2;
        int leftWing = 540 - halfGap;
        int rightWing = 1080 - 540 - halfGap;
        assertEquals(Math.min(leftWing, rightWing), g.maxWingPx);
        int minWing = Math.round(54 * D_440);
        assertTrue(g.maxWingPx >= minWing);
        assertTrue(g.safeTop > 100);
    }

    @Test
    public void mode1_nonZeroTop_1440x3120_560dpi() {
        int punchPx = Math.round(25 * D_560);
        int topPx = Math.round(20 * D_560);
        int left = 720 - punchPx / 2;
        LensGeometry g = LensGeometry.compute(1440, 3120, 0, 150, 1440, 150,
            new LensGeometry.Cutout(left, topPx, left + punchPx, topPx + punchPx), 1, 0, 36, D_560, 1.0f);
        assertTrue(g.active);
        assertEquals(720, g.centerX);
        assertEquals(topPx + punchPx / 2, g.centerY);
    }

    @Test
    public void mode1_5dpMin_1080x2400_480dpi() {
        int punchPx = Math.round(5 * D_480);
        int left = 540 - punchPx / 2;
        LensGeometry g = LensGeometry.compute(1080, 2400, 0, 100, 1080, 100,
            new LensGeometry.Cutout(left, 0, left + punchPx, punchPx), 1, 0, 36, D_480, 1.0f);
        assertTrue(g.active);
    }

    @Test
    public void mode1_offsetPositive() {
        int punchPx = Math.round(30 * D_440);
        int left = 540 - punchPx / 2;
        LensGeometry g = LensGeometry.compute(1080, 2340, 0, 100, 1080, 100,
            new LensGeometry.Cutout(left, 0, left + punchPx, 100), 1, 10, 36, D_440, 1.0f);
        assertTrue(g.active);
        int expected = 50 + Math.round(10 * D_440);
        assertEquals(expected, g.centerY);
    }

    @Test
    public void mode1_offsetNegative() {
        int punchPx = Math.round(30 * D_440);
        int left = 540 - punchPx / 2;
        LensGeometry g = LensGeometry.compute(1080, 2340, 0, 100, 1080, 100,
            new LensGeometry.Cutout(left, 0, left + punchPx, 100), 1, -10, 36, D_440, 1.0f);
        assertTrue(g.active);
        int expected = 50 - Math.round(10 * D_440);
        assertEquals(expected, g.centerY);
    }

    @Test
    public void mode1_gapDp_respected() {
        int punchPx = Math.round(10 * D_440);
        int left = 540 - punchPx / 2;
        LensGeometry g = LensGeometry.compute(1080, 2340, 0, 100, 1080, 100,
            new LensGeometry.Cutout(left, 0, left + punchPx, 100), 1, 0, 48, D_440, 1.0f);
        int expectedGap = Math.round(48 * D_440);
        assertEquals(expectedGap, g.gapPx);
    }

    @Test
    public void mode2_manual_centered() {
        LensGeometry g = LensGeometry.compute(1080, 2340, 0, 100, 1080, 100, null, 2, 0, 36, D_440, 1.0f);
        assertTrue(g.active);
        assertEquals(540, g.centerX);
        assertEquals(50, g.centerY);
    }

    @Test
    public void mode2_withOffset() {
        LensGeometry g = LensGeometry.compute(1080, 2340, 0, 100, 1080, 100, null, 2, 8, 36, D_440, 1.0f);
        assertTrue(g.active);
        int expected = 50 + Math.round(8 * D_440);
        assertEquals(expected, g.centerY);
    }

    @Test public void mode2_narrowScreen_fallback() {
        assertFalse(LensGeometry.compute(480, 1600, 0, 90, 480, 90, null, 2, 0, 60, D_480, 1f).active);
        assertFalse(LensGeometry.compute(2340, 1080, 0, 90, 2340, 90, null, 2, 0, 60, D_480, 1f).active);
    }

    @Test public void gapCoversOffsetCameraAndInaccessiblePixelsEvenInManualMode() {
        LensGeometry g = LensGeometry.compute(1440, 3120, 30, 120, 1410, 120,
                new LensGeometry.Cutout(690, 10, 790, 115), 2, 0, 18, D_560, 1f);
        assertTrue(g.active);
        assertEquals(720, g.centerX);
        assertTrue(g.gapPx / 2 >= 70 + 10);
    }

    @Test public void allDisplayDensitiesKeepThePillAndOpenedContentInBounds() {
        for (int widthDp : new int[]{360, 384, 412}) {
            for (float density : new float[]{1, 1.25f, D_420, D_480, D_560}) {
                for (float scale : new float[]{.8f, 1, 1.35f}) {
                    int width = Math.round(widthDp * density);
                    int status = Math.round(28 * density);
                    int left = Math.round(6 * density);
                    int right = width - left;
                    for (int offset : new int[]{-16, 0, 16}) {
                        LensGeometry g = LensGeometry.compute(width, width * 2, left, status,
                                right, status, null, 2, offset, 32, density, scale);
                        assertTrue(g.active);
                        int pill = g.centeredPillWidth(Integer.MAX_VALUE);
                        int x = g.anchorX(pill);
                        assertTrue(x >= left);
                        assertTrue(x + pill <= right);
                        assertEquals(width / 2, x + pill / 2);
                        assertTrue(g.anchorY() >= 0);
                        assertTrue(g.safeTop >= status);
                        assertTrue(g.pillHeight >= Math.round(36 * density * scale) - 1);
                    }
                }
            }
        }
    }

    @Test
    public void centeredPillWidth_inactive() {
        LensGeometry g = LensGeometry.compute(1080, 2340, 0, 100, 1080, 100, null, 0, 0, 36, D_440, 1.0f);
        assertEquals(200, g.centeredPillWidth(200));
    }

    @Test
    public void centeredPillWidth_active_clamped() {
        int punchPx = Math.round(30 * D_440);
        int left = 540 - punchPx / 2;
        LensGeometry g = LensGeometry.compute(1080, 2340, 0, 100, 1080, 100,
            new LensGeometry.Cutout(left, 0, left + punchPx, 100), 1, 0, 36, D_440, 1.0f);
        int requested = g.maxWingPx + 50;
        int expected = g.maxWingPx * 2 + g.gapPx;
        assertEquals(expected, g.centeredPillWidth(requested));
    }

    @Test
    public void anchorX_centered() {
        int punchPx = Math.round(30 * D_440);
        int left = 540 - punchPx / 2;
        LensGeometry g = LensGeometry.compute(1080, 2340, 0, 100, 1080, 100,
            new LensGeometry.Cutout(left, 0, left + punchPx, 100), 1, 0, 36, D_440, 1.0f);
        int pillWidth = 400;
        int expected = 540 - pillWidth / 2;
        assertEquals(expected, g.anchorX(pillWidth));
    }

    @Test
    public void anchorY_compact() {
        int punchPx = Math.round(30 * D_440);
        int left = 540 - punchPx / 2;
        LensGeometry g = LensGeometry.compute(1080, 2340, 0, 100, 1080, 100,
            new LensGeometry.Cutout(left, 0, left + punchPx, 100), 1, 0, 36, D_440, 1.0f);
        assertEquals(Math.round(2 * D_440), g.anchorY());
    }

    @Test public void calibrationHasNoDeadRangeAtTheTopEdge() {
        int previous = -1;
        for (int delta = -2; delta <= 16; delta++) {
            LensGeometry g = LensGeometry.compute(480, 1040, 0, 30, 480, 30,
                    null, 2, delta, 32, 1.25f, 1f);
            assertTrue(g.anchorY() > previous);
            previous = g.anchorY();
        }
    }

    @Test
    public void scale_affectsPillHeight() {
        int punchPx = Math.round(30 * D_440);
        int left = 540 - punchPx / 2;
        LensGeometry g = LensGeometry.compute(1080, 2340, 0, 100, 1080, 100,
            new LensGeometry.Cutout(left, 0, left + punchPx, 100), 1, 0, 36, D_440, 1.2f);
        assertEquals(100 + Math.round(10 * D_440), g.pillHeight);
        LensGeometry scaled = LensGeometry.compute(1080, 2340, 0, 100, 1080, 100,
                new LensGeometry.Cutout(left, 0, left + punchPx, 100), 1, 0, 36, D_440, 1.35f);
        assertEquals(Math.round(36 * D_440 * 1.35f), scaled.pillHeight);
        assertTrue(scaled.pillHeight > g.pillHeight);
    }

    @Test public void reducedScaleAlsoShrinksTheTransparentTouchArea() {
        LensGeometry small = LensGeometry.compute(480, 1040, 0, 30, 480, 30,
                null, 2, 0, 32, 1.25f, .8f);
        LensGeometry normal = LensGeometry.compute(480, 1040, 0, 30, 480, 30,
                null, 2, 0, 32, 1.25f, 1f);
        assertEquals(36, small.pillHeight);
        assertEquals(45, normal.pillHeight);
        assertEquals(45, small.touchHeight(small.pillHeight, 30, 1.25f, .8f));
        assertEquals(60, normal.touchHeight(normal.pillHeight, 30, 1.25f, 1f));
        assertEquals(normal.gapPx, small.gapPx);
        assertEquals(normal.safeTop, small.safeTop);
    }

    @Test public void cameraAndReachableStripAreProtectedThroughoutTheSliderRange() {
        for (float density : new float[]{1.25f, D_420, D_440, D_480, D_560}) {
            int bar = Math.round(36 * density);
            int radius = Math.round(10 * density);
            int lastHeight = 0;
            int lastTouch = 0;
            for (int size = 80; size <= 135; size++) {
                float scale = size / 100f;
                LensGeometry g = LensGeometry.compute(1440, 3120, 0, bar, 1440, bar,
                        new LensGeometry.Cutout(720 - radius, 0, 720 + radius, bar),
                        2, 0, 32, density, scale);
                assertTrue(g.active);
                int touch = g.touchHeight(g.pillHeight, bar, density, scale);
                assertTrue(g.gapPx >= 2 * radius + Math.round(6 * density));
                assertTrue(touch >= g.pillHeight);
                assertTrue(touch + g.anchorY() - bar >= Math.round(12 * density));
                assertTrue(g.pillHeight >= lastHeight);
                assertTrue(touch >= lastTouch);
                if (size >= 100) assertTrue(touch >= Math.round(48 * density));
                lastHeight = g.pillHeight;
                lastTouch = touch;
            }
        }
    }

    @Test
    public void display_1080x2280_420dpi() {
        int punchPx = Math.round(28 * D_420);
        int left = 540 - punchPx / 2;
        LensGeometry g = LensGeometry.compute(1080, 2280, 0, 95, 1080, 95,
            new LensGeometry.Cutout(left, 0, left + punchPx, 95), 1, 0, 36, D_420, 1.0f);
        assertTrue(g.active);
        assertEquals(540, g.centerX);
    }
}
