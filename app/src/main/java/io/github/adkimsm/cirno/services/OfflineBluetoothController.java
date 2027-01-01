package io.github.adkimsm.cirno.services;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import io.github.adkimsm.cirno.log.Log;
import io.github.adkimsm.cirno.threads.FreezerHandler;

/** Issues radio requests at entry and exit only; adapter transitions are asynchronous. */
final class OfflineBluetoothController {
    private static final OfflineBluetoothOwnership ownership = new OfflineBluetoothOwnership();
    private static final Runnable reconcile = OfflineBluetoothController::reconcileOnExit;
    private static Context context;

    static synchronized void enter(Context ctx) {
        // BluetoothManager attributes adapter calls to the context used to obtain it.
        context = ctx.createAttributionContext("CirnoOfflineSleep");
        FreezerHandler.handler.removeCallbacks(reconcile);
        apply(ownership.enter(state()));
    }

    static synchronized void exit() {
        apply(ownership.exit(state()));
        FreezerHandler.handler.removeCallbacks(reconcile);
        // Covers a late state transition if the receiver is briefly absent during hook reload.
        if (ownership.isRestorePending()) FreezerHandler.handler.postDelayed(reconcile, 7000);
    }

    static synchronized void finishExitForHotReload() {
        FreezerHandler.handler.removeCallbacks(reconcile);
        apply(ownership.finishExitForHotReload(state()));
    }

    static synchronized void onStateChanged(int adapterState) {
        OfflineBluetoothOwnership.State observed = toState(adapterState);
        if (observed == null || observed != state()) return; // Ignore an outdated transition notification.
        apply(ownership.changed(observed));
        if (!ownership.isRestorePending()) FreezerHandler.handler.removeCallbacks(reconcile);
    }

    private static synchronized void reconcileOnExit() {
        apply(ownership.reconcileExit(state()));
    }

    private static BluetoothAdapter adapter() {
        BluetoothManager manager = context == null ? null : context.getSystemService(BluetoothManager.class);
        return manager == null ? null : manager.getAdapter();
    }

    private static OfflineBluetoothOwnership.State state() {
        try {
            BluetoothAdapter a = adapter();
            return a == null ? null : toState(a.getState());
        } catch (Throwable e) {
            return null;
        }
    }

    private static OfflineBluetoothOwnership.State toState(int value) {
        return switch (value) {
            case BluetoothAdapter.STATE_ON -> OfflineBluetoothOwnership.State.ON;
            case BluetoothAdapter.STATE_OFF -> OfflineBluetoothOwnership.State.OFF;
            case BluetoothAdapter.STATE_TURNING_OFF -> OfflineBluetoothOwnership.State.TURNING_OFF;
            case BluetoothAdapter.STATE_TURNING_ON -> OfflineBluetoothOwnership.State.TURNING_ON;
            default -> null;
        };
    }

    @SuppressWarnings("deprecation")
    private static void apply(OfflineBluetoothOwnership.Action action) {
        if (action == OfflineBluetoothOwnership.Action.NONE) return;
        try {
            BluetoothAdapter a = adapter();
            boolean ok = a != null && (action == OfflineBluetoothOwnership.Action.DISABLE ? a.disable() : a.enable());
            if (!ok && action == OfflineBluetoothOwnership.Action.DISABLE) ownership.disableFailed();
            Log.i("深度休眠蓝牙：" + action + " 请求" + (ok ? "成功" : "失败"));
        } catch (Throwable e) {
            if (action == OfflineBluetoothOwnership.Action.DISABLE) ownership.disableFailed();
            Log.w("深度休眠蓝牙切换失败", e);
        }
    }
}
