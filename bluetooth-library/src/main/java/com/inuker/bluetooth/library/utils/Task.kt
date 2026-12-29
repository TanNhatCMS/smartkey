package com.inuker.bluetooth.library.utils

import android.os.AsyncTask
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executor
import java.util.concurrent.FutureTask

/**
 * Created by dingjikerbo on 2016/8/24.
 */
abstract class Task : AsyncTask<Void, Void, Void>() {

    abstract fun doInBackground()

    override fun doInBackground(vararg params: Void?): Void? {
        doInBackground()
        return null
    }

    fun executeDelayed(executor: Executor?, delayInMillis: Long) {
        getHandler().postDelayed({ executeOnExecutor(executor ?: AsyncTask.THREAD_POOL_EXECUTOR) }, delayInMillis)
    }

    fun execute(executor: Executor?) {
        getHandler().post { executeOnExecutor(executor ?: AsyncTask.THREAD_POOL_EXECUTOR) }
    }

    companion object {

        @Volatile
        private var mHandler: Handler? = null

        @JvmStatic
        private fun getHandler(): Handler {
            if (mHandler == null) {
                synchronized(Task::class.java) {
                    if (mHandler == null) {
                        mHandler = Handler(Looper.getMainLooper())
                    }
                }
            }
            return mHandler!!
        }

        @JvmStatic
        fun execute(task: Task?, executor: Executor?) {
            if (task != null) {
                task.execute(executor)
            }
        }

        @JvmStatic
        fun executeDelayed(task: Task?, executor: Executor?, delayInMillis: Long) {
            if (task != null) {
                task.executeDelayed(executor, delayInMillis)
            }
        }

        @JvmStatic
        fun executeDelayed(task: FutureTask<*>?, executor: Executor?, delayInMillis: Long) {
            if (task != null && executor != null) {
                getHandler().postDelayed({ executor.execute(task) }, delayInMillis)
            }
        }
    }
}
