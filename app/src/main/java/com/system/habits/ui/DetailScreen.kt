package com.system.habits.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.system.habits.data.HabitEntity
import com.system.habits.data.ScheduleType
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun DetailScreen(
    habit: HabitEntity,
    completed: Set<LocalDate>,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onToggleDay: (Long, LocalDate, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    transactionsForHabit: List<com.system.habits.data.BalanceTransactionEntity> = emptyList(),
    occurrencesToday: Int = 0,
    onRecordOccurrence: (Long) -> Unit = {},
    onUndoOccurrence: (Long) -> Unit = {},
    valuesByDate: Map<LocalDate, Double> = emptyMap(),
    skippedDays: Set<LocalDate> = emptySet(),
    categoryName: String = "",
    onSetValue: (Long, LocalDate, Double) -> Unit = { _, _, _ -> },
    onSetSkipped: (Long, LocalDate, Boolean) -> Unit = { _, _, _ -> },
    onToggleArchive: (Long, Boolean) -> Unit = { _, _ -> },
    onTogglePaused: (Long, Boolean) -> Unit = { _, _ -> }
) {
    val today = remember { LocalDate.now() }
    var month by remember(habit.id) { mutableStateOf(YearMonth.now()) }
    var menuOpen by remember(habit.id) { mutableStateOf(false) }
    var showDeleteConfirm by remember(habit.id) { mutableStateOf(false) }
    var selectedDate by remember(habit.id) { mutableStateOf(today) }
    var valueDraft by remember(habit.id, selectedDate) { mutableStateOf("") }
    var valueInvalid by remember(habit.id, selectedDate) { mutableStateOf(false) }
    var showYear by remember(habit.id) { mutableStateOf(false) }

    val streaks = computeStreaks(habit, completed, today)
    val percent = completionPercent(habit, completed, today)
    val streakUnit = if (habit.schedule() == ScheduleType.WEEKLY) "weeks" else "days"
    val (weekStart, weekEnd) = weekRange(today)
    val weekDone = completionsInPeriod(completed, weekStart, weekEnd)
    val weekTarget = periodTarget(habit, weekStart, weekEnd)
    val (monthStart, monthEnd) = monthRange(today)
    val monthDone = completionsInPeriod(completed, monthStart, monthEnd)
    val monthTarget = periodTarget(habit, monthStart, monthEnd)

    fun canToggle(date: LocalDate): Boolean =
        !date.isAfter(today) && (isScheduledOn(habit, date) || completed.contains(date))

    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(modifier = Modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Back" }) {
                Text("\u2190", fontSize = 24.sp)
            }
            HabitIconTile(habit.icon, habit.color, size = 44.dp)
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                Text(habit.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    (if (habit.isBad()) "Bad habit · " else "Good habit · ") + scheduleSummary(habit) + if (habit.reminderEnabled) " \u00B7 ${formatMinutes(habit.reminderMinutes)}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (habit.description.isNotBlank()) {
                    Text(habit.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    listOfNotNull(trackSummary(habit), categoryName.takeIf { it.isNotBlank() }, "Paused".takeIf { habit.paused }, "Archived".takeIf { habit.archived }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.semantics { contentDescription = "More options" }) {
                    Text("\u22EE", fontSize = 22.sp)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Edit habit") }, onClick = { menuOpen = false; onEdit(habit.id) })
                    DropdownMenuItem(text = { Text(if (habit.archived) "Restore habit" else "Archive habit") }, onClick = { menuOpen = false; onToggleArchive(habit.id, !habit.archived) })
                    DropdownMenuItem(text = { Text(if (habit.paused) "Resume habit" else "Pause habit") }, onClick = { menuOpen = false; onTogglePaused(habit.id, !habit.paused) })
                    DropdownMenuItem(
                        text = { Text("Delete habit", color = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen = false; showDeleteConfirm = true }
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatMiniCard("Current streak", "${streaks.current} $streakUnit", Modifier.weight(1f))
            StatMiniCard("Best streak", "${streaks.best} $streakUnit", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatMiniCard("Total completions", completed.size.toString(), Modifier.weight(1f))
            StatMiniCard("Completion", "$percent%", Modifier.weight(1f))
        }

        Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ProgressBlock("This week", weekDone, weekTarget, habit.color)
                ProgressBlock("This month", monthDone, monthTarget, habit.color)
            }
        }

        Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (habit.isBad()) "Bad habit scoring" else "Good habit scoring", style = MaterialTheme.typography.titleMedium)
                Text(
                    BalanceLogic.scoringSummary(habit),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val earned = transactionsForHabit.filter { it.points > 0 }.sumOf { it.points }
                val deducted = transactionsForHabit.filter { it.points < 0 }.sumOf { -it.points }
                Text(
                    "Earned ${BalanceLogic.formatSigned(earned)} pts · Deducted ${BalanceLogic.formatSigned(-deducted)} pts from this habit",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (habit.isBad()) {
                    Text(
                        "Occurred today: $occurrencesToday. Tap occurred only when it actually happens — the app never assumes it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        androidx.compose.material3.OutlinedButton(
                            onClick = { onUndoOccurrence(habit.id) },
                            enabled = occurrencesToday > 0,
                            colors = readableDisabledOutlinedButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) { Text("Undo last") }
                        androidx.compose.material3.Button(
                            onClick = { onRecordOccurrence(habit.id) },
                            modifier = Modifier.weight(1f),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) { Text("It occurred (+1)") }
                    }
                    Text(
                        if (doneTodayAvoided(habit, completed, today)) "Marked avoided today — avoidance reward is paid once per eligible period."
                        else "Mark today done (✓ in the calendar below) when you successfully avoid it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        "Points apply to future events only. Editing this habit never rewrites past balance history.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { month = month.minusMonths(1) },
                        modifier = Modifier.semantics { contentDescription = "Previous month" }
                    ) { Text("\u2039", fontSize = 24.sp) }
                    Text(
                        month.format(monthFormatter),
                        style = MaterialTheme.typography.titleSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { month = month.plusMonths(1) },
                        enabled = month < YearMonth.now(),
                        colors = IconButtonDefaults.iconButtonColors(disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                        modifier = Modifier.semantics { contentDescription = "Next month" }
                    ) { Text("\u203A", fontSize = 24.sp) }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("M", "T", "W", "T", "F", "S", "S").forEach { letter ->
                        Text(
                            letter,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                val firstDay = month.atDay(1)
                val blanks = firstDay.dayOfWeek.value - 1
                val cells: List<LocalDate?> = List(blanks) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
                cells.chunked(7).forEach { rowCells ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        rowCells.forEach { date ->
                            if (date == null) {
                                Box(modifier = Modifier.weight(1f).aspectRatio(1f))
                            } else {
                                val isDone = completed.contains(date)
                                val scheduled = isScheduledOn(habit, date)
                                val future = date.isAfter(today)
                                val bg = when {
                                    isDone -> Color(habit.color)
                                    scheduled && !future -> MaterialTheme.colorScheme.surfaceVariant
                                    else -> Color.Transparent
                                }
                                val fg = when {
                                    isDone -> textColorFor(habit.color)
                                    future -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    scheduled -> MaterialTheme.colorScheme.onSurface
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                var cellModifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bg)
                                    .semantics { contentDescription = "$date ${if (isDone) "completed" else if (scheduled) "scheduled" else "not scheduled"}" }
                                if (date == today) {
                                    cellModifier = cellModifier.border(2.dp, Color(habit.color), RoundedCornerShape(10.dp))
                                }
                                if (canToggle(date)) {
                                    cellModifier = cellModifier.clickable { onToggleDay(habit.id, date, !isDone) }
                                }
                                Box(modifier = cellModifier, contentAlignment = Alignment.Center) {
                                    Text(date.dayOfMonth.toString(), fontSize = 13.sp, fontWeight = if (isDone || date == today) FontWeight.Bold else FontWeight.Normal, color = fg)
                                }
                            }
                        }
                        if (rowCells.size < 7) {
                            repeat(7 - rowCells.size) { Box(modifier = Modifier.weight(1f).aspectRatio(1f)) }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LegendItem(Color(habit.color), "Done")
                    LegendItem(MaterialTheme.colorScheme.surfaceVariant, "Scheduled")
                    Text("Outlined = today", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    "Tap a day up to today to complete or undo it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }


        Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Year history", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { showYear = !showYear }) { Text(if (showYear) "Hide year" else "Show year") }
                }
                if (showYear) {
                    Text("Last 52 weeks · tap a day to edit it below", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(modifier = Modifier.horizontalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            val end = today
                            val start = end.minusDays(363)
                            val startMonday = start.minusDays((start.dayOfWeek.value - 1).toLong())
                            for (w in 0 until 52) {
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    for (d in 0 until 7) {
                                        val date = startMonday.plusDays((w * 7 + d).toLong())
                                        if (date.isAfter(today)) { Box(modifier = Modifier.size(11.dp)); continue }
                                        val done = completed.contains(date)
                                        val skipped = skippedDays.contains(date)
                                        val frac = if (habit.isQuantified()) progressFraction(habit, valuesByDate[date] ?: 0.0) else if (done) 1f else 0f
                                        val bg = when {
                                            skipped -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                            done -> Color(habit.color)
                                            frac > 0f -> Color(habit.color).copy(alpha = 0.25f + 0.55f * frac)
                                            isScheduledOn(habit, date, skippedDays.map { it.toEpochDay() }.toSet()) -> MaterialTheme.colorScheme.surfaceVariant
                                            else -> Color.Transparent
                                        }
                                        Box(
                                            modifier = Modifier.size(11.dp).clip(RoundedCornerShape(2.dp)).background(bg)
                                                .then(if (date == selectedDate) Modifier.border(1.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(2.dp)) else Modifier)
                                                .clickable { selectedDate = date; valueDraft = "" }
                                                .semantics { contentDescription = "$date ${if (skipped) "skipped" else if (done) "done" else if (frac > 0f) "partial" else "missed"}" }
                                        )
                                    }
                                }
                            }
                    }
                }
                Text("Selected: $selectedDate", style = MaterialTheme.typography.labelMedium)
                val selDone = completed.contains(selectedDate)
                val selSkipped = skippedDays.contains(selectedDate)
                val selValue = valuesByDate[selectedDate] ?: 0.0
                Text(
                    when { selSkipped -> "Skipped this day (does not break streaks or earn a missed penalty)"; selDone && habit.isQuantified() -> "${formatValue(selValue)}${if (habit.unit.isNotBlank()) " " + habit.unit else ""} — target met"; selDone -> "Done"; habit.isQuantified() -> "${formatValue(selValue)}${if (habit.unit.isNotBlank()) " " + habit.unit else ""} — target ${formatValue(habit.targetValue)}"; else -> "Not done" },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (habit.isQuantified()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.OutlinedTextField(value = valueDraft, onValueChange = { valueDraft = it; valueInvalid = false }, label = { Text("Value ${habit.unit}") }, singleLine = true, modifier = Modifier.weight(1f))
                        TextButton(onClick = { val parsed = valueDraft.toDoubleOrNull(); if (parsed != null && parsed.isFinite() && parsed >= 0.0) { onSetValue(habit.id, selectedDate, parsed); valueDraft = ""; valueInvalid = false } else { valueInvalid = true } }) { Text("Save") }
                    }
                    if (valueInvalid) { Text("Enter a number of 0 or more.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { val step = if (habit.track() == com.system.habits.data.TrackType.COUNT) 1.0 else 0.5; onSetValue(habit.id, selectedDate, (selValue + step).coerceAtLeast(0.0)) }) { Text("+1 step") }
                        TextButton(onClick = { onSetValue(habit.id, selectedDate, habit.targetValue) }) { Text("Mark target met") }
                    }
                } else {
                    TextButton(onClick = { onToggleDay(habit.id, selectedDate, !selDone) }) { Text(if (selDone) "Undo done for this day" else "Mark done for this day") }
                }
                TextButton(onClick = { onSetSkipped(habit.id, selectedDate, !selSkipped) }) { Text(if (selSkipped) "Unskip this day" else "Skip this day") }
                val milestones = streakMilestones(streaks.best)
                if (milestones.isNotEmpty()) {
                    Text("Streak milestones reached: " + milestones.joinToString(", ") { "$it ${if (habit.schedule() == ScheduleType.WEEKLY) "weeks" else "days"}" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (habit.isQuantified()) {
                    val last30 = (29 downTo 0).map { today.minusDays(it.toLong()) }
                    val total30 = last30.sumOf { valuesByDate[it] ?: 0.0 }
                    Text("Last 30 days total: ${formatValue(total30)}${if (habit.unit.isNotBlank()) " " + habit.unit else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        SectionHeader("Recent history")
        val recent = scheduledDays(habit, createdDate(habit), today).takeLast(10).reversed()
        if (recent.isEmpty()) {
            Text("No scheduled days yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)) {
                Column {
                    recent.forEachIndexed { index, date ->
                        val isDone = completed.contains(date) && !skippedDays.contains(date)
                        val isSkipped = skippedDays.contains(date)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { if (!habit.isQuantified()) onToggleDay(habit.id, date, !isDone) }
                                .padding(horizontal = 16.dp, vertical = 13.dp)
                                .semantics { contentDescription = "${date.format(shortDateFormatter)} ${if (isDone) "completed" else "missed"}. Tap to change." },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(date.format(fullDateFormatter), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Surface(shape = RoundedCornerShape(50), color = if (isDone) Color(habit.color) else MaterialTheme.colorScheme.surfaceVariant) {
                                Text(
                                    if (isSkipped) "Skipped" else if (isDone) (if (habit.isBad()) "Avoided" else "Done") else "Missed",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isDone) textColorFor(habit.color) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (index < recent.lastIndex) {
                            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)))
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${habit.name}?") },
            text = { Text("This permanently deletes the habit and its history.") },
            confirmButton = {
                TextButton(onClick = { showDeleteConfirm = false; onDelete(habit.id) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun StatMiniCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.medium, modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineSmall)
        }
    }
}

@Composable
private fun ProgressBlock(label: String, done: Int, target: Int, color: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("$done/$target", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val fraction = if (target <= 0) 0f else (done.toFloat() / target.toFloat()).coerceIn(0f, 1f)
        Box(
            modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            if (fraction > 0f) {
                Box(modifier = Modifier.fillMaxWidth(fraction).height(10.dp).clip(RoundedCornerShape(50)).background(Color(color)))
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}


private fun doneTodayAvoided(
    habit: HabitEntity,
    completed: Set<LocalDate>,
    today: LocalDate
): Boolean = completed.contains(today)
