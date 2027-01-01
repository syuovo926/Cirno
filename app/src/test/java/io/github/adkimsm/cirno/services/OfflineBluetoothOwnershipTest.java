package io.github.adkimsm.cirno.services;

import org.junit.Test;
import static org.junit.Assert.*;
import static io.github.adkimsm.cirno.services.OfflineBluetoothOwnership.State.*;
import static io.github.adkimsm.cirno.services.OfflineBluetoothOwnership.Action.*;

public class OfflineBluetoothOwnershipTest {
    @Test public void originallyOffIsNeverEnabledOnExit() {
        var p = new OfflineBluetoothOwnership();
        assertEquals(NONE, p.enter(OFF));
        assertEquals(NONE, p.exit(OFF));
    }
    @Test public void successfulShutdownIsRestored() {
        var p = new OfflineBluetoothOwnership();
        assertEquals(DISABLE, p.enter(ON));
        assertEquals(NONE, p.changed(OFF));
        assertEquals(ENABLE, p.exit(OFF));
        assertEquals(NONE, p.exit(OFF));
    }
    @Test public void exitDuringAsynchronousShutdownRestoresOnceOff() {
        var p = new OfflineBluetoothOwnership();
        p.enter(ON);
        assertEquals(NONE, p.exit(TURNING_OFF));
        assertEquals(ENABLE, p.changed(OFF));
        assertEquals(NONE, p.changed(OFF));
    }
    @Test public void manualOnAndFailedRequestsDoNotOwnTheRadio() {
        var p = new OfflineBluetoothOwnership();
        p.enter(ON);
        p.changed(ON);
        assertEquals(NONE, p.exit(OFF));
        p.enter(ON);
        p.disableFailed();
        assertEquals(NONE, p.exit(OFF));
    }
    @Test public void exitBeforeSystemAcknowledgesDisableStillRestoresOnceOff() {
        var p = new OfflineBluetoothOwnership();
        assertEquals(DISABLE, p.enter(ON));
        assertEquals(NONE, p.exit(ON));
        assertEquals(NONE, p.changed(TURNING_OFF));
        assertEquals(ENABLE, p.changed(OFF));
        assertEquals(NONE, p.changed(OFF));
    }
    @Test public void quickReentryDefersOutstandingRestoreUntilFinalExit() {
        var p = new OfflineBluetoothOwnership();
        assertEquals(DISABLE, p.enter(ON));
        assertEquals(NONE, p.exit(TURNING_OFF));
        assertEquals(NONE, p.enter(TURNING_OFF));
        assertEquals(NONE, p.changed(OFF));
        assertEquals(ENABLE, p.exit(OFF));
    }
    @Test public void hookStopHandsAFinalPendingRestoreToBluetooth() {
        var p = new OfflineBluetoothOwnership();
        assertEquals(NONE, p.finishExitForHotReload(OFF));
        p.enter(ON);
        p.exit(TURNING_OFF);
        assertEquals(ENABLE, p.finishExitForHotReload(TURNING_OFF));
        assertEquals(NONE, p.changed(OFF));
    }
    @Test public void hotReloadCanReconcileACompletedShutdownWithoutReceiver() {
        var p = new OfflineBluetoothOwnership();
        p.enter(ON);
        p.exit(TURNING_OFF);
        assertEquals(ENABLE, p.reconcileExit(OFF));
        assertEquals(NONE, p.reconcileExit(OFF));
        p.enter(ON);
        p.exit(ON);
        assertEquals(NONE, p.reconcileExit(ON));
        assertEquals(NONE, p.changed(OFF));
    }
    @Test public void reentryWhileOldRestoreTurnsOnRequestsDisableOnceWhenReady() {
        var p = new OfflineBluetoothOwnership();
        assertEquals(DISABLE, p.enter(ON));
        assertEquals(ENABLE, p.exit(OFF));
        assertEquals(NONE, p.enter(TURNING_ON));
        assertEquals(NONE, p.changed(TURNING_ON));
        assertEquals(DISABLE, p.changed(ON));
        assertEquals(NONE, p.changed(OFF));
        assertEquals(ENABLE, p.exit(OFF));
    }
    @Test public void leavingBeforeReadyCancelsTheDeferredDisable() {
        var p = new OfflineBluetoothOwnership();
        assertEquals(NONE, p.enter(TURNING_ON));
        assertEquals(NONE, p.exit(TURNING_ON));
        assertEquals(NONE, p.changed(ON));
    }
    @Test public void manualEnableAfterEntryWithRadioOffIsNotOverridden() {
        var p = new OfflineBluetoothOwnership();
        assertEquals(NONE, p.enter(OFF));
        assertEquals(NONE, p.changed(TURNING_ON));
        assertEquals(NONE, p.changed(ON));
        assertEquals(NONE, p.exit(ON));
    }
}
