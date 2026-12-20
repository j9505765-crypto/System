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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.system.habits.BuildConfig
import com.system.habits.data.AppPrefs
import com.system.habits.data.CardDensity
import com.system.habits.data.DefaultSorting
import com.system.habits.data.ThemeMode
import com.system.habits.cloud.BackupListItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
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
    modifier: Modifier = Modifier,
    cloudBackups: List<BackupListItem> = emptyList(),
    cloudBusy: Boolean = false,
    cloudMessage: String? = null,
    onConnectGitHub: (String, String) -> Unit = { _, _ -> },
    onDisconnectGitHub: () -> Unit = {},
    onSaveRecoveryPassphrase: (String) -> Unit = {},
    onBackupEnabledChange: (Boolean) -> Unit = {},
    onBackupWifiOnlyChange: (Boolean) -> Unit = {},
    onBackupAutoRetryChange: (Boolean) -> Unit = {},
    onBackupRepoChange: (String) -> Unit = {},
    onBackupNow: () -> Unit = {},
    onRefreshBackups: () -> Unit = {},
    onRestoreBackup: (BackupListItem, String?) -> Unit = { _, _ -> },
    onDashboardLayoutChange: (com.system.habits.data.DashboardLayout) -> Unit = {},
    onDashboardOrderChange: (String) -> Unit = {},
    onDashboardVisibilityChange: (Boolean, Boolean, Boolean) -> Unit = { _, _, _ -> },
    onGraceChange: (Int) -> Unit = {},
    onShareProgressText: () -> Unit = {},
    onShareProgressImage: () -> Unit = {},
    onShareHistoryCsv: () -> Unit = {},
    onShareTransactionsCsv: () -> Unit = {},
    onShareStatsJson: () -> Unit = {}
) {
    val context = LocalContext.current
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var githubToken by remember { mutableStateOf("") }
    var githubRepo by remember(prefs.backupRepo) { mutableStateOf(prefs.backupRepo) }
    var recoveryPassphrase by remember { mutableStateOf("") }
    var showBackups by remember { mutableStateOf(false) }
    var restoreCandidate by remember { mutableStateOf<BackupListItem?>(null) }
    var restorePassphrase by remember { mutableStateOf("") }
    val cloudConnected = prefs.backupOwner.isNotBlank() && prefs.githubUser.isNotBlank()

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

    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)

        SettingsCard(title = "Appearance") {
            SectionHeader("Theme")
            RadioSettingRow(prefs.themeMode == ThemeMode.SYSTEM, "System", "Follow Android appearance") { onThemeChange(ThemeMode.SYSTEM) }
            RadioSettingRow(prefs.themeMode == ThemeMode.LIGHT, "Light", "Bright surfaces") { onThemeChange(ThemeMode.LIGHT) }
            RadioSettingRow(prefs.themeMode == ThemeMode.DARK, "Dark", "Deep charcoal (default look)") { onThemeChange(ThemeMode.DARK) }
            RadioSettingRow(prefs.themeMode == ThemeMode.BLACK, "Pure black", "True black background for OLED screens") { onThemeChange(ThemeMode.BLACK) }
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeader("Accent colour")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ACCENT_COLORS.forEach { candidate ->
                    val selected = prefs.accentColor == candidate
                    Box(
                        modifier = Modifier
                            .size(42.dp)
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
                OutlinedButton(onClick = { onGraceChange((prefs.graceDays - 1).coerceAtLeast(0)) }, enabled = prefs.graceDays > 0) { Text("−") }
                Text(prefs.graceDays.toString(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 14.dp))
                OutlinedButton(onClick = { onGraceChange((prefs.graceDays + 1).coerceAtMost(30)) }, enabled = prefs.graceDays < 30) { Text("+") }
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

        SettingsCard(title = "GitHub cloud backup & restore") {
            Text(
                if (cloudConnected) "Connected as ${prefs.githubUser} \u00B7 ${prefs.backupOwner}/${prefs.backupRepo}"
                else "Not connected on this phone yet. Local habits and Balance keep working offline; connect to enable encrypted backups.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Frequency: Every 5 hours (Android scheduling is approximate and may run a little early or late). Backups are encrypted containers in app-backups/ inside your private repository; older backups are kept, and nothing is uploaded to the public source repo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (cloudConnected) {
                OutlinedTextField(
                    value = githubRepo,
                    onValueChange = { githubRepo = it },
                    label = { Text("Private backup repository name") },
                    supportingText = { Text("Letters, numbers, dots, underscores and hyphens. Default: system-backups") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        val clean = githubRepo.trim().ifBlank { "system-backups" }
                        githubRepo = clean
                        onBackupRepoChange(clean)
                        statusMessage = "Backup repository set to $clean. Reconnect if you switch accounts."
                    },
                    enabled = !cloudBusy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save repository name") }
                OutlinedButton(onClick = onDisconnectGitHub, enabled = !cloudBusy, modifier = Modifier.fillMaxWidth()) {
                    Text("Disconnect GitHub on this phone")
                }
            } else {
                OutlinedTextField(
                    value = githubToken,
                    onValueChange = { githubToken = it },
                    label = { Text("GitHub token (paste here only)") },
                    supportingText = { Text("Use a fine-grained token limited to your private backup repo with Contents read/write. Never paste it in chat. It is stored only in Keystore-encrypted storage on this phone and is never hardcoded in the APK.") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = githubRepo,
                    onValueChange = { githubRepo = it },
                    label = { Text("Private backup repository name") },
                    supportingText = { Text("Letters, numbers, dots, underscores and hyphens. Default: system-backups. A new repo is created private; a public repo is refused.") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (githubToken.isBlank()) {
                            statusMessage = "Paste a GitHub token first. Create it on GitHub for only this backup repository."
                        } else {
                            onConnectGitHub(githubToken, githubRepo)
                            githubToken = ""
                        }
                    },
                    enabled = !cloudBusy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Connect GitHub") }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Automatic backup", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (prefs.backupEnabled) "On \u2014 about every 5 hours when Android runs the job and a connection is available." else "Off \u2014 no automatic uploads will run.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = prefs.backupEnabled, enabled = !cloudBusy, onCheckedChange = onBackupEnabledChange)
            }
            AboutRow("Last successful backup", formatCloudTime(prefs.lastBackupSuccessAt))
            AboutRow(
                "Next scheduled attempt",
                if (!prefs.backupEnabled) "Automatic backup is off" else formatCloudTime(prefs.nextBackupAttemptAt, "Not scheduled yet")
            )
            AboutRow("Backup status", prefs.backupStatus.ifBlank { "idle" })
            val shownCloudMessage = cloudMessage ?: prefs.backupMessage.takeIf { it.isNotBlank() }
            if (cloudBusy) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Working\u2026", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            shownCloudMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Backup only on Wi-Fi", style = MaterialTheme.typography.titleSmall)
                    Text("When on, automatic uploads wait for an unmetered connection.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = prefs.backupWifiOnly, enabled = !cloudBusy, onCheckedChange = onBackupWifiOnlyChange)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Automatic retry", style = MaterialTheme.typography.titleSmall)
                    Text("Retry failed uploads when connectivity returns.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = prefs.backupAutoRetry, enabled = !cloudBusy, onCheckedChange = onBackupAutoRetryChange)
            }

            OutlinedTextField(
                value = recoveryPassphrase,
                onValueChange = { recoveryPassphrase = it },
                label = { Text("Recovery passphrase (for a new phone)") },
                supportingText = {
                    Text(
                        if (prefs.hasRecoveryPassphrase) "A recovery passphrase is saved on this phone. Backups also carry a passphrase-wrapped key you can use after reinstalling."
                        else "Optional but recommended: at least 8 characters. Backups made after you save one can be restored on a new phone with it."
                    )
                },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = {
                    if (recoveryPassphrase.length < 8) {
                        statusMessage = "Use at least 8 characters for the recovery passphrase."
                    } else {
                        onSaveRecoveryPassphrase(recoveryPassphrase)
                        recoveryPassphrase = ""
                    }
                },
                enabled = !cloudBusy,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save recovery passphrase") }

            Button(onClick = onBackupNow, enabled = cloudConnected && !cloudBusy, modifier = Modifier.fillMaxWidth()) {
                Text("Backup now")
            }
            OutlinedButton(
                onClick = { showBackups = !showBackups },
                enabled = cloudConnected && !cloudBusy,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (showBackups) "Hide available backups" else "View available backups") }
            OutlinedButton(
                onClick = {
                    showBackups = true
                    onRefreshBackups()
                },
                enabled = cloudConnected && !cloudBusy,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Refresh backup list") }
            OutlinedButton(
                onClick = {
                    showBackups = true
                    onRefreshBackups()
                },
                enabled = cloudConnected && !cloudBusy,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Restore from GitHub") }

            if (showBackups) {
                if (!cloudConnected) {
                    Text("Connect GitHub to list encrypted backups in app-backups/.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (cloudBackups.isEmpty()) {
                    Text("No backups listed yet. Tap Refresh backup list after connecting or after a backup completes.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    cloudBackups.forEach { item ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                listOfNotNull(item.createdAtMillis?.let { formatCloudTime(it) }, formatBackupSize(item.size)).joinToString(" \u00B7 "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = {
                                    restoreCandidate = item
                                    restorePassphrase = ""
                                },
                                enabled = !cloudBusy,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Restore this backup") }
                        }
                    }
                }
            }
            Text(
                "Offline still works: habits, Balance and history stay local first. Failed uploads stay marked failed/pending and are retried when Android runs the job again; a failed upload never replaces your previous successful backup.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SettingsCard(title = "Backup") {
            Text(
                "Export all habits and history to a JSON file, or import a backup. Importing replaces the current habits and history.",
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
                "Offline-first. No account or internet is needed for core features; everything is stored on this phone.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
    }

    restoreCandidate?.let { item ->
        val needsPassphrase = !prefs.hasRecoveryPassphrase
        AlertDialog(
            onDismissRequest = { if (!cloudBusy) restoreCandidate = null },
            title = { Text("Restore this backup?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(item.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "This downloads, decrypts and validates the selected encrypted backup, saves a safety snapshot of your current data first, then replaces local habits, history, Balance and supported settings. Nothing is overwritten silently.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (needsPassphrase) {
                        OutlinedTextField(
                            value = restorePassphrase,
                            onValueChange = { restorePassphrase = it },
                            label = { Text("Recovery passphrase for this backup") },
                            supportingText = { Text("Required on this phone when no saved recovery passphrase can unlock it.") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRestoreBackup(item, restorePassphrase.takeIf { it.isNotBlank() })
                        restoreCandidate = null
                        restorePassphrase = ""
                    },
                    enabled = !cloudBusy && (!needsPassphrase || restorePassphrase.isNotBlank())
                ) { Text("Restore with safety snapshot") }
            },
            dismissButton = {
                TextButton(onClick = { restoreCandidate = null }, enabled = !cloudBusy) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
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

private val cloudTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy · h:mm a", Locale.ENGLISH)

private fun formatCloudTime(millis: Long, emptyLabel: String = "Never yet"): String =
    if (millis <= 0) emptyLabel else Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(cloudTimeFormatter)

private fun formatBackupSize(size: Long): String = when {
    size >= 1024 * 1024 -> String.format(Locale.ENGLISH, "%.1f MB", size / (1024.0 * 1024.0))
    size >= 1024 -> String.format(Locale.ENGLISH, "%.1f KB", size / 1024.0)
    else -> "$size B"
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
        TextButton(onClick = { onMove(index - 1) }, enabled = index > 0) { Text("Up") }
        TextButton(onClick = { onMove(index + 1) }, enabled = index in 0 until size - 1) { Text("Down") }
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
