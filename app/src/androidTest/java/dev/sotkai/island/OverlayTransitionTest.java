package dev.sotkai.island;

import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Display;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/** Exercise real WindowManager layout and view attachment on the test display. */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 30)
public class OverlayTransitionTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private OverlayWindow window;
    private OverlaySurface small, large;
    private Look look;
    private TextView compact, panel;
    private Rect closed, open;
    private int taps, touches, outside;
    private final OverlayWindow.Events listener = new OverlayWindow.Events() {
        @Override public void tapped() { taps++; }
        @Override public void outside() { outside++; }
        @Override public void touched(boolean down) { touches += down ? 1 : -1; }
        @Override public void moved(int x, int y, boolean edge) {}
        @Override public void visibilityChanged() {}
        @Override public void failure() { fail("Cannot attach bounded overlay"); }
    };

    @Before public void start() throws Exception {
        Context app = instrumentation.getTargetContext();
        assumeTrue(Settings.canDrawOverlays(app));
        Prefs prefs = new Prefs(app);
        look = new Look(prefs);
        assumeTrue("Enable motion in Android and Island", look.animate);
        Display display = app.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        Context ui = app.createDisplayContext(display)
                .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        main(() -> {
            window = new OverlayWindow(ui, prefs, listener);
            compact = new TextView(ui);
            compact.setText("Island");
            compact.setMinWidth(140);
            compact.setMinHeight(52);
            panel = new TextView(ui);
            panel.setText("Island • panel");
            panel.setMinHeight(218);
            window.preparePanel(panel, look);
            window.show(compact, false, false, look, false);
            small = window.surface();
            closed = params(small);
        });
        await(() -> small.ready());
    }

    @After public void stop() throws Exception {
        if (window != null) main(() -> window.remove());
    }

    private void main(Runnable run) throws Exception {
        FutureTask<Void> request = new FutureTask<>(run, null);
        instrumentation.runOnMainSync(request);
        request.get(10, TimeUnit.SECONDS);
    }

    private void await(BooleanSupplier condition) throws Exception {
        boolean[] ready = {false};
        long end = SystemClock.elapsedRealtime() + 8_000;
        do {
            main(() -> ready[0] = condition.getAsBoolean());
            if (ready[0]) return;
            SystemClock.sleep(24);
        } while (SystemClock.elapsedRealtime() < end);
        fail("Window did not settle");
    }

    private static Rect params(OverlaySurface surface) {
        WindowManager.LayoutParams p = (WindowManager.LayoutParams) surface.getLayoutParams();
        return new Rect(p.x, p.y, p.x + p.width, p.y + p.height);
    }

    private void expand() {
        window.show(panel, true, false, look, true);
        large = window.surface();
        open = params(large);
        assertNotSame(small, large);
        assertTrue(window.transitioning());
        assertEquals(open, large.bounds);
        assertEquals(closed, params(small));
        assertTrue(open.width() > closed.width());
        assertSame(compact, small.child);
        assertSame(panel, large.child);
        assertEquals(1f, compact.getAlpha(), 0);
        assertEquals(0f, panel.getAlpha(), 0);
    }

    private static void inactive(OverlaySurface surface) {
        assertEquals(View.INVISIBLE, surface.getVisibility());
        assertEquals(0, surface.getChildCount());
        assertNull(surface.child);
        WindowManager.LayoutParams p = (WindowManager.LayoutParams) surface.getLayoutParams();
        assertTrue((p.flags & WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) != 0);
    }

    @Test public void openCloseReusesBoundedSurfacesWithoutMovingEitherLiveWindow() throws Exception {
        for (int i = 0; i < 3; i++) {
            OverlaySurface previous = large;
            main(this::expand);
            if (previous != null) assertSame(previous, large);
            await(() -> {
                assertEquals(closed, params(small));
                assertEquals(open, params(large));
                return !window.transitioning() && large.ready();
            });
            main(() -> {
                inactive(small);
                assertSame(large, window.surface());
                assertEquals(1f, panel.getAlpha(), 0);
                assertEquals(0f, panel.getTranslationY(), 0);
                assertFalse(panel.getClipToOutline());
                window.show(compact, false, false, look, true);
                assertSame(small, window.surface());
                assertTrue(window.transitioning());
            });
            await(() -> {
                assertEquals(closed, params(small));
                assertEquals(open, params(large));
                return !window.transitioning() && small.ready();
            });
            main(() -> {
                inactive(large);
                assertEquals(1f, compact.getAlpha(), 0);
                assertEquals(closed, params(small));
            });
        }
    }

    @Test public void secondTapBeforePreDrawRetainsOriginalAndDestroysNoWindow() throws Exception {
        main(() -> {
            for (int i = 0; i < 10; i++) {
                expand();
                window.show(compact, false, false, look, true);
                assertSame(small, window.surface());
                assertFalse(window.transitioning());
                assertTrue(small.ready());
                assertEquals(1f, compact.getAlpha(), 0);
                assertEquals(closed, params(small));
                inactive(large);
            }
            tap(5, 5);
            assertEquals(1, taps);
            assertEquals(0, touches);
        });
    }

    @Test public void inFlightReverseRestoresStateWithoutASecondAnimation() throws Exception {
        main(this::expand);
        await(() -> !window.transitioning() || panel.getAlpha() > 0);
        main(() -> {
            window.show(compact, false, false, look, true);
            assertSame(small, window.surface());
            assertEquals(closed, params(small));
        });
        await(() -> small.ready() && !window.transitioning());
        main(() -> {
            inactive(large);
            assertEquals(1f, panel.getAlpha(), 0);
            assertFalse(panel.getClipToOutline());
            tap(3, 3);
            assertEquals(1, taps);
        });
    }

    @Test public void smallFingerMotionDoesNotStretchAndCancelledTouchDoesNotClick() throws Exception {
        main(() -> {
            send(MotionEvent.ACTION_DOWN, 5, 5);
            send(MotionEvent.ACTION_MOVE, 6, 6);
            assertTrue(compact.isPressed());
            assertEquals(1f, compact.getScaleX(), 0);
            assertEquals(1f, compact.getScaleY(), 0);
            assertEquals(closed, params(small));
            send(MotionEvent.ACTION_CANCEL, 6, 6);
            assertEquals(0, taps);
            assertFalse(window.busy());
            assertFalse(compact.isPressed());
            tap(5, 5);
            assertEquals(1, taps);
            assertEquals(0, touches);
        });
    }

    @Test public void touchesOnPaddingNeverLeaveBusySet() throws Exception {
        main(this::expand);
        await(() -> !window.transitioning());
        main(() -> {
            tap(1, large.content.top - large.bounds.top + 1);
            assertEquals(0, touches);
            assertFalse(window.busy());
            send(MotionEvent.ACTION_OUTSIDE, -1, -1);
            assertEquals(1, outside);
            assertFalse(window.busy());
        });
    }

    @Test public void screenOffAndRemovalClearBothSurfacesInMidTransition() throws Exception {
        main(() -> {
            expand();
            window.clear();
            assertFalse(window.transitioning());
            inactive(small);
            inactive(large);
            window.visible(true);
            assertNull(window.surface().child);
            window.show(compact, false, false, look, false);
        });
        await(() -> window.surface().ready());
        main(() -> {
            window.show(panel, true, false, look, true);
            window.remove();
            assertFalse(small.isAttachedToWindow());
            assertFalse(large.isAttachedToWindow());
            assertFalse(window.transitioning());
            assertNull(compact.getParent());
            assertNull(panel.getParent());
        });
    }

    @Test public void disableMotionReplacesContentImmediately() throws Exception {
        main(() -> {
            window.show(panel, true, false, look, false);
            assertFalse(window.transitioning());
            assertEquals(1f, panel.getAlpha(), 0);
            assertTrue(window.surface().expanded);
            inactive(small);
        });
    }

    @Test @SdkSuppress(minSdkVersion = 35)
    public void refreshRatePreferenceReleasedOnSettlementAndCancellation() throws Exception {
        main(() -> {
            compact.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_NORMAL);
            panel.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_NO_PREFERENCE);
            expand();
            assertEquals(View.REQUESTED_FRAME_RATE_CATEGORY_HIGH, compact.getRequestedFrameRate(), 0f);
            assertEquals(View.REQUESTED_FRAME_RATE_CATEGORY_HIGH, panel.getRequestedFrameRate(), 0f);
        });
        await(() -> !window.transitioning());
        main(() -> {
            assertEquals(View.REQUESTED_FRAME_RATE_CATEGORY_NORMAL, compact.getRequestedFrameRate(), 0f);
            assertEquals(View.REQUESTED_FRAME_RATE_CATEGORY_NO_PREFERENCE, panel.getRequestedFrameRate(), 0f);
            window.show(compact, false, false, look, true);
            assertEquals(View.REQUESTED_FRAME_RATE_CATEGORY_HIGH, panel.getRequestedFrameRate(), 0f);
            window.clear();
            assertEquals(View.REQUESTED_FRAME_RATE_CATEGORY_NORMAL, compact.getRequestedFrameRate(), 0f);
            assertEquals(View.REQUESTED_FRAME_RATE_CATEGORY_NO_PREFERENCE, panel.getRequestedFrameRate(), 0f);
        });
    }

    private void tap(float x, float y) {
        send(MotionEvent.ACTION_DOWN, x, y);
        send(MotionEvent.ACTION_UP, x, y);
    }

    private void send(int action, float x, float y) {
        long now = SystemClock.uptimeMillis();
        MotionEvent touch = MotionEvent.obtain(now, now, action, x, y, 0);
        try { window.surface().dispatchTouchEvent(touch); }
        finally { touch.recycle(); }
    }
}
