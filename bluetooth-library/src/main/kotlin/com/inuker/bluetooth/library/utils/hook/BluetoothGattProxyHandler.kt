package com.inuker.bluetooth.library.utils.hook

import com.inuker.bluetooth.library.utils.BluetoothLog
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method

/**
 * Created by dingjikerbo on 16/9/2.
 */
class BluetoothGattProxyHandler internal constructor(private val bluetoothGatt: Any?) : InvocationHandler {

    override fun invoke(proxy: Any?, method: Method, args: Array<Any?>?): Any? {
        BluetoothLog.v(String.format("IBluetoothGatt method: %s", method.name))
        return method.invoke(bluetoothGatt, *(args ?: emptyArray<Any?>()))
    }
}
