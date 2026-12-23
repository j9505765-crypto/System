package com.system.habits.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.system.habits.data.HabitEntity
import com.system.habits.data.HabitType
import com.system.habits.data.PenaltyFrequency
import com.system.habits.data.ScheduleType
import com.system.habits.data.CategoryEntity
import com.system.habits.data.CountMeasureRule
import com.system.habits.data.TrackType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType

private class HabitFormState(initial: HabitEntity?) {
    var name by mutableStateOf(initial?.name ?: "")
    var description by mutableStateOf(initial?.description ?: "")
    var icon by mutableStateOf(initial?.icon ?: HABIT_ICONS[0])
    var color by mutableIntStateOf(initial?.color ?: HABIT_COLORS[1])
    var scheduleType by mutableStateOf(initial?.schedule() ?: ScheduleType.DAILY)
    var weekdays by mutableStateOf(
        if (initial != null && initial.schedule() == ScheduleType.WEEKDAYS) initial.weekdaysMask else (1 or 2 or 4 or 8 or 16)
    )
    var weeklyTarget by mutableIntStateOf(initial?.weeklyTarget?.coerceIn(1, 7) ?: 3)
    var customInterval by mutableIntStateOf(initial?.customIntervalDays?.coerceIn(1, 30) ?: 2)
    var reminderEnabled by mutableStateOf(initial?.reminderEnabled ?: false)
    var reminderMinutes by mutableIntStateOf(initial?.reminderMinutes ?: 450)
    var habitType by mutableStateOf(initial?.type() ?: HabitType.GOOD)
    var rewardText by mutableStateOf((initial?.rewardPoints ?: 0).toString())
    var missedPenaltyText by mutableStateOf((initial?.missedPenalty ?: 0).toString())
    var avoidanceRewardText by mutableStateOf((initial?.avoidanceReward ?: 0).toString())
    var occurrencePenaltyText by mutableStateOf((initial?.occurrencePenalty ?: 0).toString())
    var penaltyFrequency by mutableStateOf(initial?.penaltyFreq() ?: PenaltyFrequency.PER_OCCURRENCE)
    var customEveryText by mutableStateOf((initial?.customPenaltyEvery ?: 1).toString())
    var trackType by mutableStateOf(initial?.track() ?: TrackType.YES_NO)
    var targetText by mutableStateOf(formatValue(initial?.targetValue ?: 1.0))
    var unitText by mutableStateOf(initial?.unit ?: "")
    var countRule by mutableStateOf(initial?.countRuleEnum() ?: CountMeasureRule.TARGET_ONLY)
    var categoryId by mutableStateOf(initial?.categoryId ?: 0L)
    var monthlyDay by mutableIntStateOf(initial?.monthlyDay ?: 1)
    var plannedMinutesText by mutableStateOf(initial?.plannedMinutes?.toString() ?: "")
    var plannedMinutesError by mutableStateOf<String?>(null)
    var startText by mutableStateOf(initial?.startEpochDay?.takeIf { it > 0 }?.let { java.time.LocalDate.ofEpochDay(it).toString() } ?: "")
    var endText by mutableStateOf(initial?.endEpochDay?.takeIf { it > 0 }?.let { java.time.LocalDate.ofEpochDay(it).toString() } ?: "")
    var paused by mutableStateOf(initial?.paused ?: false)
    var emojiText by mutableStateOf(initial?.icon ?: "")
    var pointsError by mutableStateOf<String?>(null)
    var showTypeChangeConfirm by mutableStateOf(false)
    var pendingDraft by mutableStateOf<HabitEntity?>(null)
    var hexText by mutableStateOf(String.format("#%06X", (initial?.color ?: HABIT_COLORS[1]) and 0xFFFFFF))
    var hexError by mutableStateOf<String?>(null)
    var nameError by mutableStateOf<String?>(null)
    var permissionMessage by mutableStateOf<String?>(null)
    var scheduleError by mutableStateOf<String?>(null)
    var showTimePicker by mutableStateOf(false)
    var showDeleteConfirm by mutableStateOf(false)
    var showIconPicker by mutableStateOf(false)
    var showReminderControls by mutableStateOf(false)
    var showCategoryPicker by mutableStateOf(false)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitFormScreen(
    initial: HabitEntity?,
    onBack: () -> Unit,
    onSave: (HabitEntity) -> Unit,
    onDelete: (Long) -> Unit,
    modifier: Modifier = Modifier,
    categories: List<CategoryEntity> = emptyList(),
    balance: Long = 0L
) {
    val context = LocalContext.current
    val form = remember(initial?.id) { HabitFormState(initial) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            form.reminderEnabled = true
            form.permissionMessage = null
        } else {
            form.reminderEnabled = false
            form.permissionMessage = "Notifications are not allowed, so reminders stay off. You can allow them in Android Settings > Apps > LevelUp > Notifications."
        }
    }

