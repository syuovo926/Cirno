package io.github.adkimsm.cirno.services;

import java.util.function.BooleanSupplier;

/** Keep partial locks registered so Android can resume accounting on exit. */
public final class OfflineSleepWakeLockPolicy {
    private static final int LEVEL_MASK = 0xffff;
    private static final int PARTIAL = 1;
    private OfflineSleepWakeLockPolicy() {}

    public static boolean retainRegistration(int flags, boolean restricted) {
        return restricted && (flags & LEVEL_MASK) == PARTIAL;
    }

    public static boolean retainNativeAcquisition(Object[] args, int receiverOffset, boolean restricted) {
        // acquireWakeLockInternal receives (token, displayId, flags, ...).
        return retainRegistration((Integer) args[receiverOffset + 2], restricted);
    }

    static boolean shouldDisable(int flags, boolean ownerRestricted, boolean allAttributedRestricted) {
        return retainRegistration(flags, ownerRestricted || allAttributedRestricted);
    }

    /** The native caller tracks the change between its original bit and the final policy state. */
    public static boolean finishRestrictedNativeTransition(boolean wasDisabled, boolean platformChanged,
            BooleanSupplier disabledAfterPlatform, Runnable disable) {
        try {
            if (!disabledAfterPlatform.getAsBoolean()) disable.run();
            return !wasDisabled;
        } catch (RuntimeException | LinkageError ignored) {
            return platformChanged;
        }
    }
}
