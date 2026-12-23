package com.system.habits.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.system.habits.SystemApplication
import com.system.habits.data.BalanceChargeScheduler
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
import com.system.habits.data.HomeViewMode
import com.system.habits.data.ThemeMode
import com.system.habits.data.CategoryEntity
import com.system.habits.data.DayNoteEntity
import com.system.habits.data.DisciplineConfigEntity
import com.system.habits.data.FinanceAccountEntity
import com.system.habits.data.FinanceTransactionEntity
import com.system.habits.data.DisciplineProtocol
import com.system.habits.data.DisciplineCycleEntity
import com.system.habits.data.DisciplineFailureEntity
import com.system.habits.data.DisciplineLevelEventEntity
import com.system.habits.data.RecoveryTaskEntity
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
import java.time.YearMonth

/** Points feedback shown only after the repository operation has persisted.
 * delta is the net points the action actually applied; isError means the save
 * failed and no success state may be shown. */
data class PointsFeedback(val delta: Long, val isError: Boolean, val atMillis: Long)

class SystemViewModel(private val app: SystemApplication) : ViewModel() {
    private val repo = app.repository

    private val _pointsFeedback = MutableStateFlow<PointsFeedback?>(null)
    val pointsFeedback: kotlinx.coroutines.flow.StateFlow<PointsFeedback?> = _pointsFeedback

    private val _appReady = MutableStateFlow(false)
    val appReady: StateFlow<Boolean> = _appReady
    private val _showOnboarding = MutableStateFlow(false)
    val showOnboarding: StateFlow<Boolean> = _showOnboarding

    private fun reportScoringOutcome(delta: Long) {
        if (delta != 0L) {
            _pointsFeedback.value = PointsFeedback(delta, false, System.currentTimeMillis())
        }
    }

    private fun reportScoringFailure() {
        _pointsFeedback.value = PointsFeedback(0L, true, System.currentTimeMillis())
    }

