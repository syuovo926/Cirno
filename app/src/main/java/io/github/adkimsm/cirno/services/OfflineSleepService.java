package io.github.adkimsm.cirno.services;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.telecom.TelecomManager;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import io.github.adkimsm.cirno.GlobalVars;
import io.github.adkimsm.cirno.configs.settings.GlobalSettings;
import io.github.adkimsm.cirno.configs.settings.OfflineSleepWhitelist;
import io.github.adkimsm.cirno.entity.AppRecord;
import io.github.adkimsm.cirno.log.Log;
import io.github.adkimsm.cirno.threads.FreezerHandler;

/** Event driven policy overlay. Never writes the user's normal application configuration. */
public final class OfflineSleepService {
    private static final String ENTRY_ACTION = "io.github.adkimsm.cirno.OFFLINE_SLEEP_ENTRY";
    private static final String EXTRA_DEADLINE = "deadline";
    private static final long INVENTORY_COALESCE_MS = 75;
    private static final OfflineSleepEntrySchedule entry = new OfflineSleepEntrySchedule();
    private static final Runnable entryFallback = OfflineSleepService::evaluate;
    private static final AtomicReference<OfflineSleepSignals.Tuning> observedTuning = new AtomicReference<>();
    private static final AtomicBoolean settingsQueued = new AtomicBoolean();
    private static final AtomicBoolean inventoryQueued = new AtomicBoolean();
    private static final Runnable settingsRefresh = () -> {
        settingsQueued.set(false);
        evaluate();
    };
    private static final Runnable inventoryRefresh = () -> {
        inventoryQueued.set(false);
        refreshInventory();
    };
    private static final Set<AppRecord> owned = new HashSet<>();

    private static volatile Context context;
    private static volatile PowerManager power;
    private static BroadcastReceiver alarmReceiver;
    private static BroadcastReceiver systemReceiver;
    private static ContentObserver observer;
    private static volatile boolean active;
    private static volatile Set<Integer> restrictedUids = Set.of();
    private static String appliedWhitelist = "";
    private static boolean bluetoothControlActive;
    private static PendingIntent entryAlarm;
    private static long scheduledDeadline = OfflineSleepEntrySchedule.NONE;

