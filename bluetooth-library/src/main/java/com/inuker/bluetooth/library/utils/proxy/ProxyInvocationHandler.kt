package com.inuker.bluetooth.library.utils.proxy

import android.os.Handler
import android.os.Handler.Callback
import android.os.Looper
import android.os.Message
import com.inuker.bluetooth.library.utils.BluetoothLog
import java.lang.ref.WeakReference
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method

/**
 * Created by dingjikerbo on 2016/9/18.
 */
class ProxyInvocationHandler @JvmOverloads constructor(
        subject: Any?,
        private val interceptor: ProxyInterceptor? = null,
        private val weakRef: Boolean = false,
        private val postUI: Boolean = false
) : InvocationHandler, ProxyInterceptor, Callback {

    private val subject: Any?

    private val handler: Handler

    init {
        this.subject = getObject(subject)
        handler = Handler(Looper.getMainLooper(), this)
    }

    override fun invoke(proxy: Any?, method: Method, args: Array<Any?>?): Any? {
        val subject = getObject()

        if (!onIntercept(subject as Any, method, args ?: emptyArray<Any?>())) {
            val bulk = ProxyBulk(subject, method, args)
            return if (postUI) postSafeInvoke(bulk) else safeInvoke(bulk)
        }

        return null
    }

    override fun onIntercept(`object`: Any, method: Method, args: Array<Any?>): Boolean {
        if (interceptor != null) {
            try {
                return interceptor.onIntercept(`object`, method, args)
            } catch (e: Exception) {
                BluetoothLog.e(e)
            }
        }
        return false
    }

    private fun getObject(`object`: Any?): Any? {
        return if (weakRef) WeakReference(`object`) else `object`
    }

    @Suppress("UNCHECKED_CAST")
    private fun getObject(): Any? {
        if (weakRef) {
            return (subject as WeakReference<Any?>).get()
        } else {
            return subject
        }
    }

    private fun postSafeInvoke(bulk: ProxyBulk): Any? {
        handler.obtainMessage(0, bulk).sendToTarget()
        return null
    }

    private fun safeInvoke(bulk: ProxyBulk): Any? {
        try {
            return bulk.safeInvoke()
        } catch (ignored: Throwable) {
        }
        return null
    }

    override fun handleMessage(msg: Message): Boolean {
        // TODO Auto-generated method stub
        ProxyBulk.safeInvoke(msg.obj)
        return true
    }
}
