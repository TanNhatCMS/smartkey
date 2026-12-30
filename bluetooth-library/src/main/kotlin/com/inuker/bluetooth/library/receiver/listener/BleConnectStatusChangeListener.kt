package com.inuker.bluetooth.library.receiver.listener

/**
 * Created by dingjikerbo on 16/11/26.
 */

abstract class BleConnectStatusChangeListener : BluetoothReceiverListener() {

    protected abstract fun onConnectStatusChanged(mac: String?, status: Int)

    override fun onInvoke(vararg args: Any?) {
        val mac = args[0] as String?
        val status = args[1] as Int
        onConnectStatusChanged(mac, status)
    }

    override fun getName(): String {
        return BleConnectStatusChangeListener::class.java.simpleName
    }
}
