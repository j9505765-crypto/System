package com.system.habits.cloud

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.system.habits.BuildConfig
import com.system.habits.SystemApplication
import com.system.habits.data.Backup
import com.system.habits.data.FullSnapshot
import com.system.habits.data.HabitRepository
import com.system.habits.data.PrefsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.concurrent.TimeUnit

data class BackupListItem(
    val name: String,
    val path: String,
    val size: Long,
    val sha: String,
    val createdAtMillis: Long?
)

object CloudSchedulePolicy {
    const val BACKUP_INTERVAL_HOURS = 5L
    const val BALANCE_CHECK_INTERVAL_HOURS = 1L

    fun requiredNetworkTypeName(wifiOnly: Boolean): String = if (wifiOnly) "UNMETERED" else "CONNECTED"

    fun networkType(wifiOnly: Boolean): NetworkType = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
}

object CloudBackupScheduler {
    const val WORK_NAME = "system-cloud-backup"

    fun enqueuePeriodic(context: Context, wifiOnly: Boolean) {
        val request = PeriodicWorkRequestBuilder<CloudBackupWorker>(CloudSchedulePolicy.BACKUP_INTERVAL_HOURS, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(CloudSchedulePolicy.networkType(wifiOnly))
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun reschedule(context: Context, wifiOnly: Boolean) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        enqueuePeriodic(context, wifiOnly)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
    }
}

object BalanceChargeScheduler {
    const val WORK_NAME = "system-balance-charges"

