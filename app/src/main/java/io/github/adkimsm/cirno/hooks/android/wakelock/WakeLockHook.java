package io.github.adkimsm.cirno.hooks.android.wakelock;

import android.os.Build;
import android.os.IBinder;
import android.os.WorkSource;
import java.lang.reflect.Method;
import java.util.Arrays;
import io.github.adkimsm.cirno.reflect.CakeReflection;
import io.github.adkimsm.cirno.services.OfflineSleepWakeLocks;
import io.github.adkimsm.cirno.services.OfflineSleepService;
import io.github.adkimsm.cirno.services.OfflineSleepWakeLockPolicy;

import io.github.adkimsm.cirno.configs.checkers.AppConfigs;
import io.github.adkimsm.cirno.reflect.CakeHooker;
import io.github.adkimsm.cirno.entity.AppRecord;
import io.github.adkimsm.cirno.framework.HookTarget;
import io.github.adkimsm.cirno.framework.MethodHook;
import io.github.adkimsm.cirno.framework.XposedInstance;
import io.github.adkimsm.cirno.log.Log;
import io.github.adkimsm.cirno.services.AppService;
import io.github.adkimsm.cirno.utils.PKGUtils;
import io.github.adkimsm.cirno.utils.SystemChecker;

public class WakeLockHook extends MethodHook {
    public WakeLockHook(ClassLoader classLoader) {
        super(classLoader);
    }

    @Override
    protected HookTarget[] getTargets() {
        Object[] params = targetParams();
        if (params == null)
            return new HookTarget[0];
        var targets = new java.util.ArrayList<HookTarget>();
        targets.add(HookTarget.method(targetClass(), targetMethod(), params,
                targetCallback(SystemChecker.isSamsung(classLoader) && Build.VERSION.SDK_INT >= 37 ? 1 : 0)));
        Class<?> service = CakeReflection.findClassIfExists(targetClass(), classLoader);
        Class<?> lock = CakeReflection.findClassIfExists(targetClass() + "$WakeLock", classLoader);
        if (service == null || lock == null) return targets.toArray(new HookTarget[0]);
        var refresh = CakeReflection.findMethodExactIfExists(service, "updateWakeLockDisabledStatesLocked");
        if (refresh == null) return targets.toArray(new HookTarget[0]);

        // Use the PMS transition shared by acquire/refresh. ART can inline the tiny setter,
        // and the caller needs the final transition result to notify Android correctly.
        for (String name : new String[]{"setWakeLockDisabledStateLocked", "updateWakeLockDisabledStateLocked"}) {
            var state = CakeReflection.findMethodExactIfExists(service, name, lock);
            if (state == null || state.getReturnType() != boolean.class) continue;
            // Removing optimized direct call sites keeps this hook effective on warm system_server.
            var acquire = CakeReflection.findMethodExactIfExists(service, targetMethod(), params);
            deoptimizeNativeTransition(acquire);
            if (targetMethod().startsWith("-$$Nest$")) {
                deoptimizeNativeTransition(CakeReflection.findMethodExactIfExists(service,
                        "acquireWakeLockInternal", Arrays.copyOfRange(params, 1, params.length)));
            }
            deoptimizeNativeTransition(refresh);
            deoptimizeNativeTransition(state);
            targets.add(HookTarget.method(targetClass(), name, new Object[]{lock},
                    (CakeHooker.ReplacementCallback) chain -> {
                        OfflineSleepWakeLocks.attach(chain.getThisObject());
                        Object wakeLock = chain.getArgs().get(0);
                        boolean shouldDisable = OfflineSleepWakeLocks.shouldDisable(wakeLock);
                        if (!shouldDisable) return chain.proceed();
                        boolean wasDisabled;
                        try {
                            wasDisabled = CakeReflection.getBooleanField(wakeLock, "mDisabled");
                        } catch (RuntimeException | LinkageError ignored) {
                            return chain.proceed(); // Unsupported OEM fields; keep Android behavior.
                        }
                        boolean platformChanged = (Boolean) chain.proceed();
                        return OfflineSleepWakeLockPolicy.finishRestrictedNativeTransition(
                                wasDisabled, platformChanged,
                                () -> CakeReflection.getBooleanField(wakeLock, "mDisabled"),
                                () -> CakeReflection.setBooleanField(wakeLock, "mDisabled", true));
                    }));
            return targets.toArray(new HookTarget[0]);
        }

        // Preserve the existing fallback when only the lock setter is identifiable.
        var setter = CakeReflection.findMethodExactIfExists(lock, "setDisabled", boolean.class);
        if (setter != null && setter.getReturnType() == boolean.class) {
            targets.add(HookTarget.method(lock.getName(), "setDisabled", new Object[]{boolean.class},
                    (CakeHooker.ReplacementCallback) chain -> {
                        if (Boolean.FALSE.equals(chain.getArgs().get(0))
                                && OfflineSleepWakeLocks.shouldDisable(chain.getThisObject())) {
                            return chain.proceed(new Object[]{true});
                        }
                        return chain.proceed();
                    }));
        }
        return targets.toArray(new HookTarget[0]);
    }

