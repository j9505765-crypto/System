package com.system.habits.cloud

import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import java.util.Base64

object BackupCrypto {
    const val FORMAT = "system-backup"
    const val CONTAINER_VERSION = 1
    const val PBKDF2_ITERATIONS = 120_000
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12

    data class ParsedContainer(
        val createdAt: Long,
        val appVersion: String,
        val schemaVersion: Int,
        val checksumSha256: String,
        val pbkdf2Iterations: Int,
        val saltB64: String?,
        val recoveryWrappedKeyB64: String?,
        val deviceWrappedKeyB64: String?,
        val ciphertextB64: String
    )

    fun newDataKey(): ByteArray {
        val key = ByteArray(32)
        SecureRandom().nextBytes(key)
        return key
    }

    fun newSalt(bytes: Int = 16): ByteArray {
        val salt = ByteArray(bytes)
        SecureRandom().nextBytes(salt)
        return salt
    }

    fun sha256Hex(data: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(data)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun aesGcmCiphermode(): Int = Cipher.ENCRYPT_MODE

    fun encryptBytes(plaintext: ByteArray, key: ByteArray): ByteArray {
        val iv = ByteArray(IV_BYTES)
        SecureRandom().nextBytes(iv)
        return encryptWithIv(plaintext, key, iv)
    }

    fun encryptWithIv(plaintext: ByteArray, key: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        val ct = cipher.doFinal(plaintext)
        return iv + ct
    }

    fun decryptBytes(ivAndCiphertext: ByteArray, key: ByteArray): ByteArray {
        require(ivAndCiphertext.size > IV_BYTES) { "Ciphertext too short" }
        val iv = ivAndCiphertext.copyOfRange(0, IV_BYTES)
        val ct = ivAndCiphertext.copyOfRange(IV_BYTES, ivAndCiphertext.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ct)
    }

    fun derivePassphraseKey(passphrase: String, salt: ByteArray, iterations: Int = PBKDF2_ITERATIONS): ByteArray {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    fun wrapKey(dataKey: ByteArray, wrappingKey: ByteArray): ByteArray = encryptBytes(dataKey, wrappingKey)

    fun unwrapKey(wrapped: ByteArray, wrappingKey: ByteArray): ByteArray = decryptBytes(wrapped, wrappingKey)

    fun encodeContainer(
        plaintextJson: String,
        dataKey: ByteArray,
        createdAtMillis: Long,
        appVersion: String,
        schemaVersion: Int,
        recoveryWrappedKey: ByteArray?,
        recoverySalt: ByteArray?,
        recoveryIterations: Int,
        deviceWrappedKey: ByteArray?
    ): String {
        val plaintext = plaintextJson.toByteArray(Charsets.UTF_8)
        val ciphertext = encryptBytes(plaintext, dataKey)
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("containerVersion", CONTAINER_VERSION)
        root.put("createdAt", createdAtMillis)
        root.put("appVersion", appVersion)
        root.put("schemaVersion", schemaVersion)
        root.put("checksumSha256", sha256Hex(plaintext))
        root.put("kdf", "PBKDF2WithHmacSHA256")
        root.put("pbkdf2Iterations", recoveryIterations)
        if (recoverySalt != null) root.put("saltB64", Base64.getEncoder().encodeToString(recoverySalt))
        if (recoveryWrappedKey != null) root.put("recoveryWrappedKeyB64", Base64.getEncoder().encodeToString(recoveryWrappedKey))
        if (deviceWrappedKey != null) root.put("deviceWrappedKeyB64", Base64.getEncoder().encodeToString(deviceWrappedKey))
        root.put("ciphertextB64", Base64.getEncoder().encodeToString(ciphertext))
        return root.toString()
    }

    fun decodeContainer(text: String): ParsedContainer {
        val root = JSONObject(text)
        if (root.optString("format") != FORMAT) throw IllegalArgumentException("Not a System backup container")
        if (root.optInt("containerVersion", 0) != CONTAINER_VERSION) throw IllegalArgumentException("Unsupported backup container version")
        return ParsedContainer(
            createdAt = root.optLong("createdAt", 0),
            appVersion = root.optString("appVersion", ""),
            schemaVersion = root.optInt("schemaVersion", 1),
            checksumSha256 = root.optString("checksumSha256", ""),
            pbkdf2Iterations = root.optInt("pbkdf2Iterations", PBKDF2_ITERATIONS),
            saltB64 = if (root.isNull("saltB64")) null else root.optString("saltB64").ifEmpty { null },
            recoveryWrappedKeyB64 = if (root.isNull("recoveryWrappedKeyB64")) null else root.optString("recoveryWrappedKeyB64").ifEmpty { null },
            deviceWrappedKeyB64 = if (root.isNull("deviceWrappedKeyB64")) null else root.optString("deviceWrappedKeyB64").ifEmpty { null },
            ciphertextB64 = root.optString("ciphertextB64", "")
        )
    }

    fun decryptContainer(parsed: ParsedContainer, dataKey: ByteArray): String {
        val ciphertext = Base64.getDecoder().decode(parsed.ciphertextB64)
        val plaintext = decryptBytes(ciphertext, dataKey)
        val actual = sha256Hex(plaintext)
        if (parsed.checksumSha256.isNotEmpty() && !actual.equals(parsed.checksumSha256, ignoreCase = true)) {
            throw IllegalStateException("Backup checksum mismatch — the file may be corrupted")
        }
        return plaintext.toString(Charsets.UTF_8)
    }

    fun gitBlobSha(content: ByteArray): String {
        val header = "blob ${content.size}".toByteArray(Charsets.UTF_8)
        val digest = MessageDigest.getInstance("SHA-1")
        digest.update(header)
        digest.update(0)
        digest.update(content)
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
