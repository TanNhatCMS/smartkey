package com.inuker.bluetooth.library.utils.hook.utils

import java.lang.reflect.Field
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method

/**
 * Created by dingjikerbo on 2016/8/27.
 */
class HookUtils {

    companion object {

        @JvmStatic
        fun getClass(name: String?): Class<*>? {
            try {
                if (name == null) return null
            return Class.forName(name)
            } catch (e: ClassNotFoundException) {
                e.printStackTrace()
            }
            return null
        }

        @JvmStatic
        fun getMethod(clazz: Class<*>?, name: String?, vararg parameterTypes: Class<*>?): Method? {
            return MethodUtils.getAccessibleMethod(clazz, name, *parameterTypes)
        }

        @JvmStatic
        fun getField(clazz: Class<*>?, name: String?): Field? {
            if (clazz != null) {
                return FieldUtils.getDeclaredField(clazz, name, true)
            }
            return null
        }

        @JvmStatic
        fun <T> getValue(field: Field?): T? {
            return getValue(field, null)
        }

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <T> getValue(field: Field?, `object`: Any?): T? {
            try {
                if (field != null) {
                    return field.get(`object`) as T?
                }
            } catch (e: IllegalAccessException) {
                e.printStackTrace()
            }
            return null
        }

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <T> invoke(method: Method?, `object`: Any?, vararg parameters: Any?): T? {
            try {
                return method!!.invoke(`object`, *parameters) as T?
            } catch (e: IllegalAccessException) {
                e.printStackTrace()
            } catch (e: InvocationTargetException) {
                e.printStackTrace()
            }
            return null
        }
    }
}
