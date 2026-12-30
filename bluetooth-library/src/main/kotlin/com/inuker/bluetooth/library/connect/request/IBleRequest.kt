package com.inuker.bluetooth.library.connect.request

import com.inuker.bluetooth.library.connect.IBleConnectDispatcher

/**
 * Created by dingjikerbo on 16/8/25.
 */
interface IBleRequest {

    fun process(dispatcher: IBleConnectDispatcher)

    fun cancel()
}
