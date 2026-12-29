package com.inuker.bluetooth.library.receiver

import com.inuker.bluetooth.library.receiver.listener.BluetoothReceiverListener

/**
 * Created by dingjikerbo on 16-11-26.
 */

interface IReceiverDispatcher {

    fun getListeners(clazz: Class<*>): List<BluetoothReceiverListener>?
}
