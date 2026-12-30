package com.inuker.bluetooth.library.utils

import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.util.Arrays

/**
 * Created by dingjikerbo on 2016/1/13.
 */
class MD5Utils {

    companion object {

        @JvmStatic
        fun MD5_12(text: String): ByteArray? {
            val md5: MessageDigest
            try {
                md5 = MessageDigest.getInstance("MD5")
            } catch (e: NoSuchAlgorithmException) {
                return null
            }
            md5.update(text.toByteArray(), 0, text.length)

            val bytes = md5.digest()
            val length = bytes.size
            return if (length >= 12) {
                Arrays.copyOfRange(bytes, length / 2 - 6,
                        length / 2 + 6)
            } else {
                ByteUtils.EMPTY_BYTES
            }
        }
    }
}
