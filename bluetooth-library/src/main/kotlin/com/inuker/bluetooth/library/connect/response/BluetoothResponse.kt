package com.inuker.bluetooth.library.connect.response

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message

import com.inuker.bluetooth.library.IResponse

/**
 * Created by dingjikerbo on 2015/12/31.
 */
abstract class BluetoothResponse protected constructor() : IResponse.Stub(), Handler.Callback {

    protected abstract fun onAsyncResponse(code: Int, data: Bundle)

    private val mHandler: Handler

    init {
        if (Looper.myLooper() == null) {
            throw RuntimeException()
        }
        mHandler = Handler(Looper.myLooper()!!, this)
    }

    override fun onResponse(code: Int, data: Bundle?) {
        mHandler.obtainMessage(MSG_RESPONSE, code, 0, data).sendToTarget()
    }

    override fun handleMessage(msg: Message): Boolean {
        if (msg.what == MSG_RESPONSE) {
            onAsyncResponse(msg.arg1, msg.obj as Bundle)
        }
        return true
    }

    companion object {
        private const val MSG_RESPONSE = 1
    }
}
