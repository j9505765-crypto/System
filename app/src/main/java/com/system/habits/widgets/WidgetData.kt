package com.system.habits.widgets

import com.system.habits.data.BalanceTransactionEntity
import com.system.habits.data.FinanceAccountEntity
import com.system.habits.data.FinanceLogic
import com.system.habits.data.FinanceTransactionEntity
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Pure, deterministic widget-content mapping. Providers read a snapshot of
 * these values from the same Room database the app screens use; nothing here
 * invents data or keeps a parallel store. */
object WidgetData {
    private val dayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

    fun sizeBucket(minWidthDp: Int, minHeightDp: Int): String = when {
        minWidthDp >= 300 || minHeightDp >= 200 -> "large"
        minWidthDp >= 180 || minHeightDp >= 110 -> "medium"
        else -> "small"
    }

    fun progressPercent(done: Int, due: Int): Int =
        if (due <= 0) 0 else ((done * 100.0) / due).toInt().coerceIn(0, 100)

    fun earnedOn(transactions: List<BalanceTransactionEntity>, epochDay: Long): Long =
        transactions.filter { it.epochDay == epochDay && it.points > 0 }.sumOf { it.points }

    fun lostOn(transactions: List<BalanceTransactionEntity>, epochDay: Long): Long =
        transactions.filter { it.epochDay == epochDay && it.points < 0 }.sumOf { -it.points }

    fun masked(paise: Long, hide: Boolean): String =
        if (hide) "••" else FinanceLogic.formatINR(paise)

    fun maskedSigned(paise: Long, hide: Boolean): String =
        if (hide) "••" else FinanceLogic.formatSignedINR(paise)

    /** Account-widget recent lines: type, amount and date only — never notes/descriptions. */
    fun financeRecentLines(
        accountId: String,
        transactions: List<FinanceTransactionEntity>,
        hideBalances: Boolean,
        limit: Int = 3
    ): List<String> = FinanceLogic.recentForAccount(accountId, transactions, limit).map { tx ->
        val day = runCatching { LocalDate.ofEpochDay(tx.epochDay).format(dayFmt) }.getOrDefault("")
        when (tx.type) {
            "INCOME" -> "Income ${maskedSigned(tx.amountPaise, hideBalances)} · $day"
            "EXPENSE" -> "Expense ${maskedSigned(-tx.amountPaise, hideBalances)} · $day"
            "TRANSFER" -> {
                val signed = if (tx.counterpartyAccountId == accountId) tx.amountPaise else -tx.amountPaise
                val label = if (tx.counterpartyAccountId == accountId) "Transfer in" else "Transfer out"
                "$label ${maskedSigned(signed, hideBalances)} · $day"
            }
            else -> "${tx.type} ${masked(tx.amountPaise, hideBalances)} · $day"
        }
    }

    fun accountKey(widgetId: Int): String = "account_$widgetId"

    fun todaySlotText(name: String, done: Boolean): String = if (done) "✓ $name" else "○ $name"
}
