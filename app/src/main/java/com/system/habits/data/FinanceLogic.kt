package com.system.habits.data

import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale

/**
 * Pure deterministic Finance Tracker calculations.
 * Money is integer paise. Balance = Opening + Income + Transfers In - Expenses - Transfers Out.
 * Internal transfers are never income or expenses.
 */
object FinanceLogic {
    const val BANK1_ID = "bank1"
    const val BANK2_ID = "bank2"
    const val FAMPAY_ID = "fampay"
    const val CASH_ID = "cash"
    val ACCOUNT_IDS: List<String> = listOf(BANK1_ID, BANK2_ID, FAMPAY_ID, CASH_ID)
    val INCOME_CATEGORIES: List<String> = listOf("Salary", "Business", "Freelance", "Interest", "Gift", "Refund", "Other")
    val EXPENSE_CATEGORIES: List<String> = listOf("Food", "Transport", "Shopping", "Bills", "Rent", "Entertainment", "Health", "Education", "Travel", "Personal", "Other")
    const val TRANSFER_CATEGORY = "Transfer"
    private val AMOUNT_REGEX = Regex("""^\d+(\.\d{1,2})?$""")
    private val MAX_PAISE = BigDecimal("99999999999")

    data class AccountStats(
        val account: FinanceAccountEntity,
        val currentPaise: Long,
        val incomePaise: Long,
        val expensePaise: Long,
        val transferInPaise: Long,
        val transferOutPaise: Long,
        val netChangePaise: Long,
        val transactionCount: Int
    )

    data class RangeSummary(val incomePaise: Long, val expensePaise: Long, val netPaise: Long) {
        val savingsPaise: Long get() = netPaise
    }

    data class CombinedStats(
        val openingPaise: Long,
        val currentPaise: Long,
        val incomePaise: Long,
        val expensePaise: Long,
        val transferInPaise: Long,
        val transferOutPaise: Long,
        val netChangePaise: Long,
        val transactionCount: Int
    )

    fun defaultAccounts(openingPaiseById: Map<String, Long>, nowMillis: Long = System.currentTimeMillis()): List<FinanceAccountEntity> = listOf(
        FinanceAccountEntity(BANK1_ID, "Bank Account 1", FinanceAccountType.BANK.name, openingPaiseById[BANK1_ID] ?: 0L, 0, nowMillis),
        FinanceAccountEntity(BANK2_ID, "Bank Account 2", FinanceAccountType.BANK.name, openingPaiseById[BANK2_ID] ?: 0L, 1, nowMillis),
        FinanceAccountEntity(FAMPAY_ID, "FamPay", FinanceAccountType.FAMPAY.name, openingPaiseById[FAMPAY_ID] ?: 0L, 2, nowMillis),
        FinanceAccountEntity(CASH_ID, "Cash", FinanceAccountType.CASH.name, openingPaiseById[CASH_ID] ?: 0L, 3, nowMillis)
    )

    /** Parse a rupee text amount to paise. Rejects empty, malformed, exponent,
     * non-finite text, letters, >2 decimals and absurd magnitudes. */
    fun parsePaise(text: String, allowZero: Boolean): Long? {
        val cleaned = text.trim().removePrefix("₹").trim().replace(",", "").replace(" ", "")
        if (cleaned.isEmpty() || !AMOUNT_REGEX.matches(cleaned)) return null
        val paise: Long = try {
            val bd = BigDecimal(cleaned)
            if (bd.scale() > 2) return null
            val scaled = bd.movePointRight(2)
            if (scaled > MAX_PAISE) return null
            scaled.longValueExact()
        } catch (e: Exception) { return null }
        if (!allowZero && paise <= 0L) return null
        if (allowZero && paise < 0L) return null
        return paise
    }

    fun parseAmountPaise(text: String): Long? = parsePaise(text, allowZero = false)
    fun parseOpeningPaise(text: String): Long? = parsePaise(text, allowZero = true)

    fun paiseToInputText(paise: Long): String {
        val sign = if (paise < 0) "-" else ""
        val abs = kotlin.math.abs(paise)
        val rupees = abs / 100
        val rem = (abs % 100).toInt()
        return if (rem == 0) "$sign$rupees" else "$sign$rupees." + rem.toString().padStart(2, '0')
    }

    private fun txType(tx: FinanceTransactionEntity): FinanceTransactionType? =
        runCatching { FinanceTransactionType.valueOf(tx.type) }.getOrNull()

