package com.system.habits.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.system.habits.SystemApplication
import com.system.habits.cloud.BackupListItem
import com.system.habits.cloud.BalanceChargeScheduler
import com.system.habits.cloud.CloudBackupManager
import com.system.habits.cloud.CloudBackupScheduler
import com.system.habits.cloud.CloudSchedulePolicy
import com.system.habits.data.AppPrefs
import com.system.habits.data.Backup
import com.system.habits.data.CardDensity
import com.system.habits.data.BalanceSettingsEntity
import com.system.habits.data.BalanceTransactionEntity
import com.system.habits.data.CompletionEntity
import com.system.habits.data.DefaultSorting
import com.system.habits.data.FullSnapshot
import com.system.habits.data.HabitEntity
import com.system.habits.data.HabitEventEntity
import com.system.habits.data.ThemeMode
import com.system.habits.data.CategoryEntity
import com.system.habits.data.DayNoteEntity
import com.system.habits.data.DashboardLayout
import com.system.habits.widgets.WidgetUpdater
import org.json.JSONArray
import org.json.JSONObject
import com.system.habits.reminders.ReminderScheduler
import com.system.habits.ui.theme.SystemTheme
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

class SystemViewModel(private val app: SystemApplication) : ViewModel() {
    private val repo = app.repository

