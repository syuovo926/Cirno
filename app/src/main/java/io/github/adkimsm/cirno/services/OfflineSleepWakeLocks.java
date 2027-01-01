package io.github.adkimsm.cirno.services;

import android.os.IBinder;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import io.github.adkimsm.cirno.log.Log;
import io.github.adkimsm.cirno.reflect.CakeReflection;

/** Uses PMS's normal disabled-state lifecycle, so existing locks can recover on exit. */
public final class OfflineSleepWakeLocks {
    private static final String PMS = "com.android.server.power.PowerManagerService";
    private static volatile Object powerService;
    // Accessed only with the native PMS monitor held.
    private static NativeAccess nativeAccess;
    private static boolean nativeAccessResolved;
    public static void attach(Object service) { powerService = service; }
    public static boolean shouldDisable(Object lock) {
        try {
            int flags = CakeReflection.getIntField(lock, "mFlags");
            if (!OfflineSleepWakeLockPolicy.retainRegistration(flags, true)) return false;
            if (OfflineSleepWakeLockPolicy.shouldDisable(flags,
                    OfflineSleepService.restrictsUid(CakeReflection.getIntField(lock, "mOwnerUid")), false)) return true;
            Object source = CakeReflection.getObjectField(lock, "mWorkSource");
            if (source == null) return false;
            int size = (Integer) CakeReflection.callMethod(source, "size");
            if (size == 0) return false;
            // A shared system lock is only disabled when every attributed UID is restricted.
            for (int i = 0; i < size; i++)
                if (!OfflineSleepService.restrictsUid((Integer) CakeReflection.callMethod(source, "get", i))) return false;
            return OfflineSleepWakeLockPolicy.shouldDisable(flags, false, true);
        } catch (Throwable ignored) { return false; }
    }
    public static void refresh() {
        Object service = powerService;
        if (service == null) return;
        try {
            Object lock = CakeReflection.getObjectField(service, "mLock");
            synchronized (lock) {
                // Always let Android pick the exit state and issue its normal acquire notification.
                CakeReflection.callMethod(service, "updateWakeLockDisabledStatesLocked");
                if (!OfflineSleepService.isActive()) return;
                NativeAccess access = nativeAccess(service);
                if (access == null) return;
                boolean changed = false;
                try {
                    for (Object wakeLock : (List<?>) access.locks.get(service))
                        changed |= disableRegisteredLocked(service, access, wakeLock);
                } finally {
                    if (changed) publishLocked(service, access);
                }
            }
        } catch (Throwable e) { Log.w("离线息屏：无法刷新已有唤醒锁", e); }
    }
    /** An optimized OEM acquire may skip the state hook. Reconcile only its registered token. */
    public static void reconcileAcquired(Object service, IBinder token) {
        if (service == null || token == null) return;
        try {
            synchronized (CakeReflection.getObjectField(service, "mLock")) {
                if (!OfflineSleepService.isActive()) return;
                NativeAccess access = nativeAccess(service);
                if (access == null || access.find == null) return;
                Object wakeLock = access.find.invoke(service, token);
                if (disableRegisteredLocked(service, access, wakeLock)) publishLocked(service, access);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Log.w("PMS wake-lock reconciliation unavailable", e);
        }
    }

    private static NativeAccess nativeAccess(Object service) {
        if (nativeAccessResolved) return nativeAccess;
        nativeAccessResolved = true;
        try {
            ClassLoader loader = service.getClass().getClassLoader();
            Class<?> pms = CakeReflection.findClassIfExists(PMS, loader);
            Class<?> lock = CakeReflection.findClassIfExists(PMS + "$WakeLock", loader);
            if (pms == null || lock == null || !pms.isInstance(service)) return null;
            Method release = CakeReflection.findMethodExactIfExists(pms, "notifyWakeLockReleasedLocked", lock);
            Method update = CakeReflection.findMethodExactIfExists(pms, "updatePowerStateLocked");
            int dirtyBit = CakeReflection.getStaticIntField(pms, "DIRTY_WAKE_LOCKS");
            if (release == null || release.getReturnType() != void.class
                    || update == null || update.getReturnType() != void.class || dirtyBit == 0) return null;
            Method find = CakeReflection.findMethodExactIfExists(pms, "findWakeLockLocked", IBinder.class);
            if (find != null && find.getReturnType() != lock) find = null;
            nativeAccess = new NativeAccess(CakeReflection.findField(pms, "mWakeLocks"),
                    CakeReflection.findField(pms, "mDirty"), CakeReflection.findField(lock, "mDisabled"),
                    find, release, update, dirtyBit);
        } catch (RuntimeException | LinkageError e) {
            Log.w("PMS wake-lock reconciliation unavailable", e);
        }
        return nativeAccess;
    }

    private static boolean disableRegisteredLocked(Object service, NativeAccess access, Object wakeLock)
            throws ReflectiveOperationException {
        if (wakeLock == null || access.disabled.getBoolean(wakeLock) || !shouldDisable(wakeLock)) return false;
        access.disabled.setBoolean(wakeLock, true);
        try {
            // Same ordering as PMS's normal state loop. It only releases accounted locks.
            access.release.invoke(service, wakeLock);
        } catch (ReflectiveOperationException | RuntimeException e) {
            access.disabled.setBoolean(wakeLock, false);
            throw e;
        }
        return true;
    }

    private static void publishLocked(Object service, NativeAccess access) throws ReflectiveOperationException {
        access.dirty.setInt(service, access.dirty.getInt(service) | access.dirtyBit);
        access.update.invoke(service);
    }

    private record NativeAccess(Field locks, Field dirty, Field disabled, Method find,
                                Method release, Method update, int dirtyBit) {}

    public static void stop() { refresh(); powerService = null; }
}
