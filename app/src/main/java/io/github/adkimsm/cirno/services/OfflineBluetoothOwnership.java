package io.github.adkimsm.cirno.services;

/** Tracks only a Bluetooth shutdown requested by this feature, not the user's own off state. */
public final class OfflineBluetoothOwnership {
    public enum State { ON, OFF, TURNING_ON, TURNING_OFF }
    public enum Action { NONE, DISABLE, ENABLE }
    private boolean owned;
    private boolean restorePending;
    private boolean disableWhenReady;

    public Action enter(State state) {
        // A quick exit/re-entry can reuse a shutdown that is already in progress.
        restorePending = false;
        disableWhenReady = !owned && state == State.TURNING_ON;
        if (owned || state != State.ON) return Action.NONE;
        return requestDisable();
    }

    private Action requestDisable() {
        disableWhenReady = false;
        owned = true;
        return Action.DISABLE;
    }

    public void disableFailed() { clear(); }

    public Action exit(State state) {
        disableWhenReady = false;
        if (!owned) return Action.NONE;
        if (state == State.TURNING_OFF || state == State.ON || state == null) {
            // A successful disable() is only a request. The current state may still read ON.
            restorePending = true;
            return Action.NONE;
        }
        clear();
        return state == State.OFF ? Action.ENABLE : Action.NONE;
    }

    public Action changed(State state) {
        if (disableWhenReady) {
            if (state == State.TURNING_ON) return Action.NONE;
            if (state == State.ON) return requestDisable();
            disableWhenReady = false;
        }
        if (state == State.ON || state == State.TURNING_ON) {
            clear(); // A manual enable wins, until this mode is entered again.
            return Action.NONE;
        }
        if (restorePending && state == State.OFF) {
            clear();
            return Action.ENABLE;
        }
        return Action.NONE;
    }

    boolean isRestorePending() { return restorePending; }

    Action reconcileExit(State state) {
        if (!restorePending) return Action.NONE;
        if (state == State.TURNING_OFF) return Action.NONE; // Still completing; wait for the state event.
        // Do not keep a stale claim if the request never took effect.
        clear();
        return state == State.OFF ? Action.ENABLE : Action.NONE;
    }

    Action finishExitForHotReload(State state) {
        if (!restorePending) return Action.NONE;
        clear();
        // The old handler and receiver are about to be removed. Queue the restore with
        // Bluetooth itself rather than let an in-flight shutdown outlive its owner.
        return state != null && state != State.TURNING_ON ? Action.ENABLE : Action.NONE;
    }

    private void clear() {
        disableWhenReady = false;
        owned = false;
        restorePending = false;
    }
}
