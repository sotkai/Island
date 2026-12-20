package dev.sotkai.island;

import org.junit.Test;
import static org.junit.Assert.*;

public class PanelPullTest {
    private final PanelPull pull = new PanelPull(24, 3f);

    @Test public void idleAndSubSlopTouchesRemainTaps() {
        assertFalse(pull.capture(90, 300));
        pull.begin(false, 540, 112, 0);
        assertFalse(pull.capture(543, 136));
        assertFalse(pull.commit(136, 50));
        assertEquals(0f, pull.progress(136), 0f);
    }

    @Test public void horizontalScrollAndSwipeUpDoNotBecomePullDown() {
        pull.begin(false, 500, 120, 0);
        assertFalse(pull.capture(550, 133));
        assertFalse(pull.capture(500, 490));
        pull.begin(false, 500, 120, 0);
        assertFalse(pull.capture(500, 80));
        assertFalse(pull.capture(500, 360));
    }

    @Test public void diagonalMotionHasToResolveBeforeCapture() {
        pull.begin(false, 500, 120, 0);
        assertFalse(pull.capture(540, 163));
        assertTrue(pull.capture(542, 211));
        assertTrue(pull.capture(850, 213));
        assertTrue(pull.commit(213, 140));
    }

    @Test public void progressTracksFingerInBothDirectionsAndClamps() {
        pull.begin(false, 550, 90, 10);
        assertTrue(pull.capture(551, 160));
        float last = 0f;
        for (int y = 90; y <= 800; y++) {
            float next = pull.progress(y);
            assertTrue(next >= last && next <= 1f);
            last = next;
        }
        assertEquals(1f, last, 0f);
        assertEquals(.5f, pull.progress(366), .0001f);
        assertTrue(pull.commit(270, 800));
        assertFalse(pull.commit(98, 850));
        assertEquals(0f, pull.progress(60), 0f);
    }

    @Test public void flickAndDeliberateDragUseDifferentThresholds() {
        pull.begin(false, 500, 120, 500);
        assertTrue(pull.capture(500, 171));
        assertTrue(pull.commit(171, 620));
        assertFalse(pull.commit(171, 920));
        assertTrue(pull.commit(232, 950));
    }

    @Test public void headerCloseReachesFullProgressNearCamera() {
        pull.begin(true, 500, 160, 500);
        assertFalse(pull.capture(500, 140));
        assertTrue(pull.capture(500, 122));
        assertFalse(pull.commit(122, 800));
        assertTrue(pull.commit(100, 800));
        assertEquals(1f, pull.progress(0), 0f);
        assertEquals(0f, pull.progress(166), 0f);
    }

    @Test public void cancelledGestureHasNoDestination() {
        pull.begin(true, 500, 196, 0);
        assertTrue(pull.capture(502, 70));
        pull.cancel();
        assertFalse(pull.captured());
        assertFalse(pull.capture(502, 70));
        assertFalse(pull.commit(70, 450));
    }

    @Test public void windowInsetsDoNotAffectOpening() {
        PanelPull other = new PanelPull(24, 3f);
        pull.begin(false, 500, 100, 1000);
        other.begin(false, 10, 410, 1000);
        assertTrue(pull.capture(500, 250));
        assertTrue(other.capture(10, 560));
        assertEquals(pull.progress(250), other.progress(560), .00001f);
        assertEquals(pull.commit(250, 1210), other.commit(560, 1210));
    }

    @Test public void animationStartsAtReleasedContourAndFinishesAtRequestedSide() {
        for (float from : new float[]{0f, .2f, .54f, .77f, 1.01f, 1.05f}) {
            for (int style = 0; style <= 2; style++) {
                for (boolean open : new boolean[] {true, false}) {
                    assertEquals(from, IslandMotion.settle(style, open, from, 0f), .00001f);
                    assertEquals(open ? 1f : 0f, IslandMotion.settle(style, open, from, 1f), .00001f);
                }
            }
        }
    }

    @Test public void nearlyCompletePullDoesNotReplayFullAnimation() {
        assertEquals(0, IslandMotion.settleMillis(true, 270, 1f));
        assertEquals(0, IslandMotion.settleMillis(false, 270, 0f));
        assertEquals(0, IslandMotion.settleMillis(true, 0, 0f));
        assertTrue(IslandMotion.settleMillis(true, 270, .9f) < 100);
        assertTrue(IslandMotion.settleMillis(false, 270, .12f) < 100);
        assertEquals(270, IslandMotion.settleMillis(true, 270, 0f));
        assertEquals(216, IslandMotion.settleMillis(false, 270, 1f));
    }
}
