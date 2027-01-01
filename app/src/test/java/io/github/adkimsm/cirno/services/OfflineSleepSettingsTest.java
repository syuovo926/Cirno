package io.github.adkimsm.cirno.services;

import com.google.gson.Gson;
import io.github.adkimsm.cirno.configs.settings.GlobalSettings;
import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineSleepSettingsTest {
    @Test public void existingConfigurationDoesNotSilentlyEnableRestrictions() {
        GlobalSettings s = GlobalSettings.ensureInitialized(new Gson().fromJson(
                "{\"freezeDelay\":5,\"hookType\":\"vivo\"}", GlobalSettings.class));
        assertFalse(s.offlineSleepEnabled);
        assertEquals(60, s.offlineSleepDelay);
        assertEquals("", s.offlineSleepWhitelist);
        assertFalse(s.offlineSleepCloseBluetooth);
        assertEquals(1200, s.offlineSleepBluetoothDelaySeconds);
        assertEquals("vivo", s.hookType);
    }
    @Test public void malformedNewFieldsAreNormalizedWithoutChangingNormalPolicy() {
        GlobalSettings s = new GlobalSettings();
        s.offlineSleepDelay = -100;
        s.offlineSleepWhitelist = null;
        s.freezeDelay = 7;
        s = GlobalSettings.ensureInitialized(s);
        assertEquals(0, s.offlineSleepDelay);
        assertEquals("", s.offlineSleepWhitelist);
        assertEquals(7, s.freezeDelay);
    }
    @Test public void legacySecondValuesRoundUpWithoutUsingTheOldBluetoothDelay() {
        GlobalSettings s = GlobalSettings.ensureInitialized(new Gson().fromJson(
                "{\"offlineSleepDelay\":15,\"offlineSleepCloseBluetooth\":true,\"offlineSleepBluetoothDelaySeconds\":1200,\"freezeDelay\":9}",
                GlobalSettings.class));
        assertEquals(60, s.offlineSleepDelay);
        assertEquals(9, s.freezeDelay);
        assertEquals(0, GlobalSettings.normalizeOfflineSleepDelay(0));
        assertEquals(60, GlobalSettings.normalizeOfflineSleepDelay(60));
        assertEquals(120, GlobalSettings.normalizeOfflineSleepDelay(61));
        assertEquals(3600, GlobalSettings.normalizeOfflineSleepDelay(3600));
        assertEquals(3600, GlobalSettings.normalizeOfflineSleepDelay(Integer.MAX_VALUE));
        assertEquals(60, new Gson().fromJson(new Gson().toJson(s), GlobalSettings.class).offlineSleepDelay);
    }
}
