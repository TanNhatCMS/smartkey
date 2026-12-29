package com.inuker.bluetooth.library.connect.response

/**
 * Created by dingjikerbo on 2016/8/28.
 */
fun interface BleTResponse<T> {
    fun onResponse(code: Int, data: T?)
}
