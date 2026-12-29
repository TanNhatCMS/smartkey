package com.inuker.bluetooth.library.connect.listener

/**
 * Created by dingjikerbo on 2016/8/25.
 */
interface ReadRssiListener : GattResponseListener {
    fun onReadRemoteRssi(rssi: Int, status: Int)
}
