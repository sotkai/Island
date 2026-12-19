package dev.sotkai.island;

import org.junit.Test;
import static org.junit.Assert.*;

public class IslandGestureTest {
    private static final float DENSITY = 3.0f;
    private static final int SLOP = 24;
    private static final long HOLD_MILLIS = 500;

    @Test public void tinyMotionsAndExactBoundaryNeverPullThePill() {
        IslandGesture g = new IslandGesture(DENSITY, SLOP, HOLD_MILLIS);
        g.begin(450, 70, 0, true, false);
        for (int i = 0; i <= SLOP; i++) {
            assertEquals(IslandGesture.Action.NONE, g.move(450 + i, 70, i * 3));
            assertFalse(g.swiping());
        }
        assertEquals(IslandGesture.Action.TAP, g.end(450 + SLOP, 70, 85));
        assertFalse(g.swiping());
    }

    @Test public void cancelledPullNeverLeaksIntoFollowingTap() {
        IslandGesture g = new IslandGesture(DENSITY, SLOP, HOLD_MILLIS);
        g.begin(4, 9, 0, true, true);
        g.move(4, 98, 120);
        assertTrue(g.swiping());
        g.cancel();
        assertFalse(g.swiping());
        assertEquals(IslandGesture.Action.NONE, g.end(4, 150, 168));
        g.begin(4, 9, 170, true, false);
        assertFalse(g.swiping());
        assertEquals(IslandGesture.Action.TAP, g.end(4, 10, 187));
    }

    @Test public void dragsNeverRequestSwipeDeformation() {
        IslandGesture g = new IslandGesture(DENSITY, SLOP, HOLD_MILLIS);
        for (boolean gestures : new boolean[]{true, false}) {
            g.begin(110, 55, 100, gestures, false);
            assertEquals(IslandGesture.Action.DRAG, g.move(146, 60, 620));
            assertFalse(g.swiping());
            assertEquals(IslandGesture.Action.DRAG, g.end(160, 60, 644));
        }
    }

    @Test public void repeatedTapsAreIndependentEvenWithinOneFrame() {
        IslandGesture g = new IslandGesture(DENSITY, SLOP, HOLD_MILLIS);
        for (int i = 0; i < 100; i++) {
            g.begin(239, 40, 8L * i, true, false);
            assertEquals(IslandGesture.Action.TAP, g.end(239, 42, 8L * i + 6));
            assertEquals(IslandGesture.Action.NONE, g.end(239, 42, 8L * i + 7));
        }
    }

    @Test
    public void testTap() {
        IslandGesture g = new IslandGesture(DENSITY, SLOP, HOLD_MILLIS);
        g.begin(100, 100, 0, true, false);
        assertEquals(IslandGesture.Action.NONE, g.move(102, 102, 100));
        assertEquals(IslandGesture.Action.TAP, g.end(102, 102, 200));
    }

    @Test
    public void testHold() {
        IslandGesture g = new IslandGesture(DENSITY, SLOP, HOLD_MILLIS);
        g.begin(100, 100, 0, true, false);
        assertEquals(IslandGesture.Action.NONE, g.move(102, 102, 400));
        assertEquals(IslandGesture.Action.HOLD, g.end(102, 102, 600));
    }

    @Test
    public void testDragWithoutGestures() {
        IslandGesture g = new IslandGesture(DENSITY, SLOP, HOLD_MILLIS);
        g.begin(100, 100, 0, false, false);
        assertEquals(IslandGesture.Action.NONE, g.move(110, 110, 100));
        assertEquals(IslandGesture.Action.DRAG, g.move(140, 140, 200));
        assertEquals(IslandGesture.Action.DRAG, g.end(150, 150, 300));
    }

    @Test
    public void testDragAfterHoldTime() {
        IslandGesture g = new IslandGesture(DENSITY, SLOP, HOLD_MILLIS);
        g.begin(100, 100, 0, true, false);
        assertEquals(IslandGesture.Action.NONE, g.move(102, 102, 400));
        assertEquals(IslandGesture.Action.DRAG, g.move(140, 140, 600));
        assertEquals(IslandGesture.Action.DRAG, g.end(150, 150, 700));
    }

    @Test
    public void testDragContinuesAfterReversal() {
        IslandGesture g = new IslandGesture(DENSITY, SLOP, HOLD_MILLIS);
        g.begin(100, 100, 0, false, false);
        assertEquals(IslandGesture.Action.DRAG, g.move(140, 140, 100));
        assertEquals(IslandGesture.Action.DRAG, g.move(120, 120, 200));
        assertEquals(IslandGesture.Action.DRAG, g.move(90, 90, 300));
        assertEquals(IslandGesture.Action.DRAG, g.end(80, 80, 400));
    }

    @Test
    public void testSwipeRight() {
        IslandGesture g = new IslandGesture(DENSITY, SLOP, HOLD_MILLIS);
        g.begin(100, 100, 0, true, false);
        assertEquals(IslandGesture.Action.NONE, g.move(165, 102, 100));
        assertEquals(IslandGesture.Action.RIGHT, g.end(165, 102, 200));
    }

    @Test
    public void testSwipeDown() {
        IslandGesture g = new IslandGesture(DENSITY, SLOP, HOLD_MILLIS);
        g.begin(100, 100, 0, true, false);
        assertEquals(IslandGesture.Action.NONE, g.move(102, 145, 100));
        assertEquals(IslandGesture.Action.DOWN, g.end(102, 145, 200));
    }

    @Test
    public void testLockedPreventsDrag() {
        IslandGesture g = new IslandGesture(DENSITY, SLOP, HOLD_MILLIS);
        g.begin(100, 100, 0, false, true);
        assertEquals(IslandGesture.Action.NONE, g.move(150, 150, 100));
        assertEquals(IslandGesture.Action.NONE, g.end(150, 150, 200));
    }

    @Test
    public void testLockedAllowsSwipe() {
        IslandGesture g = new IslandGesture(DENSITY, SLOP, HOLD_MILLIS);
        g.begin(100, 100, 0, true, true);
        assertEquals(IslandGesture.Action.NONE, g.move(165, 102, 100));
        assertEquals(IslandGesture.Action.RIGHT, g.end(165, 102, 200));
    }

    @Test
    public void testInsufficientDistanceNoSwipe() {
        IslandGesture g = new IslandGesture(DENSITY, SLOP, HOLD_MILLIS);
        g.begin(100, 100, 0, true, false);
        assertEquals(IslandGesture.Action.NONE, g.move(130, 102, 100));
        assertEquals(IslandGesture.Action.NONE, g.end(130, 102, 200));
    }

    @Test
    public void testResistanceFormula() {
        assertEquals(50.0f, IslandGesture.resistance(100, 100), 0.01f);
        assertEquals(-50.0f, IslandGesture.resistance(-100, 100), 0.01f);
        assertEquals(0.0f, IslandGesture.resistance(0, 100), 0.01f);
        assertEquals(66.67f, IslandGesture.resistance(200, 100), 0.01f);
    }
}
