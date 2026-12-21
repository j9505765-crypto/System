package com.system.habits.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.system.habits.data.HabitEntity
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class GraphRange(val label: String, val days: Int) {
    D30("30D", 30), D90("90D", 90), ALL("All", 0)
}

private data class GraphLine(
    val habit: HabitEntity?,
    val name: String,
    val color: Color,
    val isBad: Boolean,
    val isOverall: Boolean,
    val points: List<Float?>,
    val latestPct: Int?,
    val streakCurrent: Int
)

private val graphDateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

/**
 * One overall-progress graph with multiple coloured lines (v3.4.0).
 * Each habit is one line in the colour chosen for that habit; bad-habit
 * lines show the share of days avoided, so up is still good. The thick
 * white line is everything combined. The legend/explanation sits directly
 * underneath the graph, as requested.
 */
@Composable
fun ProgressGraphScreen(
    habits: List<HabitEntity>,
    completionsByHabit: Map<Long, Set<LocalDate>>,
    skippedByHabit: Map<Long, Set<LocalDate>>,
    onBack: () -> Unit,
    onOpenHabit: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val today = remember { LocalDate.now() }
    var range by remember { mutableStateOf(GraphRange.D30) }
    val active = remember(habits) { habits.filter { !it.archived } }
    val days = remember(range, active, today) {
        val start = when (range) {
            GraphRange.ALL -> {
                val earliest = active.minOfOrNull { effectiveStart(it) } ?: today
                maxOf(earliest, today.minusDays(364))
            }
            else -> today.minusDays((range.days - 1).toLong())
        }
        val out = mutableListOf<LocalDate>()
        var d = start
        while (!d.isAfter(today)) { out.add(d); d = d.plusDays(1) }
        out
    }
    val lines = remember(days, active, completionsByHabit, skippedByHabit, today) {
        fun trailingPct(habit: HabitEntity, end: LocalDate): Float? {
            if (end.isBefore(effectiveStart(habit))) return null
            val skipped = (skippedByHabit[habit.id] ?: emptySet()).map { it.toEpochDay() }.toSet()
            val sched = scheduledDays(habit, maxOf(end.minusDays(13), effectiveStart(habit)), end, skipped)
            if (sched.isEmpty()) return null
            val done = sched.count { (completionsByHabit[habit.id] ?: emptySet()).contains(it) }
            return (done * 100f) / sched.size
        }
        val built = active.map { habit ->
            val pts = days.map { trailingPct(habit, it) }
            GraphLine(
                habit = habit,
                name = habit.name,
                color = Color(habit.color),
                isBad = habit.isBad(),
                isOverall = false,
                points = pts,
                latestPct = pts.lastOrNull { it != null }?.let { kotlin.math.round(it).toInt() },
                streakCurrent = computeStreaks(habit, completionsByHabit[habit.id] ?: emptySet(), today).current
            )
        }
        val overallPts = days.map { end ->
            var schedTotal = 0; var doneTotal = 0
            active.forEach { habit ->
                if (!end.isBefore(effectiveStart(habit))) {
                    val skipped = (skippedByHabit[habit.id] ?: emptySet()).map { it.toEpochDay() }.toSet()
                    val sched = scheduledDays(habit, maxOf(end.minusDays(13), effectiveStart(habit)), end, skipped)
                    schedTotal += sched.size
                    doneTotal += sched.count { (completionsByHabit[habit.id] ?: emptySet()).contains(it) }
                }
            }
            if (schedTotal == 0) null else (doneTotal * 100f) / schedTotal
        }
        listOf(
            GraphLine(null, "Overall (all habits)", Color.White, false, true, overallPts,
                overallPts.lastOrNull { it != null }?.let { kotlin.math.round(it).toInt() }, 0)
        ) + built
    }
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val onSurface = MaterialTheme.colorScheme.onSurface

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Back" }) {
                Text("\u2190", fontSize = 24.sp)
            }
            Column(modifier = Modifier.padding(start = 4.dp)) {
                Text("Overall progress", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "One graph, every habit as its own coloured line.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GraphRange.entries.forEach { r ->
                FilterChip(selected = range == r, onClick = { range = r }, label = { Text(r.label) })
            }
            Spacer(modifier = Modifier.weight(1f))
            if (days.isNotEmpty()) {
                Text(
                    "${days.first().format(graphDateFmt)} \u2013 ${days.last().format(graphDateFmt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }
        }

        if (active.isEmpty()) {
            EmptyState(
                glyph = "\u2197",
                title = "No progress to graph yet",
                message = "Add a habit with the purple + on the home screen, mark some days done, and its line will appear here."
            )
        } else {
            Card(
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth().height(232.dp)) {
                        Column(modifier = Modifier.width(34.dp).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                            Text("100%", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("75%", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("50%", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("25%", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("0%", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Canvas(modifier = Modifier.weight(1f).fillMaxSize().semantics { contentDescription = "Multi-line progress graph with ${lines.size - 1} habit lines and an overall line" }) {
                            val w = size.width; val h = size.height
                            listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { f ->
                                val y = h - f * h
                                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.5f)
                            }
                            if (days.size > 1) {
                                lines.forEach { line ->
                                    val path = Path()
                                    var drawing = false
                                    line.points.forEachIndexed { idx, pct ->
                                        if (pct == null) { drawing = false; return@forEachIndexed }
                                        val x = (idx.toFloat() / (days.size - 1)) * w
                                        val y = h - (pct.coerceIn(0f, 100f) / 100f) * h
                                        if (!drawing) { path.moveTo(x, y); drawing = true } else path.lineTo(x, y)
                                    }
                                    drawPath(
                                        path = path,
                                        color = if (line.isOverall) onSurface else line.color,
                                        style = Stroke(width = if (line.isOverall) 7f else 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    )
                                    val lastIdx = line.points.indexOfLast { it != null }
                                    if (lastIdx >= 0) {
                                        val pct = line.points[lastIdx]!!
                                        drawCircle(
                                            color = if (line.isOverall) onSurface else line.color,
                                            radius = if (line.isOverall) 7f else 5.5f,
                                            center = Offset((lastIdx.toFloat() / (days.size - 1)) * w, h - (pct / 100f) * h)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth().padding(start = 34.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(days.firstOrNull()?.format(graphDateFmt) ?: "", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val mid = days.getOrNull(days.size / 2)
                        Text(mid?.format(graphDateFmt) ?: "", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Today", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Legend / basic explanation underneath the graph.
            Card(
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Lines in this graph", style = MaterialTheme.typography.titleSmall)
                    lines.forEach { line ->
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .then(if (line.habit != null) Modifier.clickable { onOpenHabit(line.habit.id) } else Modifier)
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.width(26.dp).height(if (line.isOverall) 5.dp else 3.5.dp)
                                    .clip(RoundedCornerShape(50)).background(if (line.isOverall) onSurface else line.color)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(line.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    when {
                                        line.isOverall -> "Everything combined"
                                        line.isBad -> "Bad habit \u00B7 line = % days avoided"
                                        else -> "Good habit \u00B7 line = % days done"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, softWrap = false
                                )
                            }
                            if (!line.isOverall) {
                                Box(
                                    modifier = Modifier.clip(RoundedCornerShape(50))
                                        .background(line.color.copy(alpha = 0.18f))
                                        .border(1.dp, line.color.copy(alpha = 0.55f), RoundedCornerShape(50))
                                        .padding(horizontal = 9.dp, vertical = 3.dp)
                                ) {
                                    Text(if (line.isBad) "BAD" else "GOOD", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                (line.latestPct?.toString() ?: "\u2013") + "%",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1, softWrap = false
                            )
                            if (!line.isOverall) {
                                Text(
                                    " \u00B7 streak ${line.streakCurrent}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, softWrap = false
                                )
                            }
                        }
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)))
                    Text("How to read it", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "\u2022 Each coloured line is one habit, in the colour you picked for it when creating or editing it.\n" +
                            "\u2022 The thick white line is Overall \u2014 all your habits combined.\n" +
                            "\u2022 Line height is the % of the last 14 scheduled days done. For bad habits it is the % avoided, so up is good there too.\n" +
                            "\u2022 A rising line means you are doing that habit more regularly (or avoiding the bad one more). A falling line means it is slipping.\n" +
                            "\u2022 The % at the right is that line's latest value. Tap any habit line above to open that habit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}
