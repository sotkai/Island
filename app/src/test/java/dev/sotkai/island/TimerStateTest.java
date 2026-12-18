package dev.sotkai.island;

import org.junit.Test;

import static org.junit.Assert.*;

public class TimerStateTest {
    private final TimerState.Now start = new TimerState.Now(1000, 80000, 2);

    @Test public void wallClockChangeOnSameBootIsIgnored() {
        TimerState t = TimerState.start(60_000, start);
        assertEquals(52_000, t.remaining(new TimerState.Now(9000, 2, 2)));
        assertTrue(t.expired(new TimerState.Now(61_000, 600, 2)));
    }

    @Test public void pausesDoNotDriftOrCountWhileIdle() {
        TimerState t = TimerState.start(0, start);
        TimerState paused = t.pause(new TimerState.Now(2334, 81334, 2));
        TimerState.Now later = new TimerState.Now(90_000, 169_000, 2);
        assertEquals(1334, paused.activeMillis(later));
        assertSame(paused, paused.pause(later));
        assertEquals(1367, paused.resume(later).activeMillis(new TimerState.Now(90_033, 169_033, 2)));
        assertFalse(t.expired(later));
    }

    @Test public void rebootUsesWallTimeOnlyUntilReanchored() {
        TimerState t = TimerState.start(60_000, start);
        TimerState.Now reboot = new TimerState.Now(6550, 90_000, 3);
        assertEquals(50_000, t.remaining(reboot));
        assertEquals(60_000, t.remaining(new TimerState.Now(40, 12, 3)));
        assertEquals(0, t.remaining(new TimerState.Now(200, 180_000, 3)));
        TimerState reanchored = t.pause(reboot).resume(reboot);
        assertEquals(49_999, reanchored.remaining(new TimerState.Now(6551, 100, 3)));
    }

    @Test public void saturationAndCompletion() {
        TimerState huge = new TimerState(0, Long.MAX_VALUE - 42, true, 10, 0, 2);
        assertEquals(Long.MAX_VALUE, huge.activeMillis(start));
        TimerState expired = TimerState.start(1, start).pause(new TimerState.Now(1001, 80001, 2));
        assertSame(expired, expired.resume(start));
        assertEquals(0, expired.remaining(start));
    }

    @Test public void countdownRoundsUpAndStopwatchRoundsDown() {
        assertEquals("00:00", TimeText.display(0, true));
        assertEquals("00:01", TimeText.display(30, true));
        assertEquals("00:00", TimeText.display(30, false));
        assertEquals("1:00:00", TimeText.display(3_599_999, true));
        assertEquals("1:01:01", TimeText.display(3_661_890, false));
        assertEquals("26:00:00", TimeText.display(26 * 3600000L, false));
        assertEquals("2 ч 5 мин", TimeText.duration(125 * 60_000));
    }
}
