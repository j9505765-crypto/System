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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import java.util.Locale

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
    onOpenCalendar: () -> Unit = {}
) {
    val context = LocalContext.current
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showResetWarning by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showBalance by remember { mutableStateOf(false) }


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

    // Balance & corrections now live inside Settings (top-left gear), as
    // requested: tapping the Balance card below swaps this screen for the
    // full balance history + manual-correction form, with back to Settings.
    // (Placed after every remember/launcher above so composition stays stable.)
    if (showBalance) {
        BalanceScreen(
            balance = balance,
            transactions = transactions,
            balanceSettings = balanceSettings,
            onBack = { showBalance = false },
            onManualCorrection = onManualCorrection
        )
        return
    }

    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            onBack?.let { back ->
                IconButton(onClick = back, modifier = Modifier.semantics { contentDescription = "Back" }) {
                    Text("\u2190", fontSize = 24.sp)
                }
            }
            Text("Settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            BalanceHeaderPill(balance = balance, onClick = { showBalance = true }, compact = true)
        }

        SettingsCard(title = "Balance & corrections") {
            Text(
                BalanceLogic.formatSigned(balance) + " points",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = if (balance < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            Text(
                "Earned " + BalanceLogic.formatSigned(BalanceLogic.totalEarned(transactions)) +
                    " \u00B7 Deducted " + BalanceLogic.formatSigned(-BalanceLogic.totalDeducted(transactions)) +
                    ". All rewards, penalties, charges and corrections are recorded here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = { showBalance = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Open balance & corrections")
            }
            OutlinedButton(onClick = onOpenCalendar, modifier = Modifier.fillMaxWidth()) {
                Text("Open calendar")
            }
        }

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
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(candidate))
                            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                            .clickable { onAccentChange(candidate) }
                            .semantics { contentDescription = "Accent colour" },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) Text("\u2713", color = textColorFor(candidate), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeader("Habit cards")
            RadioSettingRow(prefs.cardDensity == CardDensity.COMFORTABLE, "Comfortable", "Roomier cards with more breathing space") { onDensityChange(CardDensity.COMFORTABLE) }
            RadioSettingRow(prefs.cardDensity == CardDensity.COMPACT, "Compact", "Denser cards, more habits per screen") { onDensityChange(CardDensity.COMPACT) }
        }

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
                Text("Grace days", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { onGraceChange((prefs.graceDays - 1).coerceAtLeast(0)) }, enabled = prefs.graceDays > 0, colors = readableDisabledOutlinedButtonColors()) { Text("−") }
                Text(prefs.graceDays.toString(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 14.dp))
                OutlinedButton(onClick = { onGraceChange((prefs.graceDays + 1).coerceAtMost(30)) }, enabled = prefs.graceDays < 30, colors = readableDisabledOutlinedButtonColors()) { Text("+") }
            }
            Text("A missed day is only penalised after this many grace days. 0 = penalise from the next day, as before.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        SettingsCard(title = "Sharing & export") {
            Text("Share a progress summary, a progress image, or export history and transactions as CSV/JSON. Backup export (below) stays the full restore file.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = onShareProgressText, modifier = Modifier.fillMaxWidth()) { Text("Share weekly progress (text)") }
            OutlinedButton(onClick = onShareProgressImage, modifier = Modifier.fillMaxWidth()) { Text("Share progress image") }
            OutlinedButton(onClick = onShareHistoryCsv, modifier = Modifier.fillMaxWidth()) { Text("Export habit history (CSV)") }
            OutlinedButton(onClick = onShareTransactionsCsv, modifier = Modifier.fillMaxWidth()) { Text("Export transactions (CSV)") }
            OutlinedButton(onClick = onShareStatsJson, modifier = Modifier.fillMaxWidth()) { Text("Export statistics (JSON)") }
        }

        SettingsCard(title = "Behaviour") {
            SectionHeader("Default sorting on Home")
            RadioSettingRow(prefs.defaultSorting == DefaultSorting.MANUAL, "Manual order", "The order you arrange with Move up / Move down") { onSortingChange(DefaultSorting.MANUAL) }
            RadioSettingRow(prefs.defaultSorting == DefaultSorting.NAME, "Name", "Alphabetical") { onSortingChange(DefaultSorting.NAME) }
            RadioSettingRow(prefs.defaultSorting == DefaultSorting.PROGRESS, "Completion %", "Highest completion first") { onSortingChange(DefaultSorting.PROGRESS) }
            RadioSettingRow(prefs.defaultSorting == DefaultSorting.STREAK, "Current streak", "Longest current streak first") { onSortingChange(DefaultSorting.STREAK) }
        }

        SettingsCard(title = "Notifications") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Habit reminders", style = MaterialTheme.typography.titleSmall)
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
                modifier = Modifier.fillMaxWidth()
            ) { Text("Open Android notification settings") }
        }

        SettingsCard(title = "Backup") {
            Text(
                "Export all habits and history to one local JSON file on this phone, or import such a file. Importing replaces the current habits and history.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = { exportLauncher.launch("system-backup.json") }, modifier = Modifier.fillMaxWidth()) {
                Text("Export backup")
            }
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) }, modifier = Modifier.fillMaxWidth()) {
                Text("Import backup")
            }
            statusMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }

        SettingsCard(title = "About LevelUp") {
            AboutRow("Version", BuildConfig.VERSION_NAME)
            AboutRow("Package", BuildConfig.APPLICATION_ID)
            AboutRow("Habits", habitCount.toString())
            AboutRow("Completions", completionCount.toString())
            Text(
                "Completely local. No account, cloud sync or internet is needed; everything is stored only on this phone.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SettingsCard(title = "Data & Reset") {
            Text(
                "LevelUp stores everything only on this phone. Resetting permanently deletes all habits, completion history, Balance points, transactions, categories, notes and preferences on this device. This cannot be undone \u2014 export a backup first if you might want it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = { showResetWarning = true },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Reset App") }
            statusMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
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
    Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f))) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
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
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AboutRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DashboardToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun DashboardOrderRow(label: String, index: Int, size: Int, onMove: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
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
