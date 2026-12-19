package dev.sotkai.island;

import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

public class LiveActivitiesTest {
    private LiveActivities live;

    @Before
    public void setup() {
        live = new LiveActivities();
    }

    @Test
    public void clockAlwaysAvailable() {
        assertEquals(LiveActivities.CLOCK, live.current());
        assertEquals(1, live.count());
    }

    @Test
    public void priorityOrderWithoutUserSelection() {
        live.update(false, false, true, false);
        assertEquals(LiveActivities.ROUTE, live.current());
        live.update(true, false, false, false);
        assertEquals(LiveActivities.TIMER, live.current());
        live.update(false, true, false, false);
        assertEquals(LiveActivities.MUSIC, live.current());
        live.update(false, false, false, true);
        assertEquals(LiveActivities.DOWNLOAD, live.current());
    }

    @Test
    public void routePromotionOnNewActivation() {
        live.update(true, true, false, false);
        assertEquals(LiveActivities.TIMER, live.current());
        live.update(true, true, true, false);
        assertEquals(LiveActivities.ROUTE, live.current());
    }

    @Test
    public void repeatedUpdateDoesNotChangeSelection() {
        live.update(true, true, false, false);
        int first = live.current();
        live.update(true, true, false, false);
        assertEquals(first, live.current());
    }

    @Test
    public void userSelectionPreserved() {
        live.update(true, true, false, false);
        live.cycle(1);
        int selected = live.current();
        live.update(true, true, false, false);
        assertEquals(selected, live.current());
    }

    @Test
    public void userSelectionOverriddenWhenInactive() {
        live.update(true, false, false, false);
        assertEquals(LiveActivities.TIMER, live.current());
        live.update(false, true, false, false);
        assertEquals(LiveActivities.MUSIC, live.current());
    }

    @Test
    public void cycleForward() {
        live.update(true, true, true, false);
        assertEquals(LiveActivities.ROUTE, live.current());
        live.cycle(1);
        assertEquals(LiveActivities.TIMER, live.current());
        live.cycle(1);
        assertEquals(LiveActivities.MUSIC, live.current());
        live.cycle(1);
        assertEquals(LiveActivities.CLOCK, live.current());
        live.cycle(1);
        assertEquals(LiveActivities.ROUTE, live.current());
    }

    @Test
    public void cycleReverse() {
        live.update(true, true, false, false);
        live.cycle(-1);
        assertEquals(LiveActivities.CLOCK, live.current());
        live.cycle(-1);
        assertEquals(LiveActivities.MUSIC, live.current());
        live.cycle(-1);
        assertEquals(LiveActivities.TIMER, live.current());
    }

    @Test
    public void countIncludesClock() {
        live.update(true, false, true, false);
        assertEquals(3, live.count());
    }

    @Test
    public void resetClearsState() {
        live.update(true, true, true, true);
        live.cycle(1);
        live.reset();
        assertEquals(LiveActivities.CLOCK, live.current());
        assertEquals(1, live.count());
    }

    @Test
    public void routePromotionOnlyOnNewActivation() {
        live.update(true, false, true, false);
        assertEquals(LiveActivities.ROUTE, live.current());
        live.cycle(1);
        assertEquals(LiveActivities.TIMER, live.current());
        live.update(true, false, true, false);
        assertEquals(LiveActivities.TIMER, live.current());
    }
}