    fun balanceFor(accountId: String, accounts: List<FinanceAccountEntity>, transactions: List<FinanceTransactionEntity>, throughEpochDay: Long? = null): Long {
        val opening = accounts.firstOrNull { it.id == accountId }?.openingPaise ?: 0L
        var total = opening
        for (tx in transactions) {
            if (throughEpochDay != null && tx.epochDay > throughEpochDay) continue
            if (tx.amountPaise <= 0) continue
            when (txType(tx)) {
                FinanceTransactionType.INCOME -> if (tx.accountId == accountId) total += tx.amountPaise
                FinanceTransactionType.EXPENSE -> if (tx.accountId == accountId) total -= tx.amountPaise
                FinanceTransactionType.TRANSFER -> {
                    if (tx.counterpartyAccountId == accountId) total += tx.amountPaise
                    if (tx.accountId == accountId) total -= tx.amountPaise
                }
                null -> Unit
            }
        }
        return total
    }

    fun totalBalance(accounts: List<FinanceAccountEntity>, transactions: List<FinanceTransactionEntity>): Long =
        accounts.sumOf { balanceFor(it.id, accounts, transactions) }

    fun accountStats(account: FinanceAccountEntity, transactions: List<FinanceTransactionEntity>): AccountStats {
        var income = 0L; var expense = 0L; var transfersIn = 0L; var transfersOut = 0L; var count = 0
        for (tx in transactions) {
            if (tx.amountPaise <= 0) continue
            when (txType(tx)) {
                FinanceTransactionType.INCOME -> if (tx.accountId == account.id) { income += tx.amountPaise; count++ }
                FinanceTransactionType.EXPENSE -> if (tx.accountId == account.id) { expense += tx.amountPaise; count++ }
                FinanceTransactionType.TRANSFER -> {
                    if (tx.counterpartyAccountId == account.id) { transfersIn += tx.amountPaise; count++ }
                    if (tx.accountId == account.id) { transfersOut += tx.amountPaise; count++ }
                }
                null -> Unit
            }
        }
        val current = account.openingPaise + income + transfersIn - expense - transfersOut
        return AccountStats(account, current, income, expense, transfersIn, transfersOut, current - account.openingPaise, count)
    }

    fun allAccountStats(accounts: List<FinanceAccountEntity>, transactions: List<FinanceTransactionEntity>): List<AccountStats> =
        accounts.sortedBy { it.sortOrder }.map { accountStats(it, transactions) }

    fun combinedStats(accounts: List<FinanceAccountEntity>, transactions: List<FinanceTransactionEntity>): CombinedStats {
        val stats = allAccountStats(accounts, transactions)
        return CombinedStats(
            openingPaise = stats.sumOf { it.account.openingPaise },
            currentPaise = stats.sumOf { it.currentPaise },
            incomePaise = stats.sumOf { it.incomePaise },
            expensePaise = stats.sumOf { it.expensePaise },
            transferInPaise = stats.sumOf { it.transferInPaise },
            transferOutPaise = stats.sumOf { it.transferOutPaise },
            netChangePaise = stats.sumOf { it.netChangePaise },
            transactionCount = transactions.count { it.amountPaise > 0 && txType(it) != null }
        )
    }

    fun rangeSummary(transactions: List<FinanceTransactionEntity>, fromEpochDay: Long, toEpochDay: Long, accountId: String? = null): RangeSummary {
        var income = 0L; var expense = 0L
        for (tx in transactions) {
            if (tx.epochDay < fromEpochDay || tx.epochDay > toEpochDay || tx.amountPaise <= 0) continue
            if (accountId != null && tx.accountId != accountId) continue
            when (txType(tx)) {
                FinanceTransactionType.INCOME -> income += tx.amountPaise
                FinanceTransactionType.EXPENSE -> expense += tx.amountPaise
                else -> Unit
            }
        }
        return RangeSummary(income, expense, income - expense)
    }

    fun todaySummary(transactions: List<FinanceTransactionEntity>, today: LocalDate = LocalDate.now()): RangeSummary =
        rangeSummary(transactions, today.toEpochDay(), today.toEpochDay())

    fun monthSummary(transactions: List<FinanceTransactionEntity>, yearMonth: java.time.YearMonth = java.time.YearMonth.now()): RangeSummary =
        rangeSummary(transactions, yearMonth.atDay(1).toEpochDay(), yearMonth.atEndOfMonth().toEpochDay())

    fun categoryTotals(transactions: List<FinanceTransactionEntity>, type: FinanceTransactionType, fromEpochDay: Long? = null, toEpochDay: Long? = null, accountId: String? = null): List<Pair<String, Long>> {
        val totals = mutableMapOf<String, Long>()
        for (tx in transactions) {
            if (txType(tx) != type || tx.amountPaise <= 0) continue
            if (fromEpochDay != null && tx.epochDay < fromEpochDay) continue
            if (toEpochDay != null && tx.epochDay > toEpochDay) continue
            if (accountId != null && tx.accountId != accountId) continue
            totals[tx.category] = (totals[tx.category] ?: 0L) + tx.amountPaise
        }
        return totals.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }

