package dev.sotkai.island;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;

final class Alerts {
    static final int FOREGROUND_ID = 9;
    private static final String SERVICE = "island", ALARM = "reminders", QUIET = "silent";

    static boolean permitted(Context c) {
        return (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED)
                && c.getSystemService(NotificationManager.class).areNotificationsEnabled();
    }

    private static PendingIntent open(Context c, int tab) {
        return PendingIntent.getActivity(c, tab + 1, MainActivity.intent(c, tab),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static Notification ongoing(Context c) {
        NotificationManager manager = c.getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(SERVICE, "Плавающий остров",
                NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        channel.setSound(null, null);
        manager.createNotificationChannel(channel);
        Intent stop = new Intent(c, IslandService.class).setAction(IslandService.STOP);
        PendingIntent end = PendingIntent.getService(c, 2, stop,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(c, SERVICE)
                .setSmallIcon(R.drawable.ic_island)
                .setContentTitle("Остров включён")
                .setContentText("Нажмите, чтобы настроить Island")
                .setOngoing(true)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setContentIntent(open(c, -1))
                .addAction(new Notification.Action.Builder(
                        android.graphics.drawable.Icon.createWithResource(c, R.drawable.ic_power),
                        "Выключить", end).build())
                .build();
    }

    static void remind(Prefs prefs, int id, String title, String body, int tab) {
        Context c = prefs.app;
        PendingIntent action = open(c, tab);
        Signals.Alert alert = new Signals.Alert(tab == Panel.TIMER ? R.drawable.ic_timer :
                R.drawable.ic_notebook_pen, title, body, null, action, null);
        Signals.get(c).send(alert);
        if (!permitted(c)) {
            if (prefs.has(Prefs.SOUND)) {
                android.media.Ringtone tone = RingtoneManager.getRingtone(c,
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
                if (tone != null) {
                    try { tone.play(); } catch (RuntimeException ignored) { }
                }
            }
            return;
        }
        boolean sound = prefs.has(Prefs.SOUND);
        String key = sound ? ALARM : QUIET;
        NotificationChannel channel = new NotificationChannel(key,
                sound ? "Таймер и напоминания" : "Напоминания без звука",
                sound ? NotificationManager.IMPORTANCE_HIGH : NotificationManager.IMPORTANCE_LOW);
        if (sound) {
            channel.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
        } else channel.setSound(null, null);
        NotificationManager manager = c.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(channel);
        Notification n = new Notification.Builder(c, key)
                .setSmallIcon(R.drawable.ic_island).setContentTitle(title).setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(action).setAutoCancel(true).build();
        try {
            manager.notify(id, n);
        } catch (SecurityException ignored) { }
    }

    static void dismiss(Context c, int id) {
        c.getSystemService(NotificationManager.class).cancel(id);
    }
}
