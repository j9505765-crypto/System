package com.system.habits.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.ContextCompat
import com.system.habits.BuildConfig
import com.system.habits.data.AppPrefs
import com.system.habits.data.CardDensity
import com.system.habits.data.DefaultSorting
import com.system.habits.data.BalanceSettingsEntity
import com.system.habits.data.BalanceTransactionEntity
import com.system.habits.data.ThemeMode
import com.system.habits.data.DisciplineConfigEntity
import com.system.habits.data.DisciplineCycleEntity
import com.system.habits.data.DisciplineFailureEntity
import com.system.habits.data.DisciplineLevelEventEntity
import com.system.habits.data.DisciplineProtocol
import com.system.habits.data.RecoveryTaskEntity
import java.time.LocalDate
import java.util.Locale

enum class SettingsTab(val label: String) {
    BALANCE("Balance"), THEME("Theme"), EXPORT("Export data"), BEHAVIOUR("Behaviour"), DISCIPLINE("Discipline"), NOTIFICATIONS("Notifications"), DATA("Data & Reset")
}

@Composable
fun SettingsScreen(
    prefs: AppPrefs,
    habitCount: Int,
    completionCount: Int,
    onThemeChange: (ThemeMode) -> Unit,
    onAccentChange: (Int) -> Unit,
    onDensityChange: (CardDensity) -> Unit,
    onSortingChange: (DefaultSorting) -> Unit,
    onNotificationsChange: (Boolean) -> Unit,
    onExportJson: () -> String,
    onImportJson: (String) -> Boolean,
    onResetApp: () -> Unit = {},
    modifier: Modifier = Modifier,
    onDashboardLayoutChange: (com.system.habits.data.DashboardLayout) -> Unit = {},
    onDashboardOrderChange: (String) -> Unit = {},
    onDashboardVisibilityChange: (Boolean, Boolean, Boolean) -> Unit = { _, _, _ -> },
    onGraceChange: (Int) -> Unit = {},
    onShareProgressText: () -> Unit = {},
    onShareProgressImage: () -> Unit = {},
    onShareHistoryCsv: () -> Unit = {},
    onShareTransactionsCsv: () -> Unit = {},
    onShareStatsJson: () -> Unit = {},
    balance: Long = 0,
    transactions: List<BalanceTransactionEntity> = emptyList(),
    balanceSettings: BalanceSettingsEntity? = null,
    onManualCorrection: (Long, String) -> Unit = { _, _ -> },
    onBack: (() -> Unit)? = null,
    onOpenCalendar: () -> Unit = {},
    initialTab: SettingsTab = SettingsTab.BALANCE,
    onLoadSampleData: () -> Unit = {},
    disciplineCycles: List<DisciplineCycleEntity> = emptyList(),
    disciplineFailures: List<DisciplineFailureEntity> = emptyList(),
    disciplineLevels: List<DisciplineLevelEventEntity> = emptyList(),
    recoveryTasks: List<RecoveryTaskEntity> = emptyList(),
    disciplineConfig: DisciplineConfigEntity = DisciplineConfigEntity(),
    onCompleteRecoveryTask: (String) -> Unit = {},
    onDisciplineConfigChange: (DisciplineConfigEntity) -> Unit = {},
    scoreLast7: com.system.habits.data.DisciplineScore = DisciplineProtocol.score(0, 0),
    scoreWeek: com.system.habits.data.DisciplineScore = DisciplineProtocol.score(0, 0),
    scoreMonth: com.system.habits.data.DisciplineScore = DisciplineProtocol.score(0, 0)
) {
    val context = LocalContext.current
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showResetWarning by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }


    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            try {
                val json = onExportJson()
                context.contentResolver.openOutputStream(uri)?.use { out -> out.write(json.toByteArray(Charsets.UTF_8)) }
                statusMessage = "Backup exported."
            } catch (e: Exception) {
                statusMessage = "Export failed: ${e.message}"
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.use { input -> input.readBytes().toString(Charsets.UTF_8) } ?: ""
                val ok = onImportJson(text)
                statusMessage = if (ok) "Backup imported. Habits and history were replaced." else "That file is not a valid LevelUp backup."
            } catch (e: Exception) {
                statusMessage = "Import failed: ${e.message}"
            }
        }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            onNotificationsChange(true)
            statusMessage = "Notifications on. Habit reminders can now fire."
        } else {
            statusMessage = "Notifications are not allowed, so reminders stay off. Allow them below or in Android Settings."
        }
    }

    fun enableNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onNotificationsChange(true)
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            onNotificationsChange(true)
        } else {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }


    Column(modifier = modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            onBack?.let { back ->
                IconButton(onClick = back, modifier = Modifier.semantics { contentDescription = "Back" }) {
                    Text("\u2190", fontSize = 24.sp, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            Text("Settings", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            BalanceHeaderPill(balance = balance, onClick = { selectedTab = SettingsTab.BALANCE }, compact = true)
        }
        // v3.6.1 zoom hardening: LazyRow so the selected tab scrolls fully
        // into view instead of being clipped at the right edge at zoom.
        val tabListState = rememberLazyListState()
        LaunchedEffect(selectedTab) {
            tabListState.scrollToItem(SettingsTab.entries.indexOf(selectedTab))
        }
        LazyRow(
            state = tabListState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(SettingsTab.entries) { tab ->
                val selected = selectedTab == tab
                Box(
                    modifier = Modifier.heightIn(min = 48.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                        .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), androidx.compose.foundation.shape.RoundedCornerShape(50))
                        .clickable { selectedTab = tab }
                        .semantics { contentDescription = tab.label }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(tab.label, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, softWrap = false)
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (selectedTab) {
                SettingsTab.BALANCE -> BalanceContent(balance, transactions, balanceSettings, onManualCorrection)
                SettingsTab.THEME -> {
                SettingsCard(title = "Appearance") {
                    SectionHeader("Theme")
                    RadioSettingRow(prefs.themeMode == ThemeMode.SYSTEM, "System", "Follow Android appearance") { onThemeChange(ThemeMode.SYSTEM) }
                    RadioSettingRow(prefs.themeMode == ThemeMode.LIGHT, "Light", "Bright surfaces") { onThemeChange(ThemeMode.LIGHT) }
                    RadioSettingRow(prefs.themeMode == ThemeMode.DARK, "Dark", "Deep charcoal (default look)") { onThemeChange(ThemeMode.DARK) }
                    RadioSettingRow(prefs.themeMode == ThemeMode.BLACK, "Pure black", "True black background for OLED screens") { onThemeChange(ThemeMode.BLACK) }
                    Spacer(modifier = Modifier.height(6.dp))
                    SectionHeader("Accent colour")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ACCENT_COLORS.forEach { candidate ->
                            val selected = prefs.accentColor == candidate
                            Box(
                                modifier = Modifier.size(48.dp).clickable { onAccentChange(candidate) }.semantics { contentDescription = "Accent colour" },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(candidate))
                                        .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) Text("\u2713", color = textColorFor(candidate), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    SectionHeader("Habit cards")
                    RadioSettingRow(prefs.cardDensity == CardDensity.COMFORTABLE, "Comfortable", "Roomier cards with more breathing space") { onDensityChange(CardDensity.COMFORTABLE) }
                    RadioSettingRow(prefs.cardDensity == CardDensity.COMPACT, "Compact", "Denser cards, more habits per screen") { onDensityChange(CardDensity.COMPACT) }
                }
                }
                SettingsTab.EXPORT -> {
                SettingsCard(title = "Sharing & export") {
                    OutlinedButton(onClick = onShareProgressText, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Share weekly progress (text)") }
                    OutlinedButton(onClick = onShareProgressImage, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Share progress image") }
                    OutlinedButton(onClick = onShareHistoryCsv, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Export habit history (CSV)") }
                    OutlinedButton(onClick = onShareTransactionsCsv, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Export transactions (CSV)") }
                    OutlinedButton(onClick = onShareStatsJson, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Export statistics (JSON)") }
                }
                SettingsCard(title = "Backup") {
                    Button(onClick = { exportLauncher.launch("system-backup.json") }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("Export backup")
                    }
                    OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("Import backup")
                    }
                    statusMessage?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                }
                SettingsTab.BEHAVIOUR -> {
                SettingsCard(title = "Dashboard") {
                    SectionHeader("Layout")
                    RadioSettingRow(prefs.dashboardLayout == com.system.habits.data.DashboardLayout.CLASSIC, "Classic", "Today, Balance and Progress cards with details") { onDashboardLayoutChange(com.system.habits.data.DashboardLayout.CLASSIC) }
                    RadioSettingRow(prefs.dashboardLayout == com.system.habits.data.DashboardLayout.COMPACT, "Compact", "Shorter cards, less scrolling") { onDashboardLayoutChange(com.system.habits.data.DashboardLayout.COMPACT) }
                    RadioSettingRow(prefs.dashboardLayout == com.system.habits.data.DashboardLayout.SPLIT, "Split", "Short split sections that fit the screen") { onDashboardLayoutChange(com.system.habits.data.DashboardLayout.SPLIT) }
                    Spacer(modifier = Modifier.height(6.dp))
                    SectionHeader("Show on dashboard")
                    DashboardToggle("Today overview", prefs.showTodayCard) { onDashboardVisibilityChange(it, prefs.showBalanceCard, prefs.showProgressCard) }
                    DashboardToggle("Balance overview", prefs.showBalanceCard) { onDashboardVisibilityChange(prefs.showTodayCard, it, prefs.showProgressCard) }
                    DashboardToggle("Progress overview", prefs.showProgressCard) { onDashboardVisibilityChange(prefs.showTodayCard, prefs.showBalanceCard, it) }
                    Spacer(modifier = Modifier.height(6.dp))
                    SectionHeader("Section order")
                    val orderParts = prefs.dashboardOrder.split(",").map { it.trim() }
                    DashboardOrderRow("Today", orderParts.indexOf("today"), orderParts.size) { target ->
                        onDashboardOrderChange(moveSection(orderParts, "today", target))
                    }
                    DashboardOrderRow("Balance", orderParts.indexOf("balance"), orderParts.size) { target ->
                        onDashboardOrderChange(moveSection(orderParts, "balance", target))
                    }
                    DashboardOrderRow("Progress", orderParts.indexOf("progress"), orderParts.size) { target ->
                        onDashboardOrderChange(moveSection(orderParts, "progress", target))
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    SectionHeader("Missed-penalty grace period")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Grace days", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { onGraceChange((prefs.graceDays - 1).coerceAtLeast(0)) }, enabled = prefs.graceDays > 0, colors = readableDisabledOutlinedButtonColors(), modifier = Modifier.heightIn(min = 48.dp)) { Text("−") }
                        Text(prefs.graceDays.toString(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 14.dp))
                        OutlinedButton(onClick = { onGraceChange((prefs.graceDays + 1).coerceAtMost(30)) }, enabled = prefs.graceDays < 30, colors = readableDisabledOutlinedButtonColors(), modifier = Modifier.heightIn(min = 48.dp)) { Text("+") }
                    }
                    Text("A missed day is only penalised after this many grace days. 0 = penalise from the next day, as before.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SettingsCard(title = "Behaviour") {
                    SectionHeader("Default sorting on Home")
                    RadioSettingRow(prefs.defaultSorting == DefaultSorting.MANUAL, "Manual order", "The order you arrange with Move up / Move down") { onSortingChange(DefaultSorting.MANUAL) }
                    RadioSettingRow(prefs.defaultSorting == DefaultSorting.NAME, "Name", "Alphabetical") { onSortingChange(DefaultSorting.NAME) }
                    RadioSettingRow(prefs.defaultSorting == DefaultSorting.PROGRESS, "Completion %", "Highest completion first") { onSortingChange(DefaultSorting.PROGRESS) }
                    RadioSettingRow(prefs.defaultSorting == DefaultSorting.STREAK, "Current streak", "Longest current streak first") { onSortingChange(DefaultSorting.STREAK) }
                }
                }
                SettingsTab.DISCIPLINE -> DisciplineContent(
                    cycles = disciplineCycles,
                    failures = disciplineFailures,
                    levels = disciplineLevels,
                    tasks = recoveryTasks,
                    config = disciplineConfig,
                    scoreLast7 = scoreLast7,
                    scoreWeek = scoreWeek,
                    scoreMonth = scoreMonth,
                    onCompleteTask = onCompleteRecoveryTask,
                    onSaveConfig = onDisciplineConfigChange
                )
                SettingsTab.NOTIFICATIONS -> {
                SettingsCard(title = "Notifications") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Habit reminders", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                if (prefs.notificationsEnabled) "On \u2014 reminders fire at each habit's time on scheduled days." else "Off \u2014 no reminders will fire.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = prefs.notificationsEnabled,
                            onCheckedChange = { enabled -> if (enabled) enableNotifications() else onNotificationsChange(false) }
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            }
                            context.startActivity(intent)
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Open Android notification settings") }
                }
                }
                SettingsTab.DATA -> {
                if (!prefs.sampleDataLoaded) {
                    Button(onClick = onLoadSampleData, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Load sample data") }
                }
                SettingsCard(title = "About LevelUp") {
                    AboutRow("Version", BuildConfig.VERSION_NAME)
                    AboutRow("Package", BuildConfig.APPLICATION_ID)
                    AboutRow("Habits", habitCount.toString())
                    AboutRow("Completions", completionCount.toString())
                }
                SettingsCard(title = "Data & Reset") {
                    Text("Reset deletes all habits, history, Balance and preferences on this phone.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(
                        onClick = { showResetWarning = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Reset App") }
                    statusMessage?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    // Reset App, step 1: warning only. Nothing is erased on this tap.
    if (showResetWarning) {
        AlertDialog(
            onDismissRequest = { showResetWarning = false },
            title = { Text("Reset LevelUp?") },
            text = {
                Text(
                    "This permanently deletes every habit, all completion history, streaks and statistics, categories, daily notes, Balance points, the full transaction history and all preferences stored on this phone. There is no undo. Export a local backup first if you might want any of it back.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetWarning = false
                        showResetConfirm = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { showResetWarning = false }) { Text("Cancel") }
            }
        )
    }

    // Reset App, step 2: the only destructive confirmation. Erases everything.
    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Erase everything?") },
            text = {
                Text(
                    "Tap \u201CErase everything\u201D to permanently delete all LevelUp data on this phone and return to a fresh, empty app. This cannot be undone.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        onResetApp()
                        statusMessage = "App reset. LevelUp is now fresh and empty."
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Erase everything") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f), contentColor = MaterialTheme.colorScheme.onSurface)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            content.invoke()
        }
    }
}


@Composable
private fun RadioSettingRow(selected: Boolean, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.semantics { contentDescription = title },
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(modifier = Modifier.padding(start = 6.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AboutRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DashboardToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun DashboardOrderRow(label: String, index: Int, size: Int, onMove: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        TextButton(onClick = { onMove(index - 1) }, enabled = index > 0, colors = readableDisabledTextButtonColors()) { Text("Up") }
        TextButton(onClick = { onMove(index + 1) }, enabled = index in 0 until size - 1, colors = readableDisabledTextButtonColors()) { Text("Down") }
    }
}

private fun moveSection(parts: List<String>, section: String, target: Int): String {
    val list = parts.toMutableList()
    val from = list.indexOf(section)
    if (from < 0) return parts.joinToString(",")
    val to = target.coerceIn(0, list.lastIndex)
    if (from == to) return parts.joinToString(",")
    val item = list.removeAt(from)
    list.add(to, item)
    return list.joinToString(",")
}


@Composable
private fun DisciplineContent(
    cycles: List<DisciplineCycleEntity>, failures: List<DisciplineFailureEntity>,
    levels: List<DisciplineLevelEventEntity>, tasks: List<RecoveryTaskEntity>,
    config: DisciplineConfigEntity, scoreLast7: com.system.habits.data.DisciplineScore,
    scoreWeek: com.system.habits.data.DisciplineScore, scoreMonth: com.system.habits.data.DisciplineScore,
    onCompleteTask: (String) -> Unit, onSaveConfig: (DisciplineConfigEntity) -> Unit
) {
    var thresholds by remember(config.thresholdsCsv) { mutableStateOf(config.thresholdsCsv) }
    var deductions by remember(config.deductionsCsv) { mutableStateOf(config.deductionsCsv) }
    var studyMin by remember(config.studyMin) { mutableStateOf(config.studyMin.toString()) }
    var studyMax by remember(config.studyMax) { mutableStateOf(config.studyMax.toString()) }
    var walkMin by remember(config.walkMin) { mutableStateOf(config.walkMin.toString()) }
    var walkMax by remember(config.walkMax) { mutableStateOf(config.walkMax.toString()) }
    var challengeTypes by remember(config.challengeTypesCsv) { mutableStateOf(config.challengeTypesCsv) }
    var configError by remember { mutableStateOf<String?>(null) }
    val activeCycle = cycles.firstOrNull { it.status == "ACTIVE" }
    val cycleLevels = levels.filter { it.cycleId == activeCycle?.cycleId && it.reversedAt == 0L }
    val inRecovery = cycleLevels.any { it.level == 5 }
    val activeTasks = tasks.filter { it.cycleId == activeCycle?.cycleId }
    val today = LocalDate.now().toEpochDay()
    val rolling = failures.count { it.active && it.epochDay in (today - 6)..today }
    SettingsCard(title = "Overall discipline") {
        Text(if (inRecovery) "Recovery Mode active" else "Level ${cycleLevels.maxOfOrNull { it.level } ?: 0} · $rolling / 12 rolling failures", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text("7-day score: ${scoreLast7.percent?.let { "$it%" } ?: "Not enough data"} · ${scoreLast7.completed}/${scoreLast7.eligible} completed · ${scoreLast7.missed} missed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("This week: ${scoreWeek.percent?.let { "$it%" } ?: "Not enough data"} (${scoreWeek.completed}/${scoreWeek.eligible}) · This month: ${scoreMonth.percent?.let { "$it%" } ?: "Not enough data"} (${scoreMonth.completed}/${scoreMonth.eligible})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Failures are unique, confirmed eligible missed occurrences across active good habits; paused, archived, skipped and future dates are excluded. Escalation uses each cycle’s rolling seven-day failures.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (inRecovery) SettingsCard(title = "Recovery plan") {
        Text("Complete every task and let rolling failures fall below 12 to exit Recovery Mode. Tasks never add point debt.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        activeTasks.forEach { task ->
            val title = when (task.taskType) { "STUDY" -> "Focused study · ${task.durationMinutes} min"; "WALK" -> "Comfortable walk · ${task.durationMinutes} min"; "WORKSPACE" -> "Organize workspace or room"; else -> "Review misses and plan tomorrow" }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title + if (task.completedAt > 0L) " · Done" else "", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                if (task.completedAt == 0L) OutlinedButton(onClick = { onCompleteTask(task.taskId) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Complete") }
            }
        }
    }
    SettingsCard(title = "Level thresholds and deductions") {
        Text("Enter five comma-separated values in level order. Changes apply prospectively; past transactions and events stay unchanged. The cycle cap is 260 points.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(value = thresholds, onValueChange = { thresholds = it }, label = { Text("Triggers (failures)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = deductions, onValueChange = { deductions = it }, label = { Text("Deductions (points)") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = studyMin, onValueChange = { studyMin = it }, label = { Text("Study min") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = studyMax, onValueChange = { studyMax = it }, label = { Text("Study max") }, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = challengeTypes, onValueChange = { challengeTypes = it }, label = { Text("Recovery tasks (STUDY,WALK,WORKSPACE,PLANNING)") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = walkMin, onValueChange = { walkMin = it }, label = { Text("Walk min") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = walkMax, onValueChange = { walkMax = it }, label = { Text("Walk max") }, modifier = Modifier.weight(1f))
        }
        configError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Button(onClick = {
            val t = thresholds.split(',').mapNotNull { it.trim().toIntOrNull() }
            val d = deductions.split(',').mapNotNull { it.trim().toLongOrNull() }
            val sm = studyMin.toIntOrNull(); val sx = studyMax.toIntOrNull(); val wm = walkMin.toIntOrNull(); val wx = walkMax.toIntOrNull()
            val next = if (sm != null && sx != null && wm != null && wx != null) config.copy(thresholdsCsv = t.joinToString(","), deductionsCsv = d.joinToString(","), studyMin = sm, studyMax = sx, walkMin = wm, walkMax = wx, challengeTypesCsv = challengeTypes) else null
            if (next == null || !DisciplineProtocol.validConfig(t, d) || sm !in 30..60 || sx !in (sm ?: 61)..60 || wm !in 20..45 || wx !in (wm ?: 46)..45) configError = "Use five increasing thresholds, five non-negative deductions, study 30–60 min and walk 20–45 min."
            else { onSaveConfig(next); configError = "Settings saved for future events." }
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Save discipline settings") }
    }
    SettingsCard(title = "Discipline history") {
        if (levels.isEmpty()) Text("No levels triggered yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        levels.take(20).forEach { event ->
            val rule = DisciplineProtocol.rules(config).firstOrNull { it.level == event.level }
            Text("Level ${event.level} ${rule?.name ?: ""} · triggered at ${event.triggerCount} failures · −${event.pointsDeducted} points${if (event.reversedAt > 0L) " · corrected" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        }
        Text("${failures.count { it.active }} active failure records · ${cycles.count { it.status == "COMPLETED" }} completed cycles", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
