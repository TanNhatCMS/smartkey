package com.inuker.bluetooth.library.search.response

import com.inuker.bluetooth.library.search.SearchResult

/**
 * Created by dingjikenbo on 2016/9/1.
 */
interface SearchResponse {

    fun onSearchStarted()

    fun onDeviceFounded(device: SearchResult)

    fun onSearchStopped()

    fun onSearchCanceled()
}
