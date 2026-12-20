package com.system.habits

import com.system.habits.data.AppPrefs
import com.system.habits.data.Backup
import com.system.habits.data.BalanceSettingsEntity
import com.system.habits.data.CardDensity
import com.system.habits.data.FullSnapshot
import com.system.habits.data.HabitEntity
import com.system.habits.data.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * v3.2.0 local-only guarantees, JVM-testable without a device:
 * - a v3.1.0 backup file (which carries the old cloud-sync preference keys)
 *   still imports, and those keys are simply ignored;
 * - a fresh export never contains any cloud/GitHub/token keys at all;
 * - the fresh (post-Reset) BalanceSettings defaults are a zero balance with the
 *   unchanged -25 / 24h charge rule ready for future negative balances.
 * The Room/DataStore erase itself is exercised on-device by the user; these
 * tests never touch real user data.
 */
class LocalOnlyBackupTest {

    @Test
    fun legacyCloudKeysFromV31FileAreIgnoredOnImport() {
        val today = LocalDate.of(2026, 12, 20).toEpochDay()
        val legacy = """
            {"app":"LevelUp","version":3,"habits":[
              {"id":1,"name":"Read","color":-16776961,"scheduleType":"DAILY","createdAt":1700000000000,"scoringStartEpochDay":$today}
            ],"completions":[],"prefs":{
              "themeMode":"DARK","cardDensity":"COMPACT","notificationsEnabled":true,
              "backupEnabled":true,"backupWifiOnly":true,"backupAutoRetry":true,
              "backupRepo":"system-backups","backupOwner":"some-owner","githubUser":"some-user",
              "hasRecoveryPassphrase":true,"lastBackupSuccessAt":123,"backupStatus":"idle"
            }}
        """.trimIndent()
        val restored = Backup.importJson(legacy)
        assertEquals(1, restored.habits.size)
        val prefs = restored.prefs!!
        assertEquals(ThemeMode.DARK, prefs.themeMode)
        assertEquals(CardDensity.COMPACT, prefs.cardDensity)
        assertTrue(prefs.seeded)
    }

    @Test
    fun freshExportContainsNoCloudOrSecretKeys() {
        val snapshot = FullSnapshot(
            habits = listOf(HabitEntity(name = "Meditate", color = 0xFF4C98D7.toInt(), createdAt = 1L)),
            completions = emptyList(),
            prefs = AppPrefs(themeMode = ThemeMode.DARK)
        )
        val json = Backup.exportJson(snapshot)
        listOf("backupEnabled", "backupWifiOnly", "backupAutoRetry", "backupRepo", "backupOwner", "githubUser", "hasRecoveryPassphrase", "github", "token").forEach { key ->
            assertFalse("export must not contain '$key'", json.lowercase().contains(key))
        }
    }

    @Test
    fun freshBalanceSettingsAreZeroWithUnchangedChargeRule() {
        val fresh = BalanceSettingsEntity(
            id = 1,
            balance = 0,
            processingStartEpochDay = LocalDate.of(2026, 12, 21).toEpochDay()
        )
        assertEquals(0, fresh.balance)
        assertEquals(25, fresh.chargeAmount)
        assertEquals(86_400_000L, fresh.intervalMillis)
        assertEquals(0, fresh.lastProcessedTimestamp)
        assertEquals(0, fresh.nextChargeTimestamp)
    }
}
