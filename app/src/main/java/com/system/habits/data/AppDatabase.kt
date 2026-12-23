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
        BalanceSettingsEntity::class,
        CategoryEntity::class,
        DayNoteEntity::class,
        DisciplineCycleEntity::class,
        DisciplineFailureEntity::class,
        DisciplineLevelEventEntity::class,
        RecoveryTaskEntity::class,
        DisciplineConfigEntity::class,
        FinanceAccountEntity::class,
        FinanceTransactionEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun habitDao(): HabitDao
    abstract fun completionDao(): CompletionDao
    abstract fun habitEventDao(): HabitEventDao
    abstract fun balanceDao(): BalanceDao
    abstract fun categoryDao(): CategoryDao
    abstract fun dayNoteDao(): DayNoteDao
    abstract fun disciplineDao(): DisciplineDao
    abstract fun financeDao(): FinanceDao

    companion object {
        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Finance is additive only: every v5 habit/Balance/discipline row is preserved untouched.
                db.execSQL("CREATE TABLE IF NOT EXISTS finance_accounts (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, type TEXT NOT NULL, openingPaise INTEGER NOT NULL, sortOrder INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS finance_transactions (id TEXT NOT NULL PRIMARY KEY, type TEXT NOT NULL, amountPaise INTEGER NOT NULL, accountId TEXT NOT NULL, counterpartyAccountId TEXT, category TEXT NOT NULL, epochDay INTEGER NOT NULL, description TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_finance_transactions_epochDay ON finance_transactions(epochDay)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_finance_transactions_accountId ON finance_transactions(accountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_finance_transactions_counterpartyAccountId ON finance_transactions(counterpartyAccountId)")
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Optional analytics fields are deliberately NULL for legacy rows.
                // Never infer or backfill durations from timestamps or reminder times.
                db.execSQL("ALTER TABLE habits ADD COLUMN plannedMinutes INTEGER")
                db.execSQL("ALTER TABLE completions ADD COLUMN actualMinutes INTEGER")
                db.execSQL("ALTER TABLE habit_events ADD COLUMN actualMinutes INTEGER")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS discipline_cycles (cycleId TEXT NOT NULL PRIMARY KEY, startedAt INTEGER NOT NULL, status TEXT NOT NULL, completedAt INTEGER NOT NULL, grossPenalty INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS discipline_failures (eventId TEXT NOT NULL PRIMARY KEY, habitId INTEGER NOT NULL, epochDay INTEGER NOT NULL, cycleId TEXT NOT NULL, active INTEGER NOT NULL, recordedAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_discipline_failures_epochDay ON discipline_failures(epochDay)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_discipline_failures_active ON discipline_failures(active)")
                db.execSQL("CREATE TABLE IF NOT EXISTS discipline_level_events (eventId TEXT NOT NULL PRIMARY KEY, cycleId TEXT NOT NULL, level INTEGER NOT NULL, triggerCount INTEGER NOT NULL, triggerThreshold INTEGER NOT NULL, pointsDeducted INTEGER NOT NULL, occurredAt INTEGER NOT NULL, triggerFailureIds TEXT NOT NULL, reversedAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS recovery_tasks (taskId TEXT NOT NULL PRIMARY KEY, cycleId TEXT NOT NULL, taskType TEXT NOT NULL, durationMinutes INTEGER NOT NULL, assignedAt INTEGER NOT NULL, completedAt INTEGER NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_recovery_tasks_cycleId_taskType ON recovery_tasks(cycleId, taskType)")
                db.execSQL("CREATE TABLE IF NOT EXISTS discipline_config (id INTEGER NOT NULL PRIMARY KEY, thresholdsCsv TEXT NOT NULL, deductionsCsv TEXT NOT NULL, studyMin INTEGER NOT NULL, studyMax INTEGER NOT NULL, walkMin INTEGER NOT NULL, walkMax INTEGER NOT NULL, challengeTypesCsv TEXT NOT NULL)")
                db.execSQL("INSERT OR IGNORE INTO discipline_config (id, thresholdsCsv, deductionsCsv, studyMin, studyMax, walkMin, walkMax, challengeTypesCsv) VALUES (1, '2,4,6,9,12', '10,25,50,75,100', 30, 60, 20, 45, 'STUDY,WALK,WORKSPACE,PLANNING')")
            }
        }
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // V3 habit fields; existing reminder fields untouched.
                db.execSQL("ALTER TABLE habits ADD COLUMN trackType TEXT NOT NULL DEFAULT 'YES_NO'")
                db.execSQL("ALTER TABLE habits ADD COLUMN targetValue REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE habits ADD COLUMN unit TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE habits ADD COLUMN countRule TEXT NOT NULL DEFAULT 'TARGET_ONLY'")
                db.execSQL("ALTER TABLE habits ADD COLUMN categoryId INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habits ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habits ADD COLUMN paused INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habits ADD COLUMN startEpochDay INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habits ADD COLUMN endEpochDay INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habits ADD COLUMN monthlyDay INTEGER NOT NULL DEFAULT 1")
                db.execSQL("UPDATE habits SET trackType='QUIT' WHERE habitType='BAD'")
                db.execSQL("ALTER TABLE completions ADD COLUMN value REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE completions ADD COLUMN status TEXT NOT NULL DEFAULT 'DONE'")
                db.execSQL("CREATE TABLE IF NOT EXISTS categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, color INTEGER NOT NULL, sortOrder INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS day_notes (epochDay INTEGER PRIMARY KEY NOT NULL, note TEXT NOT NULL, updatedAt INTEGER NOT NULL)")
            }
        }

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
