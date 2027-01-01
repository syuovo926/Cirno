package io.github.adkimsm.cirno.services;

import io.github.adkimsm.cirno.configs.settings.GlobalSettings;
import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineSleepSignalsTest {
    @Test public void onlyRelevantSettingsWakeTheEligibilityCheck() {
        assertTrue(OfflineSleepSignals.affectsEligibility("wifi_on"));
        assertTrue(OfflineSleepSignals.affectsEligibility("mobile_data"));
        assertTrue(OfflineSleepSignals.affectsEligibility("mobile_data12"));
        assertTrue(OfflineSleepSignals.affectsEligibility("multi_sim_data_call"));
        assertTrue(OfflineSleepSignals.affectsEligibility(null));
        assertTrue(OfflineSleepSignals.affectsEligibility("global"));
        assertFalse(OfflineSleepSignals.affectsEligibility("mobile_data_always_on"));
        assertFalse(OfflineSleepSignals.affectsEligibility("adb_enabled"));
        assertFalse(OfflineSleepSignals.affectsEligibility("animator_duration_scale"));
    }
    @Test public void bluetoothControlDefaultsOnAndRefreshesWhenDisabled() {
        GlobalSettings config = new GlobalSettings();
        var base = OfflineSleepSignals.Tuning.from(config);
        assertTrue(base.disableBluetooth());
        config.offlineSleepDisableBluetooth = false;
        var changed = OfflineSleepSignals.Tuning.from(config);
        assertFalse(changed.disableBluetooth());
        assertNotEquals(base, changed);
    }
    @Test public void unrelatedConfigWritesDoNotChangeDeepSleepTuning() {
        GlobalSettings config = new GlobalSettings();
        var base = OfflineSleepSignals.Tuning.from(config);
        config.freezeDelay = 33;
        config.logLevel = GlobalSettings.LOG_LEVEL_DEBUG;
        config.offlineSleepBluetoothDelaySeconds = 7200;
        assertEquals(base, OfflineSleepSignals.Tuning.from(config));
        config.offlineSleepDelay = 15;
        assertEquals(base, OfflineSleepSignals.Tuning.from(config));
        config.offlineSleepWhitelist = "com.example.app#10";
        assertNotEquals(base, OfflineSleepSignals.Tuning.from(config));
    }
}
