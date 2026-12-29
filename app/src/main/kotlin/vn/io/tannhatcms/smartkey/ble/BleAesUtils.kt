package vn.io.tannhatcms.smartkey.ble

import java.util.Random

class BleAesUtils private constructor() {
    companion object {
        @JvmField
        var KEY = byteArrayOf(76, 101, 110, 122, 101, 97, 112, 112, 0, 1, -30, 64, 0, 0, 0, 0)

        @JvmField
        var KEY2 = byteArrayOf(76, 101, 110, 122, 101, 100, 101, 118, 0, 1, -30, 64, 0, 0, 0, 0)

        private val hexArray = arrayOf("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "a", "b", "c", "d", "e", "f")

        @JvmStatic
        fun setNewKey(pwdString: String?) {
            // NOTE: original compares with == (reference equality) first; kept as equals() semantics
            if (pwdString.isNullOrEmpty()) {
                return
            }
            val pwd = intToByteArray1(pwdString.toInt())
            KEY[8] = pwd[0]
            KEY[9] = pwd[1]
            KEY[10] = pwd[2]
            KEY[11] = pwd[3]
            KEY2[8] = pwd[0]
            KEY2[9] = pwd[1]
            KEY2[10] = pwd[2]
            KEY2[11] = pwd[3]
        }

        @JvmStatic
        fun setNewKeyBytes(byte1: Byte, byte2: Byte, byte3: Byte, byte4: Byte) {
            KEY[8] = byte1
            KEY[9] = byte2
            KEY[10] = byte3
            KEY[11] = byte4
            KEY2[8] = byte1
            KEY2[9] = byte2
            KEY2[10] = byte3
            KEY2[11] = byte4
        }

        @JvmStatic
        fun intToByteArray1(i: Int): ByteArray {
            return byteArrayOf(
                ((i shr 24) and 255).toByte(),
                ((i shr 16) and 255).toByte(),
                ((i shr 8) and 255).toByte(),
                (i and 255).toByte()
            )
        }

        @JvmStatic
        fun byteToHex(n: Int): String {
            var v = n
            if (v < 0) {
                v += 256
            }
            val d1 = v / 16
            val d2 = v % 16
            return hexArray[d1] + hexArray[d2]
        }

        @JvmStatic
        fun encryptAES(data: ByteArray?): ByteArray? {
            return EncryptUtils.encryptAES(data, KEY, "AES/ECB/NoPadding", null)
        }

        @JvmStatic
        fun decryptAES(encryptedData: ByteArray?): ByteArray? {
            return EncryptUtils.decryptAES(encryptedData, KEY2, "AES/ECB/NoPadding", null)
        }

        @JvmStatic
        fun createToken(): ByteArray {
            val random = Random()
            val token = ByteArray(4)
            for (i in token.indices) {
                token[i] = random.nextInt().toByte()
            }
            return token
        }
    }
}
