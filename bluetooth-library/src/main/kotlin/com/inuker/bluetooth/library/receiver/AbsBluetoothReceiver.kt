package com.inuker.bluetooth.library.receiver

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper

import com.inuker.bluetooth.library.BluetoothContext
import com.inuker.bluetooth.library.receiver.listener.BluetoothReceiverListener

import java.util.Collections

/**
 * Created by dingjikerbo on 2016-11-25.
 */

abstract class AbsBluetoothReceiver protected constructor(dispatcher: IReceiverDispatcher) {

    protected var mContext: Context? = BluetoothContext.get()

    protected var mHandler: Handler = Handler(Looper.getMainLooper())

    protected var mDispatcher: IReceiverDispatcher = dispatcher

    internal fun containsAction(action: String?): Boolean {
        return !action.isNullOrEmpty() && getActions().contains(action)
    }

    protected fun getListeners(clazz: Class<*>): List<BluetoothReceiverListener> {
        val listeners = mDispatcher.getListeners(clazz)
        return listeners ?: Collections.emptyList()
    }

    internal abstract fun getActions(): List<String>

    internal abstract fun onReceive(context: Context, intent: Intent): Boolean
}
