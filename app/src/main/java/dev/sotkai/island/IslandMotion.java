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

    static float alphaIn(float t) {
        t = Math.max(0.0f, Math.min(1.0f, t));
        if (t < 0.2f) return 0.0f;
        if (t > 0.8f) return 1.0f;
        return (t - 0.2f) / 0.6f;
    }

    static float alphaOut(float t) {
        t = Math.max(0.0f, Math.min(1.0f, t));
        if (t > 0.4f) return 0.0f;
        return 1.0f - t / 0.4f;
    }

    static float panelAlpha(float size) {
        return Math.min(1f, Math.max(0f, size * 3.5f));
    }

    static float controlsAlpha(float size) {
        return alphaIn((size - .44f) * 1.5f);
    }

    static float mix(float start, float end, float fraction) {
        return start + (end - start) * fraction;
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
