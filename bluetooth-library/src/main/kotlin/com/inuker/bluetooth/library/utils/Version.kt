package com.inuker.bluetooth.library.utils

import android.os.Build

/**
 * Created by dingjikerbo on 2016/11/2.
 */

class Version {

    companion object {
        @JvmStatic
        fun isMarshmallow(): Boolean {
            return Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
        }
    }
}
