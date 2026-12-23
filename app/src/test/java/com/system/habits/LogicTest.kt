package com.system.habits

import com.system.habits.data.HabitEntity
import com.system.habits.data.ScheduleType
import com.system.habits.ui.completionPercent
import com.system.habits.ui.completionsInPeriod
import com.system.habits.ui.computeStreaks
import com.system.habits.ui.formatMinutes
import com.system.habits.ui.isScheduledOn
import com.system.habits.ui.overallStats
import com.system.habits.ui.periodTarget
import com.system.habits.ui.weekRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class LogicTest {
    private fun millis(date: LocalDate): Long =
        date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun habit(
        schedule: ScheduleType = ScheduleType.DAILY,
        mask: Int = 0,
        weeklyTarget: Int = 1,
        customInterval: Int = 1,
        created: LocalDate = LocalDate.of(2026, 12, 1),
        startEpochDay: Long = 0
    ) = HabitEntity(
        id = 1,
        name = "Test",
        color = 0xFF2196F3.toInt(),
        scheduleType = schedule.name,
        weekdaysMask = mask,
        weeklyTarget = weeklyTarget,
        customIntervalDays = customInterval,
        createdAt = millis(created),
        startEpochDay = startEpochDay
    )

    @Test
    fun dailyStreakCountsRunEndingYesterdayWhenTodayPending() {
        val h = habit()
        val completed = (1..5).map { LocalDate.of(2026, 12, it) }.toSet()
        val streaks = computeStreaks(h, completed, LocalDate.of(2026, 12, 6))
        assertEquals(5, streaks.current)
        assertEquals(5, streaks.best)
    }

    @Test
    fun weekdayScheduleUsesMonWedFriBits() {
        val h = habit(schedule = ScheduleType.WEEKDAYS, mask = 1 or 4 or 16)
        assertTrue(isScheduledOn(h, LocalDate.of(2026, 12, 14)))
        assertFalse(isScheduledOn(h, LocalDate.of(2026, 12, 15)))
        assertTrue(isScheduledOn(h, LocalDate.of(2026, 12, 18)))
        assertFalse(isScheduledOn(h, LocalDate.of(2026, 12, 20)))
    }

    @Test
    fun weeklyTargetAndWeekRange() {
        val h = habit(schedule = ScheduleType.WEEKLY, weeklyTarget = 2)
        val sunday = LocalDate.of(2026, 12, 20)
        val (from, to) = weekRange(sunday)
        assertEquals(LocalDate.of(2026, 12, 14), from)
        assertEquals(LocalDate.of(2026, 12, 20), to)
        assertEquals(2, periodTarget(h, from, to))
        val completed = setOf(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 16))
        assertEquals(2, completionsInPeriod(completed, from, to))
    }

    @Test
    fun completionPercentIsHalfWhenFiveOfTenDaysDone() {
        val h = habit()
        val completed = (1..5).map { LocalDate.of(2026, 12, it) }.toSet()
        assertEquals(50, completionPercent(h, completed, LocalDate.of(2026, 12, 10)))
    }

    @Test
    fun customIntervalSchedulesEverySecondDayFromStart() {
        val h = habit(schedule = ScheduleType.CUSTOM, customInterval = 2)
        assertTrue(isScheduledOn(h, LocalDate.of(2026, 12, 1)))
        assertFalse(isScheduledOn(h, LocalDate.of(2026, 12, 2)))
        assertTrue(isScheduledOn(h, LocalDate.of(2026, 12, 3)))
    }

    @Test
    fun formatMinutesHandlesAmPmBoundaries() {
        assertEquals("7:30 AM", formatMinutes(450))
        assertEquals("12:00 AM", formatMinutes(0))
        assertEquals("12:00 PM", formatMinutes(720))
        assertEquals("11:45 PM", formatMinutes(1425))
    }

    @Test
    fun overallStatsForNoHabitsAreZero() {
        val stats = overallStats(emptyList(), emptyMap(), LocalDate.of(2026, 12, 20))
        assertEquals(0, stats.completionPercent)
        assertEquals(0, stats.totalCompletions)
        assertEquals(0, stats.currentStreak)
        assertEquals(0, stats.bestStreak)
    }

    @Test
    fun weeklyStreakIgnoresCompletionsBeforeEffectiveStart() {
        val h = habit(
            schedule = ScheduleType.WEEKLY, weeklyTarget = 1,
            created = LocalDate.of(2026, 11, 30),
            startEpochDay = LocalDate.of(2026, 12, 14).toEpochDay()
        )
        val beforeStart = setOf(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 9))
        val streaks = computeStreaks(h, beforeStart, LocalDate.of(2026, 12, 16))
        assertEquals(0, streaks.current)
        assertEquals(0, streaks.best)
        val withCurrentWeek = beforeStart + LocalDate.of(2026, 12, 15)
        val s2 = computeStreaks(h, withCurrentWeek, LocalDate.of(2026, 12, 16))
        assertEquals(1, s2.current)
        assertEquals(1, s2.best)
    }
}