    public static synchronized void init() {
        if (alarmReceiver != null) return;
        context = ActivityManagerService.getContext();
        if (context == null) return;
        power = context.getSystemService(PowerManager.class);
        try {
            // Never export the feature's private PendingIntent action.
            alarmReceiver = new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent intent) {
                    if (ENTRY_ACTION.equals(intent.getAction()))
                        onEntryAlarm(intent.getLongExtra(EXTRA_DEADLINE, OfflineSleepEntrySchedule.NONE));
                }
            };
            // Bluetooth/telephony system broadcasts can come from their privileged, non-system UID.
            // Only framework-protected actions are in this separate receiver.
            systemReceiver = new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent intent) {
                    String action = intent.getAction();
                    if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(action)) {
                        OfflineBluetoothController.onStateChanged(intent.getIntExtra(
                                BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR));
                    } else if (Intent.ACTION_SCREEN_ON.equals(action)) {
                        interruptEntry();
                    } else if (Intent.ACTION_SCREEN_OFF.equals(action)
                            || TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(action)
                            || "android.net.wifi.WIFI_STATE_CHANGED".equals(action)) {
                        evaluate(); // Recheck real screen, network and phone state immediately.
                    }
                }
            };
            IntentFilter systemFilter = new IntentFilter();
            systemFilter.addAction(Intent.ACTION_SCREEN_ON);
            systemFilter.addAction(Intent.ACTION_SCREEN_OFF);
            systemFilter.addAction("android.net.wifi.WIFI_STATE_CHANGED");
            systemFilter.addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED);
            systemFilter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(alarmReceiver, new IntentFilter(ENTRY_ACTION), null,
                        FreezerHandler.handler, Context.RECEIVER_NOT_EXPORTED);
                context.registerReceiver(systemReceiver, systemFilter, null,
                        FreezerHandler.handler, Context.RECEIVER_EXPORTED);
            } else {
                context.registerReceiver(alarmReceiver, new IntentFilter(ENTRY_ACTION),
                        "android.permission.DEVICE_POWER", FreezerHandler.handler);
                context.registerReceiver(systemReceiver, systemFilter, null, FreezerHandler.handler);
            }
            observer = new ContentObserver(FreezerHandler.handler) {
                @Override public void onChange(boolean selfChange) { evaluate(); }

                @Override public void onChange(boolean selfChange, Uri uri) {
                    // Observe the global prefix for mobile_data<subscription id>, but ignore other settings.
                    if (OfflineSleepSignals.affectsEligibility(uri == null ? null : uri.getLastPathSegment()))
                        evaluate();
                }
            };
            context.getContentResolver().registerContentObserver(Settings.Global.CONTENT_URI, true, observer);
            observedTuning.set(OfflineSleepSignals.Tuning.from(GlobalVars.globalSettings));
            FreezerHandler.handler.post(OfflineSleepService::evaluate);
        } catch (Throwable e) {
            Log.e("离线息屏模式初始化失败", e);
            stopForHotReload();
        }
    }

    /** Only deep-sleep settings affect this overlay; other config saves need not rescan. */
    public static void refresh() {
        if (context == null) return;
        OfflineSleepSignals.Tuning next = OfflineSleepSignals.Tuning.from(GlobalVars.globalSettings);
        if (next.equals(observedTuning.getAndSet(next)) || !settingsQueued.compareAndSet(false, true)) return;
        if (!FreezerHandler.handler.post(settingsRefresh)) settingsQueued.set(false);
    }

    /** New records are batched, but never delay screen/network/call handling or the entry alarm. */
    public static void onAppInventoryChanged() {
        if (!active || !inventoryQueued.compareAndSet(false, true)) return;
        if (!FreezerHandler.handler.postDelayed(inventoryRefresh, INVENTORY_COALESCE_MS)) inventoryQueued.set(false);
    }

    private static synchronized void refreshInventory() {
        if (active && context != null) rebuildProtection(
                OfflineSleepSignals.Tuning.from(GlobalVars.globalSettings).whitelist(), false);
    }

    private static synchronized void evaluate() {
        OfflineSleepSignals.Tuning settings = OfflineSleepSignals.Tuning.from(GlobalVars.globalSettings);
        if (!eligible(settings)) {
            interruptEntry();
            return;
        }
        long now = SystemClock.elapsedRealtime();
        long decision = entry.update(true, now, settings.delaySeconds());
        if (decision == OfflineSleepEntrySchedule.ENTER) {
            cancelEntryAlarm();
            transition(true, settings.whitelist(), settings.disableBluetooth());
        } else if (decision >= 0) {
            scheduleEntry(decision, now);
        } else if (active) {
            setBluetoothControl(settings.disableBluetooth());
            if (!appliedWhitelist.equals(settings.whitelist())) rebuildProtection(settings.whitelist(), false);
        }
    }

    private static synchronized void onEntryAlarm(long deadline) {
        if (deadline < 0 || deadline != scheduledDeadline) return;
        cancelEntryAlarm();
        evaluate(); // Never trust the conditions from when the alarm was armed.
    }

    private static synchronized void interruptEntry() {
        entry.reset();
        cancelEntryAlarm();
        transition(false, "", false);
    }

    private static void scheduleEntry(long deadline, long now) {
        if (scheduledDeadline == deadline) return;
        cancelEntryAlarm();
        scheduledDeadline = deadline;
        try {
            AlarmManager alarms = context.getSystemService(AlarmManager.class);
            if (alarms == null) throw new IllegalStateException("AlarmManager unavailable");
            entryAlarm = PendingIntent.getBroadcast(context, 0x434952,
                    new Intent(ENTRY_ACTION).setPackage(context.getPackageName()).putExtra(EXTRA_DEADLINE, deadline),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_CANCEL_CURRENT);
            alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, entryAlarm);
            Log.i("深度休眠计时：elapsed 截止=" + deadline);
        } catch (Throwable e) {
            cancelEntryAlarm();
            scheduledDeadline = deadline;
            FreezerHandler.handler.postDelayed(entryFallback, Math.max(0, deadline - now));
            Log.w("深度休眠精确计时不可用，改用线程计时", e);
        }
    }

    private static void cancelEntryAlarm() {
        // Invalidate the callback even if the platform rejects cancellation during a hook reload.
        PendingIntent oldAlarm = entryAlarm;
        entryAlarm = null;
        scheduledDeadline = OfflineSleepEntrySchedule.NONE;
        FreezerHandler.handler.removeCallbacks(entryFallback);
        if (oldAlarm == null || context == null) return;
        try {
            AlarmManager alarms = context.getSystemService(AlarmManager.class);
            if (alarms != null) alarms.cancel(oldAlarm);
        } catch (RuntimeException e) {
            Log.w("深度休眠闹钟取消失败；已丢弃原计时", e);
        }
    }

    private static boolean eligible(OfflineSleepSignals.Tuning s) {
        if (context == null || alarmReceiver == null || !s.enabled()) return false;
        try {
            TelephonyManager phone = context.getSystemService(TelephonyManager.class);
            int wifi = Settings.Global.getInt(context.getContentResolver(), "wifi_on", -1);
            SubscriptionManager subscriptions = context.getSystemService(SubscriptionManager.class);
            Boolean data = null;
            if (subscriptions != null && subscriptions.getActiveSubscriptionInfoCount() == 0) {
                // With no active SIM, the saved mobile-data toggle cannot enable cellular data.
                data = false;
            } else if (phone != null) {
                data = phone.isDataEnabled();
            }
            boolean inCall = phone == null || phone.getCallState() != TelephonyManager.CALL_STATE_IDLE;
            if (!inCall) {
                try {
                    TelecomManager telecom = context.getSystemService(TelecomManager.class);
                    inCall = telecom != null && telecom.isInCall();
                } catch (RuntimeException ignored) { /* Retain the telephony check on restricted ROMs. */ }
            }
            return OfflineSleepPolicy.shouldEnter(true, isInteractive(),
                    wifi < 0 ? null : wifi != 0, data, inCall);
        } catch (Throwable e) { return false; }
    }

    private static boolean isInteractive() {
        try {
            PowerManager pm = power;
            return pm == null || pm.isInteractive();
        } catch (Throwable ignored) {
            return true; // Unknown is not eligible for additional restrictions.
        }
    }

    public static boolean isActive() { return active; }

    public static boolean restricts(AppRecord r) {
        return r != null && !r.isSystem() && restrictsUid(r.getUid());
    }

    public static boolean restrictsUid(int uid) {
        GlobalSettings settings = GlobalVars.globalSettings;
        // The UID snapshot avoids package lookups from inside a PowerManagerService hook.
        return active && settings != null && settings.offlineSleepEnabled
                && restrictedUids.contains(uid) && !isInteractive();
    }

    private static void rebuildProtection(String whitelistText, boolean entering) {
        OfflineSleepWhitelist white = OfflineSleepWhitelist.parse(whitelistText);
        List<AppRecord> snapshot = AppService.getAllRecordsSnapshot();
        Map<Integer, Set<String>> roles = new HashMap<>();
        Set<Integer> candidates = new HashSet<>();
        Set<Integer> protectedUids = new HashSet<>();
        for (AppRecord r : snapshot) {
            if (r == null) continue;
            int userId = r.getUserId();
            String packageName = r.getPackageName();
            if (r.isSystem() || GlobalVars.PACKAGE_NAME.equals(packageName)
                    || white.contains(packageName, userId)
                    || roles.computeIfAbsent(userId, id -> OfflineSleepRoles.protectedPackages(context, id)).contains(packageName)) {
                protectedUids.add(r.getUid());
            } else {
                candidates.add(r.getUid());
            }
        }
        // The underlying freeze and wake-lock policies share UIDs within a profile, not across profiles.
        candidates.removeAll(protectedUids);
        Set<Integer> previous = restrictedUids;
        restrictedUids = Set.copyOf(candidates);
        appliedWhitelist = whitelistText;
        if (!entering && previous.equals(restrictedUids)) return;

        for (AppRecord r : snapshot) {
            if (r == null) continue;
            boolean restricted = restrictedUids.contains(r.getUid());
            if (restricted && (entering || !previous.contains(r.getUid())) && !r.isFrozen() && !isInteractive()) {
                owned.add(r);
                FreezerHandler.sendTemporaryFreezeMessage(r, 0);
            } else if (!restricted && owned.remove(r)) {
                FreezerService.thaw(r);
            }
        }
        OfflineSleepWakeLocks.refresh();
    }

    private static void setBluetoothControl(boolean enabled) {
        if (bluetoothControlActive == enabled) return;
        bluetoothControlActive = enabled;
        if (enabled) OfflineBluetoothController.enter(context);
        else OfflineBluetoothController.exit();
    }

    private static void transition(boolean enabled, String whitelist, boolean disableBluetooth) {
        if (active == enabled) return;
        active = enabled;
        setBluetoothControl(enabled && disableBluetooth);
        if (enabled) {
            rebuildProtection(whitelist, true);
        } else {
            // Only thaw records targeted by this overlay; normal policy is re-evaluated.
            for (AppRecord r : owned) {
                FreezerService.thaw(r);
                FreezerHandler.sendFreezeMessage(r);
            }
            owned.clear();
            restrictedUids = Set.of();
            appliedWhitelist = "";
            OfflineSleepWakeLocks.refresh();
        }
        Log.i("离线息屏模式 " + (enabled ? "进入" : "退出"));
    }

    public static synchronized void stopForHotReload() {
        if (context != null) {
            try { if (alarmReceiver != null) context.unregisterReceiver(alarmReceiver); } catch (Throwable ignored) {}
            try { if (systemReceiver != null) context.unregisterReceiver(systemReceiver); } catch (Throwable ignored) {}
            try { if (observer != null) context.getContentResolver().unregisterContentObserver(observer); }
            catch (Throwable ignored) {}
        }
        alarmReceiver = null;
        systemReceiver = null;
        observer = null;
        FreezerHandler.handler.removeCallbacks(settingsRefresh);
        FreezerHandler.handler.removeCallbacks(inventoryRefresh);
        settingsQueued.set(false);
        inventoryQueued.set(false);
        observedTuning.set(null);
        interruptEntry();
        OfflineBluetoothController.finishExitForHotReload();
        context = null;
        power = null;
        OfflineSleepWakeLocks.stop();
    }
}
