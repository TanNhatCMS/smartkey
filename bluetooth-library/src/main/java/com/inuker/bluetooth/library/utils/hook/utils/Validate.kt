package com.inuker.bluetooth.library.utils.hook.utils

/**
 * Created by dingjikerbo on 2016/9/26.
 */
class Validate {
    companion object {
        @JvmStatic
        fun isTrue(expression: Boolean, message: String?, vararg values: Any?) {
            if (!expression) {
                throw IllegalArgumentException(String.format(message!!, *values))
            }
        }
    }
}
