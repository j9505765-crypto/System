package com.system.habits

import android.app.Application
import androidx.room.Room
import androidx.work.WorkManager
import java.io.File
import java.security.KeyStore
import com.system.habits.data.AppDatabase
import com.system.habits.data.HabitRepository
import com.system.habits.data.PrefsRepository

class SystemApplication : Application() {
    lateinit var database: AppDatabase
        private set
    lateinit var repository: HabitRepository
        private set

    override fun onCreate() {
        super.onCreate()
        clearLegacyCloudState()
        database = Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "system.db"
        ).addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6).build()
        repository = HabitRepository(database, PrefsRepository(applicationContext))
    }

    /**
     * v3.2.0 local-only migration, run once on every launch (all steps are
     * idempotent no-ops after the first run): cancel the old ~5-hour GitHub
     * backup job, delete the Keystore-encrypted secret store file and its
     * Keystore key, and remove the leftover safety-backup file. Local habits,
     * history and Balance in Room/DataStore are never touched here.
     */
    private fun clearLegacyCloudState() {
        try {
            WorkManager.getInstance(applicationContext).cancelUniqueWork("system-cloud-backup")
        } catch (_: Exception) {
        }
        try {
            applicationContext.deleteSharedPreferences("system_secure")
        } catch (_: Exception) {
        }
        try {
            val keyStore = KeyStore.getInstance("AndroidKeyStore")
            keyStore.load(null)
            keyStore.deleteEntry("system_device_backup_key")
        } catch (_: Exception) {
        }
        try {
            File(filesDir, "safety-backup.json").delete()
        } catch (_: Exception) {
        }
    }
}
