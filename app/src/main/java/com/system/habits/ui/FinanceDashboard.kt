package com.system.habits.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.system.habits.data.AppPrefs
import com.system.habits.data.FinanceAccountEntity
import com.system.habits.data.FinanceDashboardLogic
import com.system.habits.data.FinanceLogic
import com.system.habits.data.FinanceTransactionEntity
import com.system.habits.data.FinanceTransactionType
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dashDateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val dashMonthFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)

private val donutPalette = listOf(
    Color(0xFF7C6FF0), Color(0xFF4FB6E8), Color(0xFF46C79A), Color(0xFFE8B04F),
    Color(0xFFE06B7D), Color(0xFF9AA3B2)
)

@Composable
internal fun FinanceDashboardScreen(
    vm: SystemViewModel,
    accounts: List<FinanceAccountEntity>,
    transactions: List<FinanceTransactionEntity>,
    prefs: AppPrefs,
    successMessage: String?,
    onAddIncome: () -> Unit,
    onAddExpense: () -> Unit,
    onTransfer: () -> Unit,
    onOpenAccount: (String) -> Unit,
    onEditTx: (FinanceTransactionEntity) -> Unit,
    onSeeHistory: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val masked = prefs.financeHideAmounts
    val today = LocalDate.now()
    var period by rememberSaveable { mutableStateOf(FinanceDashboardLogic.OverviewPeriod.THIS_MONTH.name) }
    val periodEnum = runCatching { FinanceDashboardLogic.OverviewPeriod.valueOf(period) }
        .getOrDefault(FinanceDashboardLogic.OverviewPeriod.THIS_MONTH)
    val range = remember(periodEnum, today) { FinanceDashboardLogic.periodRange(periodEnum, today) }
    val periodSummary = remember(transactions, range) {
        if (range.fromEpochDay == null || range.toEpochDay == null) {
            // All time: income/expense over every recorded transaction.
            val s = FinanceLogic.rangeSummary(transactions, Long.MIN_VALUE / 2, Long.MAX_VALUE / 2)
            s
        } else FinanceLogic.rangeSummary(transactions, range.fromEpochDay, range.toEpochDay)
    }
    val series = remember(accounts, transactions, range, periodEnum) {
        val from = if (periodEnum == FinanceDashboardLogic.OverviewPeriod.ALL_TIME)
            transactions.minOfOrNull { java.time.LocalDate.ofEpochDay(it.epochDay) } ?: range.plotFrom
        else range.plotFrom
        FinanceDashboardLogic.totalBalanceSeries(accounts, transactions, FinanceDashboardLogic.sampledDays(from, range.plotTo))
    }
    val thisMonth = remember(today) { YearMonth.from(today) }
    val thisMonthSummary = remember(transactions, thisMonth) { FinanceLogic.monthSummary(transactions, thisMonth) }
    val lastMonthSummary = remember(transactions, thisMonth) { FinanceLogic.monthSummary(transactions, thisMonth.minusMonths(1)) }
    val bars = remember(transactions, thisMonth) { FinanceDashboardLogic.monthBars(transactions, thisMonth, 3) }
    val expectedRemaining = remember(thisMonthSummary, today) {
        FinanceDashboardLogic.expectedRemainingSpendPaise(thisMonthSummary.expensePaise, today.dayOfMonth, today.lengthOfMonth())
    }
    val total = remember(accounts, transactions) { FinanceLogic.totalBalance(accounts, transactions) }
    val freeCash = remember(total, expectedRemaining) {
        if (expectedRemaining == null) total else (total - expectedRemaining).coerceAtLeast(0L)
    }
    val cashAccount = accounts.firstOrNull { it.id == FinanceLogic.CASH_ID }
    val cashStats = remember(cashAccount, transactions) {
        cashAccount?.let { FinanceLogic.accountStats(it, transactions) }
    }
    val last7 = remember(transactions, today) {
        FinanceLogic.rangeSummary(transactions, today.minusDays(6).toEpochDay(), today.toEpochDay())
    }
    val avgDaily7 = remember(last7) { FinanceDashboardLogic.avgDailyExpensePaise(last7.expensePaise, 7) }
    val runway = remember(cashStats, avgDaily7) {
        if (cashStats == null) null else FinanceDashboardLogic.runwayDays(cashStats.currentPaise, avgDaily7 ?: 0L)
    }
    val categoryTotals = remember(transactions, range) {
        FinanceDashboardLogic.expenseCategories(transactions, range.fromEpochDay, range.toEpochDay)
    }
    var showOverviewDetails by rememberSaveable { mutableStateOf(false) }
    var showFreeCashDetails by rememberSaveable { mutableStateOf(false) }
    var showCashDetails by rememberSaveable { mutableStateOf(false) }
    var showCategoryList by rememberSaveable { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<FinanceAccountEntity?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 88.dp)
    ) {
        if (!successMessage.isNullOrBlank()) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f), modifier = Modifier.fillMaxWidth()) {
                Text(successMessage, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        // ---- Financial overview ----
        FinCard(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Financial overview", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(range.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text("Total money", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(FinanceLogic.formatINR(total, masked), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                FinanceDashboardLogic.OverviewPeriod.values().forEach { p ->
                    FinanceChip(label = p.label, selected = periodEnum == p, onClick = { period = p.name })
                    Spacer(modifier = Modifier.width(8.dp))
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                DashStat("Income", FinanceLogic.formatINR(periodSummary.incomePaise, masked), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                DashStat("Expenses", FinanceLogic.formatINR(periodSummary.expensePaise, masked), MaterialTheme.colorScheme.error, Modifier.weight(1f))
                DashStat("Net flow", FinanceLogic.formatSignedINR(periodSummary.netPaise, masked), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(14.dp))
            BalanceGraph(series = series, masked = masked)
            if (showOverviewDetails) {
                Spacer(modifier = Modifier.height(12.dp))
                val combined = FinanceLogic.combinedStats(accounts, transactions.filter {
                    (range.fromEpochDay == null || it.epochDay >= range.fromEpochDay) && (range.toEpochDay == null || it.epochDay <= range.toEpochDay)
                })
                DashDetailRow("Opening balances", FinanceLogic.formatINR(combined.openingPaise, masked))
                DashDetailRow("Income", FinanceLogic.formatINR(combined.incomePaise, masked))
                DashDetailRow("Expenses", FinanceLogic.formatINR(combined.expensePaise, masked))
                DashDetailRow("Transfers in / out", FinanceLogic.formatINR(combined.transferInPaise, masked) + " / " + FinanceLogic.formatINR(combined.transferOutPaise, masked))
                DashDetailRow("Transactions", combined.transactionCount.toString())
                Spacer(modifier = Modifier.height(6.dp))
                Text("Transfers move money between your accounts and never count as income or expenses.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.height(6.dp))
            ExpandToggle(expanded = showOverviewDetails, onToggle = { showOverviewDetails = !showOverviewDetails })
        }
        Spacer(modifier = Modifier.height(12.dp))

        // ---- Income / Expense cards with last-month deltas and 3-month bars ----
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowCard("Income", thisMonth, thisMonthSummary.incomePaise, lastMonthSummary.incomePaise, bars.map { it.second.incomePaise }, MaterialTheme.colorScheme.primary, masked, Modifier.weight(1f))
            FlowCard("Expenses", thisMonth, thisMonthSummary.expensePaise, lastMonthSummary.expensePaise, bars.map { it.second.expensePaise }, MaterialTheme.colorScheme.error, masked, Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(12.dp))

        // ---- Free Cash ----
        FinCard(modifier = Modifier.fillMaxWidth()) {
            Text("Free Cash", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(FinanceLogic.formatINR(freeCash, masked), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    val pct = if (total > 0) (freeCash * 100 / total).toInt().coerceIn(0, 100) else 0
                    Text("$pct% of total money", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        if (expectedRemaining == null) "No spending recorded this month yet, so nothing is reserved. Free Cash equals your total money."
                        else "Estimated spend still to come this month: ${FinanceLogic.formatINR(expectedRemaining, masked)} (from your average daily spending — an estimate, not a forecast).",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Upcoming payments tracking is not set up yet, so no future payments are reserved.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.width(12.dp))
                DonutRing(
                    fraction = if (total > 0) freeCash.toFloat() / total.toFloat() else 1f,
                    diameter = 76.dp,
                    color = MaterialTheme.colorScheme.primary,
                    track = MaterialTheme.colorScheme.surfaceVariant
                )
            }
            if (showFreeCashDetails) {
                Spacer(modifier = Modifier.height(12.dp))
                DashDetailRow("Total money", FinanceLogic.formatINR(total, masked))
                if (expectedRemaining != null) DashDetailRow("Expected spend to come (estimate)", FinanceLogic.formatINR(expectedRemaining, masked))
                accounts.sortedBy { it.sortOrder }.forEach { a ->
                    DashDetailRow(a.name, FinanceLogic.formatINR(FinanceLogic.balanceFor(a.id, accounts, transactions), masked))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            ExpandToggle(expanded = showFreeCashDetails, onToggle = { showFreeCashDetails = !showFreeCashDetails })
        }
        Spacer(modifier = Modifier.height(12.dp))

        // ---- Cash Balance ----
        FinCard(modifier = Modifier.fillMaxWidth()) {
            Text("Cash Balance", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(10.dp))
            if (cashAccount != null && cashStats != null) {
                Text(FinanceLogic.formatINR(cashStats.currentPaise, masked), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                Text("Cash account · opening ${FinanceLogic.formatINR(cashAccount.openingPaise, masked)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    DashStat("Cash in today", FinanceLogic.formatINR(FinanceLogic.rangeSummary(transactions, today.toEpochDay(), today.toEpochDay(), FinanceLogic.CASH_ID).incomePaise, masked), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    DashStat("Cash out today", FinanceLogic.formatINR(FinanceLogic.rangeSummary(transactions, today.toEpochDay(), today.toEpochDay(), FinanceLogic.CASH_ID).expensePaise, masked), MaterialTheme.colorScheme.error, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (runway != null) {
                    val days = runway.toInt().coerceAtLeast(0)
                    Text(
                        "Roughly $days days of spending left in cash — estimated from your last 7 days of expenses (${FinanceLogic.formatINR(avgDaily7 ?: 0L, masked)}/day). An estimate, not a forecast.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    Text("Record a few days of cash expenses to see how long your cash could last. Nothing is estimated until there is real spending history.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (prefs.cashTargetMaxPaise > 0) {
                    Spacer(modifier = Modifier.height(12.dp))
                    CashTargetRow(cash = cashStats.currentPaise, minPaise = prefs.cashTargetMinPaise, maxPaise = prefs.cashTargetMaxPaise, masked = masked)
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Set a target cash range in Finance settings to track it here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (showCashDetails) {
                    Spacer(modifier = Modifier.height(10.dp))
                    DashDetailRow("Last 7 days out", FinanceLogic.formatINR(last7.expensePaise, masked))
                    DashDetailRow("Cash income this month", FinanceLogic.formatINR(FinanceLogic.monthSummary(transactions.filter { it.accountId == FinanceLogic.CASH_ID }, thisMonth).incomePaise, masked))
                    DashDetailRow("Cash expenses this month", FinanceLogic.formatINR(FinanceLogic.monthSummary(transactions.filter { it.accountId == FinanceLogic.CASH_ID }, thisMonth).expensePaise, masked))
                }
                Spacer(modifier = Modifier.height(6.dp))
                ExpandToggle(expanded = showCashDetails, onToggle = { showCashDetails = !showCashDetails })
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        // ---- Bank accounts ----
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Bank accounts", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            val bankTotal = accounts.filter { it.type == "BANK" }.sumOf { FinanceLogic.balanceFor(it.id, accounts, transactions) }
            Text("Total ${FinanceLogic.formatINR(bankTotal, masked)}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.height(8.dp))
        accounts.sortedBy { it.sortOrder }.forEach { account ->
            BankAccountRow(
                account = account, accounts = accounts, transactions = transactions, masked = masked,
                onOpen = { onOpenAccount(account.id) },
                onRename = { renaming = account },
                onOpeningBalance = onOpenSettings
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        Spacer(modifier = Modifier.height(8.dp))
        NotTrackedCard("Credit cards", "Not tracked yet. LevelUp is manual-only, so nothing is assumed about cards you may hold.")
        Spacer(modifier = Modifier.height(8.dp))
        NotTrackedCard("Deposits and savings", "Not tracked yet. Fixed deposits and savings products can be added as a future update.")
        Spacer(modifier = Modifier.height(16.dp))

        // ---- Expenses by category ----
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Expenses by category · ${range.label}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (categoryTotals.isEmpty()) {
            FinCard(modifier = Modifier.fillMaxWidth()) { Text("No expenses recorded in this period yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            FinCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    CategoryDonut(totals = categoryTotals, masked = masked, modifier = Modifier.size(96.dp))
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        val shown = if (showCategoryList) categoryTotals else categoryTotals.take(4)
                        val totalCats = categoryTotals.sumOf { it.second }.coerceAtLeast(1L)
                        shown.forEachIndexed { i, (cat, amt) ->
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(10.dp).background(donutPalette[i % donutPalette.size], CircleShape))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(cat, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${amt * 100 / totalCats}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (!showCategoryList && categoryTotals.size > 4) {
                            Text("+${categoryTotals.size - 4} more", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                ExpandToggle(expanded = showCategoryList, onToggle = { showCategoryList = !showCategoryList })
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        // ---- Recent transactions ----
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Recent transactions", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onSeeHistory) { Text("See all") }
        }
        Spacer(modifier = Modifier.height(6.dp))
        if (transactions.isEmpty()) {
            FinCard(modifier = Modifier.fillMaxWidth()) { Text("No money recorded yet. Add income, an expense, or a transfer to begin.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            transactions.sortedWith(compareByDescending<FinanceTransactionEntity> { it.epochDay }.thenByDescending { it.createdAt }).take(5).forEach { tx ->
                FinanceTxRow(tx = tx, accounts = accounts, onClick = { onEditTx(tx) }, masked = masked)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onAddIncome, modifier = Modifier.weight(1f)) { Text("+ Income") }
            Button(onClick = onAddExpense, modifier = Modifier.weight(1f)) { Text("− Expense") }
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(onClick = onTransfer, modifier = Modifier.fillMaxWidth()) { Text("⇄ Transfer between accounts") }
    }

    val scope = rememberCoroutineScope()
    renaming?.let { account ->
        RenameAccountDialog(account = account, onDismiss = { renaming = null }, onSave = { name ->
            renaming = null
            scope.launch {
                val r = vm.renameFinanceAccount(account.id, name)
                if (r.isFailure) actionError = r.exceptionOrNull()?.message ?: "Couldn't rename the account."
            }
        })
    }
    actionError?.let { err ->
        AlertDialog(
            onDismissRequest = { actionError = null },
            title = { Text("Couldn't complete") },
            text = { Text(err) },
            confirmButton = { TextButton(onClick = { actionError = null }) { Text("OK") } }
        )
    }
}

@Composable
private fun DashStat(label: String, valueText: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(2.dp))
        Text(valueText, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DashDetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ExpandToggle(expanded: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onToggle() }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = if (expanded) "Hide details" else "Show details",
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(if (expanded) "Hide details" else "Show details", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BalanceGraph(series: List<Pair<LocalDate, Long>>, masked: Boolean) {
    if (series.size < 2) {
        Text("No balance movement to graph yet for this period.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val values = series.map { it.second }
    val minV = (values.minOrNull() ?: 0L).coerceAtMost(0L)
    val maxV = values.maxOrNull() ?: 1L
    val span = (maxV - minV).coerceAtLeast(1L)
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val scheme = MaterialTheme.colorScheme
    Column {
        Canvas(modifier = Modifier.fillMaxWidth().height(110.dp).semantics { contentDescription = "Balance trend for the selected period" }) {
            val w = size.width
            val h = size.height
            val stepX = w / (series.size - 1)
            val yFor: (Long) -> Float = { v -> h - ((v - minV).toFloat() / span.toFloat()) * (h - 8f) - 4f }
            if (minV < 0 && maxV > 0) {
                val y0 = yFor(0L)
                drawLine(gridColor, Offset(0f, y0), Offset(w, y0), 1f)
            }
            for (i in 0 until series.lastIndex) {
                drawLine(lineColor, Offset(i * stepX, yFor(values[i])), Offset((i + 1) * stepX, yFor(values[i + 1])), 4f, cap = StrokeCap.Round)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(series.first().first.format(dashDateFmt), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            Spacer(modifier = Modifier.weight(1f))
            Text(
                FinanceLogic.formatINR(values.first(), masked) + " → " + FinanceLogic.formatINR(values.last(), masked),
                style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(series.last().first.format(dashDateFmt), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DonutRing(fraction: Float, diameter: androidx.compose.ui.unit.Dp, color: Color, track: Color) {
    Box(modifier = Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(diameter)) {
            val stroke = 9.dp.toPx()
            val inset = stroke / 2 + 1f
            val side = diameter.toPx() - inset * 2
            val arcSize = androidx.compose.ui.geometry.Size(side, side)
            drawArc(
                color = track, startAngle = 0f, sweepAngle = 360f, useCenter = false,
                topLeft = Offset(inset, inset), size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = color, startAngle = -90f, sweepAngle = fraction.coerceIn(0f, 1f) * 350f, useCenter = false,
                topLeft = Offset(inset, inset), size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Text("${(fraction.coerceIn(0f, 1f) * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun FlowCard(
    title: String,
    month: YearMonth,
    current: Long,
    previous: Long,
    bars: List<Long>,
    color: Color,
    masked: Boolean,
    modifier: Modifier = Modifier
) {
    FinCard(modifier = modifier) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(4.dp))
        Text(FinanceLogic.formatINR(current, masked), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        val delta = FinanceDashboardLogic.percentChange(current, previous)
        val prevMonth = month.minusMonths(1)
        Text(
            when {
                delta == null -> "No ${prevMonth.format(dashMonthFmt)} data to compare"
                delta >= 0 -> "▲ $delta% vs ${prevMonth.format(dashMonthFmt)}"
                else -> "▼ ${-delta}% vs ${prevMonth.format(dashMonthFmt)}"
            },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val maxBar = (bars.maxOrNull() ?: 1L).coerceAtLeast(1L)
            bars.forEachIndexed { i, v ->
                val frac = (v.toFloat() / maxBar.toFloat()).coerceIn(0.04f, 1f)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier.width(26.dp).height((52 * frac).dp)
                            .background(color.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        month.minusMonths((bars.size - 1 - i).toLong()).format(dashMonthFmt),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun accountTypeLabel(type: String): String = when (runCatching { com.system.habits.data.FinanceAccountType.valueOf(type) }.getOrNull()) {
    com.system.habits.data.FinanceAccountType.BANK -> "Bank account"
    com.system.habits.data.FinanceAccountType.FAMPAY -> "FamPay"
    com.system.habits.data.FinanceAccountType.CASH -> "Cash"
    null -> type
}

@Composable
private fun BankAccountRow(
    account: FinanceAccountEntity,
    accounts: List<FinanceAccountEntity>,
    transactions: List<FinanceTransactionEntity>,
    masked: Boolean,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onOpeningBalance: () -> Unit
) {
    var expanded by rememberSaveable(account.id) { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val balance = FinanceLogic.balanceFor(account.id, accounts, transactions)
    val today = LocalDate.now()
    val monthSummary = FinanceLogic.rangeSummary(
        transactions,
        YearMonth.from(today).atDay(1).toEpochDay(),
        YearMonth.from(today).atEndOfMonth().toEpochDay(),
        account.id
    )
    FinCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(account.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                Text(
                    "${accountTypeLabel(account.type)} · in ${FinanceLogic.formatINR(monthSummary.incomePaise, masked)} · out ${FinanceLogic.formatINR(monthSummary.expensePaise, masked)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Text(FinanceLogic.formatINR(balance, masked), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Menu for ${account.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menuOpen = false; onRename() })
                    DropdownMenuItem(text = { Text("Edit opening balance") }, onClick = { menuOpen = false; onOpeningBalance() })
                    DropdownMenuItem(text = { Text("View transactions") }, onClick = { menuOpen = false; onOpen() })
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse ${account.name}" else "Expand ${account.name}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (expanded) {
            Spacer(modifier = Modifier.height(8.dp))
            val recent = FinanceLogic.recentForAccount(account.id, transactions, 3)
            if (recent.isEmpty()) {
                Text("No transactions in this account yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                recent.forEach { tx ->
                    Text(financeTxLine(tx, accounts, account.id), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            TextButton(onClick = onOpen) { Text("View all transactions") }
        }
    }
}

@Composable
private fun NotTrackedCard(title: String, body: String) {
    FinCard(modifier = Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CategoryDonut(totals: List<Pair<String, Long>>, masked: Boolean, modifier: Modifier = Modifier) {
    val total = totals.sumOf { it.second }.coerceAtLeast(1L)
    val segments = remember(totals) {
        val top = totals.take(5)
        val otherAmt = totals.drop(5).sumOf { it.second }
        if (otherAmt > 0) top + ("Other" to otherAmt) else top
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 13.dp.toPx()
            val inset = stroke / 2 + 1f
            val side = size.minDimension - inset * 2
            val arcSize = androidx.compose.ui.geometry.Size(side, side)
            var start = -90f
            segments.forEachIndexed { i, (_, amt) ->
                val sweep = amt.toFloat() / total.toFloat() * 360f
                drawArc(
                    color = donutPalette[i % donutPalette.size], startAngle = start, sweepAngle = (sweep - 2f).coerceAtLeast(0.5f),
                    useCenter = false, topLeft = Offset(inset, inset), size = arcSize,
                    style = Stroke(width = stroke)
                )
                start += sweep
            }
        }
        Text(FinanceLogic.formatINR(total, masked), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun CashTargetRow(cash: Long, minPaise: Long, maxPaise: Long, masked: Boolean) {
    Column {
        Text(
            "Target cash range: ${FinanceLogic.formatINR(minPaise, masked)} – ${FinanceLogic.formatINR(maxPaise, masked)}",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        val lo = minPaise.coerceAtMost(maxPaise)
        val hi = maxPaise.coerceAtLeast(1L)
        val frac = (cash.toFloat() / hi.toFloat()).coerceIn(0f, 1f)
        Box(
            modifier = Modifier.fillMaxWidth().height(10.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(frac).height(10.dp)
                    .background(if (cash >= lo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, RoundedCornerShape(6.dp))
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            when {
                cash >= lo && cash <= maxPaise -> "Within your target range."
                cash < lo -> "Below your target range."
                else -> "Above your target range."
            },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RenameAccountDialog(account: FinanceAccountEntity, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(account.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename ${account.name}") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text("New name") }
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(text.trim()) },
                enabled = text.isNotBlank() && text.trim() != account.name
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun FinanceMoreScreen(onOpenAccounts: () -> Unit, onOpenAnalytics: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 88.dp)
    ) {
        Text("More", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(12.dp))
        MoreRow("Accounts", "Balances, per-account statistics and recent activity", onOpenAccounts)
        MoreRow("Analytics", "Spending by category, income trends and balance history", onOpenAnalytics)
        MoreRow("Finance settings", "Theme, account names, opening balances, widgets and more", onOpenSettings)
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun MoreRow(title: String, subtitle: String, onClick: () -> Unit) {
    FinCard(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).clickable { onClick() }
            .semantics { contentDescription = title }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 20.sp)
        }
    }
}

@Composable
internal fun FinanceQuickAddDialog(onIncome: () -> Unit, onExpense: () -> Unit, onTransfer: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick add") },
        text = {
            Column {
                Button(onClick = onIncome, modifier = Modifier.fillMaxWidth()) { Text("+ Income") }
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = onExpense, modifier = Modifier.fillMaxWidth()) { Text("− Expense") }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = onTransfer, modifier = Modifier.fillMaxWidth()) { Text("⇄ Transfer between accounts") }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
