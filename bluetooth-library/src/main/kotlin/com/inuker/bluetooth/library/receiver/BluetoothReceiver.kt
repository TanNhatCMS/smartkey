package com.inuker.bluetooth.library.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.text.TextUtils

import com.inuker.bluetooth.library.receiver.listener.BluetoothReceiverListener
import com.inuker.bluetooth.library.utils.BluetoothLog
import com.inuker.bluetooth.library.utils.BluetoothUtils

import java.util.LinkedList

/**
 * Created by dingjikerbo on 2016-11-25.
 */

class BluetoothReceiver private constructor() : BroadcastReceiver(), IBluetoothReceiver, Handler.Callback {

    private val mListeners: HashMap<String, MutableList<BluetoothReceiverListener>> = HashMap()

    private val mDispatcher: IReceiverDispatcher = object : IReceiverDispatcher {
        override fun getListeners(clazz: Class<*>): List<BluetoothReceiverListener>? {
            return mListeners[clazz.simpleName]
        }
    }

    private val RECEIVERS: Array<AbsBluetoothReceiver> = arrayOf(
            BluetoothStateReceiver.newInstance(mDispatcher),
            BluetoothBondReceiver.newInstance(mDispatcher),
            BleConnectStatusChangeReceiver.newInstance(mDispatcher),
            BleCharacterChangeReceiver.newInstance(mDispatcher)
    )

    private val mHandler: Handler = Handler(Looper.getMainLooper(), this)

    init {
        BluetoothUtils.registerReceiver(this, getIntentFilter())
    }

    private fun getIntentFilter(): IntentFilter {
        val filter = IntentFilter()
        for (receiver in RECEIVERS) {
            val actions = receiver.getActions()
            for (action in actions) {
                filter.addAction(action)
            }
        }
        return filter
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) {
            return
        }

        val action = intent.action

        if (TextUtils.isEmpty(action)) {
            return
        }

        BluetoothLog.v(String.format("BluetoothReceiver onReceive: %s", action))

        for (receiver in RECEIVERS) {
            if (!receiver.containsAction(action)) {
                continue
            }

            if (receiver.onReceive(context, intent)) {
                return
            }
        }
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
                        mReceiver = BluetoothReceiver()
                    }
                }
            }
            return mReceiver!!
        }
    }
}
