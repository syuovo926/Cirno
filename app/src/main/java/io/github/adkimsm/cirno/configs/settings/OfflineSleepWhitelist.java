package io.github.adkimsm.cirno.configs.settings;

import java.util.LinkedHashSet;
import java.util.Set;

import io.github.adkimsm.cirno.configs.policy.PolicyKey;

/** Bare package names are retained as legacy all-user entries; an exact user override wins. */
public final class OfflineSleepWhitelist {
    private final Set<String> entries;

    private OfflineSleepWhitelist(Set<String> entries) {
        this.entries = entries;
    }

    public static OfflineSleepWhitelist parse(String value) {
        Set<String> entries = new LinkedHashSet<>();
        if (value != null) {
            for (String token : value.split("[\\s,;]+")) {
                if (!token.isBlank()) entries.add(token);
            }
        }
        return new OfflineSleepWhitelist(entries);
    }

    public boolean contains(String packageName, int userId) {
        String key = PolicyKey.of(packageName, userId);
        return !entries.contains("!" + key) && (entries.contains(key) || entries.contains(packageName));
    }

    public static String setExempt(String value, String packageName, int userId, boolean exempt) {
        if (packageName == null || packageName.isBlank() || userId < 0) return value == null ? "" : value;
        OfflineSleepWhitelist list = parse(value);
        if (list.contains(packageName, userId) == exempt) return value == null ? "" : value;
        Set<String> entries = list.entries;
        String key = PolicyKey.of(packageName, userId);
        entries.remove(key);
        entries.remove("!" + key);
        boolean inherited = entries.contains(packageName);
        if (exempt != inherited) entries.add(exempt ? key : "!" + key);
        return String.join(",", entries);
    }
}
