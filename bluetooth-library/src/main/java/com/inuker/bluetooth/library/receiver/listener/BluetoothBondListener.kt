package com.inuker.bluetooth.library.receiver.listener

/**
 * Created by liwentian on 2017/1/13.
 */

abstract class BluetoothBondListener : BluetoothClientListener() {

    abstract fun onBondStateChanged(mac: String, bondState: Int)

    override fun onSyncInvoke(vararg args: Any?) {
        val mac = args[0] as String
        val bondState = args[1] as Int
        onBondStateChanged(mac, bondState)
    }
}
