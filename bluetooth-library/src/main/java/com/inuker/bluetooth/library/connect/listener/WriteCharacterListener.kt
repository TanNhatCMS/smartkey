package com.inuker.bluetooth.library.connect.listener

import android.bluetooth.BluetoothGattCharacteristic

/**
 * Created by dingjikerbo on 2016/8/25.
 */
interface WriteCharacterListener : GattResponseListener {
    fun onCharacteristicWrite(characteristic: BluetoothGattCharacteristic, status: Int, value: ByteArray)
}