    val habits: StateFlow<List<HabitEntity>> = repo.habitsFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val completions: StateFlow<List<CompletionEntity>> = repo.completionsFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val prefs: StateFlow<AppPrefs> = repo.prefsFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), AppPrefs()
    )
    val transactions: StateFlow<List<BalanceTransactionEntity>> = repo.transactionsFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val events: StateFlow<List<HabitEventEntity>> = repo.eventsFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val balanceSettings: StateFlow<BalanceSettingsEntity?> = repo.balanceSettingsFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), null
    )
    val categories: StateFlow<List<CategoryEntity>> = repo.categoriesFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val notes: StateFlow<List<DayNoteEntity>> = repo.notesFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    private val cloudManager = CloudBackupManager(app.applicationContext, repo, repo.prefs)
    private val _cloudBackups = MutableStateFlow<List<BackupListItem>>(emptyList())
    val cloudBackups: StateFlow<List<BackupListItem>> = _cloudBackups
    private val _cloudBusy = MutableStateFlow(false)
    val cloudBusy: StateFlow<Boolean> = _cloudBusy
    private val _cloudMessage = MutableStateFlow<String?>(null)
    val cloudMessage: StateFlow<String?> = _cloudMessage

    init {
        viewModelScope.launch {
            repo.seedIfNeeded()
            repo.processPendingScoring()
            BalanceChargeScheduler.enqueuePeriodic(app.applicationContext)
            val currentPrefs = repo.prefs.current()
            if (currentPrefs.backupEnabled && currentPrefs.backupOwner.isNotBlank()) {
                CloudBackupScheduler.enqueuePeriodic(app.applicationContext, currentPrefs.backupWifiOnly)
            }
            val enabled = repo.prefs.current().notificationsEnabled
            repo.habitsFlow.first().forEach { habit ->
                ReminderScheduler.schedule(app.applicationContext, habit, enabled)
            }
            WidgetUpdater.updateAllAsync(app.applicationContext)
        }
    }

    fun toggleDay(habitId: Long, date: LocalDate, completed: Boolean) {
        viewModelScope.launch {
            repo.setCompleted(habitId, date, completed)
            WidgetUpdater.updateAllAsync(app.applicationContext)
        }
    }

    fun setValue(habitId: Long, date: LocalDate, value: Double) {
        viewModelScope.launch {
            repo.setValue(habitId, date, value)
            WidgetUpdater.updateAllAsync(app.applicationContext)
        }
    }

    fun setSkipped(habitId: Long, date: LocalDate, skipped: Boolean) {
        viewModelScope.launch {
            repo.setSkipped(habitId, date, skipped)
            WidgetUpdater.updateAllAsync(app.applicationContext)
        }
    }

    fun setArchived(id: Long, archived: Boolean) {
        viewModelScope.launch {
            repo.setArchived(id, archived)
            val habit = repo.habitsFlow.first().find { it.id == id }
            if (habit != null) {
                ReminderScheduler.schedule(app.applicationContext, habit, prefs.value.notificationsEnabled)
            }
            WidgetUpdater.updateAllAsync(app.applicationContext)
        }
    }

    fun setPaused(id: Long, paused: Boolean) {
        viewModelScope.launch {
            repo.setPaused(id, paused)
            val habit = repo.habitsFlow.first().find { it.id == id }
            if (habit != null) {
                ReminderScheduler.schedule(app.applicationContext, habit, prefs.value.notificationsEnabled)
            }
            WidgetUpdater.updateAllAsync(app.applicationContext)
        }
    }

    fun addCategory(name: String) {
        viewModelScope.launch { repo.addCategory(name) }
    }

    fun renameCategory(id: Long, name: String) {
        viewModelScope.launch { repo.renameCategory(id, name) }
    }

    fun deleteCategory(id: Long) {
        viewModelScope.launch { repo.deleteCategory(id) }
    }

    fun saveNote(date: LocalDate, note: String) {
        viewModelScope.launch { repo.saveNote(date.toEpochDay(), note) }
    }

    fun setDashboardLayout(layout: DashboardLayout) {
        viewModelScope.launch { repo.prefs.setDashboardLayout(layout) }
    }

    fun setDashboardOrder(order: String) {
        viewModelScope.launch { repo.prefs.setDashboardOrder(order) }
    }

    fun setDashboardVisibility(todayCard: Boolean, balanceCard: Boolean, progressCard: Boolean) {
        viewModelScope.launch { repo.prefs.setDashboardVisibility(todayCard, balanceCard, progressCard) }
    }

    fun setGraceDays(days: Int) {
        viewModelScope.launch {
            repo.prefs.setGraceDays(days)
            repo.processPendingScoring()
        }
    }

    private fun habitById(): Map<Long, HabitEntity> = habits.value.associateBy { it.id }

    private fun doneDatesByHabit(): Map<Long, Set<LocalDate>> {
        val byId = habitById()
        return completions.value.filter { c ->
            !c.isSkipped() && (byId[c.habitId]?.let { h -> !h.isQuantified() || c.value >= h.targetValue } ?: true)
        }.groupBy({ it.habitId }, { LocalDate.ofEpochDay(it.epochDay) }).mapValues { it.value.toSet() }
    }

    private fun periodPercent(from: LocalDate, to: LocalDate): Int {
        val active = habits.value.filter { !it.archived && !it.paused }
        val done = doneDatesByHabit()
        var scheduled = 0
        var completed = 0
        active.forEach { habit ->
            val skippedEpochs = completions.value.filter { it.habitId == habit.id && it.isSkipped() }.map { it.epochDay }.toSet()
            val days = scheduledDays(habit, from, to, skippedEpochs)
            scheduled += days.size
            completed += days.count { (done[habit.id] ?: emptySet()).contains(it) }
        }
        return if (scheduled == 0) 0 else ((completed * 100.0) / scheduled).toInt()
    }

    fun shareProgressText() {
        val today = LocalDate.now()
        val (wFrom, wTo) = weekRange(today)
        val (mFrom, mTo) = monthRange(today)
        val bal = balanceSettings.value?.balance ?: transactions.value.fold(0L) { a, tx -> BalanceLogic.saturatingAdd(a, tx.points) }
        val text = buildString {
            appendLine("LevelUp progress")
            appendLine("Today: ${periodPercent(today, today)}%")
            appendLine("This week: ${periodPercent(wFrom, wTo)}%")
            appendLine("This month: ${periodPercent(mFrom, mTo)}%")
            appendLine("Balance: ${BalanceLogic.formatSigned(bal)} points")
        }.trim()
        shareText(app.applicationContext, "LevelUp progress", text)
    }

    fun shareProgressImage() {
        val today = LocalDate.now()
        val (wFrom, wTo) = weekRange(today)
        val bal = balanceSettings.value?.balance ?: transactions.value.fold(0L) { a, tx -> BalanceLogic.saturatingAdd(a, tx.points) }
        val done = doneDatesByHabit()
        val lines = habits.value.filter { !it.archived && !it.paused }.take(8).map { habit ->
            val streaks = computeStreaks(habit, done[habit.id] ?: emptySet(), today)
            "${habit.name} - streak ${streaks.current}"
        }
        shareProgressImage(
            app.applicationContext,
            "This week ${periodPercent(wFrom, wTo)}%",
            lines + "Balance ${BalanceLogic.formatSigned(bal)} points"
        )
    }

    fun shareHistoryCsv() {
        val byId = habitById()
        val sb = StringBuilder()
        sb.appendLine("date,habit,status,value,unit")
        completions.value.sortedWith(compareBy({ it.epochDay }, { it.habitId })).forEach { c ->
            val habit = byId[c.habitId]
            val date = LocalDate.ofEpochDay(c.epochDay).toString()
            val status = if (c.isSkipped()) "SKIPPED" else "DONE"
            val value = if (habit != null && habit.isQuantified()) formatValue(c.value) else ""
            val unit = habit?.unit ?: ""
            sb.appendLine(listOf(date, habit?.name ?: c.habitId.toString(), status, value, unit).joinToString(",") { csvEscape(it) })
        }
        shareFile(app.applicationContext, "system-history.csv", sb.toString(), "text/csv")
    }

    fun shareTransactionsCsv() {
        val sb = StringBuilder()
        sb.appendLine("date,time,habit,type,points,description")
        transactions.value.sortedWith(compareBy({ it.occurredAt }, { it.referenceKey })).forEach { tx ->
            val dt = java.time.Instant.ofEpochMilli(tx.occurredAt).atZone(java.time.ZoneId.systemDefault())
            val row = listOf(
                dt.toLocalDate().toString(), dt.toLocalTime().toString().take(8),
                tx.habitName, tx.type, tx.points.toString(), tx.description
            )
            sb.appendLine(row.joinToString(",") { csvEscape(it) })
        }
        shareFile(app.applicationContext, "system-transactions.csv", sb.toString(), "text/csv")
    }

    fun shareStatsJson() {
        val today = LocalDate.now()
        val done = doneDatesByHabit()
        val active = habits.value.filter { !it.archived }
        val overall = overallStats(active, done, today)
        val root = JSONObject()
        root.put("app", "LevelUp")
        root.put("exportedAt", System.currentTimeMillis())
        root.put("completionPercent", overall.completionPercent)
        root.put("totalCompletions", overall.totalCompletions)
        root.put("currentStreak", overall.currentStreak)
        root.put("bestStreak", overall.bestStreak)
        root.put("last7Percent", overall.last7Percent)
        root.put("last30Percent", overall.last30Percent)
        val arr = JSONArray()
        active.forEach { habit ->
            val streaks = computeStreaks(habit, done[habit.id] ?: emptySet(), today)
            val obj = JSONObject()
            obj.put("name", habit.name)
            obj.put("type", habit.habitType)
            obj.put("trackType", habit.trackType)
            obj.put("currentStreak", streaks.current)
            obj.put("bestStreak", streaks.best)
            obj.put("totalCompletions", (done[habit.id] ?: emptySet()).size)
            arr.put(obj)
        }
        root.put("habits", arr)
        shareFile(app.applicationContext, "system-statistics.json", root.toString(2), "application/json")
    }

    fun saveHabit(draft: HabitEntity, isEdit: Boolean) {
        viewModelScope.launch {
            val savedId: Long
            if (isEdit) {
                repo.updateHabit(draft)
                savedId = draft.id
            } else {
                savedId = repo.addHabit(draft)
            }
            val saved = draft.copy(id = savedId)
            ReminderScheduler.schedule(app.applicationContext, saved, prefs.value.notificationsEnabled)
            WidgetUpdater.updateAllAsync(app.applicationContext)
        }
    }

    fun deleteHabit(id: Long) {
        viewModelScope.launch {
            repo.deleteHabit(id)
            ReminderScheduler.cancel(app.applicationContext, id)
            WidgetUpdater.updateAllAsync(app.applicationContext)
        }
    }

    fun moveHabit(id: Long, direction: Int) {
        viewModelScope.launch {
            repo.moveHabit(id, direction)
            WidgetUpdater.updateAllAsync(app.applicationContext)
        }
    }

    fun recordOccurrence(habitId: Long) {
        viewModelScope.launch {
            repo.recordOccurrence(habitId, LocalDate.now())
            WidgetUpdater.updateAllAsync(app.applicationContext)
        }
    }

    fun undoOccurrence(habitId: Long) {
        viewModelScope.launch {
            repo.removeLastOccurrence(habitId, LocalDate.now())
            WidgetUpdater.updateAllAsync(app.applicationContext)
        }
    }

    fun addManualCorrection(points: Long, description: String) {
        viewModelScope.launch {
            repo.manualCorrection(points, description, LocalDate.now())
            WidgetUpdater.updateAllAsync(app.applicationContext)
        }
    }

    private fun nextAttemptMillis(): Long =
        System.currentTimeMillis() + CloudSchedulePolicy.BACKUP_INTERVAL_HOURS * 3_600_000L

    private suspend fun scheduleCloudIfReady() {
        val current = repo.prefs.current()
        if (current.backupEnabled && current.backupOwner.isNotBlank()) {
            CloudBackupScheduler.enqueuePeriodic(app.applicationContext, current.backupWifiOnly)
            if (current.nextBackupAttemptAt == 0L) repo.prefs.setNextBackupAttempt(nextAttemptMillis())
        } else if (!current.backupEnabled) {
            CloudBackupScheduler.cancel(app.applicationContext)
        }
    }

    private suspend fun refreshBackupsInternal(showMessage: Boolean) {
        try {
            val items = cloudManager.listBackups()
            _cloudBackups.value = items
            if (showMessage) {
                _cloudMessage.value = if (items.isEmpty()) {
                    "No backups found yet in app-backups/. Older successful backups are kept when they exist."
                } else {
                    "Found ${items.size} backup${if (items.size == 1) "" else "s"} in app-backups/. Tap Restore on the one you want."
                }
            }
        } catch (e: Exception) {
            if (showMessage) _cloudMessage.value = "Could not refresh the backup list: ${e.message}"
        }
    }

    fun connectGitHub(token: String, repoName: String) {
        if (_cloudBusy.value) return
        viewModelScope.launch {
            _cloudBusy.value = true
            _cloudMessage.value = "Connecting to GitHub\u2026"
            try {
                val user = cloudManager.connect(token, repoName)
                _cloudMessage.value = "Connected as $user. Encrypted backups will use the private app-backups/ folder."
                scheduleCloudIfReady()
                refreshBackupsInternal(showMessage = false)
            } catch (e: Exception) {
                val msg = "Could not connect: ${e.message}"
                _cloudMessage.value = msg
                try { repo.prefs.setBackupStatus("failed", msg) } catch (_: Exception) { }
            } finally {
                _cloudBusy.value = false
            }
        }
    }

    fun disconnectGitHub() {
        if (_cloudBusy.value) return
        viewModelScope.launch {
            _cloudBusy.value = true
            _cloudMessage.value = "Disconnecting GitHub on this phone\u2026"
            try {
                cloudManager.disconnect()
                _cloudBackups.value = emptyList()
                _cloudMessage.value = "GitHub disconnected on this phone. Local data is untouched and no remote backup was deleted."
            } catch (e: Exception) {
                _cloudMessage.value = "Could not disconnect: ${e.message}"
            } finally {
                _cloudBusy.value = false
            }
        }
    }

    fun saveRecoveryPassphrase(passphrase: String) {
        if (_cloudBusy.value) return
        viewModelScope.launch {
            _cloudBusy.value = true
            try {
                cloudManager.saveRecoveryPassphrase(passphrase)
                _cloudMessage.value = "Recovery passphrase saved on this phone. New backups can also be unlocked after reinstalling with it."
            } catch (e: Exception) {
                _cloudMessage.value = "Could not save the recovery passphrase: ${e.message}"
            } finally {
                _cloudBusy.value = false
            }
        }
    }

    fun setBackupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repo.prefs.setBackupEnabled(enabled)
            if (enabled) {
                val current = repo.prefs.current()
                if (current.backupOwner.isNotBlank()) {
                    CloudBackupScheduler.enqueuePeriodic(app.applicationContext, current.backupWifiOnly)
                    if (current.nextBackupAttemptAt == 0L) repo.prefs.setNextBackupAttempt(nextAttemptMillis())
                    _cloudMessage.value = "Automatic backup on \u2014 about every 5 hours when Android runs the job."
                } else {
                    _cloudMessage.value = "Automatic backup is on, but connect GitHub first so uploads have a private destination."
                }
            } else {
                CloudBackupScheduler.cancel(app.applicationContext)
                repo.prefs.setNextBackupAttempt(0)
                _cloudMessage.value = "Automatic backup is off. Manual Backup now still works while GitHub is connected."
            }
        }
    }

    fun setBackupWifiOnly(wifiOnly: Boolean) {
        viewModelScope.launch {
            repo.prefs.setBackupWifiOnly(wifiOnly)
            val current = repo.prefs.current()
            if (current.backupEnabled && current.backupOwner.isNotBlank()) {
                CloudBackupScheduler.reschedule(app.applicationContext, wifiOnly)
            }
            _cloudMessage.value = if (wifiOnly) "Automatic backups will wait for Wi-Fi (unmetered)." else "Automatic backups can use any available connection."
        }
    }

    fun setBackupAutoRetry(retry: Boolean) {
        viewModelScope.launch {
            repo.prefs.setBackupAutoRetry(retry)
            _cloudMessage.value = if (retry) "Failed uploads will be retried when connectivity returns." else "Failed uploads will not be retried automatically."
        }
    }

    fun setBackupRepo(repoName: String) {
        val clean = repoName.trim().ifBlank { "system-backups" }
        viewModelScope.launch {
            val current = repo.prefs.current()
            if (current.backupOwner.isBlank()) {
                repo.prefs.setBackupRepo(clean)
                _cloudMessage.value = "Backup repository name saved: $clean. Connect GitHub to start encrypted backups."
                return@launch
            }
            if (_cloudBusy.value) return@launch
            _cloudBusy.value = true
            _cloudMessage.value = "Switching the private backup repository to $clean\u2026"
            try {
                val user = cloudManager.useRepository(clean)
                _cloudBackups.value = emptyList()
                _cloudMessage.value = "Now backing up to $user/$clean (private, app-backups/). Older backups in the previous repository were not deleted."
                scheduleCloudIfReady()
            } catch (e: Exception) {
                val msg = "Could not switch repository: ${e.message}"
                _cloudMessage.value = msg
                try { repo.prefs.setBackupStatus("failed", msg) } catch (_: Exception) { }
            } finally {
                _cloudBusy.value = false
            }
        }
    }

    fun backupNow() {
        if (_cloudBusy.value) return
        viewModelScope.launch {
            _cloudBusy.value = true
            _cloudMessage.value = "Preparing encrypted backup\u2026"
            try {
                cloudManager.backupNow()
                _cloudMessage.value = repo.prefs.current().backupMessage.ifBlank { "Backup uploaded and verified." }
                refreshBackupsInternal(showMessage = false)
            } catch (e: Exception) {
                val msg = "Backup failed: ${e.message}. Your previous successful backup is untouched."
                _cloudMessage.value = msg
                try { repo.prefs.setBackupStatus("failed", msg) } catch (_: Exception) { }
            } finally {
                _cloudBusy.value = false
            }
        }
    }

    fun refreshBackups() {
        if (_cloudBusy.value) return
        viewModelScope.launch {
            _cloudBusy.value = true
            try {
                refreshBackupsInternal(showMessage = true)
            } finally {
                _cloudBusy.value = false
            }
        }
    }

    fun restoreBackup(item: BackupListItem, passphraseOverride: String?) {
        if (_cloudBusy.value) return
        viewModelScope.launch {
            _cloudBusy.value = true
            _cloudMessage.value = "Restoring ${item.name}\u2026 A safety snapshot is saved first."
            try {
                cloudManager.restore(item, passphraseOverride)
                val current = repo.prefs.current()
                repo.habitsFlow.first().forEach { habit ->
                    ReminderScheduler.schedule(app.applicationContext, habit, current.notificationsEnabled)
                }
                BalanceChargeScheduler.enqueuePeriodic(app.applicationContext)
                if (current.backupEnabled && current.backupOwner.isNotBlank()) {
                    CloudBackupScheduler.enqueuePeriodic(app.applicationContext, current.backupWifiOnly)
                } else {
                    CloudBackupScheduler.cancel(app.applicationContext)
                }
                _cloudBackups.value = emptyList()
                WidgetUpdater.updateAllAsync(app.applicationContext)
                _cloudMessage.value = "Restored ${item.name}. A safety snapshot was saved before replacing your data. Reconnect GitHub if this restore cleared the connection."
            } catch (e: Exception) {
                val msg = "Restore failed: ${e.message}. Your current data was not silently overwritten; a safety snapshot is saved on this phone when available."
                _cloudMessage.value = msg
                try { repo.prefs.setBackupStatus("failed", msg) } catch (_: Exception) { }
            } finally {
                _cloudBusy.value = false
            }
        }
    }

    fun setTheme(mode: ThemeMode) { viewModelScope.launch { repo.prefs.setThemeMode(mode) } }
    fun setAccent(color: Int) { viewModelScope.launch { repo.prefs.setAccentColor(color) } }
    fun setDensity(density: CardDensity) { viewModelScope.launch { repo.prefs.setCardDensity(density) } }
    fun setSorting(sorting: DefaultSorting) { viewModelScope.launch { repo.prefs.setDefaultSorting(sorting) } }

    fun setNotifications(enabled: Boolean) {
        viewModelScope.launch {
            repo.prefs.setNotificationsEnabled(enabled)
            val all = repo.habitsFlow.first()
            all.forEach { habit -> ReminderScheduler.schedule(app.applicationContext, habit, enabled) }
        }
    }

    fun exportJson(): String = Backup.exportJson(
        FullSnapshot(
            habits = habits.value,
            completions = completions.value,
            events = events.value,
            transactions = transactions.value,
            balanceSettings = balanceSettings.value,
            prefs = prefs.value,
            categories = categories.value,
            notes = notes.value
        )
    )

    fun importJson(text: String): Boolean {
        return try {
            val snapshot = Backup.importJson(text)
            if (snapshot.habits.isEmpty()) {
                false
            } else {
                viewModelScope.launch {
                    repo.replaceAll(snapshot)
                    snapshot.prefs?.let { imported -> repo.prefs.applyImportedPrefs(imported) }
                    val current = repo.prefs.current()
                    repo.habitsFlow.first().forEach { habit ->
                        ReminderScheduler.schedule(app.applicationContext, habit, current.notificationsEnabled)
                    }
                    BalanceChargeScheduler.enqueuePeriodic(app.applicationContext)
                    if (current.backupEnabled && current.backupOwner.isNotBlank()) {
                        CloudBackupScheduler.enqueuePeriodic(app.applicationContext, current.backupWifiOnly)
                    } else {
                        CloudBackupScheduler.cancel(app.applicationContext)
                    }
                    _cloudBackups.value = emptyList()
                    WidgetUpdater.updateAllAsync(app.applicationContext)
                }
                true
            }
        } catch (e: Exception) {
            false
        }
    }
}