    fun accountExpenseTotals(accounts: List<FinanceAccountEntity>, transactions: List<FinanceTransactionEntity>, fromEpochDay: Long? = null, toEpochDay: Long? = null): List<Pair<FinanceAccountEntity, Long>> =
        accounts.sortedBy { it.sortOrder }.map { account ->
            account to transactions.filter { txType(it) == FinanceTransactionType.EXPENSE && it.accountId == account.id && it.amountPaise > 0 && (fromEpochDay == null || it.epochDay >= fromEpochDay) && (toEpochDay == null || it.epochDay <= toEpochDay) }.sumOf { it.amountPaise }
        }

    fun balanceHistory(accountId: String, accounts: List<FinanceAccountEntity>, transactions: List<FinanceTransactionEntity>, days: List<LocalDate>): List<Pair<LocalDate, Long>> =
        days.map { it to balanceFor(accountId, accounts, transactions, it.toEpochDay()) }

    fun recentForAccount(accountId: String, transactions: List<FinanceTransactionEntity>, limit: Int = 5): List<FinanceTransactionEntity> =
        transactions.filter { it.accountId == accountId || it.counterpartyAccountId == accountId }
            .sortedWith(compareByDescending<FinanceTransactionEntity> { it.epochDay }.thenByDescending { it.createdAt })
            .take(limit.coerceAtLeast(0))

    fun filterTransactions(
        transactions: List<FinanceTransactionEntity>,
        accounts: List<FinanceAccountEntity>,
        query: String = "",
        accountId: String? = null,
        type: FinanceTransactionType? = null,
        category: String? = null,
        fromEpochDay: Long? = null,
        toEpochDay: Long? = null
    ): List<FinanceTransactionEntity> {
        val nameById = accounts.associate { it.id to it.name }
        val q = query.trim().lowercase(Locale.ROOT)
        return transactions.filter { tx ->
            if (accountId != null && tx.accountId != accountId && tx.counterpartyAccountId != accountId) return@filter false
            if (type != null && txType(tx) != type) return@filter false
            if (!category.isNullOrBlank() && tx.category != category) return@filter false
            if (fromEpochDay != null && tx.epochDay < fromEpochDay) return@filter false
            if (toEpochDay != null && tx.epochDay > toEpochDay) return@filter false
            if (q.isNotEmpty()) {
                val hay = listOf(tx.description, tx.category, tx.type, nameById[tx.accountId].orEmpty(), nameById[tx.counterpartyAccountId].orEmpty()).joinToString(" ").lowercase(Locale.ROOT)
                if (!hay.contains(q)) return@filter false
            }
            true
        }.sortedWith(compareByDescending<FinanceTransactionEntity> { it.epochDay }.thenByDescending { it.createdAt }.thenByDescending { it.id })
    }

    fun validTransfer(fromId: String, toId: String, amountPaise: Long, accounts: List<FinanceAccountEntity>, transactionsWithoutEdited: List<FinanceTransactionEntity>): Boolean {
        if (fromId == toId || amountPaise <= 0L) return false
        if (accounts.none { it.id == fromId } || accounts.none { it.id == toId }) return false
        val sourceBalance = balanceFor(fromId, accounts, transactionsWithoutEdited)
        return amountPaise <= sourceBalance
    }

    fun sanitizedCategory(type: FinanceTransactionType, category: String): String = when (type) {
        FinanceTransactionType.INCOME -> if (category in INCOME_CATEGORIES) category else "Other"
        FinanceTransactionType.EXPENSE -> if (category in EXPENSE_CATEGORIES) category else "Other"
        FinanceTransactionType.TRANSFER -> TRANSFER_CATEGORY
    }

    /** Indian digit grouping with ₹ and two decimals, e.g. ₹1,23,456.78 and -₹1,000.00. */
    fun formatINR(paise: Long): String = formatINR(paise, masked = false)
    fun formatINR(paise: Long, masked: Boolean): String {
        if (masked) return "••"
        val negative = paise < 0
        val abs = kotlin.math.abs(paise)
        val rupees = abs / 100
        val rem = (abs % 100).toInt()
        val grouped = indianGroup(rupees.toString())
        return (if (negative) "-" else "") + "₹" + grouped + "." + rem.toString().padStart(2, '0')
    }

    fun formatSignedINR(paise: Long, masked: Boolean = false): String {
        if (masked) return "••"
        return if (paise > 0) "+" + formatINR(paise) else formatINR(paise)
    }

    private fun indianGroup(digitsRaw: String): String {
        val digits = digitsRaw.filter { it.isDigit() }.ifEmpty { "0" }
        if (digits.length <= 3) return digits
        val last3 = digits.takeLast(3)
        var rest = digits.dropLast(3)
        val parts = mutableListOf<String>()
        while (rest.length > 2) {
            parts.add(0, rest.takeLast(2))
            rest = rest.dropLast(2)
        }
        if (rest.isNotEmpty()) parts.add(0, rest)
        return (parts + last3).joinToString(",")
    }
}
