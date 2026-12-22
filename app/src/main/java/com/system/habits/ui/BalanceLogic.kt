package com.system.habits.ui

import com.system.habits.data.HabitEntity
import com.system.habits.data.PenaltyFrequency
import java.time.LocalDate
import java.time.YearMonth

object BalanceLogic {
    const val AUTO_CHARGE_AMOUNT = 25L
    const val AUTO_CHARGE_INTERVAL_MILLIS = 86_400_000L

    fun saturatingAdd(a: Long, b: Long): Long {
        val r = a + b
        // Overflow detection: sign flips when adding opposite-sign operands that should keep sign.
        if (((a xor r) and (b xor r)) < 0) {
            return if (a > 0) Long.MAX_VALUE else Long.MIN_VALUE
        }
        return r
    }

    fun parsePoints(raw: String): Long? {
        val cleaned = raw.trim().replace(",", "").replace(" ", "")
        if (cleaned.isEmpty()) return null
        return cleaned.toLongOrNull()
    }

    fun formatPoints(points: Long): String {
        val negative = points < 0
        val digits = if (negative && points != Long.MIN_VALUE) (-points).toString() else points.toString().removePrefix("-")
        val sb = StringBuilder()
        var count = 0
        for (i in digits.indices.reversed()) {
            if (count == 3) {
                sb.append(',')
                count = 0
            }
            sb.append(digits[i])
            count++
        }
        val grouped = sb.reverse().toString()
        return if (negative) "-$grouped" else grouped
    }

    fun formatSigned(points: Long): String = when {
        points > 0 -> "+" + formatPoints(points)
        points < 0 -> formatPoints(points)
        else -> "0"
    }

    fun scoringStartDate(habit: HabitEntity): LocalDate =
        if (habit.scoringStartEpochDay > 0) LocalDate.ofEpochDay(habit.scoringStartEpochDay)
        else createdDate(habit)

    fun goodRewardRef(habitId: Long, epochDay: Long) = "good-reward:$habitId:$epochDay"
    fun goodMissedRef(habitId: Long, epochDay: Long) = "good-missed:$habitId:$epochDay"
    fun goodMissedWeekRef(habitId: Long, weekStartEpochDay: Long) = "good-missed-week:$habitId:$weekStartEpochDay"
    fun badAvoidRef(habitId: Long, periodEpochDay: Long) = "bad-avoid:$habitId:$periodEpochDay"
    fun badOccurrenceRef(eventId: Long) = "bad-occ:$eventId"
    fun badOccurrenceDayRef(habitId: Long, epochDay: Long) = "bad-occ-day:$habitId:$epochDay"
    fun badOccurrenceCustomRef(habitId: Long, epochDay: Long, cumulativeCount: Int) =
        "bad-occ-custom:$habitId:$epochDay:$cumulativeCount"
    fun autoChargeRef(scheduledAtMillis: Long) = "auto-negative:$scheduledAtMillis"
    fun lateCompletionReversalRef(habitId: Long, epochDay: Long) = "good-missed-reversal:$habitId:$epochDay"
    fun occurrenceUndoRef(eventId: Long) = "bad-occ-undo:$eventId"

    fun avoidancePeriodEpochDay(habit: HabitEntity, date: LocalDate): Long =
        if (habit.schedule() == com.system.habits.data.ScheduleType.WEEKLY) weekRange(date).first.toEpochDay()
        else date.toEpochDay()

    /**
     * Missed scheduled days (< today) on/after scoring start, not completed.
     * Only for non-weekly good habits; weekly habits use [missedWeeksForWeeklyGood].
     */
    fun missedDaysForGood(habit: HabitEntity, completed: Set<LocalDate>, today: LocalDate, graceDays: Int = 0, skipped: Set<Long> = emptySet()): List<LocalDate> {
        if (!habit.isGood()) return emptyList()
        if (habit.schedule() == com.system.habits.data.ScheduleType.WEEKLY) return emptyList()
        if (habit.paused || habit.archived) return emptyList()
        val start = maxOf(scoringStartDate(habit), effectiveStart(habit))
        val end = today.minusDays(graceDays.coerceAtLeast(0) + 1L)
        if (end.isBefore(start)) return emptyList()
        return scheduledDays(habit, start, end, skipped).filter { !completed.contains(it) }
    }

