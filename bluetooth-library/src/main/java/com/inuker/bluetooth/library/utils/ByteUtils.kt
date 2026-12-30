package com.inuker.bluetooth.library.utils

import java.util.Arrays

/**
 * Created by dingjikerbo on 2015-12-31.
 */
class ByteUtils {

    companion object {

        @JvmField
        val EMPTY_BYTES = ByteArray(0)

        const val BYTE_MAX = 0xff

        @JvmStatic
        fun getNonEmptyByte(bytes: ByteArray?): ByteArray {
            return bytes ?: EMPTY_BYTES
        }

        @JvmStatic
        fun byteToString(bytes: ByteArray?): String {
            val sb = StringBuilder()

            if (!isEmpty(bytes)) {
                for (aByte in bytes!!) {
                    sb.append(String.format("%02X", aByte))
                }
            }

            return sb.toString()
        }

        @JvmStatic
        fun trimLast(bytes: ByteArray): ByteArray {
            var i = bytes.size - 1
            while (i >= 0) {
                if (bytes[i] != 0.toByte()) {
                    break
                }
                i--
            }
            return Arrays.copyOfRange(bytes, 0, i + 1)
        }

        @JvmStatic
        fun stringToBytes(text: String): ByteArray {
            val len = text.length
            val bytes = ByteArray((len + 1) / 2)
            var i = 0
            while (i < len) {
                val size = Math.min(2, len - i)
                val sub = text.substring(i, i + size)
                bytes[i / 2] = Integer.parseInt(sub, 16).toByte()
                i += 2
            }
            return bytes
        }

        @JvmStatic
        fun isEmpty(bytes: ByteArray?): Boolean {
            return bytes == null || bytes.size == 0
        }

        @JvmStatic
        fun fromInt(n: Int): ByteArray {
            val bytes = ByteArray(4)

            for (i in 0..3) {
                bytes[i] = (n ushr (i * 8)).toByte()
            }

            return bytes
        }

        @JvmStatic
        fun byteEquals(lbytes: ByteArray?, rbytes: ByteArray?): Boolean {
            if (lbytes == null && rbytes == null) {
                return true
            }

            if (lbytes == null || rbytes == null) {
                return false
            }

            val llen = lbytes.size
            val rlen = rbytes.size

            if (llen != rlen) {
                return false
            }

            for (i in 0 until llen) {
                if (lbytes[i] != rbytes[i]) {
                    return false
                }
            }

            return true
        }

        @JvmStatic
        fun fillBeforeBytes(bytes: ByteArray?, len: Int, fill: Byte): ByteArray? {
            var result = bytes
            val oldLen = if (bytes != null) bytes.size else 0

            if (oldLen < len) {
                result = ByteArray(len)

                var i = len - 1
                var j = oldLen - 1
                while (i >= 0) {
                    if (j >= 0) {
                        result[i] = bytes!![j]
                    } else {
                        result[i] = fill
                    }
                    i--
                    j--
                }
            }

            return result
        }

        @JvmStatic
        fun cutBeforeBytes(bytes: ByteArray?, cut: Byte): ByteArray? {
            if (isEmpty(bytes)) {
                return bytes
            }

            for (i in bytes!!.indices) {
                if (bytes!![i] != cut) {
                    return Arrays.copyOfRange(bytes, i, bytes!!.size)
                }
            }

            return EMPTY_BYTES
        }

        @JvmStatic
        fun cutAfterBytes(bytes: ByteArray?, cut: Byte): ByteArray? {
            if (isEmpty(bytes)) {
                return bytes
            }

            var i = bytes!!.size - 1
            while (i >= 0) {
                if (bytes!![i] != cut) {
                    return Arrays.copyOfRange(bytes, 0, i + 1)
                }
                i--
            }

            return EMPTY_BYTES
        }

        @JvmStatic
        fun getBytes(bytes: ByteArray?, start: Int, end: Int): ByteArray? {
            if (bytes == null) {
                return null
            }

            if (start < 0 || start >= bytes.size) {
                return null
            }

            if (end < 0 || end >= bytes.size) {
                return null
            }

            if (start > end) {
                return null
            }

            val newBytes = ByteArray(end - start + 1)

            if (end + 1 - start >= 0) System.arraycopy(bytes, start, newBytes, start - start, end + 1 - start)

            return newBytes
        }

        @JvmStatic
        fun ubyteToInt(b: Byte): Int {
            return b.toInt() and 0xFF
        }

        @JvmStatic
        fun isAllFF(bytes: ByteArray?): Boolean {
            val len = if (bytes != null) bytes.size else 0

            for (i in 0 until len) {
                if (ubyteToInt(bytes!![i]) != BYTE_MAX) {
                    return false
                }
            }

            return true
        }

        @JvmStatic
        fun fromLong(n: Long): ByteArray {
            val bytes = ByteArray(8)

            for (i in 0..7) {
                bytes[i] = (n ushr (i * 8)).toByte()
            }

            return bytes
        }

        @JvmStatic
        fun copy(lbytes: ByteArray?, rbytes: ByteArray?, lstart: Int, rstart: Int) {
            if (lbytes != null && rbytes != null && lstart >= 0) {
                var i = lstart
                var j = rstart
                while (j < rbytes.size && i < lbytes.size) {
                    lbytes[i] = rbytes[j]
                    i++
                    j++
                }
            }
        }

        @JvmStatic
        fun equals(array1: ByteArray?, array2: ByteArray?): Boolean {
            return equals(array1, array2, Math.min(array1!!.size, array2!!.size))
        }

        @JvmStatic
        fun equals(array1: ByteArray?, array2: ByteArray?, len: Int): Boolean {
            if (array1 === array2) {
                return true
            }
            if (array1 == null || array2 == null || array1.size < len || array2.size < len) {
                return false
            }
            for (i in 0 until len) {
                if (array1[i] != array2[i]) {
                    return false
                }
            }
            return true
        }

        @JvmStatic
        fun get(bytes: ByteArray?, offset: Int): ByteArray {
            return get(bytes, offset, bytes!!.size - offset)
        }

        @JvmStatic
        fun get(bytes: ByteArray?, offset: Int, len: Int): ByteArray {
            val result = ByteArray(len)
            System.arraycopy(bytes ?: ByteArray(0), offset, result, 0, len)
            return result
        }

        @JvmStatic
        fun fromShort(n: Short): ByteArray {
            return byteArrayOf(
                    n.toByte(), (n.toInt() ushr 8).toByte()
            )
        }
    }
}
