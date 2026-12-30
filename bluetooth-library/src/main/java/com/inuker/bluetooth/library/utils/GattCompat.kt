package com.inuker.bluetooth.library.utils

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.annotation.SuppressLint
import android.bluetooth.BluetoothGattDescriptor
import android.content.Context
import android.os.Build

/**
 * API GATT cũ (writeCharacteristic(characteristic) + setValue) deprecated từ Android 13
 * nhưng vẫn là đường duy nhất cho minSdk 24, nên giữ cả hai nhánh.
 */
object GattCompat {

    @JvmStatic
    @SuppressLint("MissingPermission")
    fun writeCharacteristic(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
        writeType: Int
    ): Boolean {
        return if (Build.VERSION.SDK_INT >= 33) {
            gatt.writeCharacteristic(characteristic, value, writeType) == android.bluetooth.BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            characteristic.writeType = writeType
            @Suppress("DEPRECATION")
            characteristic.setValue(value) && gatt.writeCharacteristic(characteristic)
        }
    }

    @JvmStatic
    @SuppressLint("MissingPermission")
    fun writeDescriptor(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, value: ByteArray): Boolean {
        return if (Build.VERSION.SDK_INT >= 33) {
            gatt.writeDescriptor(descriptor, value) == android.bluetooth.BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            descriptor.setValue(value) && gatt.writeDescriptor(descriptor)
        }
    }

    /** Bundle.getParcelable/getSerializable deprecated từ API 33. */
    @JvmStatic
    fun <T : android.os.Parcelable> getParcelable(bundle: android.os.Bundle, key: String, clazz: Class<T>): T? {
        return androidx.core.os.BundleCompat.getParcelable(bundle, key, clazz)
    }
}
