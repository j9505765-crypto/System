package com.system.habits.data

import com.system.habits.ui.BalanceLogic
import com.system.habits.ui.HABIT_COLORS
import com.system.habits.ui.formatValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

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
    private val lock = Mutex()

    val habitsFlow: Flow<List<HabitEntity>> = habitDao.observeAll()
    val completionsFlow: Flow<List<CompletionEntity>> = completionDao.observeAll()
    val eventsFlow: Flow<List<HabitEventEntity>> = eventDao.observeAll()
    val transactionsFlow: Flow<List<BalanceTransactionEntity>> = balanceDao.observeTransactions()
    val balanceSettingsFlow: Flow<BalanceSettingsEntity?> = balanceDao.observeSettings()
    val prefsFlow: Flow<AppPrefs> = prefs.prefs
    val categoriesFlow: Flow<List<CategoryEntity>> = categoryDao.observeAll()
    val notesFlow: Flow<List<DayNoteEntity>> = noteDao.observeAll()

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
        lock.withLock { ensureSettingsLocked() }
    }

    suspend fun seedIfNeeded() {
        lock.withLock {
            ensureSettingsLocked()
            if (prefs.current().seeded) return@withLock
            if (habitDao.count() > 0) {
                prefs.markSeeded()
                return@withLock
            }
            val todayDate = today()
            val zone = ZoneId.systemDefault()
            fun daysAgo(days: Long): Long = todayDate.minusDays(days).atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
            val seeds = listOf(
                SeedDef("Meditate", "10 minutes of mindfulness", "◎", HABIT_COLORS[0], ScheduleType.DAILY.name, 0, 1, 1, true, 450, 90, 75, 11, 50, 20),
                SeedDef("Wake up early", "Up by 6:00 AM", "☀", HABIT_COLORS[1], ScheduleType.DAILY.name, 0, 1, 1, true, 360, 60, 80, 23, 30, 10),
                SeedDef("Run", "Easy morning run", "▲", HABIT_COLORS[3], ScheduleType.WEEKLY.name, 0, 3, 1, false, 450, 45, 55, 37, 50, 20),
                SeedDef("Read books", "20 pages before bed", "✎", HABIT_COLORS[6], ScheduleType.DAILY.name, 0, 1, 1, false, 450, 30, 85, 53, 40, 10),
                SeedDef("Practice guitar", "Scales and one song", "♥", HABIT_COLORS[8], ScheduleType.WEEKDAYS.name, 1 or 4 or 16, 3, 1, false, 450, 50, 70, 71, 50, 15)
            )
            seeds.forEachIndexed { index, seed ->
                val habit = HabitEntity(
                    name = seed.name,
                    description = seed.description,
                    icon = seed.icon,
                    color = seed.color,
                    scheduleType = seed.scheduleType,
                    weekdaysMask = seed.weekdaysMask,
                    weeklyTarget = seed.weeklyTarget,
                    customIntervalDays = seed.customIntervalDays,
                    reminderEnabled = seed.reminderEnabled,
                    reminderMinutes = seed.reminderMinutes,
                    sortOrder = index,
                    createdAt = daysAgo(seed.ageDays),
                    habitType = HabitType.GOOD.name,
                    rewardPoints = seed.reward,
                    missedPenalty = seed.missed,
                    // Scoring starts today: seeded past misses are never charged retroactively.
                    scoringStartEpochDay = todayDate.toEpochDay()
                )
                val id = habitDao.upsert(habit)
                val created = todayDate.minusDays(seed.ageDays)
                var day = created
                while (!day.isAfter(todayDate)) {
                    if (isScheduledForSeed(seed, day)) {
                        val pseudo = (((day.toEpochDay() * 31) + seed.salt * 101) % 100 + 100) % 100
                        if (pseudo < seed.threshold) {
                            completionDao.insert(
                                CompletionEntity(
                                    habitId = id,
                                    epochDay = day.toEpochDay(),
                                    completedAt = day.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
                                )
                            )
                        }
                    }
                    day = day.plusDays(1)
                }
            }
            prefs.markSeeded()
        }
    }

    private data class SeedDef(
        val name: String, val description: String, val icon: String, val color: Int,
        val scheduleType: String, val weekdaysMask: Int, val weeklyTarget: Int,
        val customIntervalDays: Int, val reminderEnabled: Boolean, val reminderMinutes: Int,
        val ageDays: Long, val threshold: Long, val salt: Long,
        val reward: Long, val missed: Long
    )

    private fun isScheduledForSeed(seed: SeedDef, day: LocalDate): Boolean = when (seed.scheduleType) {
        ScheduleType.DAILY.name -> true
        ScheduleType.WEEKLY.name -> true
        ScheduleType.WEEKDAYS.name -> (seed.weekdaysMask and bitFor(day)) != 0
        else -> true
    }

    private fun bitFor(day: LocalDate): Int = when (day.dayOfWeek) {
        java.time.DayOfWeek.MONDAY -> 1
        java.time.DayOfWeek.TUESDAY -> 2
        java.time.DayOfWeek.WEDNESDAY -> 4
        java.time.DayOfWeek.THURSDAY -> 8
        java.time.DayOfWeek.FRIDAY -> 16
        java.time.DayOfWeek.SATURDAY -> 32
        java.time.DayOfWeek.SUNDAY -> 64
    }

    suspend fun addHabit(habit: HabitEntity): Long = lock.withLock {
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

    suspend fun updateHabit(habit: HabitEntity) {
        lock.withLock {
            val existing = habitDao.byId(habit.id)
            val merged = habit.copy(
                scoringStartEpochDay = when {
                    existing != null && habit.scoringStartEpochDay == 0L -> existing.scoringStartEpochDay
                    habit.scoringStartEpochDay > 0 -> habit.scoringStartEpochDay
                    else -> today().toEpochDay()
                }
            )
            habitDao.upsert(merged)
        }
    }

    suspend fun deleteHabit(id: Long) {
        lock.withLock {
            ensureSettingsLocked()
            // Completions/events cascade; balance transactions intentionally survive (no FK, name snapshot kept).
            habitDao.deleteById(id)
        }
    }

    suspend fun moveHabit(id: Long, direction: Int) {
        lock.withLock {
            val list = habitDao.observeAll().first()
            val index = list.indexOfFirst { it.id == id }
            val target = index + direction
            if (index < 0 || target !in list.indices) return@withLock
            val a = list[index]
            val b = list[target]
            habitDao.upsert(a.copy(sortOrder = b.sortOrder))
            habitDao.upsert(b.copy(sortOrder = a.sortOrder))
        }
    }

    private suspend fun applyTransactionLocked(tx: BalanceTransactionEntity, nowMillis: Long): Boolean {
        val settings = ensureSettingsLocked()
        val insertedId = balanceDao.insertTransaction(tx)
        if (insertedId == -1L) return false
        val newBalance = BalanceLogic.saturatingAdd(settings.balance, tx.points)
        val next = BalanceLogic.adjustNextCharge(newBalance, settings.nextChargeTimestamp, nowMillis, settings.intervalMillis)
        balanceDao.upsertSettings(
            settings.copy(balance = newBalance, nextChargeTimestamp = next)
        )
        return true
    }

    private suspend fun processAutoChargesLocked(nowMillis: Long) {
        val settings = ensureSettingsLocked()
        val plan = BalanceLogic.planAutoCharges(
            balance = settings.balance,
            lastProcessedTimestamp = settings.lastProcessedTimestamp,
            nextChargeTimestamp = settings.nextChargeTimestamp,
            chargeAmount = settings.chargeAmount,
            intervalMillis = settings.intervalMillis,
            nowMillis = nowMillis
        )
        if (plan.scheduledTimestamps.isEmpty()) {
            if (plan.nextChargeTimestamp != settings.nextChargeTimestamp || plan.lastProcessedTimestamp != settings.lastProcessedTimestamp) {
                balanceDao.upsertSettings(
                    settings.copy(
                        lastProcessedTimestamp = plan.lastProcessedTimestamp,
                        nextChargeTimestamp = plan.nextChargeTimestamp
                    )
                )
            }
            return
        }
        var insertedCount = 0
        for (ts in plan.scheduledTimestamps) {
            val date = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()
            val inserted = balanceDao.insertTransaction(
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
            if (inserted != -1L) insertedCount++
        }
        val finalBalance = if (insertedCount == plan.scheduledTimestamps.size) plan.newBalance
        else BalanceLogic.saturatingAdd(settings.balance, -settings.chargeAmount * insertedCount)
        val finalNext = if (finalBalance >= 0) 0L else plan.nextChargeTimestamp
        balanceDao.upsertSettings(
            settings.copy(
                balance = finalBalance,
                lastProcessedTimestamp = plan.lastProcessedTimestamp,
                nextChargeTimestamp = finalNext
            )
        )
    }

    suspend fun processAutoCharges(nowMillis: Long = System.currentTimeMillis()) {
        lock.withLock { processAutoChargesLocked(nowMillis) }
    }

    suspend fun processGoodMissed(todayDate: LocalDate = today()) {
        lock.withLock { processGoodMissedLocked(todayDate, System.currentTimeMillis()) }
    }

    private suspend fun processGoodMissedLocked(todayDate: LocalDate, nowMillis: Long) {
        val grace = prefs.current().graceDays
        val habits = habitDao.observeAll().first().filter { it.isGood() && !it.archived && !it.paused }
        for (habit in habits) {
            val rows = completionDao.listForHabit(habit.id)
            val skippedDays = rows.filter { it.isSkipped() }.map { it.epochDay }.toSet()
            val completedDates = rows.filter { c ->
                !c.isSkipped() && (!habit.isQuantified() || c.value >= habit.targetValue)
            }.map { LocalDate.ofEpochDay(it.epochDay) }.toSet()
            if (habit.schedule() == ScheduleType.WEEKLY) {
                for (weekStart in BalanceLogic.missedWeeksForWeeklyGood(habit, completedDates, todayDate)) {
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
    }

    suspend fun processPendingScoring(nowMillis: Long = System.currentTimeMillis()) {
        lock.withLock {
            processGoodMissedLocked(today(), nowMillis)
            processAutoChargesLocked(nowMillis)
        }
    }

    suspend fun setCompleted(habitId: Long, date: LocalDate, completed: Boolean) {
        lock.withLock {
            val now = System.currentTimeMillis()
            ensureSettingsLocked()
            val habit = habitDao.byId(habitId) ?: return@withLock
            if (habit.isQuantified()) {
                val existing = completionDao.onDay(habitId, date.toEpochDay())
                val target = if (completed) habit.targetValue else 0.0
                setValueLocked(habit, date, target, existing, now)
                processGoodMissedLocked(today(), now)
                processAutoChargesLocked(now)
                return@withLock
            }
            val scheduled = com.system.habits.ui.isScheduledOn(habit, date)
            if (completed) {
                completionDao.insert(CompletionEntity(habitId = habitId, epochDay = date.toEpochDay(), completedAt = now))
                if (habit.isGood()) {
                    if ((scheduled || habit.schedule() == ScheduleType.WEEKLY) && habit.rewardPoints != 0L) {
                        applyTransactionLocked(
                            BalanceTransactionEntity(
                                referenceKey = BalanceLogic.goodRewardRef(habitId, date.toEpochDay()),
                                type = TransactionType.GOOD_COMPLETION_REWARD.name,
                                habitId = habitId,
                                habitName = habit.name,
                                points = habit.rewardPoints.coerceAtLeast(0),
                                epochDay = date.toEpochDay(),
                                occurredAt = now,
                                description = "${habit.name} completed"
                            ), now
                        )
                    }
                    // Late completion after a missed penalty: reverse it with an appended correction (history is never edited).
                    val missedRef = if (habit.schedule() == ScheduleType.WEEKLY) {
                        BalanceLogic.goodMissedWeekRef(habitId, com.system.habits.ui.weekRange(date).first.toEpochDay())
                    } else {
                        BalanceLogic.goodMissedRef(habitId, date.toEpochDay())
                    }
                    val missedTx = balanceDao.byReferenceKey(missedRef)
                    if (missedTx != null && missedTx.points < 0) {
                        applyTransactionLocked(
                            BalanceTransactionEntity(
                                referenceKey = BalanceLogic.lateCompletionReversalRef(habitId, date.toEpochDay()),
                                type = TransactionType.MANUAL_CORRECTION.name,
                                habitId = habitId,
                                habitName = habit.name,
                                points = -missedTx.points,
                                epochDay = date.toEpochDay(),
                                occurredAt = now,
                                description = "${habit.name} completed late — missed penalty reversed"
                            ), now
                        )
                    }
                } else {
                    // Bad habit: a completion means the habit was avoided for that eligible period.
                    if ((scheduled || habit.schedule() == ScheduleType.WEEKLY) && habit.avoidanceReward != 0L) {
                        val periodDay = BalanceLogic.avoidancePeriodEpochDay(habit, date)
                        applyTransactionLocked(
                            BalanceTransactionEntity(
                                referenceKey = BalanceLogic.badAvoidRef(habitId, periodDay),
                                type = TransactionType.BAD_AVOIDANCE_REWARD.name,
                                habitId = habitId,
                                habitName = habit.name,
                                points = habit.avoidanceReward.coerceAtLeast(0),
                                epochDay = date.toEpochDay(),
                                occurredAt = now,
                                description = "${habit.name} avoided"
                            ), now
                        )
                    }
                }
            } else {
                // Undo never deletes/reverses transactions: that prevents toggle-farming and keeps history append-only.
                completionDao.deleteOnDay(habitId, date.toEpochDay())
            }
            processGoodMissedLocked(today(), now)
            processAutoChargesLocked(now)
        }
    }


    private suspend fun setValueLocked(habit: HabitEntity, date: LocalDate, newValue: Double, existing: CompletionEntity?, now: Long) {
        val value = newValue.coerceAtLeast(0.0)
        val oldValue = existing?.value ?: 0.0
        val row = CompletionEntity(habitId = habit.id, epochDay = date.toEpochDay(), completedAt = now, value = value, status = "DONE")
        if (existing == null) completionDao.insert(row) else completionDao.update(existing.copy(value = value, status = "DONE", completedAt = now))
        if (!habit.isGood()) return
        val delta = BalanceLogic.valuePoints(habit, value) - BalanceLogic.valuePoints(habit, oldValue)
        if (delta != 0L) {
            val ref = when (habit.countRuleEnum()) {
                com.system.habits.data.CountMeasureRule.PROPORTIONAL ->
                    BalanceLogic.proportionalRef(habit.id, date.toEpochDay(), oldValue, value, now)
                else -> BalanceLogic.countTargetRef(habit.id, date.toEpochDay())
            }
            applyTransactionLocked(
                BalanceTransactionEntity(
                    referenceKey = ref,
                    type = if (delta > 0) TransactionType.GOOD_COMPLETION_REWARD.name else TransactionType.MANUAL_CORRECTION.name,
                    habitId = habit.id, habitName = habit.name, points = delta,
                    epochDay = date.toEpochDay(), occurredAt = now,
                    description = "${habit.name} ${formatValue(value)}${if (habit.unit.isNotBlank()) " " + habit.unit else ""}"
                ), now
            )
        }
        // Late completion reversal when reaching target after a missed penalty.
        if (value >= habit.targetValue && habit.targetValue > 0) {
            val missedRef = BalanceLogic.goodMissedRef(habit.id, date.toEpochDay())
            val missedTx = balanceDao.byReferenceKey(missedRef)
            if (missedTx != null && missedTx.points < 0) {
                applyTransactionLocked(
                    BalanceTransactionEntity(
                        referenceKey = BalanceLogic.lateCompletionReversalRef(habit.id, date.toEpochDay()),
                        type = TransactionType.MANUAL_CORRECTION.name,
                        habitId = habit.id, habitName = habit.name, points = -missedTx.points,
                        epochDay = date.toEpochDay(), occurredAt = now,
                        description = "${habit.name} reached target late \u2014 missed penalty reversed"
                    ), now
                )
            }
        }
    }

    suspend fun setValue(habitId: Long, date: LocalDate, value: Double) {
        lock.withLock {
            val now = System.currentTimeMillis()
            ensureSettingsLocked()
            val habit = habitDao.byId(habitId) ?: return@withLock
            val existing = completionDao.onDay(habitId, date.toEpochDay())
            setValueLocked(habit, date, value, existing, now)
            processGoodMissedLocked(today(), now)
            processAutoChargesLocked(now)
        }
    }

    suspend fun setSkipped(habitId: Long, date: LocalDate, skipped: Boolean) {
        lock.withLock {
            val now = System.currentTimeMillis()
            ensureSettingsLocked()
            val existing = completionDao.onDay(habitId, date.toEpochDay())
            if (skipped) {
                val row = CompletionEntity(habitId = habitId, epochDay = date.toEpochDay(), completedAt = now, value = 0.0, status = "SKIPPED")
                if (existing == null) completionDao.insert(row) else completionDao.update(existing.copy(status = "SKIPPED", value = 0.0))
            } else if (existing != null && existing.isSkipped()) {
                completionDao.deleteOnDay(habitId, date.toEpochDay())
            }
            processGoodMissedLocked(today(), now)
            processAutoChargesLocked(now)
        }
    }

    suspend fun setArchived(id: Long, archived: Boolean) { lock.withLock { habitDao.setArchived(id, archived) } }
    suspend fun setPaused(id: Long, paused: Boolean) { lock.withLock { habitDao.setPaused(id, paused) } }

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

    suspend fun recordOccurrence(habitId: Long, date: LocalDate = today(), nowMillis: Long = System.currentTimeMillis()) {
        lock.withLock {
            val habit = habitDao.byId(habitId) ?: return@withLock
            if (!habit.isBad()) return@withLock
            ensureSettingsLocked()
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
            if (eventId == -1L) return@withLock
            val penalize = BalanceLogic.shouldPenalizeOccurrence(habit.penaltyFreq(), prior, habit.customPenaltyEvery)
            if (penalize && habit.occurrencePenalty != 0L) {
                val ref = when (habit.penaltyFreq()) {
                    PenaltyFrequency.PER_OCCURRENCE -> BalanceLogic.badOccurrenceRef(eventId)
                    PenaltyFrequency.PER_DAY -> BalanceLogic.badOccurrenceDayRef(habitId, date.toEpochDay())
                    PenaltyFrequency.CUSTOM -> BalanceLogic.badOccurrenceCustomRef(habitId, date.toEpochDay(), prior + 1)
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
            processAutoChargesLocked(nowMillis)
        }
    }

    suspend fun removeLastOccurrence(habitId: Long, date: LocalDate = today()) {
        lock.withLock {
            val now = System.currentTimeMillis()
            val habit = habitDao.byId(habitId)
            val latest = eventDao.latestOnDay(habitId, date.toEpochDay()) ?: return@withLock
            if (latest.penaltyPoints != 0L) {
                applyTransactionLocked(
                    BalanceTransactionEntity(
                        referenceKey = BalanceLogic.occurrenceUndoRef(latest.id),
                        type = TransactionType.MANUAL_CORRECTION.name,
                        habitId = habitId,
                        habitName = habit?.name ?: "",
                        points = -latest.penaltyPoints,
                        epochDay = date.toEpochDay(),
                        occurredAt = now,
                        description = "Occurrence undone for ${habit?.name ?: "habit"}"
                    ), now
                )
            }
            eventDao.deleteById(latest.id)
            processAutoChargesLocked(now)
        }
    }

    suspend fun manualCorrection(points: Long, description: String, date: LocalDate = today()) {
        lock.withLock {
            val now = System.currentTimeMillis()
            ensureSettingsLocked()
            if (points == 0L) return@withLock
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

    /** Reset App (Settings > Data & Reset): erase every user record under the same
     * lock as all scoring writes, then restore the fresh zero-balance settings row.
     * Preferences end seeded=true with an empty database so seed data never reappears
     * on the next launch. Reminder alarms are cancelled by the caller per habit id. */
    suspend fun resetAllUserData() {
        lock.withLock {
            eventDao.deleteAll()
            completionDao.deleteAll()
            habitDao.deleteAll()
            balanceDao.deleteAllTransactions()
            balanceDao.deleteAllSettings()
            categoryDao.deleteAll()
            noteDao.deleteAll()
            balanceDao.upsertSettings(
                BalanceSettingsEntity(
                    id = 1,
                    balance = 0,
                    processingStartEpochDay = today().toEpochDay()
                )
            )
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
            notes = noteDao.observeAll().first()
        )
    }

    suspend fun snapshotJson(): String {
        val snap = snapshot()
        return Backup.exportJson(snap)
    }

    suspend fun replaceAll(snapshot: FullSnapshot) {
        lock.withLock {
            val now = System.currentTimeMillis()
            habitDao.deleteAll()
            noteDao.deleteAll()
            categoryDao.deleteAll()
            balanceDao.deleteAllTransactions()
            balanceDao.deleteAllSettings()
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
                    CompletionEntity(habitId = newHabitId, epochDay = completion.epochDay, completedAt = completion.completedAt, value = completion.value, status = completion.status)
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
                        penaltyPoints = event.penaltyPoints
                    )
                )
            }
            snapshot.notes.forEach { note -> noteDao.upsert(note) }
            snapshot.transactions.forEach { tx ->
                balanceDao.insertTransaction(
                    tx.copy(
                        id = 0,
                        habitId = tx.habitId?.let { idMap[it] }
                    )
                )
            }
            val restoredBalance = snapshot.balanceSettings?.balance
                ?: snapshot.transactions.fold(0L) { acc, tx -> BalanceLogic.saturatingAdd(acc, tx.points) }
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

    suspend fun replaceAll(habits: List<HabitEntity>, completions: List<CompletionEntity>) {
        replaceAll(FullSnapshot(habits, completions))
    }
}
