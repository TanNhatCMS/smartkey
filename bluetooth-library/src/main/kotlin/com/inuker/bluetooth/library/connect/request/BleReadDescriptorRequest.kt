package com.inuker.bluetooth.library.connect.request

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattDescriptor

import com.inuker.bluetooth.library.Code
import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.connect.listener.ReadDescriptorListener
import com.inuker.bluetooth.library.connect.response.BleGeneralResponse

import java.util.UUID

/**
 * Created by dingjikerbo on 2016/11/28.
 */

class BleReadDescriptorRequest(service: UUID, character: UUID, descriptor: UUID, response: BleGeneralResponse?) : BleRequest(response), ReadDescriptorListener {

    private val mServiceUUID: UUID = service
    private val mCharacterUUID: UUID = character
    private val mDescriptorUUID: UUID = descriptor

    override fun processRequest() {
        when (getCurrentStatus()) {
            Constants.STATUS_DEVICE_DISCONNECTED -> onRequestCompleted(Code.REQUEST_FAILED)

            Constants.STATUS_DEVICE_CONNECTED -> startRead()

            Constants.STATUS_DEVICE_SERVICE_READY -> startRead()

            else -> onRequestCompleted(Code.REQUEST_FAILED)
        }
    }

    private fun startRead() {
        if (!readDescriptor(mServiceUUID, mCharacterUUID, mDescriptorUUID)) {
            onRequestCompleted(Code.REQUEST_FAILED)
        } else {
            startRequestTiming()
        }
    }

    override fun onDescriptorRead(descriptor: BluetoothGattDescriptor, status: Int, value: ByteArray) {
        stopRequestTiming()

        if (status == BluetoothGatt.GATT_SUCCESS) {
            putByteArray(Constants.EXTRA_BYTE_VALUE, value)
            onRequestCompleted(Code.REQUEST_SUCCESS)
        } else {
            onRequestCompleted(Code.REQUEST_FAILED)
        }
    }
}
