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
        assertEquals(-30L, balance()) // two habit misses plus the Level 1 escalation
        assertEquals(2, txs().count { it.habitId == id && it.type == TransactionType.GOOD_MISSED_PENALTY.name })
        // Completing a missed day late pays the reward and reverses that day's penalty exactly once.
        val lateDelta = runBlocking { repo.setCompleted(id, today.minusDays(2), true) }
        assertEquals(30L, lateDelta) // reward and habit-penalty reversal; discipline correction is a separate ledger entry
        assertEquals(10L, balance())
        assertEquals(1, txs().count { it.referenceKey.startsWith("discipline-reversal:") && it.points == 10L })
        assertTrue(runBlocking { repo.disciplineLevelsFlow.first() }.single().reversedAt > 0L)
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

    @Test
    fun weeklySkipAdjustsDisciplineDeficitAndSundaySkipDoesNotHideRemainingFailure() {
        val today = LocalDate.now()
        val lastMonday = weekRange(today).first.minusWeeks(1)
        val sunday = lastMonday.plusDays(6)
        val createdAgo = today.toEpochDay() - lastMonday.toEpochDay()
        val id = goodHabit(schedule = ScheduleType.WEEKLY, weeklyTarget = 2, createdDaysAgo = createdAgo, scoringDaysAgo = createdAgo)
        goodHabit(name = "Second weekly", schedule = ScheduleType.WEEKLY, weeklyTarget = 1, createdDaysAgo = createdAgo, scoringDaysAgo = createdAgo)
        runBlocking {
            repo.setSkipped(id, sunday, true)
            repo.processGoodMissed(today)
        }
        val failures = runBlocking { repo.disciplineFailuresFlow.first() }.filter { it.active }
        assertEquals(2, failures.size)
        assertTrue(failures.any { it.habitId == id && it.epochDay == sunday.toEpochDay() })
        assertTrue(runBlocking { repo.disciplineLevelsFlow.first() }.any { it.level == 1 && it.triggerCount == 2 })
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
        assertEquals(50L, BalanceLogic.totalEarned(all)) // includes the reversible Level 1 correction
        assertEquals(10L, BalanceLogic.totalDeducted(all))
        assertEquals(20L, BalanceLogic.netOnDay(all, today.toEpochDay())) // +10 reward and +10 discipline correction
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

    @Test
    fun discipline_oneMissNoEscalation_andRepeatedProcessingIsIdempotent() {
        val today = LocalDate.now()
        runBlocking { prefs.setGraceDays(0) }
        goodHabit(name = "One miss", reward = 0, createdDaysAgo = 1, scoringDaysAgo = 1)
        runBlocking { repo.processGoodMissed(today); repo.processGoodMissed(today) }
        val failures = runBlocking { repo.disciplineFailuresFlow.first() }
        val levels = runBlocking { repo.disciplineLevelsFlow.first() }
        assertEquals(1, failures.count { it.active })
        assertTrue(levels.isEmpty())
        assertTrue(txs().none { it.type == TransactionType.DISCIPLINE_PENALTY.name })
    }

    @Test
    fun discipline_crossesAllLevelsOnceAndCapsAt260AcrossRefreshes() {
        val today = LocalDate.now()
        runBlocking { prefs.setGraceDays(0) }
        repeat(2) { i -> goodHabit(name = "Misses $i", reward = 0, createdDaysAgo = 6, scoringDaysAgo = 6) }
        runBlocking { repo.processGoodMissed(today); repo.processGoodMissed(today) }
        val failures = runBlocking { repo.disciplineFailuresFlow.first() }.filter { it.active && it.epochDay in (today.toEpochDay()-6)..today.toEpochDay() }
        val levels = runBlocking { repo.disciplineLevelsFlow.first() }
        val disciplineTxs = txs().filter { it.type == TransactionType.DISCIPLINE_PENALTY.name }
        assertEquals(12, failures.size)
        assertEquals(listOf(1,2,3,4,5), levels.map { it.level }.sorted())
        assertEquals(listOf(10L,25L,50L,75L,100L), levels.sortedBy { it.level }.map { it.pointsDeducted })
        assertEquals(-260L, disciplineTxs.sumOf { it.points })
        assertEquals(5, disciplineTxs.size)
        assertEquals(12, runBlocking { repo.disciplineFailuresFlow.first() }.filter { it.active }.size)
        assertEquals(4, runBlocking { repo.recoveryTasksFlow.first() }.size)
    }

    @Test
    fun discipline_lateCompletionReversesTriggeredPenaltyOnce() {
        val today = LocalDate.now()
        runBlocking { prefs.setGraceDays(0) }
        val a = goodHabit(name = "Miss A", reward = 0, createdDaysAgo = 1, scoringDaysAgo = 1)
        goodHabit(name = "Miss B", reward = 0, createdDaysAgo = 1, scoringDaysAgo = 1)
        runBlocking { repo.processGoodMissed(today) }
        assertEquals(-10L, txs().filter { it.type == TransactionType.DISCIPLINE_PENALTY.name }.sumOf { it.points })
        runBlocking { repo.setCompleted(a, today.minusDays(1), true); repo.setCompleted(a, today.minusDays(1), true) }
        val level = runBlocking { repo.disciplineLevelsFlow.first() }.single { it.level == 1 }
        assertTrue(level.reversedAt > 0L)
        assertEquals(10L, txs().filter { it.referenceKey == "discipline-reversal:${level.eventId}" }.sumOf { it.points })
        assertEquals(0L, txs().filter { it.type == TransactionType.DISCIPLINE_PENALTY.name || (it.type == TransactionType.MANUAL_CORRECTION.name && it.description.startsWith("Correction: reverse Level")) }.sumOf { it.points })
    }


    @Test
    fun discipline_correctionKeepsLevelWhenRemainingFailuresStillMeetThreshold() {
        val today = LocalDate.now()
        runBlocking { prefs.setGraceDays(0) }
        val first = goodHabit(name = "Correct one", reward = 0, createdDaysAgo = 3, scoringDaysAgo = 3)
        runBlocking { repo.processGoodMissed(today) }
        assertEquals(1, runBlocking { repo.disciplineLevelsFlow.first() }.count { it.level == 1 })
        runBlocking { repo.setCompleted(first, today.minusDays(1), true) }
        val level = runBlocking { repo.disciplineLevelsFlow.first() }.single { it.level == 1 }
        assertEquals("A single correction leaves two eligible failures, so the level stays qualified.", 0L, level.reversedAt)
        assertEquals(-10L, txs().filter { it.type == TransactionType.DISCIPLINE_PENALTY.name }.sumOf { it.points })
        assertTrue(txs().none { it.referenceKey == "discipline-reversal:${level.eventId}" })
    }

    @Test
    fun recoveryRequiresAllTasksAndBelowTwelveThenPreservesCompletedCycle() {
        val today = LocalDate.now()
        runBlocking { prefs.setGraceDays(0) }
        val correctedHabit = goodHabit(name = "Correct recovery miss", reward = 0, createdDaysAgo = 6, scoringDaysAgo = 6)
        goodHabit(name = "Other recovery misses", reward = 0, createdDaysAgo = 6, scoringDaysAgo = 6)
        runBlocking { repo.processGoodMissed(today) }
        val tasks = runBlocking { repo.recoveryTasksFlow.first() }
        assertEquals(4, tasks.size)
        tasks.take(3).forEach { assertTrue(runBlocking { repo.completeRecoveryTask(it.taskId) }) }
        assertTrue(runBlocking { repo.disciplineCyclesFlow.first() }.any { it.status == "ACTIVE" })
        assertTrue(runBlocking { repo.completeRecoveryTask(tasks[3].taskId) })
        assertTrue(runBlocking { repo.disciplineCyclesFlow.first() }.any { it.status == "ACTIVE" })
        runBlocking { repo.setCompleted(correctedHabit, today.minusDays(1), true) }
        assertFalse(runBlocking { repo.completeRecoveryTask(tasks[0].taskId) })
        val cycles = runBlocking { repo.disciplineCyclesFlow.first() }
        assertTrue(cycles.any { it.status == "COMPLETED" && it.completedAt > 0L })
        assertEquals(1, cycles.count { it.status == "COMPLETED" })
        assertEquals(11, runBlocking { repo.disciplineFailuresFlow.first() }.count { it.active && it.epochDay in today.minusDays(6).toEpochDay()..today.toEpochDay() })
    }

    @Test
    fun disciplineConfigChangeDoesNotRewriteExistingLevelEventOrTransaction() {
        val today = LocalDate.now()
        runBlocking { prefs.setGraceDays(0) }
        goodHabit(name = "Config history A", reward = 0, createdDaysAgo = 1, scoringDaysAgo = 1)
        goodHabit(name = "Config history B", reward = 0, createdDaysAgo = 1, scoringDaysAgo = 1)
        runBlocking { repo.processGoodMissed(today) }
        val beforeLevel = runBlocking { repo.disciplineLevelsFlow.first() }.single()
        val beforeTx = txs().single { it.referenceKey == "discipline:${beforeLevel.eventId}" }
        val original = runBlocking { repo.disciplineConfigFlow.first() }!!
        val changed = original.copy(thresholdsCsv = "3,5,7,10,13", deductionsCsv = "5,15,30,45,60")
        assertTrue(runBlocking { repo.updateDisciplineConfig(changed) })
        val afterLevel = runBlocking { repo.disciplineLevelsFlow.first() }.single()
        val afterTx = txs().single { it.referenceKey == "discipline:${beforeLevel.eventId}" }
        assertEquals(beforeLevel.pointsDeducted, afterLevel.pointsDeducted)
        assertEquals(beforeTx.points, afterTx.points)
        assertEquals(beforeTx.description, afterTx.description)
    }



    @Test
    fun discipline_respectsPauseSkipAndGraceWhenRecordingFailures() {
        val today = LocalDate.now()
        runBlocking { prefs.setGraceDays(2) }
        val active = goodHabit(name = "Active", reward = 0, createdDaysAgo = 4, scoringDaysAgo = 4)
        val paused = goodHabit(name = "Paused", reward = 0, createdDaysAgo = 4, scoringDaysAgo = 4)
        val activeWithSkip = goodHabit(name = "Skip", reward = 0, createdDaysAgo = 4, scoringDaysAgo = 4)
        runBlocking {
            repo.setPaused(paused, true)
            repo.setSkipped(activeWithSkip, today.minusDays(3), true)
            repo.processGoodMissed(today)
        }
        val failures = runBlocking { repo.disciplineFailuresFlow.first() }.filter { it.active }
        assertTrue(failures.none { it.habitId == paused })
        assertTrue(failures.none { it.habitId == activeWithSkip && it.epochDay == today.minusDays(3).toEpochDay() })
        assertTrue(failures.none { it.epochDay >= today.minusDays(2).toEpochDay() })
        assertTrue(failures.any { it.habitId == active && it.epochDay == today.minusDays(4).toEpochDay() })
        assertTrue(failures.any { it.habitId == activeWithSkip && it.epochDay == today.minusDays(4).toEpochDay() })
    }

    @Test
    fun disciplineHistoryAndRecoveryTasksSurviveDatabaseReopen() {
        val today = LocalDate.now()
        val file = File(context.cacheDir, "discipline-restart-${System.nanoTime()}.db")
        file.delete()
        runBlocking { prefs.setGraceDays(0) }
        val db1 = fileDb(file)
        try {
            val repo1 = HabitRepository(db1, prefs)
            runBlocking {
                repo1.ensureInitialized()
                repeat(2) { i ->
                    repo1.addHabit(HabitEntity(name = "Persist miss $i", color = 0xFF2196F3.toInt(), rewardPoints = 0,
                        scoringStartEpochDay = today.minusDays(6).toEpochDay(), createdAt = millisAt(today.minusDays(6))))
                }
                repo1.processGoodMissed(today)
            }
            val beforeLevels = runBlocking { repo1.disciplineLevelsFlow.first() }
            val beforeFailures = runBlocking { repo1.disciplineFailuresFlow.first() }
            val beforeTasks = runBlocking { repo1.recoveryTasksFlow.first() }
            val beforeCycles = runBlocking { repo1.disciplineCyclesFlow.first() }
            assertEquals(5, beforeLevels.size)
            assertEquals(12, beforeFailures.size)
            assertEquals(4, beforeTasks.size)
            db1.close()
            val db2 = fileDb(file)
            try {
                val repo2 = HabitRepository(db2, prefs)
                assertEquals(beforeLevels, runBlocking { repo2.disciplineLevelsFlow.first() })
                assertEquals(beforeFailures, runBlocking { repo2.disciplineFailuresFlow.first() })
                assertEquals(beforeTasks, runBlocking { repo2.recoveryTasksFlow.first() })
                assertEquals(beforeCycles, runBlocking { repo2.disciplineCyclesFlow.first() })
            } finally { db2.close() }
        } finally {
            if (db1.isOpen) db1.close()
            file.delete()
        }
    }


}
