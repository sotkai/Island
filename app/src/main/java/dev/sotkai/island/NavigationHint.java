package dev.sotkai.island;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only retain a short distance and maneuver, never the street or route text. */
final class NavigationHint {
    public enum Turn {
        LEFT,
        RIGHT,
        STRAIGHT,
        UTURN,
        ROUNDABOUT,
        KEEP_LEFT,
        KEEP_RIGHT,
        UNKNOWN
    }

    public final String distance;
    public final Turn turn;

    private NavigationHint(String distance, Turn turn) {
        this.distance = distance;
        this.turn = turn;
    }

    public static NavigationHint parse(String pkg, boolean navCategory, String title, String text) {
        if (pkg == null) return null;

        String pkgLower = pkg.toLowerCase(Locale.ROOT);
        boolean knownNav = pkgLower.equals("com.google.android.apps.maps")
                || pkgLower.equals("com.waze")
                || pkgLower.equals("dgis.maps.android") || pkgLower.equals("ru.dublgis.dgismobile")
                || pkgLower.equals("ru.yandex.yandexmaps")
                || pkgLower.equals("ru.yandex.yandexnavi");

        if (!knownNav && !navCategory) return null;

        String combined = join(limit(title), limit(text)).toLowerCase(Locale.ROOT);
        if (combined.isEmpty()) return null;

        String dist = extractDistance(combined);
        if (dist == null) return null;

        Turn turn = extractTurn(combined);
        if (turn == Turn.UNKNOWN && !navCategory) return null;

        return new NavigationHint(dist, turn);
    }

    private static String join(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part != null && !part.isEmpty()) {
                if (sb.length() > 0) sb.append(" ");
                sb.append(part);
            }
        }
        return sb.toString();
    }

    private static String limit(String s) {
        return s == null ? "" : s.substring(0, Math.min(s.length(), 160));
    }

    private static final Pattern RANGE = Pattern.compile(
            "(?<![\\p{L}\\d.,])([0-9]{1,4}(?:[.,][0-9]{1,2})?)[\\s\\u00a0\\u202f]*"
                    + "(км|km|м|m)(?![\\p{L}\\d]|\\s*/)");

    private static String extractDistance(String text) {
        if (text.contains("stop navigation") || text.contains("end navigation")
                || text.contains("завершить маршрут") || text.contains("остановить навигацию")) return null;
        Matcher match = RANGE.matcher(text);
        if (!match.find()) return null;
        String digits = match.group(1);
        double value = Double.parseDouble(digits.replace(',', '.'));
        if (value <= 0) return null;
        if (match.group(2).length() == 2) {
            return value > 999 ? null : digits.replace('.', ',') + "\u00a0км";
        }
        return Math.round(value) < 1 ? null : Math.round(value) + "\u00a0м";
    }

    private static Turn extractTurn(String text) {
        if (text == null) return Turn.UNKNOWN;

        String lower = text.toLowerCase(Locale.ROOT);

        if (lower.contains("разворот") || lower.contains("u-turn")) {
            return Turn.UTURN;
        }
        if (lower.contains("по кольцу") || lower.contains("на кольц") || lower.contains("круговое движение") || lower.contains("roundabout")) {
            return Turn.ROUNDABOUT;
        }
        if (lower.contains("держитесь левее") || lower.contains("keep left")) {
            return Turn.KEEP_LEFT;
        }
        if (lower.contains("держитесь правее") || lower.contains("keep right")) {
            return Turn.KEEP_RIGHT;
        }
        if (lower.contains("налево") || lower.contains("turn left") || lower.contains("take a left")) {
            return Turn.LEFT;
        }
        if (lower.contains("направо") || lower.contains("turn right") || lower.contains("take a right")) {
            return Turn.RIGHT;
        }
        if (lower.contains("прямо") || lower.contains("straight")) {
            return Turn.STRAIGHT;
        }

        return Turn.UNKNOWN;
    }
}
