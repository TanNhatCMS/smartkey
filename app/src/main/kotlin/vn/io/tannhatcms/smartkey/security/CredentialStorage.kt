package vn.io.tannhatcms.smartkey.security

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import vn.io.tannhatcms.smartkey.log.AppLog
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Device-bound encryption for the existing local password preference. */
internal object CredentialStorage {
    private const val ALIAS = "smartkey.local-password.v1"
    private const val LEGACY = "password"
    private const val ENCRYPTED = "passwordEncryptedV1"
    private const val IV_LENGTH = 12
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val STORE = "AndroidKeyStore"

    @Synchronized
    fun read(preferences: SharedPreferences, defaultPassword: String): String? {
        if (preferences.contains(ENCRYPTED)) {
            return try {
                val encoded = requireNotNull(preferences.getString(ENCRYPTED, null))
                val bytes = Base64.decode(encoded, Base64.NO_WRAP)
                require(bytes.size >= IV_LENGTH + 16)
                val key = requireNotNull(existingKey())
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes.copyOfRange(0, IV_LENGTH)))
                val password = cipher.doFinal(bytes.copyOfRange(IV_LENGTH, bytes.size)).toString(Charsets.UTF_8)
                require(password.toIntOrNull() != null)
                password
            } catch (_: Exception) {
                // Never silently replace an unreadable saved password with the default.
                AppLog.w("CredentialStorage", "Saved credential unavailable")
                null
            }
        }
        val legacy = preferences.getString(LEGACY, null) ?: return defaultPassword
        // Atomic migration: delete the old field only in the same successful commit.
        // A transient Keystore/storage failure must not destroy the user's old credential.
        if (legacy.toIntOrNull() == null) return null
        if (!write(preferences, legacy)) AppLog.w("CredentialStorage", "Credential migration pending")
        return legacy
    }

    @Synchronized
    fun write(preferences: SharedPreferences, password: String): Boolean = try {
        require(password.toIntOrNull() != null)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, existingKey() ?: generateKey())
        require(cipher.iv.size == IV_LENGTH)
        val encrypted = cipher.iv + cipher.doFinal(password.toByteArray(Charsets.UTF_8))
        preferences.edit()
            .putString(ENCRYPTED, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .remove(LEGACY)
            .commit()
    } catch (_: Exception) {
        AppLog.w("CredentialStorage", "Credential save failed")
        false
    }

    private fun existingKey(): SecretKey? =
        KeyStore.getInstance(STORE).apply { load(null) }.getKey(ALIAS, null) as? SecretKey

    private fun generateKey(): SecretKey =
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
        }.generateKey()
}
