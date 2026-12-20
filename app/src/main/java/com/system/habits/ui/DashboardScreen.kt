package com.system.habits.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import com.system.habits.data.AppPrefs
import com.system.habits.data.BalanceTransactionEntity
import com.system.habits.data.CompletionEntity
import com.system.habits.data.DashboardLayout
import com.system.habits.data.HabitEntity
import java.time.LocalDate

@Composable
fun DashboardScreen(
    habits: List<HabitEntity>,
    completionsByHabit: Map<Long, Set<LocalDate>>,
    transactions: List<BalanceTransactionEntity>,
    prefs: AppPrefs,
    balance: Long,
    onOpenBalance: () -> Unit,
    onOpenHabit: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val today = remember { LocalDate.now() }
    val active = habits.filter { !it.archived }
    val scheduledToday = active.filter { isScheduledOn(it, today) }
    val completedToday = scheduledToday.count { (completionsByHabit[it.id] ?: emptySet()).contains(today) }
    val pendingToday = scheduledToday.size - completedToday
    val todayPct = if (scheduledToday.isEmpty()) 0 else ((completedToday * 100.0) / scheduledToday.size).toInt()
    val earnedToday = transactions.filter { it.epochDay == today.toEpochDay() && it.points > 0 }.sumOf { it.points }
    val deductedToday = transactions.filter { it.epochDay == today.toEpochDay() && it.points < 0 }.sumOf { -it.points }
    val netToday = earnedToday - deductedToday
    val (weekStart, weekEnd) = weekRange(today)
    val (monthStart, monthEnd) = monthRange(today)
    val weekPct = periodPercent(active, completionsByHabit, weekStart, weekEnd)
    val monthPct = periodPercent(active, completionsByHabit, monthStart, monthEnd)
    val compact = prefs.dashboardLayout == DashboardLayout.COMPACT
    val order = prefs.dashboardOrder.split(",").map { it.trim() }.filter { it in listOf("today", "balance", "progress") }
    val sections = (order + listOf("today", "balance", "progress")).distinct()

    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp)
    ) {
        Text("Dashboard", style = MaterialTheme.typography.headlineSmall)
        Text("${prefs.dashboardLayout.name.lowercase().replaceFirstChar { it.titlecase() }} layout · reorder and show/hide cards in Settings", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        sections.forEach { section ->
            when (section) {
                "today" -> if (prefs.showTodayCard) {
                    DashCard(title = "Today") {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            DashStat("Scheduled", scheduledToday.size.toString(), Modifier.weight(1f))
                            DashStat("Completed", completedToday.toString(), Modifier.weight(1f))
                            DashStat("Pending", pendingToday.toString(), Modifier.weight(1f))
                        }
                        if (!compact) {
                            ProgressBar(todayPct, MaterialTheme.colorScheme.primary)
                            Text("$todayPct% of today's habits done", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Text("$todayPct% done today", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                "balance" -> if (prefs.showBalanceCard) {
                    Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth().clickable { onOpenBalance() }) {
                        Column(modifier = Modifier.padding(if (compact) 12.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Balance", style = MaterialTheme.typography.titleSmall)
                            Text(BalanceLogic.formatSigned(balance) + " points", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                                color = if (balance < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                DashStat("Earned today", "+${BalanceLogic.formatPoints(earnedToday)}", Modifier.weight(1f))
                                DashStat("Deducted today", "-${BalanceLogic.formatPoints(deductedToday)}", Modifier.weight(1f))
                                DashStat("Net today", BalanceLogic.formatSigned(netToday), Modifier.weight(1f))
                            }
                            if (!compact) {
                                Text("Recent transactions", style = MaterialTheme.typography.labelMedium)
                                if (transactions.isEmpty()) Text("No transactions yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                transactions.take(4).forEach { tx ->
                                    Text("${tx.description} · ${BalanceLogic.formatSigned(tx.points)}", style = MaterialTheme.typography.bodySmall,
                                        color = if (tx.points < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text("Tap for full Balance history", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                "progress" -> if (prefs.showProgressCard) {
                    DashCard(title = "Progress") {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            DashStat("This week", "$weekPct%", Modifier.weight(1f))
                            DashStat("This month", "$monthPct%", Modifier.weight(1f))
                        }
                        if (!compact) {
                            ProgressBar(weekPct, MaterialTheme.colorScheme.primary)
                            val top = active.map { it to completionPercent(it, completionsByHabit[it.id] ?: emptySet(), today) }.sortedByDescending { it.second }.take(3)
                            if (top.isNotEmpty()) {
                                Text("Top habits", style = MaterialTheme.typography.labelMedium)
                                top.forEach { (habit, pct) ->
                                    Row(modifier = Modifier.fillMaxWidth().clickable { onOpenHabit(habit.id) }, verticalAlignment = Alignment.CenterVertically) {
                                        Text(habit.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                        Text("$pct%", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            val streakBest = active.maxOfOrNull { computeStreaks(it, completionsByHabit[it.id] ?: emptySet(), today).best } ?: 0
                            val streakCur = active.maxOfOrNull { computeStreaks(it, completionsByHabit[it.id] ?: emptySet(), today).current } ?: 0
                            Text("Best streak $streakBest · Current streak $streakCur", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        if (prefs.dashboardLayout == DashboardLayout.SPLIT) {
            Text("Split layout keeps sections short so the whole dashboard fits without long scrolling.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun periodPercent(habits: List<HabitEntity>, done: Map<Long, Set<LocalDate>>, from: LocalDate, to: LocalDate): Int {
    var scheduled = 0; var completed = 0
    habits.forEach { habit ->
        val days = scheduledDays(habit, maxOf(from, effectiveStart(habit)), to)
        scheduled += days.size
        val set = done[habit.id] ?: emptySet()
        completed += days.count { set.contains(it) }
    }
    return if (scheduled == 0) 0 else ((completed * 100.0) / scheduled).toInt()
}

@Composable
private fun DashCard(title: String, content: @Composable () -> Unit) {
    Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            content()
        }
    }
}

@Composable
private fun DashStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ProgressBar(pct: Int, color: Color) {
    Box(modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (pct > 0) Box(modifier = Modifier.fillMaxWidth((pct / 100f).coerceIn(0f, 1f)).height(10.dp).clip(RoundedCornerShape(50)).background(color))
    }
}
