package com.system.habits.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.system.habits.data.HabitEntity
import java.time.LocalDate

enum class StatsPeriod(val label: String) { WEEK("This week"), MONTH("This month"), YEAR("This year"), ALL("All time") }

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
    onOpenBalance: () -> Unit = {},
    valuesByHabitDay: Map<Pair<Long, LocalDate>, Double> = emptyMap(),
    skippedByHabit: Map<Long, Set<LocalDate>> = emptyMap()
) {
    val today = remember { LocalDate.now() }
    var period by remember { mutableStateOf(StatsPeriod.MONTH) }
    val active = habits.filter { !it.archived }
    val overall = remember(habits, completionsByHabit, today) { overallStats(active, completionsByHabit, today) }
    val (pFrom, pTo) = when (period) {
        StatsPeriod.WEEK -> weekRange(today)
        StatsPeriod.MONTH -> monthRange(today)
        StatsPeriod.YEAR -> today.withDayOfYear(1) to today
        StatsPeriod.ALL -> (active.minOfOrNull { effectiveStart(it) } ?: today) to today
    }
    fun pctFor(habit: HabitEntity): Int {
        val days = scheduledDays(habit, maxOf(pFrom, effectiveStart(habit)), pTo, (skippedByHabit[habit.id] ?: emptySet()).map { it.toEpochDay() }.toSet())
        if (days.isEmpty()) return 0
        val done = days.count { (completionsByHabit[habit.id] ?: emptySet()).contains(it) }
        return ((done * 100.0) / days.size).toInt()
    }
    val ranked = active.map { it to pctFor(it) }.sortedByDescending { it.second }
    val best = ranked.firstOrNull()
    val mostMissed = ranked.minByOrNull { it.second }

    Column(modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Statistics", style = MaterialTheme.typography.headlineSmall)
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatsPeriod.entries.forEach { p -> FilterChip(selected = period == p, onClick = { period = p }, label = { Text(p.label) }) }
        }
        if (active.isEmpty()) {
            EmptyState(glyph = "\u2197", title = "No statistics yet", message = "Complete some scheduled days and your consistency, streaks and per-habit progress will show up here.", actionLabel = null, onAction = null)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatBigCard("Completion rate", "${overall.completionPercent}%", Modifier.weight(1f))
                StatBigCard("Total completions", overall.totalCompletions.toString(), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatBigCard("Current streak", overall.currentStreak.toString(), Modifier.weight(1f))
                StatBigCard("Best streak", overall.bestStreak.toString(), Modifier.weight(1f))
            }
            Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface), modifier = Modifier.fillMaxWidth().clickable { onOpenBalance() }) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Balance", style = MaterialTheme.typography.titleSmall)
                    Text(BalanceLogic.formatSigned(balance) + " points", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = if (balance < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                    Text("Earned ${BalanceLogic.formatPoints(totalEarned)} · Deducted ${BalanceLogic.formatPoints(totalDeducted)} · Tap for full history", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Consistency", style = MaterialTheme.typography.titleSmall)
                    ConsistencyRow("Last 7 days", overall.last7Percent, accentColor)
                    ConsistencyRow("Last 30 days", overall.last30Percent, accentColor)
                    ConsistencyRow("${period.label} (${pFrom} to $pTo)", ranked.map { it.second }.averageOrNullInt(), accentColor)
                    if (best != null) Text("Best in ${period.label.lowercase()}: ${best.first.name} (${best.second}%)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (mostMissed != null && active.size > 1) Text("Most missed in ${period.label.lowercase()}: ${mostMissed.first.name} (${mostMissed.second}%)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Last 14 days", style = MaterialTheme.typography.titleSmall)
                    Text("Share of scheduled habits completed each day", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val days = (13 downTo 0).map { today.minusDays(it.toLong()) }
                    Row(modifier = Modifier.fillMaxWidth().height(104.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        days.forEach { day ->
                            val pct = dayPercent(active, completionsByHabit, day)
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                                Box(modifier = Modifier.fillMaxWidth().height((10 + pct * 0.7).dp).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(if (pct > 0) Color(accentColor) else MaterialTheme.colorScheme.surfaceVariant))
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(day.dayOfMonth.toString(), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Completion heatmap (last 12 weeks)", style = MaterialTheme.typography.titleSmall)
                    Text("Darker = more habits completed that day. Skipped days don't count as missed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        val start = today.minusWeeks(12).minusDays((today.dayOfWeek.value - 1).toLong())
                        for (w in 0 until 12) {
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                for (d in 0 until 7) {
                                    val date = start.plusDays((w * 7 + d).toLong())
                                    if (date.isAfter(today)) { Box(modifier = Modifier.weight(1f).height(12.dp)); continue }
                                    val pct = dayPercent(active, completionsByHabit, date)
                                    val bg = when { pct == 0 -> MaterialTheme.colorScheme.surfaceVariant; pct < 50 -> Color(accentColor).copy(alpha = 0.35f); pct < 100 -> Color(accentColor).copy(alpha = 0.65f); else -> Color(accentColor) }
                                    Box(modifier = Modifier.weight(1f).height(12.dp).clip(RoundedCornerShape(2.dp)).background(bg))
                                }
                            }
                        }
                    }
                }
            }
            SectionHeader("Per-habit performance · ${period.label}")
            ranked.forEach { (habit, pct) ->
                val completed = completionsByHabit[habit.id] ?: emptySet()
                val streaks = computeStreaks(habit, completed, today, (skippedByHabit[habit.id] ?: emptySet()).map { it.toEpochDay() }.toSet())
                val valueTotal = valuesByHabitDay.entries.filter { it.key.first == habit.id }.sumOf { it.value }
                Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface), modifier = Modifier.fillMaxWidth().clickable { onOpen(habit.id) }) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            HabitIconTile(habit.icon, habit.color, size = 38.dp)
                            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(habit.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Streak ${streaks.current} · Best ${streaks.best} · ${completed.size} total" + if (habit.isQuantified()) " · ${formatValue(valueTotal)} ${habit.unit} all time" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(trackSummary(habit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("$pct%", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                            if (pct > 0) Box(modifier = Modifier.fillMaxWidth(pct / 100f).height(8.dp).clip(RoundedCornerShape(50)).background(Color(habit.color)))
                        }
                        if (habit.isQuantified()) {
                            // Last 7 days values mini chart
                            val last7 = (6 downTo 0).map { today.minusDays(it.toLong()) }
                            Row(modifier = Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                last7.forEach { day ->
                                    val v = valuesByHabitDay[habit.id to day] ?: 0.0
                                    val frac = progressFraction(habit, v)
                                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                                        Box(modifier = Modifier.fillMaxWidth().height((4 + frac * 34f).dp).clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)).background(Color(habit.color).copy(alpha = if (frac > 0f) 1f else 0.3f)))
                                    }
                                }
                            }
                            Text("Last 7 days vs target ${formatValue(habit.targetValue)} ${habit.unit}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }
}

private fun List<Int>.averageOrNullInt(): Int = if (isEmpty()) 0 else (sum() / size)

@Composable
private fun StatBigCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.medium, modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ConsistencyRow(label: String, percent: Int, accentColor: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row { Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis); Text("$percent%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
        Box(modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            if (percent > 0) Box(modifier = Modifier.fillMaxWidth((percent / 100f).coerceIn(0f, 1f)).height(9.dp).clip(RoundedCornerShape(50)).background(Color(accentColor)))
        }
    }
}
