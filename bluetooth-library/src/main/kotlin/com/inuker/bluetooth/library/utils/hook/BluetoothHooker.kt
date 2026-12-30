package com.inuker.bluetooth.library.utils.hook

import android.os.IBinder
import com.inuker.bluetooth.library.utils.hook.compat.ServiceManagerCompat
import com.inuker.bluetooth.library.utils.hook.utils.HookUtils
import java.lang.reflect.Proxy

/**
 * Created by dingjikerbo on 2016/8/27.
 */
class BluetoothHooker {

    companion object {

        private const val BLUETOOTH_MANAGER = "bluetooth_manager"

        @JvmStatic
        fun hook() {
            val getService = ServiceManagerCompat.getService()
            val iBinder = HookUtils.invoke<IBinder>(getService, null, BLUETOOTH_MANAGER)!!

            val proxy = Proxy.newProxyInstance(iBinder.javaClass.classLoader,
                    arrayOf<Class<*>>(IBinder::class.java),
                    BluetoothManagerBinderProxyHandler(iBinder)) as IBinder

            val cache = ServiceManagerCompat.getCacheValue()
            cache!!.put(BLUETOOTH_MANAGER, proxy)
        }
    }
}
