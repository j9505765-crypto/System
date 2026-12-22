package com.system.habits.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.system.habits.data.BalanceSettingsEntity
import com.system.habits.data.BalanceTransactionEntity
import com.system.habits.data.TransactionType
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val balanceDateTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy · h:mm a", Locale.ENGLISH)

private fun transactionTypeLabel(type: TransactionType): String = when (type) {
    TransactionType.GOOD_COMPLETION_REWARD -> "Good habit reward"
    TransactionType.GOOD_MISSED_PENALTY -> "Missed penalty"
    TransactionType.BAD_AVOIDANCE_REWARD -> "Avoidance reward"
    TransactionType.BAD_OCCURRENCE_PENALTY -> "Occurrence penalty"
    TransactionType.AUTO_NEGATIVE_CHARGE -> "Automatic charge"
    TransactionType.DISCIPLINE_PENALTY -> "Discipline penalty"
    TransactionType.MANUAL_CORRECTION -> "Manual correction"
}

/** Standalone wrapper kept only so any legacy reference still compiles;
 * v3.5.2 routes Balance inline into Settings > Balance tab instead. */
@Composable
fun BalanceScreen(
    balance: Long,
    transactions: List<BalanceTransactionEntity>,
    balanceSettings: BalanceSettingsEntity?,
    onBack: () -> Unit,
    onManualCorrection: (Long, String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Back" }) {
                Text("\u2190", fontSize = 24.sp, color = MaterialTheme.colorScheme.onSurface)
            }
            Text("Balance", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
        }
        BalanceContent(balance, transactions, balanceSettings, onManualCorrection)
        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
fun BalanceContent(
    balance: Long,
    transactions: List<BalanceTransactionEntity>,
    balanceSettings: BalanceSettingsEntity?,
    onManualCorrection: (Long, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val today = remember { LocalDate.now() }
    val month = remember { YearMonth.now() }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            nowMillis = System.currentTimeMillis()
        }
    }
    var correctionPointsText by remember { mutableStateOf("") }
    var correctionDescription by remember { mutableStateOf("") }
    var correctionError by remember { mutableStateOf<String?>(null) }
    var correctionMessage by remember { mutableStateOf<String?>(null) }
    var showCount by remember(transactions.size) { mutableIntStateOf(20) }

    val totalEarned = remember(transactions) { BalanceLogic.totalEarned(transactions) }
    val totalDeducted = remember(transactions) { BalanceLogic.totalDeducted(transactions) }
    val todayNet = remember(transactions, today) { BalanceLogic.netOnDay(transactions, today.toEpochDay()) }
    val monthNet = remember(transactions, month) { BalanceLogic.netInMonth(transactions, month) }
    val chargeAmount = balanceSettings?.chargeAmount ?: BalanceLogic.AUTO_CHARGE_AMOUNT
    val chargeIntervalHours = ((balanceSettings?.intervalMillis ?: BalanceLogic.AUTO_CHARGE_INTERVAL_MILLIS) / 3_600_000L).coerceAtLeast(1)
    val nextChargeAt = balanceSettings?.nextChargeTimestamp ?: 0L
    val sorted = remember(transactions) { transactions.sortedWith(compareByDescending<BalanceTransactionEntity> { it.occurredAt }.thenByDescending { it.id }) }
    val visible = sorted.take(showCount)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Current balance", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    BalanceLogic.formatSigned(balance) + " points",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (balance < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BalanceMiniStat("Total earned", BalanceLogic.formatSigned(totalEarned), Modifier.weight(1f))
                    BalanceMiniStat("Total deducted", BalanceLogic.formatSigned(-totalDeducted), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BalanceMiniStat("Today", BalanceLogic.formatSigned(todayNet), Modifier.weight(1f))
                    BalanceMiniStat("This month", BalanceLogic.formatSigned(monthNet), Modifier.weight(1f))
                }
            }
        }

        Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Negative-balance charges", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                val status = if (balance < 0) {
                    val base = "Active: \u2212${BalanceLogic.formatPoints(chargeAmount)} every $chargeIntervalHours h while below zero."
                    if (nextChargeAt > 0) {
                        val whenText = Instant.ofEpochMilli(nextChargeAt).atZone(ZoneId.systemDefault()).format(balanceDateTimeFormatter)
                        val remaining = nextChargeAt - nowMillis
                        if (remaining > 0) "$base Next in ${BalanceLogic.formatCountdown(remaining)} \u00B7 $whenText" else "$base Next due \u00B7 $whenText"
                    } else base
                } else "Inactive while balance is zero or positive."
                Text(status, style = MaterialTheme.typography.bodySmall, color = if (balance < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Manual correction", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                OutlinedTextField(
                    value = correctionPointsText,
                    onValueChange = { correctionPointsText = it; correctionError = null; correctionMessage = null },
                    label = { Text("Points (+ add, \u2212 deduct)") },
                    isError = correctionError != null,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = correctionDescription,
                    onValueChange = { correctionDescription = it; correctionError = null },
                    label = { Text("Description (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                correctionError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                correctionMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                Button(
                    onClick = {
                        val points = BalanceLogic.parsePoints(correctionPointsText)
                        when {
                            points == null -> correctionError = "Enter a whole number of points, for example 50 or -20."
                            points == 0L -> correctionError = "A correction needs a non-zero points value."
                            else -> {
                                onManualCorrection(points, correctionDescription.trim())
                                correctionPointsText = ""
                                correctionDescription = ""
                                correctionError = null
                                correctionMessage = "Correction added."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("Add correction") }
            }
        }

        Text("History", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        if (sorted.isEmpty()) {
            EmptyState(glyph = "\u00A4", title = "No balance activity yet", message = "Completions, penalties and corrections will appear here.")
        } else {
            visible.forEach { tx ->
                Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(tx.description.ifBlank { transactionTypeLabel(tx.txType()) }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            val habitLine = tx.habitName.takeIf { it.isNotBlank() }
                            Text(listOfNotNull(habitLine, transactionTypeLabel(tx.txType())).joinToString(" \u00B7 "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Instant.ofEpochMilli(tx.occurredAt).atZone(ZoneId.systemDefault()).format(balanceDateTimeFormatter), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(BalanceLogic.formatSigned(tx.points), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = if (tx.points < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, maxLines = 2)
                    }
                }
            }
            if (sorted.size > visible.size) {
                OutlinedButton(onClick = { showCount += 20 }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Show more (${visible.size} of ${sorted.size})")
                }
            }
        }
    }
}

@Composable
private fun BalanceMiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 2)
    }
}
