package com.inuker.bluetooth.library.receiver.listener

import android.os.Handler
import android.os.Looper
import android.os.Message

/**
 * Created by dingjikerbo on 17/1/14.
 */

abstract class AbsBluetoothListener : Handler.Callback {

    private val mHandler: Handler
    private val mSyncHandler: Handler

    init {
        if (Looper.myLooper() == null) {
            throw IllegalStateException()
        }
        mHandler = Handler(Looper.myLooper()!!, this)
        mSyncHandler = Handler(Looper.getMainLooper(), this)
    }

    @Suppress("UNCHECKED_CAST")
    override fun handleMessage(msg: Message): Boolean {
        val args = msg.obj as Array<Any?>
        when (msg.what) {
            MSG_INVOKE -> onInvoke(*args)
            MSG_SYNC_INVOKE -> onSyncInvoke(*args)
        }

        return true
    }

    fun invoke(vararg args: Any?) {
        mHandler.obtainMessage(MSG_INVOKE, args).sendToTarget()
    }

    fun invokeSync(vararg args: Any?) {
        mSyncHandler.obtainMessage(MSG_SYNC_INVOKE, args).sendToTarget()
    }

    abstract fun onInvoke(vararg args: Any?)

    abstract fun onSyncInvoke(vararg args: Any?)

    companion object {

        private const val MSG_INVOKE = 1
        private const val MSG_SYNC_INVOKE = 2
    }
}
