package dev.sotkai.island;

import android.app.Instrumentation;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Binder;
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

import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

@RunWith(AndroidJUnit4.class)
public class OverlayLifecycleTest {
    private static class Listener implements OverlayWindow.Events {
        int taps, moves;
        @Override public void tapped() { taps++; }
        @Override public void outside() {}
        @Override public void moved(int x, int y, boolean edge) { moves++; }
        @Override public void touched(boolean down) {}
        @Override public void visibilityChanged() {}
        @Override public void failure() { fail("Overlay permission granted but add or update failed"); }
    }

    @Test public void workerCannotChangeIconsAsAnOrdinaryApplication() {
        IslandBarWorker worker = new IslandBarWorker();
        assertFalse(worker.hide(null));
        assertFalse(worker.hide(new Binder()));
        assertTrue(worker.restore());
        worker.destroy();
        assertFalse(worker.hide(new Binder()));
    }

    @Test @SdkSuppress(minSdkVersion = 30)
    public void rotationAndHideCancelPendingTouchesAndAllowNextTap() {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Context app = instrumentation.getTargetContext();
        assumeTrue(Settings.canDrawOverlays(app));
        instrumentation.runOnMainSync(() -> {
            Display display = app.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            Context ui = app.createDisplayContext(display)
                    .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
            Prefs prefs = new Prefs(app);
            Listener listener = new Listener();
            OverlayWindow window = new OverlayWindow(ui, prefs, listener);
            TextView child = new TextView(ui);
            child.setText("Island");
            try {
                window.show(child, false, false, new Look(prefs), false);
                touch(window, MotionEvent.ACTION_DOWN, 5);
                assertTrue(window.busy());
                touch(window, MotionEvent.ACTION_MOVE, 150);
                window.recomputeBounds();
                assertFalse(window.busy());
                assertFalse(child.isPressed());
                touch(window, MotionEvent.ACTION_UP, 150);
                assertEquals(0, listener.moves);
                assertEquals(0, listener.taps);

                touch(window, MotionEvent.ACTION_DOWN, 5);
                window.visible(false);
                assertFalse(window.busy());
                assertFalse(child.isPressed());
                window.visible(true);
                touch(window, MotionEvent.ACTION_UP, 5);
                assertEquals(0, listener.taps);

                touch(window, MotionEvent.ACTION_DOWN, 5);
                touch(window, MotionEvent.ACTION_UP, 5);
                assertEquals(1, listener.taps);
                assertEquals(0, listener.moves);
            } finally {
                window.remove();
            }
        });
    }

    private static void touch(View view, int action, float x) {
        long now = SystemClock.uptimeMillis();
        MotionEvent event = MotionEvent.obtain(now, now, action, x, 5, 0);
        try { view.dispatchTouchEvent(event); }
        finally { event.recycle(); }
    }
}
