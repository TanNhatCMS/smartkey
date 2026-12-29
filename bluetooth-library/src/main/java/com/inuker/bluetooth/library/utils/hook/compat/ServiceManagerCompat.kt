package com.inuker.bluetooth.library.utils.hook.compat

import android.os.IBinder
import com.inuker.bluetooth.library.utils.hook.utils.HookUtils
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.HashMap

/**
 * Created by dingjikerbo on 2016/8/27.
 */
class ServiceManagerCompat {

    companion object {

        private var sServiceManager: Class<*>? = null
        private var sCache: Field? = null
        private var sGetService: Method? = null

        init {
            sServiceManager = HookUtils.getClass("android.os.ServiceManager")

            sCache = HookUtils.getField(sServiceManager, "sCache")
            sCache!!.isAccessible = true

            sGetService = HookUtils.getMethod(sServiceManager, "getService", String::class.java)
        }

        @JvmStatic
        fun getServiceManager(): Class<*>? {
            return sServiceManager
        }

        @JvmStatic
        fun getCacheField(): Field? {
            return sCache
        }

        @JvmStatic
        fun getCacheValue(): HashMap<String, IBinder>? {
            return HookUtils.getValue<HashMap<String, IBinder>>(sCache)
        }

        @JvmStatic
        fun getService(): Method? {
            return sGetService
        }
    }
}
