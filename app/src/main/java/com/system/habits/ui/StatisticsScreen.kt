package com.system.habits.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.system.habits.data.HabitEntity
import java.time.LocalDate

@Composable
fun StatisticsScreen(
    habits: List<HabitEntity>,
    completionsByHabit: Map<Long, Set<LocalDate>>,
    accentColor: Int,
    onOpen: (Long) -> Unit,
    modifier: Modifier = Modifier,
    balance: Long = 0,
    totalEarned: Long = 0,
    totalDeducted: Long = 0,
    onOpenBalance: () -> Unit = {}
) {
    val today = remember { LocalDate.now() }
    val overall = remember(habits, completionsByHabit, today) {
        overallStats(habits, completionsByHabit, today)
    }
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Statistics", style = MaterialTheme.typography.headlineSmall)
        if (habits.isEmpty()) {
            EmptyState(
                glyph = "\u2197",
                title = "No statistics yet",
                message = "Complete some scheduled days and your consistency, streaks and per-habit progress will show up here."
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatBigCard("Completion rate", "${overall.completionPercent}%", Modifier.weight(1f))
                StatBigCard("Total completions", overall.totalCompletions.toString(), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatBigCard("Current streak", overall.currentStreak.toString(), Modifier.weight(1f))
                StatBigCard("Best streak", overall.bestStreak.toString(), Modifier.weight(1f))
            }

            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth().clickable { onOpenBalance() }
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Balance", style = MaterialTheme.typography.titleSmall)
                    Text(
                        BalanceLogic.formatSigned(balance) + " points",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (balance < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "Earned ${BalanceLogic.formatPoints(totalEarned)} · Deducted ${BalanceLogic.formatPoints(totalDeducted)} · Tap for full history",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Consistency", style = MaterialTheme.typography.titleSmall)
                    ConsistencyRow("Last 7 days", overall.last7Percent, accentColor)
                    ConsistencyRow("Last 30 days", overall.last30Percent, accentColor)
                }
            }

            Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Last 14 days", style = MaterialTheme.typography.titleSmall)
                    Text("Share of scheduled habits completed each day", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val days = (13 downTo 0).map { today.minusDays(it.toLong()) }
                    Row(
                        modifier = Modifier.fillMaxWidth().height(104.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        days.forEach { day ->
                            val pct = dayPercent(habits, completionsByHabit, day)
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height((10 + pct * 0.7).dp)
                                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                        .background(if (pct > 0) Color(accentColor) else MaterialTheme.colorScheme.surfaceVariant)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(day.dayOfMonth.toString(), fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            SectionHeader("Per-habit performance")
            habits.forEach { habit ->
                val completed = completionsByHabit[habit.id] ?: emptySet()
                val pct = completionPercent(habit, completed, today)
                val streaks = computeStreaks(habit, completed, today)
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth().clickable { onOpen(habit.id) }
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            HabitIconTile(habit.icon, habit.color, size = 38.dp)
                            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(habit.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Streak ${streaks.current} \u00B7 ${completed.size} total",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text("$pct%", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                            if (pct > 0) {
                                Box(
                                    modifier = Modifier.fillMaxWidth(pct / 100f).height(8.dp).clip(RoundedCornerShape(50)).background(Color(habit.color))
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun StatBigCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(shape = MaterialTheme.shapes.medium, modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ConsistencyRow(label: String, percent: Int, accentColor: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text("$percent%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
        Box(modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            if (percent > 0) {
                Box(modifier = Modifier.fillMaxWidth((percent / 100f).coerceIn(0f, 1f)).height(9.dp).clip(RoundedCornerShape(50)).background(Color(accentColor)))
            }
        }
    }
}
