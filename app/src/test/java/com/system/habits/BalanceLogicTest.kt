package com.system.habits

import com.system.habits.data.BalanceTransactionEntity
import com.system.habits.data.HabitEntity
import com.system.habits.data.HabitType
import com.system.habits.data.PenaltyFrequency
import com.system.habits.data.ScheduleType
import com.system.habits.data.TransactionType
import com.system.habits.ui.BalanceLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class BalanceLogicTest {
    private val interval = BalanceLogic.AUTO_CHARGE_INTERVAL_MILLIS

    private fun millis(date: LocalDate): Long =
        date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun habit(
        type: HabitType = HabitType.GOOD,
        schedule: ScheduleType = ScheduleType.DAILY,
        weeklyTarget: Int = 1,
        created: LocalDate = LocalDate.of(2026, 12, 1),
        scoringStart: LocalDate? = null,
        rewardPoints: Long = 50,
        missedPenalty: Long = 20,
        avoidanceReward: Long = 100,
        occurrencePenalty: Long = 200,
        penaltyFrequency: PenaltyFrequency = PenaltyFrequency.PER_OCCURRENCE,
        customPenaltyEvery: Long = 1
    ) = HabitEntity(
        id = 7,
        name = "Test habit",
        color = 0xFF2196F3.toInt(),
        scheduleType = schedule.name,
        weeklyTarget = weeklyTarget,
        createdAt = millis(created),
        habitType = type.name,
        rewardPoints = rewardPoints,
        missedPenalty = missedPenalty,
        avoidanceReward = avoidanceReward,
        occurrencePenalty = occurrencePenalty,
        penaltyFrequency = penaltyFrequency.name,
        customPenaltyEvery = customPenaltyEvery,
        scoringStartEpochDay = scoringStart?.toEpochDay() ?: 0
    )

    private fun tx(points: Long, epochDay: Long = LocalDate.of(2026, 12, 20).toEpochDay()) =
        BalanceTransactionEntity(
            id = points,
            referenceKey = "ref-$points-$epochDay",
            type = TransactionType.MANUAL_CORRECTION.name,
            points = points,
            epochDay = epochDay,
            occurredAt = millis(LocalDate.ofEpochDay(epochDay)),
            description = "test"
        )

    @Test
    fun autoChargeActivatesBelowZeroAndSchedulesFirstCharge24HoursLater() {
        val start = 1_700_000_000_000L
        val before = BalanceLogic.planAutoCharges(
            balance = -1, lastProcessedTimestamp = 0, nextChargeTimestamp = 0, nowMillis = start
        )
        assertTrue(before.scheduledTimestamps.isEmpty())
        assertEquals(-1, before.newBalance)
        assertEquals(start + interval, before.nextChargeTimestamp)

        val atDue = BalanceLogic.planAutoCharges(
            balance = before.newBalance,
            lastProcessedTimestamp = before.lastProcessedTimestamp,
            nextChargeTimestamp = before.nextChargeTimestamp,
            nowMillis = start + interval
        )
        assertEquals(listOf(start + interval), atDue.scheduledTimestamps)
        assertEquals(-26, atDue.newBalance)
        assertEquals(start + interval, atDue.lastProcessedTimestamp)
        assertEquals(start + 2 * interval, atDue.nextChargeTimestamp)
    }

    @Test
    fun autoChargeSequenceFromMinusOneIsMinus26Minus51Minus76() {
        val firstDue = 1_700_000_000_000L
        val plan = BalanceLogic.planAutoCharges(
            balance = -1,
            lastProcessedTimestamp = 0,
            nextChargeTimestamp = firstDue,
            nowMillis = firstDue + 3 * interval - 1
        )
        // Due times are firstDue, +24h and +48h have passed; the +72h charge has not.
        assertEquals(listOf(firstDue, firstDue + interval, firstDue + 2 * interval), plan.scheduledTimestamps)
        assertEquals(-76, plan.newBalance)
        assertEquals(firstDue + 2 * interval, plan.lastProcessedTimestamp)
        assertEquals(firstDue + 3 * interval, plan.nextChargeTimestamp)
    }

    @Test
    fun autoChargeCatchUpAppliesEachElapsedIntervalOnceAndReplanningDoesNotDuplicate() {
        val firstDue = 1_700_000_000_000L
        val now = firstDue + 4 * interval + 1234
        val plan = BalanceLogic.planAutoCharges(-1, 0, firstDue, nowMillis = now)
        assertEquals(5, plan.scheduledTimestamps.size)
        assertEquals(-126, plan.newBalance)
        assertEquals(firstDue + 4 * interval, plan.lastProcessedTimestamp)
        assertEquals(firstDue + 5 * interval, plan.nextChargeTimestamp)

        val replanned = BalanceLogic.planAutoCharges(
            balance = plan.newBalance,
            lastProcessedTimestamp = plan.lastProcessedTimestamp,
            nextChargeTimestamp = plan.nextChargeTimestamp,
            nowMillis = now
        )
        assertTrue(replanned.scheduledTimestamps.isEmpty())
        assertEquals(plan.newBalance, replanned.newBalance)
        assertEquals(plan.nextChargeTimestamp, replanned.nextChargeTimestamp)
    }

    @Test
    fun autoChargesStopAndClearNextTimestampAtZeroOrAbove() {
        val zero = BalanceLogic.planAutoCharges(0, 111, 222, nowMillis = 999_999)
        assertTrue(zero.scheduledTimestamps.isEmpty())
        assertEquals(111, zero.lastProcessedTimestamp)
        assertEquals(0, zero.nextChargeTimestamp)

        val positive = BalanceLogic.planAutoCharges(250, 111, 222, nowMillis = 999_999)
        assertTrue(positive.scheduledTimestamps.isEmpty())
        assertEquals(0, positive.nextChargeTimestamp)
    }

    @Test
    fun autoChargeDoesNotFireBeforeItsTimestamp() {
        val due = 1_700_000_000_000L
        val plan = BalanceLogic.planAutoCharges(-50, 0, due, nowMillis = due - 1)
        assertTrue(plan.scheduledTimestamps.isEmpty())
        assertEquals(-50, plan.newBalance)
        assertEquals(due, plan.nextChargeTimestamp)
    }

    @Test
    fun autoChargeSupportsVeryLargeNegativeBalances() {
        val due = 1_700_000_000_000L
        val plan = BalanceLogic.planAutoCharges(-10_000, 0, due, nowMillis = due)
        assertEquals(listOf(due), plan.scheduledTimestamps)
        assertEquals(-10_025, plan.newBalance)
    }

    @Test
    fun adjustNextChargeKeepsExistingFutureChargeAndClearsWhenRecovered() {
        assertEquals(0, BalanceLogic.adjustNextCharge(0, 123, 1000, interval))
        assertEquals(0, BalanceLogic.adjustNextCharge(10, 123, 1000, interval))
        assertEquals(123, BalanceLogic.adjustNextCharge(-1, 123, 1000, interval))
        assertEquals(1000 + interval, BalanceLogic.adjustNextCharge(-1, 0, 1000, interval))
    }

    @Test
    fun occurrencePenaltiesFollowPerOccurrencePerDayAndCustomRules() {
        assertTrue(BalanceLogic.shouldPenalizeOccurrence(PenaltyFrequency.PER_OCCURRENCE, 0, 1))
        assertTrue(BalanceLogic.shouldPenalizeOccurrence(PenaltyFrequency.PER_OCCURRENCE, 4, 1))

        assertTrue(BalanceLogic.shouldPenalizeOccurrence(PenaltyFrequency.PER_DAY, 0, 1))
        assertFalse(BalanceLogic.shouldPenalizeOccurrence(PenaltyFrequency.PER_DAY, 1, 1))
        assertFalse(BalanceLogic.shouldPenalizeOccurrence(PenaltyFrequency.PER_DAY, 5, 1))

        assertFalse(BalanceLogic.shouldPenalizeOccurrence(PenaltyFrequency.CUSTOM, 0, 3))
        assertFalse(BalanceLogic.shouldPenalizeOccurrence(PenaltyFrequency.CUSTOM, 1, 3))
        assertTrue(BalanceLogic.shouldPenalizeOccurrence(PenaltyFrequency.CUSTOM, 2, 3))
        assertFalse(BalanceLogic.shouldPenalizeOccurrence(PenaltyFrequency.CUSTOM, 3, 3))
        assertTrue(BalanceLogic.shouldPenalizeOccurrence(PenaltyFrequency.CUSTOM, 5, 3))
        assertTrue(BalanceLogic.shouldPenalizeOccurrence(PenaltyFrequency.CUSTOM, 0, 0))
    }

    @Test
    fun missedGoodDaysRespectScoringStartAndCompletedDays() {
        val h = habit(scoringStart = LocalDate.of(2026, 12, 10))
        val completed = setOf(LocalDate.of(2026, 12, 10))
        val missed = BalanceLogic.missedDaysForGood(h, completed, LocalDate.of(2026, 12, 13))
        assertEquals(listOf(LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 12)), missed)
    }

    @Test
    fun missedGoodDaysAreEmptyForBadHabitsAndForToday() {
        val bad = habit(type = HabitType.BAD, scoringStart = LocalDate.of(2026, 12, 1))
        assertTrue(BalanceLogic.missedDaysForGood(bad, emptySet(), LocalDate.of(2026, 12, 13)).isEmpty())

        val good = habit(scoringStart = LocalDate.of(2026, 12, 13))
        assertTrue(BalanceLogic.missedDaysForGood(good, emptySet(), LocalDate.of(2026, 12, 13)).isEmpty())
    }

    @Test
    fun missedWeeklyGoodHabitsUseFullyEndedWeeksBelowTarget() {
        val h = habit(
            schedule = ScheduleType.WEEKLY,
            weeklyTarget = 2,
            scoringStart = LocalDate.of(2026, 12, 1)
        )
        val today = LocalDate.of(2026, 12, 21)
        assertEquals(
            listOf(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 14)),
            BalanceLogic.missedWeeksForWeeklyGood(h, emptySet(), today)
        )
        assertEquals(
            listOf(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 7)),
            BalanceLogic.missedWeeksForWeeklyGood(
                h,
                setOf(LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 18)),
                today
            )
        )
    }

    @Test
    fun pointParsingAndFormattingSupportCommasZeroAndLargeValues() {
        assertEquals(1250L, BalanceLogic.parsePoints("1,250"))
        assertEquals(-10000L, BalanceLogic.parsePoints("-10,000"))
        assertEquals(0L, BalanceLogic.parsePoints("0"))
        assertEquals(50L, BalanceLogic.parsePoints(" +50 "))
        assertNull(BalanceLogic.parsePoints(""))
        assertNull(BalanceLogic.parsePoints("abc"))
        assertNull(BalanceLogic.parsePoints("1.5"))

        assertEquals("0", BalanceLogic.formatPoints(0))
        assertEquals("1,250", BalanceLogic.formatPoints(1250))
        assertEquals("-10,000", BalanceLogic.formatPoints(-10000))
        assertEquals("1,000,000", BalanceLogic.formatPoints(1_000_000))
        assertEquals("+50", BalanceLogic.formatSigned(50))
        assertEquals("-20", BalanceLogic.formatSigned(-20))
        assertEquals("0", BalanceLogic.formatSigned(0))
    }

    @Test
    fun saturatingAdditionClampsAtLongBounds() {
        assertEquals(Long.MAX_VALUE, BalanceLogic.saturatingAdd(Long.MAX_VALUE, 1))
        assertEquals(Long.MAX_VALUE, BalanceLogic.saturatingAdd(Long.MAX_VALUE, Long.MAX_VALUE))
        assertEquals(Long.MIN_VALUE, BalanceLogic.saturatingAdd(Long.MIN_VALUE, -1))
        assertEquals(30, BalanceLogic.saturatingAdd(50, -20))
    }

    @Test
    fun totalsAndPeriodNetsIncludeLargeTransactions() {
        val dec20 = LocalDate.of(2026, 12, 20).toEpochDay()
        val nov15 = LocalDate.of(2026, 11, 15).toEpochDay()
        val txs = listOf(tx(50, dec20), tx(-20, dec20), tx(10000, dec20), tx(-10000, dec20), tx(7, nov15), tx(0, dec20))
        assertEquals(10057, BalanceLogic.totalEarned(txs))
        assertEquals(10020, BalanceLogic.totalDeducted(txs))
        assertEquals(30, BalanceLogic.netOnDay(txs, dec20))
        assertEquals(30, BalanceLogic.netInMonth(txs, YearMonth.of(2026, 12)))
        assertEquals(7, BalanceLogic.netInMonth(txs, YearMonth.of(2026, 11)))
    }

    @Test
    fun scoringSummariesShowConfiguredValuesWithoutCaps() {
        val good = habit(rewardPoints = 50, missedPenalty = 20)
        assertTrue(BalanceLogic.scoringSummary(good).contains("+50"))
        assertTrue(BalanceLogic.scoringSummary(good).contains("20"))

        val bad = habit(
            type = HabitType.BAD,
            avoidanceReward = 100,
            occurrencePenalty = 10000,
            penaltyFrequency = PenaltyFrequency.CUSTOM,
            customPenaltyEvery = 3
        )
        val summary = BalanceLogic.scoringSummary(bad)
        assertTrue(summary.contains("10,000"))
        assertTrue(summary.contains("every 3th occurrence"))
    }
}
