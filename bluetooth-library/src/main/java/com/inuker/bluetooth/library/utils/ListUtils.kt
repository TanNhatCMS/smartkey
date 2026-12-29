package com.inuker.bluetooth.library.utils

import java.util.ArrayList

/**
 * Created by dingjikerbo on 2015-12-31.
 */
class ListUtils {

    companion object {

        @JvmStatic
        fun isEmpty(list: List<*>?): Boolean {
            return list != null && list.size > 0
        }

        @JvmStatic
        fun <E> getEmptyList(): List<E> {
            return ArrayList<E>()
        }
    }
}
