package vn.io.tannhatcms.smartkey

import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import java.lang.reflect.Method

object DispUtil {
    @JvmStatic
    fun disabledDisplayDpiChange(res: Resources): Resources {
        val newConfig = res.configuration
        if (Build.VERSION.SDK_INT >= 23) {
            if (res.configuration.fontScale != 1.0f) {
                newConfig.fontScale = 1.0f
            }
            newConfig.densityDpi = defaultDisplayDensity
            res.updateConfiguration(newConfig, res.displayMetrics)
        } else if (res.configuration.fontScale != 1.0f) {
            newConfig.fontScale = 1.0f
            res.updateConfiguration(newConfig, res.displayMetrics)
        }
        return res
    }

    @JvmStatic
    val defaultDisplayDensity: Int
        get() {
            return try {
                val cls = Class.forName("android.view.WindowManagerGlobal")
                val method: Method = cls.getMethod("getWindowManagerService")
                method.isAccessible = true
                val iwm = method.invoke(cls)
                val getInitialDisplayDensity: Method =
                    iwm.javaClass.getMethod("getInitialDisplayDensity", Int::class.javaPrimitiveType)
                getInitialDisplayDensity.isAccessible = true
                val densityDpi = getInitialDisplayDensity.invoke(iwm, 0)
                (densityDpi as Int)
            } catch (e: Exception) {
                e.printStackTrace()
                -1
            }
        }
}
