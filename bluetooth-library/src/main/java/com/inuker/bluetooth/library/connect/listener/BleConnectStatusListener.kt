package com.inuker.bluetooth.library.connect.listener

import com.inuker.bluetooth.library.receiver.listener.BluetoothClientListener

/**
 * Created by dingjikerbo on 16/11/26.
 */

abstract class BleConnectStatusListener : BluetoothClientListener() {

    abstract fun onConnectStatusChanged(mac: String, status: Int)

    override fun onSyncInvoke(vararg args: Any?) {
        val mac = args[0] as String
        val status = args[1] as Int
        onConnectStatusChanged(mac, status)
    }
}
