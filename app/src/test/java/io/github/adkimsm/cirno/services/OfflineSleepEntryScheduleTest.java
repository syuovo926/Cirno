package io.github.adkimsm.cirno.services;

import org.junit.Test;
import static org.junit.Assert.*;
import static io.github.adkimsm.cirno.services.OfflineSleepEntrySchedule.ENTER;
import static io.github.adkimsm.cirno.services.OfflineSleepEntrySchedule.NONE;

public class OfflineSleepEntryScheduleTest {
    @Test public void zeroDelayEntersImmediatelyAndOnlyOnce() {
        var entry = new OfflineSleepEntrySchedule();
        assertEquals(ENTER, entry.update(true, 500, 0));
        assertEquals(NONE, entry.update(true, 501, 0));
        assertEquals(NONE, entry.update(false, 502, 0));
        assertEquals(ENTER, entry.update(true, 502, 0));
    }
    @Test public void repeatedEventsDoNotPostponeExactDeadline() {
        var entry = new OfflineSleepEntrySchedule();
        assertEquals(61000L, entry.update(true, 1000, 60));
        assertEquals(61000L, entry.update(true, 24000, 60));
        assertEquals(61000L, entry.update(true, 60999, 60));
        assertEquals(ENTER, entry.update(true, 61000, 60));
        assertEquals(NONE, entry.update(true, 61001, 60));
    }
    @Test public void callWakeOrNetworkRecoveryInvalidatesPriorDeadline() {
        var entry = new OfflineSleepEntrySchedule();
        assertEquals(62000L, entry.update(true, 2000, 60));
        assertEquals(NONE, entry.update(false, 61500, 60));
        assertEquals(121600L, entry.update(true, 61600, 60));
        assertEquals(121600L, entry.update(true, 62000, 60));
        assertEquals(ENTER, entry.update(true, 121600, 60));
    }
    @Test public void settingsReloadPreservesPendingStartAndCancelsOldDeadline() {
        var entry = new OfflineSleepEntrySchedule();
        assertEquals(61000L, entry.update(true, 1000, 60));
        assertEquals(121000L, entry.update(true, 30000, 120));
        assertEquals(121000L, entry.update(true, 61000, 120));
        assertEquals(ENTER, entry.update(true, 61500, 60));
    }
    @Test public void hookStopClearsPendingState() {
        var entry = new OfflineSleepEntrySchedule();
        assertEquals(61000L, entry.update(true, 1000, 60));
        entry.reset();
        assertEquals(121000L, entry.update(true, 61000, 60));
    }
}
