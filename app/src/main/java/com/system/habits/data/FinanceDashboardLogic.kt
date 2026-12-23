package com.system.habits.data

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToLong

/**
 * Pure deterministic helpers behind the premium Finance dashboard.
 * Every number derives from recorded transactions only; nothing is invented.
 * Where a figure is an estimate (remaining spend, runway) the caller must label it as such.
 */
object FinanceDashboardLogic {

    enum class OverviewPeriod(val label: String) {
        THIS_MONTH("This month"),
        LAST_MONTH("Last month"),
        LAST_3_MONTHS("Last 3 months"),
        ALL_TIME("All time")
    }

    data class PeriodRange(
        val fromEpochDay: Long?,
        val toEpochDay: Long?,
        val label: String,
        /** Inclusive days to plot; ends at today for periods reaching the present. */
        val plotFrom: LocalDate,
        val plotTo: LocalDate
    )

    fun periodRange(period: OverviewPeriod, today: LocalDate = LocalDate.now()): PeriodRange {
        val thisMonth = YearMonth.from(today)
        return when (period) {
            OverviewPeriod.THIS_MONTH -> PeriodRange(
                thisMonth.atDay(1).toEpochDay(), thisMonth.atEndOfMonth().toEpochDay(),
                "This month", thisMonth.atDay(1), today
            )
            OverviewPeriod.LAST_MONTH -> {
                val last = thisMonth.minusMonths(1)
                PeriodRange(last.atDay(1).toEpochDay(), last.atEndOfMonth().toEpochDay(), "Last month", last.atDay(1), last.atEndOfMonth())
            }
            OverviewPeriod.LAST_3_MONTHS -> {
                val start = thisMonth.minusMonths(2).atDay(1)
                PeriodRange(start.toEpochDay(), thisMonth.atEndOfMonth().toEpochDay(), "Last 3 months", start, today)
            }
            OverviewPeriod.ALL_TIME -> {
                val start = thisMonth.minusMonths(11).atDay(1)
                PeriodRange(null, null, "All time", start, today)
            }
        }
    }

    /** Expected remaining spending for the current month, estimated from the recorded
     * spending so far (calendar-day average). Null when nothing was recorded yet this month.
     * This is an estimate, never a forecast. */
    fun expectedRemainingSpendPaise(expensePaiseThisMonth: Long, daysElapsed: Int, daysInMonth: Int): Long? {
        if (expensePaiseThisMonth <= 0L || daysElapsed <= 0 || daysInMonth <= 0) return null
        val remaining = daysInMonth - daysElapsed
        if (remaining <= 0) return 0L
        return ((expensePaiseThisMonth.toDouble() / daysElapsed) * remaining).roundToLong()
    }

    /** Average daily expense across a window. Null when the window has no days. */
    fun avgDailyExpensePaise(expensePaise: Long, days: Int): Long? {
        if (days <= 0) return null
        return (expensePaise.toDouble() / days).roundToLong()
    }

    /** Cash runway in days from an average daily spend. Null when there is no spending
     * history to average. An estimate only, never a guarantee. */
    fun runwayDays(cashBalancePaise: Long, avgDailyExpensePaise: Long): Double? {
        if (avgDailyExpensePaise <= 0L || cashBalancePaise <= 0L) return null
        return cashBalancePaise.toDouble() / avgDailyExpensePaise.toDouble()
    }

    /** Percentage change vs the previous period, null when the previous period recorded nothing. */
    fun percentChange(current: Long, previous: Long): Int? {
        if (previous <= 0L) return null
        return ((current - previous) * 100.0 / previous).roundToLong().toInt()
    }

    /** Income/expense summary per month for the last [count] months ending with [last]. */
    fun monthBars(
        transactions: List<FinanceTransactionEntity>,
        last: YearMonth,
        count: Int
    ): List<Pair<YearMonth, FinanceLogic.RangeSummary>> {
        if (count <= 0) return emptyList()
        return (count - 1 downTo 0).map { back ->
            val month = last.minusMonths(back.toLong())
            month to FinanceLogic.monthSummary(transactions, month)
        }
    }

    /** Combined total balance at the end of each day, computed in one pass.
     * Transfers cancel out of the combined total, as everywhere else. */
    fun totalBalanceSeries(
        accounts: List<FinanceAccountEntity>,
        transactions: List<FinanceTransactionEntity>,
        days: List<LocalDate>
    ): List<Pair<LocalDate, Long>> {
        if (days.isEmpty()) return emptyList()
        val first = days.first().toEpochDay()
        var running = FinanceLogic.totalBalance(accounts, transactions.filter { it.epochDay < first })
        val deltaByDay = HashMap<Long, Long>()
        for (tx in transactions) {
            if (tx.amountPaise <= 0) continue
            when (runCatching { FinanceTransactionType.valueOf(tx.type) }.getOrNull()) {
                FinanceTransactionType.INCOME -> deltaByDay[tx.epochDay] = (deltaByDay[tx.epochDay] ?: 0L) + tx.amountPaise
                FinanceTransactionType.EXPENSE -> deltaByDay[tx.epochDay] = (deltaByDay[tx.epochDay] ?: 0L) - tx.amountPaise
                else -> Unit
            }
        }
        return days.map { day ->
            running += deltaByDay[day.toEpochDay()] ?: 0L
            day to running
        }
    }

    /** Days from [from] to [to] inclusive, downsampled to at most [maxPoints] points. */
    fun sampledDays(from: LocalDate, to: LocalDate, maxPoints: Int = 60): List<LocalDate> {
        if (from > to) return emptyList()
        val total = (to.toEpochDay() - from.toEpochDay()).toInt() + 1
        if (total <= maxPoints) return (0 until total).map { from.plusDays(it.toLong()) }
        val effective = maxPoints.coerceAtLeast(2)
        val step = ((total - 1) + (effective - 2)) / (effective - 1)
        val out = (0 until total step step).map { from.plusDays(it.toLong()) }.toMutableList()
        if (out.last() != to) out.add(to)
        return out
    }

    /** Expenses grouped by category for the period, largest first. */
    fun expenseCategories(
        transactions: List<FinanceTransactionEntity>,
        fromEpochDay: Long?,
        toEpochDay: Long?
    ): List<Pair<String, Long>> = FinanceLogic.categoryTotals(
        transactions, FinanceTransactionType.EXPENSE, fromEpochDay, toEpochDay
    )
}
