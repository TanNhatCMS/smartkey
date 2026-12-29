package com.inuker.bluetooth.library

import android.content.Context
import android.os.Handler
import android.os.Looper

/**
 * Created by dingjikenbo on 2016-10-26.
 */
class BluetoothContext {

    companion object {
        private var mContext: Context? = null
        private var mHandler: Handler? = null

        @JvmStatic
        fun set(context: Context?) {
            mContext = context
        }

        @JvmStatic
        fun get(): Context? {
            return mContext
        }

        @JvmStatic
        fun post(runnable: Runnable?) {
            postDelayed(runnable, 0)
        }

        @JvmStatic
        fun postDelayed(runnable: Runnable?, delayInMillis: Long) {
            var handler = mHandler
            if (handler == null) {
                handler = Handler(Looper.getMainLooper())
                mHandler = handler
            }
            if (runnable != null) {
                handler.postDelayed(runnable, delayInMillis)
            }
        }

        @JvmStatic
        fun getCurrentMethodName(): String {
            val e = Thread.currentThread().stackTrace[4]
            return e.methodName
        }
    }
}
