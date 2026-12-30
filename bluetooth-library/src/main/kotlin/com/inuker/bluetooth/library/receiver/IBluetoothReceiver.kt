package com.inuker.bluetooth.library.receiver

import com.inuker.bluetooth.library.receiver.listener.BluetoothReceiverListener

/**
 * Created by dingjikerbo on 2016-11-25.
 */

interface IBluetoothReceiver {

    fun register(listener: BluetoothReceiverListener)
}
