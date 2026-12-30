package com.inuker.bluetooth.library.connect.response

import java.util.UUID

/**
 * Created by dingjikerbo on 2016/8/28.
 */
interface BleNotifyResponse : BleResponse {

    fun onNotify(service: UUID, character: UUID, value: ByteArray)
}
