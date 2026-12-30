package com.inuker.bluetooth.library.connect.listener

/**
 * Created by fuhao on 2017/8/24.
 */

interface RequestMtuListener : GattResponseListener {
    fun onMtuChanged(mtu: Int, status: Int)
}
