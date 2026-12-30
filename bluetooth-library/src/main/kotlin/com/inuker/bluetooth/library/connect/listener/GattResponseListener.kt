package com.inuker.bluetooth.library.connect.listener

/**
 * Created by dingjikerbo on 16/8/25.
 */
interface GattResponseListener {

    fun onConnectStatusChanged(connectedOrDisconnected: Boolean)

    companion object {
        const val GATT_RESP_SERVICE_DISCOVER = 1

        const val GATT_RESP_CHARACTER_READ = 2

        const val GATT_RESP_CHARACTER_WRITE = 3

        const val GATT_RESP_DESCRIPTOR_WRITE = 4

        const val GATT_RESP_READ_RSSI = 5

        const val GATT_RESP_DISCONNECT = 6
    }
}
