package vn.io.tannhatcms.smartkey.ble

/** Length checks before interpreting a notification or applying decoded state. */
internal object BleFrameValidation {
    fun isValidNotification(value: ByteArray): Boolean {
        if (value.size < 2) return false
        if (value.size == 8 && value.all { it == (-1).toByte() }) return true
        return when {
            value[0] == (-80).toByte() && value[1] == 4.toByte() -> value.size >= 6
            value[0] == (-79).toByte() && value[1] == 3.toByte() -> value.size >= 5
            value[0] == (-79).toByte() -> true
            // The encrypted protocol frames have a fixed AES block size.
            else -> value.size == 16
        }
    }

    fun hasRequiredDecodedFields(value: ByteArray): Boolean {
        if (value.isEmpty()) return false
        return when (value[0]) {
            (-95).toByte(), (-94).toByte(), (-91).toByte() -> value.size >= 3
            (-90).toByte() -> value.size >= 10
            (-88).toByte() -> value.size >= 1
            (-87).toByte() -> value.size >= 4
            else -> value.size == 16
        }
    }
}
