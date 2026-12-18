package dev.sotkai.island;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;

public class WidgetsTest {
    @Test public void restoresOrderAcrossUpdates() {
        assertEquals(Arrays.asList(3, 2, 0, 1), Widgets.parse("3,2,0"));
        assertEquals(Arrays.asList(2, 1, 3, 0), Widgets.parse("2,1,3,0"));
    }

    @Test public void keepsEachSupportedWidgetExactlyOnce() {
        assertEquals(Arrays.asList(0, 1, 2, 3), Widgets.parse(""));
        assertEquals(Arrays.asList(1, 0, 2, 3), Widgets.parse("foo, 1,1, -1, 9,0,2,,2"));
    }
}
