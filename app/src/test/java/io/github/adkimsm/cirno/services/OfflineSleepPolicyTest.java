package io.github.adkimsm.cirno.services;

import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineSleepPolicyTest {
    @Test public void onlyBothSwitchesOffAllowEntry() {
        assertFalse(OfflineSleepPolicy.shouldEnter(true, false, false, true, false));
        assertFalse(OfflineSleepPolicy.shouldEnter(true, false, true, false, false));
        assertTrue(OfflineSleepPolicy.shouldEnter(true, false, false, false, false));
        assertFalse(OfflineSleepPolicy.shouldEnter(true, false, true, true, false));
    }
    @Test public void interactiveDisabledAndCallsAlwaysExempt() {
        assertFalse(OfflineSleepPolicy.shouldEnter(true, true, false, false, false));
        assertFalse(OfflineSleepPolicy.shouldEnter(false, false, false, false, false));
        assertFalse(OfflineSleepPolicy.shouldEnter(true, false, false, false, true));
    }
    @Test public void unknownSwitchStateFailsOpen() {
        assertFalse(OfflineSleepPolicy.shouldEnter(true, false, null, false, false));
        assertFalse(OfflineSleepPolicy.shouldEnter(true, false, false, null, false));
    }
}
