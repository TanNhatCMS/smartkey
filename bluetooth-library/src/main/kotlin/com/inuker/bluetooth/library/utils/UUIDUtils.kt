package com.inuker.bluetooth.library.utils

import java.util.UUID

/**
 * Created by dingjikerbo on 2015/11/4.
 */
class UUIDUtils {
    companion object {
        const val UUID_FORMAT = "0000%04x-0000-1000-8000-00805f9b34fb"

        @JvmStatic
        fun makeUUID(value: Int): UUID {
            return UUID.fromString(String.format(UUID_FORMAT, value))
        }

        @JvmStatic
        fun getValue(uuid: UUID): Int {
            return (uuid.mostSignificantBits ushr 32).toInt()
        }
    }
}
