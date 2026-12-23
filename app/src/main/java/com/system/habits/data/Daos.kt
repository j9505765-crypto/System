package com.system.habits.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits ORDER BY sortOrder ASC, createdAt ASC")
    fun observeAll(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun byId(id: Long): HabitEntity?

    @Query("SELECT * FROM habits ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun listAll(): List<HabitEntity>

    @Query("SELECT COUNT(*) FROM habits")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM habits")
    suspend fun maxSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(habit: HabitEntity): Long

    // Updates must go through @Update, never REPLACE: SQLite REPLACE deletes
    // the conflicting row first, which would cascade-delete the habit's
    // completions and events on every edit or reorder.
    @Update
    suspend fun update(habit: HabitEntity)

    @Query("DELETE FROM habits WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM habits")
    suspend fun deleteAll()

    @Query("UPDATE habits SET archived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("UPDATE habits SET paused = :paused WHERE id = :id")
    suspend fun setPaused(id: Long, paused: Boolean)

    @Query("UPDATE habits SET categoryId = :categoryId WHERE id = :id")
    suspend fun setCategory(id: Long, categoryId: Long)
}

@Dao
interface CompletionDao {
    @Query("SELECT * FROM completions ORDER BY epochDay DESC")
    fun observeAll(): Flow<List<CompletionEntity>>

    @Query("SELECT * FROM completions WHERE habitId = :habitId ORDER BY epochDay DESC")
    fun observeForHabit(habitId: Long): Flow<List<CompletionEntity>>

    @Query("SELECT * FROM completions WHERE habitId = :habitId ORDER BY epochDay DESC")
    suspend fun listForHabit(habitId: Long): List<CompletionEntity>

    @Query("SELECT * FROM completions WHERE habitId = :habitId AND epochDay = :epochDay")
    suspend fun onDay(habitId: Long, epochDay: Long): CompletionEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(completion: CompletionEntity): Long

    @Query("DELETE FROM completions WHERE habitId = :habitId AND epochDay = :epochDay")
    suspend fun deleteOnDay(habitId: Long, epochDay: Long)

    @Query("SELECT COUNT(*) FROM completions")
    suspend fun count(): Int

    @Query("DELETE FROM completions")
    suspend fun deleteAll()

    @Update
    suspend fun update(completion: CompletionEntity)
}

@Dao
interface HabitEventDao {
    @Query("SELECT * FROM habit_events ORDER BY occurredAt DESC")
    fun observeAll(): Flow<List<HabitEventEntity>>

    @Query("SELECT * FROM habit_events WHERE habitId = :habitId ORDER BY occurredAt DESC")
    fun observeForHabit(habitId: Long): Flow<List<HabitEventEntity>>

    @Query("SELECT * FROM habit_events WHERE habitId = :habitId ORDER BY occurredAt DESC")
    suspend fun listForHabit(habitId: Long): List<HabitEventEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(event: HabitEventEntity): Long

    @Update
    suspend fun update(event: HabitEventEntity)

    @Query("DELETE FROM habit_events WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COALESCE(SUM(occurrenceCount), 0) FROM habit_events WHERE habitId = :habitId AND epochDay = :epochDay")
    suspend fun occurrenceCountOnDay(habitId: Long, epochDay: Long): Int

    @Query("SELECT * FROM habit_events WHERE habitId = :habitId AND epochDay = :epochDay ORDER BY occurredAt DESC LIMIT 1")
    suspend fun latestOnDay(habitId: Long, epochDay: Long): HabitEventEntity?

    @Query("SELECT COUNT(*) FROM habit_events")
    suspend fun count(): Int

    @Query("DELETE FROM habit_events")
    suspend fun deleteAll()
}

@Dao
interface BalanceDao {
    @Query("SELECT * FROM balance_transactions ORDER BY occurredAt DESC, id DESC")
    fun observeTransactions(): Flow<List<BalanceTransactionEntity>>

    @Query("SELECT * FROM balance_transactions ORDER BY occurredAt DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<BalanceTransactionEntity>>

    @Query("SELECT * FROM balance_transactions WHERE referenceKey = :referenceKey")
    suspend fun byReferenceKey(referenceKey: String): BalanceTransactionEntity?

    @Query("SELECT * FROM balance_transactions WHERE habitId = :habitId ORDER BY occurredAt DESC")
    fun observeForHabit(habitId: Long): Flow<List<BalanceTransactionEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransaction(tx: BalanceTransactionEntity): Long

    @Query("SELECT * FROM balance_transactions WHERE habitId = :habitId ORDER BY occurredAt ASC, id ASC")
    suspend fun listForHabit(habitId: Long): List<BalanceTransactionEntity>

    @Query("SELECT points FROM balance_transactions")
    suspend fun allPoints(): List<Long>

    @Query("SELECT COUNT(*) FROM balance_transactions")
    suspend fun transactionCount(): Int

    @Query("DELETE FROM balance_transactions")
    suspend fun deleteAllTransactions()

    @Query("SELECT * FROM balance_settings WHERE id = 1")
    fun observeSettings(): Flow<BalanceSettingsEntity?>

    @Query("SELECT * FROM balance_settings WHERE id = 1")
    suspend fun getSettings(): BalanceSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: BalanceSettingsEntity)

    @Query("DELETE FROM balance_settings")
    suspend fun deleteAllSettings()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(category: CategoryEntity): Long

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE habits SET categoryId = 0 WHERE categoryId = :id")
    suspend fun clearHabits(id: Long)

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface DayNoteDao {
    @Query("SELECT * FROM day_notes ORDER BY epochDay DESC")
    fun observeAll(): Flow<List<DayNoteEntity>>

    @Query("SELECT * FROM day_notes WHERE epochDay = :epochDay")
    suspend fun onDay(epochDay: Long): DayNoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: DayNoteEntity)

    @Query("DELETE FROM day_notes WHERE epochDay = :epochDay")
    suspend fun deleteOnDay(epochDay: Long)

    @Query("DELETE FROM day_notes")
    suspend fun deleteAll()
}

@Dao
interface DisciplineDao {
    @Query("SELECT * FROM discipline_cycles ORDER BY startedAt DESC") fun observeCycles(): Flow<List<DisciplineCycleEntity>>
    @Query("SELECT * FROM discipline_cycles ORDER BY startedAt DESC") suspend fun listCycles(): List<DisciplineCycleEntity>
    @Query("SELECT * FROM discipline_cycles WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1") suspend fun activeCycle(): DisciplineCycleEntity?
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertCycle(cycle: DisciplineCycleEntity): Long
    @Update suspend fun updateCycle(cycle: DisciplineCycleEntity)
    @Query("SELECT * FROM discipline_failures ORDER BY epochDay DESC") fun observeFailures(): Flow<List<DisciplineFailureEntity>>
    @Query("SELECT * FROM discipline_failures ORDER BY epochDay DESC") suspend fun listFailures(): List<DisciplineFailureEntity>
    @Query("SELECT * FROM discipline_failures WHERE eventId = :eventId") suspend fun failure(eventId: String): DisciplineFailureEntity?
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertFailure(event: DisciplineFailureEntity): Long
    @Update suspend fun updateFailure(event: DisciplineFailureEntity)
    @Query("SELECT * FROM discipline_level_events ORDER BY occurredAt DESC") fun observeLevels(): Flow<List<DisciplineLevelEventEntity>>
    @Query("SELECT * FROM discipline_level_events ORDER BY occurredAt DESC") suspend fun listLevels(): List<DisciplineLevelEventEntity>
    @Query("SELECT * FROM discipline_level_events WHERE eventId = :eventId") suspend fun levelEvent(eventId: String): DisciplineLevelEventEntity?
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertLevel(event: DisciplineLevelEventEntity): Long
    @Update suspend fun updateLevel(event: DisciplineLevelEventEntity)
    @Query("SELECT * FROM recovery_tasks ORDER BY assignedAt DESC") fun observeTasks(): Flow<List<RecoveryTaskEntity>>
    @Query("SELECT * FROM recovery_tasks WHERE cycleId = :cycleId ORDER BY assignedAt ASC") suspend fun tasksForCycle(cycleId: String): List<RecoveryTaskEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertTask(task: RecoveryTaskEntity): Long
    @Update suspend fun updateTask(task: RecoveryTaskEntity)
    @Query("SELECT * FROM discipline_config WHERE id = 1") fun observeConfig(): Flow<DisciplineConfigEntity?>
    @Query("SELECT * FROM discipline_config WHERE id = 1") suspend fun getConfig(): DisciplineConfigEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveConfig(config: DisciplineConfigEntity)
    @Query("DELETE FROM discipline_cycles") suspend fun deleteCycles()
    @Query("DELETE FROM discipline_failures") suspend fun deleteFailures()
    @Query("DELETE FROM discipline_level_events") suspend fun deleteLevels()
    @Query("DELETE FROM recovery_tasks") suspend fun deleteTasks()
    @Query("DELETE FROM discipline_config") suspend fun deleteConfig()
}


@Dao
interface FinanceDao {
    @Query("SELECT * FROM finance_accounts ORDER BY sortOrder ASC, id ASC")
    fun observeAccounts(): Flow<List<FinanceAccountEntity>>

    @Query("SELECT * FROM finance_accounts ORDER BY sortOrder ASC, id ASC")
    suspend fun listAccounts(): List<FinanceAccountEntity>

    @Query("SELECT * FROM finance_accounts WHERE id = :id")
    suspend fun accountById(id: String): FinanceAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: FinanceAccountEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAccount(account: FinanceAccountEntity): Long

    @Update
    suspend fun updateAccount(account: FinanceAccountEntity)

    @Query("DELETE FROM finance_accounts") suspend fun deleteAllAccounts()

    @Query("SELECT * FROM finance_transactions ORDER BY epochDay DESC, createdAt DESC, id DESC")
    fun observeTransactions(): Flow<List<FinanceTransactionEntity>>

    @Query("SELECT * FROM finance_transactions ORDER BY epochDay DESC, createdAt DESC, id DESC")
    suspend fun listTransactions(): List<FinanceTransactionEntity>

    @Query("SELECT * FROM finance_transactions WHERE id = :id")
    suspend fun transactionById(id: String): FinanceTransactionEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransaction(tx: FinanceTransactionEntity): Long

    @Update
    suspend fun updateTransaction(tx: FinanceTransactionEntity)

    @Query("DELETE FROM finance_transactions WHERE id = :id")
    suspend fun deleteTransaction(id: String)

    @Query("DELETE FROM finance_transactions") suspend fun deleteAllTransactions()
}