    /**
     * Fully-ended weeks before the current week whose completion count is below target.
     * Returns week-start dates.
     */
    fun missedWeeksForWeeklyGood(
        habit: HabitEntity,
        completed: Set<LocalDate>,
        today: LocalDate,
        skipped: Set<Long> = emptySet()
    ): List<LocalDate> {
        if (!habit.isGood() || habit.schedule() != com.system.habits.data.ScheduleType.WEEKLY) return emptyList()
        val start = maxOf(scoringStartDate(habit), createdDate(habit))
        var weekStart = weekRange(start).first
        val currentWeekStart = weekRange(today).first
        val out = mutableListOf<LocalDate>()
        while (weekStart.isBefore(currentWeekStart)) {
            val weekEnd = weekStart.plusDays(6)
            if (!weekEnd.isBefore(start) && !weekEnd.isAfter(today.minusDays(1))) {
                if (weeklyMissedCount(habit, weekStart, completed, skipped) > 0) out.add(weekStart)
            }
            weekStart = weekStart.plusWeeks(1)
        }
        return out
    }

    /** Remaining weekly target after eligible completions and explicitly skipped occurrences. */
    fun weeklyMissedCount(
        habit: HabitEntity,
        weekStart: LocalDate,
        completed: Set<LocalDate>,
        skipped: Set<Long>
    ): Int {
        val weekEnd = weekStart.plusDays(6)
        val activeStart = maxOf(scoringStartDate(habit), effectiveStart(habit))
        val activeEnd = if (habit.endEpochDay > 0) LocalDate.ofEpochDay(habit.endEpochDay) else weekEnd
        val from = maxOf(weekStart, activeStart)
        val to = minOf(weekEnd, activeEnd)
        if (to.isBefore(from)) return 0
        val completions = completionsInPeriod(completed, from, to)
        val skippedCount = skipped.count { it in from.toEpochDay()..to.toEpochDay() }
        return (habit.weeklyTarget.coerceIn(1, 7) - completions - skippedCount).coerceAtLeast(0)
    }

    fun shouldPenalizeOccurrence(
        frequency: PenaltyFrequency,
        priorOccurrencesToday: Int,
        customEvery: Long
    ): Boolean {
        val thisIndex = priorOccurrencesToday + 1
        return when (frequency) {
            PenaltyFrequency.PER_OCCURRENCE -> true
            PenaltyFrequency.PER_DAY -> priorOccurrencesToday == 0
            PenaltyFrequency.CUSTOM -> {
                val every = customEvery.coerceAtLeast(1)
                thisIndex.toLong() % every == 0L
            }
        }
    }

    data class AutoChargePlan(
        val scheduledTimestamps: List<Long>,
        val newBalance: Long,
        val lastProcessedTimestamp: Long,
        val nextChargeTimestamp: Long
    )

    /**
     * Pure planner for automatic negative-balance charges. Fake-clock friendly:
     * all times are explicit millisecond parameters, never the wall clock.
     */
    fun planAutoCharges(
        balance: Long,
        lastProcessedTimestamp: Long,
        nextChargeTimestamp: Long,
        chargeAmount: Long = AUTO_CHARGE_AMOUNT,
        intervalMillis: Long = AUTO_CHARGE_INTERVAL_MILLIS,
        nowMillis: Long
    ): AutoChargePlan {
        val interval = intervalMillis.coerceAtLeast(1L)
        val amount = chargeAmount.coerceAtLeast(0)
        if (balance >= 0) {
            return AutoChargePlan(emptyList(), balance, lastProcessedTimestamp, 0L)
        }
        val effectiveNext = if (nextChargeTimestamp > 0) nextChargeTimestamp else nowMillis + interval
        if (nowMillis < effectiveNext) {
            return AutoChargePlan(emptyList(), balance, lastProcessedTimestamp, effectiveNext)
        }
        var bal = balance
        var last = lastProcessedTimestamp
        var next = effectiveNext
        val charges = mutableListOf<Long>()
        while (next <= nowMillis) {
            charges.add(next)
            bal = saturatingAdd(bal, -amount)
            last = next
            next += interval
            if (charges.size > 100_000) break
        }
        return AutoChargePlan(charges, bal, last, next)
    }

    fun adjustNextCharge(balance: Long, nextChargeTimestamp: Long, nowMillis: Long, intervalMillis: Long): Long = when {
        balance >= 0 -> 0L
        nextChargeTimestamp > 0 -> nextChargeTimestamp
        else -> nowMillis + intervalMillis.coerceAtLeast(1L)
    }

