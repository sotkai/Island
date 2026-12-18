package dev.sotkai.island;

import android.content.Context;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.DisplayCutout;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 30)
public class CameraIntegrationTest {

    @Test
    public void testCenteredCutout1440x3120() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        float density = context.getResources().getDisplayMetrics().density;

        Rect bounds = new Rect(0, 0, 1440, 3120);
        int statusHeight = Math.round(28 * density);
        WindowInsets insets = buildInsets(statusHeight, Math.round(48 * density),
                new Rect(696, 0, 744, Math.round(36 * density)));

        CameraArea area = CameraArea.fromInsets(bounds, insets, density);

        assertEquals(1440, area.width);
        assertEquals(3120, area.height);
        assertNotNull(area.cutout);
        assertTrue(Math.abs(area.cutout.centerX() - 720) <= 24);

        assertEquals(1440, area.safe.right);
        assertEquals(3120 - Math.round(48 * density), area.safe.bottom);
        assertTrue(area.lens(1, 0, 32, 1).active);
        assertTrue(area.safe.top >= statusHeight);
    }

    @Test
    public void testOffCenterCutout1080x2340() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        float density = context.getResources().getDisplayMetrics().density;

        Rect bounds = new Rect(0, 0, 1080, 2340);
        WindowInsets insets = buildInsets(Math.round(26 * density), Math.round(48 * density),
                new Rect(420, 0, 460, Math.round(32 * density)));

        CameraArea area = CameraArea.fromInsets(bounds, insets, density);

        assertNotNull(area.cutout);
        assertTrue(Math.abs(area.cutout.centerX() - 540) > Math.round(20 * density));
        assertFalse(area.lens(1, 0, 32, 1).active);
    }

    @Test
    public void testNoCutout() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        float density = context.getResources().getDisplayMetrics().density;

        Rect bounds = new Rect(0, 0, 1080, 2400);
        WindowInsets insets = buildInsets(Math.round(24 * density), Math.round(48 * density), null);

        CameraArea area = CameraArea.fromInsets(bounds, insets, density);

        assertNull(area.cutout);
        LensGeometry geometry = area.lens(2, 0, 24, 1.0f);
        assertFalse(area.lens(1, 0, 24, 1.0f).active);
        assertTrue(geometry.active);
    }

    @Test
    public void testHugeCutout() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        float density = context.getResources().getDisplayMetrics().density;

        Rect bounds = new Rect(0, 0, 1440, 3120);
        WindowInsets insets = buildInsets(Math.round(32 * density), Math.round(48 * density),
                new Rect(600, 0, 840, Math.round(100 * density)));

        CameraArea area = CameraArea.fromInsets(bounds, insets, density);

        LensGeometry geometry = area.lens(1, 0, 24, 1.0f);
        assertFalse(geometry.active);
    }

    @Test
    public void testLandscapeRotation() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        float density = context.getResources().getDisplayMetrics().density;

        Rect bounds = new Rect(0, 0, 3120, 1440);
        WindowInsets insets = buildInsets(0, 0, null);

        CameraArea area = CameraArea.fromInsets(bounds, insets, density);

        LensGeometry geometry = area.lens(1, 0, 24, 1.0f);
        assertFalse(geometry.active);
    }

    @Test
    public void testCompactPillNoGapOverlap() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        float density = context.getResources().getDisplayMetrics().density;

        Rect bounds = new Rect(0, 0, 1440, 3120);
        int statusHeight = Math.round(28 * density);
        WindowInsets insets = buildInsets(statusHeight, Math.round(48 * density),
                new Rect(696, 0, 744, Math.round(36 * density)));

        CameraArea area = CameraArea.fromInsets(bounds, insets, density);

        int[] scenarios = {Compact.CLOCK, Compact.TIMER, Compact.MUSIC};
        int[] scales = {80, 90, 100, 115, 135};

        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Prefs prefs = new Prefs(context);
            boolean hadSize = prefs.data.contains(Prefs.SCALE);
            int size = prefs.number(Prefs.SCALE, 100);
            try {
                for (int percent : scales) {
                    // Use the same scale for the measured views and the camera geometry.
                    prefs.set(Prefs.SCALE, percent);
                    for (int scenario : scenarios) {
                        verifyNoGapOverlap(context, area, scenario, percent / 100f);
                    }
                }
            } finally {
                if (hadSize) prefs.set(Prefs.SCALE, size);
                else prefs.data.edit().remove(Prefs.SCALE).apply();
            }
        });
    }

    @Test
    public void testMainActivityImmersive() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            try {
                assertStatusBar(scenario, true);
                assertStatusBar(scenario, false);
                assertStatusBar(scenario, true);
            } finally {
                scenario.onActivity(a -> StatusBars.configure(a.getWindow(), a.p.has(Prefs.HIDE_STATUS_BAR)));
            }
        }
    }

    @Test public void testStatusBarPreferenceAfterRecreate() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Prefs prefs = new Prefs(context);
        boolean hadValue = prefs.data.contains(Prefs.HIDE_STATUS_BAR);
        boolean old = prefs.has(Prefs.HIDE_STATUS_BAR);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            for (boolean hidden : new boolean[]{false, true}) {
                prefs.set(Prefs.HIDE_STATUS_BAR, hidden);
                scenario.recreate();
                awaitStatusBar(scenario, !hidden);
                scenario.onActivity(a -> {
                    WindowInsets insets = a.getWindow().getDecorView().getRootWindowInsets();
                    assertTrue(insets.isVisible(WindowInsets.Type.navigationBars()));
                });
            }
        } finally {
            if (hadValue) prefs.set(Prefs.HIDE_STATUS_BAR, old);
            else prefs.data.edit().remove(Prefs.HIDE_STATUS_BAR).apply();
        }
    }

    private void assertStatusBar(ActivityScenario<MainActivity> scenario, boolean visible) {
        scenario.onActivity(a -> StatusBars.configure(a.getWindow(), !visible));
        awaitStatusBar(scenario, visible);
    }

    private void awaitStatusBar(ActivityScenario<MainActivity> scenario, boolean visible) {
        long deadline = SystemClock.uptimeMillis() + 8000;
        AtomicBoolean applied = new AtomicBoolean(false);
        do {
            scenario.onActivity(a -> {
                View decor = a.getWindow().getDecorView();
                WindowInsets insets = decor.getRootWindowInsets();
                applied.set(decor.hasWindowFocus() && insets != null &&
                        insets.isVisible(WindowInsets.Type.statusBars()) == visible);
            });
            if (applied.get()) return;
            SystemClock.sleep(80);
        } while (SystemClock.uptimeMillis() < deadline);
        fail("Expected status bar visibility " + visible);
    }

    private void verifyNoGapOverlap(Context context, CameraArea area, int scenario,
                                    float scale) {
        Ui ui = new Ui(context);
        Signals s = Signals.get(context);
        LensGeometry geometry = area.lens(1, 0, 24, scale);

        assertTrue(geometry.active);
        Look style = new Look(s.prefs);
        assertEquals(scale, style.scale, 0.001f);
        Compact shell = new Compact(ui, s, style, scenario, null, area.safe.width(), geometry);
        View pill = shell.view;
        pill.measure(View.MeasureSpec.makeMeasureSpec(area.safe.width(), View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int pillWidth = pill.getMeasuredWidth();
        pill.layout(0, 0, pillWidth, pill.getMeasuredHeight());
        assertTrue(pillWidth > geometry.gapPx);
        assertTrue(pillWidth <= area.safe.width());
        assertEquals(geometry.pillHeight, pill.getMeasuredHeight());

        int screenX = geometry.anchorX(pillWidth);
        int gapLeft = screenX + (pillWidth - geometry.gapPx) / 2;
        int gapRight = gapLeft + geometry.gapPx;

        List<View> leaves = collectLeaves(pill);
        int count = 0;
        for (View leaf : leaves) {
            if (!(leaf instanceof TextView || leaf instanceof ImageView)) continue;

            count++;
            assertTrue(leaf.getWidth() > 0);
            int leafLeft = screenX + getParentOffsetX(leaf, pill);
            int leafRight = leafLeft + leaf.getWidth();

            boolean spansGap = leafLeft < gapRight && leafRight > gapLeft;
            assertFalse(String.format("%s перекрывает зазор [%d,%d) в сценарии %d масштаб %.2f",
                    leaf.getClass().getSimpleName(), gapLeft, gapRight, scenario, scale), spansGap);
        }
        assertTrue(count >= 1);
    }

    private int getParentOffsetX(View child, View root) {
        int offset = 0;
        View current = child;
        while (current != root && current.getParent() instanceof View parent) {
            offset += current.getLeft();
            current = parent;
        }
        return offset;
    }

    private List<View> collectLeaves(View root) {
        List<View> leaves = new ArrayList<>();
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                leaves.addAll(collectLeaves(group.getChildAt(i)));
            }
        } else {
            leaves.add(root);
        }
        return leaves;
    }

    private WindowInsets buildInsets(int statusHeight, int navHeight, Rect cutoutBounds) {
        WindowInsets.Builder builder = new WindowInsets.Builder();

        builder.setInsetsIgnoringVisibility(WindowInsets.Type.statusBars(),
                android.graphics.Insets.of(0, statusHeight, 0, 0));
        builder.setInsetsIgnoringVisibility(WindowInsets.Type.navigationBars(),
                android.graphics.Insets.of(0, 0, 0, navHeight));
        builder.setVisible(WindowInsets.Type.statusBars(), false);

        if (cutoutBounds != null) {
            DisplayCutout cutout = new DisplayCutout(
                    android.graphics.Insets.of(0, cutoutBounds.bottom, 0, 0),
                    null, cutoutBounds, null, null);
            builder.setDisplayCutout(cutout);
            builder.setInsetsIgnoringVisibility(WindowInsets.Type.displayCutout(),
                    android.graphics.Insets.of(0, cutoutBounds.bottom, 0, 0));
        }

        return builder.build();
    }
}
