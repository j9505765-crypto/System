package com.system.habits.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.system.habits.data.AppPrefs
import com.system.habits.data.DefaultSorting
import com.system.habits.data.HabitEntity
import com.system.habits.data.HomeViewMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val tableRangeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val tableDayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)

/**
 * Screenshot-style home (v3.4.0). Top-left gear opens Settings (Balance and
 * corrections live there now). Top-right: sort, progress graph and a purple
 * "+" that opens the habit form for good or bad habits. No PRO button. The
 * bottom floating control switches the three reference view modes: wide
 * cards, last-5-days table and month-grid cards.
 */
@Composable
fun KitHomeScreen(
    habits: List<HabitEntity>,
    completionsByHabit: Map<Long, Set<LocalDate>>,
    skippedByHabit: Map<Long, Set<LocalDate>>,
    prefs: AppPrefs,
    onSortingChange: (DefaultSorting) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGraph: () -> Unit,
    onOpenCalendar: () -> Unit,
    onAdd: () -> Unit,
    onOpenHabit: (Long) -> Unit,
    onToggleDay: (Long, LocalDate, Boolean) -> Unit,
    onViewModeChange: (HomeViewMode) -> Unit,
    balance: Long = 0L,
    onOpenBalance: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val today = remember { LocalDate.now() }
    val active = habits.filter { !it.archived }
    val mode = prefs.homeViewMode
    var sortMenuOpen by remember { mutableStateOf(false) }
    var monthOffset by remember { mutableIntStateOf(0) }
    var tableOffset by remember { mutableIntStateOf(0) }
    val shownMonth = remember(monthOffset) { YearMonth.now().plusMonths(monthOffset.toLong()) }
    val tableEnd = remember(tableOffset) { today.minusDays(tableOffset.toLong()) }
    val tableDays = remember(tableEnd) { (4L downTo 0L).map { tableEnd.minusDays(it) } }

    fun dayTap(habit: HabitEntity, date: LocalDate) {
        if (date.isAfter(today)) return
        if (habit.isQuantified()) onOpenHabit(habit.id)
        else onToggleDay(habit.id, date, !(completionsByHabit[habit.id]?.contains(date) ?: false))
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 84.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(modifier = Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircleChromeButton("\u2699", "Settings") { onOpenSettings() }
                    Spacer(modifier = Modifier.weight(1f))
                    BalanceHeaderPill(balance = balance, onClick = onOpenBalance)

                }
                DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                    DefaultSorting.entries.forEach { sorting ->
                        DropdownMenuItem(
                            text = { Text((if (prefs.defaultSorting == sorting) "\u2713 " else "  ") + sortingLabel(sorting)) },
                            onClick = { onSortingChange(sorting); sortMenuOpen = false }
                        )
                    }
                }
            }
            // v3.6.1 zoom hardening: at larger font scales the month pill plus
            // four round buttons no longer fit one row, so the buttons wrap to
            // a second right-aligned row instead of squeezing/overlapping.
            if (LocalDensity.current.fontScale >= 1.2f) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)) {
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(50))
                            .clickable { if (mode == HomeViewMode.TABLE) tableOffset = 0 else onOpenCalendar() }
                            .semantics { contentDescription = if (mode == HomeViewMode.TABLE) "Last 5 days, tap to jump to latest" else "Open calendar" }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(if (mode == HomeViewMode.TABLE) "Last 5 days" else "${shownMonth.format(monthFormatter)}  \u25BE", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        CircleChromeButton("\u2630", "Sort habits") { sortMenuOpen = true }
                        Spacer(modifier = Modifier.width(10.dp))
                        CircleChromeButton("\u2197", "Progress graph") { onOpenGraph() }
                        Spacer(modifier = Modifier.width(10.dp))
                        CircleChromeButton("\u25A6", "Calendar") { onOpenCalendar() }
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            modifier = Modifier.size(48.dp).clip(CircleShape).background(Color(0xFF9A8CFF))
                                .clickable { onAdd() }.semantics { contentDescription = "Add habit" },
                            contentAlignment = Alignment.Center
                        ) { Text("+", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
                    }
                }
            } else {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .clickable { if (mode == HomeViewMode.TABLE) tableOffset = 0 else onOpenCalendar() }
                        .semantics { contentDescription = if (mode == HomeViewMode.TABLE) "Last 5 days, tap to jump to latest" else "Open calendar" }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(if (mode == HomeViewMode.TABLE) "Last 5 days" else "${shownMonth.format(monthFormatter)}  \u25BE", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
                }
                Spacer(modifier = Modifier.weight(1f))
                CircleChromeButton("\u2630", "Sort habits") { sortMenuOpen = true }
                Spacer(modifier = Modifier.width(10.dp))
                CircleChromeButton("\u2197", "Progress graph") { onOpenGraph() }
                Spacer(modifier = Modifier.width(10.dp))
                CircleChromeButton("\u25A6", "Calendar") { onOpenCalendar() }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(Color(0xFF9A8CFF))
                        .clickable { onAdd() }.semantics { contentDescription = "Add habit" },
                    contentAlignment = Alignment.Center
                ) { Text("+", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
            }
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (active.isEmpty()) {
                EmptyState(
                    glyph = "\u2605",
                    title = "No habits yet",
                    message = "Tap the purple + at the top right to add your first good habit to build, or a bad habit to quit.",
                    actionLabel = "Add a habit",
                    onAction = onAdd
                )
            } else when (mode) {
                HomeViewMode.MONTH -> {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(modifier = Modifier.weight(1f))
                        CircleChromeButton("\u2039", "Previous month") { monthOffset -= 1 }
                        Spacer(modifier = Modifier.width(8.dp))
                        CircleChromeButton("\u203A", "Next month") { if (monthOffset < 0) monthOffset += 1 }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        "Tap a filled square to undo that day. " + if (active.any { it.isBad() }) "For bad habits, a filled square means avoided that day." else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        active.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                pair.forEach { habit ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        MonthCard(habit, shownMonth, completionsByHabit[habit.id] ?: emptySet(), skippedByHabit[habit.id] ?: emptySet(), today, { dayTap(habit, it) }, { onOpenHabit(habit.id) })
                                    }
                                }
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                HomeViewMode.TABLE -> {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(modifier = Modifier.width(8.dp))
                        CircleChromeButton("\u2039", "Older 5 days") { tableOffset += 5 }
                        Spacer(modifier = Modifier.width(8.dp))
                        CircleChromeButton("\u203A", "Newer 5 days") { if (tableOffset >= 5) tableOffset -= 5 }
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            "${tableDays.first().format(tableRangeFmt)} \u2013 ${tableDays.last().format(tableRangeFmt)}".uppercase(Locale.ENGLISH),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 1.5.sp,
                            maxLines = 2
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        TableCard(active, tableDays, completionsByHabit, skippedByHabit, today, { h, d -> dayTap(h, d) }, { onOpenHabit(it) })
                    }
                }
                HomeViewMode.WIDE -> {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        active.forEach { habit ->
                            WideCard(
                                habit = habit,
                                completed = completionsByHabit[habit.id] ?: emptySet(),
                                skipped = skippedByHabit[habit.id] ?: emptySet(),
                                today = today,
                                onDayTap = { dayTap(habit, it) },
                                onOpen = { onOpenHabit(habit.id) }
                            )
                        }
                    }
                }
            }
        }
        Box(modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp)) {
            ViewModeSwitcher(mode, onViewModeChange)
        }
    }
}