    fun enableReminder() {
        form.permissionMessage = null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            form.reminderEnabled = true
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            form.reminderEnabled = true
        } else {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun save() {
        val trimmed = form.name.trim()
        if (trimmed.isEmpty()) {
            form.nameError = "Give the habit a name."
            return
        }
        form.nameError = null
        if (form.scheduleType == ScheduleType.WEEKDAYS && form.weekdays == 0) {
            form.scheduleError = "Pick at least one weekday for this schedule."
            return
        }
        form.scheduleError = null
        val reward = BalanceLogic.parsePoints(form.rewardText)
        val missedP = BalanceLogic.parsePoints(form.missedPenaltyText)
        val avoid = BalanceLogic.parsePoints(form.avoidanceRewardText)
        val occurP = BalanceLogic.parsePoints(form.occurrencePenaltyText)
        val customEvery = BalanceLogic.parsePoints(form.customEveryText)
        if (reward == null || missedP == null || avoid == null || occurP == null || customEvery == null) {
            form.pointsError = "Points must be whole numbers (commas are OK). Large values are fine."
            return
        }
        if (form.habitType == HabitType.GOOD && (reward < 0 || missedP < 0)) {
            form.pointsError = "Reward and missed penalty: enter 0 or more. The penalty is applied as negative automatically."
            return
        }
        if (customEvery < 1) {
            form.pointsError = "Custom penalty frequency must be at least 1."
            return
        }
        form.pointsError = null
        val effectiveTrack = if (form.habitType == HabitType.BAD) TrackType.QUIT else form.trackType
        val parsedTarget = form.targetText.replace(",", "").toDoubleOrNull()
        if ((effectiveTrack == TrackType.COUNT || effectiveTrack == TrackType.MEASURE) && (parsedTarget == null || !parsedTarget.isFinite() || parsedTarget <= 0)) {
            form.pointsError = "Target must be a number greater than 0 for Count/Measure habits."
            return
        }
        val startDay = if (form.startText.isBlank()) 0L else runCatching { java.time.LocalDate.parse(form.startText.trim()).toEpochDay() }.getOrNull()
        val endDay = if (form.endText.isBlank()) 0L else runCatching { java.time.LocalDate.parse(form.endText.trim()).toEpochDay() }.getOrNull()
        if (form.startText.isNotBlank() && startDay == null) { form.scheduleError = "Start date must look like 2026-12-21."; return }
        if (form.endText.isNotBlank() && endDay == null) { form.scheduleError = "End date must look like 2027-01-31, or leave it blank."; return }
        if (startDay == 0L && form.startText.isNotBlank()) { form.scheduleError = "Start date is invalid."; return }
        if (endDay != null && endDay > 0 && startDay != null && startDay > 0 && endDay < startDay) { form.scheduleError = "End date is before the start date."; return }
        form.scheduleError = null
        val plannedMinutes = if (form.plannedMinutesText.isBlank()) null else form.plannedMinutesText.trim().toIntOrNull()
        if (form.plannedMinutesText.isNotBlank() && (plannedMinutes == null || plannedMinutes !in 1..1440)) {
            form.plannedMinutesError = "Use 1–1440 minutes, or leave duration blank if unknown."
            return
        }
        form.plannedMinutesError = null
        val draft = HabitEntity(
            id = initial?.id ?: 0L,
            name = trimmed,
            description = form.description.trim(),
            icon = form.emojiText.trim().take(4).ifBlank { form.icon },
            color = form.color,
            scheduleType = form.scheduleType.name,
            weekdaysMask = if (form.scheduleType == ScheduleType.WEEKDAYS) form.weekdays else (initial?.weekdaysMask ?: 0),
            weeklyTarget = form.weeklyTarget.coerceIn(1, 7),
            customIntervalDays = form.customInterval.coerceIn(1, 30),
            reminderEnabled = form.reminderEnabled,
            reminderMinutes = form.reminderMinutes.coerceIn(0, 1439),
            sortOrder = initial?.sortOrder ?: 0,
            createdAt = initial?.createdAt ?: System.currentTimeMillis(),
            habitType = form.habitType.name,
            rewardPoints = kotlin.math.abs(reward),
            missedPenalty = kotlin.math.abs(missedP),
            avoidanceReward = kotlin.math.abs(avoid),
            occurrencePenalty = kotlin.math.abs(occurP),
            penaltyFrequency = form.penaltyFrequency.name,
            customPenaltyEvery = customEvery,
            scoringStartEpochDay = initial?.scoringStartEpochDay ?: 0,
            trackType = effectiveTrack.name,
            targetValue = parsedTarget?.takeIf { it.isFinite() && it > 0 } ?: 1.0,
            unit = form.unitText.trim(),
            countRule = form.countRule.name,
            categoryId = form.categoryId,
            archived = initial?.archived ?: false,
            paused = form.paused,
            startEpochDay = startDay ?: 0L,
            endEpochDay = if (form.endText.isBlank()) 0L else (endDay ?: 0L),
            monthlyDay = form.monthlyDay.coerceIn(1, 28),
            plannedMinutes = plannedMinutes
        )
        if (initial != null && initial.type() != form.habitType) {
            form.pendingDraft = draft
            form.showTypeChangeConfirm = true
        } else {
            onSave(draft)
        }
    }

    val previewIcon = form.emojiText.trim().take(4).ifBlank { form.icon }
    val previewVector = vectorForStoredIcon(previewIcon)
    val selectedCategoryName = categories.firstOrNull { it.id == form.categoryId }?.name ?: "None"
    val scheduleLabel = when (form.scheduleType) {
        ScheduleType.DAILY -> "Daily"
        ScheduleType.WEEKDAYS -> "Selected weekdays"
        ScheduleType.WEEKLY -> "Weekly \u00B7 ${form.weeklyTarget}x"
        ScheduleType.CUSTOM -> "Every ${form.customInterval} day${if (form.customInterval == 1) "" else "s"}"
        ScheduleType.MONTHLY -> "Monthly \u00B7 day ${form.monthlyDay}"
    }
    val reminderSummary = if (!form.reminderEnabled) "Off" else "$scheduleLabel \u00B7 ${formatMinutes(form.reminderMinutes)}"

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HabitFormHeader(isNew = initial == null, onBack = onBack, balance = balance)
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .imePadding().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                HabitTypeSection(form = form)

                HabitIdentitySection(form = form)

                HabitColorSection(form = form)

                HabitIconSection(form = form, previewIcon = previewIcon, previewVector = previewVector)

                HabitPointsSection(form = form)

                HabitTrackingSection(form = form)

                HabitScheduleSection(form = form)

                HabitTimeBudgetSection(form = form)

                HabitReminderSection(form = form, reminderSummary = reminderSummary, onEnableReminder = { enableReminder() })

                HabitCategorySection(form = form, selectedCategoryName = selectedCategoryName)

                if (initial != null) {
                    HabitDeleteSection(form = form)
                }
                Spacer(Modifier.height(112.dp))
            }
        }
        if (!form.showIconPicker) {
            Button(
                onClick = { save() },
                shape = RoundedCornerShape(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Color.White),
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .background(Brush.verticalGradient(listOf(Color(0xFF8B7CFF), Color(0xFF7F6BEF))), RoundedCornerShape(50.dp))
                    .navigationBarsPadding().imePadding().heightIn(min = 48.dp)
            ) {
                Text(if (initial == null) "Add Habit" else "Save changes", style = MaterialTheme.typography.labelLarge)
            }
        }
        if (form.showIconPicker) {
            IconPickerScreen(
                currentIcon = previewIcon,
                onBack = { form.showIconPicker = false },
                onPickVector = { key -> form.icon = "ic:$key"; form.emojiText = ""; form.showIconPicker = false },
                onPickEmoji = { emoji -> form.emojiText = emoji; form.icon = emoji; form.showIconPicker = false },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (form.showCategoryPicker) {
        HabitCategoryPickerDialog(form = form, categories = categories)
    }
    if (form.showTimePicker) {
        HabitTimePickerDialog(form = form)
    }
    if (form.showTypeChangeConfirm) {
        HabitTypeChangeDialog(form = form, onSave = onSave)
    }
    if (form.showDeleteConfirm && initial != null) {
        HabitDeleteConfirmDialog(
            habitName = initial.name,
            onDismiss = { form.showDeleteConfirm = false },
            onDelete = { onDelete(initial.id) }
        )
    }
}

@Composable
private fun HabitFormHeader(isNew: Boolean, onBack: () -> Unit, balance: Long) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), CircleShape)
                .clickable { onBack() }.semantics { contentDescription = "Back" },
            contentAlignment = Alignment.Center
        ) { Text("\u2190", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            if (isNew) "New Habit" else "Edit Habit",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
            maxLines = 1
        )
        BalanceHeaderPill(balance = balance, onClick = null)
    }
}

