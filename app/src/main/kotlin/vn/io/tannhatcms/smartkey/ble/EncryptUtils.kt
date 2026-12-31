package vn.io.tannhatcms.smartkey.ble

import vn.io.tannhatcms.smartkey.log.AppLog
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Lean re-implementation of the vendored EncryptUtils: the app only uses the
 * AES symmetric helpers (ECB/NoPadding via BleAesUtils).
 */
object EncryptUtils {
    @JvmStatic
    fun encryptAES(data: ByteArray?, key: ByteArray?, transformation: String, iv: ByteArray?): ByteArray? {
        return symmetricTemplate(data, key, "AES", transformation, iv, isEncrypt = true)
    }

    @JvmStatic
    fun decryptAES(data: ByteArray?, key: ByteArray?, transformation: String, iv: ByteArray?): ByteArray? {
        return symmetricTemplate(data, key, "AES", transformation, iv, isEncrypt = false)
    }

    private fun symmetricTemplate(
        data: ByteArray?,
        key: ByteArray?,
        algorithm: String,
        transformation: String,
        iv: ByteArray?,
        isEncrypt: Boolean
    ): ByteArray? {
        if (data == null || data.isEmpty() || key == null || key.isEmpty()) {
            return null
        }
        return try {
            val secretKey = javax.crypto.spec.SecretKeySpec(key, algorithm)
            val cipher = Cipher.getInstance(transformation)
            if (iv == null || iv.isEmpty()) {
                cipher.init(if (isEncrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE, secretKey)
            } else {
                cipher.init(
                    if (isEncrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE,
                    secretKey,
                    javax.crypto.spec.IvParameterSpec(iv)
                )
            }
            cipher.doFinal(data)
        } catch (e: Throwable) {
            AppLog.w("BLE", "AES operation failed: ${e.javaClass.simpleName}")
            null
        }
    }
}
