package dev.sotkai.island;

import android.app.NotificationManager;
import android.content.Context;
import android.os.SystemClock;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static org.junit.Assume.*;

/** Opt-in only on a clean test device. Never toggle an existing user's rule. */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 35)
public class FocusTest {
    @Test public void togglesOnlyIslandRule() {
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Prefs p = new Prefs(c);
        NotificationManager nm = Access.manager(c);
        assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("exerciseFocus")));
        assumeTrue(Access.allowed(c, Access.DND) && !Access.quiet(c) && p.value("focusRuleId").isEmpty());
        try {
            Access.toggleQuiet(c);
            String id = p.value("focusRuleId");
            assertFalse("Rule was not registered", id.isEmpty());
            assertNotNull(nm.getAutomaticZenRule(id));
            await(c, true);
            Access.toggleQuiet(c);
            await(c, false);
            assertEquals(id, p.value("focusRuleId"));
        } finally {
            String id = p.value("focusRuleId");
            if (!id.isEmpty()) nm.removeAutomaticZenRule(id);
            p.data.edit().remove("focusRuleId").apply();
        }
    }

    private void await(Context c, boolean state) {
        long end = SystemClock.elapsedRealtime() + 7_000;
        do {
            if (Access.focus(c) == state && Access.quiet(c) == state) return;
            SystemClock.sleep(100);
        } while (SystemClock.elapsedRealtime() < end);
        assertEquals(state, Access.focus(c));
        assertEquals(state, Access.quiet(c));
    }
}
