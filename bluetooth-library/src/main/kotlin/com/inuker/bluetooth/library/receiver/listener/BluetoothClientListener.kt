package com.inuker.bluetooth.library.receiver.listener

/**
 * Created by dingjikerbo on 17/1/14.
 */

abstract class BluetoothClientListener : AbsBluetoothListener() {

    final override fun onInvoke(vararg args: Any?) {
        throw UnsupportedOperationException()
    }
}
