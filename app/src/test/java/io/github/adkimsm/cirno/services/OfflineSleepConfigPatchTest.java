package io.github.adkimsm.cirno.services;

import io.github.adkimsm.cirno.configs.settings.OfflineSleepConfigPatch;
import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineSleepConfigPatchTest {
    @Test public void changingOneSettingPreservesOtherKeysAndLegacyDelay() {
        var updated = OfflineSleepConfigPatch.apply(
                "{\"offlineSleepEnabled\":false,\"offlineSleepDelay\":15,\"another\":{\"a\":2}}",
                OfflineSleepConfigPatch.Field.ENABLED, true);
        assertTrue(updated.get("offlineSleepEnabled").getAsBoolean());
        assertEquals(15, updated.get("offlineSleepDelay").getAsInt());
        assertEquals(2, updated.getAsJsonObject("another").get("a").getAsInt());
    }
    @Test public void delayAndWhitelistWritesOnlyChangeTheirExplicitKey() {
        var updated = OfflineSleepConfigPatch.apply(
                "{\"offlineSleepDelay\":15,\"offlineSleepWhitelist\":\"legacy.pkg\"}",
                OfflineSleepConfigPatch.Field.DELAY_SECONDS, 65);
        assertEquals(120, updated.get("offlineSleepDelay").getAsInt());
        assertEquals("legacy.pkg", updated.get("offlineSleepWhitelist").getAsString());
        var whitelist = OfflineSleepConfigPatch.apply(updated.toString(),
                OfflineSleepConfigPatch.Field.WHITELIST, "legacy.pkg,!legacy.pkg#10");
        assertEquals(120, whitelist.get("offlineSleepDelay").getAsInt());
        assertEquals("legacy.pkg,!legacy.pkg#10", whitelist.get("offlineSleepWhitelist").getAsString());
    }
    @Test public void bluetoothSwitchPreservesOtherSettingsAndLegacyKey() {
        var updated = OfflineSleepConfigPatch.apply(
                "{\"offlineSleepEnabled\":true,\"offlineSleepCloseBluetooth\":false,\"offlineSleepDelay\":60}",
                OfflineSleepConfigPatch.Field.DISABLE_BLUETOOTH, false);
        assertFalse(updated.get("offlineSleepDisableBluetooth").getAsBoolean());
        assertFalse(updated.get("offlineSleepCloseBluetooth").getAsBoolean());
        assertTrue(updated.get("offlineSleepEnabled").getAsBoolean());
        assertEquals(60, updated.get("offlineSleepDelay").getAsInt());
    }
    @Test(expected = RuntimeException.class)
    public void malformedConfigurationCannotBeReplacedByThePatch() {
        OfflineSleepConfigPatch.apply("broken", OfflineSleepConfigPatch.Field.ENABLED, true);
    }
}
