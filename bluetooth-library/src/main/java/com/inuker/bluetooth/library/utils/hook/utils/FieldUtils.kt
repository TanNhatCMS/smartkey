package com.inuker.bluetooth.library.utils.hook.utils

import com.inuker.bluetooth.library.utils.StringUtils
import java.lang.reflect.Field

/**
 * Created by dingjikerbo on 2016/9/26.
 */
class FieldUtils {

    companion object {

        @JvmStatic
        fun getDeclaredField(cls: Class<*>?, fieldName: String?, forceAccess: Boolean): Field? {
            Validate.isTrue(cls != null, "The class must not be null")
            Validate.isTrue(StringUtils.isNotBlank(fieldName), "The field name must not be blank/empty")
            try {
                // only consider the specified class by using getDeclaredField()
                val field = cls!!.getDeclaredField(fieldName!!)
                if (MemberUtils.isAccessible(field)) {
                    if (forceAccess) {
                        field.isAccessible = true
                    } else {
                        return null
                    }
                }
                return field
            } catch (e: NoSuchFieldException) { // NOPMD
                // ignore
            }
            return null
        }
    }
}
