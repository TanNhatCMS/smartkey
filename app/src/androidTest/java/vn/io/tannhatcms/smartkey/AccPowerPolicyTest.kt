package vn.io.tannhatcms.smartkey

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import vn.io.tannhatcms.smartkey.ble.AccPowerPolicy
import vn.io.tannhatcms.smartkey.ble.ConfirmedSwitchState
import vn.io.tannhatcms.smartkey.ble.MyApplication

/** Synthetic state decisions only: no BLE writes or real vehicle. */
@RunWith(AndroidJUnit4::class)
class AccPowerPolicyTest {
    private val off = ConfirmedSwitchState.OFF
    private val on = ConfirmedSwitchState.ON
    private val unknown = ConfirmedSwitchState.UNKNOWN

    @Test fun invalidStatusIsUnknownNotOff() {
        assertEquals(off, ConfirmedSwitchState.fromStatus(1.toByte()))
        assertEquals(on, ConfirmedSwitchState.fromStatus(2.toByte()))
        for (value in listOf(0, 3, 127, 255)) assertEquals(unknown, ConfirmedSwitchState.fromStatus(value.toByte()))
        assertNull(AccPowerPolicy.displayedCommand(unknown))
    }

    @Test fun accOffOffersPowerOnNeverUnlock() {
        assertEquals(MyApplication.CMD_POWER, AccPowerPolicy.displayedCommand(off))
        assertTrue(AccPowerPolicy.canDispatch(MyApplication.CMD_POWER, off, unknown))
        assertFalse(AccPowerPolicy.canDispatch(MyApplication.CMD_POWER_OFF, off, unknown))
        assertNull(AccPowerPolicy.powerOffWireCommand(off, unknown))
    }

    @Test fun accOnOffersPowerOffAndOnlyThenMapsToExistingUnlock() {
        assertEquals(MyApplication.CMD_POWER_OFF, AccPowerPolicy.displayedCommand(on))
        assertFalse(AccPowerPolicy.canDispatch(MyApplication.CMD_POWER, on, off))
        assertTrue(AccPowerPolicy.canDispatch(MyApplication.CMD_POWER_OFF, on, unknown))
        assertEquals(MyApplication.CMD_UNLOCK, AccPowerPolicy.powerOffWireCommand(on, unknown))
        assertTrue(MyApplication.isQuickCommand(MyApplication.CMD_POWER_OFF))
        assertFalse(MyApplication.CMD_POWER_OFF in 1..6)
    }

    @Test fun reportedRunningOrUnknownACCRejectsPowerMutation() {
        assertFalse(AccPowerPolicy.canDispatch(MyApplication.CMD_POWER, off, on))
        assertFalse(AccPowerPolicy.canDispatch(MyApplication.CMD_POWER_OFF, on, on))
        assertNull(AccPowerPolicy.powerOffWireCommand(on, on))
        assertFalse(AccPowerPolicy.canDispatch(MyApplication.CMD_POWER_OFF, unknown, off))
        assertFalse(AccPowerPolicy.canDispatch(MyApplication.CMD_POWER, unknown, unknown))
    }

    @Test fun onlyMatchingConfirmedTargetEndsPendingAction() {
        assertTrue(AccPowerPolicy.targetReached(MyApplication.CMD_POWER, on))
        assertTrue(AccPowerPolicy.targetReached(MyApplication.CMD_POWER_OFF, off))
        assertFalse(AccPowerPolicy.targetReached(MyApplication.CMD_POWER, off))
        assertFalse(AccPowerPolicy.targetReached(MyApplication.CMD_POWER_OFF, on))
        assertFalse(AccPowerPolicy.targetReached(MyApplication.CMD_POWER_OFF, unknown))
    }
}
