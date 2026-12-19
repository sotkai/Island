package dev.sotkai.island;

import android.graphics.Rect;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class MorphFrameTest {
    private final Rect panel = new Rect(40, 106, 1040, 1010);

    @Test public void stationarySurfaceRevealsAtTheExactCameraLocation() {
        Rect surface = new Rect(5, 3, 476, 446);
        Rect expanded = new Rect(13, 48, 468, 438);
        Rect source = new Rect(135, 3, 345, 48);
        int shift = MorphFrame.startOffset(surface, expanded, source);
        assertEquals(-45, shift);
        Rect projected = new Rect(source);
        projected.offset(0, -shift);
        Rect first = MorphFrame.folded(expanded, projected);
        first.offset(expanded.left, expanded.top + shift);
        assertEquals(source, first);
    }

    @Test public void offsetDoesNotPullViewsOutsideAClippedOrSideSurface() {
        Rect surface = new Rect(30, 100, 1050, 1020);
        assertEquals(-6, MorphFrame.startOffset(surface, panel, new Rect(0, 0, 22, 90)));
        assertEquals(0, MorphFrame.startOffset(surface, panel, new Rect(0, 960, 22, 1020)));
    }

    @Test public void centeredLensAbovePanelIsProjectedOntoItsTopEdge() {
        Rect compact = new Rect(370, 12, 710, 99);
        assertEquals(new Rect(330, 0, 670, 1), MorphFrame.folded(panel, compact));
    }

    @Test public void cameraTouchPaddingCannotCreateASecondCapsuleWhenClosing() {
        Rect visiblePill = new Rect(135, 3, 345, 48);
        Rect expandedContent = new Rect(13, 48, 468, 438);
        assertEquals(new Rect(122, 0, 332, 1), MorphFrame.folded(expandedContent, visiblePill));
    }

    @Test public void onlyOverlappingPartIsProjectedWhenPillIsPartlyOutside() {
        assertEquals(new Rect(10, 0, 900, 14), MorphFrame.folded(panel, new Rect(50, 60, 940, 120)));
    }

    @Test public void innerCoordinatesAreExactIncludingOddWidths() {
        Rect compact = new Rect(606, 708, 771, 751);
        assertEquals(new Rect(566, 602, 731, 645), MorphFrame.folded(panel, compact));
    }

    @Test public void bottomRightPlacementStaysOnScreen() {
        Rect compact = new Rect(1000, 980, 1080, 1090);
        assertEquals(new Rect(960, 874, 1000, 904), MorphFrame.folded(panel, compact));
    }

    @Test public void asymmetricLeftEdgeWorksWithNegativeDisplayOffsets() {
        Rect origin = new Rect(-340, -90, 60, 300);
        assertEquals(new Rect(0, 0, 14, 65),
                MorphFrame.folded(origin, new Rect(-406, -125, -326, -25)));
    }

    @Test public void widerSourceIsClampedAndInputsAreNeverModified() {
        Rect old = new Rect(0, 0, 1080, 60);
        assertEquals(new Rect(0, 0, 1000, 1), MorphFrame.folded(panel, old));
        assertEquals(new Rect(0, 0, 1080, 60), old);
        assertEquals(new Rect(40, 106, 1040, 1010), panel);
    }

    @Test public void sameBoundsStayStillAtAnyProgress() {
        Rect start = MorphFrame.folded(panel, panel), out = new Rect();
        MorphFrame.interpolate(out, start, panel.width(), panel.height(), .4f);
        assertEquals(start, out);
        assertEquals(new Rect(0, 0, 1000, 904), out);
    }

    @Test public void springOvershootNeverRevealsPixelsOutsideTarget() {
        Rect start = new Rect(101, 50, 312, 98), out = new Rect();
        MorphFrame.interpolate(out, start, panel.width(), panel.height(), -.2f);
        assertEquals(start, out);
        MorphFrame.interpolate(out, start, panel.width(), panel.height(), 1.14f);
        assertEquals(new Rect(0, 0, 1000, 904), out);
    }

    @Test public void revealAndReverseHaveIdenticalFramesAtEveryStep() {
        Rect start = new Rect(300, 0, 700, 54), last = new Rect(start);
        Rect[] frames = new Rect[121];
        for (int i = 0; i <= 120; i++) {
            Rect out = frames[i] = new Rect();
            MorphFrame.interpolate(out, start, 1000, 904, i / 120f);
            assertTrue(out.contains(last));
            assertTrue(Math.abs(500 - out.centerX()) <= 1);
            assertEquals(0, out.top);
            last = out;
        }
        Rect back = new Rect();
        for (int i = 120; i >= 0; i--) {
            MorphFrame.interpolate(back, start, 1000, 904, i / 120f);
            assertEquals(frames[i], back);
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void emptyBoundsCannotStartATransition() {
        MorphFrame.folded(panel, new Rect());
    }
}
