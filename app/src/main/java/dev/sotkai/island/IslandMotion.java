package dev.sotkai.island;

final class IslandMotion {
    private IslandMotion() {}

    static float shape(int style, float t) {
        t = Math.max(0.0f, Math.min(1.0f, t));
        switch (style) {
            case 0: return smoothDecel(t);
            case 1: return spring(t, .788, 10.5);
            case 2: return spring(t, .702, 10.8);
            case 3: return t;
            default: return t;
        }
    }

    // At this point both surfaces are fully drawn.
    static final float OVERLAP = .20f;
    private static final float HANDOFF = .30f;

    private static float fade(float position, float start, float end) {
        float t = Math.max(0f, Math.min(1f, (position - start) / (end - start)));
        return t * t * (3f - 2f * t);
    }

    static float alphaOut(float t) {
        // One background must stay opaque where two translucent surfaces overlap.
        return 1f - fade(t, OVERLAP, HANDOFF);
    }

    static float panelAlpha(float size) {
        return fade(size, 0f, OVERLAP);
    }

    static float controlsAlpha(float size) {
        // A finger may rest at any point of the transition. Avoid a dead interval
        // between the outgoing labels and the incoming controls.
        return fade(size, HANDOFF, .70f);
    }

    static float mix(float start, float end, float fraction) {
        return start + (end - start) * fraction;
    }

    /** Retarget from the current visible contour, never from elapsed spring time. */
    static float settle(int style, boolean opening, float from, float t) {
        return opening ? mix(from, 1f, shape(style, t)) : from * closingSize(style, t);
    }

    static int settleMillis(boolean opening, int duration, float from) {
        float remaining = Math.min(1f, Math.abs((opening ? 1f : 0f) - from));
        if (duration <= 0 || remaining < .001f) return 0;
        int full = opening ? duration : Math.max(110, duration * 4 / 5);
        return Math.max(60, Math.round(full * (float) Math.sqrt(remaining)));
    }

    /** Closing should reach the compact shape only when the large touch target goes away. */
    static float closingSize(int style, float fraction) {
        float t = Math.max(0f, Math.min(1f, fraction));
        float remaining = 1f - t;
        // A spring can cross zero before the halfway point. Use its initial
        // acceleration with a monotonic finish so no invisible panel lingers.
        float response = style == 2 ? 1.85f : style == 1 ? 1.45f : .45f;
        return remaining * remaining * (1f + response * t);
    }

    private static float smoothDecel(float t) {
        // Respond immediately instead of spending the first frames almost stationary.
        float left = 1f - t;
        return 1f - left * left * left;
    }

    private static float spring(float t, double damping, double omega) {
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        double rate = damping * omega;
        double wd = omega * Math.sqrt(1 - damping * damping);
        return (float) (1 - Math.exp(-rate * t) * (Math.cos(wd * t)
                + (rate / wd) * Math.sin(wd * t)));
    }
}
