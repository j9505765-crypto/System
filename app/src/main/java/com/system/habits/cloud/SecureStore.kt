package com.system.habits.cloud

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores only ciphertexts in app-private preferences. The wrapping key lives in the
 * Android Keystore and never leaves the device. No token, passphrase, or key value
 * is ever logged.
 */
class SecureStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("system_secure", Context.MODE_PRIVATE)

    private fun keystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun encryptBytes(plaintext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keystoreKey())
        return cipher.iv + cipher.doFinal(plaintext)
    }

    private fun decryptBytes(ivAndCiphertext: ByteArray): ByteArray {
        val iv = ivAndCiphertext.copyOfRange(0, 12)
        val ct = ivAndCiphertext.copyOfRange(12, ivAndCiphertext.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ct)
    }

    fun putString(key: String, value: String) {
        val encrypted = encryptBytes(value.toByteArray(Charsets.UTF_8))
        prefs.edit().putString(key, Base64.encodeToString(encrypted, Base64.NO_WRAP)).apply()
    }

    fun getString(key: String): String? {
        val stored = prefs.getString(key, null) ?: return null
        return try {
            decryptBytes(Base64.decode(stored, Base64.NO_WRAP)).toString(Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    fun has(key: String): Boolean = prefs.contains(key)

    fun saveToken(token: String) = putString(KEY_TOKEN, token.trim())
    fun token(): String? = getString(KEY_TOKEN)?.takeIf { it.isNotBlank() }
    fun clearToken() = remove(KEY_TOKEN)

    fun savePassphrase(passphrase: String) = putString(KEY_PASSPHRASE, passphrase)
    fun passphrase(): String? = getString(KEY_PASSPHRASE)?.takeIf { it.isNotEmpty() }
    fun clearPassphrase() = remove(KEY_PASSPHRASE)

    fun wrapDataKey(dataKey: ByteArray): ByteArray = encryptBytes(dataKey)

    fun unwrapDataKey(wrapped: ByteArray): ByteArray? = try {
        decryptBytes(wrapped)
    } catch (e: Exception) {
        null
    }

    companion object {
        private const val ALIAS = "system_device_backup_key"
        private const val KEY_TOKEN = "github_token_enc"
        private const val KEY_PASSPHRASE = "recovery_passphrase_enc"
    }
}
