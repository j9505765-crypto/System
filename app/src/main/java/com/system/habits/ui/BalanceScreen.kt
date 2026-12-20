package com.system.habits.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
    TransactionType.MANUAL_CORRECTION -> "Manual correction"
}

@Composable
fun BalanceScreen(
    balance: Long,
    transactions: List<BalanceTransactionEntity>,
    balanceSettings: BalanceSettingsEntity?,
    onBack: () -> Unit,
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

    val totalEarned = remember(transactions) { BalanceLogic.totalEarned(transactions) }
    val totalDeducted = remember(transactions) { BalanceLogic.totalDeducted(transactions) }
    val todayNet = remember(transactions, today) { BalanceLogic.netOnDay(transactions, today.toEpochDay()) }
    val monthNet = remember(transactions, month) { BalanceLogic.netInMonth(transactions, month) }
    val chargeAmount = balanceSettings?.chargeAmount ?: BalanceLogic.AUTO_CHARGE_AMOUNT
    val chargeIntervalHours = ((balanceSettings?.intervalMillis ?: BalanceLogic.AUTO_CHARGE_INTERVAL_MILLIS) / 3_600_000L).coerceAtLeast(1)
    val nextChargeAt = balanceSettings?.nextChargeTimestamp ?: 0L

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Back" }) {
                        Text("\u2190", fontSize = 24.sp)
                    }
                    Column(modifier = Modifier.padding(start = 4.dp)) {
                        Text("Balance", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Every point is recorded here. History is append-only \u2014 editing a habit never rewrites past entries.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Current balance", style = MaterialTheme.typography.titleSmall)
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

                Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Negative-balance charges", style = MaterialTheme.typography.titleSmall)
                        if (balance < 0) {
                            Text(
                                "Active: \u2212${BalanceLogic.formatPoints(chargeAmount)} points every $chargeIntervalHours hours while your balance stays below zero.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            if (nextChargeAt > 0) {
                                val whenText = Instant.ofEpochMilli(nextChargeAt).atZone(ZoneId.systemDefault()).format(balanceDateTimeFormatter)
                                val remaining = nextChargeAt - nowMillis
                                Text(
                                    if (remaining > 0) "Next charge in ${BalanceLogic.formatCountdown(remaining)} \u00B7 $whenText"
                                    else "Next charge is due \u00B7 $whenText",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(
                                    "Next charge will be scheduled for 24 hours from when the balance went negative.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Text(
                                "Inactive while your balance is zero or positive. Charges start again only if the balance falls to \u22121 or below.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Manual correction", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Add or deduct points with a note. This appends a new entry; it never edits or deletes history.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = correctionPointsText,
                            onValueChange = { correctionPointsText = it; correctionError = null; correctionMessage = null },
                            label = { Text("Points (+ add, \u2212 deduct)") },
                            supportingText = { Text("Examples: 50, -20, 10000, -10000") },
                            isError = correctionError != null,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = correctionDescription,
                            onValueChange = { correctionDescription = it; correctionError = null },
                            label = { Text("Description (optional)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        correctionError?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        correctionMessage?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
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
                                        correctionMessage = "Correction added to your balance history."
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Add correction") }
                    }
                }

                Text("History", style = MaterialTheme.typography.titleMedium)
            }
        }

        if (transactions.isEmpty()) {
            item {
                EmptyState(
                    glyph = "\u00A4",
                    title = "No balance activity yet",
                    message = "Complete a good habit, mark a bad habit avoided, record an occurrence, or add a manual correction and it will appear here."
                )
            }
        } else {
            items(transactions, key = { it.id }) { tx ->
                Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                tx.description.ifBlank { transactionTypeLabel(tx.txType()) },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            val habitLine = tx.habitName.takeIf { it.isNotBlank() }
                            Text(
                                listOfNotNull(habitLine, transactionTypeLabel(tx.txType())).joinToString(" \u00B7 "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                Instant.ofEpochMilli(tx.occurredAt).atZone(ZoneId.systemDefault()).format(balanceDateTimeFormatter),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            BalanceLogic.formatSigned(tx.points),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (tx.points < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        item { androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(bottom = 24.dp)) }
    }
}

@Composable
private fun BalanceMiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}
