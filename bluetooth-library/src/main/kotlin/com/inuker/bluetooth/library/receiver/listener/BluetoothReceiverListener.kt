package com.inuker.bluetooth.library.receiver.listener

/**
 * Created by dingjikerbo on 17/1/14.
 */

abstract class BluetoothReceiverListener : AbsBluetoothListener() {

    abstract fun getName(): String

    final override fun onSyncInvoke(vararg args: Any?) {
        throw UnsupportedOperationException()
    }
}
