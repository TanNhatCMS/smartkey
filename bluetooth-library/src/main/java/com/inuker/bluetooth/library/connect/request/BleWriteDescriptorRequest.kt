package com.inuker.bluetooth.library.connect.request

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattDescriptor

import com.inuker.bluetooth.library.Code
import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.connect.listener.WriteDescriptorListener
import com.inuker.bluetooth.library.connect.response.BleGeneralResponse

import java.util.UUID

/**
 * Created by dingjikerbo on 2016/11/28.
 */

class BleWriteDescriptorRequest(service: UUID, character: UUID, descriptor: UUID, bytes: ByteArray?, response: BleGeneralResponse?) : BleRequest(response), WriteDescriptorListener {

    private val mServiceUUID: UUID = service
    private val mCharacterUUID: UUID = character
    private val mDescriptorUUID: UUID = descriptor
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
        if (!writeDescriptor(mServiceUUID, mCharacterUUID, mDescriptorUUID, mBytes)) {
            onRequestCompleted(Code.REQUEST_FAILED)
        } else {
            startRequestTiming()
        }
    }

    override fun onDescriptorWrite(descriptor: BluetoothGattDescriptor, status: Int) {
        stopRequestTiming()

        if (status == BluetoothGatt.GATT_SUCCESS) {
            onRequestCompleted(Code.REQUEST_SUCCESS)
        } else {
            onRequestCompleted(Code.REQUEST_FAILED)
        }
    }
}
