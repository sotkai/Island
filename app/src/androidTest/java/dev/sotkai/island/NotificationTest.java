package dev.sotkai.island;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Synthetic local notifications only. No notifications are posted and no capabilities are sent. */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 31)
public class NotificationTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final String pkg = context.getPackageName();
    private static final String TEST_KEY = "notification.test";
    private static final int REPLY = Notification.Action.SEMANTIC_ACTION_REPLY;

    private Notification.Action action(boolean mutable, boolean activity, boolean text, int semantic) {
        Intent intent = new Intent("dev.sotkai.island.test.REPLY_ACTION").setPackage(pkg);
        int flags = mutable ? PendingIntent.FLAG_MUTABLE : PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = activity ? PendingIntent.getActivity(context, 202, intent, flags)
                : PendingIntent.getBroadcast(context, mutable ? 201 : 200, intent, flags);
        RemoteInput input = new RemoteInput.Builder("key_text_reply").setAllowFreeFormInput(text)
                .setAllowDataType("image/png", !text).build();
        return new Notification.Action.Builder((Icon) null, "Ответить", pi)
                .setSemanticAction(semantic).addRemoteInput(input).build();
    }

    private Notification note(Notification.Action... actions) {
        return new Notification.Builder(context, "test_channel")
                .setSmallIcon(R.drawable.ic_island)
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setActions(actions).build();
    }

    private QuickReply parse(Notification.Action... actions) {
        return QuickReply.find(TEST_KEY, pkg, note(actions));
    }

    @Test public void validFreeFormInput() {
        QuickReply result = parse(action(true, false, true, REPLY));
        assertNotNull(result);
        assertEquals(pkg, result.pkg);
        assertEquals(TEST_KEY, result.key);
        assertNotNull(parse(action(true, false, true, Notification.Action.SEMANTIC_ACTION_NONE)));
    }

    @Test public void rejectsAmbiguityAndMissingAction() {
        assertNull(parse());
        assertNull(parse(action(true, false, true, REPLY), action(true, false, true, REPLY)));
    }

    @Test public void rejectsImmutableActivityDataOnlyOrWrongSemantics() {
        assertNull(parse(action(false, false, true, REPLY)));
        assertNull(parse(action(true, true, true, REPLY)));
        assertNull(parse(action(true, false, false, REPLY)));
        assertNull(parse(action(true, false, true, Notification.Action.SEMANTIC_ACTION_MARK_AS_READ)));
    }

    @Test public void rejectsMismatchedCreatorAndSecretNotifications() {
        Notification note = note(action(true, false, true, REPLY));
        assertNull(QuickReply.find(TEST_KEY, "other.package", note));
        note.visibility = Notification.VISIBILITY_SECRET;
        assertNull(QuickReply.find(TEST_KEY, pkg, note));
    }
}
