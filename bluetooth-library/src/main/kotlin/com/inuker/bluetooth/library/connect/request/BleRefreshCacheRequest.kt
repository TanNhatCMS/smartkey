package com.inuker.bluetooth.library.connect.request

import com.inuker.bluetooth.library.Code
import com.inuker.bluetooth.library.connect.response.BleGeneralResponse

/**
 * Created by liwentian on 2017/2/15.
 */

class BleRefreshCacheRequest(response: BleGeneralResponse?) : BleRequest(response) {

    override fun processRequest() {
        refreshDeviceCache()

        mHandler.postDelayed({ onRequestCompleted(Code.REQUEST_SUCCESS) }, 3000)
    }
}
