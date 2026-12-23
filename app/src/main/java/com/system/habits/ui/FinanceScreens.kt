package com.system.habits.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.system.habits.data.AppPrefs
import com.system.habits.data.FinanceAccountEntity
import com.system.habits.data.FinanceLogic
import com.system.habits.data.FinanceTransactionEntity
import com.system.habits.data.FinanceTransactionType
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val financeDateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
private val financeMonthFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

@Composable
fun ModuleChooserScreen(
    financeSetupDone: Boolean,
    financeTotalPaise: Long,
    onOpenHabits: () -> Unit,
    onOpenFinance: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 28.dp)
    ) {
        Text("LevelUp", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Text("Choose a tracker. Habit points and real money are kept completely separate.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(24.dp))
        FinCard(modifier = Modifier.fillMaxWidth().clickable { onOpenHabits() }.semantics { contentDescription = "Open Habit Tracker" }) {
            Text("Habit Tracker", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            Text("Daily habits, streaks, Balance points and discipline.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(14.dp))
            Button(onClick = onOpenHabits, modifier = Modifier.fillMaxWidth()) { Text("Open Habit Tracker") }
        }
        Spacer(modifier = Modifier.height(16.dp))
        FinCard(modifier = Modifier.fillMaxWidth().clickable { onOpenFinance() }.semantics { contentDescription = "Open Finance Tracker" }) {
            Text("Finance Tracker", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                if (financeSetupDone) "Four accounts · Total money ${FinanceLogic.formatINR(financeTotalPaise)}"
                else "Set up Bank Account 1, Bank Account 2, FamPay and Cash with opening balances.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(onClick = onOpenFinance, modifier = Modifier.fillMaxWidth()) { Text(if (financeSetupDone) "Open Finance Tracker" else "Set up Finance Tracker") }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text("Everything works offline on this device. Finance entries are manual — no bank connection.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Same pill style as the habit Balance pill, but for real money. Shown top-left on Finance screens. */
@Composable
fun TotalMoneyPill(totalPaise: Long, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(50),
        color = scheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.8f)),
        shadowElevation = 4.dp,
        modifier = modifier.semantics { contentDescription = "Total money ${FinanceLogic.formatINR(totalPaise)}" }
    ) {
        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Total money", style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            Spacer(modifier = Modifier.width(8.dp))
            Text(FinanceLogic.formatINR(totalPaise), style = MaterialTheme.typography.labelLarge, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = scheme.onSurface, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
internal fun FinCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f), contentColor = MaterialTheme.colorScheme.onSurface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun FinanceCircleButton(glyph: String, description: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.size(48.dp).clip(CircleShape)
            .background(scheme.surface.copy(alpha = 0.90f))
            .border(1.dp, scheme.outline.copy(alpha = 0.55f), CircleShape)
            .clickable { onClick() }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) { Text(glyph, color = scheme.onSurface, fontSize = 20.sp) }
}

@Composable
private fun FinanceHeader(
    totalPaise: Long,
    showBack: Boolean,
    onBack: () -> Unit,
    onOpenHabits: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (showBack) {
            FinanceCircleButton("←", "Back") { onBack() }
            Spacer(modifier = Modifier.width(10.dp))
        }
        TotalMoneyPill(totalPaise)
        Spacer(modifier = Modifier.weight(1f))
        TextButton(onClick = onOpenHabits) { Text("Habits") }
        FinanceCircleButton("⚙", "Finance settings") { onOpenSettings() }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FinanceTrackerScreen(
    vm: SystemViewModel,
    accounts: List<FinanceAccountEntity>,
    transactions: List<FinanceTransactionEntity>,
    prefs: AppPrefs,
    onOpenHabits: () -> Unit,
    onExitToChooser: () -> Unit,
    action: String? = null,
    actionNonce: Long = 0L,
    actionAccountId: String? = null
) {
    val setupDone = prefs.financeSetupDone && accounts.size >= 4
    val totalPaise = remember(accounts, transactions) { FinanceLogic.totalBalance(accounts, transactions) }
    var tab by rememberSaveable { mutableStateOf("dashboard") }
    var route by rememberSaveable { mutableStateOf("main") } // main | setup | income | expense | transfer | edit
    var selectedAccountId by rememberSaveable { mutableStateOf(accounts.firstOrNull()?.id ?: FinanceLogic.BANK1_ID) }
    var editingTxId by rememberSaveable { mutableStateOf<String?>(null) }
    var formReturnTab by rememberSaveable { mutableStateOf("dashboard") }
    var successMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(setupDone) {
        if (setupDone && route == "setup") route = "main"
        if (!setupDone && accounts.isNotEmpty() == false && route == "main" && prefs.financeSetupDone) route = "main"
    }
    LaunchedEffect(actionNonce, action) {
        if (action == null) return@LaunchedEffect
        when (action) {
            "finance_add_income" -> { route = "income"; formReturnTab = "dashboard" }
            "finance_add_expense" -> { route = "expense"; formReturnTab = "dashboard" }
            "finance_dashboard" -> { route = "main"; tab = "dashboard" }
            "finance_account" -> {
                route = "main"; tab = "accounts"
                if (actionAccountId != null) selectedAccountId = actionAccountId
            }
            "finance_history" -> { route = "main"; tab = "history" }
            "finance_analytics" -> { route = "main"; tab = "analytics" }
            "finance_settings" -> { route = "main"; tab = "settings" }
        }
    }
    LaunchedEffect(accounts) {
        if (accounts.any { it.id == selectedAccountId }) return@LaunchedEffect
        accounts.firstOrNull()?.let { selectedAccountId = it.id }
    }

    val inForm = route == "income" || route == "expense" || route == "transfer" || route == "edit"
    BackHandler(enabled = true) {
        when {
            inForm -> route = "main"
            route == "setup" -> onExitToChooser()
            tab != "dashboard" -> tab = "dashboard"
            else -> onExitToChooser()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FinanceHeader(
            totalPaise = totalPaise,
            showBack = inForm || route == "setup" || tab != "dashboard",
            onBack = {
                when {
                    inForm -> route = "main"
                    route == "setup" -> onExitToChooser()
                    tab != "dashboard" -> tab = "dashboard"
                    else -> onExitToChooser()
                }
            },
            onOpenHabits = onOpenHabits,
            onOpenSettings = { route = "main"; tab = "settings" }
        )
        Box(modifier = Modifier.fillMaxSize().weight(1f)) {
            when {
                route == "setup" || !setupDone && route == "main" && accounts.isEmpty() -> {
                    FinanceSetupScreen(
                        onSave = { openings ->
                            val result = vm.completeFinanceSetup(openings)
                            if (result.isSuccess) { successMessage = "Finance Tracker set up"; route = "main"; tab = "dashboard" }
                            result.exceptionOrNull()?.message
                        }
                    )
                }
                route == "income" -> FinanceTxFormScreen(
                    kind = FinanceTransactionType.INCOME, accounts = accounts, transactions = transactions, editing = null,
                    onCancel = { route = "main"; tab = formReturnTab },
                    onSubmitEdited = { tx ->
                        val r = vm.saveFinanceTransaction(tx)
                        if (r.isSuccess) { successMessage = "Income saved"; editingTxId = null; route = "main"; tab = formReturnTab }
                        r.exceptionOrNull()?.message
                    },
                    onSubmitNew = { amount, accountId, category, day, desc, _ ->
                        val r = vm.addFinanceIncome(amount, accountId, category, day, desc)
                        if (r.isSuccess) { successMessage = "Income added"; route = "main"; tab = formReturnTab }
                        r.exceptionOrNull()?.message
                    }
                )
                route == "expense" -> FinanceTxFormScreen(
                    kind = FinanceTransactionType.EXPENSE, accounts = accounts, transactions = transactions, editing = null,
                    onCancel = { route = "main"; tab = formReturnTab },
                    onSubmitEdited = { tx ->
                        val r = vm.saveFinanceTransaction(tx)
                        if (r.isSuccess) { successMessage = "Expense saved"; editingTxId = null; route = "main"; tab = formReturnTab }
                        r.exceptionOrNull()?.message
                    },
                    onSubmitNew = { amount, accountId, category, day, desc, _ ->
                        val r = vm.addFinanceExpense(amount, accountId, category, day, desc)
                        if (r.isSuccess) { successMessage = "Expense added"; route = "main"; tab = formReturnTab }
                        r.exceptionOrNull()?.message
                    }
                )
                route == "transfer" -> FinanceTxFormScreen(
                    kind = FinanceTransactionType.TRANSFER, accounts = accounts, transactions = transactions, editing = null,
                    onCancel = { route = "main"; tab = formReturnTab },
                    onSubmitEdited = { tx ->
                        val r = vm.saveFinanceTransaction(tx)
                        if (r.isSuccess) { successMessage = "Transfer saved"; editingTxId = null; route = "main"; tab = formReturnTab }
                        r.exceptionOrNull()?.message
                    },
                    onSubmitNew = { amount, accountId, category, day, desc, counterpartyId ->
                        val r = vm.addFinanceTransfer(accountId, counterpartyId ?: "", amount, day, desc)
                        if (r.isSuccess) { successMessage = "Transfer completed"; route = "main"; tab = formReturnTab }
                        r.exceptionOrNull()?.message
                    }
                )
                route == "edit" -> {
                    val editing = transactions.firstOrNull { it.id == editingTxId }
                    if (editing == null) {
                        LaunchedEffect(editingTxId) { route = "main" }
                    } else {
                        FinanceTxFormScreen(
                            kind = runCatching { FinanceTransactionType.valueOf(editing.type) }.getOrDefault(FinanceTransactionType.EXPENSE),
                            accounts = accounts, transactions = transactions, editing = editing,
                            onCancel = { editingTxId = null; route = "main"; tab = formReturnTab },
                            onSubmitEdited = { tx ->
                                val r = vm.saveFinanceTransaction(tx)
                                if (r.isSuccess) { successMessage = "Transaction saved"; editingTxId = null; route = "main"; tab = formReturnTab }
                                r.exceptionOrNull()?.message
                            },
                            onSubmitNew = { _, _, _, _, _, _ -> "Use Save changes" }
                        )
                    }
                }
                else -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.fillMaxSize().weight(1f)) {
                            when (tab) {
                                "dashboard" -> FinanceDashboardScreen(
                                    accounts = accounts, transactions = transactions, successMessage = successMessage,
                                    onAddIncome = { formReturnTab = "dashboard"; route = "income" },
                                    onAddExpense = { formReturnTab = "dashboard"; route = "expense" },
                                    onTransfer = { formReturnTab = "dashboard"; route = "transfer" },
                                    onOpenAccount = { id -> selectedAccountId = id; tab = "accounts" },
                                    onEditTx = { tx -> editingTxId = tx.id; formReturnTab = "dashboard"; route = "edit" },
                                    onSeeHistory = { tab = "history" }
                                )
                                "accounts" -> FinanceAccountsScreen(
                                    accounts = accounts, transactions = transactions, selectedAccountId = selectedAccountId,
                                    onSelectAccount = { selectedAccountId = it },
                                    onEditTx = { tx -> editingTxId = tx.id; formReturnTab = "accounts"; route = "edit" }
                                )
                                "history" -> FinanceHistoryScreen(
                                    accounts = accounts, transactions = transactions, vm = vm,
                                    onEditTx = { tx -> editingTxId = tx.id; formReturnTab = "history"; route = "edit" }
                                )
                                "analytics" -> FinanceAnalyticsScreen(accounts = accounts, transactions = transactions, selectedAccountId = selectedAccountId, onSelectAccount = { selectedAccountId = it })
                                else -> FinanceSettingsScreen(
                                    vm = vm, accounts = accounts, prefs = prefs,
                                    onMessage = { successMessage = it }
                                )
                            }
                        }
                        FinanceBottomBar(tab = tab, onSelect = { tab = it; successMessage = null })
                    }
                }
            }
        }
    }
}

@Composable
private fun FinanceBottomBar(tab: String, onSelect: (String) -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().navigationBarsPadding()
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf("dashboard" to "⌂", "accounts" to "▣", "history" to "☰", "analytics" to "↗", "settings" to "⚙").forEach { (key, glyph) ->
                val selected = tab == key
                Column(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                        .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { onSelect(key) }.padding(vertical = 6.dp)
                        .semantics { contentDescription = key.replaceFirstChar { it.titlecase() } },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(glyph, color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 18.sp)
                    Text(key.replaceFirstChar { it.titlecase() }, color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: Long, modifier: Modifier = Modifier, signed: Boolean = false) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(2.dp))
        Text(if (signed) FinanceLogic.formatSignedINR(value) else FinanceLogic.formatINR(value), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 2)
    }
}

@Composable
private fun FinanceDashboardScreen(
    accounts: List<FinanceAccountEntity>,
    transactions: List<FinanceTransactionEntity>,
    successMessage: String?,
    onAddIncome: () -> Unit,
    onAddExpense: () -> Unit,
    onTransfer: () -> Unit,
    onOpenAccount: (String) -> Unit,
    onEditTx: (FinanceTransactionEntity) -> Unit,
    onSeeHistory: () -> Unit
) {
    val today = LocalDate.now()
    val todaySummary = FinanceLogic.todaySummary(transactions, today)
    val monthSummary = FinanceLogic.monthSummary(transactions, YearMonth.now())
    val total = FinanceLogic.totalBalance(accounts, transactions)
    val stats = FinanceLogic.allAccountStats(accounts, transactions)
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text("Finance Tracker", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        Text("Real money across four accounts. Transfers never count as income or expenses.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!successMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f), modifier = Modifier.fillMaxWidth()) {
                Text(successMessage, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        FinCard(modifier = Modifier.fillMaxWidth()) {
            Text("Overall Money Balance", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(4.dp))
            Text(FinanceLogic.formatINR(total), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                StatCell("Today in", todaySummary.incomePaise, Modifier.weight(1f))
                StatCell("Today out", todaySummary.expensePaise, Modifier.weight(1f))
                StatCell("Today net", todaySummary.netPaise, Modifier.weight(1f), signed = true)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                StatCell("${YearMonth.now().format(financeMonthFmt)} in", monthSummary.incomePaise, Modifier.weight(1f))
                StatCell("Out", monthSummary.expensePaise, Modifier.weight(1f))
                StatCell("Net savings", monthSummary.netPaise, Modifier.weight(1f), signed = true)
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onAddIncome, modifier = Modifier.weight(1f)) { Text("+ Income") }
            Button(onClick = onAddExpense, modifier = Modifier.weight(1f)) { Text("− Expense") }
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(onClick = onTransfer, modifier = Modifier.fillMaxWidth()) { Text("⇄ Transfer between accounts") }
        Spacer(modifier = Modifier.height(18.dp))
        Text("Accounts", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        stats.forEach { stat ->
            FinCard(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).clickable { onOpenAccount(stat.account.id) }.semantics { contentDescription = "Open ${stat.account.name}" }) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stat.account.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                        Text(financeTypeLabel(stat.account.type), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(FinanceLogic.formatINR(stat.currentPaise), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(8.dp))
                val recent = FinanceLogic.recentForAccount(stat.account.id, transactions, 2)
                if (recent.isEmpty()) {
                    Text("No transactions yet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else recent.forEach { tx ->
                    Text(financeTxLine(tx, accounts, stat.account.id), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Recent transactions", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onSeeHistory) { Text("See all") }
        }
        Spacer(modifier = Modifier.height(6.dp))
        if (transactions.isEmpty()) {
            FinCard(modifier = Modifier.fillMaxWidth()) { Text("No money recorded yet. Add income, an expense, or a transfer to begin.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            transactions.sortedWith(compareByDescending<FinanceTransactionEntity> { it.epochDay }.thenByDescending { it.createdAt }).take(5).forEach { tx ->
                FinanceTxRow(tx = tx, accounts = accounts, onClick = { onEditTx(tx) })
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

private fun financeTypeLabel(type: String): String = when (runCatching { com.system.habits.data.FinanceAccountType.valueOf(type) }.getOrNull()) {
    com.system.habits.data.FinanceAccountType.BANK -> "Bank account"
    com.system.habits.data.FinanceAccountType.FAMPAY -> "FamPay"
    com.system.habits.data.FinanceAccountType.CASH -> "Cash"
    null -> type
}

internal fun financeTxLine(tx: FinanceTransactionEntity, accounts: List<FinanceAccountEntity>, focusAccountId: String? = null): String {
    val nameById = accounts.associate { it.id to it.name }
    val day = runCatching { LocalDate.ofEpochDay(tx.epochDay).format(financeDateFmt) }.getOrDefault("")
    return when (tx.type) {
        "INCOME" -> "Income ${FinanceLogic.formatSignedINR(tx.amountPaise)} · ${nameById[tx.accountId] ?: tx.accountId} · $day"
        "EXPENSE" -> "Expense ${FinanceLogic.formatSignedINR(-tx.amountPaise)} · ${nameById[tx.accountId] ?: tx.accountId} · $day"
        "TRANSFER" -> {
            val from = nameById[tx.accountId] ?: tx.accountId
            val to = nameById[tx.counterpartyAccountId] ?: tx.counterpartyAccountId ?: ""
            if (focusAccountId != null && focusAccountId == tx.counterpartyAccountId) "Transfer in ${FinanceLogic.formatSignedINR(tx.amountPaise)} · from $from · $day"
            else if (focusAccountId != null && focusAccountId == tx.accountId) "Transfer out ${FinanceLogic.formatSignedINR(-tx.amountPaise)} · to $to · $day"
            else "Transfer ${FinanceLogic.formatINR(tx.amountPaise)} · $from → $to · $day"
        }
        else -> "${tx.type} ${FinanceLogic.formatINR(tx.amountPaise)} · $day"
    }
}

@Composable
internal fun FinanceTxRow(tx: FinanceTransactionEntity, accounts: List<FinanceAccountEntity>, onClick: (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null) {
    val nameById = remember(accounts) { accounts.associate { it.id to it.name } }
    val amountText = when (tx.type) {
        "INCOME" -> FinanceLogic.formatSignedINR(tx.amountPaise)
        "EXPENSE" -> FinanceLogic.formatSignedINR(-tx.amountPaise)
        "TRANSFER" -> FinanceLogic.formatINR(tx.amountPaise)
        else -> FinanceLogic.formatINR(tx.amountPaise)
    }
    val amountColor = when (tx.type) {
        "INCOME" -> MaterialTheme.colorScheme.primary
        "EXPENSE" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    FinCard(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    when (tx.type) {
                        "TRANSFER" -> "${nameById[tx.accountId] ?: tx.accountId} → ${nameById[tx.counterpartyAccountId] ?: tx.counterpartyAccountId ?: ""}"
                        else -> nameById[tx.accountId] ?: tx.accountId
                    },
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, maxLines = 2
                )
                Text("${tx.category} · ${runCatching { LocalDate.ofEpochDay(tx.epochDay).format(financeDateFmt) }.getOrDefault("")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (tx.description.isNotBlank()) Text(tx.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(amountText, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = amountColor)
                Text(tx.type.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase() }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (trailing != null) { Spacer(modifier = Modifier.width(8.dp)); trailing() }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FinanceAccountsScreen(
    accounts: List<FinanceAccountEntity>,
    transactions: List<FinanceTransactionEntity>,
    selectedAccountId: String,
    onSelectAccount: (String) -> Unit,
    onEditTx: (FinanceTransactionEntity) -> Unit
) {
    val selected = accounts.firstOrNull { it.id == selectedAccountId } ?: accounts.firstOrNull()
    val combined = FinanceLogic.combinedStats(accounts, transactions)
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text("Accounts", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            accounts.forEach { account ->
                val amount = FinanceLogic.balanceFor(account.id, accounts, transactions)
                FinanceChip(label = "${account.name} · ${FinanceLogic.formatINR(amount)}", selected = selected?.id == account.id) { onSelectAccount(account.id) }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        if (selected != null) {
            val stat = FinanceLogic.accountStats(selected, transactions)
            FinCard(modifier = Modifier.fillMaxWidth()) {
                Text(selected.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                Text(financeTypeLabel(selected.type), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    StatCell("Opening balance", selected.openingPaise, Modifier.weight(1f))
                    StatCell("Current balance", stat.currentPaise, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    StatCell("Income", stat.incomePaise, Modifier.weight(1f))
                    StatCell("Expenses", stat.expensePaise, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    StatCell("Transfers in", stat.transferInPaise, Modifier.weight(1f))
                    StatCell("Transfers out", stat.transferOutPaise, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    StatCell("Net change", stat.netChangePaise, Modifier.weight(1f), signed = true)
                }
                Text("${stat.transactionCount} transactions", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text("Recent activity", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            val recent = FinanceLogic.recentForAccount(selected.id, transactions, 10)
            if (recent.isEmpty()) FinCard(modifier = Modifier.fillMaxWidth()) { Text("No transactions in ${selected.name} yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            else recent.forEach { tx -> FinanceTxRow(tx = tx, accounts = accounts, onClick = { onEditTx(tx) }) }
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text("Combined statistics", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        FinCard(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth()) {
                StatCell("Opening", combined.openingPaise, Modifier.weight(1f))
                StatCell("Current total", combined.currentPaise, Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                StatCell("Income", combined.incomePaise, Modifier.weight(1f))
                StatCell("Expenses", combined.expensePaise, Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                StatCell("Transfers in", combined.transferInPaise, Modifier.weight(1f))
                StatCell("Transfers out", combined.transferOutPaise, Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text("Net change ${FinanceLogic.formatSignedINR(combined.netChangePaise)} · ${combined.transactionCount} transactions. Internal transfers are excluded from income and expenses.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FinanceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier.clip(RoundedCornerShape(50))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
            .border(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics { contentDescription = label }
    ) {
        Text(label, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FinanceSetupScreen(onSave: suspend (Map<String, Long>) -> String?) {
    val fields = listOf(
        FinanceLogic.BANK1_ID to "Bank Account 1",
        FinanceLogic.BANK2_ID to "Bank Account 2",
        FinanceLogic.FAMPAY_ID to "FamPay",
        FinanceLogic.CASH_ID to "Cash"
    )
    var texts by remember { mutableStateOf(fields.associate { it.first to "" }) }
    var error by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("Set up Finance Tracker", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Text("Enter the opening balance you have in each account right now. Enter 0 if an account has nothing — nothing is assumed for you.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(16.dp))
        fields.forEach { (id, label) ->
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = texts[id].orEmpty(),
                onValueChange = { texts = texts + (id to it); error = null },
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                label = { Text("Opening balance (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                prefix = { Text("₹ ") }
            )
        }
        if (error != null) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Text(error!!, modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
        Button(
            onClick = {
                val openings = mutableMapOf<String, Long>()
                for ((id, label) in fields) {
                    val parsed = FinanceLogic.parseOpeningPaise(texts[id].orEmpty())
                    if (parsed == null) { error = "Enter an opening balance for $label (0 is allowed if it is empty)."; return@Button }
                    openings[id] = parsed
                }
                submitting = true
                scope.launch {
                    val err = onSave(openings)
                    submitting = false
                    if (err != null) error = err
                }
            },
            enabled = !submitting,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (submitting) "Saving…" else "Save opening balances") }
        Spacer(modifier = Modifier.height(10.dp))
        Text("You can rename the bank accounts and correct an opening balance later in Finance settings.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun FinanceTxFormScreen(
    kind: FinanceTransactionType,
    accounts: List<FinanceAccountEntity>,
    transactions: List<FinanceTransactionEntity>,
    editing: FinanceTransactionEntity?,
    onCancel: () -> Unit,
    onSubmitEdited: suspend (FinanceTransactionEntity) -> String?,
    onSubmitNew: suspend (amountPaise: Long, accountId: String, category: String, epochDay: Long, description: String, counterpartyId: String?) -> String?
) {
    val isTransfer = kind == FinanceTransactionType.TRANSFER
    val categories = when (kind) {
        FinanceTransactionType.INCOME -> FinanceLogic.INCOME_CATEGORIES
        FinanceTransactionType.EXPENSE -> FinanceLogic.EXPENSE_CATEGORIES
        FinanceTransactionType.TRANSFER -> listOf(FinanceLogic.TRANSFER_CATEGORY)
    }
    var amountText by remember(editing?.id) { mutableStateOf(editing?.let { FinanceLogic.paiseToInputText(it.amountPaise) }.orEmpty()) }
    var accountId by remember(editing?.id) { mutableStateOf(editing?.accountId ?: accounts.firstOrNull()?.id ?: FinanceLogic.BANK1_ID) }
    var counterpartyId by remember(editing?.id) {
        mutableStateOf(editing?.counterpartyAccountId ?: accounts.firstOrNull { it.id != accountId }?.id ?: FinanceLogic.FAMPAY_ID)
    }
    var category by remember(editing?.id) { mutableStateOf(editing?.category?.takeIf { it in categories } ?: categories.first()) }
    var date by remember(editing?.id) { mutableStateOf(editing?.let { runCatching { LocalDate.ofEpochDay(it.epochDay) }.getOrDefault(LocalDate.now()) } ?: LocalDate.now()) }
    var description by remember(editing?.id) { mutableStateOf(editing?.description.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val title = when {
        editing != null -> "Edit transaction"
        kind == FinanceTransactionType.INCOME -> "Add income"
        kind == FinanceTransactionType.EXPENSE -> "Add expense"
        else -> "Transfer money"
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            when {
                isTransfer -> "Moves real money between your own accounts. The total stays the same, and transfers never count as income or expenses."
                kind == FinanceTransactionType.INCOME -> "Increases only the chosen account balance."
                else -> "Decreases only the chosen account balance."
            },
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text("Amount (₹)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it; error = null },
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
            placeholder = { Text("0.00") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            prefix = { Text("₹ ") }
        )
        if (isTransfer) {
            Text("From account", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                accounts.forEach { a -> FinanceChip(label = a.name, selected = accountId == a.id) { accountId = a.id; error = null } }
            }
            Text("To account", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                accounts.forEach { a -> FinanceChip(label = a.name, selected = counterpartyId == a.id) { counterpartyId = a.id; error = null } }
            }
        } else {
            Text(if (kind == FinanceTransactionType.INCOME) "Destination account" else "Source account", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                accounts.forEach { a -> FinanceChip(label = a.name, selected = accountId == a.id) { accountId = a.id; error = null } }
            }
            Text("Category", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                categories.forEach { c -> FinanceChip(label = c, selected = category == c) { category = c; error = null } }
            }
        }
        Text("Date", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(date.format(financeDateFmt))
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text("Description or note (optional)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = description,
            onValueChange = { description = it; error = null },
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
            singleLine = false,
            maxLines = 3
        )
        if (error != null) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Text(error!!, modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
        Button(
            onClick = {
                val amount = FinanceLogic.parseAmountPaise(amountText)
                if (amount == null) { error = "Enter a valid amount greater than zero, with at most two decimals."; return@Button }
                val cleanCategory = FinanceLogic.sanitizedCategory(kind, category)
                val cleanDesc = description.trim()
                if (isTransfer) {
                    if (accountId == counterpartyId) { error = "Transfer to the same account is not allowed. Choose a different destination."; return@Button }
                    val withoutEdited = if (editing != null) transactions.filter { it.id != editing.id } else transactions
                    if (!FinanceLogic.validTransfer(accountId, counterpartyId, amount, accounts, withoutEdited)) {
                        error = "Insufficient funds in the source account for this transfer."; return@Button
                    }
                }
                submitting = true
                scope.launch {
                    val err = if (editing != null) {
                        onSubmitEdited(
                            editing.copy(
                                type = kind.name, amountPaise = amount, accountId = accountId,
                                counterpartyAccountId = if (isTransfer) counterpartyId else null,
                                category = cleanCategory, epochDay = date.toEpochDay(),
                                description = cleanDesc, updatedAt = System.currentTimeMillis()
                            )
                        )
                    } else {
                        onSubmitNew(amount, accountId, cleanCategory, date.toEpochDay(), cleanDesc, if (isTransfer) counterpartyId else null)
                    }
                    submitting = false
                    if (err != null) error = err
                }
            },
            enabled = !submitting,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (submitting) "Saving…" else if (editing != null) "Save changes" else when (kind) { FinanceTransactionType.INCOME -> "Add income"; FinanceTransactionType.EXPENSE -> "Add expense"; FinanceTransactionType.TRANSFER -> "Transfer money" }) }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(onClick = onCancel, enabled = !submitting, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }
}

@Composable
private fun FinanceHistoryScreen(
    accounts: List<FinanceAccountEntity>,
    transactions: List<FinanceTransactionEntity>,
    vm: SystemViewModel,
    onEditTx: (FinanceTransactionEntity) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<String?>(null) } // null=All
    var accountFilter by remember { mutableStateOf<String?>(null) }
    var categoryFilter by remember { mutableStateOf<String?>(null) }
    var dateFilter by remember { mutableStateOf("all") } // all|today|7d|month
    var pendingDelete by remember { mutableStateOf<FinanceTransactionEntity?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val today = LocalDate.now()
    val (fromDay, toDay) = when (dateFilter) {
        "today" -> today.toEpochDay() to today.toEpochDay()
        "7d" -> today.minusDays(6).toEpochDay() to today.toEpochDay()
        "month" -> YearMonth.now().atDay(1).toEpochDay() to YearMonth.now().atEndOfMonth().toEpochDay()
        else -> null to null
    }
    val typeEnum = when (typeFilter) {
        "INCOME" -> FinanceTransactionType.INCOME
        "EXPENSE" -> FinanceTransactionType.EXPENSE
        "TRANSFER" -> FinanceTransactionType.TRANSFER
        else -> null
    }
    val filtered = FinanceLogic.filterTransactions(
        transactions = transactions, accounts = accounts, query = query,
        accountId = accountFilter, type = typeEnum, category = categoryFilter,
        fromEpochDay = fromDay, toEpochDay = toDay
    )
    val categories = remember(transactions) { transactions.map { it.category }.distinct().sorted() }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text("Transaction history", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Search description, category or account") },
            singleLine = true
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text("Type", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            FinanceChip("All", typeFilter == null) { typeFilter = null }
            Spacer(modifier = Modifier.width(8.dp))
            FinanceChip("Income", typeFilter == "INCOME") { typeFilter = "INCOME" }
            Spacer(modifier = Modifier.width(8.dp))
            FinanceChip("Expenses", typeFilter == "EXPENSE") { typeFilter = "EXPENSE" }
            Spacer(modifier = Modifier.width(8.dp))
            FinanceChip("Transfers", typeFilter == "TRANSFER") { typeFilter = "TRANSFER" }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text("Account", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            FinanceChip("All accounts", accountFilter == null) { accountFilter = null }
            accounts.forEach { a ->
                Spacer(modifier = Modifier.width(8.dp))
                FinanceChip(a.name, accountFilter == a.id) { accountFilter = a.id }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text("Date", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            FinanceChip("All dates", dateFilter == "all") { dateFilter = "all" }
            Spacer(modifier = Modifier.width(8.dp))
            FinanceChip("Today", dateFilter == "today") { dateFilter = "today" }
            Spacer(modifier = Modifier.width(8.dp))
            FinanceChip("Last 7 days", dateFilter == "7d") { dateFilter = "7d" }
            Spacer(modifier = Modifier.width(8.dp))
            FinanceChip("This month", dateFilter == "month") { dateFilter = "month" }
        }
        if (categories.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text("Category", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                FinanceChip("All categories", categoryFilter == null) { categoryFilter = null }
                categories.forEach { c ->
                    Spacer(modifier = Modifier.width(8.dp))
                    FinanceChip(c, categoryFilter == c) { categoryFilter = c }
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        if (message != null) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                Text(message!!, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
        Text("${filtered.size} transactions", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(10.dp))
        if (filtered.isEmpty()) {
            FinCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (transactions.isEmpty()) "No transactions yet. Add income, an expense, or a transfer from the dashboard."
                    else "No transactions match these filters. Try clearing the search or choosing All.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            filtered.forEach { tx ->
                FinanceTxRow(tx = tx, accounts = accounts, onClick = { onEditTx(tx) }, trailing = {
                    TextButton(onClick = { pendingDelete = tx }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                })
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }

    val toDelete = pendingDelete
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete transaction?") },
            text = { Text("This ${toDelete.type.lowercase(Locale.ROOT)} of ${FinanceLogic.formatINR(toDelete.amountPaise)} will be removed and balances will update. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch {
                        val r = vm.deleteFinanceTransaction(toDelete.id)
                        message = if (r.isSuccess) "Transaction deleted" else (r.exceptionOrNull()?.message ?: "Couldn't delete — try again")
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FinanceAnalyticsScreen(
    accounts: List<FinanceAccountEntity>,
    transactions: List<FinanceTransactionEntity>,
    selectedAccountId: String,
    onSelectAccount: (String) -> Unit
) {
    val today = LocalDate.now()
    val monthStart = YearMonth.now().atDay(1)
    val todaySum = FinanceLogic.rangeSummary(transactions, today.toEpochDay(), today.toEpochDay())
    val last7 = FinanceLogic.rangeSummary(transactions, today.minusDays(6).toEpochDay(), today.toEpochDay())
    val thisMonth = FinanceLogic.rangeSummary(transactions, monthStart.toEpochDay(), YearMonth.now().atEndOfMonth().toEpochDay())
    val last30 = FinanceLogic.rangeSummary(transactions, today.minusDays(29).toEpochDay(), today.toEpochDay())
    val expenseCats = FinanceLogic.categoryTotals(transactions, FinanceTransactionType.EXPENSE, monthStart.toEpochDay(), YearMonth.now().atEndOfMonth().toEpochDay())
    val incomeCats = FinanceLogic.categoryTotals(transactions, FinanceTransactionType.INCOME, monthStart.toEpochDay(), YearMonth.now().atEndOfMonth().toEpochDay())
    val accountSpending = FinanceLogic.accountExpenseTotals(accounts, transactions, monthStart.toEpochDay(), YearMonth.now().atEndOfMonth().toEpochDay())
    val selected = accounts.firstOrNull { it.id == selectedAccountId } ?: accounts.firstOrNull()
    val historyDays = (13 downTo 0).map { today.minusDays(it.toLong()) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text("Analytics", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Text("Calculated from your recorded transactions only. Transfers are excluded from income and expenses.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(14.dp))

        @Composable fun SummaryCard(title: String, s: FinanceLogic.RangeSummary) {
            FinCard(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    StatCell("Income", s.incomePaise, Modifier.weight(1f))
                    StatCell("Expenses", s.expensePaise, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("Net ${FinanceLogic.formatSignedINR(s.netPaise)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        SummaryCard("Today", todaySum)
        SummaryCard("Last 7 days", last7)
        SummaryCard("This month (${YearMonth.now().format(financeMonthFmt)})", thisMonth)
        if (thisMonth.netPaise >= 0) Text("This month you are ${FinanceLogic.formatINR(thisMonth.netPaise)} ahead (savings).", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else Text("This month you are ${FinanceLogic.formatINR(-thisMonth.netPaise)} behind (deficit).", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(10.dp))
        SummaryCard("Last 30 days", last30)

        Spacer(modifier = Modifier.height(8.dp))
        Text("Spending by category (this month)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        if (expenseCats.isEmpty()) FinCard(modifier = Modifier.fillMaxWidth()) { Text("No expenses recorded this month yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        else FinCard(modifier = Modifier.fillMaxWidth()) {
            expenseCats.forEachIndexed { index, (cat, amt) ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(cat, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
                    Text(FinanceLogic.formatINR(amt), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                }
                if (index < expenseCats.lastIndex) Spacer(modifier = Modifier.height(2.dp))
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text("Income by category (this month)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        if (incomeCats.isEmpty()) FinCard(modifier = Modifier.fillMaxWidth()) { Text("No income recorded this month yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        else FinCard(modifier = Modifier.fillMaxWidth()) {
            incomeCats.forEach { (cat, amt) ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(cat, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
                    Text(FinanceLogic.formatINR(amt), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text("Spending by account (this month)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        FinCard(modifier = Modifier.fillMaxWidth()) {
            accountSpending.forEach { (account, amt) ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(account.name, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
                    Text(FinanceLogic.formatINR(amt), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text("Balance history (last 14 days)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            accounts.forEach { a -> FinanceChip(label = a.name, selected = selected?.id == a.id) { onSelectAccount(a.id) } }
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (selected != null) {
            FinCard(modifier = Modifier.fillMaxWidth()) {
                val history = FinanceLogic.balanceHistory(selected.id, accounts, transactions, historyDays)
                history.forEach { (day, bal) ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text(day.format(financeDateFmt), modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        Text(FinanceLogic.formatINR(bal), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun FinanceSettingsScreen(
    vm: SystemViewModel,
    accounts: List<FinanceAccountEntity>,
    prefs: AppPrefs,
    onMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var renameTexts by remember(accounts) { mutableStateOf(accounts.filter { it.type.contains("BANK") }.associate { it.id to it.name }) }
    var openingTexts by remember(accounts) { mutableStateOf(accounts.associate { it.id to FinanceLogic.paiseToInputText(it.openingPaise) }) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text("Finance settings", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Text("Real money only — completely separate from habit points, Balance, discipline and recovery.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(16.dp))
        if (error != null) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Text(error!!, modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        Text("Rename bank accounts", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(10.dp))
        accounts.filter { it.type.contains("BANK") }.forEach { account ->
            FinCard(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Text(account.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = renameTexts[account.id].orEmpty(),
                    onValueChange = { renameTexts = renameTexts + (account.id to it); error = null },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    label = { Text("New name") }, singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = {
                    scope.launch {
                        val r = vm.renameFinanceAccount(account.id, renameTexts[account.id].orEmpty())
                        if (r.isSuccess) { onMessage("Account renamed"); error = null } else error = r.exceptionOrNull()?.message ?: "Couldn't rename — try again"
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Save name") }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text("Opening balances", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Text("Changing an opening balance recalculates that account from its real transactions.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(10.dp))
        accounts.forEach { account ->
            FinCard(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Text(account.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = openingTexts[account.id].orEmpty(),
                    onValueChange = { openingTexts = openingTexts + (account.id to it); error = null },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    label = { Text("Opening balance (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, prefix = { Text("₹ ") }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = {
                    val parsed = FinanceLogic.parseOpeningPaise(openingTexts[account.id].orEmpty())
                    if (parsed == null) { error = "Enter a valid opening balance for ${account.name} (0 allowed)."; return@Button }
                    scope.launch {
                        val r = vm.updateFinanceOpeningBalance(account.id, parsed)
                        if (r.isSuccess) { onMessage("Opening balance saved"); error = null } else error = r.exceptionOrNull()?.message ?: "Couldn't save — try again"
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Save opening balance") }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text("Home-screen widgets", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(10.dp))
        FinCard(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Hide balances in widgets", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                    Text("When on, finance widgets show •• instead of amounts.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = prefs.financeHideWidgetBalances, onCheckedChange = { vm.setFinanceHideWidgetBalances(it) })
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        FinCard(modifier = Modifier.fillMaxWidth()) {
            Text("Offline and manual", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            Text("All money records stay on this device and are entered by you. LevelUp never connects to a bank and never asks for bank passwords, PINs or OTPs.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}