private fun sortingLabel(s: DefaultSorting): String = when (s) {
    DefaultSorting.MANUAL -> "Manual order"
    DefaultSorting.NAME -> "Name A-Z"
    DefaultSorting.PROGRESS -> "Completion %"
    DefaultSorting.STREAK -> "Current streak"
}

@Composable
private fun CircleChromeButton(glyph: String, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(48.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), CircleShape)
            .clickable { onClick() }.semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) { Text(glyph, fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurface) }
}

@Composable
private fun MonthCard(habit: HabitEntity, month: YearMonth, completed: Set<LocalDate>, skipped: Set<LocalDate>, today: LocalDate, onDayTap: (LocalDate) -> Unit, onOpen: () -> Unit) {
    val first = month.atDay(1)
    val leading = first.dayOfWeek.value - 1
    val cells: List<LocalDate?> = List(leading) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    val scheduled = cells.filterNotNull().filter { isScheduledOn(habit, it) }
    val doneCount = scheduled.count { completed.contains(it) }
    val pct = if (scheduled.isEmpty()) 0 else ((doneCount * 100.0) / scheduled.size).toInt()
    Card(
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f), contentColor = MaterialTheme.colorScheme.onSurface),
        modifier = Modifier.fillMaxWidth().clickable { onOpen() }
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HabitIconTile(habit.icon, habit.color, size = 40.dp)
                Spacer(modifier = Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(habit.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(
                        when {
                            habit.archived -> "Archived"
                            habit.paused -> "Paused"
                            habit.isBad() -> "Bad habit \u00B7 filled = avoided"
                            habit.isQuantified() -> "$pct% reached target"
                            else -> "$pct% this month"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            cells.chunked(7).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { day ->
                        if (day == null) {
                            Box(modifier = Modifier.weight(1f).aspectRatio(1f))
                        } else {
                            val done = completed.contains(day)
                            val sched = isScheduledOn(habit, day) || done
                            val bg = when {
                                skipped.contains(day) -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                done -> Color(habit.color)
                                day.isAfter(today) -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
                                sched -> MaterialTheme.colorScheme.surfaceVariant
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            }
                            var m = Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(6.dp)).background(bg)
                                .semantics { contentDescription = "${habit.name} $day ${if (done) "done" else "not done"}" }
                            if (day == today && !done) m = m.border(2.dp, Color(habit.color), RoundedCornerShape(6.dp))
                            Box(modifier = m.clickable { onDayTap(day) })
                        }
                    }
                    repeat(7 - row.size) { Box(modifier = Modifier.weight(1f).aspectRatio(1f)) }
                }
            }
        }
    }
}

