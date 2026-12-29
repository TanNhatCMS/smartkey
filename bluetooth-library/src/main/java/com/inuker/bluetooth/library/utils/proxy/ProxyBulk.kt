package com.inuker.bluetooth.library.utils.proxy

import com.inuker.bluetooth.library.utils.BluetoothLog
import java.lang.reflect.Method

/**
 * Created by dingjikerbo on 2016/9/18.
 */
class ProxyBulk(
        @JvmField var `object`: Any?,
        @JvmField var method: Method?,
        @JvmField var args: Array<out Any?>?
) {

    fun safeInvoke(): Any? {
        var result: Any? = null
        try {
//            BluetoothLog.v(String.format("safeInvoke method = %s, object = %s", method, object));
            result = method!!.invoke(`object`, *(args ?: emptyArray<Any?>()))
        } catch (e: Throwable) {
            BluetoothLog.e(e)
        }
        return result
    }

    companion object {
        @JvmStatic
        fun safeInvoke(obj: Any?): Any? {
            return (obj as ProxyBulk).safeInvoke()
        }
    }
}
