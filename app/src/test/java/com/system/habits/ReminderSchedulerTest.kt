package com.system.habits

import com.system.habits.data.HabitEntity
import com.system.habits.data.ScheduleType
import com.system.habits.reminders.ReminderScheduler
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderSchedulerTest {
    private fun millis(date: LocalDate): Long =
        date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun habit(
        schedule: ScheduleType,
        created: LocalDate,
        reminderMinutes: Int = 450,
        monthlyDay: Int = 1,
        customInterval: Int = 1
    ) = HabitEntity(
        id = 1,
        name = "Test",
        color = 0xFF2196F3.toInt(),
        scheduleType = schedule.name,
        weeklyTarget = 1,
        customIntervalDays = customInterval,
        reminderEnabled = true,
        reminderMinutes = reminderMinutes,
        createdAt = millis(created),
        monthlyDay = monthlyDay
    )

    @Test
    fun monthlyReminderMoreThanEightDaysAwayIsFound() {
        val h = habit(ScheduleType.MONTHLY, LocalDate.of(2026, 12, 1), monthlyDay = 1)
        val next = ReminderScheduler.nextReminderDateTime(h, LocalDateTime.of(2026, 12, 23, 9, 0))
        assertEquals(LocalDateTime.of(2027, 1, 1, 7, 30), next)
    }

    @Test
    fun customReminderBeyondEightDaysIsFound() {
        val h = habit(ScheduleType.CUSTOM, LocalDate.of(2026, 12, 10), customInterval = 30)
        val next = ReminderScheduler.nextReminderDateTime(h, LocalDateTime.of(2026, 12, 23, 9, 0))
        assertEquals(LocalDateTime.of(2027, 1, 9, 7, 30), next)
    }

    @Test
    fun dailyReminderUsesTomorrowWhenTodayTimeHasPassed() {
        val h = habit(ScheduleType.DAILY, LocalDate.of(2026, 12, 1))
        val next = ReminderScheduler.nextReminderDateTime(h, LocalDateTime.of(2026, 12, 23, 9, 0))
        assertEquals(LocalDateTime.of(2026, 12, 24, 7, 30), next)
    }

    @Test
    fun negativeReminderMinutesFromImportAreClampedToMidnight() {
        val h = habit(ScheduleType.DAILY, LocalDate.of(2026, 12, 1), reminderMinutes = -30)
        val next = ReminderScheduler.nextReminderDateTime(h, LocalDateTime.of(2026, 12, 23, 9, 0))
        assertEquals(LocalDateTime.of(2026, 12, 24, 0, 0), next)
    }
}
