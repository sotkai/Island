package dev.sotkai.island;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;

public final class AlarmReceiver extends BroadcastReceiver {
    private static final String TIMER = "dev.sotkai.island.TIMER";
    private static final String NOTE = "dev.sotkai.island.NOTE";

    static boolean exact(Context c) {
        return Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }

    static void scheduleTimer(Context c, TimerState t, TimerState.Now now) {
        long trigger = t == null || !t.running ? 0 : now.elapsedRealtime + t.remaining(now);
        schedule(c, TIMER, 1, AlarmManager.ELAPSED_REALTIME_WAKEUP, trigger);
    }

    static void scheduleNote(Context c, Notes.Item note) {
        schedule(c, NOTE, note.id, AlarmManager.RTC_WAKEUP, note.reminder);
    }

    private static void schedule(Context c, String action, int id, int type, long time) {
        AlarmManager manager = c.getSystemService(AlarmManager.class);
        Intent intent = new Intent(c, AlarmReceiver.class).setAction(action);
        PendingIntent operation = PendingIntent.getBroadcast(c, id, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        if (time <= 0) {
            manager.cancel(operation);
            return;
        }
        if (exact(c)) {
            try {
                manager.setExactAndAllowWhileIdle(type, time, operation);
                return;
            } catch (SecurityException revokedDuringScheduling) {
                // Permission can change in Settings between the check and the binder call.
            }
        }
        manager.setAndAllowWhileIdle(type, time, operation);
    }

    @Override public void onReceive(Context context, Intent intent) {
        Prefs p = new Prefs(context);
        String action = intent.getAction();
        if (TIMER.equals(action)) {
            new Timers(p).finishIfDue();
        } else if (NOTE.equals(action)) {
            new Notes(p).reschedule(true);
        } else {
            new Timers(p).restore();
            new Notes(p).reschedule(true);
            boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(action);
            if (boot && !p.has(Prefs.BOOT)) p.set(Prefs.ON, false);
            if ((boot || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action))
                    && p.has(Prefs.ON) && Settings.canDrawOverlays(context)) {
                IslandService.enable(context);
            }
        }
    }
}
