package com.inuker.bluetooth.library.search

import android.os.Bundle

import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.connect.response.BleGeneralResponse
import com.inuker.bluetooth.library.search.response.BluetoothSearchResponse

/**
 * Created by dingjikenbo on 2016/8/28.
 */
class BluetoothSearchManager {

    companion object {
        @JvmStatic
        fun search(request: SearchRequest?, response: BleGeneralResponse) {
            val requestWrapper = BluetoothSearchRequest(request!!)
            BluetoothSearchHelper.getInstance()
                .startSearch(requestWrapper, object : BluetoothSearchResponse {
                    override fun onSearchStarted() {
                        response.onResponse(Constants.SEARCH_START, null)
                    }

                    override fun onDeviceFounded(device: SearchResult) {
                        val bundle = Bundle()
                        bundle.putParcelable(Constants.EXTRA_SEARCH_RESULT, device)
                        response.onResponse(Constants.DEVICE_FOUND, bundle)
                    }

                    override fun onSearchStopped() {
                        response.onResponse(Constants.SEARCH_STOP, null)
                    }

                    override fun onSearchCanceled() {
                        response.onResponse(Constants.SEARCH_CANCEL, null)
                    }
                })
        }

        @JvmStatic
        fun stopSearch() {
            BluetoothSearchHelper.getInstance().stopSearch()
        }
    }
}
