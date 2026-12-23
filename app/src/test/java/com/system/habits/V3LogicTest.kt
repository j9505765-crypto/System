package com.system.habits

import com.system.habits.data.CountMeasureRule
import com.system.habits.data.HabitEntity
import com.system.habits.data.HabitType
import com.system.habits.data.ScheduleType
import com.system.habits.data.TrackType
import com.system.habits.ui.BalanceLogic
import com.system.habits.ui.computeStreaks
import com.system.habits.ui.effectiveStart
import com.system.habits.ui.formatValue
import com.system.habits.ui.isScheduledOn
import com.system.habits.ui.progressFraction
import com.system.habits.ui.scheduledDays
import com.system.habits.ui.streakMilestones
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class V3LogicTest {
    private fun millis(date: LocalDate): Long =
        date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun habit(
        schedule: ScheduleType = ScheduleType.DAILY,
        created: LocalDate = LocalDate.of(2026, 12, 1),
        monthlyDay: Int = 1,
        startEpochDay: Long = 0,
        endEpochDay: Long = 0,
        paused: Boolean = false,
        archived: Boolean = false,
        track: TrackType = TrackType.YES_NO,
        target: Double = 1.0,
        reward: Long = 0,
        missed: Long = 0,
        rule: CountMeasureRule = CountMeasureRule.TARGET_ONLY,
        scoringStart: LocalDate = LocalDate.of(2026, 12, 1)
    ) = HabitEntity(
        id = 1, name = "Test", color = 0xFF2196F3.toInt(),
        scheduleType = schedule.name, createdAt = millis(created),
        monthlyDay = monthlyDay, startEpochDay = startEpochDay, endEpochDay = endEpochDay,
        paused = paused, archived = archived, trackType = track.name, targetValue = target,
        rewardPoints = reward, missedPenalty = missed, countRule = rule.name,
        habitType = HabitType.GOOD.name, scoringStartEpochDay = scoringStart.toEpochDay()
    )

    @Test
    fun monthlyScheduleOnlyOnChosenDay() {
        val h = habit(schedule = ScheduleType.MONTHLY, monthlyDay = 15)
        assertTrue(isScheduledOn(h, LocalDate.of(2026, 12, 15)))
        assertFalse(isScheduledOn(h, LocalDate.of(2026, 12, 16)))
        assertTrue(isScheduledOn(h, LocalDate.of(2027, 1, 15)))
    }

    @Test
    fun startAndEndDatesBoundScheduling() {
        val h = habit(
            startEpochDay = LocalDate.of(2026, 12, 10).toEpochDay(),
            endEpochDay = LocalDate.of(2026, 12, 20).toEpochDay()
        )
        assertEquals(LocalDate.of(2026, 12, 10), effectiveStart(h))
        assertFalse(isScheduledOn(h, LocalDate.of(2026, 12, 9)))
        assertTrue(isScheduledOn(h, LocalDate.of(2026, 12, 15)))
        assertFalse(isScheduledOn(h, LocalDate.of(2026, 12, 21)))
    }

    @Test
    fun pausedAndArchivedAreNeverScheduled() {
        val d = LocalDate.of(2026, 12, 5)
        assertFalse(isScheduledOn(habit(paused = true), d))
        assertFalse(isScheduledOn(habit(archived = true), d))
        assertTrue(scheduledDays(habit(paused = true), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 5)).isEmpty())
    }

    @Test
    fun skippedDaysExcludedFromScheduledAndStreaks() {
        val h = habit()
        val skipped = setOf(LocalDate.of(2026, 12, 3).toEpochDay())
        val days = scheduledDays(h, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 5), skipped)
        assertEquals(4, days.size)
        assertFalse(days.contains(LocalDate.of(2026, 12, 3)))
        val completed = setOf(
            LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 2),
            LocalDate.of(2026, 12, 4), LocalDate.of(2026, 12, 5)
        )
        val streaks = computeStreaks(h, completed, LocalDate.of(2026, 12, 5), skipped)
        assertEquals(4, streaks.current)
        assertEquals(4, streaks.best)
    }

    @Test
    fun progressFractionAndFormatValue() {
        val h = habit(track = TrackType.COUNT, target = 20.0)
        assertEquals(0.5f, progressFraction(h, 10.0), 0.0001f)
        assertEquals(1f, progressFraction(h, 25.0), 0.0001f)
        assertEquals(0f, progressFraction(h, 0.0), 0.0001f)
        assertEquals("10", formatValue(10.0))
        assertEquals("2.5", formatValue(2.5))
        assertEquals("0", formatValue(Double.NaN))
        assertEquals("0", formatValue(Double.POSITIVE_INFINITY))
        assertEquals("0", formatValue(Double.NEGATIVE_INFINITY))
        assertEquals(listOf(3, 7), streakMilestones(10))
        assertTrue(streakMilestones(400).contains(365))
    }

    @Test
    fun valuePointsTargetOnly() {
        val h = habit(track = TrackType.COUNT, target = 20.0, reward = 50, rule = CountMeasureRule.TARGET_ONLY)
        assertEquals(0, BalanceLogic.valuePoints(h, 19.0))
        assertEquals(50, BalanceLogic.valuePoints(h, 20.0))
        assertEquals(50, BalanceLogic.valuePoints(h, 30.0))
    }

    @Test
    fun valuePointsProportional() {
        val h = habit(track = TrackType.MEASURE, target = 3.0, reward = 100, rule = CountMeasureRule.PROPORTIONAL)
        assertEquals(0, BalanceLogic.valuePoints(h, 0.0))
        assertEquals(50, BalanceLogic.valuePoints(h, 1.5))
        assertEquals(100, BalanceLogic.valuePoints(h, 3.0))
        assertEquals(100, BalanceLogic.valuePoints(h, 9.0))
    }

    @Test
    fun valuePointsTargetPlusPenaltyRulePaysAtTargetAndSupportsLargeReward() {
        val h = habit(track = TrackType.COUNT, target = 10.0, reward = 10000, missed = 5000, rule = CountMeasureRule.TARGET_PLUS_PENALTY)
        assertEquals(0, BalanceLogic.valuePoints(h, 9.0))
        assertEquals(10000, BalanceLogic.valuePoints(h, 10.0))
    }

    @Test
    fun gracePeriodDelaysMissedPenalties() {
        val h = habit()
        val today = LocalDate.of(2026, 12, 10)
        val completed = setOf(LocalDate.of(2026, 12, 1))
        val noGrace = BalanceLogic.missedDaysForGood(h, completed, today, graceDays = 0)
        assertTrue(noGrace.contains(LocalDate.of(2026, 12, 2)))
        assertTrue(noGrace.contains(LocalDate.of(2026, 12, 9)))
        val withGrace = BalanceLogic.missedDaysForGood(h, completed, today, graceDays = 3)
        assertFalse(withGrace.contains(LocalDate.of(2026, 12, 9)))
        assertFalse(withGrace.contains(LocalDate.of(2026, 12, 8)))
        assertTrue(withGrace.contains(LocalDate.of(2026, 12, 2)))
        assertTrue(withGrace.contains(LocalDate.of(2026, 12, 6)))
    }

    @Test
    fun skippedAndPausedProduceNoMissedDays() {
        val today = LocalDate.of(2026, 12, 10)
        val skipped = setOf(LocalDate.of(2026, 12, 2).toEpochDay(), LocalDate.of(2026, 12, 3).toEpochDay())
        val missed = BalanceLogic.missedDaysForGood(habit(), emptySet(), today, graceDays = 0, skipped = skipped)
        assertFalse(missed.contains(LocalDate.of(2026, 12, 2)))
        assertFalse(missed.contains(LocalDate.of(2026, 12, 3)))
        assertTrue(missed.contains(LocalDate.of(2026, 12, 4)))
        assertTrue(BalanceLogic.missedDaysForGood(habit(paused = true), emptySet(), today, graceDays = 0).isEmpty())
        assertTrue(BalanceLogic.missedDaysForGood(habit(archived = true), emptySet(), today, graceDays = 0).isEmpty())
    }
}
