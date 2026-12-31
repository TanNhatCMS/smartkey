package vn.io.tannhatcms.smartkey

import android.bluetooth.BluetoothAdapter

/** Pure decision for the Activity-owned system Bluetooth consent prompt. */
object BluetoothEnablePromptPolicy {
    fun shouldRequest(state: Int?, blocked: Boolean, offered: Boolean, userInitiated: Boolean): Boolean =
        state == BluetoothAdapter.STATE_OFF && !blocked && (!offered || userInitiated)
}
