package com.inuker.bluetooth.library.search

import com.inuker.bluetooth.library.search.response.BluetoothSearchResponse

/**
 * Created by dingjikenbo on 2016/8/28.
 */
interface IBluetoothSearchHelper {

    fun startSearch(request: BluetoothSearchRequest, response: BluetoothSearchResponse)

    fun stopSearch()
}
