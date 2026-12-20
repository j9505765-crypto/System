package com.system.habits.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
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
        }
    }

    fun toggleDay(habitId: Long, date: LocalDate, completed: Boolean) {
        viewModelScope.launch { repo.setCompleted(habitId, date, completed) }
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
        }
    }

    fun deleteHabit(id: Long) {
        viewModelScope.launch {
            repo.deleteHabit(id)
            ReminderScheduler.cancel(app.applicationContext, id)
        }
    }

    fun moveHabit(id: Long, direction: Int) {
        viewModelScope.launch { repo.moveHabit(id, direction) }
    }

    fun recordOccurrence(habitId: Long) {
        viewModelScope.launch { repo.recordOccurrence(habitId, LocalDate.now()) }
    }

    fun undoOccurrence(habitId: Long) {
        viewModelScope.launch { repo.removeLastOccurrence(habitId, LocalDate.now()) }
    }

    fun addManualCorrection(points: Long, description: String) {
        viewModelScope.launch { repo.manualCorrection(points, description, LocalDate.now()) }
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
            prefs = prefs.value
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
                }
                true
            }
        } catch (e: Exception) {
            false
        }
    }
}

enum class MainTab(val label: String, val glyph: String) {
    HOME("Home", "\u2302"),
    OVERVIEW("Overview", "\u2630"),
    STATISTICS("Statistics", "\u2197"),
    SETTINGS("Settings", "\u2699")
}

@Composable
fun SystemAppRoot(vm: SystemViewModel) {
    val habits by vm.habits.collectAsState()
    val completions by vm.completions.collectAsState()
    val prefs by vm.prefs.collectAsState()
    val transactions by vm.transactions.collectAsState()
    val events by vm.events.collectAsState()
    val balanceSettings by vm.balanceSettings.collectAsState()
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
    val completionsByHabit = remember(completions) {
        completions.groupBy({ it.habitId }, { LocalDate.ofEpochDay(it.epochDay) })
            .mapValues { it.value.toSet() }
    }
    var tab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var detailId by rememberSaveable { mutableStateOf<Long?>(null) }
    var formOpen by rememberSaveable { mutableStateOf(false) }
    var formIsEdit by rememberSaveable { mutableStateOf(false) }
    var formHabitId by rememberSaveable { mutableStateOf<Long?>(null) }
    var balanceOpen by rememberSaveable { mutableStateOf(false) }

    fun closeForm() {
        formOpen = false
        formIsEdit = false
        formHabitId = null
    }

    BackHandler(enabled = formOpen || balanceOpen || detailId != null) {
        when {
            formOpen -> closeForm()
            balanceOpen -> balanceOpen = false
            else -> detailId = null
        }
    }

    SystemTheme(themeMode = prefs.themeMode, accentColor = prefs.accentColor) {
        Surface(modifier = Modifier.fillMaxSize(), color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
            Scaffold(
                bottomBar = {
                    NavigationBar {
                        MainTab.entries.forEach { item ->
                            NavigationBarItem(
                                selected = tab == item,
                                onClick = {
                                    tab = item
                                    detailId = null
                                    balanceOpen = false
                                    closeForm()
                                },
                                icon = { Text(item.glyph, fontSize = 20.sp) },
                                label = { Text(item.label) }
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
                        balanceOpen -> {
                            BalanceScreen(
                                balance = balance,
                                transactions = transactions,
                                balanceSettings = balanceSettings,
                                onBack = { balanceOpen = false },
                                onManualCorrection = { points, description -> vm.addManualCorrection(points, description) }
                            )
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
                                    onUndoOccurrence = { vm.undoOccurrence(it) }
                                )
                            }
                        }
                        else -> when (tab) {
                            MainTab.HOME -> {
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
                                    onOpenBalance = { balanceOpen = true },
                                    occurrencesToday = occurrencesTodayByHabit,
                                    onRecordOccurrence = { vm.recordOccurrence(it) },
                                    onUndoOccurrence = { vm.undoOccurrence(it) }
                                )
                            }
                            MainTab.OVERVIEW -> OverviewScreen(
                                habits = habits,
                                completionsByHabit = completionsByHabit,
                                onOpen = { detailId = it },
                                onToggleDay = { id, date, done -> vm.toggleDay(id, date, done) }
                            )
                            MainTab.STATISTICS -> StatisticsScreen(
                                habits = habits,
                                completionsByHabit = completionsByHabit,
                                accentColor = prefs.accentColor,
                                onOpen = { detailId = it },
                                balance = balance,
                                totalEarned = totalEarned,
                                totalDeducted = totalDeducted,
                                onOpenBalance = { balanceOpen = true }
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
                                onRestoreBackup = { item, passphrase -> vm.restoreBackup(item, passphrase) }
                            )
                        }
                    }
                }
            }
        }
    }
}
