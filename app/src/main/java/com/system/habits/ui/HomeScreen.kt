package com.system.habits.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import com.system.habits.data.CategoryEntity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.system.habits.data.AppPrefs
import com.system.habits.data.CardDensity
import com.system.habits.data.DefaultSorting
import com.system.habits.data.HabitEntity
import com.system.habits.data.ScheduleType
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    habits: List<HabitEntity>,
    completionsByHabit: Map<Long, Set<LocalDate>>,
    prefs: AppPrefs,
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onToggleToday: (HabitEntity, Boolean) -> Unit,
    onMove: (Long, Int) -> Unit,
    modifier: Modifier = Modifier,
    balance: Long = 0,
    onOpenBalance: () -> Unit = {},
    occurrencesToday: Map<Long, Int> = emptyMap(),
    onRecordOccurrence: (Long) -> Unit = {},
    onUndoOccurrence: (Long) -> Unit = {},
    categories: List<CategoryEntity> = emptyList(),
    valuesByHabitDay: Map<Pair<Long, LocalDate>, Double> = emptyMap(),
    onSetValue: (Long, LocalDate, Double) -> Unit = { _, _, _ -> },
    onArchive: (Long, Boolean) -> Unit = { _, _ -> },
    onAddCategory: (String) -> Unit = {},
    onRenameCategory: (Long, String) -> Unit = { _, _ -> },
    onDeleteCategory: (Long) -> Unit = {}
) {
    val today = remember { LocalDate.now() }
    var deleteCandidate by remember { mutableStateOf<HabitEntity?>(null) }
    var search by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf<Long?>(null) } // null=all, -1=archived
    var showArchived by remember { mutableStateOf(false) }
    var showCategories by remember { mutableStateOf(false) }
    val doneToday = habits.count { (completionsByHabit[it.id] ?: emptySet()).contains(today) }
    val visibleHabits = habits.filter { habit ->
        (!habit.archived || showArchived) &&
        (categoryFilter == null || habit.categoryId == categoryFilter) &&
        (search.isBlank() || habit.name.contains(search, ignoreCase = true) || habit.description.contains(search, ignoreCase = true))
    }
    // Long-press drag reordering (Manual sorting only; other sort modes order
    // by name/progress/streak). Dragging a card swaps sortOrder with neighbours
    // via onMove, so the new order persists in the local database.
    val listState = rememberLazyListState()
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val dragSpacingPx = with(LocalDensity.current) { 12.dp.toPx() }
    val manualSorting = prefs.defaultSorting == DefaultSorting.MANUAL

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("LevelUp", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        if (habits.isEmpty()) "Your daily rhythm, in one place"
                        else "${habits.size} habit${if (habits.size == 1) "" else "s"} \u00B7 $doneToday done today",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                androidx.compose.material3.Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.clickable { onOpenBalance() }
                        .semantics { contentDescription = "Balance ${BalanceLogic.formatPoints(balance)} points. Tap to open balance history." }
                ) {
                    Text(
                        "BALANCE  ${BalanceLogic.formatPoints(balance)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (balance < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
                Spacer(modifier = Modifier.size(8.dp))
                // Purple add button in the header (reference layout): always
                // visible, never floats over habit cards or their check buttons.
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF8F7FF5))
                        .clickable { onAdd() }
                        .semantics { contentDescription = "Add habit" },
                    contentAlignment = Alignment.Center
                ) {
                    Text("+", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
                }
            }
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search habits", maxLines = 1, softWrap = false, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 52.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected = !showArchived && categoryFilter == null, onClick = { showArchived = false; categoryFilter = null }, label = { Text("All", maxLines = 1, softWrap = false) })
                FilterChip(selected = showArchived, onClick = { showArchived = true }, label = { Text("Archived", maxLines = 1, softWrap = false) })
                categories.forEach { cat ->
                    FilterChip(selected = !showArchived && categoryFilter == cat.id, onClick = { showArchived = false; categoryFilter = cat.id }, label = { Text(cat.name, maxLines = 1, softWrap = false) })
                }
                FilterChip(selected = showCategories, onClick = { showCategories = true }, label = { Text("Categories", maxLines = 1, softWrap = false) })
            }
            if (habits.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        glyph = "\u2713",
                        title = "No habits yet",
                        message = "Add your first habit and start building a streak. Everything stays on your phone.",
                        actionLabel = "Add your first habit",
                        onAction = onAdd
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)
                ) {
                    itemsIndexed(visibleHabits, key = { _, habit -> habit.id }) { index, habit ->
                        HabitCard(
                            habit = habit,
                            completed = completionsByHabit[habit.id] ?: emptySet(),
                            today = today,
                            compact = prefs.cardDensity == CardDensity.COMPACT,
                            canMoveUp = index > 0,
                            canMoveDown = index < visibleHabits.lastIndex,
                            onOpen = { onOpen(habit.id) },
                            onEdit = { onEdit(habit.id) },
                            onDelete = { deleteCandidate = habit },
                            onToggleToday = { done -> onToggleToday(habit, done) },
                            onMove = { dir -> onMove(habit.id, dir) },
                            occurrencesToday = occurrencesToday[habit.id] ?: 0,
                            onRecordOccurrence = { onRecordOccurrence(habit.id) },
                            onUndoOccurrence = { onUndoOccurrence(habit.id) },
                            todayValue = valuesByHabitDay[habit.id to today] ?: 0.0,
                            onSetValue = { v -> onSetValue(habit.id, today, v) },
                            onArchive = { onArchive(habit.id, !habit.archived) },
                            categoryName = categories.find { it.id == habit.categoryId }?.name ?: "",
                            showDragHandle = manualSorting && !showArchived && categoryFilter == null && search.isBlank(),
                            isDragging = draggingId == habit.id,
                            dragOffsetPx = if (draggingId == habit.id) dragOffsetY else 0f,
                            onDragStart = { draggingId = habit.id; dragOffsetY = 0f },
                            onDragBy = { dy ->
                                dragOffsetY += dy
                                val itemsInfo = listState.layoutInfo.visibleItemsInfo
                                val info = itemsInfo.find { it.key == habit.id }
                                val currentIndex = visibleHabits.indexOfFirst { it.id == habit.id }
                                if (info != null && currentIndex >= 0) {
                                    val center = info.offset + info.size / 2 + dragOffsetY
                                    if (dragOffsetY > 0f && currentIndex < visibleHabits.lastIndex) {
                                        val nextInfo = itemsInfo.find { it.key == visibleHabits[currentIndex + 1].id }
                                        if (nextInfo != null && center > nextInfo.offset + nextInfo.size / 2) {
                                            onMove(habit.id, 1)
                                            dragOffsetY -= (info.size + dragSpacingPx)
                                        }
                                    } else if (dragOffsetY < 0f && currentIndex > 0) {
                                        val prevInfo = itemsInfo.find { it.key == visibleHabits[currentIndex - 1].id }
                                        if (prevInfo != null && center < prevInfo.offset + prevInfo.size / 2) {
                                            onMove(habit.id, -1)
                                            dragOffsetY += (prevInfo.size + dragSpacingPx)
                                        }
                                    }
                                }
                            },
                            onDragEnd = { draggingId = null; dragOffsetY = 0f }
                        )
                    }
                }
            }
        }
    }

    if (showCategories) {
        var newCat by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCategories = false },
            title = { Text("Categories") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (categories.isEmpty()) Text("No categories yet. Create one like Health, Study or Work.", style = MaterialTheme.typography.bodySmall)
                    categories.forEach { cat ->
                        var renameText by remember(cat.id) { mutableStateOf(cat.name) }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true, label = { Text(cat.name) }, modifier = Modifier.weight(1f))
                            TextButton(onClick = { onRenameCategory(cat.id, renameText) }) { Text("Save") }
                            TextButton(onClick = { onDeleteCategory(cat.id) }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                    OutlinedTextField(value = newCat, onValueChange = { newCat = it }, label = { Text("New category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = { if (newCat.isNotBlank()) { onAddCategory(newCat); newCat = "" } }) { Text("Add category") }
                }
            },
            confirmButton = { TextButton(onClick = { showCategories = false }) { Text("Done") } }
        )
    }

    deleteCandidate?.let { habit ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Delete ${habit.name}?") },
            text = { Text("This permanently deletes the habit and its history.") },
            confirmButton = {
                TextButton(onClick = { onDelete(habit.id); deleteCandidate = null }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun HabitCard(
    habit: HabitEntity,
    completed: Set<LocalDate>,
    today: LocalDate,
    compact: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleToday: (Boolean) -> Unit,
    onMove: (Int) -> Unit,
    occurrencesToday: Int = 0,
    onRecordOccurrence: () -> Unit = {},
    onUndoOccurrence: () -> Unit = {},
    todayValue: Double = 0.0,
    onSetValue: (Double) -> Unit = {},
    onArchive: () -> Unit = {},
    categoryName: String = "",
    showDragHandle: Boolean = false,
    isDragging: Boolean = false,
    dragOffsetPx: Float = 0f,
    onDragStart: () -> Unit = {},
    onDragBy: (Float) -> Unit = {},
    onDragEnd: () -> Unit = {}
) {
    var menuOpen by remember(habit.id) { mutableStateOf(false) }
    val doneToday = completed.contains(today)
    val scheduledToday = isScheduledOn(habit, today)
    val canCompleteToday = scheduledToday || habit.schedule() == ScheduleType.WEEKLY
    val streaks = computeStreaks(habit, completed, today)
    val (weekStart, weekEnd) = weekRange(today)
    val weekCount = completionsInPeriod(completed, weekStart, weekEnd)
    val padding = if (compact) 12.dp else 16.dp

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isDragging) Modifier
                    .offset { IntOffset(0, dragOffsetPx.roundToInt()) }
                    .zIndex(1f)
                    .graphicsLayer { shadowElevation = 12.dp.toPx() }
                else Modifier
            )
            .clickable { onOpen() },
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)
    ) {
        Column(modifier = Modifier.padding(padding)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HabitIconTile(habit.icon, habit.color, size = 48.dp)
                Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(
                        habit.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (habit.description.isNotBlank()) {
                        Text(
                            habit.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.Surface(
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                            color = if (habit.isBad()) MaterialTheme.colorScheme.error.copy(alpha = 0.16f) else Color(habit.color).copy(alpha = 0.18f)
                        ) {
                            Text(
                                if (habit.archived) "ARCHIVED" else if (habit.paused) "PAUSED" else if (habit.isBad()) "BAD HABIT" else "GOOD HABIT",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (habit.isBad()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (categoryName.isNotBlank() && categoryName.length <= 18) {
                            Text(
                                categoryName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    // Scoring text on its own full-width line below the badge so
                    // "+10 on completion ..." is never squeeze-truncated (A1945388).
                    Text(
                        BalanceLogic.scoringSummary(habit),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Box {
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.semantics { contentDescription = "Options for ${habit.name}" }
                    ) {
                        Text("\u22EE", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Edit habit") },
                            onClick = { menuOpen = false; onEdit() }
                        )
                        DropdownMenuItem(
                            text = { Text("Move up") },
                            enabled = canMoveUp,
                            onClick = { menuOpen = false; onMove(-1) }
                        )
                        DropdownMenuItem(
                            text = { Text("Move down") },
                            enabled = canMoveDown,
                            onClick = { menuOpen = false; onMove(1) }
                        )
                        DropdownMenuItem(
                            text = { Text(if (habit.archived) "Restore habit" else "Archive habit") },
                            onClick = { menuOpen = false; onArchive() }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete habit", color = MaterialTheme.colorScheme.error) },
                            onClick = { menuOpen = false; onDelete() }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            PixelGrid(habit, completed, today, values = if (habit.isQuantified()) mapOf(today to todayValue) else emptyMap())
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    val statusText = when {
                        habit.isBad() && habit.schedule() == ScheduleType.WEEKLY -> "$weekCount of ${habit.weeklyTarget.coerceIn(1, 7)} avoided this week"
                        habit.schedule() == ScheduleType.WEEKLY -> "$weekCount of ${habit.weeklyTarget.coerceIn(1, 7)} this week"
                        habit.isBad() && doneToday -> "Avoided today"
                        habit.isBad() -> if (scheduledToday) "Not avoided yet today" else "Rest day today"
                        habit.isQuantified() -> if (todayValue >= habit.targetValue && habit.targetValue > 0) "Target met today" else if (todayValue > 0) "Partially done today" else if (scheduledToday) "Due today" else "Rest day today"
                        doneToday -> "Completed today"
                        scheduledToday -> "Due today"
                        else -> "Rest day today"
                    }
                    Text(
                        statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (doneToday) Color(habit.color) else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "${scheduleSummary(habit)} \u00B7 streak ${streaks.current}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (showDragHandle) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .semantics { contentDescription = "Drag to reorder ${habit.name}. Long press and drag." }
                            .pointerInput(habit.id, showDragHandle) {
                                if (showDragHandle) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { onDragStart() },
                                        onDragEnd = { onDragEnd() },
                                        onDragCancel = { onDragEnd() },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            onDragBy(dragAmount.y)
                                        }
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "\u2630",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                if (canCompleteToday) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .then(
                                if (doneToday) Modifier.background(Color(habit.color))
                                else Modifier.border(2.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                            )
                            .semantics { contentDescription = if (doneToday) "Undo ${habit.name} for today" else "Complete ${habit.name} for today" }
                            .clickable { onToggleToday(!doneToday) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "\u2713",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (doneToday) textColorFor(habit.color) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text(
                        "Rest",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }
            if (habit.isQuantified()) {
                Spacer(modifier = Modifier.height(12.dp))
                var manualOpen by remember(habit.id) { mutableStateOf(false) }
                var manualInvalid by remember(habit.id) { mutableStateOf(false) }
                var manualText by remember(habit.id, todayValue) { mutableStateOf(formatValue(todayValue)) }
                val step = if (habit.track() == com.system.habits.data.TrackType.COUNT) 1.0 else 0.5
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${formatValue(todayValue)} / ${formatValue(habit.targetValue)}${if (habit.unit.isNotBlank()) " " + habit.unit else ""}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { onSetValue((todayValue - step).coerceAtLeast(0.0)) }, enabled = todayValue > 0, colors = readableDisabledOutlinedButtonColors()) { Text("−") }
                    Button(onClick = { onSetValue(todayValue + step) }) { Text("+ ${formatValue(step)}") }
                    TextButton(onClick = { manualOpen = true }) { Text("Enter") }
                }
                androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    val frac = progressFraction(habit, todayValue)
                    if (frac > 0f) Box(modifier = Modifier.fillMaxWidth(frac).height(8.dp).clip(RoundedCornerShape(50)).background(Color(habit.color)))
                }
                if (manualOpen) {
                    AlertDialog(
                        onDismissRequest = { manualOpen = false },
                        title = { Text("Enter ${habit.name} value") },
                        text = { Column { OutlinedTextField(value = manualText, onValueChange = { manualText = it; manualInvalid = false }, label = { Text("Value ${habit.unit}") }, singleLine = true); if (manualInvalid) { Text("Enter a number of 0 or more.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) } } },
                        confirmButton = { TextButton(onClick = { val parsed = manualText.toDoubleOrNull(); if (parsed != null && parsed.isFinite() && parsed >= 0.0) { onSetValue(parsed); manualOpen = false; manualInvalid = false } else { manualInvalid = true } }) { Text("Save") } },
                        dismissButton = { TextButton(onClick = { manualOpen = false }) { Text("Cancel") } }
                    )
                }
            }
            if (habit.isBad()) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Occurred today: $occurrencesToday",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (occurrencesToday > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    androidx.compose.material3.OutlinedButton(
                        onClick = onUndoOccurrence,
                        enabled = occurrencesToday > 0,
                        colors = readableDisabledOutlinedButtonColors()
                    ) { Text("Undo") }
                    androidx.compose.material3.Button(
                        onClick = onRecordOccurrence,
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) { Text("+1 Occurrence") }
                }
            }
        }
    }
}
