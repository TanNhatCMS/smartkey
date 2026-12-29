package com.inuker.bluetooth.library.connect.listener

import android.bluetooth.BluetoothGattDescriptor

/**
 * Created by dingjikerbo on 2016/8/25.
 */
interface WriteDescriptorListener : GattResponseListener {

    fun onDescriptorWrite(descriptor: BluetoothGattDescriptor, status: Int)
}
