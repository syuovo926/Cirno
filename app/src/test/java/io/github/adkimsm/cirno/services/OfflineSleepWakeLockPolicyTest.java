package io.github.adkimsm.cirno.services;

import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineSleepWakeLockPolicyTest {
    @Test public void retainRestrictedPartialLockIncludingItsFlags() {
        assertTrue(OfflineSleepWakeLockPolicy.retainRegistration(0x20000001, true));
        assertFalse(OfflineSleepWakeLockPolicy.retainRegistration(0x20000001, false));
        assertFalse(OfflineSleepWakeLockPolicy.retainRegistration(0x2000000a, true));
    }
    @Test public void nativeAcquisitionUsesFlagsNotDisplayIdInBothCallingLayouts() {
        Object[] normal = {new Object(), -1, 0x20000001};
        assertTrue(OfflineSleepWakeLockPolicy.retainNativeAcquisition(normal, 0, true));
        assertFalse(OfflineSleepWakeLockPolicy.retainNativeAcquisition(normal, 0, false));
        Object[] withReceiver = {new Object(), new Object(), 1, 0x2000000a};
        assertFalse(OfflineSleepWakeLockPolicy.retainNativeAcquisition(withReceiver, 1, true));
        withReceiver[3] = 1;
        assertTrue(OfflineSleepWakeLockPolicy.retainNativeAcquisition(withReceiver, 1, true));
    }
    @Test public void onlyRestrictedPartialLocksAreOverriddenInAndroidLifecycle() {
        assertTrue(OfflineSleepWakeLockPolicy.shouldDisable(1, true, false));
        assertTrue(OfflineSleepWakeLockPolicy.shouldDisable(1, false, true));
        assertFalse(OfflineSleepWakeLockPolicy.shouldDisable(1, false, false));
        assertFalse(OfflineSleepWakeLockPolicy.shouldDisable(10, true, true));
    }
    @Test public void nativeUpdateReconcilesTheOriginalBitWithTheFinalDisabledBit() {
        java.util.concurrent.atomic.AtomicBoolean disabled = new java.util.concurrent.atomic.AtomicBoolean(false);
        assertTrue(OfflineSleepWakeLockPolicy.finishRestrictedNativeTransition(false, false,
                disabled::get, () -> disabled.set(true)));
        assertTrue(disabled.get());
        disabled.set(false);
        assertFalse(OfflineSleepWakeLockPolicy.finishRestrictedNativeTransition(true, true,
                disabled::get, () -> disabled.set(true)));
        assertTrue(disabled.get());
        assertTrue(OfflineSleepWakeLockPolicy.finishRestrictedNativeTransition(false, true,
                disabled::get, () -> fail("A natively disabled lock must not be rewritten")));
    }
    @Test public void incompatibleNativeStateRetainsThePlatformResult() {
        assertTrue(OfflineSleepWakeLockPolicy.finishRestrictedNativeTransition(true, true,
                () -> { throw new NoSuchFieldError("mDisabled"); }, () -> fail("Must not write")));
        assertFalse(OfflineSleepWakeLockPolicy.finishRestrictedNativeTransition(false, false,
                () -> false, () -> { throw new IllegalStateException("Unsupported"); }));
    }
}
