package io.github.adkimsm.cirno.configs.settings;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** A deep sleep edit patches only its own field in the latest saved global configuration. */
public final class OfflineSleepConfigPatch {
    public enum Field { ENABLED, DELAY_SECONDS, WHITELIST, DISABLE_BLUETOOTH }
    private OfflineSleepConfigPatch() {}

    public static JsonObject apply(String saved, Field field, Object value) {
        JsonObject settings = JsonParser.parseString(saved).getAsJsonObject();
        switch (field) {
            case ENABLED -> settings.addProperty("offlineSleepEnabled", (Boolean) value);
            case DELAY_SECONDS -> settings.addProperty("offlineSleepDelay",
                    GlobalSettings.normalizeOfflineSleepDelay((Integer) value));
            case WHITELIST -> settings.addProperty("offlineSleepWhitelist", (String) value);
            case DISABLE_BLUETOOTH -> settings.addProperty("offlineSleepDisableBluetooth", (Boolean) value);
        }
        return settings;
    }
}
