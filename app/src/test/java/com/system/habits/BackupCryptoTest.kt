package com.system.habits

import com.system.habits.cloud.BackupCrypto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64

class BackupCryptoTest {
    @Test
    fun encryptDecryptBytesRoundTrip() {
        val key = BackupCrypto.newDataKey()
        val plain = "System backup payload ✓ -10,000 points".toByteArray(Charsets.UTF_8)
        val encrypted = BackupCrypto.encryptBytes(plain, key)
        assertArrayEquals(plain, BackupCrypto.decryptBytes(encrypted, key))
    }

    @Test
    fun containerRoundTripPreservesPlaintextAndMetadata() {
        val dataKey = BackupCrypto.newDataKey()
        val json = """{"app":"System","version":2,"balance":-10000}"""
        val container = BackupCrypto.encodeContainer(
            plaintextJson = json,
            dataKey = dataKey,
            createdAtMillis = 123456789L,
            appVersion = "2.0.0",
            schemaVersion = 2,
            recoveryWrappedKey = null,
            recoverySalt = null,
            recoveryIterations = BackupCrypto.PBKDF2_ITERATIONS,
            deviceWrappedKey = null
        )
        val parsed = BackupCrypto.decodeContainer(container)
        assertEquals(123456789L, parsed.createdAt)
        assertEquals("2.0.0", parsed.appVersion)
        assertEquals(2, parsed.schemaVersion)
        assertEquals(BackupCrypto.sha256Hex(json.toByteArray(Charsets.UTF_8)), parsed.checksumSha256)
        assertEquals(json, BackupCrypto.decryptContainer(parsed, dataKey))
    }

    @Test
    fun passphraseKeyDerivationIsDeterministicForSameSaltAndDifferentForDifferentSalt() {
        val salt = ByteArray(16) { it.toByte() }
        val otherSalt = ByteArray(16) { (it + 1).toByte() }
        val a = BackupCrypto.derivePassphraseKey("correct horse battery staple", salt, 1000)
        val b = BackupCrypto.derivePassphraseKey("correct horse battery staple", salt, 1000)
        val c = BackupCrypto.derivePassphraseKey("correct horse battery staple", otherSalt, 1000)
        assertEquals(32, a.size)
        assertArrayEquals(a, b)
        assertTrue(!a.contentEquals(c))
    }

    @Test
    fun wrappedKeyRoundTripWithPassphraseDerivedKey() {
        val salt = BackupCrypto.newSalt()
        val wrapping = BackupCrypto.derivePassphraseKey("a-long-recovery-passphrase", salt, 1000)
        val dataKey = BackupCrypto.newDataKey()
        val wrapped = BackupCrypto.wrapKey(dataKey, wrapping)
        assertArrayEquals(dataKey, BackupCrypto.unwrapKey(wrapped, wrapping))
    }

    @Test
    fun wrongKeyDecryptThrows() {
        val key = BackupCrypto.newDataKey()
        val wrong = BackupCrypto.newDataKey()
        val encrypted = BackupCrypto.encryptBytes("secret".toByteArray(), key)
        try {
            BackupCrypto.decryptBytes(encrypted, wrong)
            fail("expected wrong key to fail")
        } catch (e: Exception) {
            // AES-GCM tag failure expected
        }
    }

    @Test
    fun tamperedCiphertextThrows() {
        val key = BackupCrypto.newDataKey()
        val encrypted = BackupCrypto.encryptBytes("tamper-me".toByteArray(), key)
        val tampered = encrypted.copyOf()
        tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 1).toByte()
        try {
            BackupCrypto.decryptBytes(tampered, key)
            fail("expected tampered ciphertext to fail")
        } catch (e: Exception) {
            // expected
        }
    }

    @Test
    fun checksumMismatchThrowsIllegalState() {
        val key = BackupCrypto.newDataKey()
        val container = BackupCrypto.encodeContainer(
            plaintextJson = "{\"ok\":true}",
            dataKey = key,
            createdAtMillis = 1,
            appVersion = "2.0.0",
            schemaVersion = 2,
            recoveryWrappedKey = null,
            recoverySalt = null,
            recoveryIterations = 1000,
            deviceWrappedKey = null
        )
        val parsed = BackupCrypto.decodeContainer(container)
        val bad = parsed.copy(checksumSha256 = "0".repeat(64))
        try {
            BackupCrypto.decryptContainer(bad, key)
            fail("expected checksum mismatch")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("checksum", ignoreCase = true))
        }
    }

    @Test
    fun tamperedContainerCiphertextFailsDecryption() {
        val key = BackupCrypto.newDataKey()
        val container = BackupCrypto.encodeContainer(
            plaintextJson = "{\"balance\":42}",
            dataKey = key,
            createdAtMillis = 1,
            appVersion = "2.0.0",
            schemaVersion = 2,
            recoveryWrappedKey = null,
            recoverySalt = null,
            recoveryIterations = 1000,
            deviceWrappedKey = null
        )
        val parsed = BackupCrypto.decodeContainer(container)
        val raw = Base64.getDecoder().decode(parsed.ciphertextB64)
        raw[raw.lastIndex] = (raw[raw.lastIndex].toInt() xor 2).toByte()
        val tampered = parsed.copy(ciphertextB64 = Base64.getEncoder().encodeToString(raw))
        try {
            BackupCrypto.decryptContainer(tampered, key)
            fail("expected tamper failure")
        } catch (e: Exception) {
            // expected
        }
    }

    @Test
    fun gitBlobShaMatchesKnownEmptyBlobVector() {
        assertEquals("e69de29bb2d1d6434b8b29ae775ad8c2e48c5391", BackupCrypto.gitBlobSha(ByteArray(0)))
    }
}
