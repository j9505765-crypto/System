package com.system.habits.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.system.habits.data.CompletionEntity
import com.system.habits.data.HabitEntity
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun CalendarScreen(
    habits: List<HabitEntity>,
    completions: List<CompletionEntity>,
    notes: Map<Long, String>,
    onToggleDay: (Long, LocalDate, Boolean) -> Unit,
    onSetValue: (Long, LocalDate, Double) -> Unit,
    onSetSkipped: (Long, LocalDate, Boolean) -> Unit,
    onSaveNote: (LocalDate, String) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null
) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selected by remember { mutableStateOf(LocalDate.now()) }
    var noteDraft by remember(selected) { mutableStateOf(notes[selected.toEpochDay()] ?: "") }
    var valueDraft by remember { mutableStateOf("") }
    var valueInvalid by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val active = habits.filter { !it.archived }
    val doneByHabitDay = remember(completions) {
        completions.filter { !it.isSkipped() }.associateBy { it.habitId to it.epochDay }
    }
    val skippedSet = remember(completions) { completions.filter { it.isSkipped() }.map { it.habitId to it.epochDay }.toSet() }

    Column(modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        onBack?.let { back -> TextButton(onClick = back) { Text("\u2190  Back to habits") } }
        Text("Calendar", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { month = month.minusYears(1) }) { Text("« Year") }
            TextButton(onClick = { month = month.minusMonths(1) }) { Text("‹ Month") }
            TextButton(onClick = { month = month.plusMonths(1) }, enabled = month < YearMonth.now(), colors = readableDisabledTextButtonColors()) { Text("Month ›") }
            TextButton(onClick = { month = month.plusYears(1) }, enabled = month.year < today.year, colors = readableDisabledTextButtonColors()) { Text("Year »") }
        }
        Text(month.format(monthFormatter), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach { Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        val first = month.atDay(1)
        val leading = first.dayOfWeek.value - 1
        val daysInMonth = month.lengthOfMonth()
        val cells = leading + daysInMonth
        val rows = (cells + 6) / 7
        for (r in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in 0 until 7) {
                    val idx = r * 7 + c
                    val dayNum = idx - leading + 1
                    if (dayNum in 1..daysInMonth) {
                        val date = month.atDay(dayNum)
                        val scheduled = active.filter { isScheduledOn(it, date) }
                        val doneCount = scheduled.count { doneByHabitDay.containsKey(it.id to date.toEpochDay()) }
                        val skippedCount = scheduled.count { skippedSet.contains(it.id to date.toEpochDay()) }
                        val bg = when {
                            date == selected -> MaterialTheme.colorScheme.primaryContainer
                            date == today -> MaterialTheme.colorScheme.surfaceVariant
                            scheduled.isEmpty() -> Color.Transparent
                            doneCount == scheduled.size -> Color(0xFF4CAF50).copy(alpha = 0.35f)
                            doneCount > 0 -> Color(0xFFFFC107).copy(alpha = 0.35f)
                            else -> Color.Transparent
                        }
                        Box(
                            modifier = Modifier.weight(1f).aspectRatio(1f).clip(MaterialTheme.shapes.small).background(bg)
                                .border(if (date == today) 1.dp else 0.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                                .clickable { selected = date; noteDraft = notes[date.toEpochDay()] ?: ""; valueDraft = "" }
                                .semantics { contentDescription = "$date, $doneCount of ${scheduled.size} done${if (skippedCount > 0) ", $skippedCount skipped" else ""}" },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                val cellTextColor = if (date.isAfter(today)) MaterialTheme.colorScheme.onSurfaceVariant else textColorForBlended(bg, MaterialTheme.colorScheme.background)
                                Text(dayNum.toString(), style = MaterialTheme.typography.bodySmall, fontWeight = if (date == today) FontWeight.Bold else FontWeight.Normal, color = cellTextColor, maxLines = 1, softWrap = false)
                                if (scheduled.isNotEmpty()) Text("$doneCount/${scheduled.size}", fontSize = 10.sp, color = cellTextColor, maxLines = 1, softWrap = false)
                                if (notes.containsKey(date.toEpochDay())) Text("•", fontSize = 10.sp, color = if (date.isAfter(today)) MaterialTheme.colorScheme.primary else cellTextColor)
                            }
                        }
                    } else {
                        Box(modifier = Modifier.weight(1f).aspectRatio(1f))
                    }
                }
            }
        }
        Text("Green = all done · Amber = some done · Tap any date to view and correct it. • = note saved.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(selected.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                if (selected.isAfter(today)) Text("Future date — habits can't be marked yet. Notes can still be saved.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val dayHabits = active.filter { isScheduledOn(it, selected) || doneByHabitDay.containsKey(it.id to selected.toEpochDay()) }
                if (dayHabits.isEmpty()) {
                    Text("No habits scheduled on this day.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                dayHabits.forEach { habit ->
                    val row = doneByHabitDay[habit.id to selected.toEpochDay()]
                    val done = row != null
                    val skipped = skippedSet.contains(habit.id to selected.toEpochDay())
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            HabitIconTile(habit.icon, habit.color, size = 36.dp)
                            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(habit.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(when { skipped -> "Skipped"; done && habit.isQuantified() -> "${formatValue(row.value)}${if (habit.unit.isNotBlank()) " " + habit.unit else ""}"; done -> "Done"; else -> trackSummary(habit) },
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (habit.isQuantified()) {
                                TextButton(onClick = { valueDraft = (row?.value ?: 0.0).toString() }, enabled = !selected.isAfter(today), colors = readableDisabledTextButtonColors()) { Text("Set value") }
                            } else if (!habit.isBad()) {
                                FilterChip(selected = done, onClick = { onToggleDay(habit.id, selected, !done) }, enabled = !selected.isAfter(today), colors = FilterChipDefaults.filterChipColors(disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant, selectedLabelColor = MaterialTheme.colorScheme.onSurface, disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant, disabledSelectedContainerColor = MaterialTheme.colorScheme.surfaceVariant), label = { Text(if (done) "Done ✓" else "Mark done") })
                            } else {
                                FilterChip(selected = done, onClick = { onToggleDay(habit.id, selected, !done) }, enabled = !selected.isAfter(today), colors = FilterChipDefaults.filterChipColors(disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant, selectedLabelColor = MaterialTheme.colorScheme.onSurface, disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant, disabledSelectedContainerColor = MaterialTheme.colorScheme.surfaceVariant), label = { Text(if (done) "Avoided ✓" else "Mark avoided") })
                            }
                        }
                        if (habit.isQuantified() && valueDraft.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(value = valueDraft, onValueChange = { valueDraft = it; valueInvalid = false }, label = { Text("Value ${habit.unit}") }, singleLine = true, modifier = Modifier.weight(1f))
                                TextButton(onClick = {
                                    val parsed = valueDraft.toDoubleOrNull()
                                    if (parsed != null && parsed.isFinite() && parsed >= 0.0) { onSetValue(habit.id, selected, parsed); valueDraft = ""; valueInvalid = false } else { valueInvalid = true }
                                }, enabled = !selected.isAfter(today), colors = readableDisabledTextButtonColors()) { Text("Save") }
                            }
                            if (valueInvalid) { Text("Enter a number of 0 or more.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onSetSkipped(habit.id, selected, !skipped) }, enabled = !selected.isAfter(today), colors = readableDisabledTextButtonColors()) { Text(if (skipped) "Unskip" else "Skip this day") }
                            if (done && habit.isQuantified()) {
                                Text("Target ${formatValue(habit.targetValue)}${if (habit.unit.isNotBlank()) " " + habit.unit else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it },
                    label = { Text("Note for this date") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = { onSaveNote(selected, noteDraft) }, modifier = Modifier.fillMaxWidth()) { Text("Save note") }
            }
        }
    }
}
