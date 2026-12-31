package vn.io.tannhatcms.smartkey

import android.bluetooth.BluetoothAdapter
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BluetoothEnablePromptPolicyTest {
    @Test fun offRequestsSystemConsentOnlyOnce() {
        assertTrue(BluetoothEnablePromptPolicy.shouldRequest(BluetoothAdapter.STATE_OFF, false, false, false))
        assertFalse(BluetoothEnablePromptPolicy.shouldRequest(BluetoothAdapter.STATE_OFF, false, true, false))
        assertTrue(BluetoothEnablePromptPolicy.shouldRequest(BluetoothAdapter.STATE_OFF, false, true, true))
    }

    @Test fun neverOverlapsExistingPermissionOrEnableDialog() {
        assertFalse(BluetoothEnablePromptPolicy.shouldRequest(BluetoothAdapter.STATE_OFF, true, false, false))
        assertFalse(BluetoothEnablePromptPolicy.shouldRequest(BluetoothAdapter.STATE_OFF, true, true, true))
    }

    @Test fun doesNotRequestWithoutPermissionOrWhileAdapterIsOnOrTransitioning() {
        for (state in listOf(null, BluetoothAdapter.STATE_ON, BluetoothAdapter.STATE_TURNING_ON, BluetoothAdapter.STATE_TURNING_OFF)) {
            assertFalse(BluetoothEnablePromptPolicy.shouldRequest(state, false, false, false))
        }
    }
}
