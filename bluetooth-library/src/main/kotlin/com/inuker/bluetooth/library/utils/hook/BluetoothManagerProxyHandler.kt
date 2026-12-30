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
class BluetoothManagerProxyHandler internal constructor(private val iBluetoothManager: Any?) : InvocationHandler {

    private val bluetoothGattClaz: Class<*>?
    private val bluetoothGatt: Any?

    init {
        bluetoothGattClaz = HookUtils.getClass("android.bluetooth.IBluetoothGatt")
        val stub = HookUtils.getClass("android.bluetooth.IBluetoothManager")
        val method = HookUtils.getMethod(stub, "getBluetoothGatt")
        bluetoothGatt = HookUtils.invoke<Any?>(method, iBluetoothManager)
    }

    override fun invoke(proxy: Any?, method: Method, args: Array<Any?>?): Any? {
        BluetoothLog.v(String.format("IBluetoothManager method: %s", method.name))

        if ("getBluetoothGatt" == method.name) {
            return Proxy.newProxyInstance(proxy!!.javaClass.classLoader,
                    arrayOf<Class<*>>(IBinder::class.java, IInterface::class.java, bluetoothGattClaz!!),
                    BluetoothGattProxyHandler(bluetoothGatt))
        }
        return method.invoke(iBluetoothManager, *(args ?: emptyArray<Any?>()))
    }
}
