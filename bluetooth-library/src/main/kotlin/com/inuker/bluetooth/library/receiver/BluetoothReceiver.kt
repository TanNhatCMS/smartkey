package com.inuker.bluetooth.library.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.Message
import androidx.core.content.ContextCompat

import com.inuker.bluetooth.library.receiver.listener.BluetoothReceiverListener
import com.inuker.bluetooth.library.utils.BluetoothLog
import com.inuker.bluetooth.library.utils.BluetoothUtils

import java.util.LinkedList

/**
 * Created by dingjikerbo on 2016-11-25.
 */

class BluetoothReceiver internal constructor(context: Context) : IBluetoothReceiver, Handler.Callback {

    private val mListeners: HashMap<String, MutableList<BluetoothReceiverListener>> = HashMap()

    private val mDispatcher: IReceiverDispatcher = object : IReceiverDispatcher {
        override fun getListeners(clazz: Class<*>): List<BluetoothReceiverListener>? {
            return mListeners[clazz.simpleName]
        }
    }

    private val systemReceivers: Array<AbsBluetoothReceiver> = arrayOf(
            BluetoothStateReceiver.newInstance(mDispatcher),
            BluetoothBondReceiver.newInstance(mDispatcher)
    )

    private val internalReceivers: Array<AbsBluetoothReceiver> = arrayOf(
            BleConnectStatusChangeReceiver.newInstance(mDispatcher),
            BleCharacterChangeReceiver.newInstance(mDispatcher)
    )

    private val mHandler: Handler = Handler(Looper.getMainLooper(), this)

    init {
        // Keep the two channels physically separate: the privileged Bluetooth process
        // needs EXPORTED for its protected system actions, while library data must be private.
        registerChannel(context, systemReceivers, ContextCompat.RECEIVER_EXPORTED)
        registerChannel(context, internalReceivers, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun registerChannel(context: Context, receivers: Array<AbsBluetoothReceiver>, flags: Int) {
        val filter = IntentFilter()
        for (receiver in receivers) {
            for (action in receiver.getActions()) {
                filter.addAction(action)
            }
        }
        ContextCompat.registerReceiver(context, object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent?) {
                if (intent == null) return
                val action = intent.action ?: return

                BluetoothLog.v(String.format("BluetoothReceiver onReceive: %s", action))
                for (receiver in receivers) {
                    if (receiver.containsAction(action) && receiver.onReceive(context, intent)) {
                        return
                    }
                }
            }
        }, filter, flags)
    }

    override fun register(listener: BluetoothReceiverListener) {
        mHandler.obtainMessage(MSG_REGISTER, listener).sendToTarget()
    }

    private fun registerInner(listener: BluetoothReceiverListener?) {
        if (listener != null) {
            var listeners = mListeners[listener.getName()]
            if (listeners == null) {
                listeners = LinkedList()
                mListeners[listener.getName()] = listeners
            }
            listeners.add(listener)
        }
    }

    override fun handleMessage(msg: Message): Boolean {
        if (msg.what == MSG_REGISTER) {
            registerInner(msg.obj as BluetoothReceiverListener?)
        }
        return true
    }

    companion object {

        private const val MSG_REGISTER = 1

        @Volatile
        private var mReceiver: IBluetoothReceiver? = null

        @JvmStatic
        fun getInstance(): IBluetoothReceiver {
            if (mReceiver == null) {
                synchronized(BluetoothReceiver::class.java) {
                    if (mReceiver == null) {
                        mReceiver = BluetoothReceiver(requireNotNull(BluetoothUtils.getContext()))
                    }
                }
            }
            return mReceiver!!
        }
    }
}