@Composable
private fun TableCard(habits: List<HabitEntity>, days: List<LocalDate>, completionsByHabit: Map<Long, Set<LocalDate>>, skippedByHabit: Map<Long, Set<LocalDate>>, today: LocalDate, onDayTap: (HabitEntity, LocalDate) -> Unit, onOpen: (Long) -> Unit) {
    // v3.6.1 zoom hardening: at larger font scales the name column takes a
    // larger share so ordinary names are not broken mid-word.
    val largeFont = LocalDensity.current.fontScale >= 1.2f
    val nameWeight = if (largeFont) 1.55f else 1.15f
    val dayWeight = if (largeFont) 0.52f else 0.55f
    Card(
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f), contentColor = MaterialTheme.colorScheme.onSurface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "${habits.size} HABIT${if (habits.size == 1) "" else "S"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 2.sp,
                    modifier = Modifier.weight(nameWeight)
                )
                days.forEach { day ->
                    Column(modifier = Modifier.weight(dayWeight), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(day.format(tableDayFmt).take(2), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.bodyMedium, fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)))
            habits.forEach { habit ->
                val completed = completionsByHabit[habit.id] ?: emptySet()
                val skipped = skippedByHabit[habit.id] ?: emptySet()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp).clickable { onOpen(habit.id) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(nameWeight), contentAlignment = Alignment.CenterStart) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                                    .background(Color(habit.color).copy(alpha = 0.18f))
                                    .border(1.dp, Color(habit.color).copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                val v = vectorForStoredIcon(habit.icon)
                                if (v != null) Icon(v, contentDescription = habit.icon, tint = textColorFor(habit.color), modifier = Modifier.size(22.dp))
                                else Text(habit.icon, color = textColorFor(habit.color), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.width(9.dp))
                            Column {
                                Text(habit.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                if (habit.isBad()) Text("Bad habit", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    days.forEach { day ->
                        val done = completed.contains(day)
                        val bg = when {
                            skipped.contains(day) -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            done -> Color(habit.color)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        var m = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(11.dp)).background(bg)
                            .semantics { contentDescription = "${habit.name} $day ${if (done) "done" else "not done"}" }
                        if (day == today && !done) m = m.border(2.dp, Color(habit.color), RoundedCornerShape(11.dp))
                        Box(modifier = Modifier.weight(dayWeight).padding(horizontal = 3.dp)) { Box(modifier = m.clickable { onDayTap(habit, day) }) }
                    }
                }
            }
            Text(
                "Tap a square to mark or undo that day." + if (habits.any { it.isBad() }) " For bad habits a filled square means avoided." else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WideCard(habit: HabitEntity, completed: Set<LocalDate>, skipped: Set<LocalDate>, today: LocalDate, onDayTap: (LocalDate) -> Unit, onOpen: () -> Unit) {
    val doneToday = completed.contains(today)
    val streaks = remember(habit.id, completed, today) { computeStreaks(habit, completed, today) }
    val cells = remember(habit.id, today) { paddedGridDays(lastScheduledDays(habit, today, 84), 84) }
    Card(
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f), contentColor = MaterialTheme.colorScheme.onSurface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                        .background(Color(habit.color))
                        .clickable { onOpen() },
                    contentAlignment = Alignment.Center
                ) {
                    val v = vectorForStoredIcon(habit.icon)
                    if (v != null) Icon(v, contentDescription = habit.icon, tint = textColorFor(habit.color), modifier = Modifier.size(20.dp))
                    else Text(habit.icon, color = textColorFor(habit.color), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f).clickable { onOpen() }) {
                    Text(habit.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(
                        when {
                            habit.paused -> "Paused"
                            habit.isBad() -> "Bad habit \u00B7 streak ${streaks.current} avoided"
                            else -> "Streak ${streaks.current} \u00B7 best ${streaks.best}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (doneToday) Color(habit.color) else MaterialTheme.colorScheme.surfaceVariant)
                        .then(if (!doneToday) Modifier.border(1.5.dp, Color(habit.color).copy(alpha = 0.6f), RoundedCornerShape(14.dp)) else Modifier)
                        .clickable { onDayTap(today) }
                        .semantics { contentDescription = if (doneToday) "Undo ${habit.name} today" else "Complete ${habit.name} today" },
                    contentAlignment = Alignment.Center
                ) {
                    Text("\u2713", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = if (doneToday) textColorFor(habit.color) else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                cells.chunked(14).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        row.forEach { day ->
                            if (day == null) {
                                Box(modifier = Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)))
                            } else {
                                val done = completed.contains(day)
                                val bg = when {
                                    skipped.contains(day) -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    done -> Color(habit.color)
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                }
                                var m = Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(4.dp)).background(bg)
                                    .semantics { contentDescription = "${habit.name} $day ${if (done) "done" else "not done"}" }
                                if (day == today && !done) m = m.border(1.5.dp, Color(habit.color), RoundedCornerShape(4.dp))
                                Box(modifier = m.clickable { onDayTap(day) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewModeSwitcher(mode: HomeViewMode, onChange: (HomeViewMode) -> Unit) {
    Card(
        shape = RoundedCornerShape(50),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f), contentColor = MaterialTheme.colorScheme.onSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Row(modifier = Modifier.width(188.dp).height(48.dp).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            HomeViewMode.entries.forEach { m ->
                val selected = mode == m
                Box(
                    modifier = Modifier.weight(1f).height(38.dp).clip(CircleShape)
                        .background(if (selected) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable { onChange(m) }
                        .semantics {
                            contentDescription = when (m) {
                                HomeViewMode.WIDE -> "Wide cards view"
                                HomeViewMode.TABLE -> "Last 5 days table view"
                                HomeViewMode.MONTH -> "Month grid view"
                            }
                        },
                    contentAlignment = Alignment.Center
                ) { ViewModeGlyph(m, selected) }
            }
        }
    }
}

@Composable
private fun ViewModeGlyph(m: HomeViewMode, selected: Boolean) {
    val c = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    when (m) {
        HomeViewMode.WIDE -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(2) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(3) { Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(c)) }
                }
            }
        }
        HomeViewMode.TABLE -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("\u2713", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) { Box(modifier = Modifier.width(18.dp).height(2.5.dp).clip(RoundedCornerShape(50)).background(c)) }
            }
        }
        HomeViewMode.MONTH -> Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(3) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(c))
                    Box(modifier = Modifier.width(18.dp).height(2.5.dp).clip(RoundedCornerShape(50)).background(c))
                }
            }
        }
    }
}
