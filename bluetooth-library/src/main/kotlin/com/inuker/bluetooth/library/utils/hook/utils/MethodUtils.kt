package com.inuker.bluetooth.library.utils.hook.utils

import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * Created by dingjikerbo on 2016/9/26.
 */
class MethodUtils {

    companion object {

        @JvmStatic
        fun getAccessibleMethod(cls: Class<*>?, methodName: String?, vararg parameterTypes: Class<*>?): Method? {
            try {
                return getAccessibleMethod(cls!!.getMethod(methodName!!, *parameterTypes))
            } catch (e: NoSuchMethodException) {
                return null
            }
        }

        @JvmStatic
        fun getAccessibleMethod(method: Method?): Method? {
            if (MemberUtils.isAccessible(method)) {
                return null
            }
            // If declaring class public, we done
            val cls = method!!.declaringClass
            if (Modifier.isPublic(cls.modifiers)) {
                return method
            }
            val methodName = method.name
            val parameterTypes = method.parameterTypes

            // Check implemented interfaces subinterfaces
            var accessibleMethod = getAccessibleMethodFromInterfaceNest(cls, methodName, *parameterTypes)

            // Check superclass chain
            if (accessibleMethod == null) {
                accessibleMethod = getAccessibleMethodFromSuperclass(cls, methodName, *parameterTypes)
            }
            return accessibleMethod
        }

        @JvmStatic
        private fun getAccessibleMethodFromSuperclass(cls: Class<*>?, methodName: String?, vararg parameterTypes: Class<*>?): Method? {
            var parentClass: Class<*>? = cls!!.superclass
            while (parentClass != null) {
                if (Modifier.isPublic(parentClass.modifiers)) {
                    try {
                        return parentClass.getMethod(methodName!!, *parameterTypes)
                    } catch (e: NoSuchMethodException) {
                        return null
                    }
                }
                parentClass = parentClass.superclass
            }
            return null
        }

        @JvmStatic
        private fun getAccessibleMethodFromInterfaceNest(cls: Class<*>?, methodName: String?, vararg parameterTypes: Class<*>?): Method? {
            // Search up superclass chain
            var currentClass: Class<*>? = cls
            while (currentClass != null) {

                // Check parent class implemented interfaces
                val interfaces = currentClass.interfaces
                for (anInterface in interfaces) {

                    // Is this interface public
                    if (!Modifier.isPublic(anInterface.modifiers)) {
                        continue
                    }

                    // Does method exist on this interface
                    try {
                        return anInterface.getDeclaredMethod(methodName!!, *parameterTypes)
                    } catch (e: NoSuchMethodException) { // NOPMD
                        /*
                         * Swallow, if no method is found after the loop then this
                         * method returns null.
                         */
                    }

                    // Recursively check parent interfaces
                    val method = getAccessibleMethodFromInterfaceNest(anInterface, methodName, *parameterTypes)
                    if (method != null) {
                        return method
                    }
                }
                currentClass = currentClass.superclass
            }
            return null
        }
    }
}
