package com.system.habits.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class CardDensity { COMFORTABLE, COMPACT }
enum class DefaultSorting { MANUAL, NAME, PROGRESS, STREAK }

data class AppPrefs(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentColor: Int = 0xFF2DD4BF.toInt(),
    val cardDensity: CardDensity = CardDensity.COMFORTABLE,
    val defaultSorting: DefaultSorting = DefaultSorting.MANUAL,
    val notificationsEnabled: Boolean = true,
    val seeded: Boolean = false,
    val backupEnabled: Boolean = true,
    val backupWifiOnly: Boolean = false,
    val backupAutoRetry: Boolean = true,
    val backupRepo: String = "system-backups",
    val backupOwner: String = "",
    val githubUser: String = "",
    val lastBackupSuccessAt: Long = 0,
    val nextBackupAttemptAt: Long = 0,
    val backupStatus: String = "idle",
    val backupMessage: String = "",
    val hasRecoveryPassphrase: Boolean = false
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "system_prefs")

class PrefsRepository(context: Context) {
    private val store = context.applicationContext.dataStore

    val prefs: Flow<AppPrefs> = store.data.map { p ->
        AppPrefs(
            themeMode = runCatching { ThemeMode.valueOf(p[THEME] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            accentColor = (p[ACCENT] ?: 0xFF2DD4BF).toInt(),
            cardDensity = runCatching { CardDensity.valueOf(p[DENSITY] ?: "COMFORTABLE") }.getOrDefault(CardDensity.COMFORTABLE),
            defaultSorting = runCatching { DefaultSorting.valueOf(p[SORTING] ?: "MANUAL") }.getOrDefault(DefaultSorting.MANUAL),
            notificationsEnabled = p[NOTIFICATIONS] ?: true,
            seeded = p[SEEDED] ?: false,
            backupEnabled = p[BACKUP_ENABLED] ?: true,
            backupWifiOnly = p[BACKUP_WIFI_ONLY] ?: false,
            backupAutoRetry = p[BACKUP_AUTO_RETRY] ?: true,
            backupRepo = p[BACKUP_REPO]?.takeIf { it.isNotBlank() } ?: "system-backups",
            backupOwner = p[BACKUP_OWNER] ?: "",
            githubUser = p[GITHUB_USER] ?: "",
            lastBackupSuccessAt = p[LAST_BACKUP_SUCCESS] ?: 0L,
            nextBackupAttemptAt = p[NEXT_BACKUP_ATTEMPT] ?: 0L,
            backupStatus = p[BACKUP_STATUS] ?: "idle",
            backupMessage = p[BACKUP_MESSAGE] ?: "",
            hasRecoveryPassphrase = p[HAS_RECOVERY] ?: false
        )
    }

    suspend fun current(): AppPrefs = prefs.first()

    suspend fun setThemeMode(mode: ThemeMode) { store.edit { it[THEME] = mode.name } }
    suspend fun setAccentColor(argb: Int) { store.edit { it[ACCENT] = argb.toLong() } }
    suspend fun setCardDensity(density: CardDensity) { store.edit { it[DENSITY] = density.name } }
    suspend fun setDefaultSorting(sorting: DefaultSorting) { store.edit { it[SORTING] = sorting.name } }
    suspend fun setNotificationsEnabled(enabled: Boolean) { store.edit { it[NOTIFICATIONS] = enabled } }
    suspend fun markSeeded() { store.edit { it[SEEDED] = true } }
    suspend fun setBackupEnabled(enabled: Boolean) { store.edit { it[BACKUP_ENABLED] = enabled } }
    suspend fun setBackupWifiOnly(wifiOnly: Boolean) { store.edit { it[BACKUP_WIFI_ONLY] = wifiOnly } }
    suspend fun setBackupAutoRetry(retry: Boolean) { store.edit { it[BACKUP_AUTO_RETRY] = retry } }
    suspend fun setBackupRepo(repo: String) { store.edit { it[BACKUP_REPO] = repo.trim() } }
    suspend fun setBackupConnection(owner: String, user: String, repo: String) {
        store.edit {
            it[BACKUP_OWNER] = owner
            it[GITHUB_USER] = user
            it[BACKUP_REPO] = repo.trim()
            it[BACKUP_STATUS] = "idle"
            it[BACKUP_MESSAGE] = "Connected as $user"
        }
    }
    suspend fun clearBackupConnection() {
        store.edit {
            it[BACKUP_OWNER] = ""
            it[GITHUB_USER] = ""
            it[BACKUP_STATUS] = "idle"
            it[BACKUP_MESSAGE] = "GitHub disconnected on this phone. Local data is untouched."
        }
    }
    suspend fun setBackupStatus(status: String, message: String = "") {
        store.edit {
            it[BACKUP_STATUS] = status
            it[BACKUP_MESSAGE] = message
        }
    }
    suspend fun recordBackupSuccess(atMillis: Long, nextAttemptMillis: Long) {
        store.edit {
            it[LAST_BACKUP_SUCCESS] = atMillis
            it[NEXT_BACKUP_ATTEMPT] = nextAttemptMillis
            it[BACKUP_STATUS] = "idle"
            it[BACKUP_MESSAGE] = "Last backup uploaded and verified."
        }
    }
    suspend fun setNextBackupAttempt(atMillis: Long) { store.edit { it[NEXT_BACKUP_ATTEMPT] = atMillis } }
    suspend fun setHasRecoveryPassphrase(has: Boolean) { store.edit { it[HAS_RECOVERY] = has } }

    suspend fun applyImportedPrefs(imported: AppPrefs) {
        store.edit { p ->
            p[THEME] = imported.themeMode.name
            p[ACCENT] = imported.accentColor.toLong()
            p[DENSITY] = imported.cardDensity.name
            p[SORTING] = imported.defaultSorting.name
            p[NOTIFICATIONS] = imported.notificationsEnabled
            p[SEEDED] = true
            p[BACKUP_ENABLED] = imported.backupEnabled
            p[BACKUP_WIFI_ONLY] = imported.backupWifiOnly
            p[BACKUP_AUTO_RETRY] = imported.backupAutoRetry
            p[BACKUP_REPO] = imported.backupRepo
            // Connection identity/secrets are never imported: this device must re-connect.
            p[BACKUP_OWNER] = ""
            p[GITHUB_USER] = ""
            p[HAS_RECOVERY] = false
        }
    }

    companion object {
        private val THEME = stringPreferencesKey("theme_mode")
        private val ACCENT = longPreferencesKey("accent_color")
        private val DENSITY = stringPreferencesKey("card_density")
        private val SORTING = stringPreferencesKey("default_sorting")
        private val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        private val SEEDED = booleanPreferencesKey("seeded")
        private val BACKUP_ENABLED = booleanPreferencesKey("backup_enabled")
        private val BACKUP_WIFI_ONLY = booleanPreferencesKey("backup_wifi_only")
        private val BACKUP_AUTO_RETRY = booleanPreferencesKey("backup_auto_retry")
        private val BACKUP_REPO = stringPreferencesKey("backup_repo")
        private val BACKUP_OWNER = stringPreferencesKey("backup_owner")
        private val GITHUB_USER = stringPreferencesKey("github_user")
        private val LAST_BACKUP_SUCCESS = longPreferencesKey("last_backup_success")
        private val NEXT_BACKUP_ATTEMPT = longPreferencesKey("next_backup_attempt")
        private val BACKUP_STATUS = stringPreferencesKey("backup_status")
        private val BACKUP_MESSAGE = stringPreferencesKey("backup_message")
        private val HAS_RECOVERY = booleanPreferencesKey("has_recovery_passphrase")
    }
}
