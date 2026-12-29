package com.inuker.bluetooth.library.receiver

import android.content.Context
import android.content.Intent

import com.inuker.bluetooth.library.Constants
import com.inuker.bluetooth.library.receiver.listener.BleConnectStatusChangeListener
import com.inuker.bluetooth.library.utils.BluetoothLog

import java.util.Arrays

/**
 * Created by dingjikerbo on 16/11/26.
 */

class BleConnectStatusChangeReceiver protected constructor(dispatcher: IReceiverDispatcher) : AbsBluetoothReceiver(dispatcher) {

    internal override fun getActions(): List<String> {
        return Arrays.asList(*ACTIONS)
    }

    internal override fun onReceive(context: Context, intent: Intent): Boolean {
        val mac = intent.getStringExtra(Constants.EXTRA_MAC)
        val status = intent.getIntExtra(Constants.EXTRA_STATUS, 0)

        BluetoothLog.v(String.format("onConnectStatusChanged for %s, status = %d", mac, status))
        onConnectStatusChanged(mac, status)
        return true
    }

    private fun onConnectStatusChanged(mac: String?, status: Int) {
        val listeners = getListeners(BleConnectStatusChangeListener::class.java)
        for (listener in listeners) {
            listener.invoke(mac, status)
        }
    }

    companion object {

        private val ACTIONS = arrayOf(
                Constants.ACTION_CONNECT_STATUS_CHANGED
        )

        @JvmStatic
        fun newInstance(dispatcher: IReceiverDispatcher): BleConnectStatusChangeReceiver {
            return BleConnectStatusChangeReceiver(dispatcher)
        }
    }
}
