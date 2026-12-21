package com.system.habits.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.system.habits.data.HabitEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

enum class OverviewPeriod { DAY, WEEK, MONTH }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverviewScreen(
    habits: List<HabitEntity>,
    completionsByHabit: Map<Long, Set<LocalDate>>,
    onOpen: (Long) -> Unit,
    onToggleDay: (Long, LocalDate, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val today = remember { LocalDate.now() }
    var selectedDate by remember { mutableStateOf(today) }
    var period by remember { mutableStateOf(OverviewPeriod.DAY) }
    var showDatePicker by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Overview", style = MaterialTheme.typography.headlineSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = {
                    selectedDate = when (period) {
                        OverviewPeriod.DAY -> selectedDate.minusDays(1)
                        OverviewPeriod.WEEK -> selectedDate.minusWeeks(1)
                        OverviewPeriod.MONTH -> selectedDate.minusMonths(1)
                    }
                },
                modifier = Modifier.semantics { contentDescription = "Previous ${period.name.lowercase()}" }
            ) { Text("\u2039", fontSize = 28.sp) }
            Column(
                modifier = Modifier.weight(1f).clickable { showDatePicker = true }.semantics { contentDescription = "Choose date" },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(selectedDate.format(fullDateFormatter), style = MaterialTheme.typography.titleSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text("Tap to pick a date", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(
                onClick = {
                    selectedDate = when (period) {
                        OverviewPeriod.DAY -> selectedDate.plusDays(1)
                        OverviewPeriod.WEEK -> selectedDate.plusWeeks(1)
                        OverviewPeriod.MONTH -> selectedDate.plusMonths(1)
                    }
                },
                modifier = Modifier.semantics { contentDescription = "Next ${period.name.lowercase()}" }
            ) { Text("\u203A", fontSize = 28.sp) }
        }
        if (selectedDate != today) {
            TextButton(onClick = { selectedDate = today }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Back to today")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            OverviewPeriod.entries.forEach { p ->
                val selected = period == p
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    modifier = Modifier.weight(1f).clickable { period = p }.semantics { contentDescription = "${p.name.lowercase()} view" }
                ) {
                    Text(
                        p.name.lowercase().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(vertical = 9.dp)
                    )
                }
            }
        }

        if (habits.isEmpty()) {
            EmptyState(
                glyph = "\u25CE",
                title = "Nothing to overview yet",
                message = "Add a habit on the Home tab and its day, week and month progress will appear here."
            )
        } else {
            when (period) {
                OverviewPeriod.DAY -> {
                    val completedCount = habits.count { (completionsByHabit[it.id] ?: emptySet()).contains(selectedDate) }
                    val scheduledCount = habits.count { isScheduledOn(it, selectedDate) && !createdDate(it).isAfter(selectedDate) }
                    Text(
                        "$completedCount of $scheduledCount scheduled completed",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    habits.forEach { habit ->
                        val completedSet = completionsByHabit[habit.id] ?: emptySet()
                        val isDone = completedSet.contains(selectedDate)
                        val scheduled = isScheduledOn(habit, selectedDate) && !createdDate(habit).isAfter(selectedDate)
                        val canToggle = !selectedDate.isAfter(today) && (scheduled || isDone)
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onOpen(habit.id) }.padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HabitIconTile(habit.icon, habit.color, size = 42.dp)
                            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(habit.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    (if (habit.isBad()) "Bad habit · " else "Good habit · ") + scheduleSummary(habit),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val chipText = when {
                                isDone -> if (habit.isBad()) "Avoided" else "Done"
                                !scheduled -> "Rest"
                                selectedDate.isAfter(today) -> "Upcoming"
                                else -> "Pending"
                            }
                            Surface(shape = RoundedCornerShape(50), color = if (isDone) Color(habit.color) else MaterialTheme.colorScheme.surfaceVariant) {
                                Text(
                                    chipText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isDone) textColorFor(habit.color) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            if (canToggle) {
                                Box(
                                    modifier = Modifier
                                        .padding(start = 10.dp)
                                        .clip(RoundedCornerShape(50))
                                        .then(if (isDone) Modifier.background(Color(habit.color)) else Modifier.border(2.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(50)))
                                        .clickable { onToggleDay(habit.id, selectedDate, !isDone) }
                                        .semantics { contentDescription = if (isDone) "Undo ${habit.name} on $selectedDate" else "Complete ${habit.name} on $selectedDate" }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("\u2713", fontWeight = FontWeight.Bold, color = if (isDone) textColorFor(habit.color) else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                OverviewPeriod.WEEK, OverviewPeriod.MONTH -> {
                    val (from, to) = if (period == OverviewPeriod.WEEK) weekRange(selectedDate) else monthRange(selectedDate)
                    val label = if (period == OverviewPeriod.WEEK) "this week" else "this month"
                    habits.forEach { habit ->
                        val completedSet = completionsByHabit[habit.id] ?: emptySet()
                        val effectiveFrom = maxOf(from, createdDate(habit))
                        val effectiveTo = minOf(to, today)
                        val doneCount = if (effectiveTo.isBefore(effectiveFrom)) 0 else completionsInPeriod(completedSet, effectiveFrom, effectiveTo)
                        val target = if (effectiveTo.isBefore(effectiveFrom)) 0 else periodTarget(habit, effectiveFrom, effectiveTo)
                        val fraction = if (target <= 0) 0f else (doneCount.toFloat() / target.toFloat()).coerceIn(0f, 1f)
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface),
                            modifier = Modifier.fillMaxWidth().clickable { onOpen(habit.id) }
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    HabitIconTile(habit.icon, habit.color, size = 38.dp)
                                    Text(habit.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).padding(start = 10.dp))
                                    Text("$doneCount/$target $label", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Box(modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                                    if (fraction > 0f) Box(modifier = Modifier.fillMaxWidth(fraction).height(9.dp).clip(RoundedCornerShape(50)).background(Color(habit.color)))
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) {
                        selectedDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
