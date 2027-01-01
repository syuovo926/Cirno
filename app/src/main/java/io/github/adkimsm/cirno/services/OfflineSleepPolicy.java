package io.github.adkimsm.cirno.services;

/** Pure trigger logic shared by the hook side and unit tests. Unknown state fails open. */
public final class OfflineSleepPolicy {
    private OfflineSleepPolicy() {}

    public static boolean shouldEnter(boolean enabled, boolean interactive,
            Boolean wifiEnabled, Boolean dataEnabled, boolean inCall) {
        return enabled && !interactive && !inCall && wifiEnabled != null && dataEnabled != null
                && !wifiEnabled && !dataEnabled;
    }
}
