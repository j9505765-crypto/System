package com.system.habits.ui

import com.system.habits.data.BalanceTransactionEntity
import com.system.habits.data.CategoryEntity
import com.system.habits.data.CompletionEntity
import com.system.habits.data.DisciplineCycleEntity
import com.system.habits.data.DisciplineFailureEntity
import com.system.habits.data.DisciplineLevelEventEntity
import com.system.habits.data.HabitEntity
import com.system.habits.data.HabitEventEntity
import com.system.habits.data.RecoveryTaskEntity
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Deterministic view over existing persisted records; unknown durations stay unknown. */
object StatisticsAnalytics {
    enum class Period(val label: String) { WEEK("Week"), MONTH("Month"), YEAR("Year") }
    data class Daily(
        val date: LocalDate,
        val eligible: Int,
        val completed: Int,
        val missed: Int,
        val completionPercent: Int?,
        val plannedMinutes: Int?,
        val completedMinutes: Int?,
        val unrecordedCompleted: Int,
        val freeMinutes: Int? = null,
        val remainingScheduledMinutes: Int? = null,
        val unrecordedPlanned: Int = 0
    )
    data class PeriodSummary(
        val from: LocalDate, val to: LocalDate, val eligible: Int, val completed: Int,
        val completionPercent: Int?, val plannedMinutes: Int?, val completedMinutes: Int?,
        val previousCompletionPercent: Int?, val completionPointChange: Int?,
        val previousFocusMinutes: Int?, val focusChangeMinutes: Int?,
        val averageDailyCompletionPercent: Int?, val bestCompletionDay: Pair<LocalDate, Int>?, val lowestCompletionDay: Pair<LocalDate, Int>?,
        val unrecordedPlanned: Int, val unrecordedCompleted: Int
    )
    data class CategorySummary(val categoryId: Long, val name: String, val plannedMinutes: Int?, val completedMinutes: Int?, val completedTasks: Int, val eligibleTasks: Int, val completionPercent: Int?, val actualTimeSharePercent: Int?, val plannedTimeSharePercent: Int?, val trendPointChange: Int?, val unrecordedPlannedTasks: Int, val unrecordedCompletedTasks: Int)
    data class TaskSummary(val id: Long, val name: String, val plannedMinutes: Int?, val actualMinutes: Int?, val averageActualMinutes: Int?, val completed: Int, val eligible: Int, val completionPercent: Int?, val trendPointChange: Int?, val unrecordedPlannedScheduled: Int, val unrecordedActualCompletions: Int)
    data class BadHabitSummary(val habitId: Long, val name: String, val occurrences: Int, val previousOccurrences: Int, val pointLoss: Long, val trend: Int?, val avoidancePercent: Int?)
    data class Points(val earned: Long, val lost: Long, val net: Long, val allTimeEarned: Long, val allTimeLost: Long, val allTimeNet: Long, val byDay: Map<LocalDate, Long>, val punishmentLoss: Long, val topEarners: List<Pair<String, Long>>, val topLosses: List<Pair<String, Long>>)
    data class Discipline(val currentLevel: Int, val rollingFailures: Int, val activatedLevels: Int, val punishmentPoints: Long, val completedRecovery: Int, val totalRecovery: Int, val performanceScore: Int?, val previousPerformanceScore: Int?)
    data class TrendPoint(val label: String, val completionPercent: Int?, val plannedMinutes: Int?, val completedMinutes: Int?)
    data class Result(
        val daily: Daily, val previousDay: Daily, val period: PeriodSummary, val weekDays: List<Daily>, val trend: List<TrendPoint>,
        val categories: List<CategorySummary>, val tasks: List<TaskSummary>,
        val badHabits: List<BadHabitSummary>, val badHabitOccurrences: Int, val badHabitOccurrencesPrevious: Int, val badHabitOccurrences7: Int, val badHabitOccurrencesMonth: Int, val points: Points, val discipline: Discipline,
        val allTimeCompletedMinutes: Int?, val averageDailyFocusMinutes: Int?,
        val bestFocusDay: Pair<LocalDate, Int>?, val lowestFocusDay: Pair<LocalDate, Int>?,
        val insights: List<String>, val freeTimeAvailable: Boolean = false
    )

