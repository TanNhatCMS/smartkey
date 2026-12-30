package com.inuker.bluetooth.library.receiver

import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.Intent

import androidx.core.content.IntentCompat
import com.inuker.bluetooth.library.receiver.listener.BluetoothBondStateChangeListener

import java.util.Arrays

/**
 * Created by liwentian on 2017/1/13.
 */

class BluetoothBondReceiver protected constructor(dispatcher: IReceiverDispatcher) : AbsBluetoothReceiver(dispatcher) {

    internal override fun getActions(): List<String> {
        return Arrays.asList(*ACTIONS)
    }

    internal override fun onReceive(context: Context, intent: Intent): Boolean {
        val device: BluetoothDevice? = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        val state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1)
        if (device != null) {
            onBondStateChanged(device.getAddress(), state)
        }
        return true
    }

    private fun onBondStateChanged(mac: String, bondState: Int) {
        val listeners = getListeners(BluetoothBondStateChangeListener::class.java)
        for (listener in listeners) {
            listener.invoke(mac, bondState)
        }
    }

    companion object {

        private val ACTIONS = arrayOf(
                BluetoothDevice.ACTION_BOND_STATE_CHANGED
        )

        @JvmStatic
        fun newInstance(dispatcher: IReceiverDispatcher): BluetoothBondReceiver {
            return BluetoothBondReceiver(dispatcher)
        }
    }
}
