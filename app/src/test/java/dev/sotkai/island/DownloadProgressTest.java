package dev.sotkai.island;

import org.junit.Test;
import static org.junit.Assert.*;

public class DownloadProgressTest {
    private final DownloadProgress downloads = new DownloadProgress();

    @Test public void finishingMostRecentShowsOtherTransfer() {
        downloads.update("a", 2, 10);
        downloads.update("b", 8, 10);
        assertEquals(80, downloads.percent());
        assertTrue(downloads.update("b", 10, 10));
        assertEquals(20, downloads.percent());
        downloads.remove("a");
        assertEquals(-1, downloads.percent());
    }

    @Test public void reusedNotificationKeyDoesNotLeaveAStalePercent() {
        downloads.update("a", 1, 4);
        downloads.update("b", 2, 4);
        downloads.update("a", 3, 4);
        assertEquals(75, downloads.percent());
        downloads.remove("a");
        assertEquals(50, downloads.percent());
        assertFalse(downloads.update("b", 0, 0));
        assertEquals(-1, downloads.percent());
    }

    @Test public void onlyReportCompletionOnceForObservedTransfer() {
        assertFalse(downloads.update("a", 100, 100));
        assertFalse(downloads.update("a", 0, 100));
        assertEquals(0, downloads.percent());
        assertTrue(downloads.update("a", 101, 100));
        assertFalse(downloads.update("a", 100, 100));
        assertEquals(-1, downloads.percent());
    }

    @Test public void largeByteCountsAndNegativeProgressAreSafe() {
        downloads.update("a", Integer.MAX_VALUE - 1, Integer.MAX_VALUE);
        assertEquals(99, downloads.percent());
        assertFalse(downloads.update("a", -1, Integer.MAX_VALUE));
        assertEquals(-1, downloads.percent());
    }

    @Test public void clearingForPrivacyForgetsAllTransfersAndCompletionSignals() {
        downloads.update("a", 5, 10);
        downloads.update("b", 3, 10);
        downloads.clear();
        assertFalse(downloads.update("a", 10, 10));
        assertEquals(-1, downloads.percent());
    }

    @Test public void evictionRespectsRecentlyUpdatedKeys() {
        for (int i = 0; i < 12; i++) downloads.update("d" + i, i, 100);
        downloads.update("d0", 12, 100);
        downloads.update("d12", 13, 100);
        assertFalse(downloads.update("d1", 100, 100));
        assertTrue(downloads.update("d0", 100, 100));
        assertEquals(13, downloads.percent());
    }
}
