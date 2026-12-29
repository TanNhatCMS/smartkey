package com.inuker.bluetooth.library.utils.hook.utils

import java.lang.reflect.Member
import java.lang.reflect.Modifier

/**
 * Created by dingjikerbo on 2016/9/26.
 */
class MemberUtils {
    companion object {
        @JvmStatic
        internal fun isAccessible(m: Member?): Boolean {
            return m == null || !Modifier.isPublic(m.modifiers) || m.isSynthetic
        }
    }
}
