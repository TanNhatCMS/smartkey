package com.inuker.bluetooth.library.connect.request

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic

import com.inuker.bluetooth.library.Code
import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.connect.listener.WriteCharacterListener
import com.inuker.bluetooth.library.connect.response.BleGeneralResponse

import java.util.UUID

class BleWriteNoRspRequest(service: UUID, character: UUID, bytes: ByteArray?, response: BleGeneralResponse?) : BleRequest(response), WriteCharacterListener {

    private val mServiceUUID: UUID = service
    private val mCharacterUUID: UUID = character
    private val mBytes: ByteArray? = bytes

    override fun processRequest() {
        when (getCurrentStatus()) {
            Constants.STATUS_DEVICE_DISCONNECTED -> onRequestCompleted(Code.REQUEST_FAILED)

            Constants.STATUS_DEVICE_CONNECTED -> startWrite()

            Constants.STATUS_DEVICE_SERVICE_READY -> startWrite()

            else -> onRequestCompleted(Code.REQUEST_FAILED)
        }
    }

    private fun startWrite() {
        if (!writeCharacteristicWithNoRsp(mServiceUUID, mCharacterUUID, mBytes)) {
            onRequestCompleted(Code.REQUEST_FAILED)
        } else {
            startRequestTiming()
        }
    }

    override fun onCharacteristicWrite(characteristic: BluetoothGattCharacteristic, status: Int, value: ByteArray) {
        stopRequestTiming()

        if (status == BluetoothGatt.GATT_SUCCESS) {
            onRequestCompleted(Code.REQUEST_SUCCESS)
        } else {
            onRequestCompleted(Code.REQUEST_FAILED)
        }
    }
}
