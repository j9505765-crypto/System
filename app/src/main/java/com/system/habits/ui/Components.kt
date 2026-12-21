package com.system.habits.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.system.habits.data.HabitEntity
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

fun textColorFor(argb: Int): Color {
    val r = ((argb shr 16) and 0xFF) / 255.0
    val g = ((argb shr 8) and 0xFF) / 255.0
    val b = (argb and 0xFF) / 255.0
    val luminance = 0.299 * r + 0.587 * g + 0.114 * b
    return if (luminance > 0.65) Color(0xFF1A1A1A) else Color.White
}

// v3.4.1: disabled controls stay clearly distinguishable (muted variant colours)
// but remain readable on dark glass instead of Material's near-invisible defaults.
@Composable
/// Contrast-safe text colour for a translucent fill [bg] drawn over [base]:
/// blends the fill over the base, then picks near-black or white by luminance.
/// Used for calendar day numbers/fractions on green/amber/selected fills.
fun textColorForBlended(bg: Color, base: Color): Color {
    val a = bg.alpha.coerceIn(0f, 1f)
    val r = bg.red * a + base.red * (1f - a)
    val g = bg.green * a + base.green * (1f - a)
    val b = bg.blue * a + base.blue * (1f - a)
    val luminance = 0.299 * r + 0.587 * g + 0.114 * b
    return if (luminance > 0.55) Color(0xFF121212) else Color.White
}

@Composable
fun readableDisabledButtonColors() = ButtonDefaults.buttonColors(
    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
fun readableDisabledOutlinedButtonColors() = ButtonDefaults.outlinedButtonColors(
    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
fun readableDisabledTextButtonColors() = ButtonDefaults.textButtonColors(
    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
fun HabitIconTile(icon: String, color: Int, size: Dp = 48.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .sizeIn(minWidth = size, minHeight = size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(Color(color)),
        contentAlignment = Alignment.Center
    ) {
        val vector = vectorForStoredIcon(icon)
        if (vector != null) {
            Icon(imageVector = vector, contentDescription = icon, tint = textColorFor(color), modifier = Modifier.size(size * 0.54f))
        } else {
            Text(
                text = icon,
                color = textColorFor(color),
                fontSize = (size.value * if (icon.length > 1) 0.34f else 0.42f).sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun PixelGrid(
    habit: HabitEntity,
    completed: Set<LocalDate>,
    today: LocalDate,
    modifier: Modifier = Modifier,
    values: Map<LocalDate, Double> = emptyMap(),
    skipped: Set<LocalDate> = emptySet()
) {
    // Fixed 14-column matrix, front-padded with neutral cells: a brand-new
    // habit shows 27 small neutral squares + today, never one giant square.
    val cells = paddedGridDays(lastScheduledDays(habit, today, HABIT_GRID_CELLS))
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        cells.chunked(HABIT_GRID_COLUMNS).forEach { rowCells ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                rowCells.forEach { day ->
                    if (day == null) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(5.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        )
                    } else {
                        val isDone = completed.contains(day)
                        val isToday = day == today
                        val frac = if (habit.isQuantified()) progressFraction(habit, values[day] ?: 0.0) else if (isDone) 1f else 0f
                        val bg = when {
                            skipped.contains(day) -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            isDone -> Color(habit.color)
                            frac > 0f -> Color(habit.color).copy(alpha = 0.25f + 0.55f * frac)
                            isToday -> Color.Transparent
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        var cellModifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(5.dp))
                            .background(bg)
                            .semantics { contentDescription = "$day ${if (skipped.contains(day)) "skipped" else if (isDone) "completed" else if (frac > 0f) "partial" else "missed"}" }
                        if (isToday && !isDone) {
                            cellModifier = cellModifier.border(1.5.dp, Color(habit.color), RoundedCornerShape(5.dp))
                        }
                        Box(modifier = cellModifier)
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyState(
    glyph: String,
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(glyph, fontSize = 34.sp, color = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
    )
}

val shortDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
val fullDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH)
val monthFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
