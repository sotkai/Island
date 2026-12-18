package dev.sotkai.island;

import org.junit.Test;
import java.util.Map;
import static org.junit.Assert.*;

public class TimelineTest {
    @Test public void midnightOverlapAndLatePauseAreNotDoubleCounted() {
        Timeline t = new Timeline(1000);
        t.enter("music", 975);
        t.enter("mail", 1025);
        t.leave("music", 1030);
        t.enter("mail", 1035);
        assertEquals("mail", t.current());
        Map<String, Long> result = t.finish(1050);
        assertEquals(Long.valueOf(25), result.get("music"));
        assertEquals(Long.valueOf(25), result.get("mail"));
    }

    @Test public void lockedIntervalsAndYesterdayAreExcluded() {
        Timeline t = new Timeline(100);
        t.enter("a", 12);
        t.leave(null, 35);
        t.enter("b", 130);
        t.leave(null, 180);
        t.enter("b", 190);
        Map<String, Long> result = t.finish(200);
        assertNull(result.get("a"));
        assertEquals(Long.valueOf(60), result.get("b"));
    }
}