    fun calculate(
        habits: List<HabitEntity>, completions: List<CompletionEntity>, events: List<HabitEventEntity>,
        transactions: List<BalanceTransactionEntity>, categories: List<CategoryEntity>,
        cycles: List<DisciplineCycleEntity>, failures: List<DisciplineFailureEntity>, levels: List<DisciplineLevelEventEntity>,
        recoveryTasks: List<RecoveryTaskEntity>, selected: LocalDate, period: Period
    ): Result {
        val active = habits.filter { !it.archived && !it.paused }
        val habitById = habits.associateBy { it.id }
        val skipped = completions.filter { it.isSkipped() }.groupBy({ it.habitId }, { it.epochDay }).mapValues { it.value.toSet() }
        val doneRows = completions.filter { row ->
            row.status == "DONE" && habitById[row.habitId]?.let { isValueDone(it, row.value) } != false
        }.associateBy { it.habitId to it.epochDay }
        fun daily(date: LocalDate): Daily {
            // A WEEKLY habit has no assigned weekday, so it is not falsely treated as a daily obligation.
            val eligibleHabits = active.filter { it.isGood() && it.schedule().name != "WEEKLY" && isScheduledOn(it, date, skipped[it.id] ?: emptySet()) }
            val completedHabits = eligibleHabits.filter { doneRows.containsKey(it.id to date.toEpochDay()) }
            val planned = eligibleHabits.mapNotNull { it.plannedMinutes }.takeIf { it.isNotEmpty() }?.sum()
            val actualRows = eligibleHabits.mapNotNull { doneRows[it.id to date.toEpochDay()] }
            val actual = actualRows.mapNotNull { it.actualMinutes }.takeIf { it.isNotEmpty() }?.sum()
            val remaining = if (eligibleHabits.any { it.plannedMinutes != null }) {
                eligibleHabits.filterNot { doneRows.containsKey(it.id to date.toEpochDay()) }.mapNotNull { it.plannedMinutes }.sum()
            } else null
            return Daily(date, eligibleHabits.size, completedHabits.size, (eligibleHabits.size - completedHabits.size).coerceAtLeast(0),
                eligibleHabits.size.takeIf { it > 0 }?.let { (completedHabits.size * 100.0 / it).toInt() },
                planned, actual, actualRows.count { it.actualMinutes == null }, remainingScheduledMinutes = remaining,
                unrecordedPlanned = eligibleHabits.count { it.plannedMinutes == null })
        }
        val taskHabits = active.filter { it.isGood() }
        fun habitPeriod(habit: HabitEntity, from: LocalDate, to: LocalDate): Triple<Int, Int, List<CompletionEntity>> {
            if (habit.isBad() || to.isBefore(from)) return Triple(0, 0, emptyList())
            val skipDays = skipped[habit.id] ?: emptySet()
            val doneDates = doneRows.keys.asSequence().filter { it.first == habit.id }.map { LocalDate.ofEpochDay(it.second) }.toSet()
            val window = IntelligenceEngine.windowFor(habit, from, to, selected, doneDates, skipDays, emptyMap())
            val activeFrom = maxOf(from, effectiveStart(habit))
            val activeTo = minOf(to, if (habit.endEpochDay > 0) LocalDate.ofEpochDay(habit.endEpochDay) else to, selected)
            val completedRows = if (activeTo.isBefore(activeFrom)) emptyList() else doneRows.values.filter { row ->
                if (row.habitId != habit.id || row.epochDay !in activeFrom.toEpochDay()..activeTo.toEpochDay() || row.epochDay in skipDays) false
                else habit.schedule().name == "WEEKLY" || isScheduledOn(habit, LocalDate.ofEpochDay(row.epochDay), skipDays)
            }
            return Triple(window.denom, window.success, completedRows)
        }

        val today = daily(selected)
        val previousDay = daily(selected.minusDays(1))
        val (periodFrom, periodToFull) = when (period) {
            Period.WEEK -> weekRange(selected)
            Period.MONTH -> monthRange(selected)
            Period.YEAR -> selected.withDayOfYear(1) to selected.withDayOfYear(selected.lengthOfYear())
        }
        val end = minOf(selected, periodToFull)
        fun aggregateAll(from: LocalDate, to: LocalDate): Triple<Daily, Int?, Int?> {
            if (to.isBefore(from)) return Triple(Daily(from,0,0,0,null,null,null,0), null, null)
            var eligible=0; var complete=0; var planned=0; var plannedKnown=false; var focus=0; var focusKnown=false
            var unrecordedPlanned=0; var unrecordedCompleted=0
            active.forEach { h ->
                val (hEligible, hDone, doneRowsInPeriod) = habitPeriod(h, from, to)
                eligible += hEligible; complete += hDone
                if (h.plannedMinutes != null && hEligible > 0) { planned += h.plannedMinutes * hEligible; plannedKnown=true } else unrecordedPlanned += hEligible
                val known = doneRowsInPeriod.mapNotNull { it.actualMinutes }
                if (known.isNotEmpty()) { focus += known.sum(); focusKnown=true }
                unrecordedCompleted += doneRowsInPeriod.count { it.actualMinutes == null }
            }
            val summary=Daily(from,eligible,complete,(eligible-complete).coerceAtLeast(0),eligible.takeIf{it>0}?.let{(complete*100.0/it).toInt()},if(plannedKnown) planned else null,if(focusKnown) focus else null,unrecordedCompleted, unrecordedPlanned = unrecordedPlanned)
            return Triple(summary, if(plannedKnown) planned else null, if(focusKnown) focus else null)
        }
        val prevFrom = when (period) { Period.WEEK -> periodFrom.minusWeeks(1); Period.MONTH -> periodFrom.minusMonths(1); Period.YEAR -> periodFrom.minusYears(1) }
        val prevTo = when (period) { Period.WEEK -> selected.minusWeeks(1); Period.MONTH -> selected.minusMonths(1); Period.YEAR -> selected.minusYears(1) }
        val (cur, plannedMinutes, focusMinutes) = aggregateAll(periodFrom, end)
        val (prev, _, prevFocus) = aggregateAll(prevFrom, prevTo)
        val percent = cur.eligible.takeIf { it > 0 }?.let { (cur.completed * 100.0 / it).toInt() }
        val prevPercent = prev.eligible.takeIf { it > 0 }?.let { (prev.completed * 100.0 / it).toInt() }
        val completionDays = (0..ChronoUnit.DAYS.between(periodFrom, end).toInt().coerceAtLeast(0))
            .map { daily(periodFrom.plusDays(it.toLong())) }.filter { it.completionPercent != null }
        val averageDailyCompletion = completionDays.takeIf { it.isNotEmpty() }
            ?.let { rows -> rows.sumOf { it.completionPercent!! } / rows.size }
        val bestCompletionDay = completionDays.maxByOrNull { it.completionPercent!! }
            ?.let { it.date to it.completionPercent!! }
        val lowestCompletionDay = completionDays.minByOrNull { it.completionPercent!! }
            ?.let { it.date to it.completionPercent!! }
        val range = PeriodSummary(periodFrom, end, cur.eligible, cur.completed, percent, plannedMinutes, focusMinutes,
            prevPercent, if (percent != null && prevPercent != null) percent - prevPercent else null, prevFocus,
            if (focusMinutes != null && prevFocus != null) focusMinutes - prevFocus else null,
            averageDailyCompletion, bestCompletionDay, lowestCompletionDay, cur.unrecordedPlanned, cur.unrecordedCompleted)
        val (weekStart, _) = weekRange(selected)
        val weekDays = (0..6).map { weekStart.plusDays(it.toLong()) }.filter { !it.isAfter(selected) }.map(::daily)
        val trend = when (period) {
            Period.WEEK -> weekDays.map { TrendPoint(it.date.dayOfWeek.name.take(1), it.completionPercent, it.plannedMinutes, it.completedMinutes) }
            Period.MONTH -> (1..end.dayOfMonth).map { day -> daily(LocalDate.of(end.year, end.month, day)) }.map { TrendPoint(it.date.dayOfMonth.toString(), it.completionPercent, it.plannedMinutes, it.completedMinutes) }
            Period.YEAR -> (1..end.monthValue).map { month ->
                val monthStart = LocalDate.of(end.year, month, 1)
                val monthEnd = minOf(end, monthStart.withDayOfMonth(monthStart.lengthOfMonth()))
                val monthSummary = aggregateAll(monthStart, monthEnd).first
                TrendPoint(monthStart.format(DateTimeFormatter.ofPattern("MMM", Locale.getDefault())), monthSummary.completionPercent, monthSummary.plannedMinutes, monthSummary.completedMinutes)
            }
        }
        val catsById = categories.associateBy { it.id }
        val taskSummaries = taskHabits.map { h ->
            val (eligible, completedCount, completedRows) = habitPeriod(h, periodFrom, end)
            val plan = h.plannedMinutes?.let { it * eligible }
            val actualKnown = completedRows.mapNotNull { it.actualMinutes }
            val currentPct = eligible.takeIf { it > 0 }?.let { completedCount * 100 / it }
            val (prevEligible, prevDone, _) = habitPeriod(h, prevFrom, prevTo)
            val previousPct = prevEligible.takeIf { it > 0 }?.let { prevDone * 100 / it }
            TaskSummary(h.id, h.name, plan, actualKnown.takeIf { it.isNotEmpty() }?.sum(), actualKnown.takeIf { it.isNotEmpty() }?.let { it.sum() / it.size }, completedCount, eligible,
                currentPct, if (currentPct != null && previousPct != null) currentPct - previousPct else null,
                if (h.plannedMinutes == null) eligible else 0, completedRows.count { it.actualMinutes == null })
        }
        val categoryBase = taskHabits.groupBy { it.categoryId }.map { (id, hs) ->
            val matching = taskSummaries.filter { t -> hs.any { it.id == t.id } }
            val eligible = matching.sumOf { it.eligible }; val done = matching.sumOf { it.completed }
            CategorySummary(id, catsById[id]?.name ?: if (id == 0L) "Uncategorized" else "Other", matching.mapNotNull { it.plannedMinutes }.takeIf { it.isNotEmpty() }?.sum(), matching.mapNotNull { it.actualMinutes }.takeIf { it.isNotEmpty() }?.sum(), done, eligible, eligible.takeIf { it>0 }?.let { done*100/it }, null, null, null, matching.sumOf { it.unrecordedPlannedScheduled }, matching.sumOf { it.unrecordedActualCompletions })
        }
        val totalCategoryActual = categoryBase.sumOf { it.completedMinutes ?: 0 }
        val totalCategoryPlanned = categoryBase.sumOf { it.plannedMinutes ?: 0 }
        val categorySummaries = categoryBase.map { c ->
            val group = taskHabits.filter { it.categoryId == c.categoryId }
            val prevEligible = group.sumOf { habitPeriod(it, prevFrom, prevTo).first }
            val prevDone = group.sumOf { habitPeriod(it, prevFrom, prevTo).second }
            val currentPct = c.completionPercent
            val previousPct = prevEligible.takeIf { it > 0 }?.let { prevDone * 100 / it }
            c.copy(actualTimeSharePercent = if (totalCategoryActual > 0 && c.completedMinutes != null) c.completedMinutes * 100 / totalCategoryActual else null,
                plannedTimeSharePercent = if (totalCategoryPlanned > 0 && c.plannedMinutes != null) c.plannedMinutes * 100 / totalCategoryPlanned else null,
                trendPointChange = if (currentPct != null && previousPct != null) currentPct - previousPct else null)
        }.sortedByDescending { it.completedMinutes ?: 0 }
        val bad = active.filter { it.isBad() }.map { habit ->
            val all = events.filter { it.habitId == habit.id }
            val curCount = all.filter { !LocalDate.ofEpochDay(it.epochDay).isBefore(periodFrom) && !LocalDate.ofEpochDay(it.epochDay).isAfter(end) }.sumOf { it.occurrenceCount }
            val prevCount = all.filter { !LocalDate.ofEpochDay(it.epochDay).isBefore(prevFrom) && !LocalDate.ofEpochDay(it.epochDay).isAfter(prevTo) }.sumOf { it.occurrenceCount }
            val loss = all.filter { !LocalDate.ofEpochDay(it.epochDay).isBefore(periodFrom) && !LocalDate.ofEpochDay(it.epochDay).isAfter(end) }.sumOf { kotlin.math.abs(it.penaltyPoints) }
            val occByDay = all.groupBy { LocalDate.ofEpochDay(it.epochDay) }.mapValues { (_, rows) -> rows.sumOf { it.occurrenceCount } }
            val avoidance = IntelligenceEngine.windowFor(habit, periodFrom, end, selected, emptySet(), skipped[habit.id] ?: emptySet(), occByDay).percent
            BadHabitSummary(habit.id, habit.name, curCount, prevCount, loss, if (prevCount > 0) curCount - prevCount else null, avoidance)
        }.sortedWith(compareByDescending<BadHabitSummary> { summary ->
            val h = active.first { it.id == summary.habitId }
            summary.occurrences.toDouble() * (1.0 + h.occurrencePenalty.coerceAtLeast(0).toDouble()) + (summary.trend?.coerceAtLeast(0) ?: 0) * 0.25
        }.thenByDescending { it.pointLoss }).take(3)
        val activeBadIds = active.filter { it.isBad() }.map { it.id }.toSet()
        fun occurrenceCount(from: LocalDate, to: LocalDate): Int = if (to.isBefore(from)) 0 else events.asSequence()
            .filter { it.habitId in activeBadIds && it.epochDay in from.toEpochDay()..minOf(to, selected).toEpochDay() }
            .sumOf { it.occurrenceCount }
        val badPeriodOccurrences = occurrenceCount(periodFrom, end)
        val badPreviousOccurrences = occurrenceCount(prevFrom, prevTo)
        val badWeekOccurrences = occurrenceCount(selected.minusDays(6), selected)
        val badMonthOccurrences = occurrenceCount(selected.withDayOfMonth(1), selected)
        val relevantTx = transactions.filter { it.epochDay in periodFrom.toEpochDay()..end.toEpochDay() }
        val earned = relevantTx.filter { it.points > 0 }.sumOf { it.points }
        val lost = relevantTx.filter { it.points < 0 }.sumOf { kotlin.math.abs(it.points) }
        val byDay = relevantTx.groupBy { LocalDate.ofEpochDay(it.epochDay) }.mapValues { (_, rows) -> rows.sumOf { it.points } }
        val punishmentLoss = relevantTx.filter { it.type == "DISCIPLINE_PENALTY" }.sumOf { kotlin.math.abs(it.points) }
        val topEarners = relevantTx.filter { it.points > 0 }.groupBy { it.habitName.ifBlank { "Other transactions" } }.mapValues { (_, rows) -> rows.sumOf { it.points } }.toList().sortedByDescending { it.second }.take(3)
        val topLosses = relevantTx.filter { it.points < 0 }.groupBy { it.habitName.ifBlank { "Other transactions" } }.mapValues { (_, rows) -> rows.sumOf { kotlin.math.abs(it.points) } }.toList().sortedByDescending { it.second }.take(3)
        val sevenDayStart = selected.minusDays(6).toEpochDay()
        val rolling = failures.count { it.active && it.epochDay in sevenDayStart..selected.toEpochDay() }
        val activeLevels = levels.filter { it.reversedAt == 0L }
        val currentCycle = cycles.filter { it.status == "ACTIVE" }.maxByOrNull { it.startedAt }
        val currentLevel = activeLevels.filter { it.cycleId == currentCycle?.cycleId }.maxByOrNull { it.occurredAt }?.level ?: 0
        val currentRecovery = currentCycle?.let { cycle -> recoveryTasks.filter { it.cycleId == cycle.cycleId } }.orEmpty()
        val recoveryDone = currentRecovery.count { it.completedAt > 0 }
        val activePunishmentPoints = transactions.filter { it.type == "DISCIPLINE_PENALTY" && it.points < 0 }.sumOf { kotlin.math.abs(it.points) }
        val score = com.system.habits.data.DisciplineProtocol.performanceScore(active, completions, selected, 7).percent
        val priorScore = com.system.habits.data.DisciplineProtocol.performanceScoreRange(active, completions, selected.minusDays(13), selected.minusDays(7)).percent
        val discipline = Discipline(currentLevel, rolling, levels.size, activePunishmentPoints, recoveryDone, currentRecovery.size, score, priorScore)
        val focusDays = buildList {
            var d = periodFrom
            while (!d.isAfter(end)) { daily(d).completedMinutes?.let { add(d to it) }; d = d.plusDays(1) }
        }
        val allTimeFocus = completions.filter { row -> row.status == "DONE" && row.actualMinutes != null && habitById[row.habitId]?.let { it.isGood() && !it.archived && !it.paused } == true }.sumOf { it.actualMinutes!! }
        val allTimeFocusResult = allTimeFocus.takeIf { completions.any { row -> row.status == "DONE" && row.actualMinutes != null && habitById[row.habitId]?.let { it.isGood() && !it.archived && !it.paused } == true } }
        val dailyAverage = focusDays.takeIf { it.isNotEmpty() }?.let { it.sumOf { row -> row.second } / it.size }
        val bestFocus = focusDays.maxByOrNull { it.second }
        val lowestFocus = focusDays.minByOrNull { it.second }
        val insights = mutableListOf<String>()
        if (percent != null && prevPercent != null) insights += "${rangeName(period)} completion ${if (percent-prevPercent>=0) "improved" else "declined"} from $prevPercent% to $percent% (${if (percent-prevPercent>=0) "+" else ""}${percent-prevPercent} percentage points)."
        if (focusMinutes != null && prevFocus != null && focusMinutes != prevFocus) insights += "Recorded focus time ${if (focusMinutes>prevFocus) "increased" else "decreased"} by ${formatDuration(kotlin.math.abs(focusMinutes-prevFocus))} versus the comparable previous period."
        if (categorySummaries.size >= 2) categorySummaries.firstOrNull { it.completedMinutes != null }?.let { insights += "${it.name} has the most recorded completed time (${formatDuration(it.completedMinutes!!)})." }
        bad.firstOrNull { it.occurrences > 0 }?.let { insights += "${it.name} has the most recorded bad-habit occurrences (${it.occurrences}) in this period." }
        if (discipline.performanceScore != null && discipline.previousPerformanceScore != null) insights += "Seven-day discipline consistency ${if (discipline.performanceScore >= discipline.previousPerformanceScore) "improved" else "declined"} from ${discipline.previousPerformanceScore}% to ${discipline.performanceScore}% (${discipline.performanceScore - discipline.previousPerformanceScore} percentage points)."
        if (dailyAverage != null) insights += "Average recorded focus time was ${formatDuration(dailyAverage)} on days with saved durations."
        bestFocus?.let { insights += "Best recorded focus day was ${it.first}: ${formatDuration(it.second)}." }
        if (weekDays.size >= 2) {
            val best = weekDays.filter { it.completionPercent != null }.maxByOrNull { it.completionPercent!! }
            if (best != null) insights += "Best day so far: ${best.date.dayOfWeek.name.lowercase().replaceFirstChar(Char::uppercase)} (${best.completionPercent}%)."
        }
        if (today.eligible == 0) insights += "No eligible scheduled tasks on ${selected}; completion rate is unavailable for this date."
        if (today.unrecordedCompleted > 0) insights += "${today.unrecordedCompleted} completed task${if (today.unrecordedCompleted == 1) " has" else "s have"} no actual duration recorded; focus time excludes them."
        if (insights.isEmpty()) insights += "More recorded activity is needed before a reliable comparison or insight is available."
        return Result(today, previousDay, range, weekDays, trend, categorySummaries, taskSummaries.sortedByDescending { it.actualMinutes ?: it.plannedMinutes ?: 0 }, bad,
            badPeriodOccurrences, badPreviousOccurrences, badWeekOccurrences, badMonthOccurrences,
            Points(earned,lost,earned-lost,transactions.filter { it.points > 0 }.sumOf { it.points },transactions.filter { it.points < 0 }.sumOf { kotlin.math.abs(it.points) },BalanceLogic.balanceFromTransactions(transactions),byDay,punishmentLoss,topEarners,topLosses), discipline, allTimeFocusResult, dailyAverage, bestFocus, lowestFocus, insights.take(5), false)
    }

    private fun rangeName(period: Period) = when(period) { Period.WEEK -> "This week"; Period.MONTH -> "This month"; Period.YEAR -> "This year" }
    fun formatDuration(minutes: Int): String = "${minutes / 60}h ${minutes % 60}m"
}
