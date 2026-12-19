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

    static float mix(float start, float end, float fraction) {
        return start + (end - start) * fraction;
    }

    private static float smoothDecel(float t) {
        return t < 0.5f ? 4.0f * t * t * t : 1.0f - (float) Math.pow(-2.0f * t + 2.0f, 3.0f) / 2.0f;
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
