package com.system.habits

import com.system.habits.data.FinanceAccountEntity
import com.system.habits.data.FinanceAccountType
import com.system.habits.data.FinanceLogic
import com.system.habits.data.FinanceTransactionEntity
import com.system.habits.data.FinanceTransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class FinanceLogicTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 23)
    private val todayEd: Long = today.toEpochDay()

    private fun accounts(): List<FinanceAccountEntity> = FinanceLogic.defaultAccounts(
        mapOf(
            FinanceLogic.BANK1_ID to 100_000L, // ₹1,000.00
            FinanceLogic.BANK2_ID to 50_000L,  // ₹500.00
            FinanceLogic.FAMPAY_ID to 0L,      // explicit zero
            FinanceLogic.CASH_ID to 20_000L    // ₹200.00
        ), 123L
    )

    private fun tx(
        id: String, type: FinanceTransactionType, amount: Long, accountId: String,
        counterparty: String? = null, category: String = "Other",
        epochDay: Long = todayEd, desc: String = "", createdAt: Long = 1L
    ) = FinanceTransactionEntity(id, type.name, amount, accountId, counterparty, category, epochDay, desc, createdAt, createdAt)

    @Test
    fun explicitOpeningsIncludingZeroAndTotalTopLeft() {
        val accs = accounts()
        // ₹1,000 + ₹500 + ₹0 + ₹200 = ₹1,700.00
        assertEquals(170_000L, FinanceLogic.totalBalance(accs, emptyList()))
        assertEquals(0L, FinanceLogic.balanceFor(FinanceLogic.FAMPAY_ID, accs, emptyList()))
    }

    @Test
    fun incomeOnlySelectedAccountExpenseOnlySelected() {
        val accs = accounts()
        val txs = listOf(
            tx("i1", FinanceTransactionType.INCOME, 25_000L, FinanceLogic.BANK1_ID, category = "Salary"),
            tx("e1", FinanceTransactionType.EXPENSE, 10_000L, FinanceLogic.CASH_ID, category = "Food")
        )
        assertEquals(125_000L, FinanceLogic.balanceFor(FinanceLogic.BANK1_ID, accs, txs))
        assertEquals(50_000L, FinanceLogic.balanceFor(FinanceLogic.BANK2_ID, accs, txs))
        assertEquals(10_000L, FinanceLogic.balanceFor(FinanceLogic.CASH_ID, accs, txs))
        // Top-left total after income+expense: 170k +25k -10k = 185k; equals sum of four
        val total = FinanceLogic.totalBalance(accs, txs)
        assertEquals(185_000L, total)
        assertEquals(
            accs.sumOf { FinanceLogic.balanceFor(it.id, accs, txs) },
            total
        )
    }

    @Test
    fun transferBothSidesCombinedUnchangedAndExcludedFromIncomeExpense() {
        val accs = accounts()
        val txs = listOf(
            tx("t1", FinanceTransactionType.TRANSFER, 30_000L, FinanceLogic.BANK1_ID, counterparty = FinanceLogic.FAMPAY_ID, category = "Transfer")
        )
        assertEquals(70_000L, FinanceLogic.balanceFor(FinanceLogic.BANK1_ID, accs, txs))
        assertEquals(30_000L, FinanceLogic.balanceFor(FinanceLogic.FAMPAY_ID, accs, txs))
        assertEquals(170_000L, FinanceLogic.totalBalance(accs, txs)) // unchanged
        val combined = FinanceLogic.combinedStats(accs, txs)
        assertEquals(0L, combined.incomePaise)
        assertEquals(0L, combined.expensePaise)
        assertEquals(30_000L, combined.transferInPaise)
        assertEquals(30_000L, combined.transferOutPaise)
        assertEquals(170_000L, combined.currentPaise)
        val todaySum = FinanceLogic.todaySummary(txs, today)
        assertEquals(0L, todaySum.incomePaise)
        assertEquals(0L, todaySum.expensePaise)
    }

    @Test
    fun transferValidationSameAccountAndInsufficient() {
        val accs = accounts()
        assertFalse(FinanceLogic.validTransfer(FinanceLogic.BANK1_ID, FinanceLogic.BANK1_ID, 1_000L, accs, emptyList()))
        assertFalse(FinanceLogic.validTransfer(FinanceLogic.BANK1_ID, FinanceLogic.FAMPAY_ID, 100_001L, accs, emptyList()))
        assertTrue(FinanceLogic.validTransfer(FinanceLogic.BANK1_ID, FinanceLogic.FAMPAY_ID, 100_000L, accs, emptyList()))
        assertFalse(FinanceLogic.validTransfer(FinanceLogic.BANK1_ID, FinanceLogic.FAMPAY_ID, 0L, accs, emptyList()))
        assertFalse(FinanceLogic.validTransfer(FinanceLogic.BANK1_ID, FinanceLogic.FAMPAY_ID, -5L, accs, emptyList()))
        assertFalse(FinanceLogic.validTransfer("missing", FinanceLogic.FAMPAY_ID, 1_000L, accs, emptyList()))
    }

    @Test
    fun accountStatsAndCombinedExcludeTransfersFromIncomeExpense() {
        val accs = accounts()
        val txs = listOf(
            tx("i1", FinanceTransactionType.INCOME, 25_000L, FinanceLogic.BANK1_ID, category = "Salary"),
            tx("e1", FinanceTransactionType.EXPENSE, 5_000L, FinanceLogic.BANK1_ID, category = "Food"),
            tx("t1", FinanceTransactionType.TRANSFER, 30_000L, FinanceLogic.BANK1_ID, counterparty = FinanceLogic.FAMPAY_ID)
        )
        val bank1 = accs.first { it.id == FinanceLogic.BANK1_ID }
        val s = FinanceLogic.accountStats(bank1, txs)
        assertEquals(100_000L, s.account.openingPaise)
        assertEquals(25_000L, s.incomePaise)
        assertEquals(5_000L, s.expensePaise)
        assertEquals(0L, s.transferInPaise)
        assertEquals(30_000L, s.transferOutPaise)
        assertEquals(90_000L, s.currentPaise) // 100k+25k-5k-30k
        assertEquals(-10_000L, s.netChangePaise)
        assertEquals(3, s.transactionCount)
        val combined = FinanceLogic.combinedStats(accs, txs)
        assertEquals(170_000L, combined.openingPaise)
        assertEquals(25_000L, combined.incomePaise)
        assertEquals(5_000L, combined.expensePaise)
        assertEquals(190_000L, combined.currentPaise)
    }

    @Test
    fun rangeSummariesCategoriesAndAccountExpenses() {
        val accs = accounts()
        val yesterday = todayEd - 1
        val txs = listOf(
            tx("a", FinanceTransactionType.INCOME, 10_000L, FinanceLogic.BANK1_ID, category = "Salary", epochDay = todayEd),
            tx("b", FinanceTransactionType.EXPENSE, 3_000L, FinanceLogic.BANK1_ID, category = "Food", epochDay = todayEd),
            tx("c", FinanceTransactionType.EXPENSE, 2_000L, FinanceLogic.CASH_ID, category = "Food", epochDay = yesterday),
            tx("d", FinanceTransactionType.INCOME, 7_000L, FinanceLogic.FAMPAY_ID, category = "Interest", epochDay = yesterday)
        )
        val t = FinanceLogic.todaySummary(txs, today)
        assertEquals(10_000L, t.incomePaise); assertEquals(3_000L, t.expensePaise); assertEquals(7_000L, t.netPaise)
        val ym = YearMonth.from(today)
        val m = FinanceLogic.monthSummary(txs, ym)
        assertEquals(17_000L, m.incomePaise); assertEquals(5_000L, m.expensePaise); assertEquals(12_000L, m.netPaise)
        val food = FinanceLogic.categoryTotals(txs, FinanceTransactionType.EXPENSE)
        assertEquals(listOf("Food" to 5_000L), food)
        val perAccount = FinanceLogic.accountExpenseTotals(accs, txs).associate { it.first.id to it.second }
        assertEquals(3_000L, perAccount[FinanceLogic.BANK1_ID])
        assertEquals(2_000L, perAccount[FinanceLogic.CASH_ID])
        assertEquals(0L, perAccount[FinanceLogic.FAMPAY_ID])
        // account-scoped range excludes counterparty tricks for income/expense
        val bank1Today = FinanceLogic.rangeSummary(txs, todayEd, todayEd, FinanceLogic.BANK1_ID)
        assertEquals(10_000L, bank1Today.incomePaise)
    }

    @Test
    fun filtersSearchDateTypeCategoryAndCounterparty() {
        val accs = accounts()
        val txs = listOf(
            tx("a", FinanceTransactionType.INCOME, 10_000L, FinanceLogic.BANK1_ID, category = "Salary", desc = "December pay"),
            tx("b", FinanceTransactionType.EXPENSE, 3_000L, FinanceLogic.CASH_ID, category = "Food", desc = "Lunch", epochDay = todayEd - 2),
            tx("t", FinanceTransactionType.TRANSFER, 4_000L, FinanceLogic.BANK1_ID, counterparty = FinanceLogic.FAMPAY_ID, desc = "move to wallet")
        )
        assertEquals(1, FinanceLogic.filterTransactions(txs, accs, query = "december").size)
        assertEquals(1, FinanceLogic.filterTransactions(txs, accs, query = "lunch").size)
        assertEquals(1, FinanceLogic.filterTransactions(txs, accs, accountId = FinanceLogic.FAMPAY_ID).size)
    }

    @Test
    fun filterCounterpartyAccountMatchesTransfer() {
        val accs = accounts()
        val txs = listOf(
            tx("a", FinanceTransactionType.INCOME, 10_000L, FinanceLogic.BANK1_ID, category = "Salary"),
            tx("t", FinanceTransactionType.TRANSFER, 4_000L, FinanceLogic.BANK1_ID, counterparty = FinanceLogic.FAMPAY_ID, desc = "move")
        )
        assertEquals(1, FinanceLogic.filterTransactions(txs, accs, accountId = FinanceLogic.FAMPAY_ID).size)
        assertEquals(1, FinanceLogic.filterTransactions(txs, accs, type = FinanceTransactionType.TRANSFER).size)
        assertEquals(0, FinanceLogic.filterTransactions(txs, accs, category = "Food").size)
        assertEquals(2, FinanceLogic.filterTransactions(txs, accs, fromEpochDay = todayEd, toEpochDay = todayEd).size)
    }

    @Test
    fun balanceHistoryThroughDay() {
        val accs = accounts()
        val txs = listOf(
            tx("a", FinanceTransactionType.INCOME, 10_000L, FinanceLogic.BANK1_ID, epochDay = todayEd - 1),
            tx("b", FinanceTransactionType.EXPENSE, 4_000L, FinanceLogic.BANK1_ID, epochDay = todayEd)
        )
        val hist = FinanceLogic.balanceHistory(FinanceLogic.BANK1_ID, accs, txs, listOf(today.minusDays(1), today))
        assertEquals(110_000L, hist[0].second)
        assertEquals(106_000L, hist[1].second)
    }

    @Test
    fun amountParsingRejectsMalformedNonFiniteAndTooManyDecimals() {
        assertEquals(100_050L, FinanceLogic.parseAmountPaise("1000.50"))
        assertEquals(100_050L, FinanceLogic.parseAmountPaise("₹1,000.50"))
        assertEquals(1L, FinanceLogic.parseAmountPaise("0.01"))
        assertEquals(0L, FinanceLogic.parseOpeningPaise("0"))
        assertEquals(0L, FinanceLogic.parseOpeningPaise("0.00"))
        assertNull(FinanceLogic.parseAmountPaise(""))
        assertNull(FinanceLogic.parseAmountPaise("0"))
        assertNull(FinanceLogic.parseAmountPaise("-5"))
        assertNull(FinanceLogic.parseAmountPaise("abc"))
        assertNull(FinanceLogic.parseAmountPaise("1e999"))
        assertNull(FinanceLogic.parseAmountPaise("NaN"))
        assertNull(FinanceLogic.parseAmountPaise("Infinity"))
        assertNull(FinanceLogic.parseAmountPaise("1.234"))
        assertNull(FinanceLogic.parseAmountPaise("99999999999"))
        assertNull(FinanceLogic.parseOpeningPaise(""))
        assertEquals("1000.50", FinanceLogic.paiseToInputText(100_050L))
        assertEquals("0", FinanceLogic.paiseToInputText(0L))
    }

    @Test
    fun formattingIndianGroupingAndMasked() {
        assertEquals("₹1,23,456.78", FinanceLogic.formatINR(12_345_678L))
        assertEquals("₹1,000.00", FinanceLogic.formatINR(100_000L))
        assertEquals("₹0.00", FinanceLogic.formatINR(0L))
        assertEquals("-₹1,000.00", FinanceLogic.formatINR(-100_000L))
        assertEquals("••", FinanceLogic.formatINR(100_000L, masked = true))
        assertEquals("+₹1,000.00", FinanceLogic.formatSignedINR(100_000L))
        assertEquals("-₹500.00", FinanceLogic.formatSignedINR(-50_000L))
        assertEquals("••", FinanceLogic.formatSignedINR(100_000L, masked = true))
    }

    @Test
    fun sanitizedCategories() {
        assertEquals("Salary", FinanceLogic.sanitizedCategory(FinanceTransactionType.INCOME, "Salary"))
        assertEquals("Other", FinanceLogic.sanitizedCategory(FinanceTransactionType.INCOME, "Food"))
        assertEquals("Food", FinanceLogic.sanitizedCategory(FinanceTransactionType.EXPENSE, "Food"))
        assertEquals("Other", FinanceLogic.sanitizedCategory(FinanceTransactionType.EXPENSE, "Salary"))
        assertEquals("Transfer", FinanceLogic.sanitizedCategory(FinanceTransactionType.TRANSFER, "anything"))
    }

    @Test
    fun renamedAccountTypePreservedInDefaults() {
        val accs = accounts()
        assertEquals(FinanceAccountType.BANK.name, accs[0].type)
        assertEquals(FinanceAccountType.FAMPAY.name, accs[2].type)
        assertEquals(FinanceAccountType.CASH.name, accs[3].type)
    }
}
