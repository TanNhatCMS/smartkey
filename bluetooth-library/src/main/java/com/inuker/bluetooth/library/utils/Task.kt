package com.inuker.bluetooth.library.utils

import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask

/**
 * Created by dingjikerbo on 2016/8/24.
 *
 * AsyncTask đã deprecated từ API 30, thay bằng Executor; vẫn post việc lên main
 * thread rồi mới nộp xuống executor giống bản gốc.
 */
abstract class Task {

    abstract fun doInBackground()

    fun executeDelayed(executor: Executor?, delayInMillis: Long) {
        getHandler().postDelayed({ run(executor) }, delayInMillis)
    }

    fun execute(executor: Executor?) {
        getHandler().post { run(executor) }
    }

    private fun run(executor: Executor?) {
        (executor ?: DEFAULT_EXECUTOR).execute { doInBackground() }
    }

    companion object {
        private val DEFAULT_EXECUTOR: Executor = Executors.newCachedThreadPool()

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
            task?.execute(executor)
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
