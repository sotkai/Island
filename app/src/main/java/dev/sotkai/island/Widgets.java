package dev.sotkai.island;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class Widgets {
    static final int TIME = 0, APP = 1, PLAYER = 2, QUICK = 3;
    static final int[] IDS = {TIME, APP, PLAYER, QUICK};
    static final String[] LABELS = {
        "Часы и погода",
        "Текущее приложение",
        "Плеер",
        "Быстрые действия"
    };

    static List<Integer> order(Prefs p) {
        return parse(p.value(Prefs.HOME_WIDGETS));
    }

    static List<Integer> parse(String stored) {
        List<Integer> result = new ArrayList<>();
        for (String part : stored.split(",")) {
            try {
                int id = Integer.parseInt(part.trim());
                if (id >= 0 && id < IDS.length && !result.contains(id)) result.add(id);
            } catch (NumberFormatException ignored) {}
        }
        for (int id : IDS) if (!result.contains(id)) result.add(id);
        return result;
    }

    static Set<Integer> visible(Prefs p) {
        Set<String> stored = p.list(Prefs.HOME_VISIBLE);
        if (stored.isEmpty()) return new HashSet<>(Arrays.asList(TIME, PLAYER, QUICK));
        Set<Integer> result = new HashSet<>();
        for (String s : stored) {
            try {
                int id = Integer.parseInt(s);
                if (id >= 0 && id < IDS.length) result.add(id);
            } catch (NumberFormatException ignored) {}
        }
        if (result.isEmpty()) result.add(TIME);
        return result;
    }

    static void save(Prefs p, List<Integer> order, Set<Integer> visible) {
        if (visible.isEmpty()) return;
        Set<String> ids = new HashSet<>();
        for (int i : visible) ids.add(String.valueOf(i));
        List<String> parts = new ArrayList<>();
        for (int id : order) parts.add(String.valueOf(id));
        p.data.edit().putStringSet(Prefs.HOME_VISIBLE, ids)
                .putString(Prefs.HOME_WIDGETS, String.join(",", parts)).apply();
    }

    private Widgets() {}
}
