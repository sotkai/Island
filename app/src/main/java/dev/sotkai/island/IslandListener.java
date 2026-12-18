package dev.sotkai.island;

import android.app.Notification;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

import java.util.Locale;

public final class IslandListener extends NotificationListenerService {
    private long lastTime;
    private String lastKey;

    @Override public void onListenerConnected() {
        Signals signals = Signals.get(this);
        if (signals.isObserved()) signals.player.connect(signals.prefs.has(Prefs.MUSIC));
        signals.changed();
    }

    @Override public void onListenerDisconnected() {
        Signals signals = Signals.get(this);
        signals.reply = null;
        signals.player.disconnect();
        signals.changed();
    }

    @Override public void onNotificationPosted(StatusBarNotification sbn, RankingMap rankingMap) {
        if (sbn == null || getPackageName().equals(sbn.getPackageName())) return;
        Signals s = Signals.get(this);
        Prefs p = s.prefs;
        // A messaging app can reuse a key with an updated action. Never keep the old reply.
        if (s.reply != null && s.reply.key.equals(sbn.getKey())) s.removed(sbn.getKey());
        if (!p.has(Prefs.ON) || !s.isObserved() || !s.unlocked()
                || s.activityVisible || s.capturing || s.editing || s.replying) return;
        Notification n = sbn.getNotification();
        if (n == null || n.extras == null || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        if (p.list(Prefs.MUTED).contains(sbn.getPackageName())) return;
        try {
            if (p.has(Prefs.DOWNLOADS) && progress(s, sbn, n)) return;
            if (!p.has(Prefs.MESSAGES) || n.visibility == Notification.VISIBILITY_SECRET
                    || Access.quiet(this)) return;
            boolean call = Notification.CATEGORY_CALL.equals(n.category);
            String pkg = sbn.getPackageName().toLowerCase(Locale.ROOT);
            boolean conversation = Notification.CATEGORY_MESSAGE.equals(n.category)
                    || n.extras.containsKey(Notification.EXTRA_MESSAGES)
                    || pkg.startsWith("org.telegram.") || pkg.equals("com.discord");
            if (!call && (!conversation || sbn.isOngoing())) return;
            Ranking r = new Ranking();
            if (rankingMap != null && rankingMap.getRanking(sbn.getKey(), r)
                    && ((android.os.Build.VERSION.SDK_INT >= 28 && r.isSuspended()) || r.getImportance() < android.app.NotificationManager.IMPORTANCE_DEFAULT)) {
                return;
            }
            long now = SystemClock.elapsedRealtime();
            if (sbn.getKey().equals(lastKey) && now - lastTime < 1200) return;
            lastKey = sbn.getKey();
            lastTime = now;
            String source = Access.label(this, sbn.getPackageName());
            boolean show = p.has(Prefs.PREVIEWS);
            String title = show ? plain(n.extras, Notification.EXTRA_TITLE, source) : source;
            String label = call ? "Входящий звонок" : "Новое сообщение";
            String body = show ? plain(n.extras, Notification.EXTRA_TEXT, label) : label;
            Drawable photo = null;
            if (show && android.os.Build.VERSION.SDK_INT >= 28) {
                Icon icon = n.getLargeIcon();
                if (icon != null && (icon.getType() == Icon.TYPE_BITMAP ||
                        icon.getType() == Icon.TYPE_ADAPTIVE_BITMAP)) photo = icon.loadDrawable(this);
            }
            if (photo == null) {
                try { photo = getPackageManager().getApplicationIcon(sbn.getPackageName()); }
                catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }
            }
            QuickReply reply = show && !call ? QuickReply.find(sbn.getKey(), sbn.getPackageName(), n) : null;
            if (reply != null) reply.recipient = title;
            s.send(new Signals.Alert(call ? R.drawable.ic_phone_call : R.drawable.ic_message_circle,
                    title, body, photo, n.contentIntent, sbn.getKey(), reply));
        } catch (RuntimeException ignored) {
            // An incompatible notification payload must not take down the overlay.
        }
    }

    private static String plain(Bundle data, String key, String fallback) {
        CharSequence value = data.getCharSequence(key);
        if (TextUtils.isEmpty(value)) return fallback;
        return value.subSequence(0, Math.min(value.length(), 240)).toString()
                .replace('\n', ' ').replace('\r', ' ');
    }

    private boolean progress(Signals s, StatusBarNotification sbn, Notification notification) {
        int max = notification.extras.getInt(Notification.EXTRA_PROGRESS_MAX);
        if (max <= 0 || notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return false;
        int value = notification.extras.getInt(Notification.EXTRA_PROGRESS);
        int percent = Look.clamp((int) (value * 100L / max), 0, 100);
        if (percent == s.download && sbn.getKey().equals(s.downloadKey)) return true;
        s.download = percent;
        s.downloadKey = sbn.getKey();
        if (percent >= 100) {
            s.send(new Signals.Alert(R.drawable.ic_download, "Загрузка завершена",
                    Access.label(this, sbn.getPackageName()), null, notification.contentIntent, null));
            s.download = -1;
            s.downloadKey = null;
        }
        s.changed();
        return true;
    }

    @Override public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null) return;
        Signals s = Signals.get(this);
        if (sbn.getKey().equals(s.downloadKey)) {
            s.download = -1;
            s.downloadKey = null;
            s.changed();
        }
        s.removed(sbn.getKey());
    }
}