    // Every non-scoring write goes through here so a database/preference failure
    // surfaces the same "Couldn't save" feedback instead of crashing the app
    // with an uncaught exception in viewModelScope.
    private fun launchGuarded(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportScoringFailure()
            }
        }
    }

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
    val disciplineCycles: StateFlow<List<DisciplineCycleEntity>> = repo.disciplineCyclesFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val disciplineFailures: StateFlow<List<DisciplineFailureEntity>> = repo.disciplineFailuresFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val disciplineLevels: StateFlow<List<DisciplineLevelEventEntity>> = repo.disciplineLevelsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recoveryTasks: StateFlow<List<RecoveryTaskEntity>> = repo.recoveryTasksFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val disciplineConfig: StateFlow<DisciplineConfigEntity?> = repo.disciplineConfigFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DisciplineConfigEntity())
    val financeAccounts: StateFlow<List<FinanceAccountEntity>> = repo.financeAccountsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val financeTransactions: StateFlow<List<FinanceTransactionEntity>> = repo.financeTransactionsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            try {
            val seedResult = repo.seedIfNeeded()
            _showOnboarding.value = repo.resolveOnboardingAfterSeed(seedResult)
            _appReady.value = true
            repo.processPendingScoring()
            BalanceChargeScheduler.enqueuePeriodic(app.applicationContext)
            // v3.2.0: LevelUp is local-only. Drop legacy cloud-sync preference keys
            // (local habits/history/Balance are untouched) and never enqueue cloud work again.
            repo.prefs.clearLegacyCloudData()
            val enabled = repo.prefs.current().notificationsEnabled
            repo.habitsFlow.first().forEach { habit ->
                ReminderScheduler.schedule(app.applicationContext, habit, enabled)
            }
            WidgetUpdater.updateAllAsync(app.applicationContext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportScoringFailure()
                _appReady.value = true
            }
        }
    }

    fun toggleDay(habitId: Long, date: LocalDate, completed: Boolean) {
        viewModelScope.launch {
            try {
                val delta = repo.setCompleted(habitId, date, completed)
                WidgetUpdater.updateAllAsync(app.applicationContext)
                reportScoringOutcome(delta)
            } catch (e: Exception) {
                reportScoringFailure()
            }
        }
    }

    fun setActualMinutes(habitId: Long, date: LocalDate, minutes: Int?) {
        viewModelScope.launch {
            try {
                if (!repo.setActualMinutes(habitId, date, minutes)) reportScoringFailure()
            } catch (e: Exception) { reportScoringFailure() }
        }
    }

    fun setValue(habitId: Long, date: LocalDate, value: Double) {
        viewModelScope.launch {
            try {
                val delta = repo.setValue(habitId, date, value)
                WidgetUpdater.updateAllAsync(app.applicationContext)
                reportScoringOutcome(delta)
            } catch (e: Exception) {
                reportScoringFailure()
            }
        }
    }

    fun setSkipped(habitId: Long, date: LocalDate, skipped: Boolean) {
        viewModelScope.launch {
            try {
                val delta = repo.setSkipped(habitId, date, skipped)
                WidgetUpdater.updateAllAsync(app.applicationContext)
                reportScoringOutcome(delta)
            } catch (e: Exception) {
                reportScoringFailure()
            }
        }
    }

    fun setArchived(id: Long, archived: Boolean) {
        launchGuarded {
            repo.setArchived(id, archived)
            val habit = repo.habitsFlow.first().find { it.id == id }
            if (habit != null) {
                ReminderScheduler.schedule(app.applicationContext, habit, prefs.value.notificationsEnabled)
            }
            WidgetUpdater.updateAllAsync(app.applicationContext)
        }
    }

    fun setPaused(id: Long, paused: Boolean) {
        launchGuarded {
            repo.setPaused(id, paused)
            val habit = repo.habitsFlow.first().find { it.id == id }
            if (habit != null) {
                ReminderScheduler.schedule(app.applicationContext, habit, prefs.value.notificationsEnabled)
            }
            WidgetUpdater.updateAllAsync(app.applicationContext)
        }
    }

    fun addCategory(name: String) {
        launchGuarded { repo.addCategory(name) }
    }

    fun renameCategory(id: Long, name: String) {
        launchGuarded { repo.renameCategory(id, name) }
    }

    fun deleteCategory(id: Long) {
        launchGuarded { repo.deleteCategory(id) }
    }

    fun saveNote(date: LocalDate, note: String) {
        launchGuarded { repo.saveNote(date.toEpochDay(), note) }
    }

    fun setDashboardLayout(layout: DashboardLayout) {
        launchGuarded { repo.prefs.setDashboardLayout(layout) }
    }

    fun setDashboardOrder(order: String) {
        launchGuarded { repo.prefs.setDashboardOrder(order) }
    }

    fun setDashboardVisibility(todayCard: Boolean, balanceCard: Boolean, progressCard: Boolean) {
        launchGuarded { repo.prefs.setDashboardVisibility(todayCard, balanceCard, progressCard) }
    }

    fun setGraceDays(days: Int) {
        launchGuarded {
            repo.prefs.setGraceDays(days)
            repo.processPendingScoring()
        }
    }

    fun completeRecoveryTask(taskId: String) { launchGuarded { repo.completeRecoveryTask(taskId) } }
    fun updateDisciplineConfig(config: DisciplineConfigEntity) { launchGuarded { repo.updateDisciplineConfig(config) } }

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
        val bal = transactions.value.fold(0L) { a, tx -> BalanceLogic.saturatingAdd(a, tx.points) }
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
        val bal = transactions.value.fold(0L) { a, tx -> BalanceLogic.saturatingAdd(a, tx.points) }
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
        launchGuarded {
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
        launchGuarded {
            repo.deleteHabit(id)
            ReminderScheduler.cancel(app.applicationContext, id)
            WidgetUpdater.updateAllAsync(app.applicationContext)
        }
    }

    fun moveHabit(id: Long, direction: Int) {
        launchGuarded {
            repo.moveHabit(id, direction)
            WidgetUpdater.updateAllAsync(app.applicationContext)
        }
    }

    fun recordOccurrence(habitId: Long) {
        viewModelScope.launch {
            try {
                val delta = repo.recordOccurrence(habitId, LocalDate.now())
                WidgetUpdater.updateAllAsync(app.applicationContext)
                reportScoringOutcome(delta)
            } catch (e: Exception) {
                reportScoringFailure()
            }
        }
    }

    fun undoOccurrence(habitId: Long) {
        viewModelScope.launch {
            try {
                val delta = repo.removeLastOccurrence(habitId, LocalDate.now())
                WidgetUpdater.updateAllAsync(app.applicationContext)
                reportScoringOutcome(delta)
            } catch (e: Exception) {
                reportScoringFailure()
            }
        }
    }

    fun addManualCorrection(points: Long, description: String) {
        viewModelScope.launch {
            try {
                repo.manualCorrection(points, description, LocalDate.now())
                WidgetUpdater.updateAllAsync(app.applicationContext)
                reportScoringOutcome(points)
            } catch (e: Exception) {
                reportScoringFailure()
            }
        }
    }

    fun loadSampleData() {
        viewModelScope.launch {
            try {
                repo.loadSampleData()
                val enabled = repo.prefs.current().notificationsEnabled
                repo.habitsFlow.first().forEach { habit ->
                    ReminderScheduler.schedule(app.applicationContext, habit, enabled)
                }
                WidgetUpdater.updateAllAsync(app.applicationContext)
            } catch (e: Exception) {
                reportScoringFailure()
            }
        }
    }

    fun markOnboardingSeen() {
        _showOnboarding.value = false
        launchGuarded { repo.prefs.markOnboardingSeen() }
    }

    fun setTheme(mode: ThemeMode) { launchGuarded { repo.prefs.setThemeMode(mode) } }
    fun setFinanceTheme(mode: ThemeMode) { launchGuarded { repo.prefs.setFinanceThemeMode(mode) } }
    fun setAccent(color: Int) { launchGuarded { repo.prefs.setAccentColor(color) } }
    fun setDensity(density: CardDensity) { launchGuarded { repo.prefs.setCardDensity(density) } }
    fun setSorting(sorting: DefaultSorting) { launchGuarded { repo.prefs.setDefaultSorting(sorting) } }
    fun setHomeViewMode(mode: HomeViewMode) { launchGuarded { repo.prefs.setHomeViewMode(mode) } }

    fun setNotifications(enabled: Boolean) {
        launchGuarded {
            repo.prefs.setNotificationsEnabled(enabled)
            val all = repo.habitsFlow.first()
            all.forEach { habit -> ReminderScheduler.schedule(app.applicationContext, habit, enabled) }
        }
    }

    /** Reset App (confirmed in Settings > Data & Reset with a two-step destructive
     * dialog): cancel every habit reminder alarm first, then erase all user data
     * in the repository. The reminder implementation itself is untouched; only
     * this phone's scheduled alarms for the deleted habits are cancelled. */

    suspend fun completeFinanceSetup(openings: Map<String, Long>): Result<Unit> = runCatching {
        repo.completeFinanceSetup(openings)
        WidgetUpdater.updateAllAsync(app.applicationContext)
    }
    suspend fun renameFinanceAccount(id: String, name: String): Result<Unit> = runCatching {
        repo.renameFinanceAccount(id, name)
        WidgetUpdater.updateAllAsync(app.applicationContext)
    }
    suspend fun updateFinanceOpeningBalance(id: String, openingPaise: Long): Result<Unit> = runCatching {
        repo.updateFinanceOpeningBalance(id, openingPaise)
        WidgetUpdater.updateAllAsync(app.applicationContext)
    }
    suspend fun addFinanceIncome(amountPaise: Long, accountId: String, category: String, epochDay: Long, description: String): Result<String> = runCatching {
        repo.addFinanceIncome(amountPaise, accountId, category, epochDay, description).also { WidgetUpdater.updateAllAsync(app.applicationContext) }
    }
    suspend fun addFinanceExpense(amountPaise: Long, accountId: String, category: String, epochDay: Long, description: String): Result<String> = runCatching {
        repo.addFinanceExpense(amountPaise, accountId, category, epochDay, description).also { WidgetUpdater.updateAllAsync(app.applicationContext) }
    }
    suspend fun addFinanceTransfer(fromAccountId: String, toAccountId: String, amountPaise: Long, epochDay: Long, description: String): Result<String> = runCatching {
        repo.addFinanceTransfer(fromAccountId, toAccountId, amountPaise, epochDay, description).also { WidgetUpdater.updateAllAsync(app.applicationContext) }
    }
    suspend fun saveFinanceTransaction(tx: FinanceTransactionEntity): Result<Unit> = runCatching {
        repo.saveFinanceTransaction(tx)
        WidgetUpdater.updateAllAsync(app.applicationContext)
    }
    suspend fun deleteFinanceTransaction(id: String): Result<Unit> = runCatching {
        repo.deleteFinanceTransaction(id)
        WidgetUpdater.updateAllAsync(app.applicationContext)
    }
    fun setFinanceHideWidgetBalances(hidden: Boolean) {
        launchGuarded {
            repo.prefs.setFinanceHideWidgetBalances(hidden)
            WidgetUpdater.updateAllAsync(app.applicationContext)
        }
    }


    fun setFinanceHideAmounts(hidden: Boolean) {
        launchGuarded {
            repo.prefs.setFinanceHideAmounts(hidden)
        }
    }

    fun setCashTargetRange(minPaise: Long, maxPaise: Long) {
        launchGuarded {
            repo.prefs.setCashTargetRange(minPaise.coerceAtLeast(0L), maxPaise.coerceAtLeast(0L))
        }
    }
    fun resetApp() {
        launchGuarded {
            val habitIds = repo.habitsFlow.first().map { it.id }
            repo.resetAllUserData()
            habitIds.forEach { id -> ReminderScheduler.cancel(app.applicationContext, id) }
            BalanceChargeScheduler.enqueuePeriodic(app.applicationContext)
            WidgetUpdater.updateAllAsync(app.applicationContext)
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
            notes = notes.value,
            financeAccounts = financeAccounts.value,
            financeTransactions = financeTransactions.value
        )
    )

    fun importJson(text: String): Boolean {
        return try {
            val snapshot = Backup.importJson(text)
            if (snapshot.habits.isEmpty()) {
                false
            } else {
                launchGuarded {
                    repo.replaceAll(snapshot)
                    snapshot.prefs?.let { imported -> repo.prefs.applyImportedPrefs(imported) }
                    val current = repo.prefs.current()
                    repo.habitsFlow.first().forEach { habit ->
                        ReminderScheduler.schedule(app.applicationContext, habit, current.notificationsEnabled)
                    }
                    BalanceChargeScheduler.enqueuePeriodic(app.applicationContext)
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

/** v3.5.2: there is no standalone Balance screen or bottom bar. A saved/restored
 * BALANCE tab (from older installs) redirects to Settings, whose Balance tab
 * holds the inline Balance & corrections content. Other tabs are unchanged. */
fun MainTab.redirectedTab(): MainTab = if (this == MainTab.BALANCE) MainTab.SETTINGS else this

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
                    listOf(scheme.background, scheme.surfaceVariant.copy(alpha = 0.45f), scheme.background)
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

/**
 * v3.4.1 mandatory Balance display: a compact glass pill pinned to the top-right
 * of the shared header, above every main screen. It is bound to the same
 * transaction-sum Balance as Settings/Balance (never hardcoded), so it updates
 * immediately when points are earned or deducted and is correct after restart.
 * Tapping it opens Settings > Balance tab (v3.5.2: no standalone Balance screen).
 */
@Composable
fun BalanceHeaderPill(balance: Long, onClick: (() -> Unit)?, compact: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
        color = scheme.surface.copy(alpha = 0.92f),
        border = androidx.compose.foundation.BorderStroke(1.dp, scheme.outline.copy(alpha = 0.8f)),
        shadowElevation = 4.dp,
        modifier = Modifier
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .semantics { contentDescription = "Balance ${BalanceLogic.formatPoints(balance)} points" }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Balance",
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.width(if (compact) 6.dp else 8.dp))
            Text(
                BalanceLogic.formatSigned(balance),
                style = MaterialTheme.typography.labelLarge,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (balance < 0) scheme.error else scheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
            Spacer(modifier = Modifier.width(if (compact) 3.dp else 4.dp))
            Text(
                "pts",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant
            )
        }
    }
}


@Composable
fun SystemAppRoot(
    vm: SystemViewModel,
    destination: String? = null,
    destinationAccountId: String? = null,
    destinationNonce: Long = 0L
) {
    val habits by vm.habits.collectAsState()
    val completions by vm.completions.collectAsState()
    val prefs by vm.prefs.collectAsState()
    val transactions by vm.transactions.collectAsState()
    val events by vm.events.collectAsState()
    val balanceSettings by vm.balanceSettings.collectAsState()
    val categories by vm.categories.collectAsState()
    val notes by vm.notes.collectAsState()
    val disciplineCycles by vm.disciplineCycles.collectAsState()
    val disciplineFailures by vm.disciplineFailures.collectAsState()
    val disciplineLevels by vm.disciplineLevels.collectAsState()
    val recoveryTasks by vm.recoveryTasks.collectAsState()
    val disciplineConfig by vm.disciplineConfig.collectAsState()
    val financeAccounts by vm.financeAccounts.collectAsState()
    val financeTransactions by vm.financeTransactions.collectAsState()
    val pointsFeedback by vm.pointsFeedback.collectAsState()
    val appReady by vm.appReady.collectAsState()
    val showOnboarding by vm.showOnboarding.collectAsState()
    var feedbackVisible by remember { mutableStateOf(false) }
    LaunchedEffect(pointsFeedback?.atMillis) {
        val feedback = pointsFeedback
        if (feedback != null) {
            feedbackVisible = true
            delay(2600)
            if (pointsFeedback?.atMillis == feedback.atMillis) {
                feedbackVisible = false
            }
        }
    }
    val transactionBalance = remember(transactions) {
        transactions.fold(0L) { acc, tx -> BalanceLogic.saturatingAdd(acc, tx.points) }
    }
    // The displayed balance is always the sum of saved transactions — the one
    // authoritative source. The cached settings balance is only scheduling
    // state for automatic charges and is reconciled from the ledger on write.
    val balance = transactionBalance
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
    var settingsStartTab by remember { mutableStateOf(SettingsTab.BALANCE) }
    LaunchedEffect(tab) {
        if (tab == MainTab.BALANCE) {
            settingsStartTab = SettingsTab.BALANCE
            tab = tab.redirectedTab()
        }
    }
    var detailId by rememberSaveable { mutableStateOf<Long?>(null) }
    var formOpen by rememberSaveable { mutableStateOf(false) }
    var formIsEdit by rememberSaveable { mutableStateOf(false) }
    var formHabitId by rememberSaveable { mutableStateOf<Long?>(null) }
    // Module chooser is shown after onboarding on normal launch. Widget
    // deep links set the initial module (and tab below) directly.
    var module by rememberSaveable {
        mutableStateOf(
            when {
                destination == null -> "choose"
                destination.startsWith("finance_") -> "finance"
                else -> "habits"
            }
        )
    }
    LaunchedEffect(destinationNonce, destination) {
        when (destination) {
            "habits_today" -> { module = "habits"; tab = MainTab.DASHBOARD; detailId = null; formOpen = false }
            "habit_progress" -> { module = "habits"; tab = MainTab.STATISTICS; detailId = null; formOpen = false }
            "habit_balance" -> { module = "habits"; settingsStartTab = SettingsTab.BALANCE; tab = MainTab.SETTINGS; detailId = null; formOpen = false }
            else -> if (destination != null && destination.startsWith("finance_")) module = "finance"
        }
    }
    val financeTotalPaise = remember(financeAccounts, financeTransactions) {
        com.system.habits.data.FinanceLogic.totalBalance(financeAccounts, financeTransactions)
    }

    fun closeForm() {
        formOpen = false
        formIsEdit = false
        formHabitId = null
    }

    BackHandler(enabled = module == "habits" && (formOpen || detailId != null || tab != MainTab.DASHBOARD)) {
        when {
            formOpen -> closeForm()
            detailId != null -> detailId = null
            else -> tab = MainTab.DASHBOARD
        }
    }
    // At the habit dashboard root, system back returns to the module chooser
    // so the user can switch to Finance without force-quitting. The habit
    // header/Balance pill is unchanged; the Finance header has its own
    // Habits button and onExitToChooser path.
    BackHandler(enabled = module == "habits" && !formOpen && detailId == null && tab == MainTab.DASHBOARD) {
        module = "choose"
    }

    SystemTheme(themeMode = prefs.themeMode, accentColor = prefs.accentColor) {
        Box(modifier = Modifier.fillMaxSize()) {
            GlassBackground()
            if (!appReady) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("LevelUp", color = MaterialTheme.colorScheme.onSurface)
                }
            } else if (showOnboarding) {
                OnboardingScreen(onContinue = { vm.markOnboardingSeen() })
            } else if (module == "choose") {
                ModuleChooserScreen(
                    financeSetupDone = prefs.financeSetupDone && financeAccounts.size >= 4,
                    financeTotalPaise = financeTotalPaise,
                    onOpenHabits = { module = "habits" },
                    onOpenFinance = { module = "finance" }
                )
            } else if (module == "finance") {
                // Finance Tracker carries its own theme choice; the Habit Tracker
                // theme is untouched. The nested background covers the shared glow
                // layer so light finance themes do not sit on a dark backdrop.
                SystemTheme(themeMode = prefs.financeThemeMode, accentColor = prefs.accentColor) {
                    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        FinanceTrackerScreen(
                    vm = vm,
                    accounts = financeAccounts,
                    transactions = financeTransactions,
                    prefs = prefs,
                    onOpenHabits = { module = "habits" },
                    onExitToChooser = { module = "choose" },
                    action = destination?.takeIf { it.startsWith("finance_") },
                    actionNonce = destinationNonce,
                    actionAccountId = destinationAccountId
                        )
                    }
                }
            } else {
            Scaffold(
                containerColor = Color.Transparent
            ) { padding ->
                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                  Column(modifier = Modifier.fillMaxSize()) {
                    if (!formOpen && (detailId != null || (tab != MainTab.DASHBOARD && tab != MainTab.STATISTICS && tab != MainTab.SETTINGS))) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BalanceHeaderPill(
                                balance = balance,
                                onClick = if (detailId == null) ({ settingsStartTab = SettingsTab.BALANCE; tab = MainTab.SETTINGS }) else null
                            )
                        }
                    }
                    Box(modifier = Modifier.fillMaxSize().weight(1f)) {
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
                                    balance = balance,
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
                                // v3.4.0 screenshot home: gear -> Settings (Balance inside),
                                // graph icon -> multi-line progress graph, purple + -> add habit,
                                // bottom pill switches WIDE / TABLE / MONTH views. No PRO button.
                                val sorted = remember(habits, completionsByHabit, prefs.defaultSorting) {
                                    sortHabits(habits, completionsByHabit, prefs.defaultSorting, LocalDate.now())
                                }
                                KitHomeScreen(
                                    habits = sorted,
                                    completionsByHabit = completionsByHabit,
                                    skippedByHabit = skippedByHabit,
                                    prefs = prefs,
                                    onSortingChange = { vm.setSorting(it) },
                                    onOpenSettings = { tab = MainTab.SETTINGS },
                                    onOpenGraph = { tab = MainTab.STATISTICS },
                                    onOpenCalendar = { tab = MainTab.CALENDAR },
                                    onAdd = {
                                        formHabitId = null
                                        formIsEdit = false
                                        formOpen = true
                                    },
                                    onOpenHabit = { detailId = it },
                                    onToggleDay = { id, date, done -> vm.toggleDay(id, date, done) },
                                    balance = balance,
                                    onOpenBalance = { settingsStartTab = SettingsTab.BALANCE; tab = MainTab.SETTINGS },
                                    onViewModeChange = { vm.setHomeViewMode(it) }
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
                                    onOpenBalance = { settingsStartTab = SettingsTab.BALANCE; tab = MainTab.SETTINGS },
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
                                onSaveNote = { date, note -> vm.saveNote(date, note) },
                                onBack = { tab = MainTab.DASHBOARD }
                            )
                            MainTab.BALANCE -> { /* v3.5.2: no standalone Balance; LaunchedEffect redirects to Settings > Balance */ }
                            MainTab.STATISTICS -> StatisticsScreen(
                                habits = habits,
                                completions = completions,
                                events = events,
                                transactions = transactions,
                                categories = categories,
                                cycles = disciplineCycles,
                                failures = disciplineFailures,
                                levels = disciplineLevels,
                                recoveryTasks = recoveryTasks,
                                accentColor = prefs.accentColor,
                                onOpenHabit = { detailId = it },
                                onOpenBalance = { settingsStartTab = SettingsTab.BALANCE; tab = MainTab.SETTINGS },
                                onSetActualMinutes = { id, date, minutes -> vm.setActualMinutes(id, date, minutes) }
                            )
                            MainTab.SETTINGS -> SettingsScreen(
                                onLogout = { module = "choose" },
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
                                onResetApp = { vm.resetApp() },
                                onDashboardLayoutChange = { vm.setDashboardLayout(it) },
                                onDashboardOrderChange = { vm.setDashboardOrder(it) },
                                onDashboardVisibilityChange = { todayCard, balanceCard, progressCard -> vm.setDashboardVisibility(todayCard, balanceCard, progressCard) },
                                onGraceChange = { vm.setGraceDays(it) },
                                onShareProgressText = { vm.shareProgressText() },
                                onShareProgressImage = { vm.shareProgressImage() },
                                onShareHistoryCsv = { vm.shareHistoryCsv() },
                                onShareTransactionsCsv = { vm.shareTransactionsCsv() },
                                onShareStatsJson = { vm.shareStatsJson() },
                                balance = balance,
                                transactions = transactions,
                                balanceSettings = balanceSettings,
                                disciplineCycles = disciplineCycles,
                                disciplineFailures = disciplineFailures,
                                disciplineLevels = disciplineLevels,
                                recoveryTasks = recoveryTasks,
                                disciplineConfig = disciplineConfig ?: DisciplineConfigEntity(),
                                onCompleteRecoveryTask = { vm.completeRecoveryTask(it) },
                                onDisciplineConfigChange = { vm.updateDisciplineConfig(it) },
                                scoreLast7 = DisciplineProtocol.performanceScore(habits, completions, LocalDate.now(), 7),
                                scoreWeek = DisciplineProtocol.performanceScoreRange(habits, completions, weekRange(LocalDate.now()).first, LocalDate.now()),
                                scoreMonth = DisciplineProtocol.performanceScoreRange(habits, completions, YearMonth.now().atDay(1), LocalDate.now()),
                                onManualCorrection = { points, description -> vm.addManualCorrection(points, description) },
                                onBack = { tab = MainTab.DASHBOARD },
                                onOpenCalendar = { tab = MainTab.CALENDAR },
                                initialTab = settingsStartTab,
                                onLoadSampleData = { vm.loadSampleData() }
                            )
                        }
                    }
                    }
                }
                }
            }
            }
            val feedback = pointsFeedback
            AnimatedVisibility(
                visible = feedbackVisible && feedback != null,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut(),
                modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(bottom = 72.dp)
            ) {
                val current = feedback
                if (current != null) {
                    Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                        color = androidx.compose.material3.MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.material3.MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        shadowElevation = 8.dp
                    ) {
                        Text(
                            text = if (current.isError) "Couldn\u2019t save \u2014 try again" else "${BalanceLogic.formatSigned(current.delta)} points",
                            style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                current.isError || current.delta < 0 -> androidx.compose.material3.MaterialTheme.colorScheme.error
                                else -> androidx.compose.material3.MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}
