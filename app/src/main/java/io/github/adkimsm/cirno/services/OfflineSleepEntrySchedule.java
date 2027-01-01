package io.github.adkimsm.cirno.services;

/** Plans at most one entry for each uninterrupted period of eligibility. Time is elapsed realtime. */
final class OfflineSleepEntrySchedule {
    static final long NONE = -1;
    static final long ENTER = -2;
    private long eligibleSince = NONE;
    private boolean entered;

    /** Returns a future deadline in milliseconds, ENTER, or NONE. */
    long update(boolean eligible, long now, int delaySeconds) {
        if (!eligible) {
            reset();
            return NONE;
        }
        if (entered) return NONE;
        if (eligibleSince == NONE) eligibleSince = now;
        long deadline = eligibleSince + delaySeconds * 1000L;
        if (now < deadline) return deadline;
        entered = true;
        return ENTER;
    }

    void reset() {
        eligibleSince = NONE;
        entered = false;
    }
}