enum class MainTab(val label: String, val glyph: String) {
    DASHBOARD("Dashboard", "\u2302"),
    HABITS("Habits", "\u2630"),
    CALENDAR("Calendar", "\u25A6"),
    STATISTICS("Stats", "\u2197"),
    BALANCE("Balance", "\u25C9"),
    SETTINGS("Settings", "\u2699")
}

/** One static ambient glow layer behind the whole app (no per-item backdrop
 * blur, so scrolling stays cheap). Translucent card surfaces + thin outline
 * borders over this layer produce the glass effect. */
@Composable
private fun GlassBackground() {
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    val accent = scheme.primary
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(scheme.background, scheme.surfaceVariant.copy(alpha = 0.30f), scheme.background)
                )
            )
    ) {
        Box(
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.TopStart)
                .offset(x = (-90).dp, y = (-70).dp)
                .size(320.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFF8F7FF5).copy(alpha = 0.20f), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.BottomEnd)
                .offset(x = 90.dp, y = 70.dp)
                .size(360.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(accent.copy(alpha = 0.14f), Color.Transparent)
                    )
                )
        )
    }
}

@Composable
fun SystemAppRoot(vm: SystemViewModel) {
    val habits by vm.habits.collectAsState()
    val completions by vm.completions.collectAsState()
    val prefs by vm.prefs.collectAsState()
    val transactions by vm.transactions.collectAsState()
    val events by vm.events.collectAsState()
    val balanceSettings by vm.balanceSettings.collectAsState()
    val categories by vm.categories.collectAsState()
    val notes by vm.notes.collectAsState()
    val cloudBackups by vm.cloudBackups.collectAsState()
    val cloudBusy by vm.cloudBusy.collectAsState()
    val cloudMessage by vm.cloudMessage.collectAsState()
    val transactionBalance = remember(transactions) {
        transactions.fold(0L) { acc, tx -> BalanceLogic.saturatingAdd(acc, tx.points) }
    }
    val balance = balanceSettings?.balance ?: transactionBalance
    val totalEarned = remember(transactions) { BalanceLogic.totalEarned(transactions) }
    val totalDeducted = remember(transactions) { BalanceLogic.totalDeducted(transactions) }
    val transactionsByHabit = remember(transactions) { transactions.groupBy { it.habitId } }
    val occurrencesTodayByHabit = remember(events) {
        val todayEpoch = LocalDate.now().toEpochDay()
        events.filter { it.epochDay == todayEpoch }
            .groupBy { it.habitId }
            .mapValues { (_, dayEvents) -> dayEvents.sumOf { it.occurrenceCount } }
    }
    val habitById = remember(habits) { habits.associateBy { it.id } }
    val completionsByHabit = remember(completions, habitById) {
        completions.filter { c ->
            !c.isSkipped() && (habitById[c.habitId]?.let { h -> !h.isQuantified() || c.value >= h.targetValue } ?: true)
        }.groupBy({ it.habitId }, { LocalDate.ofEpochDay(it.epochDay) })
            .mapValues { it.value.toSet() }
    }
    val skippedByHabit = remember(completions) {
        completions.filter { it.isSkipped() }
            .groupBy({ it.habitId }, { LocalDate.ofEpochDay(it.epochDay) })
            .mapValues { it.value.toSet() }
    }
    val valuesByHabitDay = remember(completions) {
        completions.filter { !it.isSkipped() }.associate { (it.habitId to LocalDate.ofEpochDay(it.epochDay)) to it.value }
    }
    val notesMap = remember(notes) { notes.associate { it.epochDay to it.note } }
    var tab by rememberSaveable { mutableStateOf(MainTab.DASHBOARD) }
    var detailId by rememberSaveable { mutableStateOf<Long?>(null) }
    var formOpen by rememberSaveable { mutableStateOf(false) }
    var formIsEdit by rememberSaveable { mutableStateOf(false) }
    var formHabitId by rememberSaveable { mutableStateOf<Long?>(null) }

    fun closeForm() {
        formOpen = false
        formIsEdit = false
        formHabitId = null
    }

    BackHandler(enabled = formOpen || detailId != null) {
        when {
            formOpen -> closeForm()
            else -> detailId = null
        }
    }

    SystemTheme(themeMode = prefs.themeMode, accentColor = prefs.accentColor) {
        Box(modifier = Modifier.fillMaxSize()) {
            GlassBackground()
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    NavigationBar(
                        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                        tonalElevation = 0.dp
                    ) {
                        MainTab.entries.forEach { item ->
                            NavigationBarItem(
                                selected = tab == item,
                                onClick = {
                                    tab = item
                                    detailId = null
                                    closeForm()
                                },
                                icon = { Text(item.glyph, fontSize = 19.sp) },
                                // Six tabs on ~360dp leave ~60dp per item: one-line
                                // 10sp labels (softWrap off) so labels never break mid-word.
                                label = {
                                    Text(
                                        item.label,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            )
                        }
                    }
                }
            ) { padding ->
                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                    when {
                        formOpen -> {
                            val initial = if (formIsEdit) habits.find { it.id == formHabitId } else null
                            if (formIsEdit && initial == null) {
                                EmptyState(
                                    glyph = "\u2713",
                                    title = "This habit is no longer here",
                                    message = "It may have been deleted. Head back and pick another habit.",
                                    actionLabel = "Back",
                                    onAction = { closeForm() }
                                )
                            } else {
                                HabitFormScreen(
                                    initial = initial,
                                    categories = categories,
                                    onBack = { closeForm() },
                                    onSave = { draft ->
                                        val wasEdit = formIsEdit
                                        vm.saveHabit(draft, isEdit = wasEdit)
                                        if (wasEdit) detailId = draft.id
                                        closeForm()
                                    },
                                    onDelete = { id ->
                                        vm.deleteHabit(id)
                                        detailId = null
                                        closeForm()
                                    }
                                )
                            }
                        }
                        detailId != null -> {
                            val habit = habits.find { it.id == detailId }
                            if (habit == null) {
                                EmptyState(
                                    glyph = "\u2713",
                                    title = "This habit is no longer here",
                                    message = "It may have been deleted.",
                                    actionLabel = "Back to habits",
                                    onAction = { detailId = null }
                                )
                            } else {
                                DetailScreen(
                                    habit = habit,
                                    completed = completionsByHabit[habit.id] ?: emptySet(),
                                    onBack = { detailId = null },
                                    onEdit = { id ->
                                        formHabitId = id
                                        formIsEdit = true
                                        formOpen = true
                                    },
                                    onDelete = { id ->
                                        vm.deleteHabit(id)
                                        detailId = null
                                    },
                                    onToggleDay = { id, date, done -> vm.toggleDay(id, date, done) },
                                    transactionsForHabit = transactionsByHabit[habit.id].orEmpty(),
                                    occurrencesToday = occurrencesTodayByHabit[habit.id] ?: 0,
                                    onRecordOccurrence = { vm.recordOccurrence(it) },
                                    onUndoOccurrence = { vm.undoOccurrence(it) },
                                    valuesByDate = remember(habit.id, valuesByHabitDay) {
                                        valuesByHabitDay.entries
                                            .filter { it.key.first == habit.id }
                                            .associate { it.key.second to it.value }
                                    },
                                    skippedDays = skippedByHabit[habit.id] ?: emptySet(),
                                    categoryName = categories.find { it.id == habit.categoryId }?.name ?: "",
                                    onSetValue = { id, date, value -> vm.setValue(id, date, value) },
                                    onSetSkipped = { id, date, skipped -> vm.setSkipped(id, date, skipped) },
                                    onToggleArchive = { id, archived -> vm.setArchived(id, archived) },
                                    onTogglePaused = { id, paused -> vm.setPaused(id, paused) }
                                )
                            }
                        }
                        else -> when (tab) {
                            MainTab.DASHBOARD -> {
                                DashboardScreen(
                                    habits = habits,
                                    completionsByHabit = completionsByHabit,
                                    transactions = transactions,
                                    prefs = prefs,
                                    balance = balance,
                                    onOpenBalance = { tab = MainTab.BALANCE },
                                    onOpenHabit = { detailId = it },
                                    onToggleToday = { habit, currentlyDone ->
                                        vm.toggleDay(habit.id, LocalDate.now(), !currentlyDone)
                                    }
                                )
                            }
                            MainTab.HABITS -> {
                                val sorted = remember(habits, completionsByHabit, prefs.defaultSorting) {
                                    sortHabits(habits, completionsByHabit, prefs.defaultSorting, LocalDate.now())
                                }
                                HomeScreen(
                                    habits = sorted,
                                    completionsByHabit = completionsByHabit,
                                    prefs = prefs,
                                    onAdd = {
                                        formHabitId = null
                                        formIsEdit = false
                                        formOpen = true
                                    },
                                    onOpen = { detailId = it },
                                    onEdit = { id ->
                                        formHabitId = id
                                        formIsEdit = true
                                        formOpen = true
                                    },
                                    onDelete = { vm.deleteHabit(it) },
                                    onToggleToday = { habit, currentlyDone ->
                                        vm.toggleDay(habit.id, LocalDate.now(), !currentlyDone)
                                    },
                                    onMove = { id, dir -> vm.moveHabit(id, dir) },
                                    balance = balance,
                                    onOpenBalance = { tab = MainTab.BALANCE },
                                    occurrencesToday = occurrencesTodayByHabit,
                                    onRecordOccurrence = { vm.recordOccurrence(it) },
                                    onUndoOccurrence = { vm.undoOccurrence(it) },
                                    categories = categories,
                                    valuesByHabitDay = valuesByHabitDay,
                                    onSetValue = { id, date, value -> vm.setValue(id, date, value) },
                                    onArchive = { id, archived -> vm.setArchived(id, archived) },
                                    onAddCategory = { name -> vm.addCategory(name) },
                                    onRenameCategory = { id, name -> vm.renameCategory(id, name) },
                                    onDeleteCategory = { id -> vm.deleteCategory(id) }
                                )
                            }
                            MainTab.CALENDAR -> CalendarScreen(
                                habits = habits,
                                completions = completions,
                                notes = notesMap,
                                onToggleDay = { id, date, done -> vm.toggleDay(id, date, done) },
                                onSetValue = { id, date, value -> vm.setValue(id, date, value) },
                                onSetSkipped = { id, date, skipped -> vm.setSkipped(id, date, skipped) },
                                onSaveNote = { date, note -> vm.saveNote(date, note) }
                            )
                            MainTab.BALANCE -> BalanceScreen(
                                balance = balance,
                                transactions = transactions,
                                balanceSettings = balanceSettings,
                                onBack = { tab = MainTab.DASHBOARD },
                                onManualCorrection = { points, description -> vm.addManualCorrection(points, description) }
                            )
                            MainTab.STATISTICS -> StatisticsScreen(
                                habits = habits,
                                completionsByHabit = completionsByHabit,
                                accentColor = prefs.accentColor,
                                onOpen = { detailId = it },
                                balance = balance,
                                totalEarned = totalEarned,
                                totalDeducted = totalDeducted,
                                onOpenBalance = { tab = MainTab.BALANCE },
                                valuesByHabitDay = valuesByHabitDay,
                                skippedByHabit = skippedByHabit
                            )
                            MainTab.SETTINGS -> SettingsScreen(
                                prefs = prefs,
                                habitCount = habits.size,
                                completionCount = completions.size,
                                onThemeChange = { vm.setTheme(it) },
                                onAccentChange = { vm.setAccent(it) },
                                onDensityChange = { vm.setDensity(it) },
                                onSortingChange = { vm.setSorting(it) },
                                onNotificationsChange = { vm.setNotifications(it) },
                                onExportJson = { vm.exportJson() },
                                onImportJson = { vm.importJson(it) },
                                cloudBackups = cloudBackups,
                                cloudBusy = cloudBusy,
                                cloudMessage = cloudMessage,
                                onConnectGitHub = { token, repo -> vm.connectGitHub(token, repo) },
                                onDisconnectGitHub = { vm.disconnectGitHub() },
                                onSaveRecoveryPassphrase = { vm.saveRecoveryPassphrase(it) },
                                onBackupEnabledChange = { vm.setBackupEnabled(it) },
                                onBackupWifiOnlyChange = { vm.setBackupWifiOnly(it) },
                                onBackupAutoRetryChange = { vm.setBackupAutoRetry(it) },
                                onBackupRepoChange = { vm.setBackupRepo(it) },
                                onBackupNow = { vm.backupNow() },
                                onRefreshBackups = { vm.refreshBackups() },
                                onRestoreBackup = { item, passphrase -> vm.restoreBackup(item, passphrase) },
                                onDashboardLayoutChange = { vm.setDashboardLayout(it) },
                                onDashboardOrderChange = { vm.setDashboardOrder(it) },
                                onDashboardVisibilityChange = { todayCard, balanceCard, progressCard -> vm.setDashboardVisibility(todayCard, balanceCard, progressCard) },
                                onGraceChange = { vm.setGraceDays(it) },
                                onShareProgressText = { vm.shareProgressText() },
                                onShareProgressImage = { vm.shareProgressImage() },
                                onShareHistoryCsv = { vm.shareHistoryCsv() },
                                onShareTransactionsCsv = { vm.shareTransactionsCsv() },
                                onShareStatsJson = { vm.shareStatsJson() }
                            )
                        }
                    }
                }
            }
        }
    }
}
