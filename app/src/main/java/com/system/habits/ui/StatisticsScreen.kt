package com.system.habits.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.system.habits.data.BalanceTransactionEntity
import com.system.habits.data.CategoryEntity
import com.system.habits.data.CompletionEntity
import com.system.habits.data.DisciplineCycleEntity
import com.system.habits.data.DisciplineFailureEntity
import com.system.habits.data.DisciplineLevelEventEntity
import com.system.habits.data.HabitEntity
import com.system.habits.data.HabitEventEntity
import com.system.habits.data.RecoveryTaskEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun statsDateFromPicker(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(
    habits: List<HabitEntity>, completions: List<CompletionEntity>, events: List<HabitEventEntity>,
    transactions: List<BalanceTransactionEntity>, categories: List<CategoryEntity>,
    cycles: List<DisciplineCycleEntity>, failures: List<DisciplineFailureEntity>, levels: List<DisciplineLevelEventEntity>, recoveryTasks: List<RecoveryTaskEntity>,
    accentColor: Int, onOpenHabit: (Long) -> Unit, onOpenBalance: () -> Unit,
    onSetActualMinutes: (Long, LocalDate, Int?) -> Unit, modifier: Modifier = Modifier
) {
    val today = LocalDate.now()
    var selectedEpoch by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    val selected = LocalDate.ofEpochDay(selectedEpoch)
    var period by rememberSaveable { mutableStateOf(StatisticsAnalytics.Period.WEEK) }
    var showCalendar by remember { mutableStateOf(false) }
    val result = remember(habits, completions, events, transactions, categories, cycles, failures, levels, recoveryTasks, selectedEpoch, period) {
        StatisticsAnalytics.calculate(habits, completions, events, transactions, categories, cycles, failures, levels, recoveryTasks, selected, period)
    }
    val actualInputs = remember(selectedEpoch, completions) { mutableStateMapOf<Long, String>().apply {
        completions.filter { it.epochDay == selectedEpoch && it.status == "DONE" }.forEach { put(it.habitId, it.actualMinutes?.toString() ?: "") }
    } }
    val zone = ZoneOffset.UTC
    val dateLabel = selected.format(DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", Locale.getDefault()))
    val periodPoints = remember(transactions, selectedEpoch, period) {
        val from = result.period.from.toEpochDay(); val to = result.period.to.toEpochDay()
        transactions.filter { it.epochDay in from..to }.sumOf { it.points }
    }
    val allBalance = remember(transactions) { transactions.sumOf { it.points } }

    Column(modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Statistics", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text("Your activity, analyzed from saved records", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { selectedEpoch-- }, modifier = Modifier.weight(0.75f)) { Text("‹ Previous") }
                    Column(Modifier.weight(1.6f).clickable { showCalendar = true }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(dateLabel, fontWeight = FontWeight.Medium)
                        Text("Tap to choose date", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = { selectedEpoch = minOf(today.toEpochDay(), selectedEpoch + 1) }, modifier = Modifier.weight(0.75f), enabled = selected < today) { Text("Next ›") }
                }
                OutlinedButton(onClick = { selectedEpoch = today.toEpochDay() }, modifier = Modifier.fillMaxWidth(), enabled = selected != today) { Text("Today") }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatisticsAnalytics.Period.entries.forEach { p -> FilterChip(selected = period == p, onClick = { period = p }, label = { Text(p.label) }) }
                }
            }
        }

        SectionCard("Daily overview", "${result.daily.completionPercent?.let { "$it% complete" } ?: "No eligible tasks"} · ${result.daily.completed}/${result.daily.eligible} scheduled · ${result.daily.missed} missed") {
            MetricLine("Focus time recorded", result.daily.completedMinutes?.let(StatisticsAnalytics::formatDuration) ?: "Unrecorded")
            MetricLine("Recorded planned duration", result.daily.plannedMinutes?.let(StatisticsAnalytics::formatDuration) ?: "Unrecorded")
            MetricLine("Scheduled durations unrecorded", result.daily.unrecordedPlanned.toString())
            MetricLine("Remaining scheduled duration", result.daily.remainingScheduledMinutes?.let(StatisticsAnalytics::formatDuration) ?: "Unrecorded")
            MetricLine("Free time", "Unavailable · no configured time window")
            if (result.daily.unrecordedCompleted > 0) Text("${result.daily.unrecordedCompleted} completed task(s) have no duration recorded; they are excluded from focus totals.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        SectionCard("${period.label} performance", "${result.period.from} – ${result.period.to}") {
            MetricLine("Completion", result.period.completionPercent?.let { "$it%" } ?: "Not enough scheduled data")
            MetricLine("Completed / eligible", "${result.period.completed} / ${result.period.eligible}")
            MetricLine("Vs comparable previous period", result.period.completionPointChange?.let { change -> "${if (change >= 0) "+" else ""}$change percentage points" } ?: "Not enough data")
            val dailyChange = if (result.daily.completionPercent != null && result.previousDay.completionPercent != null) result.daily.completionPercent - result.previousDay.completionPercent else null
            MetricLine("Selected day vs previous day", dailyChange?.let { "${result.daily.completionPercent}% vs ${result.previousDay.completionPercent}% · ${if (it >= 0) "+" else ""}$it percentage points" } ?: "Not enough data")
            MetricLine("Average daily completion", result.period.averageDailyCompletionPercent?.let { "$it%" } ?: "No eligible days")
            MetricLine("Best / lowest completion day", "${result.period.bestCompletionDay?.let { "${it.first} · ${it.second}%" } ?: "—"} / ${result.period.lowestCompletionDay?.let { "${it.first} · ${it.second}%" } ?: "—"}")
            MetricLine("Focus time", result.period.completedMinutes?.let(StatisticsAnalytics::formatDuration) ?: "Unrecorded")
            MetricLine("Average focus per recorded day", result.averageDailyFocusMinutes?.let(StatisticsAnalytics::formatDuration) ?: "No recorded durations")
            MetricLine("Best / lowest focus day", "${result.bestFocusDay?.let { "${it.first} · ${StatisticsAnalytics.formatDuration(it.second)}" } ?: "—"} / ${result.lowestFocusDay?.let { "${it.first} · ${StatisticsAnalytics.formatDuration(it.second)}" } ?: "—"}")
            MetricLine("Recorded planned time", result.period.plannedMinutes?.let(StatisticsAnalytics::formatDuration) ?: "Unrecorded")
            MetricLine("Unrecorded planned / actual durations", "${result.period.unrecordedPlanned} / ${result.period.unrecordedCompleted}")
            MetricLine("Focus vs previous comparable period", result.period.focusChangeMinutes?.let { delta -> "${if (delta >= 0) "+" else "−"}${StatisticsAnalytics.formatDuration(kotlin.math.abs(delta))}" } ?: "Not enough recorded durations")
            if (result.weekDays.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text("Daily completion", style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                    result.weekDays.forEach { day ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                            Text(day.completionPercent?.let { "$it%" } ?: "—", style = MaterialTheme.typography.labelSmall)
                            Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp).height((4 + (day.completionPercent ?: 0) * .55f).dp).background(Color(accentColor).copy(alpha = if (day.completionPercent == null) .18f else 1f), RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)))
                            Text(day.date.dayOfWeek.name.take(1), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        SectionCard(if (period == StatisticsAnalytics.Period.YEAR) "Monthly trend" else if (period == StatisticsAnalytics.Period.MONTH) "Daily trend" else "Daily hours", "Completion and recorded focus compared with planned duration") {
            val maxMinutes = result.trend.maxOfOrNull { maxOf(it.plannedMinutes ?: 0, it.completedMinutes ?: 0) }?.coerceAtLeast(1) ?: 1
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).height(126.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                result.trend.forEach { point ->
                    Column(Modifier.width(if (period == StatisticsAnalytics.Period.MONTH) 38.dp else 44.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                        Text(point.completionPercent?.let { "$it%" } ?: "—", style = MaterialTheme.typography.labelSmall)
                        Row(Modifier.fillMaxWidth().height(84.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                            Box(Modifier.width(9.dp).height(((point.completedMinutes ?: 0) * 56f / maxMinutes).coerceAtLeast(if (point.completedMinutes == null) 0f else 2f).dp).background(Color(accentColor), RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
                            Box(Modifier.width(9.dp).height(((point.plannedMinutes ?: 0) * 56f / maxMinutes).coerceAtLeast(if (point.plannedMinutes == null) 0f else 2f).dp).background(MaterialTheme.colorScheme.tertiary.copy(alpha = .75f), RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
                        }
                        Text(point.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(point.completedMinutes?.let(StatisticsAnalytics::formatDuration) ?: "—", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Text("Actual minutes (accent) · planned minutes (tertiary). Durations are exact; missing values are not treated as zero.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        SectionCard("Focus time", "Only saved actual minutes count as completed focus") {
            MetricLine("Completed focus · selected period", result.period.completedMinutes?.let(StatisticsAnalytics::formatDuration) ?: "No actual durations recorded")
            MetricLine("Total recorded focus · all time", result.allTimeCompletedMinutes?.let(StatisticsAnalytics::formatDuration) ?: "No actual durations recorded")
            MetricLine("Scheduled planned time", result.period.plannedMinutes?.let(StatisticsAnalytics::formatDuration) ?: "No planned durations recorded")
            val tracked = completions.count { it.status == "DONE" && it.actualMinutes != null }
            val untracked = completions.count { it.status == "DONE" && it.actualMinutes == null }
            MetricLine("Recorded / unrecorded completions", "$tracked / $untracked (all time)")
            Text("To record a completed task's time, enter minutes below for the selected date. Unknown durations stay blank—not zero.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val selectedDone = completions.filter { it.epochDay == selectedEpoch && it.status == "DONE" }.distinctBy { it.habitId }
            if (selectedDone.isEmpty()) Text("No completed tasks recorded on this date.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            selectedDone.forEach { row ->
                val habit = habits.firstOrNull { it.id == row.habitId }
                if (habit != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(habit.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                Text("Planned: ${habit.plannedMinutes?.let(StatisticsAnalytics::formatDuration) ?: "unrecorded"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            OutlinedTextField(value = actualInputs[habit.id] ?: "", onValueChange = { v -> actualInputs[habit.id] = v.filter(Char::isDigit).take(4) }, label = { Text("Minutes") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(110.dp))
                            TextButton(onClick = {
                                val raw = actualInputs[habit.id].orEmpty()
                                val minutes = raw.toIntOrNull()
                                if (raw.isBlank()) onSetActualMinutes(habit.id, selected, null)
                                else if (minutes != null && minutes in 1..1440) onSetActualMinutes(habit.id, selected, minutes)
                            }) { Text("Save") }
                        }
                        if (!actualInputs[habit.id].isNullOrBlank() && (actualInputs[habit.id]?.toIntOrNull()?.let { it !in 1..1440 } != false)) Text("Enter 1–1440 minutes, or clear the field for unknown.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        SectionCard("Categories", "Distribution from scheduled habits and logged durations") {
            if (result.categories.isEmpty()) Text("No category activity yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            result.categories.forEach { c ->
                Text(c.name, style = MaterialTheme.typography.titleSmall)
                MetricLine("Planned / completed time", "${c.plannedMinutes?.let(StatisticsAnalytics::formatDuration) ?: "Unrecorded"} / ${c.completedMinutes?.let(StatisticsAnalytics::formatDuration) ?: "Unrecorded"}")
                MetricLine("Planned / actual time share", "${c.plannedTimeSharePercent?.let { "$it%" } ?: "Not enough planned data"} / ${c.actualTimeSharePercent?.let { "$it%" } ?: "Not enough duration data"}")
                MetricLine("Unrecorded planned / completed durations", "${c.unrecordedPlannedTasks} / ${c.unrecordedCompletedTasks}")
                MetricLine("Trend vs comparable period", c.trendPointChange?.let { "${if (it >= 0) "+" else ""}$it percentage points" } ?: "Not enough data")
                MetricLine("Completion · completed tasks", "${c.completionPercent?.let { "$it%" } ?: "No eligible tasks"} · ${c.completedTasks}/${c.eligibleTasks}")
            }
        }

        SectionCard("Activities", "Ranked by recorded actual time, then planned time") {
            if (result.tasks.isEmpty()) Text("No activities available.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            result.tasks.take(12).forEach { t ->
                Column(Modifier.fillMaxWidth().clickable { onOpenHabit(t.id) }.padding(vertical = 4.dp)) {
                    Text(t.name, style = MaterialTheme.typography.titleSmall)
                    MetricLine("Planned / actual", "${t.plannedMinutes?.let(StatisticsAnalytics::formatDuration) ?: "Unrecorded"} / ${t.actualMinutes?.let(StatisticsAnalytics::formatDuration) ?: "Unrecorded"}")
                    MetricLine("Average recorded time", t.averageActualMinutes?.let(StatisticsAnalytics::formatDuration) ?: "Unrecorded")
                    MetricLine("Unrecorded planned / actual", "${t.unrecordedPlannedScheduled} / ${t.unrecordedActualCompletions}")
                    Text("${t.completionPercent?.let { "$it% completion" } ?: "No eligible schedule"} · ${t.completed}/${t.eligible} completed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Trend vs prior comparable period: ${t.trendPointChange?.let { "${if (it >= 0) "+" else ""}$it percentage points" } ?: "insufficient data"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        SectionCard("Bad habits", "Recorded occurrences only · no assumed events") {
            MetricLine("Occurrences", "${result.badHabitOccurrences} this period · ${result.badHabitOccurrences7} this week · ${result.badHabitOccurrencesMonth} this month")
            result.badHabits.forEach { b ->
                Text("${b.name} · ${b.occurrences} recorded", style = MaterialTheme.typography.titleSmall)
                MetricLine("Prior comparable period occurrences / change", "${b.previousOccurrences} / ${b.trend?.let { if (it >= 0) "+$it" else it.toString() } ?: "Not enough history"}")
                MetricLine("Recorded point loss", BalanceLogic.formatPoints(b.pointLoss))
                MetricLine("Avoidance on eligible schedule", b.avoidancePercent?.let { "$it%" } ?: "Not enough scheduled data")
            }
        }

        SectionCard("Discipline & recovery", "Read from the existing discipline records") {
            MetricLine("Current level", result.discipline.currentLevel.takeIf { it > 0 }?.toString() ?: "No level activated")
            MetricLine("Seven-day schedule consistency", result.discipline.performanceScore?.let { "$it%" } ?: "Not enough eligible data")
            MetricLine("Vs previous seven days", result.discipline.previousPerformanceScore?.let { before -> result.discipline.performanceScore?.let { now -> "${if (now-before >= 0) "+" else ""}${now-before} percentage points" } } ?: "Not enough eligible data")
            MetricLine("Rolling seven-day failures", result.discipline.rollingFailures.toString())
            MetricLine("Punishment levels / points", "${result.discipline.activatedLevels} / ${BalanceLogic.formatPoints(result.discipline.punishmentPoints)}")
            MetricLine("Recovery challenges", "${result.discipline.completedRecovery}/${result.discipline.totalRecovery} completed")
            Text("No stored discipline-score history is available; only the protocol's current saved records are shown.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        SectionCard("Balance & points", "Transaction ledger · current balance ${BalanceLogic.formatSigned(allBalance)} points") {
            MetricLine("This period net", BalanceLogic.formatSigned(periodPoints))
            MetricLine("This period earned / lost", "${BalanceLogic.formatPoints(result.points.earned)} / ${BalanceLogic.formatPoints(result.points.lost)}")
            MetricLine("All-time earned / lost / net", "${BalanceLogic.formatPoints(result.points.allTimeEarned)} / ${BalanceLogic.formatPoints(result.points.allTimeLost)} / ${BalanceLogic.formatSigned(result.points.allTimeNet)}")
            MetricLine("Punishment deductions · this period", BalanceLogic.formatPoints(result.points.punishmentLoss))
            result.points.topEarners.forEach { (name, points) -> MetricLine("Earned · $name", BalanceLogic.formatPoints(points)) }
            result.points.topLosses.forEach { (name, points) -> MetricLine("Lost · $name", BalanceLogic.formatPoints(points)) }
            result.points.byDay.toList().sortedByDescending { it.first }.take(7).sortedBy { it.first }.forEach { (day, change) -> MetricLine("${day.dayOfWeek.name.take(3)} ${day.dayOfMonth}", BalanceLogic.formatSigned(change)) }
            Text("All values are summed from saved transactions.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onOpenBalance) { Text("Open Balance ledger") }
        }

        SectionCard("Evidence-based insights", "Generated locally from available records") {
            result.insights.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
            if (!result.freeTimeAvailable) Text("Free-time and productivity-window metrics are unavailable because no configured time window is stored.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (showCalendar) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = selected.atStartOfDay(zone).toInstant().toEpochMilli())
        DatePickerDialog(onDismissRequest = { showCalendar = false }, confirmButton = {
            TextButton(onClick = { picker.selectedDateMillis?.let { selectedEpoch = minOf(today.toEpochDay(), statsDateFromPicker(it).toEpochDay()) }; showCalendar = false }) { Text("Select") }
        }, dismissButton = { TextButton(onClick = { showCalendar = false }) { Text("Cancel") } }) { DatePicker(state = picker) }
    }
}

@Composable
private fun SectionCard(title: String, subtitle: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = MaterialTheme.shapes.large) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

@Composable
private fun MetricLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
