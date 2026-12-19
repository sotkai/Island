package dev.sotkai.island;

final class IslandGesture {
    public enum Action {
        NONE, TAP, HOLD, DRAG, LEFT, RIGHT, UP, DOWN
    }

    private final float density;
    private final int slop;
    private final long holdMillis;

    private float startX, startY;
    private long startTime;
    private boolean gestures;
    private boolean locked;
    private boolean active;
    private boolean moved;
    private boolean dragging;

    public IslandGesture(float density, int slop, long holdMillis) {
        this.density = density;
        this.slop = slop;
        this.holdMillis = holdMillis;
    }

    public void begin(float rawX, float rawY, long time, boolean gestures, boolean locked) {
        this.startX = rawX;
        this.startY = rawY;
        this.startTime = time;
        this.gestures = gestures;
        this.locked = locked;
        this.active = true;
        this.moved = false;
        this.dragging = false;
    }

    public Action move(float rawX, float rawY, long time) {
        if (!active) return Action.NONE;

        float dx = rawX - startX;
        float dy = rawY - startY;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);

        boolean beyondSlop = dist > slop;

        if (beyondSlop && !moved) {
            moved = true;
            // A slow swipe must not turn into a drag midway through its path.
            dragging = !locked && (!gestures || time - startTime >= holdMillis);
        }
        return dragging ? Action.DRAG : Action.NONE;
    }

    public Action end(float rawX, float rawY, long time) {
        if (!active) return Action.NONE;

        move(rawX, rawY, time);

        float dx = rawX - startX;
        float dy = rawY - startY;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        long elapsed = time - startTime;

        Action result = Action.NONE;

        if (dragging) {
            result = Action.DRAG;
        } else if (!moved && dist <= slop) {
            if (gestures && elapsed >= holdMillis) {
                result = Action.HOLD;
            } else {
                result = Action.TAP;
            }
        } else if (gestures && moved) {
            float absDx = Math.abs(dx);
            float absDy = Math.abs(dy);
            float minHorizontal = Math.max(slop * 1.5f, 20 * density);
            float minVertical = Math.max(slop * 1.5f, 14 * density);

            if (absDx >= minHorizontal && absDx >= 1.15f * absDy) {
                result = dx > 0 ? Action.RIGHT : Action.LEFT;
            } else if (absDy >= minVertical && absDy >= 1.15f * absDx) {
                result = dy > 0 ? Action.DOWN : Action.UP;
            }
        }

        active = false;
        moved = false;
        dragging = false;
        return result;
    }

    public void cancel() {
        active = false;
        moved = false;
        dragging = false;
    }

    boolean swiping() { return active && gestures && moved && !dragging; }

    public static float resistance(float delta, float limit) {
        if (limit <= 0) return 0;
        float absSum = Math.abs(delta) + limit;
        return limit * delta / absSum;
    }
}
