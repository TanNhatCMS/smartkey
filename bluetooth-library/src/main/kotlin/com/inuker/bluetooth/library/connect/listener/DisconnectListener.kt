package com.inuker.bluetooth.library.connect.listener

/**
 * Created by dingjikerbo on 2016/9/7.
 */
interface DisconnectListener : GattResponseListener {
    fun onDisconnected()
}
