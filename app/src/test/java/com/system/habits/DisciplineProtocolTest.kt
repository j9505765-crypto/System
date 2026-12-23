package com.system.habits

import com.system.habits.data.DisciplineConfigEntity
import com.system.habits.data.DisciplineProtocol
import com.system.habits.data.HabitEntity
import com.system.habits.data.CompletionEntity
import com.system.habits.data.ScheduleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DisciplineProtocolTest {
    private val cfg = DisciplineConfigEntity()

    @Test fun defaultThresholdsAndNoLevelAtOne() {
        assertEquals(listOf(2,4,6,9,12), DisciplineProtocol.rules(cfg).map { it.threshold })
        assertTrue(DisciplineProtocol.newlyCrossed(1, emptySet(), cfg).isEmpty())
    }
    @Test fun allFiveThresholdsCrossExactlyAtDefaults() {
        val expected = listOf(2 to 1, 4 to 2, 6 to 3, 9 to 4, 12 to 5)
        expected.forEach { (count, level) ->
            assertEquals(level, DisciplineProtocol.newlyCrossed(count, emptySet(), cfg).last().level)
        }
    }
    @Test fun multiThresholdCrossingAndRepeatProtection() {
        assertEquals(listOf(1,2,3), DisciplineProtocol.newlyCrossed(6, emptySet(), cfg).map { it.level })
        assertEquals(listOf(4,5), DisciplineProtocol.newlyCrossed(12, setOf(1,2,3), cfg).map { it.level })
        assertTrue(DisciplineProtocol.newlyCrossed(12, setOf(1,2,3,4,5), cfg).isEmpty())
    }
    @Test fun rollingWindowUsesCalendarDatesIncludingTodayOnly() {
        val today = LocalDate.of(2026,12,22)
        val days = listOf(today.toEpochDay(), today.minusDays(6).toEpochDay(), today.minusDays(7).toEpochDay(), today.plusDays(1).toEpochDay())
        assertEquals(2, DisciplineProtocol.rollingCount(days, today))
    }
    @Test fun penaltyCapCannotBeExceeded() {
        var total = 0L
        listOf(10L,25L,50L,75L,100L).forEach { requested ->
            val actual = DisciplineProtocol.cappedDeduction(requested, total)
            total += actual
        }
        assertEquals(260L, total)
        assertEquals(0L, DisciplineProtocol.cappedDeduction(100L, 260L))
        assertEquals(5L, DisciplineProtocol.cappedDeduction(100L, 255L))
    }
    @Test fun configMustBeStrictlyIncreasingAndSafe() {
        assertTrue(DisciplineProtocol.validConfig(listOf(2,4,6,9,12), listOf(10,25,50,75,100)))
        assertFalse(DisciplineProtocol.validConfig(listOf(2,4,4,9,12), listOf(10,25,50,75,100)))
        assertFalse(DisciplineProtocol.validConfig(listOf(2,4,6,9), listOf(10,25,50,75,100)))
    }
    @Test fun insufficientScoreIsSuppressedAndCountsReconcile() {
        assertEquals(null, DisciplineProtocol.score(0,0).percent)
        val score = DisciplineProtocol.score(5,3)
        assertEquals(5, score.eligible); assertEquals(3, score.completed); assertEquals(2, score.missed); assertEquals(60, score.percent)
    }

    @Test fun scoreCountsOnlyEligibleScheduledDaysAndHonorsSkipPausedAndFutureStart() {
        val today = LocalDate.of(2026, 12, 22)
        val createdAt = today.minusDays(3).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val daily = HabitEntity(id = 1, name = "Daily", color = 0, scheduleType = ScheduleType.DAILY.name, createdAt = createdAt, startEpochDay = today.minusDays(2).toEpochDay(), scoringStartEpochDay = today.minusDays(2).toEpochDay())
        val paused = HabitEntity(id = 2, name = "Paused", color = 0, createdAt = createdAt, paused = true, startEpochDay = today.minusDays(2).toEpochDay(), scoringStartEpochDay = today.minusDays(2).toEpochDay())
        val future = HabitEntity(id = 3, name = "Future", color = 0, createdAt = createdAt, startEpochDay = today.plusDays(1).toEpochDay(), scoringStartEpochDay = today.plusDays(1).toEpochDay())
        val rows = listOf(
            CompletionEntity(habitId = 1, epochDay = today.minusDays(2).toEpochDay(), status = "SKIPPED"),
            CompletionEntity(habitId = 1, epochDay = today.minusDays(1).toEpochDay(), status = "DONE"),
            CompletionEntity(habitId = 2, epochDay = today.minusDays(1).toEpochDay(), status = "DONE")
        )
        val score = DisciplineProtocol.performanceScore(listOf(daily, paused, future), rows, today, 7)
        assertEquals(2, score.eligible)
        assertEquals(1, score.completed)
        assertEquals(1, score.missed)
        assertEquals(50, score.percent)
    }

    @Test fun weeklyScoreReducesTargetForSkippedOccurrences() {
        val sunday = LocalDate.of(2026, 12, 27)
        val monday = sunday.minusDays(6)
        val habit = HabitEntity(id = 9, name = "Weekly", color = 0, scheduleType = ScheduleType.WEEKLY.name, weeklyTarget = 2, createdAt = monday.minusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(), scoringStartEpochDay = monday.toEpochDay())
        val rows = listOf(
            CompletionEntity(habitId = 9, epochDay = sunday.toEpochDay(), status = "SKIPPED"),
            CompletionEntity(habitId = 9, epochDay = monday.toEpochDay(), status = "DONE")
        )
        val score = DisciplineProtocol.performanceScoreRange(listOf(habit), rows, monday, sunday)
        assertEquals(1, score.eligible)
        assertEquals(1, score.completed)
        assertEquals(0, score.missed)
    }

    @Test fun weeklyScoreUsesCurrentMondayWeekNotRollingWindow() {
        val today = LocalDate.of(2026,12,22)
        val monday = today.minusDays(1)
        val habit = HabitEntity(id = 8, name = "Weekly", color = 0, scheduleType = ScheduleType.WEEKLY.name, weeklyTarget = 2, createdAt = monday.minusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(), scoringStartEpochDay = monday.toEpochDay())
        val rows = listOf(CompletionEntity(habitId = 8, epochDay = monday.toEpochDay(), status = "DONE"))
        val score = DisciplineProtocol.performanceScoreRange(listOf(habit), rows, monday, today)
        assertEquals(2, score.eligible)
        assertEquals(1, score.completed)
        assertEquals(1, score.missed)
    }

}
