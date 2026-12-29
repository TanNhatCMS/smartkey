package com.inuker.bluetooth.library.connect.request

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattDescriptor

import com.inuker.bluetooth.library.Code
import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.connect.listener.WriteDescriptorListener
import com.inuker.bluetooth.library.connect.response.BleGeneralResponse

import java.util.UUID

/**
 * Created by dingjikerbo on 2015/11/10.
 */
class BleUnnotifyRequest(service: UUID, character: UUID, response: BleGeneralResponse?) : BleRequest(response), WriteDescriptorListener {

    private val mServiceUUID: UUID = service
    private val mCharacterUUID: UUID = character

    override fun processRequest() {
        when (getCurrentStatus()) {
            Constants.STATUS_DEVICE_DISCONNECTED -> onRequestCompleted(Code.REQUEST_FAILED)

            Constants.STATUS_DEVICE_CONNECTED -> closeNotify()

            Constants.STATUS_DEVICE_SERVICE_READY -> closeNotify()

            else -> onRequestCompleted(Code.REQUEST_FAILED)
        }
    }

    private fun closeNotify() {
        if (!setCharacteristicNotification(mServiceUUID, mCharacterUUID, false)) {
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