    private static void deoptimizeNativeTransition(Method method) {
        if (method == null) return;
        try {
            if (!XposedInstance.deoptimize(method))
                Log.w("PMS wake-lock deoptimization unavailable: " + method.getName());
        } catch (RuntimeException | LinkageError e) {
            Log.w("PMS wake-lock deoptimization unavailable: " + method.getName(), e);
        }
    }

    private String targetClass() {
        return "com.android.server.power.PowerManagerService";
    }

    private String targetMethod() {
        return SystemChecker.isSamsung(classLoader) && Build.VERSION.SDK_INT >= 37
                ? "-$$Nest$macquireWakeLockInternal" : "acquireWakeLockInternal";
    }

    private Object[] targetParams() {
        if (SystemChecker.isSamsung(classLoader) && Build.VERSION.SDK_INT >= 37)
            return new Object[]{targetClass(), IBinder.class, int.class, int.class, String.class, String.class,
                    WorkSource.class, String.class, int.class, int.class, "android.os.IWakeLockCallback", boolean.class};
        if (SystemChecker.isSamsung(classLoader) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
            return new Object[] { IBinder.class, int.class, int.class, String.class, String.class, WorkSource.class,
                    String.class, int.class, int.class, "android.os.IWakeLockCallback", boolean.class };
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.S_V2)
            return new Object[] { IBinder.class, int.class, int.class, String.class, String.class, WorkSource.class,
                    String.class, int.class, int.class, "android.os.IWakeLockCallback" };
        return new Object[] { IBinder.class, int.class, int.class, String.class, String.class, WorkSource.class,
                String.class, int.class, int.class };
    }

    private CakeHooker.Callback targetCallback(int offset) {
        return new CakeHooker.Callback() {
            @Override
            public void call(CakeHooker.BeforeHookCallback callback) {
                OfflineSleepWakeLocks.attach(offset == 0 ? callback.getThisObject() : callback.getArgs()[0]);
                String packageName = (String) callback.getArgs()[4 + offset];
                int uid = (int) callback.getArgs()[7 + offset];

                AppRecord appRecord = AppService.get(packageName, PKGUtils.getUserId(uid));
                if (appRecord == null)
                    return;

                if (OfflineSleepWakeLockPolicy.retainNativeAcquisition(callback.getArgs(), offset,
                        OfflineSleepService.restricts(appRecord))) {
                    // Register with PMS; the disabled-state hook handles this partial lock.
                    return;
                }

                if (appRecord.isFrozen()
                        && !AppConfigs.isNetworkMessageAllowed(packageName, PKGUtils.getUserId(uid)))
                    callback.returnAndSkip(null);
            }

            @Override
            public void call(CakeHooker.AfterHookCallback callback) {
                if (callback.throwable != null || !OfflineSleepService.isActive()) return;
                Object[] args = callback.getArgs();
                int uid = (Integer) args[offset + 7];
                if (!OfflineSleepWakeLockPolicy.retainNativeAcquisition(args, offset,
                        OfflineSleepService.restrictsUid(uid) || args[offset + 5] != null)) return;
                Object service = offset == 0 ? callback.getThisObject() : args[0];
                OfflineSleepWakeLocks.reconcileAcquired(service, (IBinder) args[offset]);
            }
        };
    }
}
