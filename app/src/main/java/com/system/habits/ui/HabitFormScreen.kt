package com.system.habits.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Color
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitFormScreen(
    initial: HabitEntity?,
    onBack: () -> Unit,
    onSave: (HabitEntity) -> Unit,
    onDelete: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var description by remember(initial?.id) { mutableStateOf(initial?.description ?: "") }
    var icon by remember(initial?.id) { mutableStateOf(initial?.icon ?: HABIT_ICONS[0]) }
    var color by remember(initial?.id) { mutableIntStateOf(initial?.color ?: HABIT_COLORS[1]) }
    var scheduleType by remember(initial?.id) { mutableStateOf(initial?.schedule() ?: ScheduleType.DAILY) }
    var weekdays by remember(initial?.id) {
        mutableStateOf(
            if (initial != null && initial.schedule() == ScheduleType.WEEKDAYS) initial.weekdaysMask else (1 or 2 or 4 or 8 or 16)
        )
    }
    var weeklyTarget by remember(initial?.id) { mutableIntStateOf(initial?.weeklyTarget?.coerceIn(1, 7) ?: 3) }
    var customInterval by remember(initial?.id) { mutableIntStateOf(initial?.customIntervalDays?.coerceIn(1, 30) ?: 2) }
    var reminderEnabled by remember(initial?.id) { mutableStateOf(initial?.reminderEnabled ?: false) }
    var reminderMinutes by remember(initial?.id) { mutableIntStateOf(initial?.reminderMinutes ?: 450) }
    var habitType by remember(initial?.id) { mutableStateOf(initial?.type() ?: HabitType.GOOD) }
    var rewardText by remember(initial?.id) { mutableStateOf((initial?.rewardPoints ?: 0).toString()) }
    var missedPenaltyText by remember(initial?.id) { mutableStateOf((initial?.missedPenalty ?: 0).toString()) }
    var avoidanceRewardText by remember(initial?.id) { mutableStateOf((initial?.avoidanceReward ?: 0).toString()) }
    var occurrencePenaltyText by remember(initial?.id) { mutableStateOf((initial?.occurrencePenalty ?: 0).toString()) }
    var penaltyFrequency by remember(initial?.id) { mutableStateOf(initial?.penaltyFreq() ?: PenaltyFrequency.PER_OCCURRENCE) }
    var customEveryText by remember(initial?.id) { mutableStateOf((initial?.customPenaltyEvery ?: 1).toString()) }
    var pointsError by remember(initial?.id) { mutableStateOf<String?>(null) }
    var showTypeChangeConfirm by remember { mutableStateOf(false) }
    var pendingDraft by remember { mutableStateOf<HabitEntity?>(null) }
    var hexText by remember(initial?.id) { mutableStateOf(String.format("#%06X", (initial?.color ?: HABIT_COLORS[1]) and 0xFFFFFF)) }
    var hexError by remember(initial?.id) { mutableStateOf<String?>(null) }
    var nameError by remember(initial?.id) { mutableStateOf<String?>(null) }
    var permissionMessage by remember(initial?.id) { mutableStateOf<String?>(null) }
    var scheduleError by remember(initial?.id) { mutableStateOf<String?>(null) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            reminderEnabled = true
            permissionMessage = null
        } else {
            reminderEnabled = false
            permissionMessage = "Notifications are not allowed, so reminders stay off. You can allow them in Android Settings > Apps > System > Notifications."
        }
    }

    fun enableReminder() {
        permissionMessage = null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            reminderEnabled = true
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            reminderEnabled = true
        } else {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun save() {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            nameError = "Give the habit a name."
            return
        }
        nameError = null
        if (scheduleType == ScheduleType.WEEKDAYS && weekdays == 0) {
            scheduleError = "Pick at least one weekday for this schedule."
            return
        }
        scheduleError = null
        val reward = BalanceLogic.parsePoints(rewardText)
        val missedP = BalanceLogic.parsePoints(missedPenaltyText)
        val avoid = BalanceLogic.parsePoints(avoidanceRewardText)
        val occurP = BalanceLogic.parsePoints(occurrencePenaltyText)
        val customEvery = BalanceLogic.parsePoints(customEveryText)
        if (reward == null || missedP == null || avoid == null || occurP == null || customEvery == null) {
            pointsError = "Points must be whole numbers (commas are OK). Large values are fine."
            return
        }
        if (habitType == HabitType.GOOD && (reward < 0 || missedP < 0)) {
            pointsError = "Reward and missed penalty: enter 0 or more. The penalty is applied as negative automatically."
            return
        }
        if (customEvery < 1) {
            pointsError = "Custom penalty frequency must be at least 1."
            return
        }
        pointsError = null
        val draft = HabitEntity(
            id = initial?.id ?: 0L,
            name = trimmed,
            description = description.trim(),
            icon = icon,
            color = color,
            scheduleType = scheduleType.name,
            weekdaysMask = if (scheduleType == ScheduleType.WEEKDAYS) weekdays else (initial?.weekdaysMask ?: 0),
            weeklyTarget = weeklyTarget.coerceIn(1, 7),
            customIntervalDays = customInterval.coerceIn(1, 30),
            reminderEnabled = reminderEnabled,
            reminderMinutes = reminderMinutes.coerceIn(0, 1439),
            sortOrder = initial?.sortOrder ?: 0,
            createdAt = initial?.createdAt ?: System.currentTimeMillis(),
            habitType = habitType.name,
            rewardPoints = kotlin.math.abs(reward),
            missedPenalty = kotlin.math.abs(missedP),
            avoidanceReward = kotlin.math.abs(avoid),
            occurrencePenalty = kotlin.math.abs(occurP),
            penaltyFrequency = penaltyFrequency.name,
            customPenaltyEvery = customEvery,
            scoringStartEpochDay = initial?.scoringStartEpochDay ?: 0
        )
        if (initial != null && initial.type() != habitType) {
            pendingDraft = draft
            showTypeChangeConfirm = true
        } else {
            onSave(draft)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Back" }) {
                Text("\u2190", fontSize = 24.sp)
            }
            Text(
                if (initial == null) "New habit" else "Edit habit",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { save() }) { Text("Save", fontWeight = FontWeight.SemiBold) }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; if (it.isNotBlank()) nameError = null },
                label = { Text("Name *") },
                singleLine = true,
                isError = nameError != null,
                supportingText = { nameError?.let { Text(it, color = MaterialTheme.colorScheme.error) } },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (optional)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeader("Icon")
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HABIT_ICONS.forEach { candidate ->
                    val selected = icon == candidate
                    Box(
                        modifier = Modifier
                            .then(
                                if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                                else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                            )
                            .clickable { icon = candidate }
                            .semantics { contentDescription = "Icon $candidate" },
                        contentAlignment = Alignment.Center
                    ) {
                        HabitIconTile(candidate, color, size = 48.dp)
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeader("Colour")
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HABIT_COLORS.forEachIndexed { index, candidate ->
                    val selected = color == candidate
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color(candidate))
                            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                            .clickable { color = candidate; hexText = String.format("#%06X", candidate and 0xFFFFFF); hexError = null }
                            .semantics { contentDescription = HABIT_COLOR_NAMES[index] },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) Text("\u2713", color = textColorFor(candidate), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = hexText,
                    onValueChange = { hexText = it; hexError = null },
                    label = { Text("Custom hex") },
                    singleLine = true,
                    isError = hexError != null,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = {
                    val cleaned = hexText.trim().removePrefix("#")
                    val parsed = if (cleaned.length == 6) cleaned.toIntOrNull(16) else null
                    if (parsed == null) {
                        hexError = "Use 6 hex digits, like #2196F3."
                    } else {
                        color = (0xFF000000L or parsed.toLong()).toInt()
                        hexText = "#" + cleaned.uppercase()
                    }
                }) { Text("Apply") }
            }
            hexError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeader("Habit type *")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = habitType == HabitType.GOOD,
                    onClick = { habitType = HabitType.GOOD },
                    label = { Text("Good habit") }
                )
                FilterChip(
                    selected = habitType == HabitType.BAD,
                    onClick = { habitType = HabitType.BAD },
                    label = { Text("Bad habit") }
                )
            }
            Text(
                if (habitType == HabitType.GOOD) "Completing it earns points; missing a scheduled day can deduct points."
                else "Avoiding it earns points; each recorded occurrence can deduct points. Occurrences are only counted when you tap them.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (habitType == HabitType.GOOD) {
                OutlinedTextField(
                    value = rewardText,
                    onValueChange = { rewardText = it; pointsError = null },
                    label = { Text("Completion reward (points)") },
                    supportingText = { Text("Added every time you complete it on a scheduled day. 0 is allowed.") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = missedPenaltyText,
                    onValueChange = { missedPenaltyText = it; pointsError = null },
                    label = { Text("Missed penalty (points, deducted)") },
                    supportingText = { Text("Deducted once per missed scheduled day, or once per missed week for weekly habits. 0 is allowed; large values like 10000 are fine.") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                OutlinedTextField(
                    value = avoidanceRewardText,
                    onValueChange = { avoidanceRewardText = it; pointsError = null },
                    label = { Text("Avoidance reward (points)") },
                    supportingText = { Text("Earned once per eligible day (or week, for weekly habits) when you mark it avoided. Never paid twice for the same period.") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = occurrencePenaltyText,
                    onValueChange = { occurrencePenaltyText = it; pointsError = null },
                    label = { Text("Occurrence penalty (points, deducted)") },
                    supportingText = { Text("Deducted when you record an occurrence. Large values like 10000 are supported.") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                SectionHeader("Penalty frequency")
                ScheduleOptionRow(
                    selected = penaltyFrequency == PenaltyFrequency.PER_OCCURRENCE,
                    title = "Every occurrence",
                    subtitle = "Deduct the penalty each time you record one",
                    onClick = { penaltyFrequency = PenaltyFrequency.PER_OCCURRENCE }
                )
                ScheduleOptionRow(
                    selected = penaltyFrequency == PenaltyFrequency.PER_DAY,
                    title = "Once per day",
                    subtitle = "Deduct once on the first occurrence of that day",
                    onClick = { penaltyFrequency = PenaltyFrequency.PER_DAY }
                )
                ScheduleOptionRow(
                    selected = penaltyFrequency == PenaltyFrequency.CUSTOM,
                    title = "Custom",
                    subtitle = "Deduct only on every Nth occurrence that day",
                    onClick = { penaltyFrequency = PenaltyFrequency.CUSTOM }
                )
                if (penaltyFrequency == PenaltyFrequency.CUSTOM) {
                    OutlinedTextField(
                        value = customEveryText,
                        onValueChange = { customEveryText = it; pointsError = null },
                        label = { Text("Deduct on every Nth occurrence") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            pointsError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Text(
                "Changing points or type later only affects future events. Past balance history is never recalculated.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeader("Schedule")
            ScheduleOptionRow(
                selected = scheduleType == ScheduleType.DAILY,
                title = "Daily",
                subtitle = "Every day",
                onClick = { scheduleType = ScheduleType.DAILY }
            )
            ScheduleOptionRow(
                selected = scheduleType == ScheduleType.WEEKDAYS,
                title = "Selected weekdays",
                subtitle = "Pick the days below",
                onClick = { scheduleType = ScheduleType.WEEKDAYS }
            )
            if (scheduleType == ScheduleType.WEEKDAYS) {
                val dayLabels = listOf(1 to "Mon", 2 to "Tue", 4 to "Wed", 8 to "Thu", 16 to "Fri", 32 to "Sat", 64 to "Sun")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    dayLabels.take(4).forEach { (bit, label) ->
                        FilterChip(
                            selected = (weekdays and bit) != 0,
                            onClick = { weekdays = weekdays xor bit; scheduleError = null },
                            label = { Text(label) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    dayLabels.drop(4).forEach { (bit, label) ->
                        FilterChip(
                            selected = (weekdays and bit) != 0,
                            onClick = { weekdays = weekdays xor bit; scheduleError = null },
                            label = { Text(label) }
                        )
                    }
                }
                if (weekdays == 0) {
                    Text("Pick at least one day.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
            ScheduleOptionRow(
                selected = scheduleType == ScheduleType.WEEKLY,
                title = "Weekly frequency",
                subtitle = "A set number of times each week",
                onClick = { scheduleType = ScheduleType.WEEKLY }
            )
            if (scheduleType == ScheduleType.WEEKLY) {
                StepperRow(
                    label = "Times per week",
                    value = weeklyTarget.toString(),
                    onMinus = { weeklyTarget = (weeklyTarget - 1).coerceAtLeast(1) },
                    onPlus = { weeklyTarget = (weeklyTarget + 1).coerceAtMost(7) },
                    minusEnabled = weeklyTarget > 1,
                    plusEnabled = weeklyTarget < 7
                )
            }
            ScheduleOptionRow(
                selected = scheduleType == ScheduleType.CUSTOM,
                title = "Custom interval",
                subtitle = "Every N days from the start date",
                onClick = { scheduleType = ScheduleType.CUSTOM }
            )
            if (scheduleType == ScheduleType.CUSTOM) {
                StepperRow(
                    label = "Every (days)",
                    value = customInterval.toString(),
                    onMinus = { customInterval = (customInterval - 1).coerceAtLeast(1) },
                    onPlus = { customInterval = (customInterval + 1).coerceAtMost(30) },
                    minusEnabled = customInterval > 1,
                    plusEnabled = customInterval < 30
                )
            }
            val targetText = when (scheduleType) {
                ScheduleType.DAILY -> "Target: complete on every scheduled day."
                ScheduleType.WEEKDAYS -> "Target: complete on each selected weekday."
                ScheduleType.WEEKLY -> "Target: $weeklyTarget completions per week."
                ScheduleType.CUSTOM -> "Target: complete every $customInterval day${if (customInterval == 1) "" else "s"}."
            }
            Text(targetText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            scheduleError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeader("Reminder")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Remind me", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(
                    checked = reminderEnabled,
                    onCheckedChange = { enabled -> if (enabled) enableReminder() else reminderEnabled = false }
                )
            }
            if (reminderEnabled) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("At", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { showTimePicker = true }) { Text(formatMinutes(reminderMinutes)) }
                    Text(
                        "On scheduled days",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            permissionMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }

        Button(onClick = { save() }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text(if (initial == null) "Create habit" else "Save changes", fontWeight = FontWeight.SemiBold)
        }

        if (initial != null) {
            OutlinedButton(
                onClick = { showDeleteConfirm = true },
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("Delete habit", color = MaterialTheme.colorScheme.error)
            }
            Text(
                "Saving edits keeps the habit's history. Deleting removes the habit and all of its completions.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showTimePicker) {
        val pickerState = rememberTimePickerState(
            initialHour = (reminderMinutes / 60) % 24,
            initialMinute = reminderMinutes % 60,
            is24Hour = false
        )
        Dialog(onDismissRequest = { showTimePicker = false }) {
            Card(shape = MaterialTheme.shapes.large) {
                Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    TimePicker(state = pickerState)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
                        TextButton(onClick = {
                            reminderMinutes = pickerState.hour * 60 + pickerState.minute
                            showTimePicker = false
                        }) { Text("OK") }
                    }
                }
            }
        }
    }

    if (showTypeChangeConfirm) {
        AlertDialog(
            onDismissRequest = { showTypeChangeConfirm = false; pendingDraft = null },
            title = { Text("Change habit type?") },
            text = { Text("This habit will become a ${if (habitType == HabitType.BAD) "bad" else "good"} habit from now on. Past completions and balance history stay exactly as they are — new points only apply to future events.") },
            confirmButton = {
                TextButton(onClick = {
                    showTypeChangeConfirm = false
                    pendingDraft?.let { onSave(it) }
                    pendingDraft = null
                }) { Text("Change type & save") }
            },
            dismissButton = {
                TextButton(onClick = { showTypeChangeConfirm = false; pendingDraft = null }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteConfirm && initial != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${initial.name}?") },
            text = { Text("This permanently deletes the habit and its history.") },
            confirmButton = {
                TextButton(onClick = { showDeleteConfirm = false; onDelete(initial.id) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
        OutlinedButton(onClick = onMinus, enabled = minusEnabled) { Text("\u2212") }
        Text(value, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
        OutlinedButton(onClick = onPlus, enabled = plusEnabled) { Text("+") }
    }
}
