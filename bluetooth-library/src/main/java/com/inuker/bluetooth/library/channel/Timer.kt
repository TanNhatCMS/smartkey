package com.inuker.bluetooth.library.channel

import android.os.Handler
import android.os.Looper

import com.inuker.bluetooth.library.utils.BluetoothLog

import java.util.concurrent.TimeoutException

/**
 * Created by liwentian on 2017/4/6.
 */

class Timer {

    abstract class TimerCallback(private val name: String) : Runnable {

        fun getName(): String {
            return name
        }

        final override fun run() {
            BluetoothLog.e(String.format("%s: Timer expired!!!", name))
            try {
                onTimerCallback()
            } catch (e: TimeoutException) {
                BluetoothLog.e(e)
            }
            mCallback = null
        }

        @Throws(TimeoutException::class)
        abstract fun onTimerCallback()
    }

    companion object {

        private var mHandler: Handler = Handler(Looper.getMainLooper())

        private var mCallback: TimerCallback? = null

        @JvmStatic
        @Synchronized
        fun stop() {
            mHandler.removeCallbacksAndMessages(null)
            mCallback = null
        }

        @JvmStatic
        @Synchronized
        fun isRunning(): Boolean {
            return mCallback != null
        }

        @JvmStatic
        @Synchronized
        fun getName(): String {
            return if (isRunning()) mCallback!!.getName() else ""
        }

        @JvmStatic
        @Synchronized
        fun start(callback: TimerCallback, duration: Long) {
            mHandler.removeCallbacksAndMessages(null)

            var looper = Looper.myLooper()
            if (looper == null) {
                looper = Looper.getMainLooper()
            }
            mHandler = Handler(looper!!)
            mHandler.postDelayed(callback, duration)
            mCallback = callback
        }
    }
}
