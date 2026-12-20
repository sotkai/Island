package dev.sotkai.island;

import org.junit.Test;
import static org.junit.Assert.*;

public class IdleCameraTest {
    @Test public void panelTimeAndClosingMotionDoNotCountTowardTheIdleDelay() {
        IdleCamera idle = new IdleCamera();
        idle.update(200, true, false);
        idle.pause();
        assertEquals(Long.MAX_VALUE, idle.visibleAgain(10000));
        assertEquals(20000, idle.update(16000, true, false));
        assertEquals(20270, idle.visibleAgain(16270));
        assertEquals(20270, idle.update(20269, true, false));
        assertFalse(idle.collapsed());
        assertEquals(Long.MAX_VALUE, idle.update(20270, true, false));
        assertTrue(idle.collapsed());
    }

    @Test public void touchingThePillExtendsTheDeadlineWithoutRevivingADot() {
        IdleCamera idle = new IdleCamera();
        assertEquals(Long.MAX_VALUE, idle.visibleAgain(0));
        idle.update(10, true, false);
        assertEquals(7800, idle.visibleAgain(3800));
        idle.collapse();
        assertEquals(Long.MAX_VALUE, idle.visibleAgain(8000));
        assertTrue(idle.collapsed());
    }

    @Test public void unrelatedSignalsDoNotRestartTheCountdownOrWakeTheDot() {
        IdleCamera idle = new IdleCamera();
        assertEquals(4100, idle.update(100, true, false));
        assertEquals(4100, idle.update(4099, true, false));
        assertFalse(idle.collapsed());
        assertEquals(Long.MAX_VALUE, idle.update(4100, true, false));
        assertTrue(idle.collapsed());
        assertEquals(Long.MAX_VALUE, idle.update(8000, true, false));
        assertTrue(idle.collapsed());
        assertEquals(12001, idle.update(8001, true, true));
        assertFalse(idle.collapsed());
    }

    @Test public void losingTheCameraOrOpeningAnActivityResetsTheState() {
        IdleCamera idle = new IdleCamera();
        idle.collapse();
        assertTrue(idle.collapsed());
        assertEquals(Long.MAX_VALUE, idle.update(5000, false, false));
        assertFalse(idle.collapsed());
        assertEquals(14000, idle.update(10000, true, false));
        idle.collapse();
        idle.wake(13000);
        assertEquals(17000, idle.update(13999, true, false));
        assertFalse(idle.collapsed());
    }

    @Test public void diameterCoversTheReportedHoleButRespectsTheReservedCenter() {
        LensGeometry lens = LensGeometry.compute(1440, 3120, 0, 100, 1440, 100,
                new LensGeometry.Cutout(677, 0, 755, 91), 2, 0, 18, 3f, .8f);
        assertTrue(lens.active);
        int size = IdleCamera.diameter(lens, 3f);
        assertTrue(size >= 86);
        assertTrue(size <= lens.gapPx);
        LensGeometry fallback = LensGeometry.compute(1080, 2340, 0, 90, 1080, 90,
                null, 2, 0, 32, 3f, 1.35f);
        assertEquals(69, IdleCamera.diameter(fallback, 3f));
    }
}
