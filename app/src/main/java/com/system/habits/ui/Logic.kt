package com.system.habits.ui

import com.system.habits.data.DefaultSorting
import com.system.habits.data.HabitEntity
import com.system.habits.data.ScheduleType
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

val HABIT_COLORS: List<Int> = listOf(
    0xFFE91E63.toInt(), 0xFF2196F3.toInt(), 0xFFFF9800.toInt(), 0xFF4CAF50.toInt(),
    0xFF9C27B0.toInt(), 0xFF00BCD4.toInt(), 0xFFF44336.toInt(), 0xFF3F51B5.toInt(),
    0xFF009688.toInt(), 0xFFFF5722.toInt(), 0xFF2DD4BF.toInt(), 0xFFFACC15.toInt()
)
val HABIT_COLOR_NAMES: List<String> = listOf(
    "Pink", "Blue", "Orange", "Green", "Purple", "Cyan",
    "Red", "Indigo", "Teal", "Deep orange", "Mint", "Yellow"
)
val HABIT_ICONS: List<String> = listOf(
    "\u2713", "\u2605", "\u25CF", "\u25B2", "\u25C6", "\u2665",
    "\u2691", "\u2600", "\u263E", "\u270E", "\u25CE", "\u2B22"
)
val ACCENT_COLORS: List<Int> = listOf(
    0xFF2DD4BF.toInt(), 0xFF60A5FA.toInt(), 0xFFA78BFA.toInt(),
    0xFFF472B6.toInt(), 0xFFFACC15.toInt(), 0xFFFB923C.toInt()
)

fun weekdayBit(date: LocalDate): Int = when (date.dayOfWeek) {
    DayOfWeek.MONDAY -> 1
    DayOfWeek.TUESDAY -> 2
    DayOfWeek.WEDNESDAY -> 4
    DayOfWeek.THURSDAY -> 8
    DayOfWeek.FRIDAY -> 16
    DayOfWeek.SATURDAY -> 32
    DayOfWeek.SUNDAY -> 64
}

fun effectiveStart(habit: HabitEntity): LocalDate {
    val created = createdDate(habit)
    val custom = if (habit.startEpochDay > 0) LocalDate.ofEpochDay(habit.startEpochDay) else created
    return maxOf(created, custom)
}

fun isScheduledOn(habit: HabitEntity, date: LocalDate, skipped: Set<Long> = emptySet()): Boolean {
    if (habit.paused || habit.archived) return false
    if (skipped.contains(date.toEpochDay())) return false
    if (date.isBefore(effectiveStart(habit))) return false
    if (habit.endEpochDay > 0 && date.isAfter(LocalDate.ofEpochDay(habit.endEpochDay))) return false
    return when (habit.schedule()) {
        ScheduleType.DAILY -> true
        ScheduleType.WEEKDAYS -> (habit.weekdaysMask and weekdayBit(date)) != 0
        ScheduleType.WEEKLY -> true
        ScheduleType.MONTHLY -> date.dayOfMonth == habit.monthlyDay.coerceIn(1, 28)
        ScheduleType.CUSTOM -> {
            val created = effectiveStart(habit)
            val diff = date.toEpochDay() - created.toEpochDay()
            diff >= 0 && diff % habit.customIntervalDays.coerceAtLeast(1).toLong() == 0L
        }
    }
}

/** Value-aware: for Count/Measure a day only counts as done when the target is met. */
fun isValueDone(habit: HabitEntity, value: Double): Boolean =
    if (habit.isQuantified()) value >= habit.targetValue && habit.targetValue > 0 else true

fun progressFraction(habit: HabitEntity, value: Double): Float {
    if (!habit.isQuantified()) return if (value > 0) 1f else 0f
    val target = habit.targetValue.takeIf { it > 0 } ?: return 0f
    return (value / target).toFloat().coerceIn(0f, 1f)
}

fun formatValue(v: Double): String =
    if (!v.isFinite()) "0" else if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.US, "%.1f", v).trimEnd('0').trimEnd('.')

fun streakMilestones(best: Int): List<Int> = listOf(3, 7, 14, 30, 60, 100, 180, 365).filter { best >= it }

fun createdDate(habit: HabitEntity): LocalDate =
    java.time.Instant.ofEpochMilli(habit.createdAt)
        .atZone(java.time.ZoneId.systemDefault()).toLocalDate()

fun scheduledDays(habit: HabitEntity, from: LocalDate, to: LocalDate, skipped: Set<Long> = emptySet()): List<LocalDate> {
    if (to.isBefore(from)) return emptyList()
    var d = from
    val out = mutableListOf<LocalDate>()
    while (!d.isAfter(to)) {
        if (isScheduledOn(habit, d, skipped)) out.add(d)
        d = d.plusDays(1)
    }
    return out
}

fun weekRange(date: LocalDate): Pair<LocalDate, LocalDate> {
    val monday = date.minusDays((date.dayOfWeek.value - 1).toLong())
    return monday to monday.plusDays(6)
}

fun monthRange(date: LocalDate): Pair<LocalDate, LocalDate> =
    date.withDayOfMonth(1) to date.withDayOfMonth(date.lengthOfMonth())

