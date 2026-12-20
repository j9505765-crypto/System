package com.system.habits.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        HabitEntity::class,
        CompletionEntity::class,
        HabitEventEntity::class,
        BalanceTransactionEntity::class,
        BalanceSettingsEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun habitDao(): HabitDao
    abstract fun completionDao(): CompletionDao
    abstract fun habitEventDao(): HabitEventDao
    abstract fun balanceDao(): BalanceDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE habits ADD COLUMN habitType TEXT NOT NULL DEFAULT 'GOOD'")
                db.execSQL("ALTER TABLE habits ADD COLUMN rewardPoints INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habits ADD COLUMN missedPenalty INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habits ADD COLUMN avoidanceReward INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habits ADD COLUMN occurrencePenalty INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habits ADD COLUMN penaltyFrequency TEXT NOT NULL DEFAULT 'PER_OCCURRENCE'")
                db.execSQL("ALTER TABLE habits ADD COLUMN customPenaltyEvery INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE habits ADD COLUMN scoringStartEpochDay INTEGER NOT NULL DEFAULT 0")
                // Scoring starts today for migrated habits: no retroactive missed penalties.
                db.execSQL("UPDATE habits SET scoringStartEpochDay = CAST(strftime('%s','now') AS INTEGER) / 86400")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS habit_events (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "habitId INTEGER NOT NULL, " +
                        "epochDay INTEGER NOT NULL, " +
                        "occurredAt INTEGER NOT NULL, " +
                        "occurrenceCount INTEGER NOT NULL, " +
                        "description TEXT NOT NULL, " +
                        "penaltyPoints INTEGER NOT NULL, " +
                        "FOREIGN KEY(habitId) REFERENCES habits(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_habit_events_habitId_epochDay ON habit_events (habitId, epochDay)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS balance_transactions (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "referenceKey TEXT NOT NULL, " +
                        "type TEXT NOT NULL, " +
                        "habitId INTEGER, " +
                        "habitName TEXT NOT NULL, " +
                        "points INTEGER NOT NULL, " +
                        "epochDay INTEGER NOT NULL, " +
                        "occurredAt INTEGER NOT NULL, " +
                        "description TEXT NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_balance_transactions_referenceKey ON balance_transactions (referenceKey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_balance_transactions_occurredAt ON balance_transactions (occurredAt)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS balance_settings (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "balance INTEGER NOT NULL, " +
                        "chargeAmount INTEGER NOT NULL, " +
                        "intervalMillis INTEGER NOT NULL, " +
                        "lastProcessedTimestamp INTEGER NOT NULL, " +
                        "nextChargeTimestamp INTEGER NOT NULL, " +
                        "processingStartEpochDay INTEGER NOT NULL)"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO balance_settings (id, balance, chargeAmount, intervalMillis, lastProcessedTimestamp, nextChargeTimestamp, processingStartEpochDay) " +
                        "VALUES (1, 0, 25, 86400000, 0, 0, 0)"
                )
            }
        }
    }
}
