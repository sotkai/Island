package dev.sotkai.island;

import org.junit.Test;
import static org.junit.Assert.*;

public class IslandMotionTest {
    private static final float EPSILON = 1e-5f;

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
        assertEquals(0.0f, IslandMotion.alphaIn(0.0f), EPSILON);
        assertEquals(0.0f, IslandMotion.alphaIn(0.2f), EPSILON);
        assertEquals(1.0f, IslandMotion.alphaIn(0.8f), EPSILON);
        assertEquals(1.0f, IslandMotion.alphaIn(1.0f), EPSILON);
        assertTrue(IslandMotion.alphaIn(0.5f) > 0.4f && IslandMotion.alphaIn(0.5f) < 0.6f);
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
