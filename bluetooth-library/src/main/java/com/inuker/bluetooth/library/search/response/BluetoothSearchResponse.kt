package com.inuker.bluetooth.library.search.response

import com.inuker.bluetooth.library.search.SearchResult

interface BluetoothSearchResponse {
    fun onSearchStarted()

    fun onDeviceFounded(device: SearchResult)

    fun onSearchStopped()

    fun onSearchCanceled()
}
