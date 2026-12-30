package com.inuker.bluetooth.library.connect.listener

import android.bluetooth.BluetoothGattDescriptor

/**
 * Created by dingjikerbo on 2016/8/25.
 */
interface ReadDescriptorListener : GattResponseListener {

    fun onDescriptorRead(descriptor: BluetoothGattDescriptor, status: Int, value: ByteArray)
}
