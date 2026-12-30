package com.inuker.bluetooth.library.connect.request

import android.bluetooth.BluetoothGatt

import com.inuker.bluetooth.library.Code
import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.connect.listener.ReadRssiListener
import com.inuker.bluetooth.library.connect.response.BleGeneralResponse

/**
 * Created by dingjikerbo on 2015/12/23.
 */
class BleReadRssiRequest(response: BleGeneralResponse?) : BleRequest(response), ReadRssiListener {

    override fun processRequest() {
        when (getCurrentStatus()) {
            Constants.STATUS_DEVICE_DISCONNECTED -> onRequestCompleted(Code.REQUEST_FAILED)

            Constants.STATUS_DEVICE_CONNECTED -> startReadRssi()

            Constants.STATUS_DEVICE_SERVICE_READY -> startReadRssi()

            else -> onRequestCompleted(Code.REQUEST_FAILED)
        }
    }

    private fun startReadRssi() {
        if (!readRemoteRssi()) {
            onRequestCompleted(Code.REQUEST_FAILED)
        } else {
            startRequestTiming()
        }
    }

    override fun onReadRemoteRssi(rssi: Int, status: Int) {
        stopRequestTiming()

        if (status == BluetoothGatt.GATT_SUCCESS) {
            putIntExtra(Constants.EXTRA_RSSI, rssi)
            onRequestCompleted(Code.REQUEST_SUCCESS)
        } else {
            onRequestCompleted(Code.REQUEST_FAILED)
        }
    }
}
