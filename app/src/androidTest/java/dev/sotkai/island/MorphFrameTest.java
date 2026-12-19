package dev.sotkai.island;

import android.graphics.Rect;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class MorphFrameTest {
    @Test
    public void centeredPillToPanel() {
        Rect oldWin = new Rect(490, 100, 590, 160);
        Rect newWin = new Rect(340, 156, 740, 956);
        Rect oldChild = new Rect(490, 100, 590, 160);
        Rect newChild = new Rect(340, 156, 740, 956);

        MorphFrame frame = MorphFrame.between(oldWin, newWin, oldChild, newChild, 1080, 2400);

        assertNotNull(frame);
        assertTrue(frame.window.contains(oldWin));
        assertTrue(frame.window.contains(newWin));
        assertTrue(frame.window.left >= 0 && frame.window.right <= 1080);
        assertTrue(frame.window.top >= 0 && frame.window.bottom <= 2400);
        assertEquals(400f, frame.to.width(), 0.1f);
        assertEquals(100f, frame.from.width(), 0.1f);
    }

    @Test
    public void panelToPillReverse() {
        Rect oldWin = new Rect(340, 156, 740, 956);
        Rect newWin = new Rect(490, 100, 590, 160);
        Rect oldChild = new Rect(340, 156, 740, 956);
        Rect newChild = new Rect(490, 100, 590, 160);

        MorphFrame frame = MorphFrame.between(oldWin, newWin, oldChild, newChild, 1080, 2400);

        assertNotNull(frame);
        assertTrue(frame.window.contains(oldWin));
        assertTrue(frame.window.contains(newWin));
        assertEquals(400f, frame.from.width(), 0.1f);
        assertEquals(100f, frame.to.width(), 0.1f);
    }

    @Test
    public void rightDocked() {
        Rect oldWin = new Rect(1064, 1200, 1080, 1250);
        Rect newWin = new Rect(680, 800, 1080, 1600);
        Rect oldChild = new Rect(1064, 1200, 1080, 1250);
        Rect newChild = new Rect(680, 800, 1080, 1600);

        MorphFrame frame = MorphFrame.between(oldWin, newWin, oldChild, newChild, 1080, 2400);

        assertNotNull(frame);
        assertEquals(1080, frame.window.right);
        assertTrue(frame.window.left < frame.window.right);
    }

    @Test
    public void bottomDocked() {
        Rect oldWin = new Rect(500, 2384, 580, 2400);
        Rect newWin = new Rect(340, 1600, 740, 2400);
        Rect oldChild = new Rect(500, 2384, 580, 2400);
        Rect newChild = new Rect(340, 1600, 740, 2400);

        MorphFrame frame = MorphFrame.between(oldWin, newWin, oldChild, newChild, 1080, 2400);

        assertNotNull(frame);
        assertEquals(2400, frame.window.bottom);
        assertTrue(frame.window.top < frame.window.bottom);
    }

    @Test
    public void rejectsNonPositive() {
        Rect bad = new Rect(100, 100, 100, 100);
        assertNull(MorphFrame.between(bad, new Rect(0, 0, 100, 100),
            bad, new Rect(0, 0, 100, 100), 1080, 2400));
    }

    @Test
    public void rejectsHuge() {
        Rect huge = new Rect(0, 0, 3000, 3000);
        assertNull(MorphFrame.between(huge, new Rect(0, 0, 100, 100),
            huge, new Rect(0, 0, 100, 100), 1080, 2400));
    }

    @Test
    public void rejectsFarDistance() {
        Rect far = new Rect(0, 0, 100, 100);
        Rect other = new Rect(10000, 10000, 10100, 10100);
        assertNull(MorphFrame.between(far, other, far, other, 1080, 2400));
    }
}
