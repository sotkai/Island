package dev.sotkai.island;

import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class DashboardNavigationTest {
    private static View find(View view, String label) {
        if (view instanceof TextView text && label.contentEquals(text.getText())) return text;
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            View result = find(group.getChildAt(i), label);
            if (result != null) return result;
        }
        return null;
    }

    private static void press(View target, int event, long down) {
        MotionEvent e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), event,
                target.getWidth() / 2f, target.getHeight() / 2f, 0);
        try { assertTrue(target.dispatchTouchEvent(e)); } finally { e.recycle(); }
    }

    @Test public void navigationPressSurvivesARebuildBetweenDownAndUp() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            AtomicReference<View> original = new AtomicReference<>();
            scenario.onActivity(a -> {
                View root = a.findViewById(android.R.id.content);
                View label = find(root, "Настройки");
                assertNotNull(label);
                View button = (View) label.getParent();
                assertTrue(button.isClickable());
                assertFalse(button.isSelected());
                original.set(button);
                long start = SystemClock.uptimeMillis();
                press(button, MotionEvent.ACTION_DOWN, start);
                a.rebuild();
                assertSame(button, find(root, "Настройки").getParent());
                assertTrue(button.isAttachedToWindow());
                press(button, MotionEvent.ACTION_UP, start);
            });
            scenario.onActivity(a -> {
                assertTrue(original.get().isSelected());
                assertNotNull(find(a.findViewById(android.R.id.content), "Примерить остров"));
                a.select(MainActivity.HOME);
                assertFalse(original.get().isSelected());
                assertTrue(original.get().isAttachedToWindow());
            });
        }
    }
}
