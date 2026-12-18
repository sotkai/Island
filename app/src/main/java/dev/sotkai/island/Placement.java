package dev.sotkai.island;

/** Coordinates use the safe display rectangle. Persist relative positions, never raw pixels. */
final class Placement {
    final int left, top, right, bottom;

    Placement(int left, int top, int right, int bottom) {
        this.left = left;
        this.top = top;
        this.right = Math.max(left + 1, right);
        this.bottom = Math.max(top + 1, bottom);
    }

    int width() { return right - left; }
    int height() { return bottom - top; }

    int x(int fraction, int width) {
        return left + offset(fraction, width() - width);
    }

    int y(int fraction, int height) {
        return top + offset(fraction, height() - height);
    }

    int saveX(int x, int width) { return fraction(x - left, width() - width); }

    int saveY(int y, int height) { return fraction(y - top, height() - height); }

    private static int offset(int fraction, int available) {
        if (available <= 0) return 0;
        return Math.round(available * (Math.max(0, Math.min(1000, fraction)) / 1000f));
    }

    private static int fraction(int offset, int available) {
        if (available <= 0) return 500;
        return Math.round(Math.min(1, Math.max(0, (float) offset / available)) * 1000);
    }
}
