package com.inuker.bluetooth.library.receiver.listener

import com.inuker.bluetooth.library.BluetoothClientImpl
import com.inuker.bluetooth.library.Constants

/**
 * Created by dingjikerbo on 2016-11-25.
 */

abstract class BluetoothStateChangeListener : BluetoothReceiverListener() {

    protected abstract fun onBluetoothStateChanged(prevState: Int, curState: Int)

    override fun onInvoke(vararg args: Any?) {
        val prevState = args[0] as Int
        val curState = args[1] as Int

        if (curState == Constants.STATE_OFF || curState == Constants.STATE_TURNING_OFF) {
            BluetoothClientImpl.getInstance(null).stopSearch()
        }

        onBluetoothStateChanged(prevState, curState)
    }

    override fun getName(): String {
        return BluetoothStateChangeListener::class.java.simpleName
    }
}
