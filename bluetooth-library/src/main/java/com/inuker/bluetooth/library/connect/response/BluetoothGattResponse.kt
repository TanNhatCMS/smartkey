package com.inuker.bluetooth.library.connect.response

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor

import com.inuker.bluetooth.library.connect.listener.IBluetoothGattResponse

/**
 * Created by dingjikerbo on 2016/8/25.
 */
class BluetoothGattResponse(private val response: IBluetoothGattResponse) : BluetoothGattCallback() {

    override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
        response.onConnectionStateChange(status, newState)
    }

    override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
        response.onServicesDiscovered(status)
    }

    @Deprecated("Callback cũ cho API < 33", ReplaceWith("onCharacteristicRead(gatt, characteristic, value, status)"))
    @Suppress("DEPRECATION")
    override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
        response.onCharacteristicRead(characteristic, status, characteristic.value)
    }

    // API 33+ truyền thẳng value, không dùng characteristic.value (đã deprecated).
    override fun onCharacteristicRead(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
        status: Int
    ) {
        response.onCharacteristicRead(characteristic, status, value)
    }

    @Suppress("DEPRECATION")
    override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
        response.onCharacteristicWrite(characteristic, status, characteristic.value)
    }

    @Deprecated("Callback cũ cho API < 33", ReplaceWith("onCharacteristicChanged(gatt, characteristic, value)"))
    @Suppress("DEPRECATION")
    override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
        response.onCharacteristicChanged(characteristic, characteristic.value)
    }

    override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
        response.onCharacteristicChanged(characteristic, value)
    }

    override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
        response.onDescriptorWrite(descriptor, status)
    }

    @Deprecated("Callback cũ cho API < 33", ReplaceWith("onDescriptorRead(gatt, descriptor, status, value)"))
    @Suppress("DEPRECATION")
    override fun onDescriptorRead(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
        response.onDescriptorRead(descriptor, status, descriptor.value)
    }

    override fun onDescriptorRead(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int, value: ByteArray) {
        response.onDescriptorRead(descriptor, status, value)
    }

    override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
        response.onReadRemoteRssi(rssi, status)
    }

    override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
        response.onMtuChanged(mtu, status)
    }
}
