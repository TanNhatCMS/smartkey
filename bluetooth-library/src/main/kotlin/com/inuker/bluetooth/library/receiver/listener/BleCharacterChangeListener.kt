package com.inuker.bluetooth.library.receiver.listener

import java.util.UUID

/**
 * Created by dingjikerbo on 16/11/26.
 */

abstract class BleCharacterChangeListener : BluetoothReceiverListener() {

    protected abstract fun onCharacterChanged(mac: String?, service: UUID, character: UUID, value: ByteArray)

    override fun onInvoke(vararg args: Any?) {
        val mac = args[0] as String?
        val service = args[1] as UUID
        val character = args[2] as UUID
        val value = args[3] as ByteArray
        onCharacterChanged(mac, service, character, value)
    }

    override fun getName(): String {
        return BleCharacterChangeListener::class.java.simpleName
    }
}
