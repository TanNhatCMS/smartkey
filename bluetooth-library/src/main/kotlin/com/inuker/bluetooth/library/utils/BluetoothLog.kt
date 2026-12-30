package com.inuker.bluetooth.library.utils

import android.util.Log
import java.io.PrintWriter
import java.io.StringWriter
import java.io.Writer

/**
 * Created by dingjikerbo on 2015-12-16.
 */
class BluetoothLog {

    companion object {

        @JvmField
        @Volatile
        var isShowLog = true

        private const val LOG_TAG = "miio-bluetooth"

        @JvmStatic
        fun i(msg: String?) {
            if (isShowLog) Log.i(LOG_TAG, msg ?: "null")
        }

        @JvmStatic
        fun e(msg: String?) {
            if (isShowLog) Log.e(LOG_TAG, msg ?: "null")
        }

        @JvmStatic
        fun v(msg: String?) {
            if (isShowLog) Log.v(LOG_TAG, msg ?: "null")
        }

        @JvmStatic
        fun d(msg: String?) {
            if (isShowLog) Log.d(LOG_TAG, msg ?: "null")
        }

        @JvmStatic
        fun w(msg: String?) {
            if (isShowLog) Log.w(LOG_TAG, msg ?: "null")
        }

        @JvmStatic
        fun e(throwable: Throwable?) {
            if (isShowLog) e(getThrowableString(throwable))
        }

        @JvmStatic
        fun w(throwable: Throwable?) {
            if (isShowLog) w(getThrowableString(throwable))
        }

        private fun getThrowableString(e: Throwable?): String {
            val writer: Writer = StringWriter()
            val printWriter = PrintWriter(writer)
            var throwable = e
            while (throwable != null) {
                throwable.printStackTrace(printWriter)
                throwable = throwable.cause
            }
            val text = writer.toString()
            printWriter.close()
            return text
        }
    }
}
