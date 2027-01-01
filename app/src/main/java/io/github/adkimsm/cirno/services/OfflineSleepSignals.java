package io.github.adkimsm.cirno.services;

import io.github.adkimsm.cirno.configs.settings.GlobalSettings;

final class OfflineSleepSignals {
    private static final String MOBILE_DATA = "mobile_data";
    private OfflineSleepSignals() {}

    static boolean affectsEligibility(String setting) {
        if (setting == null || setting.equals("global")) return true; // No item-specific URI on older providers.
        if (setting.equals("wifi_on") || setting.equals("multi_sim_data_call") || setting.equals(MOBILE_DATA))
            return true;
        if (!setting.startsWith(MOBILE_DATA)) return false;
        for (int i = MOBILE_DATA.length(); i < setting.length(); i++) {
            if (setting.charAt(i) < '0' || setting.charAt(i) > '9') return false;
        }
        return true;
    }

    record Tuning(boolean enabled, int delaySeconds, String whitelist, boolean disableBluetooth) {
        static Tuning from(GlobalSettings settings) {
            if (settings == null) return new Tuning(false, 0, "", true);
            return new Tuning(settings.offlineSleepEnabled,
                    GlobalSettings.normalizeOfflineSleepDelay(settings.offlineSleepDelay),
                    settings.offlineSleepWhitelist == null ? "" : settings.offlineSleepWhitelist,
                    settings.offlineSleepDisableBluetooth);
        }
    }
}
