package com.system.habits

import com.system.habits.data.BalanceTransactionEntity
import com.system.habits.data.FinanceLogic
import com.system.habits.data.FinanceTransactionEntity
import com.system.habits.data.FinanceTransactionType
import com.system.habits.data.TransactionType
import com.system.habits.widgets.WidgetData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WidgetDataTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 23)
    private val ed: Long = today.toEpochDay()

    private fun bal(points: Long, day: Long = ed, ref: String = "r$points$day") = BalanceTransactionEntity(
        referenceKey = ref, type = TransactionType.GOOD_COMPLETION_REWARD.name,
        habitId = 1, habitName = "Read", points = points, epochDay = day,
        occurredAt = 1L, description = "x"
    )

    private fun fin(
        id: String, type: FinanceTransactionType, amount: Long, accountId: String,
        counterparty: String? = null, day: Long = ed, desc: String = "SECRET-NOTE-SHOULD-NOT-LEAK"
    ) = FinanceTransactionEntity(id, type.name, amount, accountId, counterparty, "Other", day, desc, 10L, 10L)

    @Test fun sizeBuckets() {
        assertEquals("small", WidgetData.sizeBucket(100, 80))
        assertEquals("small", WidgetData.sizeBucket(179, 109))
        assertEquals("medium", WidgetData.sizeBucket(180, 80))
        assertEquals("medium", WidgetData.sizeBucket(100, 110))
        assertEquals("large", WidgetData.sizeBucket(300, 80))
        assertEquals("large", WidgetData.sizeBucket(100, 200))
        assertEquals("large", WidgetData.sizeBucket(400, 250))
    }

    @Test fun progressPercentBoundaries() {
        assertEquals(0, WidgetData.progressPercent(0, 0))
        assertEquals(0, WidgetData.progressPercent(5, 0))
        assertEquals(0, WidgetData.progressPercent(0, 4))
        assertEquals(50, WidgetData.progressPercent(2, 4))
        assertEquals(100, WidgetData.progressPercent(4, 4))
        assertEquals(100, WidgetData.progressPercent(9, 4))
        assertEquals(33, WidgetData.progressPercent(1, 3))
    }

    @Test fun earnedAndLostOnExactDayOnly() {
        val txs = listOf(bal(50), bal(30, ref = "b"), bal(-20, ref = "c"), bal(-10, day = ed - 1, ref = "d"), bal(999, day = ed - 1, ref = "e"))
        assertEquals(80L, WidgetData.earnedOn(txs, ed))
        assertEquals(20L, WidgetData.lostOn(txs, ed))
        assertEquals(999L, WidgetData.earnedOn(txs, ed - 1))
        assertEquals(10L, WidgetData.lostOn(txs, ed - 1))
        assertEquals(0L, WidgetData.earnedOn(txs, ed + 1))
    }

    @Test fun maskedAndSigned() {
        assertEquals("₹1,000.00", WidgetData.masked(100_000L, false))
        assertEquals("••", WidgetData.masked(100_000L, true))
        assertEquals("+₹1,000.00", WidgetData.maskedSigned(100_000L, false))
        assertEquals("••", WidgetData.maskedSigned(100_000L, true))
        assertEquals("-₹500.00", WidgetData.maskedSigned(-50_000L, false))
    }

    @Test fun financeRecentLinesTypeAmountDateOnlyNoNotes() {
        val txs = listOf(
            fin("i1", FinanceTransactionType.INCOME, 25_000L, FinanceLogic.BANK1_ID),
            fin("e1", FinanceTransactionType.EXPENSE, 10_000L, FinanceLogic.BANK1_ID, day = ed - 1),
            fin("t1", FinanceTransactionType.TRANSFER, 5_000L, FinanceLogic.BANK1_ID, counterparty = FinanceLogic.FAMPAY_ID, day = ed - 2),
            fin("t2", FinanceTransactionType.TRANSFER, 7_000L, FinanceLogic.CASH_ID, counterparty = FinanceLogic.BANK1_ID, day = ed - 3),
            fin("x", FinanceTransactionType.INCOME, 99_000L, FinanceLogic.CASH_ID, day = ed)
        )
        val lines = WidgetData.financeRecentLines(FinanceLogic.BANK1_ID, txs, hideBalances = false, limit = 10)
        assertEquals(4, lines.size)
        assertTrue(lines[0].startsWith("Income +₹250.00"))
        assertTrue(lines[0].contains("23 Dec"))
        assertTrue(lines[1].startsWith("Expense -₹100.00"))
        assertTrue(lines[2].startsWith("Transfer out -₹50.00"))
        assertTrue(lines[3].startsWith("Transfer in +₹70.00"))
        lines.forEach { assertFalse(it.contains("SECRET-NOTE")) }
        // hide balances masks amounts but keeps type/date shape
        val hidden = WidgetData.financeRecentLines(FinanceLogic.BANK1_ID, txs, hideBalances = true, limit = 10)
        assertTrue(hidden.all { it.contains("••") })
        hidden.forEach { assertFalse(it.contains("SECRET-NOTE")) }
        // limit respected
        assertEquals(2, WidgetData.financeRecentLines(FinanceLogic.BANK1_ID, txs, false, limit = 2).size)
    }

    @Test fun accountKeyAndSlotText() {
        assertEquals("account_42", WidgetData.accountKey(42))
        assertEquals("account_0", WidgetData.accountKey(0))
        assertEquals("✓ Gym", WidgetData.todaySlotText("Gym", true))
        assertEquals("○ Gym", WidgetData.todaySlotText("Gym", false))
    }
}
