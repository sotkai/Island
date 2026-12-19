package dev.sotkai.island;

final class CoverPalette {
    private CoverPalette() {}

    static int choose(int[] pixels, int base, int fallback) {
        if (pixels == null || pixels.length == 0) return fallback;

        int[] candidates = new int[pixels.length];
        int count = 0;

        double baseLum = srgbLuminance(base);

        for (int pixel : pixels) {
            int alpha = (pixel >> 24) & 0xFF;
            if (alpha < 128) continue;

            int r = (pixel >> 16) & 0xFF;
            int g = (pixel >> 8) & 0xFF;
            int b = pixel & 0xFF;

            int min = Math.min(r, Math.min(g, b));
            int max = Math.max(r, Math.max(g, b));
            if (max < 30 || (max - min) < 30) continue;

            double lum = srgbLuminance(pixel);
            double contrast = (Math.max(baseLum, lum) + 0.05) / (Math.min(baseLum, lum) + 0.05);
            if (contrast < 3.2) continue;

            candidates[count++] = pixel | 0xFF000000;
        }

        if (count == 0) return fallback;

        int[] votes = new int[count];
        for (int i = 0; i < count; i++) {
            int sample = candidates[i];
            int sr = (sample >> 16) & 0xFF;
            int sg = (sample >> 8) & 0xFF;
            int sb = sample & 0xFF;

            for (int j = 0; j < count; j++) {
                int cluster = candidates[j];
                int cr = (cluster >> 16) & 0xFF;
                int cg = (cluster >> 8) & 0xFF;
                int cb = cluster & 0xFF;

                if (Math.abs(sr - cr) <= 32 && Math.abs(sg - cg) <= 32 && Math.abs(sb - cb) <= 32) {
                    votes[j]++;
                }
            }
        }

        int maxCount = 0;
        int bestColor = fallback;
        int bestSaturation = -1;

        for (int i = 0; i < count; i++) {
            int clusterCount = votes[i];
            int color = candidates[i];
            int r = (color >> 16) & 0xFF;
            int g = (color >> 8) & 0xFF;
            int b = color & 0xFF;
            int saturation = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));

            if (clusterCount > maxCount || (clusterCount == maxCount && saturation > bestSaturation)) {
                maxCount = clusterCount;
                bestColor = color;
                bestSaturation = saturation;
            }
        }

        return bestColor;
    }

    private static double srgbLuminance(int color) {
        double r = srgbToLinear(((color >> 16) & 0xFF) / 255.0);
        double g = srgbToLinear(((color >> 8) & 0xFF) / 255.0);
        double b = srgbToLinear((color & 0xFF) / 255.0);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double srgbToLinear(double c) {
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
