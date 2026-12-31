package com.inuker.bluetooth.library.connect.response

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor

import com.inuker.bluetooth.library.connect.listener.IBluetoothGattResponse

/**
 * Created by dingjikerbo on 2016/8/25.
 */
class BluetoothGattResponse(
    private val response: IBluetoothGattResponse,
    private val dispatch: (BluetoothGatt, () -> Unit) -> Unit
) : BluetoothGattCallback() {

    override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
        dispatch(gatt) { response.onConnectionStateChange(status, newState) }
    }

    override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
        dispatch(gatt) { response.onServicesDiscovered(status) }
    }

    @Deprecated("Callback cũ cho API < 33", ReplaceWith("onCharacteristicRead(gatt, characteristic, value, status)"))
    @Suppress("DEPRECATION")
    override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
        val bytes = characteristic.value?.copyOf() ?: byteArrayOf()
        dispatch(gatt) { response.onCharacteristicRead(characteristic, status, bytes) }
    }

    // API 33+ truyền thẳng value, không dùng characteristic.value (đã deprecated).
    override fun onCharacteristicRead(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
        status: Int
    ) {
        val bytes = value.copyOf()
        dispatch(gatt) { response.onCharacteristicRead(characteristic, status, bytes) }
    }

    @Suppress("DEPRECATION")
    override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
        val bytes = characteristic.value?.copyOf() ?: byteArrayOf()
        dispatch(gatt) { response.onCharacteristicWrite(characteristic, status, bytes) }
    }

    @Deprecated("Callback cũ cho API < 33", ReplaceWith("onCharacteristicChanged(gatt, characteristic, value)"))
    @Suppress("DEPRECATION")
    override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
        val bytes = characteristic.value?.copyOf() ?: byteArrayOf()
        dispatch(gatt) { response.onCharacteristicChanged(characteristic, bytes) }
    }

    override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
        val bytes = value.copyOf()
        dispatch(gatt) { response.onCharacteristicChanged(characteristic, bytes) }
    }

    override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
        dispatch(gatt) { response.onDescriptorWrite(descriptor, status) }
    }

    @Deprecated("Callback cũ cho API < 33", ReplaceWith("onDescriptorRead(gatt, descriptor, status, value)"))
    @Suppress("DEPRECATION")
    override fun onDescriptorRead(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
        val bytes = descriptor.value?.copyOf() ?: byteArrayOf()
        dispatch(gatt) { response.onDescriptorRead(descriptor, status, bytes) }
    }

    override fun onDescriptorRead(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int, value: ByteArray) {
        val bytes = value.copyOf()
        dispatch(gatt) { response.onDescriptorRead(descriptor, status, bytes) }
    }

    override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
        dispatch(gatt) { response.onReadRemoteRssi(rssi, status) }
    }

    override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
        dispatch(gatt) { response.onMtuChanged(mtu, status) }
    }
}