    fun formatCountdown(diffMillis: Long): String {
        if (diffMillis <= 0) return "due now"
        val totalSeconds = diffMillis / 1000
        val days = totalSeconds / 86_400
        val hours = (totalSeconds % 86_400) / 3600
        val minutes = (totalSeconds % 3600) / 60
        return when {
            days > 0 -> "${days}d ${hours}h"
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m"
            else -> "${totalSeconds}s"
        }
    }

    fun totalEarned(transactions: List<com.system.habits.data.BalanceTransactionEntity>): Long =
        transactions.filter { it.points > 0 }.fold(0L) { acc, tx -> saturatingAdd(acc, tx.points) }

    fun totalDeducted(transactions: List<com.system.habits.data.BalanceTransactionEntity>): Long =
        transactions.filter { it.points < 0 }.fold(0L) { acc, tx -> saturatingAdd(acc, -tx.points) }

    fun netOnDay(transactions: List<com.system.habits.data.BalanceTransactionEntity>, epochDay: Long): Long =
        transactions.filter { it.epochDay == epochDay }.fold(0L) { acc, tx -> saturatingAdd(acc, tx.points) }

    fun netInMonth(
        transactions: List<com.system.habits.data.BalanceTransactionEntity>,
        month: YearMonth
    ): Long = transactions
        .filter { YearMonth.from(LocalDate.ofEpochDay(it.epochDay)) == month }
        .fold(0L) { acc, tx -> saturatingAdd(acc, tx.points) }

    fun countTargetRef(habitId: Long, epochDay: Long) = "count-target:$habitId:$epochDay"
    fun proportionalRef(habitId: Long, epochDay: Long, oldValue: Double, newValue: Double, stamp: Long) =
        "proportional:$habitId:$epochDay:$oldValue:$newValue:$stamp"

    /** Points for a value: TARGET_ONLY pays full reward at target; PROPORTIONAL pays linearly (capped at target). */
    fun valuePoints(habit: HabitEntity, value: Double): Long {
        val target = habit.targetValue.takeIf { it > 0 } ?: return 0L
        val reward = habit.rewardPoints.coerceAtLeast(0)
        return when (habit.countRuleEnum()) {
            com.system.habits.data.CountMeasureRule.TARGET_ONLY,
            com.system.habits.data.CountMeasureRule.TARGET_PLUS_PENALTY ->
                if (value >= target) reward else 0L
            com.system.habits.data.CountMeasureRule.PROPORTIONAL -> {
                val frac = (value / target).coerceIn(0.0, 1.0)
                kotlin.math.round(reward * frac).toLong()
            }
        }
    }

    /** Authoritative balance: the saturating sum of every saved transaction. */
    fun balanceFromTransactions(transactions: List<com.system.habits.data.BalanceTransactionEntity>): Long =
        transactions.fold(0L) { acc, tx -> saturatingAdd(acc, tx.points) }

    fun goodRewardReversalRef(habitId: Long, epochDay: Long) = "good-reward-reversal:$habitId:$epochDay"
    fun badAvoidReversalRef(habitId: Long, periodEpochDay: Long) = "bad-avoid-reversal:$habitId:$periodEpochDay"
    fun lateReversalRefForMissed(missedRef: String) = "good-missed-reversal:$missedRef"

    /** Cycle index encoded in a reward reference: 0 for the plain base key, n for base:cN. */
    fun rewardCycleOf(referenceKey: String, baseRef: String): Int? = when {
        referenceKey == baseRef -> 0
        referenceKey.startsWith("$baseRef:c") -> referenceKey.removePrefix("$baseRef:c").toIntOrNull()
        else -> null
    }

    fun rewardRefForCycle(baseRef: String, cycle: Int): String =
        if (cycle <= 0) baseRef else "$baseRef:c$cycle"

