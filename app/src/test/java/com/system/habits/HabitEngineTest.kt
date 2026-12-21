package com.system.habits

import android.content.Context
import android.content.pm.PackageManager
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.system.habits.data.AppDatabase
import com.system.habits.data.CountMeasureRule
import com.system.habits.data.HabitEntity
import com.system.habits.data.HabitRepository
import com.system.habits.data.HabitType
import com.system.habits.data.PenaltyFrequency
import com.system.habits.data.PrefsRepository
import com.system.habits.data.ScheduleType
import com.system.habits.data.TrackType
import com.system.habits.data.TransactionType
import com.system.habits.ui.BalanceLogic
import com.system.habits.ui.completionPercent
import com.system.habits.ui.computeStreaks
import com.system.habits.ui.weekRange
import com.system.habits.ui.weekdayBit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * Repository-level habit-engine tests on a real Room database (Robolectric).
 * Dates are relative to LocalDate.now() because the repository uses the real
 * clock for "today". Covers the points-engine scenarios: completion rewards,
 * duplicate prevention, undo/re-complete, missed penalties, unscheduled days,
 * config-change immutability, restart persistence, negative-balance charges,
 * multiple habits, bad habits, quantified deltas, DB-failure rollback,
 * grid/statistics agreement, and Reset App.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HabitEngineTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var prefs: PrefsRepository
    private lateinit var repo: HabitRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = newPrefs()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = HabitRepository(db, prefs)
        runBlocking { repo.ensureInitialized() }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun newPrefs(): PrefsRepository {
        val file = File(context.cacheDir, "engine-test-${System.nanoTime()}.preferences_pb")
        file.delete()
        return PrefsRepository(PreferenceDataStoreFactory.create(produceFile = { file }))
    }

    private fun millisAt(date: LocalDate, hour: Int = 8): Long =
        date.atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun balance(): Long = runBlocking {
        BalanceLogic.balanceFromTransactions(repo.transactionsFlow.first())
    }

    private fun txs() = runBlocking { repo.transactionsFlow.first() }
    private fun txPointsInOrder() = txs().sortedBy { it.id }.map { it.points }
    private fun habitList() = runBlocking { repo.habitsFlow.first() }
    private fun completionList() = runBlocking { repo.completionsFlow.first() }

    private fun goodHabit(
        name: String = "Wake up early",
        reward: Long = 20,
        missed: Long = 0,
        schedule: ScheduleType = ScheduleType.DAILY,
        weekdaysMask: Int = 0,
        weeklyTarget: Int = 1,
        createdDaysAgo: Long = 0,
        scoringDaysAgo: Long? = null,
        track: TrackType = TrackType.YES_NO,
        target: Double = 1.0,
        rule: CountMeasureRule = CountMeasureRule.TARGET_ONLY,
        unit: String = ""
    ): Long {
        val today = LocalDate.now()
        val habit = HabitEntity(
            name = name,
            color = 0xFF2196F3.toInt(),
            scheduleType = schedule.name,
            weekdaysMask = weekdaysMask,
            weeklyTarget = weeklyTarget,
            habitType = HabitType.GOOD.name,
            rewardPoints = reward,
            missedPenalty = missed,
            scoringStartEpochDay = scoringDaysAgo?.let { today.minusDays(it).toEpochDay() } ?: 0L,
            trackType = track.name,
            targetValue = target,
            countRule = rule.name,
            unit = unit,
            createdAt = millisAt(today.minusDays(createdDaysAgo))
        )
        return runBlocking { repo.addHabit(habit) }
    }

    private fun badHabit(
        name: String = "Junk food",
        avoidance: Long = 15,
        occurrencePenalty: Long = 20,
        frequency: PenaltyFrequency = PenaltyFrequency.PER_OCCURRENCE,
        customEvery: Long = 1
    ): Long {
        val habit = HabitEntity(
            name = name,
            color = 0xFFF44336.toInt(),
            habitType = HabitType.BAD.name,
            trackType = TrackType.QUIT.name,
            avoidanceReward = avoidance,
            occurrencePenalty = occurrencePenalty,
            penaltyFrequency = frequency.name,
            customPenaltyEvery = customEvery
        )
        return runBlocking { repo.addHabit(habit) }
    }

    // Scenario 1+2: create a +20 habit, complete it, balance increases by 20.
    @Test
    fun createHabit_complete_creditsRewardAndCachedBalanceAgrees() {
        val today = LocalDate.now()
        val id = goodHabit(reward = 20)
        assertTrue(id > 0)
        val delta = runBlocking { repo.setCompleted(id, today, true) }
        assertEquals(20L, delta)
        assertEquals(20L, balance())
        assertEquals(20L, runBlocking { db.balanceDao().getSettings() }?.balance)
        assertEquals(listOf(20L), txPointsInOrder())
        assertEquals(1, completionList().count { it.habitId == id && !it.isSkipped() })
    }

    // Scenario 3: completing again / double taps never double-reward.
    @Test
    fun completeAgain_noDuplicateReward() {
        val today = LocalDate.now()
        val id = goodHabit(reward = 20)
        runBlocking { repo.setCompleted(id, today, true) }
        val second = runBlocking { repo.setCompleted(id, today, true) }
        val third = runBlocking { repo.setCompleted(id, today, true) }
        assertEquals(0L, second)
        assertEquals(0L, third)
        assertEquals(20L, balance())
        assertEquals(1, txs().size)
    }

    // Scenario 4+5: undo reverses exactly, re-complete awards exactly once.
    @Test
    fun undo_reversesReward_recompleteAwardsOnce_historyAppendOnly() {
        val today = LocalDate.now()
        val id = goodHabit(reward = 20)
        runBlocking { repo.setCompleted(id, today, true) }
        val undoDelta = runBlocking { repo.setCompleted(id, today, false) }
        assertEquals(-20L, undoDelta)
        assertEquals(0L, balance())
        assertTrue(completionList().none { it.habitId == id })
        val redoDelta = runBlocking { repo.setCompleted(id, today, true) }
        assertEquals(20L, redoDelta)
        assertEquals(20L, balance())
        // Append-only history: reward, reversal, reward — nothing edited away.
        assertEquals(listOf(20L, -20L, 20L), txPointsInOrder())
    }

    // Scheduled-day gating: completing an unscheduled day records the day but pays nothing.
    @Test
    fun unscheduledDay_completionPaysNoReward() {
        val today = LocalDate.now()
        val notTodayMask = weekdayBit(today.minusDays(1))
        val id = goodHabit(
            reward = 20,
            schedule = ScheduleType.WEEKDAYS,
            weekdaysMask = notTodayMask
        )
        val delta = runBlocking { repo.setCompleted(id, today, true) }
        assertEquals(0L, delta)
        assertEquals(0L, balance())
        assertTrue(txs().isEmpty())
    }

    // Scenario 6: missed scheduled days penalised once per habit/date, even across repeated processing.
    @Test
    fun missedDays_penalisedOncePerDate_lateCompletionReversesOnce() {
        val today = LocalDate.now()
        val id = goodHabit(reward = 20, missed = 10, createdDaysAgo = 2, scoringDaysAgo = 2)
        runBlocking { repo.processGoodMissed(today) }
        runBlocking { repo.processGoodMissed(today) }
        assertEquals(-20L, balance())
        assertEquals(2, txs().count { it.habitId == id && it.type == TransactionType.GOOD_MISSED_PENALTY.name })

        // Completing a missed day late pays the reward and reverses that day's penalty exactly once.
        val lateDelta = runBlocking { repo.setCompleted(id, today.minusDays(2), true) }
        assertEquals(30L, lateDelta)
        assertEquals(10L, balance())
        val again = runBlocking { repo.setCompleted(id, today.minusDays(2), true) }
        assertEquals(0L, again)
        assertEquals(10L, balance())
    }

    // Scenario 7: unscheduled days never generate missed penalties.
    @Test
    fun unscheduledDays_noMissedPenalty() {
        val today = LocalDate.now()
        // Scheduled only on today's weekday: no scheduled day exists in [today-2, today-1].
        val id = goodHabit(
            missed = 10,
            schedule = ScheduleType.WEEKDAYS,
            weekdaysMask = weekdayBit(today),
            createdDaysAgo = 2,
            scoringDaysAgo = 2
        )
        runBlocking { repo.processGoodMissed(today) }
        assertTrue(txs().none { it.habitId == id })
        assertEquals(0L, balance())
    }

    // Grace period: missed days inside the grace window are not penalised.
    @Test
    fun gracePeriod_respected() {
        val today = LocalDate.now()
        val id = goodHabit(missed = 10, createdDaysAgo = 2, scoringDaysAgo = 2)
        runBlocking { prefs.setGraceDays(5) }
        runBlocking { repo.processGoodMissed(today) }
        assertTrue(txs().none { it.habitId == id })
    }

    // Skipped days are not missed days.
    @Test
    fun skippedDays_notPenalised() {
        val today = LocalDate.now()
        val id = goodHabit(missed = 10, createdDaysAgo = 3, scoringDaysAgo = 3)
        runBlocking {
            prefs.setGraceDays(30)
            repo.setSkipped(id, today.minusDays(3), true)
            repo.setSkipped(id, today.minusDays(2), true)
            repo.setSkipped(id, today.minusDays(1), true)
            prefs.setGraceDays(0)
            repo.processGoodMissed(today)
        }
        assertTrue(txs().none { it.habitId == id })
        assertEquals(0L, balance())
    }

    // Weekly habits: one missed-week penalty, reversed by at most one late completion.
    @Test
    fun weeklyMissedPenalty_lateReversalExactlyOnce() {
        val today = LocalDate.now()
        val lastMonday = weekRange(today).first.minusWeeks(1)
        val createdAgo = today.toEpochDay() - lastMonday.toEpochDay()
        val id = goodHabit(
            reward = 20,
            missed = 10,
            schedule = ScheduleType.WEEKLY,
            weeklyTarget = 1,
            createdDaysAgo = createdAgo,
            scoringDaysAgo = createdAgo
        )
        runBlocking { repo.processGoodMissed(today) }
        assertEquals(-10L, balance())
        val firstLate = runBlocking { repo.setCompleted(id, lastMonday.plusDays(1), true) }
        assertEquals(30L, firstLate) // +20 reward, +10 missed reversal
        val secondLate = runBlocking { repo.setCompleted(id, lastMonday.plusDays(3), true) }
        assertEquals(20L, secondLate) // reward only; reversal already applied
        assertEquals(40L, balance())
    }

    // Scenario 8: changing reward config never rewrites history; undo uses the credited amount.
    @Test
    fun configChange_historicalTransactionsUnchanged() {
        val today = LocalDate.now()
        val id = goodHabit(reward = 20)
        runBlocking { repo.setCompleted(id, today, true) }
        val stored = habitList().single { it.id == id }
        runBlocking { repo.updateHabit(stored.copy(rewardPoints = 50)) }
        assertEquals(listOf(20L), txPointsInOrder())
        assertEquals(20L, balance())
        val undoDelta = runBlocking { repo.setCompleted(id, today, false) }
        assertEquals(-20L, undoDelta) // reverses the amount actually credited, not the new setting
        val redoDelta = runBlocking { repo.setCompleted(id, today, true) }
        assertEquals(50L, redoDelta) // future completions use the new config
        assertEquals(listOf(20L, -20L, 50L), txPointsInOrder())
    }

    // Scenario 11: multiple habits on the same day sum correctly.
    @Test
    fun multipleHabitsSameDay_sumCorrectly() {
        val today = LocalDate.now()
        val a = goodHabit(name = "A", reward = 20)
        val b = goodHabit(name = "B", reward = 15)
        val c = goodHabit(name = "C", reward = 5)
        runBlocking {
            repo.setCompleted(a, today, true)
            repo.setCompleted(b, today, true)
            repo.setCompleted(c, today, true)
        }
        assertEquals(40L, balance())
        runBlocking { repo.setCompleted(b, today, false) }
        assertEquals(25L, balance())
    }

    // Scenario 12 (avoidance): bad-habit avoided completion pays once, undo reverses it.
    @Test
    fun badHabit_avoidanceRewardAndUndo() {
        val today = LocalDate.now()
        val id = badHabit(avoidance = 15)
        val delta = runBlocking { repo.setCompleted(id, today, true) }
        assertEquals(15L, delta)
        val again = runBlocking { repo.setCompleted(id, today, true) }
        assertEquals(0L, again)
        val undo = runBlocking { repo.setCompleted(id, today, false) }
        assertEquals(-15L, undo)
        assertEquals(0L, balance())
        assertEquals(listOf(15L, -15L), txPointsInOrder())
    }

    // Scenario 12 (occurrences): per-occurrence, per-day and custom penalties, incl. undo-then-record.
    @Test
    fun badHabit_occurrencePenaltiesPerRule() {
        val today = LocalDate.now()
        val base = System.currentTimeMillis()

        val perOcc = badHabit(name = "PerOcc", avoidance = 0, occurrencePenalty = 20)
        assertEquals(-20L, runBlocking { repo.recordOccurrence(perOcc, today, base + 1) })
        assertEquals(-20L, runBlocking { repo.recordOccurrence(perOcc, today, base + 2) })

        val perDay = badHabit(
            name = "PerDay", avoidance = 0, occurrencePenalty = 20,
            frequency = PenaltyFrequency.PER_DAY
        )
        assertEquals(-20L, runBlocking { repo.recordOccurrence(perDay, today, base + 3) })
        assertEquals(0L, runBlocking { repo.recordOccurrence(perDay, today, base + 4) })
        // Undo the unpenalised latest event, then the penalised one (reversal), then record again.
        assertEquals(0L, runBlocking { repo.removeLastOccurrence(perDay, today) })
        assertEquals(20L, runBlocking { repo.removeLastOccurrence(perDay, today) })
        assertEquals(-20L, runBlocking { repo.recordOccurrence(perDay, today, base + 5) })

        val custom = badHabit(
            name = "Custom", avoidance = 0, occurrencePenalty = 15,
            frequency = PenaltyFrequency.CUSTOM, customEvery = 2
        )
        assertEquals(0L, runBlocking { repo.recordOccurrence(custom, today, base + 6) })
        assertEquals(-15L, runBlocking { repo.recordOccurrence(custom, today, base + 7) })
        assertEquals(0L, runBlocking { repo.recordOccurrence(custom, today, base + 8) })
        assertEquals(-15L, runBlocking { repo.recordOccurrence(custom, today, base + 9) })

        // Bad habits are never assumed from non-opening: no avoidance/missed rows appear for them.
        runBlocking { repo.processGoodMissed(today) }
        assertEquals(-90L, balance())
    }

    // Count TARGET_ONLY: lowering a value below target deducts; raising again credits.
    @Test
    fun quantifiedTargetOnly_upDownAroundTarget() {
        val today = LocalDate.now()
        val id = goodHabit(
            reward = 20, track = TrackType.COUNT, target = 10.0,
            rule = CountMeasureRule.TARGET_ONLY, unit = "pages"
        )
        assertEquals(20L, runBlocking { repo.setValue(id, today, 10.0) })
        assertEquals(0L, runBlocking { repo.setValue(id, today, 10.0) })
        assertEquals(-20L, runBlocking { repo.setValue(id, today, 5.0) })
        assertEquals(0L, balance())
        assertEquals(20L, runBlocking { repo.setValue(id, today, 10.0) })
        // Undo via setCompleted(false) on a quantified habit also reverses.
        assertEquals(-20L, runBlocking { repo.setCompleted(id, today, false) })
        assertTrue(completionList().none { it.habitId == id })
        assertEquals(20L, runBlocking { repo.setValue(id, today, 10.0) })
        assertEquals(20L, balance())
    }

    // Count PROPORTIONAL: partial progress pays proportionally, corrections settle to the new value.
    @Test
    fun quantifiedProportional_partialDeltas() {
        val today = LocalDate.now()
        val id = goodHabit(
            reward = 20, track = TrackType.COUNT, target = 10.0,
            rule = CountMeasureRule.PROPORTIONAL, unit = "pages"
        )
        assertEquals(10L, runBlocking { repo.setValue(id, today, 5.0) })
        assertEquals(5L, runBlocking { repo.setValue(id, today, 7.5) })
        assertEquals(-10L, runBlocking { repo.setValue(id, today, 2.5) })
        assertEquals(5L, balance())
    }

    // Skip-after-done reverses the reward; completing a skipped day converts it and pays once.
    @Test
    fun skipAfterDone_reverses_thenCompleteSkippedPaysOnce() {
        val today = LocalDate.now()
        val id = goodHabit(reward = 20)
        runBlocking { repo.setCompleted(id, today, true) }
        val skipDelta = runBlocking { repo.setSkipped(id, today, true) }
        assertEquals(-20L, skipDelta)
        assertEquals(0L, balance())
        assertEquals("SKIPPED", completionList().single { it.habitId == id }.status)
        val completeDelta = runBlocking { repo.setCompleted(id, today, true) }
        assertEquals(20L, completeDelta)
        assertTrue(completionList().single { it.habitId == id }.status == "DONE")
        assertEquals(20L, balance())
    }

    // Scenario 10: negative balance charges -25 every 24h while negative, no duplicates, stops at >= 0.
    @Test
    fun negativeBalance_autoChargeRules() {
        val base = System.currentTimeMillis()
        runBlocking { repo.manualCorrection(-10, "Test deduction") }
        assertEquals(-10L, balance())
        runBlocking { repo.processAutoCharges(base + 25L * 3_600_000L) }
        assertEquals(-35L, balance())
        // Same moment again: no duplicate charge for the same period.
        runBlocking { repo.processAutoCharges(base + 25L * 3_600_000L) }
        assertEquals(-35L, balance())
        runBlocking { repo.processAutoCharges(base + 49L * 3_600_000L) }
        assertEquals(-60L, balance())
        val charges = txs().filter { it.type == TransactionType.AUTO_NEGATIVE_CHARGE.name }
        assertEquals(2, charges.size)
        assertTrue(charges.all { it.points == -25L })
        // Back above zero: charging stops permanently.
        runBlocking { repo.manualCorrection(200, "Test recovery") }
        runBlocking { repo.processAutoCharges(base + 200L * 3_600_000L) }
        assertEquals(140L, balance())
        assertEquals(2, txs().count { it.type == TransactionType.AUTO_NEGATIVE_CHARGE.name })
    }

    // Scenario 13: a DB failure mid-operation rolls back completion, transaction and balance together.
    @Test
    fun dbFailure_rollsBackEntireOperation() {
        val today = LocalDate.now()
        val id = goodHabit(reward = 20)
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_tx BEFORE INSERT ON balance_transactions " +
                "BEGIN SELECT RAISE(ABORT, 'injected failure'); END"
        )
        assertThrows(Exception::class.java) {
            runBlocking { repo.setCompleted(id, today, true) }
        }
        assertTrue(completionList().isEmpty())
        assertTrue(txs().isEmpty())
        assertEquals(0L, balance())
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER fail_tx")
        assertEquals(20L, runBlocking { repo.setCompleted(id, today, true) })
        assertEquals(20L, balance())
    }

    // Scenario 14: grid/streak/statistics aggregates agree with the saved completion rows.
    @Test
    fun gridAndStatistics_matchSavedRecords() {
        val today = LocalDate.now()
        val id = goodHabit(reward = 10, missed = 0, createdDaysAgo = 3, scoringDaysAgo = 3)
        val habit = habitList().single { it.id == id }
        runBlocking {
            repo.setCompleted(id, today.minusDays(3), true)
            repo.setCompleted(id, today.minusDays(2), true)
            repo.setCompleted(id, today.minusDays(1), true)
            repo.setCompleted(id, today, true)
        }
        val doneDates = completionList()
            .filter { it.habitId == id && !it.isSkipped() }
            .map { LocalDate.ofEpochDay(it.epochDay) }
            .toSet()
        assertEquals(4, doneDates.size)
        val streaks = computeStreaks(habit, doneDates, today)
        assertEquals(4, streaks.current)
        assertEquals(4, streaks.best)
        assertEquals(100, completionPercent(habit, doneDates, today))
        val all = txs()
        assertEquals(40L, BalanceLogic.balanceFromTransactions(all))
        assertEquals(40L, BalanceLogic.totalEarned(all))
        assertEquals(10L, BalanceLogic.netOnDay(all, today.toEpochDay()))
    }

    // Creation / editing / archiving / deletion lifecycle.
    @Test
    fun habitLifecycle_createEditArchiveDelete_preservesLedger() {
        val today = LocalDate.now()
        val id = goodHabit(reward = 20)
        runBlocking { repo.setCompleted(id, today, true) }
        val stored = habitList().single { it.id == id }
        runBlocking { repo.updateHabit(stored.copy(name = "Renamed")) }
        assertEquals("Renamed", habitList().single { it.id == id }.name)
        // Editing must never cascade-delete history (regression: REPLACE-based upsert did).
        assertEquals(1, completionList().count { it.habitId == id && !it.isSkipped() })
        runBlocking { repo.moveHabit(id, 1) }
        assertEquals(1, completionList().count { it.habitId == id && !it.isSkipped() })
        runBlocking { repo.setArchived(id, true) }
        assertFalse(com.system.habits.ui.isScheduledOn(habitList().single { it.id == id }, today))
        runBlocking { repo.deleteHabit(id) }
        assertTrue(habitList().isEmpty())
        assertTrue(completionList().isEmpty()) // completions cascade with the habit
        // Ledger rows survive with their snapshot name: balance still matches transactions.
        assertEquals(20L, balance())
    }

    private fun fileDb(file: File): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, file.absolutePath)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

    // Scenario 9: balance and transactions are identical after closing and reopening the DB file.
    @Test
    fun restart_reopenDatabase_balanceAndTransactionsIdentical() {
        val today = LocalDate.now()
        val file = File(context.cacheDir, "restart-${System.nanoTime()}.db")
        file.delete()
        val db1 = fileDb(file)
        val repo1 = HabitRepository(db1, prefs)
        val id = runBlocking {
            repo1.ensureInitialized()
            val habitId = repo1.addHabit(
                HabitEntity(name = "Persisted", color = 0xFF2196F3.toInt(), rewardPoints = 20)
            )
            repo1.setCompleted(habitId, today, true)
            habitId
        }
        val before = runBlocking { repo1.transactionsFlow.first() }
        db1.close()

        val db2 = fileDb(file)
        try {
            val repo2 = HabitRepository(db2, prefs)
            assertEquals(1, runBlocking { repo2.habitsFlow.first() }.size)
            assertEquals(id, runBlocking { repo2.habitsFlow.first() }.single().id)
            assertEquals(before.map { it.points }, runBlocking { repo2.transactionsFlow.first() }.map { it.points })
            assertEquals(20L, BalanceLogic.balanceFromTransactions(runBlocking { repo2.transactionsFlow.first() }))
            // Re-processing on reopen must not duplicate rewards or penalties for today.
            runBlocking { repo2.processPendingScoring() }
            assertEquals(20L, BalanceLogic.balanceFromTransactions(runBlocking { repo2.transactionsFlow.first() }))
        } finally {
            db2.close()
            file.delete()
        }
    }

    // Reset App data wipe (repository level): everything empty, seeded, and still empty after reopen.
    // The two-step confirmation UI itself is unchanged from v3.2.0 and is not triggered here.
    @Test
    fun resetAllUserData_wipesEverything_andStaysEmptyAfterReopen() {
        val today = LocalDate.now()
        val file = File(context.cacheDir, "reset-${System.nanoTime()}.db")
        file.delete()
        val db1 = fileDb(file)
        val repo1 = HabitRepository(db1, prefs)
        runBlocking {
            repo1.ensureInitialized()
            val habitId = repo1.addHabit(
                HabitEntity(name = "ToErase", color = 0xFF2196F3.toInt(), rewardPoints = 20)
            )
            repo1.setCompleted(habitId, today, true)
            repo1.addCategory("Fitness")
            repo1.saveNote(today.toEpochDay(), "note to erase")
            repo1.resetAllUserData()
        }
        assertTrue(runBlocking { repo1.habitsFlow.first() }.isEmpty())
        assertTrue(runBlocking { repo1.transactionsFlow.first() }.isEmpty())
        assertTrue(runBlocking { repo1.completionsFlow.first() }.isEmpty())
        assertTrue(runBlocking { repo1.categoriesFlow.first() }.isEmpty())
        assertTrue(runBlocking { repo1.notesFlow.first() }.isEmpty())
        assertEquals(0L, runBlocking { db1.balanceDao().getSettings() }?.balance)
        assertTrue(runBlocking { prefs.current() }.seeded)
        db1.close()

        val db2 = fileDb(file)
        try {
            val repo2 = HabitRepository(db2, prefs)
            assertTrue(runBlocking { repo2.habitsFlow.first() }.isEmpty())
            assertTrue(runBlocking { repo2.transactionsFlow.first() }.isEmpty())
        } finally {
            db2.close()
            file.delete()
        }
    }

    // Offline/local-only: the merged manifest must not request INTERNET.
    @Test
    fun manifest_noInternetPermission() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        val requested = info.requestedPermissions?.toList() ?: emptyList()
        assertFalse(requested.contains("android.permission.INTERNET"))
    }
}
