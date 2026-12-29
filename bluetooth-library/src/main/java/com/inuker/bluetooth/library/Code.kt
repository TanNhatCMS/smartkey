package com.inuker.bluetooth.library

/**
 * Created by dingjikenbo on 2016-10-10.
 */
class Code {

    companion object {
        const val REQUEST_SUCCESS = 0
        const val REQUEST_FAILED = -1
        const val REQUEST_CANCELED = -2
        const val ILLEGAL_ARGUMENT = -3
        const val BLE_NOT_SUPPORTED = -4
        const val BLUETOOTH_DISABLED = -5
        const val SERVICE_UNREADY = -6
        const val REQUEST_TIMEDOUT = -7
        const val REQUEST_OVERFLOW = -8
        const val REQUEST_DENIED = -9
        const val REQUEST_EXCEPTION = -10
        const val REQUEST_UNKNOWN = -11

        @JvmStatic
        fun toString(code: Int): String {
            return when (code) {
                REQUEST_SUCCESS -> "REQUEST_SUCCESS"
                REQUEST_FAILED -> "REQUEST_FAILED"
                ILLEGAL_ARGUMENT -> "ILLEGAL_ARGUMENT"
                BLE_NOT_SUPPORTED -> "BLE_NOT_SUPPORTED"
                BLUETOOTH_DISABLED -> "BLUETOOTH_DISABLED"
                SERVICE_UNREADY -> "SERVICE_UNREADY"
                REQUEST_TIMEDOUT -> "REQUEST_TIMEDOUT"
                REQUEST_DENIED -> "REQUEST_DENIED"
                else -> "unknown code: $code"
            }
        }
    }
}
