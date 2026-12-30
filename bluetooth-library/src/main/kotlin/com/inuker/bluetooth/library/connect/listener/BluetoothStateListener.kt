package com.inuker.bluetooth.library.connect.listener

import com.inuker.bluetooth.library.receiver.listener.BluetoothClientListener

/**
 * Created by dingjikerbo on 2016/11/26.
 */

abstract class BluetoothStateListener : BluetoothClientListener() {

    abstract fun onBluetoothStateChanged(openOrClosed: Boolean)

    override fun onSyncInvoke(vararg args: Any?) {
        val openOrClosed = args[0] as Boolean
        onBluetoothStateChanged(openOrClosed)
    }
}
