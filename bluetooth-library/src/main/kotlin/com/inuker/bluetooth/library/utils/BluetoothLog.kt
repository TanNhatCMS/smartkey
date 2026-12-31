package com.inuker.bluetooth.library.utils

import android.util.Log
import java.util.Collections
import java.util.IdentityHashMap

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
            if (isShowLog) Log.i(LOG_TAG, redact(msg ?: "null"))
        }

        @JvmStatic
        fun e(msg: String?) {
            if (isShowLog) Log.e(LOG_TAG, redact(msg ?: "null"))
        }

        @JvmStatic
        fun v(msg: String?) {
            if (isShowLog) Log.v(LOG_TAG, redact(msg ?: "null"))
        }

        @JvmStatic
        fun d(msg: String?) {
            if (isShowLog) Log.d(LOG_TAG, redact(msg ?: "null"))
        }

        @JvmStatic
        fun w(msg: String?) {
            if (isShowLog) Log.w(LOG_TAG, redact(msg ?: "null"))
        }

        @JvmStatic
        fun e(throwable: Throwable?) {
            if (isShowLog) e(getThrowableString(throwable))
        }

        @JvmStatic
        fun w(throwable: Throwable?) {
            if (isShowLog) w(getThrowableString(throwable))
        }

        private val mac = Regex("(?i)(?:[0-9a-f]{2}[:-]){5}[0-9a-f]{2}")

        private fun redact(text: String): String = mac.replace(text, "[device]").take(8192)

        private fun getThrowableString(e: Throwable?): String = buildString {
            val seen = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
            var current = e
            var depth = 0
            while (current != null && depth++ < 5 && seen.add(current)) {
                if (isNotEmpty()) append("\nCaused by: ")
                append(current.javaClass.name)
                for (frame in current.stackTrace.take(24)) append("\n  at ").append(frame.toString())
                current = current.cause
            }
        }.take(8192)
    }
}
