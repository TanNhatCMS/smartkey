package com.inuker.bluetooth.library.connect.listener

import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor

/**
 * Created by dingjikerbo on 2016/8/25.
 */
interface IBluetoothGattResponse {

    fun onConnectionStateChange(status: Int, newState: Int)

    fun onServicesDiscovered(status: Int)

    fun onCharacteristicRead(characteristic: BluetoothGattCharacteristic, status: Int, value: ByteArray)

    fun onCharacteristicWrite(characteristic: BluetoothGattCharacteristic, status: Int, value: ByteArray)

    fun onCharacteristicChanged(characteristic: BluetoothGattCharacteristic, value: ByteArray)

    fun onDescriptorRead(descriptor: BluetoothGattDescriptor, status: Int, value: ByteArray)

    fun onDescriptorWrite(descriptor: BluetoothGattDescriptor, status: Int)

    fun onReadRemoteRssi(rssi: Int, status: Int)

    fun onMtuChanged(mtu: Int, status: Int)
}
