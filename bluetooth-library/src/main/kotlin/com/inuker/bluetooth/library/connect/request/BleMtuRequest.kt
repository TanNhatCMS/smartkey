package com.inuker.bluetooth.library.connect.request

import android.bluetooth.BluetoothGatt

import com.inuker.bluetooth.library.Code
import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.connect.listener.RequestMtuListener
import com.inuker.bluetooth.library.connect.response.BleGeneralResponse

/**
 * Created by fuhao on 2017/8/24.
 */

class BleMtuRequest(mtu: Int, response: BleGeneralResponse?) : BleRequest(response), RequestMtuListener {

    private val mMtu: Int = mtu

    override fun processRequest() {
        when (getCurrentStatus()) {
            Constants.STATUS_DEVICE_DISCONNECTED -> onRequestCompleted(Code.REQUEST_FAILED)

            Constants.STATUS_DEVICE_CONNECTED -> requestMtu()

            Constants.STATUS_DEVICE_SERVICE_READY -> requestMtu()

            else -> onRequestCompleted(Code.REQUEST_FAILED)
        }
    }

    private fun requestMtu() {
        if (!requestMtu(mMtu)) {
            onRequestCompleted(Code.REQUEST_FAILED)
        } else {
            startRequestTiming()
        }
    }

    override fun onMtuChanged(mtu: Int, status: Int) {
        stopRequestTiming()

        if (status == BluetoothGatt.GATT_SUCCESS) {
            putIntExtra(Constants.EXTRA_MTU, mtu)
            onRequestCompleted(Code.REQUEST_SUCCESS)
        } else {
            onRequestCompleted(Code.REQUEST_FAILED)
        }
    }
}
