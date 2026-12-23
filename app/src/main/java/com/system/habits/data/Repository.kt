package com.system.habits.data

import com.system.habits.ui.BalanceLogic
import com.system.habits.ui.HABIT_COLORS
import com.system.habits.ui.formatValue
import kotlinx.coroutines.flow.Flow
import androidx.room.withTransaction
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

enum class SeedResult { FRESH_SEEDED, EXISTING_DATA, EMPTY }

class HabitRepository(
    private val database: AppDatabase,
    val prefs: PrefsRepository
) {
    private val habitDao = database.habitDao()
    private val completionDao = database.completionDao()
    private val eventDao = database.habitEventDao()
    private val balanceDao = database.balanceDao()
    private val categoryDao = database.categoryDao()
    private val noteDao = database.dayNoteDao()
    private val disciplineDao = database.disciplineDao()
    private val financeDao = database.financeDao()
    private val lock = Mutex()

    val habitsFlow: Flow<List<HabitEntity>> = habitDao.observeAll()
    val completionsFlow: Flow<List<CompletionEntity>> = completionDao.observeAll()
    val eventsFlow: Flow<List<HabitEventEntity>> = eventDao.observeAll()
    val transactionsFlow: Flow<List<BalanceTransactionEntity>> = balanceDao.observeTransactions()
    val balanceSettingsFlow: Flow<BalanceSettingsEntity?> = balanceDao.observeSettings()
    val prefsFlow: Flow<AppPrefs> = prefs.prefs
    val categoriesFlow: Flow<List<CategoryEntity>> = categoryDao.observeAll()
    val notesFlow: Flow<List<DayNoteEntity>> = noteDao.observeAll()
    val disciplineCyclesFlow: Flow<List<DisciplineCycleEntity>> = disciplineDao.observeCycles()
    val disciplineFailuresFlow: Flow<List<DisciplineFailureEntity>> = disciplineDao.observeFailures()
    val disciplineLevelsFlow: Flow<List<DisciplineLevelEventEntity>> = disciplineDao.observeLevels()
    val recoveryTasksFlow: Flow<List<RecoveryTaskEntity>> = disciplineDao.observeTasks()
    val disciplineConfigFlow: Flow<DisciplineConfigEntity?> = disciplineDao.observeConfig()
    val financeAccountsFlow: Flow<List<FinanceAccountEntity>> = financeDao.observeAccounts()
    val financeTransactionsFlow: Flow<List<FinanceTransactionEntity>> = financeDao.observeTransactions()

    private fun today(): LocalDate = LocalDate.now()

    private suspend fun ensureSettingsLocked(): BalanceSettingsEntity {
        balanceDao.getSettings()?.let { return it }
        val fresh = BalanceSettingsEntity(
            id = 1,
            balance = 0,
            processingStartEpochDay = today().toEpochDay()
        )
        balanceDao.upsertSettings(fresh)
        return fresh
    }

    suspend fun ensureInitialized() {
        lock.withLock { database.withTransaction { ensureSettingsLocked() } }
    }

    /**
     * First-launch seeding (v3.5.2). Fresh installs (never seeded, no habits,
     * sample not loaded) get through-engine demo data. Upgraded installs with
     * real habits are NEVER seeded or overwritten. An empty but already-seeded
     * database (after Reset App) stays empty — no auto-reseed.
     */
    suspend fun seedIfNeeded(): SeedResult {
        ensureInitialized()
        val cur = prefs.current()
        val count = habitDao.count()
        if (!cur.seeded && count == 0 && !cur.sampleDataLoaded) {
            loadSampleDataInternal()
            prefs.markSeeded()
            prefs.markSampleDataLoaded()
            return SeedResult.FRESH_SEEDED
        }
        if (count > 0) {
            if (!cur.seeded) prefs.markSeeded()
            return SeedResult.EXISTING_DATA
        }
        if (!cur.seeded) prefs.markSeeded()
        return SeedResult.EMPTY
    }

    /** One-time Settings action. Idempotent: the persisted flag plus
     * skip-any-existing-name makes repeat taps/restarts/upgrades safe. */
    suspend fun loadSampleData(): Boolean {
        if (prefs.current().sampleDataLoaded) return false
        val added = loadSampleDataInternal()
        prefs.markSampleDataLoaded()
        prefs.markSeeded()
        return added
    }

    /** Onboarding gate: fresh installs and an empty post-Reset app show it;
     * upgraded installs with data are silently marked seen and never see it. */
    suspend fun resolveOnboardingAfterSeed(result: SeedResult): Boolean {
        if (prefs.current().onboardingSeen) return false
        return when (result) {
            SeedResult.FRESH_SEEDED, SeedResult.EMPTY -> true
            SeedResult.EXISTING_DATA -> {
                prefs.markOnboardingSeen()
                false
            }
        }
    }

    private data class DemoDef(
        val name: String, val description: String, val icon: String, val color: Int,
        val isBad: Boolean, val reminderEnabled: Boolean, val reminderMinutes: Int,
        val ageDays: Long, val threshold: Long, val salt: Long,
        val reward: Long, val missed: Long, val avoidanceReward: Long, val occurrencePenalty: Long,
        val doneToday: Boolean, val sugarOccurrenceOffsets: Set<Long> = emptySet()
    )

    private suspend fun loadSampleDataInternal(): Boolean {
        val todayDate = today()
        val zone = ZoneId.systemDefault()
        val existingNames = habitDao.listAll().map { it.name.trim().lowercase() }.toSet()
        val demos = listOf(
            DemoDef("Gym", "Workout session", "⚡", 0xFF2196F3.toInt(), false, true, 420, 44, 80, 11, 50, 20, 0, 0, true),
            DemoDef("Study", "Focused study session", "✎", 0xFF00B4AD.toInt(), false, false, 450, 44, 72, 53, 40, 15, 0, 0, true),
            DemoDef("Sleep", "In bed by your set time", "☾", 0xFF9C27B0.toInt(), false, false, 450, 44, 82, 29, 30, 10, 0, 0, true),
            DemoDef("Reading", "Read for a while", "★", 0xFFFF9800.toInt(), false, false, 450, 13, 65, 71, 40, 10, 0, 0, false),
            DemoDef("Sugar", "No sugary snacks or drinks", "●", 0xFFF44336.toInt(), true, false, 450, 44, 88, 97, 0, 0, 30, 20, true, setOf(24, 12, 5))
        )
        var anyAdded = false
        val newIds = mutableListOf<Long>()
        for (demo in demos) {
            if (demo.name.lowercase() in existingNames) continue
            val start = todayDate.minusDays(demo.ageDays)
            val createdAt = start.atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
            val habit = HabitEntity(
                name = demo.name,
                description = demo.description,
                icon = demo.icon,
                color = demo.color,
                scheduleType = ScheduleType.DAILY.name,
                weekdaysMask = 0,
                weeklyTarget = 1,
                customIntervalDays = 1,
                reminderEnabled = demo.reminderEnabled,
                reminderMinutes = demo.reminderMinutes,
                sortOrder = 0,
                createdAt = createdAt,
                habitType = if (demo.isBad) HabitType.BAD.name else HabitType.GOOD.name,
                trackType = if (demo.isBad) TrackType.QUIT.name else TrackType.YES_NO.name,
                rewardPoints = demo.reward,
                missedPenalty = demo.missed,
                avoidanceReward = demo.avoidanceReward,
                occurrencePenalty = demo.occurrencePenalty,
                penaltyFrequency = PenaltyFrequency.PER_OCCURRENCE.name,
                scoringStartEpochDay = start.toEpochDay()
            )
            val id = addHabit(habit)
            newIds.add(id)
            anyAdded = true
            var day = start
            while (!day.isAfter(todayDate)) {
                val offsetAgo = todayDate.toEpochDay() - day.toEpochDay()
                val ts = day.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
                val pseudo = (((day.toEpochDay() * 31) + demo.salt * 101) % 100 + 100) % 100
                if (demo.isBad && offsetAgo in demo.sugarOccurrenceOffsets) {
                    recordOccurrence(id, day, ts)
                } else {
                    val done = if (day == todayDate) demo.doneToday else pseudo < demo.threshold
                    if (done) {
                        setCompleted(id, day, true, processAfter = false, nowOverride = ts)
                    }
                }
                day = day.plusDays(1)
            }
        }
        if (newIds.isNotEmpty()) {
            lock.withLock {
                database.withTransaction {
                    val now = System.currentTimeMillis()
                    processGoodMissedLocked(todayDate, now, newIds.toSet())
                    processAutoChargesLocked(now)
                }
            }
        }
        return anyAdded
    }

    suspend fun addHabit(habit: HabitEntity): Long = lock.withLock {
        database.withTransaction {
            ensureSettingsLocked()
            val nextOrder = habitDao.maxSortOrder() + 1
            val toSave = habit.copy(
                id = 0,
                sortOrder = nextOrder,
                scoringStartEpochDay = if (habit.scoringStartEpochDay > 0) habit.scoringStartEpochDay else today().toEpochDay(),
                createdAt = if (habit.createdAt > 0) habit.createdAt else System.currentTimeMillis()
            )
            habitDao.upsert(toSave)
        }
    }

    suspend fun updateHabit(habit: HabitEntity) {
        lock.withLock {
            database.withTransaction {
                val existing = habitDao.byId(habit.id)
                val merged = habit.copy(
                    scoringStartEpochDay = when {
                        existing != null && habit.scoringStartEpochDay == 0L -> existing.scoringStartEpochDay
                        habit.scoringStartEpochDay > 0 -> habit.scoringStartEpochDay
                        else -> today().toEpochDay()
                    }
                )
                habitDao.update(merged)
            }
        }
    }

    suspend fun deleteHabit(id: Long) {
        lock.withLock {
            database.withTransaction {
                ensureSettingsLocked()
                // Completions/events cascade; balance transactions intentionally survive (no FK, name snapshot kept).
                habitDao.deleteById(id)
            }
        }
    }

    suspend fun moveHabit(id: Long, direction: Int) {
        lock.withLock {
            database.withTransaction {
                val list = habitDao.listAll()
                val index = list.indexOfFirst { it.id == id }
                val target = index + direction
                if (index >= 0 && target in list.indices) {
                    val a = list[index]
                    val b = list[target]
                    habitDao.update(a.copy(sortOrder = b.sortOrder))
                    habitDao.update(b.copy(sortOrder = a.sortOrder))
                }
            }
        }
    }

    /** The single authoritative balance: the saturating sum of saved transactions. */
    private suspend fun authoritativeBalanceLocked(): Long =
        balanceDao.allPoints().fold(0L) { acc, points -> BalanceLogic.saturatingAdd(acc, points) }

    /**
     * Inserts one append-only transaction and refreshes the cached settings
     * balance from the transaction sum, inside the caller's Room transaction,
     * so the ledger row and the balance effect always commit together or not
     * at all. A duplicate reference key inserts nothing and changes nothing.
     */
    private suspend fun applyTransactionLocked(tx: BalanceTransactionEntity, nowMillis: Long): Boolean {
        val settings = ensureSettingsLocked()
        val insertedId = balanceDao.insertTransaction(tx)
        if (insertedId == -1L) return false
        val newBalance = authoritativeBalanceLocked()
        val next = BalanceLogic.adjustNextCharge(newBalance, settings.nextChargeTimestamp, nowMillis, settings.intervalMillis)
        balanceDao.upsertSettings(
            settings.copy(balance = newBalance, nextChargeTimestamp = next)
        )
        return true
    }

    private suspend fun processAutoChargesLocked(nowMillis: Long) {
        val settings = ensureSettingsLocked()
        val currentBalance = authoritativeBalanceLocked()
        val plan = BalanceLogic.planAutoCharges(
            balance = currentBalance,
            lastProcessedTimestamp = settings.lastProcessedTimestamp,
            nextChargeTimestamp = settings.nextChargeTimestamp,
            chargeAmount = settings.chargeAmount,
            intervalMillis = settings.intervalMillis,
            nowMillis = nowMillis
        )
        if (plan.scheduledTimestamps.isEmpty()) {
            if (plan.nextChargeTimestamp != settings.nextChargeTimestamp ||
                plan.lastProcessedTimestamp != settings.lastProcessedTimestamp ||
                currentBalance != settings.balance
            ) {
                balanceDao.upsertSettings(
                    settings.copy(
                        balance = currentBalance,
                        lastProcessedTimestamp = plan.lastProcessedTimestamp,
                        nextChargeTimestamp = plan.nextChargeTimestamp
                    )
                )
            }
            return
        }
        for (ts in plan.scheduledTimestamps) {
            val date = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()
            balanceDao.insertTransaction(
                BalanceTransactionEntity(
                    referenceKey = BalanceLogic.autoChargeRef(ts),
                    type = TransactionType.AUTO_NEGATIVE_CHARGE.name,
                    habitId = null,
                    habitName = "",
                    points = -settings.chargeAmount.coerceAtLeast(0),
                    epochDay = date.toEpochDay(),
                    occurredAt = ts,
                    description = "Automatic negative-balance charge"
                )
            )
        }
        val finalBalance = authoritativeBalanceLocked()
        balanceDao.upsertSettings(
            settings.copy(
                balance = finalBalance,
                lastProcessedTimestamp = plan.lastProcessedTimestamp,
                nextChargeTimestamp = if (finalBalance >= 0) 0L else plan.nextChargeTimestamp
            )
        )
    }

    suspend fun processAutoCharges(nowMillis: Long = System.currentTimeMillis()) {
        lock.withLock { database.withTransaction { processAutoChargesLocked(nowMillis) } }
    }

    suspend fun processGoodMissed(todayDate: LocalDate = today()) {
        lock.withLock { database.withTransaction { processGoodMissedLocked(todayDate, System.currentTimeMillis()) } }
    }

    private suspend fun ensureDisciplineConfigLocked(): DisciplineConfigEntity =
        disciplineDao.getConfig() ?: DisciplineConfigEntity().also { disciplineDao.saveConfig(it) }

    private suspend fun ensureActiveDisciplineCycleLocked(now: Long): DisciplineCycleEntity {
        disciplineDao.activeCycle()?.let { return it }
        val cycle = DisciplineCycleEntity(cycleId = UUID.randomUUID().toString(), startedAt = now)
        disciplineDao.insertCycle(cycle)
        return disciplineDao.activeCycle() ?: cycle
    }

    private suspend fun eligibleRollingFailuresLocked(todayDate: LocalDate): List<DisciplineFailureEntity> {
        val eligibleHabits = habitDao.listAll().filter { !it.archived && !it.paused && it.isGood() }.associateBy { it.id }
        val from = todayDate.minusDays(6).toEpochDay()
        val until = todayDate.toEpochDay()
        return disciplineDao.listFailures().filter { event ->
            val habit = eligibleHabits[event.habitId] ?: return@filter false
            if (!event.active || event.epochDay !in from..until || event.epochDay < habit.scoringStartEpochDay) return@filter false
            val day = LocalDate.ofEpochDay(event.epochDay)
            if (habit.schedule() == ScheduleType.WEEKLY && event.eventId.startsWith("missed-week:")) true
            else {
                val skipped = completionDao.onDay(habit.id, event.epochDay)?.isSkipped() == true
                com.system.habits.ui.isScheduledOn(habit, day, if (skipped) setOf(event.epochDay) else emptySet())
            }
        }
    }

    private suspend fun reconcileDisciplineLevelsLocked(correctedEventIds: Set<String>, todayDate: LocalDate, now: Long) {
        val failures = eligibleRollingFailuresLocked(todayDate)
        val levels = disciplineDao.listLevels().filter { it.reversedAt == 0L }
        for (event in levels) {
            val contributors = event.triggerFailureIds.split(",").toSet()
            val stillQualified = failures.count { it.cycleId == event.cycleId } >= event.triggerThreshold
            if (!stillQualified && contributors.any { it in correctedEventIds } && event.pointsDeducted > 0L) {
                val tx = BalanceTransactionEntity(
                    referenceKey = "discipline-reversal:${event.eventId}",
                    type = TransactionType.MANUAL_CORRECTION.name,
                    habitName = "",
                    points = event.pointsDeducted,
                    epochDay = todayDate.toEpochDay(),
                    occurredAt = now,
                    description = "Correction: reverse Level ${event.level} discipline deduction"
                )
                applyTransactionLocked(tx, now)
                disciplineDao.updateLevel(event.copy(reversedAt = now))
            }
        }
    }

    private suspend fun maybeExitRecoveryLocked(todayDate: LocalDate, now: Long) {
        val cycle = disciplineDao.activeCycle() ?: return
        val recoveryActivated = disciplineDao.levelEvent("${cycle.cycleId}:level:5") != null
        if (!recoveryActivated) return
        val tasks = disciplineDao.tasksForCycle(cycle.cycleId)
        val rollingCount = eligibleRollingFailuresLocked(todayDate).size
        if (tasks.isNotEmpty() && tasks.all { it.completedAt > 0L } && rollingCount < 12) {
            disciplineDao.updateCycle(cycle.copy(status = "COMPLETED", completedAt = now))
            ensureActiveDisciplineCycleLocked(now)
        }
    }

    private suspend fun recordDisciplineFailureLocked(eventId: String, habitId: Long, epochDay: Long, now: Long, referenceDate: LocalDate) {
        val cycle = ensureActiveDisciplineCycleLocked(now)
        val old = disciplineDao.failure(eventId)
        if (old == null) {
            disciplineDao.insertFailure(DisciplineFailureEntity(eventId, habitId, epochDay, cycle.cycleId, true, now))
        } else if (!old.active) {
            disciplineDao.updateFailure(old.copy(active = true, recordedAt = now))
        }
        val config = ensureDisciplineConfigLocked()
        val window = eligibleRollingFailuresLocked(referenceDate)
        val cycleFailures = window.filter { it.cycleId == cycle.cycleId }.size
        val already = disciplineDao.listLevels().filter { it.cycleId == cycle.cycleId }.map { it.level }.toSet()
        var currentCycle = disciplineDao.activeCycle() ?: cycle
        for (rule in DisciplineProtocol.newlyCrossed(cycleFailures, already, config)) {
            val eventKey = "${currentCycle.cycleId}:level:${rule.level}"
            val gross = currentCycle.grossPenalty
            val deduction = DisciplineProtocol.cappedDeduction(rule.deduction, gross)
            val levelEvent = DisciplineLevelEventEntity(
                eventId = eventKey, cycleId = currentCycle.cycleId, level = rule.level,
                triggerCount = cycleFailures, triggerThreshold = rule.threshold,
                pointsDeducted = deduction, occurredAt = now,
                triggerFailureIds = window.filter { it.cycleId == currentCycle.cycleId }.map { it.eventId }.sorted().joinToString(",")
            )
            if (disciplineDao.insertLevel(levelEvent) != -1L) {
                if (deduction > 0L) {
                    applyTransactionLocked(
                        BalanceTransactionEntity(
                            referenceKey = "discipline:$eventKey", type = TransactionType.DISCIPLINE_PENALTY.name,
                            habitName = "", points = -deduction, epochDay = epochDay, occurredAt = now,
                            description = "Level ${rule.level} — ${rule.name} (${cycleFailures} rolling failures; cycle ${currentCycle.cycleId})"
                        ), now
                    )
                }
                currentCycle = currentCycle.copy(grossPenalty = BalanceLogic.saturatingAdd(currentCycle.grossPenalty, deduction))
                disciplineDao.updateCycle(currentCycle)
            }
        }
        if (disciplineDao.levelEvent("${cycle.cycleId}:level:5") != null) {
            val taskConfig = ensureDisciplineConfigLocked()
            val taskDefs = taskConfig.challengeTypesCsv.split(',').map { it.trim() }.filter { it in setOf("STUDY", "WALK", "WORKSPACE", "PLANNING") }.ifEmpty { listOf("STUDY", "WALK", "WORKSPACE", "PLANNING") }
            for (type in taskDefs) {
                val duration = when (type) { "STUDY" -> taskConfig.studyMin; "WALK" -> taskConfig.walkMin; else -> 0 }
                disciplineDao.insertTask(RecoveryTaskEntity("${cycle.cycleId}:$type", cycle.cycleId, type, duration, now))
            }
        }
    }

    private suspend fun retractDisciplineFailureLocked(habitId: Long, epochDay: Long, todayDate: LocalDate, now: Long) {
        val habit = habitDao.byId(habitId)
        val all = disciplineDao.listFailures().filter { it.active && it.habitId == habitId }
        val candidates = if (habit?.schedule() == ScheduleType.WEEKLY) {
            val targetWeek = com.system.habits.ui.weekRange(LocalDate.ofEpochDay(epochDay)).first.toEpochDay()
            all.filter { event -> event.eventId.startsWith("missed-week:$habitId:$targetWeek:") }
                .maxByOrNull { it.eventId.substringAfterLast(':').toIntOrNull() ?: -1 }?.let(::listOf).orEmpty()
        } else all.filter { it.epochDay == epochDay }
        candidates.forEach { disciplineDao.updateFailure(it.copy(active = false)) }
        if (candidates.isNotEmpty()) {
            reconcileDisciplineLevelsLocked(candidates.map { it.eventId }.toSet(), todayDate, now)
            maybeExitRecoveryLocked(todayDate, now)
        }
    }

    suspend fun completeRecoveryTask(taskId: String): Boolean = lock.withLock {
        database.withTransaction {
            val all = disciplineDao.observeTasks().first()
            val task = all.firstOrNull { it.taskId == taskId } ?: return@withTransaction false
            if (task.completedAt > 0L) return@withTransaction false
            val now = System.currentTimeMillis()
            disciplineDao.updateTask(task.copy(completedAt = now))
            maybeExitRecoveryLocked(today(), now)
            true
        }
    }

    suspend fun updateDisciplineConfig(config: DisciplineConfigEntity): Boolean = lock.withLock {
        val thresholds = config.thresholdsCsv.split(',').mapNotNull { it.trim().toIntOrNull() }
        val deductions = config.deductionsCsv.split(',').mapNotNull { it.trim().toLongOrNull() }
        val challengeTypes = config.challengeTypesCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (!DisciplineProtocol.validConfig(thresholds, deductions) || config.studyMin !in 30..60 || config.studyMax !in config.studyMin..60 || config.walkMin !in 20..45 || config.walkMax !in config.walkMin..45 || challengeTypes.isEmpty() || challengeTypes.distinct().size != challengeTypes.size || challengeTypes.any { it !in setOf("STUDY", "WALK", "WORKSPACE", "PLANNING") }) return@withLock false
        database.withTransaction { disciplineDao.saveConfig(config.copy(id = 1)) }
        true
    }

    private suspend fun processGoodMissedLocked(todayDate: LocalDate, nowMillis: Long, onlyHabitIds: Set<Long>? = null) {
        val grace = prefs.current().graceDays
        val habits = habitDao.listAll().filter { it.isGood() && !it.archived && !it.paused && (onlyHabitIds == null || it.id in onlyHabitIds) }
        for (habit in habits) {
            val rows = completionDao.listForHabit(habit.id)
            val skippedDays = rows.filter { it.isSkipped() }.map { it.epochDay }.toSet()
            val completedDates = rows.filter { c ->
                !c.isSkipped() && (!habit.isQuantified() || c.value >= habit.targetValue)
            }.map { LocalDate.ofEpochDay(it.epochDay) }.toSet()
            if (habit.schedule() == ScheduleType.WEEKLY) {
                for (weekStart in BalanceLogic.missedWeeksForWeeklyGood(habit, completedDates, todayDate, skippedDays)) {
                    val weekEnd = weekStart.plusDays(6)
                    val missedCount = BalanceLogic.weeklyMissedCount(habit, weekStart, completedDates, skippedDays)
                    repeat(missedCount) { index -> recordDisciplineFailureLocked("missed-week:${habit.id}:${weekStart.toEpochDay()}:$index", habit.id, weekEnd.toEpochDay(), nowMillis, todayDate) }
                    if (habit.missedPenalty == 0L) continue
                    applyTransactionLocked(
                        BalanceTransactionEntity(
                            referenceKey = BalanceLogic.goodMissedWeekRef(habit.id, weekStart.toEpochDay()),
                            type = TransactionType.GOOD_MISSED_PENALTY.name,
                            habitId = habit.id,
                            habitName = habit.name,
                            points = -habit.missedPenalty.coerceAtLeast(0),
                            epochDay = weekStart.plusDays(6).toEpochDay(),
                            occurredAt = nowMillis,
                            description = "${habit.name} missed this week"
                        ), nowMillis
                    )
                }
            } else {
                for (day in BalanceLogic.missedDaysForGood(habit, completedDates, todayDate, grace, skippedDays)) {
                    recordDisciplineFailureLocked("missed:${habit.id}:${day.toEpochDay()}", habit.id, day.toEpochDay(), nowMillis, todayDate)
                    if (habit.missedPenalty == 0L) continue
                    applyTransactionLocked(
                        BalanceTransactionEntity(
                            referenceKey = BalanceLogic.goodMissedRef(habit.id, day.toEpochDay()),
                            type = TransactionType.GOOD_MISSED_PENALTY.name,
                            habitId = habit.id,
                            habitName = habit.name,
                            points = -habit.missedPenalty.coerceAtLeast(0),
                            epochDay = day.toEpochDay(),
                            occurredAt = nowMillis,
                            description = "${habit.name} missed"
                        ), nowMillis
                    )
                }
            }
        }
        maybeExitRecoveryLocked(todayDate, nowMillis)
    }

    suspend fun processPendingScoring(nowMillis: Long = System.currentTimeMillis()) {
        lock.withLock {
            database.withTransaction {
                processGoodMissedLocked(today(), nowMillis)
                processAutoChargesLocked(nowMillis)
            }
        }
    }

    /**
     * Marks a Yes/No or Quit habit done/undone for a date.
     * Returns the net points actually applied by this action (reward credits,
     * undo reversals and late-missed reversals), or 0 when nothing was applied.
     * The completion row, its transaction and the balance effect commit in one
     * Room transaction: callers only see success (and the returned points) when
     * the whole operation persisted. Undo appends a reversal transaction for
     * the exact amount originally credited; history is never edited or deleted.
     */
    suspend fun setActualMinutes(habitId: Long, date: LocalDate, minutes: Int?): Boolean = lock.withLock {
        require(minutes == null || minutes in 1..1440) { "Actual duration must be 1–1440 minutes or unknown." }
        database.withTransaction {
            val row = completionDao.onDay(habitId, date.toEpochDay()) ?: return@withTransaction false
            if (row.status != "DONE") return@withTransaction false
            completionDao.update(row.copy(actualMinutes = minutes))
            true
        }
    }

    suspend fun setEventActualMinutes(eventId: Long, minutes: Int?): Boolean = lock.withLock {
        require(minutes == null || minutes in 1..1440) { "Actual duration must be 1–1440 minutes or unknown." }
        database.withTransaction {
            val row = database.habitEventDao().observeAll().first().firstOrNull { it.id == eventId } ?: return@withTransaction false
            database.habitEventDao().update(row.copy(actualMinutes = minutes))
            true
        }
    }

    suspend fun setCompleted(habitId: Long, date: LocalDate, completed: Boolean, processAfter: Boolean = true, nowOverride: Long? = null): Long = lock.withLock {
        database.withTransaction {
            val now = nowOverride ?: System.currentTimeMillis()
            ensureSettingsLocked()
            val habit = habitDao.byId(habitId) ?: return@withTransaction 0L
            if (habit.isQuantified()) {
                val existing = completionDao.onDay(habitId, date.toEpochDay())
                val target = if (completed) habit.targetValue else 0.0
                val delta = setValueLocked(habit, date, target, existing, now)
                if (processAfter) { processGoodMissedLocked(today(), now); processAutoChargesLocked(now) }
                return@withTransaction delta
            }
            var actionDelta = 0L
            val scheduled = com.system.habits.ui.isScheduledOn(habit, date)
            if (completed) {
                retractDisciplineFailureLocked(habitId, date.toEpochDay(), today(), now)
                val existing = completionDao.onDay(habitId, date.toEpochDay())
                if (existing == null) {
                    completionDao.insert(CompletionEntity(habitId = habitId, epochDay = date.toEpochDay(), completedAt = now))
                } else if (existing.isSkipped()) {
                    // A skipped row occupies the unique habit+day slot: convert it
                    // to DONE instead of letting the insert silently no-op while
                    // scoring still paid out (balance/grid divergence).
                    completionDao.update(existing.copy(status = "DONE", value = 0.0, completedAt = now))
                }
                // DONE row present now (inserted, converted, or already done).
                // Reward exactly once per completion cycle: only when no reward
                // of the current cycle is active in the ledger.
                val eligible = scheduled || habit.schedule() == ScheduleType.WEEKLY
                if (habit.isGood()) {
                    if (eligible && habit.rewardPoints != 0L) {
                        val baseRef = BalanceLogic.goodRewardRef(habitId, date.toEpochDay())
                        val reversalRef = BalanceLogic.goodRewardReversalRef(habitId, date.toEpochDay())
                        val txs = balanceDao.listForHabit(habitId)
                        if (BalanceLogic.activeRewardTransaction(txs, habitId, baseRef, reversalRef) == null) {
                            val tx = BalanceTransactionEntity(
                                referenceKey = BalanceLogic.nextRewardReference(txs, habitId, baseRef, reversalRef),
                                type = TransactionType.GOOD_COMPLETION_REWARD.name,
                                habitId = habitId,
                                habitName = habit.name,
                                points = habit.rewardPoints.coerceAtLeast(0),
                                epochDay = date.toEpochDay(),
                                occurredAt = now,
                                description = "${habit.name} completed"
                            )
                            if (applyTransactionLocked(tx, now)) actionDelta += tx.points
                        }
                    }
                    actionDelta += applyLateMissedReversalLocked(habit, date, now)
                } else {
                    // Bad habit: a completion means the habit was avoided for that eligible period.
                    if (eligible && habit.avoidanceReward != 0L) {
                        val periodDay = BalanceLogic.avoidancePeriodEpochDay(habit, date)
                        val baseRef = BalanceLogic.badAvoidRef(habitId, periodDay)
                        val reversalRef = BalanceLogic.badAvoidReversalRef(habitId, periodDay)
                        val txs = balanceDao.listForHabit(habitId)
                        if (BalanceLogic.activeRewardTransaction(txs, habitId, baseRef, reversalRef) == null) {
                            val tx = BalanceTransactionEntity(
                                referenceKey = BalanceLogic.nextRewardReference(txs, habitId, baseRef, reversalRef),
                                type = TransactionType.BAD_AVOIDANCE_REWARD.name,
                                habitId = habitId,
                                habitName = habit.name,
                                points = habit.avoidanceReward.coerceAtLeast(0),
                                epochDay = date.toEpochDay(),
                                occurredAt = now,
                                description = "${habit.name} avoided"
                            )
                            if (applyTransactionLocked(tx, now)) actionDelta += tx.points
                        }
                    }
                }
            } else {
                actionDelta += undoCompletionLocked(habit, date, now)
            }
            if (processAfter) { processGoodMissedLocked(today(), now); processAutoChargesLocked(now) }
            actionDelta
        }
    }

    /**
     * If a missed penalty was already charged for this habit/date (or week),
     * appends its reversal exactly once, keyed to the missed transaction.
     * Returns the points credited by the reversal, or 0.
     */
    private suspend fun applyLateMissedReversalLocked(habit: HabitEntity, date: LocalDate, now: Long): Long {
        val weekly = habit.schedule() == ScheduleType.WEEKLY
        val missedRef = if (weekly) {
            BalanceLogic.goodMissedWeekRef(habit.id, com.system.habits.ui.weekRange(date).first.toEpochDay())
        } else {
            BalanceLogic.goodMissedRef(habit.id, date.toEpochDay())
        }
        val missedTx = balanceDao.byReferenceKey(missedRef) ?: return 0L
        if (missedTx.points >= 0) return 0L
        val txs = balanceDao.listForHabit(habit.id)
        if (BalanceLogic.lateReversalAlreadyApplied(txs, habit.id, missedRef, missedTx.epochDay, weekly)) return 0L
        val reversal = BalanceTransactionEntity(
            referenceKey = BalanceLogic.lateReversalRefForMissed(missedRef),
            type = TransactionType.MANUAL_CORRECTION.name,
            habitId = habit.id,
            habitName = habit.name,
            points = -missedTx.points,
            epochDay = date.toEpochDay(),
            occurredAt = now,
            description = "${habit.name} completed late \u2014 missed penalty reversed"
        )
        return if (applyTransactionLocked(reversal, now)) reversal.points else 0L
    }

    /**
     * Undo for Yes/No and Quit completions: reverses the active reward by the
     * exact amount in the ledger (snapshot-correct even if the habit's reward
     * setting changed since), then removes the DONE row. A SKIPPED row is left
     * untouched. Returns the net points applied (negative for a reversal).
     */
    private suspend fun undoCompletionLocked(habit: HabitEntity, date: LocalDate, now: Long): Long {
        val existing = completionDao.onDay(habit.id, date.toEpochDay()) ?: return 0L
        if (existing.isSkipped()) return 0L
        var delta = 0L
        val txs = balanceDao.listForHabit(habit.id)
        if (habit.isGood()) {
            val baseRef = BalanceLogic.goodRewardRef(habit.id, date.toEpochDay())
            val reversalRef = BalanceLogic.goodRewardReversalRef(habit.id, date.toEpochDay())
            val active = BalanceLogic.activeRewardTransaction(txs, habit.id, baseRef, reversalRef)
            if (active != null) {
                val tx = BalanceTransactionEntity(
                    referenceKey = BalanceLogic.reversalReferenceFor(active.referenceKey, baseRef, reversalRef),
                    type = TransactionType.MANUAL_CORRECTION.name,
                    habitId = habit.id,
                    habitName = habit.name,
                    points = -active.points,
                    epochDay = date.toEpochDay(),
                    occurredAt = now,
                    description = "${habit.name} completion undone"
                )
                if (applyTransactionLocked(tx, now)) delta += tx.points
            }
        } else {
            val periodDay = BalanceLogic.avoidancePeriodEpochDay(habit, date)
            val baseRef = BalanceLogic.badAvoidRef(habit.id, periodDay)
            val reversalRef = BalanceLogic.badAvoidReversalRef(habit.id, periodDay)
            val active = BalanceLogic.activeRewardTransaction(txs, habit.id, baseRef, reversalRef)
            if (active != null) {
                val tx = BalanceTransactionEntity(
                    referenceKey = BalanceLogic.reversalReferenceFor(active.referenceKey, baseRef, reversalRef),
                    type = TransactionType.MANUAL_CORRECTION.name,
                    habitId = habit.id,
                    habitName = habit.name,
                    points = -active.points,
                    epochDay = date.toEpochDay(),
                    occurredAt = now,
                    description = "${habit.name} avoided undone"
                )
                if (applyTransactionLocked(tx, now)) delta += tx.points
            }
        }
        completionDao.deleteOnDay(habit.id, date.toEpochDay())
        return delta
    }

    /**
     * Writes a Count/Measure value and applies the scoring delta between the
     * old and new value. Every delta gets a fresh generation-suffixed
     * reference, so lowering a value below target (or back to zero on undo)
     * really deducts, and raising it again really credits — exactly once per
     * saved transition. Returns the net points actually applied.
     */
    private suspend fun setValueLocked(habit: HabitEntity, date: LocalDate, newValue: Double, existing: CompletionEntity?, now: Long): Long {
        val value = if (newValue.isFinite()) newValue.coerceAtLeast(0.0) else 0.0
        val oldValue = if (existing != null && !existing.isSkipped()) existing.value else 0.0
        if (value <= 0.0) {
            if (existing != null) completionDao.deleteOnDay(habit.id, date.toEpochDay())
        } else {
            val row = CompletionEntity(habitId = habit.id, epochDay = date.toEpochDay(), completedAt = now, value = value, status = "DONE")
            if (existing == null) completionDao.insert(row) else completionDao.update(existing.copy(value = value, status = "DONE", completedAt = now))
        }
        if (!habit.isGood()) return 0L
        var applied = 0L
        val delta = BalanceLogic.valuePoints(habit, value) - BalanceLogic.valuePoints(habit, oldValue)
        if (delta != 0L) {
            val txs = balanceDao.listForHabit(habit.id)
            val tx = BalanceTransactionEntity(
                referenceKey = BalanceLogic.valueDeltaReference(
                    txs, habit.id, date.toEpochDay(),
                    habit.countRuleEnum() == com.system.habits.data.CountMeasureRule.PROPORTIONAL
                ),
                type = if (delta > 0) TransactionType.GOOD_COMPLETION_REWARD.name else TransactionType.MANUAL_CORRECTION.name,
                habitId = habit.id, habitName = habit.name, points = delta,
                epochDay = date.toEpochDay(), occurredAt = now,
                description = "${habit.name} ${formatValue(value)}${if (habit.unit.isNotBlank()) " " + habit.unit else ""}"
            )
            if (applyTransactionLocked(tx, now)) applied += delta
        }
        // Late completion reversal when reaching target after a missed penalty.
        if (value >= habit.targetValue && habit.targetValue > 0) {
            retractDisciplineFailureLocked(habit.id, date.toEpochDay(), today(), now)
            applied += applyLateMissedReversalLocked(habit, date, now)
        }
        return applied
    }

    suspend fun setValue(habitId: Long, date: LocalDate, value: Double): Long = lock.withLock {
        database.withTransaction {
            val now = System.currentTimeMillis()
            ensureSettingsLocked()
            val habit = habitDao.byId(habitId) ?: return@withTransaction 0L
            val existing = completionDao.onDay(habitId, date.toEpochDay())
            val delta = setValueLocked(habit, date, value, existing, now)
            processGoodMissedLocked(today(), now)
            processAutoChargesLocked(now)
            delta
        }
    }

    /**
     * Skips or un-skips a day. Skipping a day that was DONE first reverses its
     * reward with an appended correction, so the completion grid, the ledger
     * and the balance can never disagree. Returns net points applied.
     */
    suspend fun setSkipped(habitId: Long, date: LocalDate, skipped: Boolean): Long = lock.withLock {
        database.withTransaction {
            val now = System.currentTimeMillis()
            ensureSettingsLocked()
            val habit = habitDao.byId(habitId) ?: return@withTransaction 0L
            var delta = 0L
            val existing = completionDao.onDay(habitId, date.toEpochDay())
            if (skipped) {
                retractDisciplineFailureLocked(habitId, date.toEpochDay(), today(), now)
                when {
                    existing == null -> completionDao.insert(
                        CompletionEntity(habitId = habitId, epochDay = date.toEpochDay(), completedAt = now, value = 0.0, status = "SKIPPED")
                    )
                    !existing.isSkipped() -> {
                        // Reverse any reward for the DONE row (helpers also remove it),
                        // then record the skip in its place.
                        delta += if (habit.isQuantified()) {
                            setValueLocked(habit, date, 0.0, existing, now)
                        } else {
                            undoCompletionLocked(habit, date, now)
                        }
                        completionDao.insert(
                            CompletionEntity(habitId = habitId, epochDay = date.toEpochDay(), completedAt = now, value = 0.0, status = "SKIPPED")
                        )
                    }
                    else -> Unit // already skipped
                }
            } else if (existing != null && existing.isSkipped()) {
                completionDao.deleteOnDay(habitId, date.toEpochDay())
            }
            processGoodMissedLocked(today(), now)
            processAutoChargesLocked(now)
            delta
        }
    }

    suspend fun setArchived(id: Long, archived: Boolean) { lock.withLock { habitDao.setArchived(id, archived) } }
    suspend fun setPaused(id: Long, paused: Boolean) {
        lock.withLock {
            database.withTransaction {
                val old = habitDao.byId(id) ?: return@withTransaction
                if (old.paused == paused) return@withTransaction
                if (paused) habitDao.setPaused(id, true)
                else habitDao.update(old.copy(paused = false, scoringStartEpochDay = maxOf(old.scoringStartEpochDay, today().toEpochDay())))
            }
        }
    }

    suspend fun addCategory(name: String, color: Int = 0xFF2196F3.toInt()): Long = lock.withLock {
        categoryDao.upsert(CategoryEntity(name = name.trim(), color = color, sortOrder = 0))
    }
    suspend fun renameCategory(id: Long, name: String) = lock.withLock {
        val all = categoryDao.observeAll().first()
        all.find { it.id == id }?.let { categoryDao.upsert(it.copy(name = name.trim())) }
    }
    suspend fun deleteCategory(id: Long) = lock.withLock {
        categoryDao.clearHabits(id)
        categoryDao.deleteById(id)
    }
    suspend fun saveNote(epochDay: Long, note: String) = lock.withLock {
        if (note.isBlank()) noteDao.deleteOnDay(epochDay)
        else noteDao.upsert(DayNoteEntity(epochDay = epochDay, note = note.trim(), updatedAt = System.currentTimeMillis()))
    }

    /**
     * Records one bad-habit occurrence and applies its penalty per the habit's
     * frequency rule. Per-day and custom references carry a generation suffix
     * counted from the ledger, so undo-then-record-again penalises again
     * exactly once instead of colliding with the undone entry. Returns the
     * points applied (negative) or 0.
     */
    suspend fun recordOccurrence(habitId: Long, date: LocalDate = today(), nowMillis: Long = System.currentTimeMillis()): Long = lock.withLock {
        database.withTransaction {
            val habit = habitDao.byId(habitId) ?: return@withTransaction 0L
            if (!habit.isBad()) return@withTransaction 0L
            ensureSettingsLocked()
            var delta = 0L
            val prior = eventDao.occurrenceCountOnDay(habitId, date.toEpochDay())
            val eventId = eventDao.insert(
                HabitEventEntity(
                    habitId = habitId,
                    epochDay = date.toEpochDay(),
                    occurredAt = nowMillis,
                    occurrenceCount = 1,
                    description = "${habit.name} occurred",
                    penaltyPoints = 0
                )
            )
            if (eventId != -1L) {
                val penalize = BalanceLogic.shouldPenalizeOccurrence(habit.penaltyFreq(), prior, habit.customPenaltyEvery)
                if (penalize && habit.occurrencePenalty != 0L) {
                    val txs = balanceDao.listForHabit(habitId)
                    val ref = when (habit.penaltyFreq()) {
                        PenaltyFrequency.PER_OCCURRENCE -> BalanceLogic.badOccurrenceRef(eventId)
                        PenaltyFrequency.PER_DAY -> {
                            val base = BalanceLogic.badOccurrenceDayRef(habitId, date.toEpochDay())
                            val generation = txs.count { it.referenceKey == base || it.referenceKey.startsWith("$base:") }
                            "$base:g$generation"
                        }
                        PenaltyFrequency.CUSTOM -> {
                            val prefix = "bad-occ-custom:$habitId:${date.toEpochDay()}:"
                            val generation = txs.count { it.referenceKey.startsWith(prefix) }
                            "${prefix}${prior + 1}:g$generation"
                        }
                    }
                    val points = -habit.occurrencePenalty.coerceAtLeast(0)
                    val applied = applyTransactionLocked(
                        BalanceTransactionEntity(
                            referenceKey = ref,
                            type = TransactionType.BAD_OCCURRENCE_PENALTY.name,
                            habitId = habitId,
                            habitName = habit.name,
                            points = points,
                            epochDay = date.toEpochDay(),
                            occurredAt = nowMillis,
                            description = "${habit.name} occurred"
                        ), nowMillis
                    )
                    if (applied) {
                        delta = points
                        eventDao.update(
                            HabitEventEntity(
                                id = eventId,
                                habitId = habitId,
                                epochDay = date.toEpochDay(),
                                occurredAt = nowMillis,
                                occurrenceCount = 1,
                                description = "${habit.name} occurred",
                                penaltyPoints = points
                            )
                        )
                    }
                }
            }
            processAutoChargesLocked(nowMillis)
            delta
        }
    }

    /**
     * Undoes the latest occurrence for a day, reversing its penalty with an
     * appended correction when one was charged. Returns points applied.
     */
    suspend fun removeLastOccurrence(habitId: Long, date: LocalDate = today()): Long = lock.withLock {
        database.withTransaction {
            val now = System.currentTimeMillis()
            val habit = habitDao.byId(habitId)
            val latest = eventDao.latestOnDay(habitId, date.toEpochDay()) ?: return@withTransaction 0L
            var delta = 0L
            if (latest.penaltyPoints != 0L) {
                val tx = BalanceTransactionEntity(
                    referenceKey = BalanceLogic.occurrenceUndoRef(latest.id),
                    type = TransactionType.MANUAL_CORRECTION.name,
                    habitId = habitId,
                    habitName = habit?.name ?: "",
                    points = -latest.penaltyPoints,
                    epochDay = date.toEpochDay(),
                    occurredAt = now,
                    description = "Occurrence undone for ${habit?.name ?: "habit"}"
                )
                if (applyTransactionLocked(tx, now)) delta = tx.points
            }
            eventDao.deleteById(latest.id)
            processAutoChargesLocked(now)
            delta
        }
    }

    suspend fun manualCorrection(points: Long, description: String, date: LocalDate = today()) {
        lock.withLock {
            database.withTransaction {
                val now = System.currentTimeMillis()
                ensureSettingsLocked()
                if (points != 0L) {
                    applyTransactionLocked(
                        BalanceTransactionEntity(
                            referenceKey = "manual:${now}:${UUID.randomUUID()}",
                            type = TransactionType.MANUAL_CORRECTION.name,
                            habitId = null,
                            habitName = "",
                            points = points,
                            epochDay = date.toEpochDay(),
                            occurredAt = now,
                            description = description.ifBlank { "Manual correction" }
                        ), now
                    )
                    processAutoChargesLocked(now)
                }
            }
        }
    }


    suspend fun financeAccountsOnce(): List<FinanceAccountEntity> = financeDao.listAccounts()
    suspend fun financeTransactionsOnce(): List<FinanceTransactionEntity> = financeDao.listTransactions()

    suspend fun completeFinanceSetup(openingPaiseById: Map<String, Long>) {
        lock.withLock {
            require(FinanceLogic.ACCOUNT_IDS.all { openingPaiseById.containsKey(it) }) { "Enter an opening balance for every account." }
            require(FinanceLogic.ACCOUNT_IDS.all { (openingPaiseById[it] ?: -1L) >= 0L }) { "Opening balance cannot be negative." }
            database.withTransaction {
                require(financeDao.listAccounts().isEmpty()) { "Finance accounts are already set up." }
                FinanceLogic.defaultAccounts(openingPaiseById).forEach { financeDao.insertAccount(it) }
            }
            prefs.markFinanceSetupDone()
        }
    }

    suspend fun renameFinanceAccount(id: String, name: String) {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Account name cannot be empty." }
        require(clean.length <= 40) { "Account name is too long." }
        lock.withLock {
            database.withTransaction {
                val account = financeDao.accountById(id) ?: throw IllegalArgumentException("Account not found")
                financeDao.updateAccount(account.copy(name = clean))
            }
        }
    }

    suspend fun updateFinanceOpeningBalance(id: String, openingPaise: Long) {
        require(openingPaise >= 0L) { "Opening balance cannot be negative." }
        lock.withLock {
            database.withTransaction {
                val account = financeDao.accountById(id) ?: throw IllegalArgumentException("Account not found")
                financeDao.updateAccount(account.copy(openingPaise = openingPaise))
            }
        }
    }

    private fun validateFinanceTx(tx: FinanceTransactionEntity, accounts: List<FinanceAccountEntity>, txsWithoutEdited: List<FinanceTransactionEntity>) {
        require(tx.amountPaise > 0L) { "Amount must be greater than zero." }
        require(accounts.any { it.id == tx.accountId }) { "Choose a valid account." }
        val type = runCatching { FinanceTransactionType.valueOf(tx.type) }.getOrNull() ?: throw IllegalArgumentException("Invalid transaction type")
        if (type == FinanceTransactionType.TRANSFER) {
            require(!tx.counterpartyAccountId.isNullOrBlank()) { "Choose a destination account." }
            require(accounts.any { it.id == tx.counterpartyAccountId }) { "Choose a valid destination account." }
            require(FinanceLogic.validTransfer(tx.accountId, tx.counterpartyAccountId!!, tx.amountPaise, accounts, txsWithoutEdited)) {
                if (tx.accountId == tx.counterpartyAccountId) "Transfer to the same account is not allowed." else "Insufficient funds in the source account."
            }
        }
    }

    suspend fun addFinanceIncome(amountPaise: Long, accountId: String, category: String, epochDay: Long, description: String): String = lock.withLock {
        database.withTransaction {
            val accounts = financeDao.listAccounts()
            val txType = FinanceTransactionType.INCOME
            val tx = FinanceTransactionEntity(
                id = UUID.randomUUID().toString(), type = txType.name, amountPaise = amountPaise,
                accountId = accountId, counterpartyAccountId = null,
                category = FinanceLogic.sanitizedCategory(txType, category), epochDay = epochDay,
                description = description.trim(), createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis()
            )
            validateFinanceTx(tx, accounts, financeDao.listTransactions())
            financeDao.insertTransaction(tx)
            tx.id
        }
    }

    suspend fun addFinanceExpense(amountPaise: Long, accountId: String, category: String, epochDay: Long, description: String): String = lock.withLock {
        database.withTransaction {
            val accounts = financeDao.listAccounts()
            val txType = FinanceTransactionType.EXPENSE
            val tx = FinanceTransactionEntity(
                id = UUID.randomUUID().toString(), type = txType.name, amountPaise = amountPaise,
                accountId = accountId, counterpartyAccountId = null,
                category = FinanceLogic.sanitizedCategory(txType, category), epochDay = epochDay,
                description = description.trim(), createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis()
            )
            validateFinanceTx(tx, accounts, financeDao.listTransactions())
            financeDao.insertTransaction(tx)
            tx.id
        }
    }

    suspend fun addFinanceTransfer(fromAccountId: String, toAccountId: String, amountPaise: Long, epochDay: Long, description: String): String = lock.withLock {
        database.withTransaction {
            val accounts = financeDao.listAccounts()
            val tx = FinanceTransactionEntity(
                id = UUID.randomUUID().toString(), type = FinanceTransactionType.TRANSFER.name, amountPaise = amountPaise,
                accountId = fromAccountId, counterpartyAccountId = toAccountId,
                category = FinanceLogic.TRANSFER_CATEGORY, epochDay = epochDay,
                description = description.trim(), createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis()
            )
            validateFinanceTx(tx, accounts, financeDao.listTransactions())
            financeDao.insertTransaction(tx)
            tx.id
        }
    }

    suspend fun saveFinanceTransaction(tx: FinanceTransactionEntity) {
        lock.withLock {
            database.withTransaction {
                val accounts = financeDao.listAccounts()
                val existing = financeDao.transactionById(tx.id) ?: throw IllegalArgumentException("Transaction not found")
                val type = runCatching { FinanceTransactionType.valueOf(tx.type) }.getOrNull() ?: throw IllegalArgumentException("Invalid transaction type")
                val clean = tx.copy(
                    category = FinanceLogic.sanitizedCategory(type, tx.category),
                    counterpartyAccountId = if (type == FinanceTransactionType.TRANSFER) tx.counterpartyAccountId else null,
                    description = tx.description.trim(),
                    createdAt = existing.createdAt,
                    updatedAt = System.currentTimeMillis()
                )
                val withoutEdited = financeDao.listTransactions().filter { it.id != tx.id }
                validateFinanceTx(clean, accounts, withoutEdited)
                financeDao.updateTransaction(clean)
            }
        }
    }

    suspend fun deleteFinanceTransaction(id: String) {
        lock.withLock {
            database.withTransaction { financeDao.deleteTransaction(id) }
        }
    }

    /** Reset App (Settings > Data & Reset): erase every user record under the same
     * lock as all scoring writes, then restore the fresh zero-balance settings row.
     * Preferences end seeded=true with an empty database so seed data never reappears
     * on the next launch. Reminder alarms are cancelled by the caller per habit id. */
    suspend fun resetAllUserData() {
        lock.withLock {
            database.withTransaction {
                eventDao.deleteAll()
                completionDao.deleteAll()
                habitDao.deleteAll()
                balanceDao.deleteAllTransactions()
                balanceDao.deleteAllSettings()
                categoryDao.deleteAll()
                noteDao.deleteAll()
                financeDao.deleteAllTransactions(); financeDao.deleteAllAccounts()
                disciplineDao.deleteTasks(); disciplineDao.deleteLevels(); disciplineDao.deleteFailures(); disciplineDao.deleteCycles(); disciplineDao.deleteConfig()
                balanceDao.upsertSettings(
                    BalanceSettingsEntity(
                        id = 1,
                        balance = 0,
                        processingStartEpochDay = today().toEpochDay()
                    )
                )
            }
            prefs.resetAll()
        }
    }

    suspend fun snapshot(): FullSnapshot = lock.withLock {
        ensureSettingsLocked()
        FullSnapshot(
            habits = habitDao.observeAll().first(),
            completions = completionDao.observeAll().first(),
            events = eventDao.observeAll().first(),
            transactions = balanceDao.observeTransactions().first(),
            balanceSettings = balanceDao.getSettings(),
            prefs = prefs.current(),
            categories = categoryDao.observeAll().first(),
            notes = noteDao.observeAll().first(),
            disciplineCycles = disciplineDao.listCycles(),
            disciplineFailures = disciplineDao.listFailures(),
            disciplineLevels = disciplineDao.listLevels(),
            recoveryTasks = disciplineDao.observeTasks().first(),
            disciplineConfig = disciplineDao.getConfig(),
            financeAccounts = financeDao.listAccounts(),
            financeTransactions = financeDao.listTransactions()
        )
    }

    suspend fun snapshotJson(): String {
        val snap = snapshot()
        return Backup.exportJson(snap)
    }

    suspend fun replaceAll(snapshot: FullSnapshot) {
        lock.withLock {
            database.withTransaction {
            val now = System.currentTimeMillis()
            habitDao.deleteAll()
            noteDao.deleteAll()
            disciplineDao.deleteTasks(); disciplineDao.deleteLevels(); disciplineDao.deleteFailures(); disciplineDao.deleteCycles(); disciplineDao.deleteConfig()
            categoryDao.deleteAll()
            financeDao.deleteAllTransactions(); financeDao.deleteAllAccounts()
            balanceDao.deleteAllTransactions()
            balanceDao.deleteAllSettings()
            snapshot.financeAccounts.filter { it.id in FinanceLogic.ACCOUNT_IDS }.distinctBy { it.id }.sortedBy { it.sortOrder }.forEach { account ->
                financeDao.upsertAccount(account.copy(openingPaise = account.openingPaise.coerceAtLeast(0L), name = account.name.ifBlank { account.id }))
            }
            val validFinanceAccountIds = snapshot.financeAccounts.map { it.id }.toSet()
            snapshot.financeTransactions.filter { tx ->
                tx.amountPaise > 0 && tx.accountId in validFinanceAccountIds && runCatching { FinanceTransactionType.valueOf(tx.type) }.getOrNull() != null &&
                    (tx.type != FinanceTransactionType.TRANSFER.name || (!tx.counterpartyAccountId.isNullOrBlank() && tx.counterpartyAccountId in validFinanceAccountIds && tx.counterpartyAccountId != tx.accountId))
            }.distinctBy { it.id }.forEach { tx -> financeDao.insertTransaction(tx.copy(category = FinanceLogic.sanitizedCategory(runCatching { FinanceTransactionType.valueOf(tx.type) }.getOrDefault(FinanceTransactionType.EXPENSE), tx.category))) }
            val idMap = mutableMapOf<Long, Long>()
            val catMap = mutableMapOf<Long, Long>()
            snapshot.categories.forEachIndexed { cIndex, category ->
                val oldCatId = category.id
                val newCatId = categoryDao.upsert(category.copy(id = 0, sortOrder = cIndex))
                if (oldCatId != 0L) catMap[oldCatId] = newCatId
            }
            snapshot.habits.forEachIndexed { index, habit ->
                val oldId = habit.id
                val newId = habitDao.upsert(
                    habit.copy(
                        id = 0,
                        sortOrder = index,
                        scoringStartEpochDay = if (habit.scoringStartEpochDay > 0) habit.scoringStartEpochDay else today().toEpochDay(),
                        categoryId = catMap[habit.categoryId] ?: 0L
                    )
                )
                if (oldId != 0L) idMap[oldId] = newId
                idMap[index.toLong() + 1] = newId
            }
            snapshot.completions.forEach { completion ->
                val newHabitId = idMap[completion.habitId] ?: return@forEach
                completionDao.insert(
                    CompletionEntity(habitId = newHabitId, epochDay = completion.epochDay, completedAt = completion.completedAt, value = completion.value, status = completion.status, actualMinutes = completion.actualMinutes)
                )
            }
            snapshot.events.forEach { event ->
                val newHabitId = idMap[event.habitId] ?: return@forEach
                eventDao.insert(
                    HabitEventEntity(
                        habitId = newHabitId,
                        epochDay = event.epochDay,
                        occurredAt = event.occurredAt,
                        occurrenceCount = event.occurrenceCount,
                        description = event.description,
                        penaltyPoints = event.penaltyPoints, actualMinutes = event.actualMinutes
                    )
                )
            }
            snapshot.notes.forEach { note -> noteDao.upsert(note) }
            snapshot.disciplineCycles.forEach { disciplineDao.insertCycle(it) }
            snapshot.disciplineFailures.forEach { f -> idMap[f.habitId]?.let { disciplineDao.insertFailure(f.copy(habitId = it)) } }
            snapshot.disciplineLevels.forEach { disciplineDao.insertLevel(it) }
            snapshot.recoveryTasks.forEach { disciplineDao.insertTask(it) }
            snapshot.disciplineConfig?.let { cfg -> if (DisciplineProtocol.validConfig(cfg.thresholdsCsv.split(',').mapNotNull(String::toIntOrNull), cfg.deductionsCsv.split(',').mapNotNull(String::toLongOrNull))) disciplineDao.saveConfig(cfg.copy(id = 1)) }
            snapshot.transactions.forEach { tx ->
                balanceDao.insertTransaction(
                    tx.copy(
                        id = 0,
                        habitId = tx.habitId?.let { idMap[it] }
                    )
                )
            }
            // Balance is always the ledger sum; a legacy cached value can never
            // resurrect a drifted balance over the restored transactions.
            val restoredBalance = if (snapshot.transactions.isNotEmpty()) {
                BalanceLogic.balanceFromTransactions(snapshot.transactions)
            } else {
                snapshot.balanceSettings?.balance ?: 0L
            }
            val baseSettings = snapshot.balanceSettings ?: BalanceSettingsEntity(
                processingStartEpochDay = today().toEpochDay()
            )
            val next = BalanceLogic.adjustNextCharge(
                restoredBalance,
                baseSettings.nextChargeTimestamp,
                now,
                baseSettings.intervalMillis
            )
            balanceDao.upsertSettings(
                baseSettings.copy(id = 1, balance = restoredBalance, nextChargeTimestamp = next)
            )
            // Catch up any due negative-balance intervals from the restored timestamps, exactly once each.
            processAutoChargesLocked(now)
            }
        }
    }

    suspend fun replaceAll(habits: List<HabitEntity>, completions: List<CompletionEntity>) {
        replaceAll(FullSnapshot(habits, completions))
    }
}
