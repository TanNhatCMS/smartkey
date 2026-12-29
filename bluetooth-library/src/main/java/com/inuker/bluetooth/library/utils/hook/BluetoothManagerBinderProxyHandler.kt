package com.inuker.bluetooth.library.utils.hook

import android.os.IBinder
import android.os.IInterface
import com.inuker.bluetooth.library.utils.BluetoothLog
import com.inuker.bluetooth.library.utils.hook.utils.HookUtils
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/**
 * Created by dingjikerbo on 16/9/2.
 */
class BluetoothManagerBinderProxyHandler internal constructor(private val iBinder: IBinder?) : InvocationHandler {

    private val iBluetoothManagerClaz: Class<*>?
    private val iBluetoothManager: Any?

    init {
        iBluetoothManagerClaz = HookUtils.getClass("android.bluetooth.IBluetoothManager")
        val stub = HookUtils.getClass("android.bluetooth.IBluetoothManager\$Stub")
        val asInterface = HookUtils.getMethod(stub, "asInterface", IBinder::class.java)
        iBluetoothManager = HookUtils.invoke<Any?>(asInterface, null, iBinder)
    }

    override fun invoke(proxy: Any?, method: Method, args: Array<Any?>?): Any? {
        BluetoothLog.v(String.format("IBinder method: %s", method.name))

        if ("queryLocalInterface" == method.name) {
            return Proxy.newProxyInstance(proxy!!.javaClass.classLoader,
                    arrayOf<Class<*>>(IBinder::class.java, IInterface::class.java, iBluetoothManagerClaz!!),
                    BluetoothManagerProxyHandler(iBluetoothManager))
        }
        return method.invoke(iBinder, *(args ?: emptyArray<Any?>()))
    }
}
