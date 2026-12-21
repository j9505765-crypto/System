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
import androidx.compose.foundation.layout.heightIn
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

/** Catmull-Rom control points for smoothing a polyline segment by segment.
 * Pure math (unit-tested): the curve passes through every data point exactly,
 * so smoothing never fakes a value — it only rounds the corners between
 * consecutive daily % values. Endpoints are duplicated at both ends. */
internal fun catmullRomControls(points: List<Pair<Float, Float>>): List<Pair<Pair<Float, Float>, Pair<Float, Float>>> {
    if (points.size < 2) return emptyList()
    return (0 until points.size - 1).map { i ->
        val p0 = points[maxOf(0, i - 1)]
        val p1 = points[i]
        val p2 = points[i + 1]
        val p3 = points[minOf(points.size - 1, i + 2)]
        val c1 = (p1.first + (p2.first - p0.first) / 6f) to (p1.second + (p2.second - p0.second) / 6f)
        val c2 = (p2.first - (p3.first - p1.first) / 6f) to (p2.second - (p3.second - p1.second) / 6f)
        c1 to c2
    }
}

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
    balance: Long = 0L,
    onBalanceClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    events: List<com.system.habits.data.HabitEventEntity> = emptyList(),
    transactions: List<com.system.habits.data.BalanceTransactionEntity> = emptyList(),
    categories: List<com.system.habits.data.CategoryEntity> = emptyList()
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
    val overallLineColor = MaterialTheme.colorScheme.onSurface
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
            GraphLine(null, "Overall (all habits)", overallLineColor, false, true, overallPts,
                overallPts.lastOrNull { it != null }?.let { kotlin.math.round(it).toInt() }, 0)
        ) + built
    }
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val onSurface = MaterialTheme.colorScheme.onSurface

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(modifier = Modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Back" }) {
                Text("\u2190", fontSize = 24.sp, color = MaterialTheme.colorScheme.onSurface)
            }
            Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                Text("Overall Progress", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2)
            }
            BalanceHeaderPill(balance = balance, onClick = onBalanceClick, compact = true)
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
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f), contentColor = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth().height(200.dp)) {
                        Column(modifier = Modifier.width(44.dp).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                            Text("100%", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.fillMaxWidth())
                            Text("50%", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.fillMaxWidth())
                            Text("0%", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.fillMaxWidth())
                        }
                        Canvas(modifier = Modifier.weight(1f).fillMaxSize().semantics { contentDescription = "Multi-line progress graph with ${lines.size - 1} habit lines and an overall line" }) {
                            val w = size.width; val h = size.height
                            listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { f ->
                                val y = h - f * h
                                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.5f)
                            }
                            if (days.size > 1) {
                                lines.forEach { line ->
                                    val lineColor = if (line.isOverall) onSurface else line.color
                                    val strokeW = if (line.isOverall) 8f else 5.5f
                                    val run = mutableListOf<Pair<Float, Float>>()
                                    fun flushRun() {
                                        if (run.size < 2) { run.clear(); return }
                                        val path = Path()
                                        path.moveTo(run.first().first, run.first().second)
                                        catmullRomControls(run).forEachIndexed { seg, ctl ->
                                            val end = run[seg + 1]
                                            path.cubicTo(ctl.first.first, ctl.first.second, ctl.second.first, ctl.second.second, end.first, end.second)
                                        }
                                        drawPath(path = path, color = lineColor, style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                        val last = run.last()
                                        drawCircle(color = lineColor, radius = if (line.isOverall) 7f else 6f, center = Offset(last.first, last.second))
                                        run.clear()
                                    }
                                    line.points.forEachIndexed { idx, pct ->
                                        if (pct == null) flushRun() else {
                                            val x = (idx.toFloat() / (days.size - 1)) * w
                                            val y = h - (pct.coerceIn(0f, 100f) / 100f) * h
                                            run.add(x to y)
                                        }
                                    }
                                    flushRun()
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth().padding(start = 44.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(days.firstOrNull()?.format(graphDateFmt) ?: "", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val mid = days.getOrNull(days.size / 2)
                        Text(mid?.format(graphDateFmt) ?: "", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Today", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Legend / basic explanation underneath the graph.
            Card(
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f), contentColor = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Lines in this graph", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    lines.forEach { line ->
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .then(if (line.habit != null) Modifier.clickable { onOpenHabit(line.habit.id) } else Modifier)
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.width(26.dp).height(if (line.isOverall) 5.dp else 3.5.dp)
                                    .clip(RoundedCornerShape(50)).background(if (line.isOverall) onSurface else line.color)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(line.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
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
                                color = MaterialTheme.colorScheme.onSurface,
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
                }
            }
        }
            // v3.6.0 intelligence: appended Insights card in the established
            // legend-card style, below all pre-existing content (UI freeze).
            val report = remember(habits, completionsByHabit, skippedByHabit, events, transactions, categories, today) {
                val occ = events.groupBy { it.habitId }.mapValues { (_, evs) ->
                    evs.groupBy { LocalDate.ofEpochDay(it.epochDay) }.mapValues { (_, dayEvs) -> dayEvs.sumOf { it.occurrenceCount } }
                }
                IntelligenceEngine.compute(habits, completionsByHabit, skippedByHabit, occ, transactions, categories, today)
            }
            if (report.hasAny()) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f), contentColor = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Insights", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        val muted = MaterialTheme.colorScheme.onSurfaceVariant
                        fun pp(cur: IntelligenceEngine.RateWindow, prev: IntelligenceEngine.RateWindow, priorLabel: String): String {
                            val c = cur.exact ?: return ""
                            val pv = prev.exact ?: return ""
                            val d = kotlin.math.round(c - pv).toInt()
                            val signed = if (d > 0) "+$d" else d.toString()
                            return " ($signed percentage points vs prior $priorLabel)"
                        }
                        if (report.last7.percent != null) {
                            Text("Last 7 days \u00b7 ${report.last7.percent}%${pp(report.last7, report.prev7, "7 days")}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            val weekHabits = report.habits.filter { it.window7.denom >= 3 && it.window7.percent != null }
                            val bestWeek = weekHabits.maxByOrNull { it.window7.percent ?: -1 }
                            val weakWeek = weekHabits.minByOrNull { it.window7.percent ?: 101 }
                            if (bestWeek != null) Text("Best this week: ${bestWeek.name} ${bestWeek.window7.percent}%", style = MaterialTheme.typography.bodySmall, color = muted)
                            if (weakWeek != null && weekHabits.size > 1 && weakWeek.habitId != bestWeek?.habitId) Text("Weakest this week: ${weakWeek.name} ${weakWeek.window7.percent}%", style = MaterialTheme.typography.bodySmall, color = muted)
                            if (report.bestDay7 != null && report.weakestDay7 != null && report.bestDay7.first != report.weakestDay7.first) {
                                Text("Best day: ${report.bestDay7.first.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }} ${report.bestDay7.first.dayOfMonth} \u00b7 ${report.bestDay7.second}% \u00b7 Weakest day: ${report.weakestDay7.first.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }} ${report.weakestDay7.first.dayOfMonth} \u00b7 ${report.weakestDay7.second}%", style = MaterialTheme.typography.bodySmall, color = muted)
                            }
                            val badWeek = report.badHabits.maxByOrNull { it.occCount7 }
                            if (badWeek != null && badWeek.occCount7 > 0) Text("Most occurrences this week: ${badWeek.name} (${badWeek.occCount7})", style = MaterialTheme.typography.bodySmall, color = muted)
                            if (report.balanceIntel.net7 != 0L || report.balanceIntel.netPrev7 != 0L) {
                                Text("Points this week: ${BalanceLogic.formatSigned(report.balanceIntel.net7)} (prior week ${BalanceLogic.formatSigned(report.balanceIntel.netPrev7)})", style = MaterialTheme.typography.bodySmall, color = muted)
                            }
                        }
                        if (report.last30.percent != null) {
                            Text("Last 30 days \u00b7 ${report.last30.percent}%${pp(report.last30, report.prev30, "30 days")}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            report.habits.filter { it.window30.denom > 0 && it.window30.percent != null }
                                .sortedByDescending { it.window30.percent ?: -1 }
                                .forEach { hp ->
                                    val d = hp.deltaPp30
                                    val dText = if (d == null) "" else " \u00b7 " + (if (d > 0) "+$d" else d.toString()) + " pp"
                                    val label = if (hp.isBad) "${hp.name} \u00b7 ${hp.window30.percent}% avoidance$dText" else "${hp.name} \u00b7 ${hp.window30.percent}%$dText \u00b7 streak ${hp.streakCurrent}"
                                    Text(label, style = MaterialTheme.typography.bodySmall, color = muted)
                                }
                            val cats = report.categories.filter { it.window30.denom > 0 && it.window30.percent != null }
                            if (cats.size >= 2) {
                                Text("Categories", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                cats.forEach { c ->
                                    val cCur = c.window30.exact; val cPrev = c.windowPrev30.exact
                                    val dText = if (cCur != null && cPrev != null) {
                                        val d = kotlin.math.round(cCur - cPrev).toInt()
                                        " \u00b7 " + (if (d > 0) "+$d" else d.toString()) + " pp"
                                    } else ""
                                    Text("${c.name} \u00b7 ${c.window30.percent}%$dText", style = MaterialTheme.typography.bodySmall, color = muted)
                                }
                            }
                        }
                        if (report.badHabits.isNotEmpty()) {
                            Text("Problem habits", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            report.badHabits.take(3).forEach { b ->
                                Text("${b.name} \u00b7 ${b.occDays30} occurrence days (30d) \u00b7 ${b.impact30} pts lost \u00b7 ${b.trend}", style = MaterialTheme.typography.bodySmall, color = muted)
                            }
                        }
                        if (report.weekdayStrongest != null && report.weekdayWeakest != null) {
                            Text("Strongest day: ${report.weekdayStrongest.first} ${report.weekdayStrongest.second}% \u00b7 Weakest: ${report.weekdayWeakest.first} ${report.weekdayWeakest.second}%", style = MaterialTheme.typography.bodySmall, color = muted)
                        }
                        if (report.balanceIntel.net30 != 0L || report.balanceIntel.netPrev30 != 0L || report.balanceIntel.txCount30 > 0) {
                            Text("Points (30d): ${BalanceLogic.formatSigned(report.balanceIntel.net30)} (prior ${BalanceLogic.formatSigned(report.balanceIntel.netPrev30)}) \u00b7 avg ${BalanceLogic.formatSigned(kotlin.math.round(report.balanceIntel.avgDailyNet30).toLong())}/day", style = MaterialTheme.typography.bodySmall, color = muted)
                            val lp = report.balanceIntel.largestPositiveName
                            if (lp != null) Text("Top earner: $lp ${BalanceLogic.formatSigned(report.balanceIntel.largestPositiveNet)} pts net", style = MaterialTheme.typography.bodySmall, color = muted)
                            val ln = report.balanceIntel.largestNegativeName
                            if (ln != null) Text("Biggest drain: $ln ${BalanceLogic.formatSigned(report.balanceIntel.largestNegativeNet)} pts net", style = MaterialTheme.typography.bodySmall, color = muted)
                        }
                        report.streakAtRiskName?.let { risk ->
                            Text("Streak at risk today: $risk", style = MaterialTheme.typography.bodySmall, color = muted)
                        }
                        report.forecasts.forEach { f ->
                            Text(f, style = MaterialTheme.typography.bodySmall, color = muted)
                        }
                        if (report.recommendations.isNotEmpty()) {
                            Text("Recommendations", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            report.recommendations.forEach { r ->
                                Text("${r.title} [${r.tag.lowercase()}]", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                Text("${r.detail}. ${r.action}", style = MaterialTheme.typography.bodySmall, color = muted)
                            }
                        }
                    }
                }
            }
        Spacer(modifier = Modifier.height(24.dp))
    }
}