fun completionsInPeriod(completed: Set<LocalDate>, from: LocalDate, to: LocalDate): Int =
    completed.count { !it.isBefore(from) && !it.isAfter(to) }

fun periodTarget(habit: HabitEntity, from: LocalDate, to: LocalDate): Int = when (habit.schedule()) {
    ScheduleType.WEEKLY -> {
        val (wFrom, _) = weekRange(from)
        val (_, wTo) = weekRange(to)
        val weeks = ((wTo.toEpochDay() - wFrom.toEpochDay()) / 7 + 1).toInt().coerceAtLeast(1)
        habit.weeklyTarget.coerceIn(1, 7) * weeks
    }
    else -> scheduledDays(habit, from, to).size
}

data class Streaks(val current: Int, val best: Int)

fun computeStreaks(habit: HabitEntity, completed: Set<LocalDate>, today: LocalDate, skipped: Set<Long> = emptySet()): Streaks {
    if (habit.schedule() == ScheduleType.WEEKLY) {
        val target = habit.weeklyTarget.coerceIn(1, 7)
        val start = effectiveStart(habit)
        var weekStart = weekRange(start).first
        val thisWeekStart = weekRange(today).first
        var best = 0
        var run = 0
        var runBeforeCurrentWeek = 0
        while (!weekStart.isAfter(thisWeekStart)) {
            val count = completionsInPeriod(completed.filter { !it.isBefore(start) }.toSet(), weekStart, weekStart.plusDays(6))
            if (weekStart == thisWeekStart) runBeforeCurrentWeek = run
            if (count >= target) {
                run++
                if (run > best) best = run
            } else {
                run = 0
            }
            weekStart = weekStart.plusWeeks(1)
        }
        val thisWeekCount = completionsInPeriod(completed.filter { !it.isBefore(start) }.toSet(), thisWeekStart, thisWeekStart.plusDays(6))
        val current = if (thisWeekCount >= target) run else runBeforeCurrentWeek
        return Streaks(current, best)
    }
    val days = scheduledDays(habit, effectiveStart(habit), today, skipped)
    var best = 0
    var run = 0
    var current = 0
    for ((index, day) in days.withIndex()) {
        if (completed.contains(day)) {
            run++
            if (run > best) best = run
        } else {
            run = 0
        }
        if (index == days.lastIndex) {
            current = if (completed.contains(day)) run else {
                // Today scheduled but not done yet does not break the streak yet:
                // current reflects the run ending at the previous scheduled day.
                var r = 0
                var i = index - 1
                while (i >= 0 && completed.contains(days[i])) { r++; i-- }
                r
            }
        }
    }
    if (days.isEmpty()) return Streaks(0, 0)
    return Streaks(current, best)
}

fun completionPercent(habit: HabitEntity, completed: Set<LocalDate>, today: LocalDate, skipped: Set<Long> = emptySet()): Int {
    val days = scheduledDays(habit, effectiveStart(habit), today, skipped)
    if (days.isEmpty()) return 0
    val done = days.count { completed.contains(it) }
    return ((done * 100.0) / days.size).roundToInt()
}

fun lastScheduledDays(habit: HabitEntity, today: LocalDate, count: Int): List<LocalDate> {
    val days = scheduledDays(habit, createdDate(habit).minusDays(400), today)
    return days.takeLast(count)
}

// Habit-card completion grid: a FIXED 14 x 2 cell matrix. Cell size is always
// derived from the available width divided by the fixed column count, and
// short histories are front-padded with neutral null cells. This prevents the
// v3.0.0 defect where a habit created today (exactly 1 scheduled day) rendered
// as one giant full-width square.
const val HABIT_GRID_COLUMNS = 14
const val HABIT_GRID_ROWS = 2
const val HABIT_GRID_CELLS = HABIT_GRID_COLUMNS * HABIT_GRID_ROWS

fun paddedGridDays(days: List<LocalDate>, totalCells: Int = HABIT_GRID_CELLS): List<LocalDate?> {
    if (totalCells <= 0) return emptyList()
    val taken = days.takeLast(totalCells)
    return List((totalCells - taken.size).coerceAtLeast(0)) { null } + taken
}

fun gridCellSizeDp(availableWidthDp: Float, columns: Int = HABIT_GRID_COLUMNS, gapDp: Float = 3f): Float {
    if (columns <= 0 || availableWidthDp <= 0f) return 0f
    val gaps = gapDp * (columns - 1).coerceAtLeast(0)
    return ((availableWidthDp - gaps) / columns).coerceAtLeast(0f)
}

fun gridRowCount(totalCells: Int, columns: Int = HABIT_GRID_COLUMNS): Int =
    if (columns <= 0 || totalCells <= 0) 0 else (totalCells + columns - 1) / columns