@Composable
private fun HabitIconSection(form: HabitFormState, previewIcon: String, previewVector: ImageVector?) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        Box(
                            modifier = Modifier.size(68.dp).clip(CircleShape).background(Color(form.color))
                                .clickable { form.showIconPicker = true }
                                .semantics { contentDescription = "Habit icon, tap to change" },
                            contentAlignment = Alignment.Center
                        ) {
                            if (previewVector != null) {
                                Icon(previewVector, contentDescription = previewIcon, tint = textColorFor(form.color), modifier = Modifier.size(32.dp))
                            } else {
                                Text(previewIcon, color = textColorFor(form.color), fontSize = if (previewIcon.length > 1) 22.sp else 28.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Box(
                            modifier = Modifier.size(38.dp).clip(CircleShape).background(Color(0xFF3B82F6))
                                .clickable { form.showIconPicker = true }
                                .semantics { contentDescription = "Change icon" },
                            contentAlignment = Alignment.Center
                        ) { Text("\u270E", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold) }
                    }
                    TextButton(onClick = { form.showIconPicker = true }) {
                        Text("Change icon", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedTextField(
                        value = form.emojiText,
                        onValueChange = { form.emojiText = it },
                        label = { Text("Custom emoji (optional)") },
                        supportingText = { Text("Or type any emoji/symbol — this is what shows on the card.") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedSupportingTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unfocusedSupportingTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth(0.72f)
                    )
                }
}

@Composable
private fun HabitIdentitySection(form: HabitFormState) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FormLabel("Name")
                    RoundField(
                        value = form.name,
                        onValueChange = { form.name = it; if (it.isNotBlank()) form.nameError = null },
                        placeholder = "Habit name",
                        isError = form.nameError != null,
                        supportingText = form.nameError,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FormLabel("Description")
                    RoundField(
                        value = form.description,
                        onValueChange = { form.description = it },
                        placeholder = "Why it matters (optional)",
                        singleLine = false,
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
}

@Composable
private fun HabitColorSection(form: HabitFormState) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FormLabel("Colour")
                    HABIT_COLORS.chunked(6).forEach { rowColors ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowColors.forEach { candidate ->
                                val selected = form.color == candidate
                                Box(
                                    modifier = Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(16.dp))
                                        .background(Color(candidate))
                                        .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(16.dp)) else Modifier)
                                        .clickable { form.color = candidate; form.hexText = String.format("#%06X", candidate and 0xFFFFFF); form.hexError = null }
                                        .semantics { contentDescription = "Color ${candidate}" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) Text("\u2713", color = textColorFor(candidate), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                                }
                            }
                            repeat(6 - rowColors.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RoundField(
                            value = form.hexText,
                            onValueChange = { form.hexText = it; form.hexError = null },
                            placeholder = "Custom hex, e.g. #2196F3",
                            isError = form.hexError != null,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = {
                            val cleaned = form.hexText.trim().removePrefix("#")
                            val parsed = if (cleaned.length == 6) cleaned.toIntOrNull(16) else null
                            if (parsed == null) {
                                form.hexError = "Use 6 hex digits, like #2196F3."
                            } else {
                                form.color = (0xFF000000L or parsed.toLong()).toInt()
                                form.hexText = "#" + cleaned.uppercase()
                            }
                        }) { Text("Apply") }
                    }
                    form.hexError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
}

@Composable
private fun HabitTypeSection(form: HabitFormState) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FormLabel("Habit Type")
                    SegmentedPill(
                        options = listOf(HabitType.GOOD to "Good habit", HabitType.BAD to "Bad habit"),
                        selected = form.habitType,
                        onSelect = { form.habitType = it }
                    )
                    Text(
                        if (form.habitType == HabitType.GOOD)
                            "Completed on scheduled days earns points. Missing a scheduled day can deduct points."
                        else
                            "Mark a day avoided to earn points. Record each slip yourself \u2014 points are only deducted when you record an occurrence.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
}


@Composable
private fun HabitPointsSection(form: HabitFormState) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FormLabel("Points")
                    if (form.habitType == HabitType.GOOD) {
                        RoundField(value = form.rewardText, onValueChange = { form.rewardText = it; form.pointsError = null }, placeholder = "Completion reward (points)", supportingText = "Added every time you complete it on a scheduled day. 0 is allowed.", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                        RoundField(value = form.missedPenaltyText, onValueChange = { form.missedPenaltyText = it; form.pointsError = null }, placeholder = "Missed penalty (points, deducted)", supportingText = "Deducted once per missed scheduled day, or once per missed week for weekly habits. 0 is allowed; large values like 10000 are fine.", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    } else {
                        RoundField(value = form.avoidanceRewardText, onValueChange = { form.avoidanceRewardText = it; form.pointsError = null }, placeholder = "Avoidance reward (points)", supportingText = "Earned once per eligible day (or week, for weekly habits) when you mark it avoided. Never paid twice for the same period.", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                        RoundField(value = form.occurrencePenaltyText, onValueChange = { form.occurrencePenaltyText = it; form.pointsError = null }, placeholder = "Occurrence penalty (points, deducted)", supportingText = "Deducted when you record an occurrence. Large values like 10000 are supported.", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                        FormLabel("Penalty Frequency")
                        ScheduleOptionRow(selected = form.penaltyFrequency == PenaltyFrequency.PER_OCCURRENCE, title = "Every occurrence", subtitle = "Deduct the penalty each time you record one", onClick = { form.penaltyFrequency = PenaltyFrequency.PER_OCCURRENCE })
                        ScheduleOptionRow(selected = form.penaltyFrequency == PenaltyFrequency.PER_DAY, title = "Once per day", subtitle = "Deduct once on the first occurrence of that day", onClick = { form.penaltyFrequency = PenaltyFrequency.PER_DAY })
                        ScheduleOptionRow(selected = form.penaltyFrequency == PenaltyFrequency.CUSTOM, title = "Custom", subtitle = "Deduct only on every Nth occurrence that day", onClick = { form.penaltyFrequency = PenaltyFrequency.CUSTOM })
                        if (form.penaltyFrequency == PenaltyFrequency.CUSTOM) {
                            RoundField(value = form.customEveryText, onValueChange = { form.customEveryText = it; form.pointsError = null }, placeholder = "Deduct on every Nth occurrence", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                        }
                    }
                    Text("Changing points or type later only affects future events. Past balance history is never recalculated.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
}

@Composable
private fun HabitTrackingSection(form: HabitFormState) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FormLabel("Tracking")
                    if (form.habitType == HabitType.BAD) {
                        Text("Bad habits use Quit tracking: record occurrences manually, and mark a scheduled day avoided when you get through it. The app never assumes an occurrence.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    } else {
                        SegmentedPill(
                            options = listOf(TrackType.YES_NO to "Yes / No", TrackType.COUNT to "Count", TrackType.MEASURE to "Measure"),
                            selected = form.trackType,
                            onSelect = { form.trackType = it }
                        )
                        Text(
                            when (form.trackType) {
                                TrackType.YES_NO -> "A scheduled day counts as done when you tap it."
                                TrackType.COUNT -> "Add up to your daily target \u2014 points follow the rule you pick below."
                                TrackType.MEASURE -> "Record a decimal amount each day and watch progress toward your target."
                                TrackType.QUIT -> "Quit habits are tracked by recording occurrences and avoided days."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (form.trackType == TrackType.COUNT || form.trackType == TrackType.MEASURE) {
                            RoundField(value = form.targetText, onValueChange = { form.targetText = it; form.pointsError = null }, placeholder = "Daily target", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                            RoundField(value = form.unitText, onValueChange = { form.unitText = it }, placeholder = "Unit (e.g. pages, km, hours, glasses)", modifier = Modifier.fillMaxWidth())
                            FormLabel("Points Rule")
                            ScheduleOptionRow(selected = form.countRule == CountMeasureRule.TARGET_ONLY, title = "Earn only at target", subtitle = "Full completion reward once, when the daily target is reached", onClick = { form.countRule = CountMeasureRule.TARGET_ONLY })
                            ScheduleOptionRow(selected = form.countRule == CountMeasureRule.PROPORTIONAL, title = "Proportional points", subtitle = "Points grow with progress toward the target (adjustable up or down)", onClick = { form.countRule = CountMeasureRule.PROPORTIONAL })
                            ScheduleOptionRow(selected = form.countRule == CountMeasureRule.TARGET_PLUS_PENALTY, title = "Target + missed penalty", subtitle = "Reward at target; the missed penalty applies if the target is missed", onClick = { form.countRule = CountMeasureRule.TARGET_PLUS_PENALTY })
                        }
                    }
                }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HabitScheduleSection(form: HabitFormState) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FormLabel("Schedule")
                    ScheduleOptionRow(selected = form.scheduleType == ScheduleType.DAILY, title = "Daily", subtitle = "Every day", onClick = { form.scheduleType = ScheduleType.DAILY })
                    ScheduleOptionRow(selected = form.scheduleType == ScheduleType.WEEKDAYS, title = "Selected weekdays", subtitle = "Pick the days below", onClick = { form.scheduleType = ScheduleType.WEEKDAYS })
                    if (form.scheduleType == ScheduleType.WEEKDAYS) {
                        val dayLabels = listOf(1 to "Mon", 2 to "Tue", 4 to "Wed", 8 to "Thu", 16 to "Fri", 32 to "Sat", 64 to "Sun")
                        FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            dayLabels.forEach { (bit, label) ->
                                FilterChip(selected = (form.weekdays and bit) != 0, onClick = { form.weekdays = form.weekdays xor bit; form.scheduleError = null }, label = { Text(label) })
                            }
                        }
                        if (form.weekdays == 0) Text("Pick at least one day.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    ScheduleOptionRow(selected = form.scheduleType == ScheduleType.WEEKLY, title = "Weekly frequency", subtitle = "A set number of times each week", onClick = { form.scheduleType = ScheduleType.WEEKLY })
                    if (form.scheduleType == ScheduleType.WEEKLY) {
                        StepperRow(label = "Times per week", value = form.weeklyTarget.toString(), onMinus = { form.weeklyTarget = (form.weeklyTarget - 1).coerceAtLeast(1) }, onPlus = { form.weeklyTarget = (form.weeklyTarget + 1).coerceAtMost(7) }, minusEnabled = form.weeklyTarget > 1, plusEnabled = form.weeklyTarget < 7)
                    }
                    ScheduleOptionRow(selected = form.scheduleType == ScheduleType.CUSTOM, title = "Custom interval", subtitle = "Every N days from the start date", onClick = { form.scheduleType = ScheduleType.CUSTOM })
                    if (form.scheduleType == ScheduleType.CUSTOM) {
                        StepperRow(label = "Every (days)", value = form.customInterval.toString(), onMinus = { form.customInterval = (form.customInterval - 1).coerceAtLeast(1) }, onPlus = { form.customInterval = (form.customInterval + 1).coerceAtMost(30) }, minusEnabled = form.customInterval > 1, plusEnabled = form.customInterval < 30)
                    }
                    ScheduleOptionRow(selected = form.scheduleType == ScheduleType.MONTHLY, title = "Monthly", subtitle = "Once a month on a chosen day", onClick = { form.scheduleType = ScheduleType.MONTHLY })
                    if (form.scheduleType == ScheduleType.MONTHLY) {
                        StepperRow(label = "Day of month", value = form.monthlyDay.toString(), onMinus = { form.monthlyDay = (form.monthlyDay - 1).coerceAtLeast(1) }, onPlus = { form.monthlyDay = (form.monthlyDay + 1).coerceAtMost(28) }, minusEnabled = form.monthlyDay > 1, plusEnabled = form.monthlyDay < 28)
                    }
                    RoundField(value = form.startText, onValueChange = { form.startText = it; form.scheduleError = null }, placeholder = "Start date (optional, yyyy-MM-dd)", modifier = Modifier.fillMaxWidth())
                    RoundField(value = form.endText, onValueChange = { form.endText = it; form.scheduleError = null }, placeholder = "End date (optional, blank = no end)", modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Paused (rest period \u2014 no missed penalties, streaks preserved)", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = form.paused, onCheckedChange = { form.paused = it })
                    }
                    Text("You can also skip a single scheduled day from Calendar or the habit detail \u2014 skipped days are not missed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val scheduleSummaryText = when (form.scheduleType) {
                        ScheduleType.DAILY -> "Target: complete on every scheduled day."
                        ScheduleType.WEEKDAYS -> "Target: complete on each selected weekday."
                        ScheduleType.WEEKLY -> "Target: ${form.weeklyTarget} completions per week."
                        ScheduleType.CUSTOM -> "Target: complete every ${form.customInterval} day${if (form.customInterval == 1) "" else "s"}."
                        ScheduleType.MONTHLY -> "Target: complete on day ${form.monthlyDay} of each month."
                    }
                    Text(scheduleSummaryText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    form.scheduleError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                }
}

@Composable
private fun HabitTimeBudgetSection(form: HabitFormState) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FormLabel("Planned duration · optional")
        RoundField(
            value = form.plannedMinutesText,
            onValueChange = { form.plannedMinutesText = it.filter(Char::isDigit).take(4); form.plannedMinutesError = null },
            placeholder = "Minutes per scheduled task",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Text("Leave blank if unknown. Enter 1–1440 minutes; reminder time is not used as a duration.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        form.plannedMinutesError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun HabitReminderSection(form: HabitFormState, reminderSummary: String, onEnableReminder: () -> Unit) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FormLabel("Reminder")
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { form.showReminderControls = !form.showReminderControls }
                            .padding(horizontal = 18.dp, vertical = 16.dp)
                            .semantics { contentDescription = "Reminder $reminderSummary" },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(reminderSummary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text("\u203A", fontSize = 24.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (form.showReminderControls) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Remind me", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Switch(checked = form.reminderEnabled, onCheckedChange = { enabled -> if (enabled) onEnableReminder() else form.reminderEnabled = false })
                        }
                        if (form.reminderEnabled) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("At", style = MaterialTheme.typography.bodyMedium)
                                OutlinedButton(onClick = { form.showTimePicker = true }) { Text(formatMinutes(form.reminderMinutes)) }
                                Text("On scheduled days", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        form.permissionMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                    }
                }
}

@Composable
private fun HabitCategorySection(form: HabitFormState, selectedCategoryName: String) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FormLabel("Categories")
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { form.showCategoryPicker = true }
                            .padding(horizontal = 18.dp, vertical = 16.dp)
                            .semantics { contentDescription = "Category $selectedCategoryName" },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(selectedCategoryName, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text("\u203A", fontSize = 24.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Manage categories from the Habits tab.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
}

@Composable
private fun HabitDeleteSection(form: HabitFormState) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { form.showDeleteConfirm = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text("Delete habit", color = MaterialTheme.colorScheme.error)
                        }
                        Text("Saving edits keeps the habit's history. Deleting removes the habit and all of its completions.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
}

@Composable
private fun HabitCategoryPickerDialog(form: HabitFormState, categories: List<CategoryEntity>) {
        AlertDialog(
            onDismissRequest = { form.showCategoryPicker = false },
            title = { Text("Category") },
            text = {
                Column(modifier = Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (categories.isEmpty()) {
                        Text("No categories yet. Create one from the Habits tab, then pick it here.", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { form.categoryId = 0L; form.showCategoryPicker = false }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = form.categoryId == 0L, onClick = { form.categoryId = 0L; form.showCategoryPicker = false })
                            Text("None", modifier = Modifier.padding(start = 8.dp))
                        }
                        categories.forEach { cat ->
                            Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { form.categoryId = cat.id; form.showCategoryPicker = false }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = form.categoryId == cat.id, onClick = { form.categoryId = cat.id; form.showCategoryPicker = false })
                                Text(cat.name, modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { form.showCategoryPicker = false }) { Text("Close") } }
        )
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun HabitTimePickerDialog(form: HabitFormState) {
        val pickerState = rememberTimePickerState(
            initialHour = (form.reminderMinutes / 60) % 24,
            initialMinute = form.reminderMinutes % 60,
            is24Hour = false
        )
        Dialog(onDismissRequest = { form.showTimePicker = false }) {
            Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    TimePicker(state = pickerState)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { form.showTimePicker = false }) { Text("Cancel") }
                        TextButton(onClick = {
                            form.reminderMinutes = pickerState.hour * 60 + pickerState.minute
                            form.showTimePicker = false
                        }) { Text("OK") }
                    }
                }
            }
        }
}

@Composable
private fun HabitTypeChangeDialog(form: HabitFormState, onSave: (HabitEntity) -> Unit) {
        AlertDialog(
            onDismissRequest = { form.showTypeChangeConfirm = false; form.pendingDraft = null },
            title = { Text("Change habit type?") },
            text = { Text("This habit will become a ${if (form.habitType == HabitType.BAD) "bad" else "good"} habit from now on. Past completions and balance history stay exactly as they are — new points only apply to future events.") },
            confirmButton = {
                TextButton(onClick = {
                    form.showTypeChangeConfirm = false
                    form.pendingDraft?.let { onSave(it) }
                    form.pendingDraft = null
                }) { Text("Change type & save") }
            },
            dismissButton = {
                TextButton(onClick = { form.showTypeChangeConfirm = false; form.pendingDraft = null }) { Text("Cancel") }
            }
        )
}

@Composable
private fun HabitDeleteConfirmDialog(habitName: String, onDismiss: () -> Unit, onDelete: () -> Unit) {
        AlertDialog(
            onDismissRequest = { onDismiss() },
            title = { Text("Delete ${habitName}?") },
            text = { Text("This permanently deletes the habit and its history.") },
            confirmButton = {
                TextButton(onClick = { onDismiss(); onDelete() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { onDismiss() }) { Text("Cancel") }
            }
        )
}


@Composable
private fun ScheduleOptionRow(
    selected: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium)
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
            )
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)
    ) {
        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = onClick)
            Column(modifier = Modifier.padding(start = 8.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StepperRow(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusEnabled: Boolean,
    plusEnabled: Boolean
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = onMinus, enabled = minusEnabled, colors = readableDisabledOutlinedButtonColors(), modifier = Modifier.heightIn(min = 48.dp)) { Text("\u2212") }
        Text(value, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
        OutlinedButton(onClick = onPlus, enabled = plusEnabled, colors = readableDisabledOutlinedButtonColors(), modifier = Modifier.heightIn(min = 48.dp)) { Text("+") }
    }
}


@Composable
private fun FormLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoundField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    isError: Boolean = false,
    supportingText: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        singleLine = singleLine,
        minLines = minLines,
        isError = isError,
        supportingText = supportingText?.let { { Text(it) } },
        keyboardOptions = keyboardOptions,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            focusedBorderColor = Color.Transparent,
            unfocusedBorderColor = Color.Transparent,
            errorBorderColor = MaterialTheme.colorScheme.error,
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            disabledTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            focusedSupportingTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unfocusedSupportingTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            errorSupportingTextColor = MaterialTheme.colorScheme.error
        ),
        textStyle = MaterialTheme.typography.bodyLarge,
        modifier = modifier
    )
}

@Composable
private fun <T> SegmentedPill(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(50.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (value, label) ->
            val isSelected = selected == value
            val bg by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
                label = "segmented"
            )
            Box(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(50.dp)).background(bg)
                    .clickable { onSelect(value) }
                    .padding(vertical = 12.dp, horizontal = 6.dp)
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}
