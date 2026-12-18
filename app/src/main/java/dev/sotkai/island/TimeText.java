package dev.sotkai.island;

import java.util.Locale;

final class TimeText {
    private TimeText() {}

    static String display(long millis, boolean roundUp) {
        long seconds = Math.max(0, millis) / 1000;
        if (roundUp && millis % 1000 > 0) seconds++;
        if (seconds >= 3600) {
            return String.format(Locale.ROOT, "%d:%02d:%02d",
                    seconds / 3600, seconds / 60 % 60, seconds % 60);
        }
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    static String duration(long millis) {
        if (millis < 60000) return millis > 0 ? "< 1 мин" : "0 мин";
        long minutes = millis / 60000;
        return minutes < 60 ? minutes + " мин" :
                minutes / 60 + " ч" + (minutes % 60 == 0 ? "" : " " + minutes % 60 + " мин");
    }
}
