package dev.sotkai.island;

import android.app.Instrumentation;
import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

@RunWith(AndroidJUnit4.class)
public class PanelUpdateTest {
    private static final class Host implements Panel.Host {
        int refreshes;
        @Override public void refresh() { refreshes++; }
        @Override public void collapse() {}
        @Override public void resize() {}
        @Override public void action(int type, int value) {}
    }

    private void main(java.util.function.Consumer<Signals> test) throws Exception {
        Instrumentation runner = InstrumentationRegistry.getInstrumentation();
        Context context = runner.getTargetContext().getApplicationContext();
        FutureTask<Void> task = new FutureTask<>(() -> test.accept(new Signals(context)), null);
        runner.runOnMainSync(task);
        task.get(10, TimeUnit.SECONDS);
    }

    @Test public void progressVolumeAndClockKeepTheSameHomeViews() throws Exception {
        main(s -> {
            Ui ui = new Ui(s.c);
            Look look = new Look(s.prefs);
            Panel.State home = new Panel.State(Panel.HOME);
            Panel panel = new Panel(ui, look, home, s, new Host());
            assertTrue(panel.matches(home));
            home.volumeVisible = true;
            home.scroll = 20;
            s.player.volumeRevision++;
            panel.tick();
            assertTrue(panel.matches(home));
            s.player.revision++;
            assertTrue(panel.matches(home));
            s.controlsChanged();
            assertFalse(panel.matches(home));
            assertFalse(panel.matches(new Panel.State(Panel.HOME)));
        });
    }

    @Test public void calculatorIsIndependentOfBatteryAndTrackChanges() throws Exception {
        main(s -> {
            Host host = new Host();
            Panel.State calc = new Panel.State(Panel.CALC);
            calc.expression = "12+3";
            Panel panel = new Panel(new Ui(s.c), new Look(s.prefs), calc, s, host);
            s.charge = 17;
            s.player.revision++;
            s.controlsChanged();
            assertTrue(panel.matches(calc));
            panel.page(Panel.CALC);
            assertEquals(0, host.refreshes);
            assertEquals("12+3", calc.expression);
            panel.page(Panel.TIMER);
            assertEquals(1, host.refreshes);
            assertFalse(panel.matches(calc));
        });
    }

    @Test public void timerCanSwitchToStopwatchWithoutChangingTabs() throws Exception {
        main(s -> {
            Host host = new Host();
            Panel.State state = new Panel.State(Panel.TIMER);
            Panel panel = new Panel(new Ui(s.c), new Look(s.prefs), state, s, host);
            panel.page(Panel.TIMER);
            assertEquals(0, host.refreshes);
            state.stopwatch = true;
            panel.page(Panel.TIMER);
            assertEquals(1, host.refreshes);
            assertFalse(panel.matches(state));
        });
    }

    @Test public void compactClockSurvivesPlayerUpdatesAndRebuildsForRelevantChanges() throws Exception {
        main(s -> {
            Ui ui = new Ui(s.c);
            Compact view = new Compact(ui, s, new Look(s.prefs), Compact.LIVE, null,
                    ui.dp(384), null, Compact.CLOCK);
            s.player.revision++;
            s.player.volumeRevision++;
            assertTrue(view.matches(Compact.CLOCK, null));
            assertFalse(view.matches(Compact.MUSIC, null));
            s.charge = 19;
            assertFalse(view.matches(Compact.CLOCK, null));
        });
    }
}
