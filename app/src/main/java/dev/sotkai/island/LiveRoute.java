package dev.sotkai.island;

import android.app.Notification;
import android.app.PendingIntent;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;

/** One ephemeral maneuver. Do not retain the notification, address, or route history. */
final class LiveRoute {
    static final long TTL = 180_000L;
    NavigationHint hint;
    PendingIntent open;
    private String key;
    long expires;

    boolean update(StatusBarNotification sbn) {
        if (sbn == null || sbn.getKey() == null) return false;
        String current = sbn.getKey();
        Notification n = sbn.getNotification();
        if (current.length() > 500 || n == null || n.extras == null || !sbn.isOngoing()
                || n.visibility == Notification.VISIBILITY_SECRET
                || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return remove(current);
        NavigationHint next;
        try {
            next = NavigationHint.parse(sbn.getPackageName(),
                    android.os.Build.VERSION.SDK_INT >= 28 && Notification.CATEGORY_NAVIGATION.equals(n.category),
                    plain(n, Notification.EXTRA_TITLE), plain(n, Notification.EXTRA_TEXT));
        } catch (RuntimeException malformed) {
            return remove(current);
        }
        if (next == null) return remove(current);
        boolean changed = !current.equals(key) || hint == null
                || hint.turn != next.turn || !hint.distance.equals(next.distance);
        key = current;
        hint = next;
        // The sender can replace its intent without a visible change.
        open = n.contentIntent;
        expires = SystemClock.elapsedRealtime() + TTL;
        return changed;
    }

    private static String plain(Notification n, String field) {
        CharSequence value = n.extras.getCharSequence(field);
        return value == null ? "" : value.subSequence(0, Math.min(value.length(), 160)).toString();
    }

    boolean remove(String removed) { return key != null && key.equals(removed) && clear(); }
    boolean expire(long now) { return hint != null && now >= expires && clear(); }

    boolean clear() {
        boolean hadRoute = hint != null;
        key = null;
        hint = null;
        open = null;
        expires = 0;
        return hadRoute;
    }
}
