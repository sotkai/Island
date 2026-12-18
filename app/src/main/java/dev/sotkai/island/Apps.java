package dev.sotkai.island;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;

import java.time.LocalDate;
import java.time.ZoneId;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

final class Apps {
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    static final Handler MAIN = new Handler(Looper.getMainLooper());

    static final class Entry {
        final String pkg, name;
        final Drawable icon;
        final long millis;

        Entry(String pkg, String name, Drawable icon, long millis) {
            this.pkg = pkg;
            this.name = name;
            this.icon = icon;
            this.millis = millis;
        }
    }

    static final class Summary {
        final List<Entry> top = new ArrayList<>();
        String active;
        Entry foreground;
        long total;
    }

    static void launchers(Context c, Consumer<List<Entry>> deliver) {
        Context app = c.getApplicationContext();
        IO.execute(() -> {
            PackageManager pm = app.getPackageManager();
            Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            Set<String> included = new HashSet<>();
            List<Entry> entries = new ArrayList<>();
            for (ResolveInfo item : pm.queryIntentActivities(intent, 0)) {
                String pkg = item.activityInfo.packageName;
                if (pkg.equals(app.getPackageName()) || !included.add(pkg)) continue;
                try {
                    entries.add(new Entry(pkg, item.loadLabel(pm).toString(), item.loadIcon(pm), 0));
                } catch (RuntimeException ignored) { }
            }
            Collator collator = Collator.getInstance(new Locale("ru"));
            entries.sort((a, b) -> collator.compare(a.name, b.name));
            MAIN.post(() -> deliver.accept(entries));
        });
    }

    static Entry entry(Context c, String pkg, long duration) {
        PackageManager manager = c.getPackageManager();
        try {
            ApplicationInfo info = manager.getApplicationInfo(pkg, 0);
            return new Entry(pkg, info.loadLabel(manager).toString(), info.loadIcon(manager), duration);
        } catch (PackageManager.NameNotFoundException | RuntimeException missing) {
            return new Entry(pkg, pkg, null, duration);
        }
    }

    static void today(Context context, Consumer<Summary> deliver) {
        Context c = context.getApplicationContext();
        IO.execute(() -> {
            Summary result = new Summary();
            long start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
            long end = System.currentTimeMillis();
            Timeline timeline = read(c, start - 6 * 3600_000, start, end);
            result.active = timeline.current();
            Map<String, Long> usage = timeline.finish(end);
            if (result.active != null && !"com.android.systemui".equals(result.active)) {
                result.foreground = entry(c, result.active, usage.getOrDefault(result.active, 0L));
            }
            for (Map.Entry<String, Long> item : usage.entrySet()) {
                if ("com.android.systemui".equals(item.getKey())) continue;
                result.total += item.getValue();
            }
            usage.entrySet().stream().filter(e -> !e.getKey().equals("com.android.systemui"))
                    .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder())).limit(10)
                    .forEach(e -> result.top.add(entry(c, e.getKey(), e.getValue())));
            MAIN.post(() -> deliver.accept(result));
        });
    }

    static void hideForApp(Prefs p, Consumer<Boolean> deliver) {
        IO.execute(() -> {
            long time = System.currentTimeMillis();
            Timeline t = read(p.app, time - 3600000L, time, time);
            String pkg = t.current();
            boolean hide = pkg != null && p.list(Prefs.HIDE_APPS).contains(pkg);
            if (pkg != null && !hide && p.has(Prefs.HIDE_GAMES)) {
                try {
                    ApplicationInfo info = p.app.getPackageManager().getApplicationInfo(pkg, 0);
                    hide = info.category == ApplicationInfo.CATEGORY_GAME;
                } catch (PackageManager.NameNotFoundException | RuntimeException ignored) { }
            }
            boolean shouldHide = hide;
            MAIN.post(() -> deliver.accept(shouldHide));
        });
    }

    @SuppressWarnings("deprecation")
    private static Timeline read(Context c, long from, long start, long end) {
        Timeline result = new Timeline(start);
        try {
            UsageStatsManager stats = c.getSystemService(UsageStatsManager.class);
            UsageEvents events = stats.queryEvents(from, end);
            UsageEvents.Event event = new UsageEvents.Event();
            while (events != null && events.hasNextEvent()) {
                events.getNextEvent(event);
                switch (event.getEventType()) {
                    case UsageEvents.Event.MOVE_TO_FOREGROUND ->
                            result.enter(event.getPackageName(), event.getTimeStamp());
                    case UsageEvents.Event.MOVE_TO_BACKGROUND ->
                            result.leave(event.getPackageName(), event.getTimeStamp());
                    case UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.KEYGUARD_SHOWN,
                         UsageEvents.Event.DEVICE_SHUTDOWN, UsageEvents.Event.DEVICE_STARTUP ->
                            result.leave(null, event.getTimeStamp());
                    default -> { }
                }
            }
        } catch (SecurityException ignored) { }
        return result;
    }

    private Apps() {}
}