    fun enqueuePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<BalanceChargeWorker>(CloudSchedulePolicy.BALANCE_CHECK_INTERVAL_HOURS, TimeUnit.HOURS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

class BalanceChargeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? SystemApplication ?: return Result.failure()
        return try {
            app.repository.processPendingScoring()
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}

class CloudBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? SystemApplication ?: return Result.failure()
        val prefs = app.repository.prefs
        val current = prefs.current()
        if (!current.backupEnabled) return Result.success()
        return try {
            CloudBackupManager(applicationContext, app.repository, prefs).backupNow()
            Result.success()
        } catch (e: Exception) {
            try {
                prefs.setBackupStatus("failed", "Automatic backup failed: ${e.message} — will retry when possible.")
            } catch (_: Exception) {
            }
            if (current.backupAutoRetry) Result.retry() else Result.failure()
        }
    }
}

class CloudBackupManager(
    private val context: Context,
    private val repository: HabitRepository,
    private val prefs: PrefsRepository
) {
    private val secureStore = SecureStore(context)

    companion object {
        const val BACKUP_DIR = "app-backups"
        private val FILE_TIME_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC)

        fun backupFileName(createdAtMillis: Long): String =
            "backup-${FILE_TIME_FORMAT.format(Instant.ofEpochMilli(createdAtMillis))}.json"

        fun parseCreatedAtMillis(name: String): Long? {
            // backup-20261220-050000.json(.suffix)
            val match = Regex("""backup-(\d{8})-(\d{6})""").find(name) ?: return null
            return try {
                val formatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC)
                Instant.from(formatter.parse(match.groupValues[1] + match.groupValues[2])).toEpochMilli()
            } catch (e: Exception) {
                null
            }
        }
    }

    private fun client(): GitHubClient {
        val token = secureStore.token() ?: throw IllegalStateException("GitHub is not connected on this phone")
        return GitHubClient(token)
    }

    suspend fun connect(token: String, repoName: String): String = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        val cleanRepo = repoName.trim().ifBlank { "system-backups" }
        require(cleanToken.isNotEmpty()) { "Paste a GitHub token first" }
        require(cleanRepo.matches(Regex("[A-Za-z0-9._-]+"))) { "Repository name may contain letters, numbers, dots, underscores and hyphens only" }
        val gh = GitHubClient(cleanToken)
        val user = gh.getUser()
        require(user.login.isNotBlank()) { "GitHub did not return a user for that token" }
        val existing = gh.getRepo(user.login, cleanRepo)
        if (existing == null) {
            gh.createPrivateRepo(cleanRepo)
        } else if (!existing.isPrivate) {
            throw IllegalStateException("Repository $cleanRepo exists but is public. Backups are never uploaded to a public repository — choose another name for a private backup repo.")
        }
        secureStore.saveToken(cleanToken)
        prefs.setBackupConnection(user.login, user.login, cleanRepo)
        user.login
    }

    suspend fun useRepository(repoName: String): String = withContext(Dispatchers.IO) {
        val cleanRepo = repoName.trim().ifBlank { "system-backups" }
        require(cleanRepo.matches(Regex("[A-Za-z0-9._-]+"))) { "Repository name may contain letters, numbers, dots, underscores and hyphens only" }
        val gh = client()
        val user = gh.getUser()
        require(user.login.isNotBlank()) { "GitHub did not return a user for that token" }
        val existing = gh.getRepo(user.login, cleanRepo)
        if (existing == null) {
            gh.createPrivateRepo(cleanRepo)
        } else if (!existing.isPrivate) {
            throw IllegalStateException("Repository $cleanRepo exists but is public. Backups are never uploaded to a public repository — choose another name for a private backup repo.")
        }
        prefs.setBackupConnection(user.login, user.login, cleanRepo)
        user.login
    }

    suspend fun disconnect() {
        secureStore.clearToken()
        secureStore.clearPassphrase()
        prefs.setHasRecoveryPassphrase(false)
        prefs.clearBackupConnection()
        CloudBackupScheduler.cancel(context)
    }

    suspend fun saveRecoveryPassphrase(passphrase: String) {
        require(passphrase.length >= 8) { "Use at least 8 characters for the recovery passphrase" }
        secureStore.savePassphrase(passphrase)
        prefs.setHasRecoveryPassphrase(true)
    }

    suspend fun hasToken(): Boolean = secureStore.token() != null

    private fun buildContainer(plaintextJson: String, createdAtMillis: Long): String {
        val dataKey = BackupCrypto.newDataKey()
        val passphrase = secureStore.passphrase()
        var recoveryWrapped: ByteArray? = null
        var salt: ByteArray? = null
        if (!passphrase.isNullOrEmpty()) {
            salt = BackupCrypto.newSalt(16)
            val derived = BackupCrypto.derivePassphraseKey(passphrase, salt)
            recoveryWrapped = BackupCrypto.wrapKey(dataKey, derived)
        }
        val deviceWrapped = secureStore.wrapDataKey(dataKey)
        return BackupCrypto.encodeContainer(
            plaintextJson = plaintextJson,
            dataKey = dataKey,
            createdAtMillis = createdAtMillis,
            appVersion = BuildConfig.VERSION_NAME,
            schemaVersion = Backup.CURRENT_VERSION,
            recoveryWrappedKey = recoveryWrapped,
            recoverySalt = salt,
            recoveryIterations = BackupCrypto.PBKDF2_ITERATIONS,
            deviceWrappedKey = deviceWrapped
        )
    }

    private fun decryptContainerText(containerText: String, passphraseOverride: String?): String {
        val parsed = BackupCrypto.decodeContainer(containerText)
        // 1) This device's Keystore-wrapped key (automatic backups / same-phone restore).
        parsed.deviceWrappedKeyB64?.let { wrappedB64 ->
            val wrapped = Base64.getDecoder().decode(wrappedB64)
            secureStore.unwrapDataKey(wrapped)?.let { dataKey ->
                try {
                    return BackupCrypto.decryptContainer(parsed, dataKey)
                } catch (_: Exception) {
                    // fall through to recovery passphrase
                }
            }
        }
        // 2) User recovery passphrase (new phone / reinstall without the old device key).
        val passphrase = passphraseOverride?.takeIf { it.isNotEmpty() } ?: secureStore.passphrase()
            ?: throw IllegalStateException("This backup needs its recovery passphrase on this phone. Enter it to restore.")
        val saltB64 = parsed.saltB64 ?: throw IllegalStateException("This backup has no recovery passphrase wrapping")
        val wrappedB64 = parsed.recoveryWrappedKeyB64 ?: throw IllegalStateException("This backup has no recovery passphrase wrapping")
        val salt = Base64.getDecoder().decode(saltB64)
        val derived = BackupCrypto.derivePassphraseKey(passphrase, salt, parsed.pbkdf2Iterations)
        val dataKey = try {
            BackupCrypto.unwrapKey(Base64.getDecoder().decode(wrappedB64), derived)
        } catch (e: Exception) {
            throw IllegalStateException("Wrong recovery passphrase, or the backup is corrupted")
        }
        return BackupCrypto.decryptContainer(parsed, dataKey)
    }

    suspend fun backupNow(): Unit = withContext(Dispatchers.IO) {
        val current = prefs.current()
        require(current.backupOwner.isNotBlank() && current.backupRepo.isNotBlank()) {
            "Connect GitHub first (Settings > GitHub cloud backup)"
        }
        prefs.setBackupStatus("uploading", "Preparing encrypted backup…")
        val gh = client()
        val snapshotJson = repository.snapshotJson()
        val now = System.currentTimeMillis()
        val container = buildContainer(snapshotJson, now)
        val containerBytes = container.toByteArray(Charsets.UTF_8)
        val existing = gh.listDirectory(current.backupOwner, current.backupRepo, BACKUP_DIR).map { it.name }.toSet()
        var fileName = backupFileName(now)
        var suffix = 2
        while (existing.contains(fileName)) {
            fileName = backupFileName(now).removeSuffix(".json") + "-$suffix.json"
            suffix++
        }
        val path = "$BACKUP_DIR/$fileName"
        try {
            gh.uploadFile(current.backupOwner, current.backupRepo, path, containerBytes, "LevelUp encrypted backup $fileName")
            val verified = gh.verifyUploaded(current.backupOwner, current.backupRepo, path, containerBytes)
            if (!verified) throw IllegalStateException("Upload verification failed (size/SHA mismatch on GitHub)")
        } catch (e: Exception) {
            prefs.setBackupStatus("failed", "Backup failed: ${e.message} — your previous backups are untouched.")
            throw e
        }
        val nextAttempt = now + CloudSchedulePolicy.BACKUP_INTERVAL_HOURS * 3_600_000L
        prefs.recordBackupSuccess(now, nextAttempt)
        prefs.setBackupStatus("idle", "Last backup uploaded and verified ($fileName).")
    }

    suspend fun listBackups(): List<BackupListItem> = withContext(Dispatchers.IO) {
        val current = prefs.current()
        if (current.backupOwner.isBlank()) return@withContext emptyList()
        val gh = client()
        gh.listDirectory(current.backupOwner, current.backupRepo, BACKUP_DIR)
            .sortedByDescending { it.name }
            .map { file ->
                BackupListItem(
                    name = file.name,
                    path = file.path,
                    size = file.size,
                    sha = file.sha,
                    createdAtMillis = parseCreatedAtMillis(file.name)
                )
            }
    }

    suspend fun restore(item: BackupListItem, passphraseOverride: String?) = withContext(Dispatchers.IO) {
        val current = prefs.current()
        val gh = client()
        // Safety snapshot of current local data first (encrypted file on this device + best-effort upload).
        val safetyJson = repository.snapshotJson()
        val safetyContainer = buildContainer(safetyJson, System.currentTimeMillis())
        try {
            File(context.filesDir, "safety-backup.json").writeText(safetyContainer, Charsets.UTF_8)
        } catch (_: Exception) {
        }
        try {
            val safetyName = backupFileName(System.currentTimeMillis()).replace("backup-", "safety-", ignoreCase = false)
            gh.uploadFile(
                current.backupOwner, current.backupRepo,
                "$BACKUP_DIR/$safetyName",
                safetyContainer.toByteArray(Charsets.UTF_8),
                "System safety snapshot before restore"
            )
        } catch (_: Exception) {
            // Local safety snapshot above still protects this device's current data.
        }
        val bytes = gh.downloadFile(current.backupOwner, current.backupRepo, item.path)
        val containerText = bytes.toString(Charsets.UTF_8)
        val plaintext = decryptContainerText(containerText, passphraseOverride)
        val snapshot: FullSnapshot = Backup.importJson(plaintext)
        if (snapshot.habits.isEmpty() && snapshot.transactions.isEmpty() && snapshot.completions.isEmpty()) {
            throw IllegalStateException("That backup contains no habits, history, or balance data")
        }
        repository.replaceAll(snapshot)
        snapshot.prefs?.let { imported -> prefs.applyImportedPrefs(imported) }
        val after = repository.snapshot()
        if (after.habits.size != snapshot.habits.size) {
            throw IllegalStateException("Restore verification failed: habit count ${after.habits.size} != ${snapshot.habits.size}. A safety snapshot was saved before restoring.")
        }
        prefs.setBackupStatus("idle", "Restored ${item.name}. Habits, history and balance were replaced; a safety snapshot was saved first.")
    }
}
