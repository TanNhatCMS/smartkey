package com.inuker.bluetooth.library.receiver

import android.content.Context
import android.content.Intent

import androidx.core.content.IntentCompat
import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.receiver.listener.BleCharacterChangeListener

import java.util.Arrays
import java.util.UUID

/**
 * Created by dingjikerbo on 16/11/26.
 */

class BleCharacterChangeReceiver protected constructor(dispatcher: IReceiverDispatcher) : AbsBluetoothReceiver(dispatcher) {

    internal override fun getActions(): List<String> {
        return Arrays.asList(*ACTIONS)
    }

    internal override fun onReceive(context: Context, intent: Intent): Boolean {
        val mac = intent.getStringExtra(Constants.EXTRA_MAC)
        val service = IntentCompat.getSerializableExtra(intent, Constants.EXTRA_SERVICE_UUID, UUID::class.java)
        val character = IntentCompat.getSerializableExtra(intent, Constants.EXTRA_CHARACTER_UUID, UUID::class.java)
        val value = intent.getByteArrayExtra(Constants.EXTRA_BYTE_VALUE)
        onCharacterChanged(mac, service, character, value)
        return true
    }

    private fun onCharacterChanged(mac: String?, service: UUID?, character: UUID?, value: ByteArray?) {
        val listeners = getListeners(BleCharacterChangeListener::class.java)
        for (listener in listeners) {
            listener.invoke(mac, service, character, value)
        }
    }

    companion object {

        private val ACTIONS = arrayOf(
                Constants.ACTION_CHARACTER_CHANGED
        )

        @JvmStatic
        fun newInstance(dispatcher: IReceiverDispatcher): BleCharacterChangeReceiver {
            return BleCharacterChangeReceiver(dispatcher)
        }
    }
}