fun scheduleSummary(habit: HabitEntity): String = when (habit.schedule()) {
    ScheduleType.DAILY -> "Every day"
    ScheduleType.WEEKDAYS -> {
        val names = listOf(
            DayOfWeek.MONDAY to "Mon", DayOfWeek.TUESDAY to "Tue", DayOfWeek.WEDNESDAY to "Wed",
            DayOfWeek.THURSDAY to "Thu", DayOfWeek.FRIDAY to "Fri", DayOfWeek.SATURDAY to "Sat",
            DayOfWeek.SUNDAY to "Sun"
        ).filter { (habit.weekdaysMask and weekdayBitFor(it.first)) != 0 }.map { it.second }
        if (names.isEmpty()) "No days selected" else names.joinToString(", ")
    }
    ScheduleType.WEEKLY -> "${habit.weeklyTarget.coerceIn(1, 7)}x per week"
    ScheduleType.CUSTOM -> "Every ${habit.customIntervalDays.coerceAtLeast(1)} day${if (habit.customIntervalDays == 1) "" else "s"}"
    ScheduleType.MONTHLY -> "Monthly on day ${habit.monthlyDay.coerceIn(1, 28)}"
}

fun weekdayBitFor(day: DayOfWeek): Int = when (day) {
    DayOfWeek.MONDAY -> 1
    DayOfWeek.TUESDAY -> 2
    DayOfWeek.WEDNESDAY -> 4
    DayOfWeek.THURSDAY -> 8
    DayOfWeek.FRIDAY -> 16
    DayOfWeek.SATURDAY -> 32
    DayOfWeek.SUNDAY -> 64
}

fun formatMinutes(minutes: Int): String {
    val h24 = (minutes / 60) % 24
    val m = minutes % 60
    val suffix = if (h24 >= 12) "PM" else "AM"
    val h12 = if (h24 % 12 == 0) 12 else h24 % 12
    return "$h12:${String.format(Locale.US, "%02d", m)} $suffix"
}

fun sortHabits(
    habits: List<HabitEntity>,
    completionsByHabit: Map<Long, Set<LocalDate>>,
    sorting: DefaultSorting,
    today: LocalDate
): List<HabitEntity> = when (sorting) {
    DefaultSorting.MANUAL -> habits.sortedWith(compareBy({ it.sortOrder }, { it.createdAt }))
    DefaultSorting.NAME -> habits.sortedBy { it.name.lowercase() }
    DefaultSorting.PROGRESS -> habits.sortedByDescending {
        completionPercent(it, completionsByHabit[it.id] ?: emptySet(), today)
    }
    DefaultSorting.STREAK -> habits.sortedByDescending {
        computeStreaks(it, completionsByHabit[it.id] ?: emptySet(), today).current
    }
}

private fun Double.roundToInt(): Int = kotlin.math.round(this).toInt()

data class OverallStats(
    val completionPercent: Int,
    val totalCompletions: Int,
    val currentStreak: Int,
    val bestStreak: Int,
    val last7Percent: Int,
    val last30Percent: Int
)

fun overallStats(
    habits: List<HabitEntity>,
    completionsByHabit: Map<Long, Set<LocalDate>>,
    today: LocalDate
): OverallStats {
    val total = completionsByHabit.values.sumOf { it.size }
    val currents = habits.map { computeStreaks(it, completionsByHabit[it.id] ?: emptySet(), today) }
    fun percentIn(from: LocalDate, to: LocalDate): Int {
        var scheduled = 0
        var done = 0
        habits.forEach { habit ->
            val days = scheduledDays(habit, maxOf(from, createdDate(habit)), to)
            scheduled += days.size
            val completed = completionsByHabit[habit.id] ?: emptySet()
            done += days.count { completed.contains(it) }
        }
        if (scheduled == 0) return 0
        return ((done * 100.0) / scheduled).roundToInt()
    }
    val earliest = habits.minOfOrNull { createdDate(it) } ?: today
    return OverallStats(
        completionPercent = percentIn(earliest, today),
        totalCompletions = total,
        currentStreak = currents.maxOfOrNull { it.current } ?: 0,
        bestStreak = currents.maxOfOrNull { it.best } ?: 0,
        last7Percent = percentIn(today.minusDays(6), today),
        last30Percent = percentIn(today.minusDays(29), today)
    )
}

fun dayPercent(
    habits: List<HabitEntity>,
    completionsByHabit: Map<Long, Set<LocalDate>>,
    day: LocalDate
): Int {
    var scheduled = 0
    var done = 0
    habits.forEach { habit ->
        if (isScheduledOn(habit, day) && !createdDate(habit).isAfter(day)) {
            scheduled++
            if ((completionsByHabit[habit.id] ?: emptySet()).contains(day)) done++
        }
    }
    if (scheduled == 0) return 0
    return ((done * 100.0) / scheduled).roundToInt()
}

fun trackSummary(habit: HabitEntity): String = when (habit.track()) {
    com.system.habits.data.TrackType.YES_NO -> "Yes/No"
    com.system.habits.data.TrackType.COUNT -> "Count · target ${formatValue(habit.targetValue)}${if (habit.unit.isNotBlank()) " ${habit.unit}" else ""}"
    com.system.habits.data.TrackType.MEASURE -> "Measure · target ${formatValue(habit.targetValue)}${if (habit.unit.isNotBlank()) " ${habit.unit}" else ""}"
    com.system.habits.data.TrackType.QUIT -> "Quit / Bad habit"
}
