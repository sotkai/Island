package dev.sotkai.island;

import org.junit.Test;
import static org.junit.Assert.*;

public class IslandMotionTest {
    private static final float EPSILON = 1e-5f;

    @Test public void closedSpringNeverLeavesASecondVisibleBackground() {
        for (int style = 0; style < 3; style++) for (int i = 0; i <= 240; i++) {
            float size = 1f - IslandMotion.shape(style, i / 240f);
            float small = IslandMotion.alphaOut(size);
            float large = IslandMotion.panelAlpha(size);
            float controls = IslandMotion.controlsAlpha(size);
            assertTrue(small >= 0 && small <= 1);
            assertTrue(large >= 0 && large <= 1);
            assertTrue(controls >= 0 && controls <= 1);
            assertTrue(small + large >= .999f);
            if (size <= 0f) {
                assertEquals(0f, large, 0f);
                assertEquals(1f, small, 0f);
            }
            if (small > 0f) assertEquals(0f, controls, 0f);
        }
    }

    @Test public void fullyOpenPanelHasOpaqueBackgroundAndControls() {
        for (float size : new float[]{1f, 1.01f, 1.05f}) {
            assertEquals(1f, IslandMotion.panelAlpha(size), 0f);
            assertEquals(1f, IslandMotion.controlsAlpha(size), 0f);
            assertEquals(0f, IslandMotion.alphaOut(size), 0f);
        }
    }

    @Test public void closeHasNoReboundOrInvisibleTailBlockingTheNextTap() {
        for (int style = 0; style < 3; style++) {
            float previous = IslandMotion.closingSize(style, 0f);
            assertEquals(1f, previous, 0f);
            for (int i = 1; i < 240; i++) {
                float size = IslandMotion.closingSize(style, i / 240f);
                assertTrue(size < previous && size > 0f);
                assertTrue(IslandMotion.panelAlpha(size) > 0f);
                previous = size;
            }
            assertEquals(0f, IslandMotion.closingSize(style, 1f), 0f);
        }
    }

    @Test
    public void testShapeEndpoints() {
        for (int style = 0; style <= 3; style++) {
            assertEquals(0.0f, IslandMotion.shape(style, 0.0f), EPSILON);
            assertEquals(1.0f, IslandMotion.shape(style, 1.0f), EPSILON);
        }
    }

    @Test
    public void testShapeClamping() {
        assertEquals(0.0f, IslandMotion.shape(1, -0.5f), EPSILON);
        assertEquals(1.0f, IslandMotion.shape(1, 1.5f), EPSILON);
    }

    @Test
    public void testSpringLightOvershoot() {
        float max = 0.0f;
        for (float t = 0.0f; t <= 1.0f; t += 0.01f) {
            max = Math.max(max, IslandMotion.shape(1, t));
        }
        assertTrue(max > 1.0f && max < 1.03f);
    }

    @Test
    public void testSpringElasticOvershoot() {
        float max = 0.0f;
        for (float t = 0.0f; t <= 1.0f; t += 0.01f) {
            max = Math.max(max, IslandMotion.shape(2, t));
        }
        assertTrue(max > 1.0f && max < 1.07f);
    }

    @Test
    public void testSmoothDecelNoOvershoot() {
        for (float t = 0.0f; t <= 1.0f; t += 0.01f) {
            float v = IslandMotion.shape(0, t);
            assertTrue(v >= 0.0f && v <= 1.0f);
        }
    }

    @Test
    public void testAlphaInBounds() {
        assertEquals(0.0f, IslandMotion.controlsAlpha(0.0f), EPSILON);
        assertEquals(0.0f, IslandMotion.controlsAlpha(0.2f), EPSILON);
        assertEquals(1.0f, IslandMotion.controlsAlpha(0.8f), EPSILON);
        assertEquals(1.0f, IslandMotion.controlsAlpha(1.0f), EPSILON);
        assertEquals(.5f, IslandMotion.controlsAlpha(0.5f), EPSILON);
    }

    @Test public void overlappingSurfacesNeverExposeTheWallpaperAtNormalOpacity() {
        for (int i = 0; i <= 1000; i++) {
            float t = i / 1000f;
            float through = (1f - IslandMotion.alphaOut(t)) * (1f - IslandMotion.panelAlpha(t));
            assertEquals(0f, through, EPSILON);
        }
    }

    @Test public void draggingCannotParkInAnEmptyIntervalOrShowTwoSetsOfLabels() {
        int blank = 0;
        for (int i = 0; i <= 1000; i++) {
            float t = i / 1000f;
            float compact = IslandMotion.alphaOut(t);
            float controls = IslandMotion.controlsAlpha(t);
            if (compact == 0f && controls == 0f) blank++;
            assertEquals(0f, compact * controls, EPSILON);
        }
        assertTrue(blank <= 1);
    }

    @Test
    public void testAlphaOutBounds() {
        assertEquals(1.0f, IslandMotion.alphaOut(0.0f), EPSILON);
        assertEquals(0.0f, IslandMotion.alphaOut(0.4f), EPSILON);
        assertEquals(0.0f, IslandMotion.alphaOut(1.0f), EPSILON);
    }

    @Test
    public void testMix() {
        assertEquals(10.0f, IslandMotion.mix(10.0f, 20.0f, 0.0f), EPSILON);
        assertEquals(20.0f, IslandMotion.mix(10.0f, 20.0f, 1.0f), EPSILON);
        assertEquals(15.0f, IslandMotion.mix(10.0f, 20.0f, 0.5f), EPSILON);
    }
}
