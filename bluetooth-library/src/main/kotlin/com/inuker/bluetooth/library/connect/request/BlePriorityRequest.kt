package com.inuker.bluetooth.library.connect.request

import com.inuker.bluetooth.library.Code
import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.connect.response.BleGeneralResponse

class BlePriorityRequest(priority: Int, response: BleGeneralResponse?) : BleRequest(response) {

    private val priority: Int = priority

    override fun processRequest() {
        when (getCurrentStatus()) {

            Constants.STATUS_DEVICE_CONNECTED,
            Constants.STATUS_DEVICE_SERVICE_READY -> requestConnectionPriority()

            else -> // Constants.STATUS_DEVICE_DISCONNECTED or Others
                onRequestCompleted(Code.REQUEST_FAILED)
        }
    }

    private fun requestConnectionPriority() {
        if (!requestConnectionPriority(priority)) {
            onRequestCompleted(Code.REQUEST_FAILED)
        } else {
            onRequestCompleted(Code.REQUEST_SUCCESS)
        }
    }
}
