package com.system.habits.data

import java.time.LocalDate
import com.system.habits.data.ScheduleType
import com.system.habits.ui.scheduledDays
import com.system.habits.ui.weekRange

/** Deterministic, timezone-independent protocol rules. All windows use local calendar dates. */
data class DisciplineLevelRule(val level: Int, val name: String, val threshold: Int, val deduction: Long)

data class DisciplineScore(val eligible: Int, val completed: Int, val missed: Int) {
    val percent: Int? get() = if (eligible > 0) (completed * 100.0 / eligible).toInt() else null
}

object DisciplineProtocol {
    const val ROLLING_DAYS = 7
    const val PENALTY_CAP = 260L
    val names = listOf("Warning", "Discipline", "Serious", "Critical", "Recovery")
    val defaultThresholds = listOf(2, 4, 6, 9, 12)
    val defaultDeductions = listOf(10L, 25L, 50L, 75L, 100L)

    fun validConfig(thresholds: List<Int>, deductions: List<Long>): Boolean =
        thresholds.size == 5 && deductions.size == 5 &&
            thresholds.all { it > 0 } && thresholds.zipWithNext().all { it.first < it.second } &&
            deductions.all { it >= 0 }

    fun rules(config: DisciplineConfigEntity): List<DisciplineLevelRule> {
        val thresholds = config.thresholdsCsv.split(',').mapNotNull { it.trim().toIntOrNull() }
        val deductions = config.deductionsCsv.split(',').mapNotNull { it.trim().toLongOrNull() }
        if (!validConfig(thresholds, deductions)) {
            return names.indices.map { DisciplineLevelRule(it + 1, names[it], defaultThresholds[it], defaultDeductions[it]) }
        }
        return names.indices.map { DisciplineLevelRule(it + 1, names[it], thresholds[it], deductions[it]) }
    }

    fun rollingCount(dates: Iterable<Long>, today: LocalDate): Int {
        val from = today.minusDays((ROLLING_DAYS - 1).toLong()).toEpochDay()
        val end = today.toEpochDay()
        return dates.count { it in from..end }
    }

    /** Returns every threshold newly crossed, in level order. */
    fun newlyCrossed(count: Int, alreadyTriggeredLevels: Set<Int>, config: DisciplineConfigEntity): List<DisciplineLevelRule> =
        rules(config).filter { count >= it.threshold && it.level !in alreadyTriggeredLevels }

    fun cappedDeduction(requested: Long, grossAlreadyCharged: Long): Long =
        requested.coerceAtLeast(0L).coerceAtMost((PENALTY_CAP - grossAlreadyCharged.coerceAtLeast(0L)).coerceAtLeast(0L))

    fun performanceScore(habits: List<HabitEntity>, completions: List<CompletionEntity>, today: LocalDate, days: Int): DisciplineScore =
        performanceScoreRange(habits, completions, today.minusDays((days.coerceAtLeast(1) - 1).toLong()), today)

    fun performanceScoreRange(habits: List<HabitEntity>, completions: List<CompletionEntity>, fromDate: LocalDate, today: LocalDate): DisciplineScore {
        val from = minOf(fromDate, today)
        var total = 0
        var done = 0
        for (habit in habits.filter { !it.archived && !it.paused }) {
            val rows = completions.filter { it.habitId == habit.id }
            val skipped = rows.filter { it.isSkipped() }.map { it.epochDay }.toSet()
            val completedDates = rows.filter { !it.isSkipped() && (!habit.isQuantified() || it.value >= habit.targetValue) }
                .map { LocalDate.ofEpochDay(it.epochDay) }.toSet()
            if (habit.schedule() == ScheduleType.WEEKLY) {
                var week = weekRange(from).first
                val lastWeek = weekRange(today).first
                while (!week.isAfter(lastWeek)) {
                    val end = week.plusDays(6)
                    val eligible = (0L..6L).any { offset ->
                        val day = week.plusDays(offset)

                        !day.isBefore(from) && !day.isAfter(today) && !day.isBefore(com.system.habits.ui.effectiveStart(habit)) &&
                            (habit.endEpochDay == 0L || day.toEpochDay() <= habit.endEpochDay) && day.toEpochDay() !in skipped
                    }
                    if (eligible) {
                        val target = habit.weeklyTarget.coerceIn(1, 7)
                        val rangeStart = maxOf(week, from)
                        val rangeEnd = minOf(end, today)
                        val skippedInRange = skipped.count { it in rangeStart.toEpochDay()..rangeEnd.toEpochDay() }
                        val adjustedTarget = (target - skippedInRange).coerceAtLeast(0)
                        total += adjustedTarget
                        done += minOf(adjustedTarget, completedDates.count { !it.isBefore(rangeStart) && !it.isAfter(rangeEnd) })
                    }
                    week = week.plusWeeks(1)
                }
            } else {
                val start = maxOf(from, com.system.habits.ui.effectiveStart(habit))
                val end = minOf(today, if (habit.endEpochDay > 0) LocalDate.ofEpochDay(habit.endEpochDay) else today)
                if (!end.isBefore(start)) {
                    val eligible = scheduledDays(habit, start, end, skipped)
                    total += eligible.size
                    done += eligible.count { it in completedDates }
                }
            }
        }
        return score(total, done)
    }

    fun score(eligible: Int, completed: Int): DisciplineScore {
        val total = eligible.coerceAtLeast(0)
        val done = completed.coerceIn(0, total)
        return DisciplineScore(total, done, total - done)
    }
}
