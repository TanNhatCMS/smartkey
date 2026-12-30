package com.inuker.bluetooth.library.utils.proxy

import java.lang.reflect.Proxy

/**
 * Created by dingjikerbo on 2016/8/23.
 */
class ProxyUtils {

    companion object {

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <T> getProxy(`object`: Any, intfs: Array<out Class<*>>?, interceptor: ProxyInterceptor?, weakRef: Boolean, postUI: Boolean): T {
            return Proxy.newProxyInstance(`object`.javaClass.classLoader,
                    intfs ?: emptyArray(), ProxyInvocationHandler(`object`, interceptor, weakRef, postUI)) as T
        }

        @JvmStatic
        fun <T> getProxy(`object`: Any, clazz: Class<*>, interceptor: ProxyInterceptor?, weakRef: Boolean, postUI: Boolean): T {
            return getProxy(`object`, arrayOf(clazz), interceptor, weakRef, postUI)
        }

        @JvmStatic
        fun <T> getProxy(`object`: Any, clazz: Class<*>, interceptor: ProxyInterceptor?): T {
            return getProxy(`object`, clazz, interceptor, false, false)
        }

        @JvmStatic
        fun <T> getProxy(`object`: Any, interceptor: ProxyInterceptor?): T {
            return getUIProxy(`object`, `object`.javaClass.interfaces, interceptor)
        }

        @JvmStatic
        fun <T> getWeakUIProxy(`object`: Any, clazz: Class<*>): T {
            return getProxy(`object`, clazz, null, true, true)
        }

        @JvmStatic
        fun <T> getUIProxy(`object`: Any): T {
            return getUIProxy(`object`, `object`.javaClass.interfaces, null)
        }

        @JvmStatic
        fun <T> getUIProxy(`object`: Any, clazz: Class<*>): T {
            return getUIProxy(`object`, arrayOf(clazz), null)
        }

        @JvmStatic
        fun <T> getUIProxy(`object`: Any, clazz: Class<*>, interceptor: ProxyInterceptor?): T {
            return getUIProxy(`object`, arrayOf(clazz), interceptor)
        }

        @JvmStatic
        fun <T> getUIProxy(`object`: Any, intfs: Array<out Class<*>>?, interceptor: ProxyInterceptor?): T {
            return getProxy(`object`, intfs, interceptor, false, true)
        }
    }
}
