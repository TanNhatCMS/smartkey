package com.inuker.bluetooth.library.connect.request

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic

import com.inuker.bluetooth.library.Code
import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.connect.listener.ReadCharacterListener
import com.inuker.bluetooth.library.connect.response.BleGeneralResponse

import java.util.UUID


class BleReadRequest(service: UUID, character: UUID, response: BleGeneralResponse?) : BleRequest(response), ReadCharacterListener {

    private val mServiceUUID: UUID = service
    private val mCharacterUUID: UUID = character

    override fun processRequest() {
        when (getCurrentStatus()) {
            Constants.STATUS_DEVICE_DISCONNECTED -> onRequestCompleted(Code.REQUEST_FAILED)

            Constants.STATUS_DEVICE_CONNECTED -> startRead()

            Constants.STATUS_DEVICE_SERVICE_READY -> startRead()

            else -> onRequestCompleted(Code.REQUEST_FAILED)
        }
    }

    private fun startRead() {
        if (!readCharacteristic(mServiceUUID, mCharacterUUID)) {
            onRequestCompleted(Code.REQUEST_FAILED)
        } else {
            startRequestTiming()
        }
    }

    override fun onCharacteristicRead(characteristic: BluetoothGattCharacteristic, status: Int, value: ByteArray) {
        stopRequestTiming()

        if (status == BluetoothGatt.GATT_SUCCESS) {
            putByteArray(Constants.EXTRA_BYTE_VALUE, value)
            onRequestCompleted(Code.REQUEST_SUCCESS)
        } else {
            onRequestCompleted(Code.REQUEST_FAILED)
        }
    }
}
