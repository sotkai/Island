package dev.sotkai.island;

import android.graphics.Rect;
import android.graphics.RectF;

final class MorphFrame {
    final Rect window;
    final RectF from;
    final RectF to;

    private MorphFrame(Rect window, RectF from, RectF to) {
        this.window = window;
        this.from = from;
        this.to = to;
    }

    static MorphFrame between(Rect oldWindow, Rect newWindow, Rect oldChildScreen,
                             Rect newChildScreen, int screenWidth, int screenHeight) {
        if (oldWindow.width() <= 0 || oldWindow.height() <= 0 ||
            newWindow.width() <= 0 || newWindow.height() <= 0 ||
            oldChildScreen.width() <= 0 || oldChildScreen.height() <= 0 ||
            newChildScreen.width() <= 0 || newChildScreen.height() <= 0) {
            return null;
        }

        Rect display = new Rect(0, 0, screenWidth, screenHeight);
        if (!display.contains(oldWindow) || !display.contains(newWindow)
                || !oldWindow.contains(oldChildScreen) || !newWindow.contains(newChildScreen)) return null;

        Rect union = new Rect(
            Math.min(oldWindow.left, newWindow.left),
            Math.min(oldWindow.top, newWindow.top),
            Math.max(oldWindow.right, newWindow.right),
            Math.max(oldWindow.bottom, newWindow.bottom)
        );

        // Never stretch a touchable window across a big empty part of the display.
        long largest = Math.max((long) oldWindow.width() * oldWindow.height(),
                (long) newWindow.width() * newWindow.height());
        if ((long) union.width() * union.height() > largest * 3 / 2) return null;
        int hOvershoot = (int) (union.width() * 0.01f);
        int vOvershoot = (int) (union.height() * 0.025f);
        int leftMargin = Math.min(hOvershoot, union.left);
        int rightMargin = Math.min(hOvershoot, screenWidth - union.right);
        int topMargin = Math.min(vOvershoot, union.top);
        int bottomMargin = Math.min(vOvershoot, screenHeight - union.bottom);

        union.left -= leftMargin;
        union.right += rightMargin;
        union.top -= topMargin;
        union.bottom += bottomMargin;

        RectF from = new RectF(
            oldChildScreen.left - union.left,
            oldChildScreen.top - union.top,
            oldChildScreen.right - union.left,
            oldChildScreen.bottom - union.top
        );

        RectF to = new RectF(
            newChildScreen.left - union.left,
            newChildScreen.top - union.top,
            newChildScreen.right - union.left,
            newChildScreen.bottom - union.top
        );

        return new MorphFrame(union, from, to);
    }
}
