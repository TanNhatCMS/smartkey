package com.inuker.bluetooth.library.receiver

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent

import com.inuker.bluetooth.library.receiver.listener.BluetoothStateChangeListener
import com.inuker.bluetooth.library.utils.BluetoothLog

import java.util.Arrays

/**
 * Created by dingjikerbo on 2016-11-25.
 */

class BluetoothStateReceiver protected constructor(dispatcher: IReceiverDispatcher) : AbsBluetoothReceiver(dispatcher) {

    internal override fun getActions(): List<String> {
        return Arrays.asList(*ACTIONS)
    }

    public override fun onReceive(context: Context, intent: Intent): Boolean {
        val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0)
        val previousState = intent.getIntExtra(BluetoothAdapter.EXTRA_PREVIOUS_STATE, 0)

        BluetoothLog.v(String.format("state changed: %s -> %s",
                getStateString(previousState), getStateString(state)))

        onBluetoothStateChanged(previousState, state)
        return true
    }

    private fun onBluetoothStateChanged(previousState: Int, state: Int) {
        val listeners = getListeners(BluetoothStateChangeListener::class.java)
        for (listener in listeners) {
            listener.invoke(previousState, state)
        }
    }

    private fun getStateString(state: Int): String {
        when (state) {
            BluetoothAdapter.STATE_ON -> return "state_on"
            BluetoothAdapter.STATE_OFF -> return "state_off"
            BluetoothAdapter.STATE_TURNING_OFF -> return "state_turning_off"
            BluetoothAdapter.STATE_TURNING_ON -> return "state_turning_on"
            else -> return "unknown"
        }
    }

    companion object {

        private val ACTIONS = arrayOf(
                BluetoothAdapter.ACTION_STATE_CHANGED
        )

        @JvmStatic
        fun newInstance(dispatcher: IReceiverDispatcher): BluetoothStateReceiver {
            return BluetoothStateReceiver(dispatcher)
        }
    }
}