    /**
     * The currently active reward for one habit/day (or avoidance period), if any.
     * Rewards and their reversals share the same cycle suffix, so any number of
     * complete -> undo -> complete cycles stays exactly-once: a cycle is active
     * when its reward exists and its reversal does not.
     */
    fun activeRewardTransaction(
        transactions: List<com.system.habits.data.BalanceTransactionEntity>,
        habitId: Long,
        baseRef: String,
        reversalBaseRef: String
    ): com.system.habits.data.BalanceTransactionEntity? {
        val reversedCycles = transactions
            .filter { it.habitId == habitId }
            .mapNotNull { rewardCycleOf(it.referenceKey, reversalBaseRef) }
            .toSet()
        return transactions
            .filter { it.habitId == habitId && rewardCycleOf(it.referenceKey, baseRef) != null }
            .sortedBy { rewardCycleOf(it.referenceKey, baseRef) ?: -1 }
            .lastOrNull { (rewardCycleOf(it.referenceKey, baseRef) ?: -1) !in reversedCycles }
    }

    /** Reference for the next reward cycle: advances past every reversal already recorded. */
    fun nextRewardReference(
        transactions: List<com.system.habits.data.BalanceTransactionEntity>,
        habitId: Long,
        baseRef: String,
        reversalBaseRef: String
    ): String {
        val reversedCount = transactions.count {
            it.habitId == habitId && rewardCycleOf(it.referenceKey, reversalBaseRef) != null
        }
        return rewardRefForCycle(baseRef, reversedCount)
    }

    /** Reversal reference that mirrors the cycle of the reward it reverses. */
    fun reversalReferenceFor(rewardReferenceKey: String, baseRef: String, reversalBaseRef: String): String {
        val cycle = rewardCycleOf(rewardReferenceKey, baseRef) ?: 0
        return rewardRefForCycle(reversalBaseRef, cycle)
    }

    /**
     * Unique generation-suffixed reference for the next Count/Measure value
     * delta on a habit/day. The generation counts every delta already saved
     * for that day (including the legacy plain count-target key), so upward
     * and downward corrections each apply exactly once and never collide.
     */
    fun valueDeltaReference(
        transactions: List<com.system.habits.data.BalanceTransactionEntity>,
        habitId: Long,
        epochDay: Long,
        proportional: Boolean
    ): String {
        if (proportional) {
            val prefix = "proportional:$habitId:$epochDay:"
            val generation = transactions.count { it.habitId == habitId && it.referenceKey.startsWith(prefix) }
            return "$prefix:g$generation"
        }
        val base = countTargetRef(habitId, epochDay)
        val generation = transactions.count {
            it.habitId == habitId && (it.referenceKey == base || it.referenceKey.startsWith("$base:"))
        }
        return "$base:g$generation"
    }

    /**
     * True when a late-completion reversal for this missed penalty already
     * exists, under the new missed-keyed reference or any legacy per-date
     * reversal from an older version. Weekly misses accept a legacy reversal
     * anywhere in the missed week; daily misses only on the missed date.
     */
    fun lateReversalAlreadyApplied(
        transactions: List<com.system.habits.data.BalanceTransactionEntity>,
        habitId: Long,
        missedRef: String,
        missedEpochDay: Long,
        weeklyMissed: Boolean
    ): Boolean {
        if (transactions.any { it.habitId == habitId && it.referenceKey == lateReversalRefForMissed(missedRef) }) {
            return true
        }
        if (!weeklyMissed) {
            val legacy = "good-missed-reversal:$habitId:$missedEpochDay"
            return transactions.any { it.habitId == habitId && it.referenceKey == legacy }
        }
        val (weekStart, weekEnd) = weekRange(LocalDate.ofEpochDay(missedEpochDay))
        val prefix = "good-missed-reversal:$habitId:"
        return transactions.any {
            it.habitId == habitId && it.referenceKey.startsWith(prefix) &&
                it.epochDay in weekStart.toEpochDay()..weekEnd.toEpochDay()
        }
    }

    fun scoringSummary(habit: HabitEntity): String = if (habit.isGood()) {
        "+${formatPoints(habit.rewardPoints.coerceAtLeast(0))} on completion · −${formatPoints(habit.missedPenalty.coerceAtLeast(0))} when missed"
    } else {
        val freq = when (habit.penaltyFreq()) {
            PenaltyFrequency.PER_OCCURRENCE -> "per occurrence"
            PenaltyFrequency.PER_DAY -> "once per day it occurs"
            PenaltyFrequency.CUSTOM -> "every ${habit.customPenaltyEvery.coerceAtLeast(1)}th occurrence"
        }
        "Avoid +${formatPoints(habit.avoidanceReward.coerceAtLeast(0))} · Occur −${formatPoints(habit.occurrencePenalty.coerceAtLeast(0))} ($freq)"
    }
}
