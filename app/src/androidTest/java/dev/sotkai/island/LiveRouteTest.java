package dev.sotkai.island;

import android.app.Notification;
import android.os.Bundle;
import android.os.Process;
import android.service.notification.StatusBarNotification;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LiveRouteTest {
    @SuppressWarnings("deprecation")
    private static StatusBarNotification message(int id, String title) {
        String pkg = "com.google.android.apps.maps";
        Notification n = new Notification();
        n.extras = new Bundle();
        n.extras.putCharSequence(Notification.EXTRA_TITLE, title);
        n.flags = Notification.FLAG_ONGOING_EVENT;
        n.visibility = Notification.VISIBILITY_PUBLIC;
        return new StatusBarNotification(pkg, pkg, id, null, 10000, 1, 0, n,
                Process.myUserHandle(), System.currentTimeMillis());
    }

    @Test public void onlyTheActiveManeuverCanExpireOrBeRemoved() {
        LiveRoute route = new LiveRoute();
        StatusBarNotification first = message(1, "Через 300 м поверните налево на улицу Мира");
        assertTrue(route.update(first));
        assertEquals(NavigationHint.Turn.LEFT, route.hint.turn);
        assertEquals("300\u00a0м", route.hint.distance);
        assertFalse(route.update(first));
        StatusBarNotification next = message(2, "Turn right in 150 m");
        assertTrue(route.update(next));
        assertFalse(route.remove(first.getKey()));
        assertEquals(NavigationHint.Turn.RIGHT, route.hint.turn);
        assertFalse(route.expire(route.expires - 1));
        assertTrue(route.expire(route.expires));
        assertNull(route.hint);
        assertNull(route.open);
        assertEquals(0L, route.expires);
        assertFalse(route.clear());
    }

    @Test public void staleManeuverIsClearedWhenNotificationBecomesSensitiveOrEnds() {
        LiveRoute route = new LiveRoute();
        StatusBarNotification active = message(1, "Поверните направо через 700 м");
        assertTrue(route.update(active));
        active.getNotification().visibility = Notification.VISIBILITY_SECRET;
        assertTrue(route.update(active));
        assertNull(route.hint);
        active.getNotification().visibility = Notification.VISIBILITY_PRIVATE;
        assertTrue(route.update(active));
        active.getNotification().flags |= Notification.FLAG_GROUP_SUMMARY;
        assertTrue(route.update(active));
        assertNull(route.hint);
        active.getNotification().flags = 0;
        assertFalse(route.update(active));
        assertNull(route.hint);
        active.getNotification().flags = Notification.FLAG_ONGOING_EVENT;
        assertTrue(route.update(active));
        assertTrue(route.update(message(1, "Вы прибыли")));
        assertNull(route.hint);
    }
}
