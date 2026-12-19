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
        int taps, moves, settled;
        IslandGesture.Action action;
        @Override public void gesture(IslandGesture.Action a) { action = a; }
        @Override public void settled() { settled++; }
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

    @Test @SdkSuppress(minSdkVersion = 30)
    public void dotIsLocalAfterExpansionAndSwipesNeverDragIt() {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Context app = instrumentation.getTargetContext();
        assumeTrue(Settings.canDrawOverlays(app));
        Display display = app.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        Context ui = app.createDisplayContext(display)
                .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        Prefs prefs = new Prefs(app);
        boolean hadGestures = prefs.data.contains(Prefs.GESTURES);
        boolean gestures = prefs.has(Prefs.GESTURES);
        Listener listener = new Listener();
        OverlayWindow[] holder = new OverlayWindow[1];
        float density = ui.getResources().getDisplayMetrics().density;
        android.graphics.Rect screen = ui.getSystemService(WindowManager.class)
                .getCurrentWindowMetrics().getBounds();
        assumeTrue(screen.width() < screen.height());
        int bar = Math.round(24 * density);
        LensGeometry lens = LensGeometry.compute(screen.width(), screen.height(), 0, bar,
                screen.width(), bar, null, 2, 0, 32, density, 1f);
        Look look = new Look(prefs);
        try {
            prefs.set(Prefs.GESTURES, true);
            instrumentation.runOnMainSync(() -> {
                OverlayWindow window = holder[0] = new OverlayWindow(ui, prefs, listener);
                TextView panel = new TextView(ui);
                panel.setText("Island");
                panel.setMinHeight(Math.round(120 * density));
                window.show(panel, true, false, look, false);
            });
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> {
                OverlayWindow window = holder[0];
                window.showDot(look, lens, true);
                View disk = window.surface().getChildAt(window.surface().getChildCount() - 1);
                assertEquals(IdleCamera.diameter(lens, density), disk.getMeasuredWidth());
                assertEquals(disk.getMeasuredWidth(), disk.getMeasuredHeight());
            });
            for (int i = 0; i < 100; i++) {
                boolean[] busy = {false};
                instrumentation.runOnMainSync(() -> busy[0] = holder[0].transitioning());
                if (!busy[0]) break;
                SystemClock.sleep(50);
            }
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> {
                OverlayWindow window = holder[0];
                assertFalse(window.transitioning());
                assertEquals(1, window.surface().getChildCount());
                WindowManager.LayoutParams params = (WindowManager.LayoutParams) window.surface().getLayoutParams();
                assertEquals(Math.round(44 * density), params.width);
                assertTrue(params.height < screen.height() / 3);
                assertEquals(lens.centerX, params.x + params.width / 2);
                long down = SystemClock.uptimeMillis();
                touch(window, MotionEvent.ACTION_DOWN, 10, down, down);
                touch(window, MotionEvent.ACTION_MOVE, 10 + 25 * density, down, down + 40);
                touch(window, MotionEvent.ACTION_UP, 10 + 40 * density, down, down + 80);
                assertEquals(IslandGesture.Action.RIGHT, listener.action);
                assertEquals(0, listener.moves);
                assertEquals(0, listener.taps);
                assertFalse(window.busy());
                touch(window, MotionEvent.ACTION_DOWN, 5);
                touch(window, MotionEvent.ACTION_UP, 5);
                assertEquals(1, listener.taps);
                TextView next = new TextView(ui);
                next.setText("Island");
                window.show(next, true, false, look, true);
                window.visible(false);
                assertFalse(window.transitioning());
                assertEquals(1, window.surface().getChildCount());
                assertSame(next, window.surface().getChildAt(0));
            });
        } finally {
            instrumentation.runOnMainSync(() -> {
                if (holder[0] != null) holder[0].remove();
            });
            if (hadGestures) prefs.set(Prefs.GESTURES, gestures);
            else prefs.data.edit().remove(Prefs.GESTURES).apply();
        }
    }

    private static void touch(OverlayWindow view, int action, float x) {
        long now = SystemClock.uptimeMillis();
        touch(view, action, x, now, now);
    }

    private static void touch(OverlayWindow view, int action, float x, long down, long now) {
        MotionEvent event = MotionEvent.obtain(down, now, action, x, 5, 0);
        try { view.surface().dispatchTouchEvent(event); }
        finally { event.recycle(); }
    }
}
