package com.inuker.bluetooth.library.utils

/**
 * Created by dingjikerbo on 2016/9/26.
 */
class StringUtils {
    companion object {
        @JvmStatic
        fun isNotBlank(cs: CharSequence?): Boolean {
            return !isBlank(cs)
        }

        @JvmStatic
        fun isBlank(cs: CharSequence?): Boolean {
            if (cs == null || cs.length == 0) {
                return true
            }
            val strLen = cs.length
            for (i in 0 until strLen) {
                if (!Character.isWhitespace(cs[i])) {
                    return false
                }
            }
            return true
        }
    }
}
