package com.system.habits.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class FullSnapshot(
    val habits: List<HabitEntity>,
    val completions: List<CompletionEntity>,
    val events: List<HabitEventEntity> = emptyList(),
    val transactions: List<BalanceTransactionEntity> = emptyList(),
    val balanceSettings: BalanceSettingsEntity? = null,
    val prefs: AppPrefs? = null,
    val categories: List<CategoryEntity> = emptyList(),
    val notes: List<DayNoteEntity> = emptyList(),
    val disciplineCycles: List<DisciplineCycleEntity> = emptyList(),
    val disciplineFailures: List<DisciplineFailureEntity> = emptyList(),
    val disciplineLevels: List<DisciplineLevelEventEntity> = emptyList(),
    val recoveryTasks: List<RecoveryTaskEntity> = emptyList(),
    val disciplineConfig: DisciplineConfigEntity? = null,
    val financeAccounts: List<FinanceAccountEntity> = emptyList(),
    val financeTransactions: List<FinanceTransactionEntity> = emptyList()
)

object Backup {
    const val CURRENT_VERSION = 6

    fun exportJson(snapshot: FullSnapshot): String {
        val root = JSONObject()
        root.put("app", "LevelUp")
        root.put("version", CURRENT_VERSION)
        root.put("exportedAt", System.currentTimeMillis())
        val habitsArr = JSONArray()
        snapshot.habits.forEach { h ->
            val o = JSONObject()
            o.put("id", h.id)
            o.put("name", h.name)
            o.put("description", h.description)
            o.put("icon", h.icon)
            o.put("color", h.color.toLong())
            o.put("scheduleType", h.scheduleType)
            o.put("weekdaysMask", h.weekdaysMask)
            o.put("weeklyTarget", h.weeklyTarget)
            o.put("customIntervalDays", h.customIntervalDays)
            o.put("reminderEnabled", h.reminderEnabled)
            o.put("reminderMinutes", h.reminderMinutes)
            o.put("sortOrder", h.sortOrder)
            o.put("createdAt", h.createdAt)
            o.put("habitType", h.habitType)
            o.put("rewardPoints", h.rewardPoints)
            o.put("missedPenalty", h.missedPenalty)
            o.put("avoidanceReward", h.avoidanceReward)
            o.put("occurrencePenalty", h.occurrencePenalty)
            o.put("penaltyFrequency", h.penaltyFrequency)
            o.put("customPenaltyEvery", h.customPenaltyEvery)
            o.put("scoringStartEpochDay", h.scoringStartEpochDay)
            o.put("trackType", h.trackType)
            o.put("targetValue", h.targetValue)
            o.put("unit", h.unit)
            o.put("countRule", h.countRule)
            o.put("categoryId", h.categoryId)
            o.put("archived", h.archived)
            o.put("paused", h.paused)
            o.put("startEpochDay", h.startEpochDay)
            o.put("endEpochDay", h.endEpochDay)
            o.put("monthlyDay", h.monthlyDay)
            if (h.plannedMinutes != null) o.put("plannedMinutes", h.plannedMinutes) else o.put("plannedMinutes", JSONObject.NULL)
            habitsArr.put(o)
        }
        root.put("habits", habitsArr)
        val compArr = JSONArray()
        snapshot.completions.forEach { c ->
            val o = JSONObject()
            o.put("habitId", c.habitId)
            o.put("epochDay", c.epochDay)
            o.put("completedAt", c.completedAt)
            o.put("value", c.value)
            o.put("status", c.status)
            if (c.actualMinutes != null) o.put("actualMinutes", c.actualMinutes) else o.put("actualMinutes", JSONObject.NULL)
            compArr.put(o)
        }
        root.put("completions", compArr)
        val eventArr = JSONArray()
        snapshot.events.forEach { e ->
            val o = JSONObject()
            o.put("id", e.id)
            o.put("habitId", e.habitId)
            o.put("epochDay", e.epochDay)
            o.put("occurredAt", e.occurredAt)
            o.put("occurrenceCount", e.occurrenceCount)
            o.put("description", e.description)
            o.put("penaltyPoints", e.penaltyPoints)
            if (e.actualMinutes != null) o.put("actualMinutes", e.actualMinutes) else o.put("actualMinutes", JSONObject.NULL)
            eventArr.put(o)
        }
        root.put("events", eventArr)
        val txArr = JSONArray()
        snapshot.transactions.forEach { tx ->
            val o = JSONObject()
            o.put("referenceKey", tx.referenceKey)
            o.put("type", tx.type)
            if (tx.habitId != null) o.put("habitId", tx.habitId) else o.put("habitId", JSONObject.NULL)
            o.put("habitName", tx.habitName)
            o.put("points", tx.points)
            o.put("epochDay", tx.epochDay)
            o.put("occurredAt", tx.occurredAt)
            o.put("description", tx.description)
            txArr.put(o)
        }
        root.put("transactions", txArr)
        val settings = snapshot.balanceSettings
        if (settings != null) {
            val s = JSONObject()
            s.put("balance", settings.balance)
            s.put("chargeAmount", settings.chargeAmount)
            s.put("intervalMillis", settings.intervalMillis)
            s.put("lastProcessedTimestamp", settings.lastProcessedTimestamp)
            s.put("nextChargeTimestamp", settings.nextChargeTimestamp)
            s.put("processingStartEpochDay", settings.processingStartEpochDay)
            root.put("balanceSettings", s)
        }
        val catArr = JSONArray()
        snapshot.categories.forEach { c ->
            val o = JSONObject()
            o.put("id", c.id); o.put("name", c.name); o.put("color", c.color.toLong()); o.put("sortOrder", c.sortOrder)
            catArr.put(o)
        }
        root.put("categories", catArr)
        val noteArr = JSONArray()
        snapshot.notes.forEach { n ->
            val o = JSONObject()
            o.put("epochDay", n.epochDay); o.put("note", n.note); o.put("updatedAt", n.updatedAt)
            noteArr.put(o)
        }
        root.put("notes", noteArr)
        root.put("disciplineCycles", JSONArray().also { arr -> snapshot.disciplineCycles.forEach { x -> arr.put(JSONObject().put("cycleId", x.cycleId).put("startedAt", x.startedAt).put("status", x.status).put("completedAt", x.completedAt).put("grossPenalty", x.grossPenalty)) } })
        root.put("disciplineFailures", JSONArray().also { arr -> snapshot.disciplineFailures.forEach { x -> arr.put(JSONObject().put("eventId", x.eventId).put("habitId", x.habitId).put("epochDay", x.epochDay).put("cycleId", x.cycleId).put("active", x.active).put("recordedAt", x.recordedAt)) } })
        root.put("disciplineLevels", JSONArray().also { arr -> snapshot.disciplineLevels.forEach { x -> arr.put(JSONObject().put("eventId", x.eventId).put("cycleId", x.cycleId).put("level", x.level).put("triggerCount", x.triggerCount).put("triggerThreshold", x.triggerThreshold).put("pointsDeducted", x.pointsDeducted).put("occurredAt", x.occurredAt).put("triggerFailureIds", x.triggerFailureIds).put("reversedAt", x.reversedAt)) } })
        root.put("recoveryTasks", JSONArray().also { arr -> snapshot.recoveryTasks.forEach { x -> arr.put(JSONObject().put("taskId", x.taskId).put("cycleId", x.cycleId).put("taskType", x.taskType).put("durationMinutes", x.durationMinutes).put("assignedAt", x.assignedAt).put("completedAt", x.completedAt)) } })
        snapshot.disciplineConfig?.let { x -> root.put("disciplineConfig", JSONObject().put("thresholdsCsv", x.thresholdsCsv).put("deductionsCsv", x.deductionsCsv).put("studyMin", x.studyMin).put("studyMax", x.studyMax).put("walkMin", x.walkMin).put("walkMax", x.walkMax).put("challengeTypesCsv", x.challengeTypesCsv)) }
        val finAccArr = JSONArray()
        snapshot.financeAccounts.forEach { a ->
            val o = JSONObject()
            o.put("id", a.id); o.put("name", a.name); o.put("type", a.type); o.put("openingPaise", a.openingPaise); o.put("sortOrder", a.sortOrder); o.put("createdAt", a.createdAt)
            finAccArr.put(o)
        }
        root.put("financeAccounts", finAccArr)
        val finTxArr = JSONArray()
        snapshot.financeTransactions.forEach { t ->
            val o = JSONObject()
            o.put("id", t.id); o.put("type", t.type); o.put("amountPaise", t.amountPaise); o.put("accountId", t.accountId)
            if (t.counterpartyAccountId != null) o.put("counterpartyAccountId", t.counterpartyAccountId) else o.put("counterpartyAccountId", JSONObject.NULL)
            o.put("category", t.category); o.put("epochDay", t.epochDay); o.put("description", t.description); o.put("createdAt", t.createdAt); o.put("updatedAt", t.updatedAt)
            finTxArr.put(o)
        }
        root.put("financeTransactions", finTxArr)
        snapshot.prefs?.let { p ->
            val po = JSONObject()
            po.put("themeMode", p.themeMode.name)
            po.put("accentColor", p.accentColor.toLong())
            po.put("cardDensity", p.cardDensity.name)
            po.put("defaultSorting", p.defaultSorting.name)
            po.put("notificationsEnabled", p.notificationsEnabled)
            po.put("dashboardLayout", p.dashboardLayout.name)
            po.put("dashboardOrder", p.dashboardOrder)
            po.put("showTodayCard", p.showTodayCard)
            po.put("showBalanceCard", p.showBalanceCard)
            po.put("showProgressCard", p.showProgressCard)
            po.put("graceDays", p.graceDays)
            po.put("homeViewMode", p.homeViewMode.name)
            po.put("financeSetupDone", p.financeSetupDone)
            po.put("financeHideWidgetBalances", p.financeHideWidgetBalances)
            // No secrets are ever exported. LevelUp is local-only: cloud-sync keys
            // from older (v3.1.0 and earlier) files are ignored on import below.
            root.put("prefs", po)
        }
        return root.toString(2)
    }

    fun exportJson(habits: List<HabitEntity>, completions: List<CompletionEntity>): String =
        exportJson(FullSnapshot(habits, completions))

    fun importJson(text: String): FullSnapshot {
        val root = JSONObject(text)
        val app = root.optString("app", "")
        if (app.isNotEmpty() && app != "System" && app != "LevelUp") throw IllegalArgumentException("Not a System backup")
        val version = root.optInt("version", 1)
        if (version < 1 || version > CURRENT_VERSION) throw IllegalArgumentException("Unsupported backup version $version")
        val todayEpoch = LocalDate.now().toEpochDay()
        val habitsArr = root.getJSONArray("habits")
        val habits = mutableListOf<HabitEntity>()
        for (i in 0 until habitsArr.length()) {
            val o = habitsArr.getJSONObject(i)
            val name = o.optString("name").trim()
            if (name.isEmpty()) continue
            val typeRaw = o.optString("habitType", HabitType.GOOD.name)
            val scoringStart = o.optLong("scoringStartEpochDay", 0)
            habits.add(
                HabitEntity(
                    id = o.optLong("id", 0),
                    name = name,
                    description = o.optString("description"),
                    icon = o.optString("icon", "✓").ifEmpty { "✓" },
                    color = o.optLong("color", 0xFF2196F3.toLong()).toInt(),
                    scheduleType = o.optString("scheduleType", ScheduleType.DAILY.name),
                    weekdaysMask = o.optInt("weekdaysMask", 0),
                    weeklyTarget = o.optInt("weeklyTarget", 1).coerceIn(1, 7),
                    customIntervalDays = o.optInt("customIntervalDays", 1).coerceAtLeast(1),
                    reminderEnabled = o.optBoolean("reminderEnabled", false),
                    reminderMinutes = o.optInt("reminderMinutes", 450).coerceIn(0, 1439),
                    sortOrder = o.optInt("sortOrder", i),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    habitType = runCatching { HabitType.valueOf(typeRaw) }.getOrDefault(HabitType.GOOD).name,
                    rewardPoints = o.optLong("rewardPoints", 0).coerceAtLeast(0),
                    missedPenalty = o.optLong("missedPenalty", 0).coerceAtLeast(0),
                    avoidanceReward = o.optLong("avoidanceReward", 0).coerceAtLeast(0),
                    occurrencePenalty = o.optLong("occurrencePenalty", 0).coerceAtLeast(0),
                    penaltyFrequency = runCatching {
                        PenaltyFrequency.valueOf(o.optString("penaltyFrequency", PenaltyFrequency.PER_OCCURRENCE.name))
                    }.getOrDefault(PenaltyFrequency.PER_OCCURRENCE).name,
                    customPenaltyEvery = o.optLong("customPenaltyEvery", 1).coerceAtLeast(1),
                    scoringStartEpochDay = if (scoringStart > 0) scoringStart else todayEpoch,
                    trackType = runCatching { TrackType.valueOf(o.optString("trackType", if (typeRaw == HabitType.BAD.name) TrackType.QUIT.name else TrackType.YES_NO.name)) }.getOrDefault(TrackType.YES_NO).name,
                    targetValue = o.optDouble("targetValue", 1.0).takeIf { it.isFinite() && it > 0 } ?: 1.0,
                    unit = o.optString("unit", ""),
                    countRule = runCatching { CountMeasureRule.valueOf(o.optString("countRule", CountMeasureRule.TARGET_ONLY.name)) }.getOrDefault(CountMeasureRule.TARGET_ONLY).name,
                    categoryId = o.optLong("categoryId", 0),
                    archived = o.optBoolean("archived", false),
                    paused = o.optBoolean("paused", false),
                    startEpochDay = o.optLong("startEpochDay", 0),
                    endEpochDay = o.optLong("endEpochDay", 0),
                    monthlyDay = o.optInt("monthlyDay", 1).coerceIn(1, 28),
                    plannedMinutes = nullableDurationMinutes(o, "plannedMinutes")
                )
            )
        }
        val completions = mutableListOf<CompletionEntity>()
        val compArr = root.optJSONArray("completions")
        if (compArr != null) {
            for (i in 0 until compArr.length()) {
                val o = compArr.getJSONObject(i)
                completions.add(
                    CompletionEntity(
                        habitId = o.optLong("habitId", 0),
                        epochDay = o.optLong("epochDay", 0),
                        completedAt = o.optLong("completedAt", System.currentTimeMillis()),
                        value = o.optDouble("value", 0.0).let { if (it.isFinite()) it.coerceAtLeast(0.0) else 0.0 },
                        status = o.optString("status", "DONE"),
                        actualMinutes = nullableDurationMinutes(o, "actualMinutes")
                    )
                )
            }
        }
        val events = mutableListOf<HabitEventEntity>()
        val eventArr = root.optJSONArray("events")
        if (eventArr != null) {
            for (i in 0 until eventArr.length()) {
                val o = eventArr.getJSONObject(i)
                events.add(
                    HabitEventEntity(
                        id = o.optLong("id", 0),
                        habitId = o.optLong("habitId", 0),
                        epochDay = o.optLong("epochDay", 0),
                        occurredAt = o.optLong("occurredAt", System.currentTimeMillis()),
                        occurrenceCount = o.optInt("occurrenceCount", 1).coerceAtLeast(1),
                        description = o.optString("description"),
                        penaltyPoints = o.optLong("penaltyPoints", 0),
                        actualMinutes = nullableDurationMinutes(o, "actualMinutes")
                    )
                )
            }
        }
        val transactions = mutableListOf<BalanceTransactionEntity>()
        val txArr = root.optJSONArray("transactions")
        if (txArr != null) {
            val seenRefs = mutableSetOf<String>()
            for (i in 0 until txArr.length()) {
                val o = eventArrItem(txArr, i)
                val ref = o.optString("referenceKey")
                if (ref.isEmpty() || !seenRefs.add(ref)) continue
                val habitId: Long? = if (o.isNull("habitId")) null else o.optLong("habitId", 0).takeIf { it != 0L }
                transactions.add(
                    BalanceTransactionEntity(
                        referenceKey = ref,
                        type = runCatching { TransactionType.valueOf(o.optString("type")) }
                            .getOrDefault(TransactionType.MANUAL_CORRECTION).name,
                        habitId = habitId,
                        habitName = o.optString("habitName"),
                        points = o.optLong("points", 0),
                        epochDay = o.optLong("epochDay", todayEpoch),
                        occurredAt = o.optLong("occurredAt", System.currentTimeMillis()),
                        description = o.optString("description")
                    )
                )
            }
        }
        var settings: BalanceSettingsEntity? = null
        val sObj = root.optJSONObject("balanceSettings")
        if (sObj != null) {
            settings = BalanceSettingsEntity(
                id = 1,
                balance = sObj.optLong("balance", transactions.sumOf { it.points }),
                chargeAmount = sObj.optLong("chargeAmount", 25).coerceAtLeast(0),
                intervalMillis = sObj.optLong("intervalMillis", 86_400_000L).coerceAtLeast(60_000L),
                lastProcessedTimestamp = sObj.optLong("lastProcessedTimestamp", 0),
                nextChargeTimestamp = sObj.optLong("nextChargeTimestamp", 0),
                processingStartEpochDay = sObj.optLong("processingStartEpochDay", todayEpoch)
            )
        } else if (transactions.isNotEmpty()) {
            settings = BalanceSettingsEntity(
                balance = transactions.sumOf { it.points },
                processingStartEpochDay = todayEpoch
            )
        }
        var prefs: AppPrefs? = null
        val pObj = root.optJSONObject("prefs")
        if (pObj != null) {
            prefs = AppPrefs(
                themeMode = runCatching { ThemeMode.valueOf(pObj.optString("themeMode", "SYSTEM")) }.getOrDefault(ThemeMode.SYSTEM),
                accentColor = pObj.optLong("accentColor", 0xFF2DD4BF.toLong()).toInt(),
                cardDensity = runCatching { CardDensity.valueOf(pObj.optString("cardDensity", "COMFORTABLE")) }.getOrDefault(CardDensity.COMFORTABLE),
                defaultSorting = runCatching { DefaultSorting.valueOf(pObj.optString("defaultSorting", "MANUAL")) }.getOrDefault(DefaultSorting.MANUAL),
                notificationsEnabled = pObj.optBoolean("notificationsEnabled", true),
                seeded = true,
                sampleDataLoaded = true,
                onboardingSeen = true,
                dashboardLayout = runCatching { DashboardLayout.valueOf(pObj.optString("dashboardLayout", "CLASSIC")) }.getOrDefault(DashboardLayout.CLASSIC),
                dashboardOrder = pObj.optString("dashboardOrder", "today,balance,progress"),
                showTodayCard = pObj.optBoolean("showTodayCard", true),
                showBalanceCard = pObj.optBoolean("showBalanceCard", true),
                showProgressCard = pObj.optBoolean("showProgressCard", true),
                graceDays = pObj.optInt("graceDays", 0).coerceIn(0, 30),
                homeViewMode = runCatching { HomeViewMode.valueOf(pObj.optString("homeViewMode", "MONTH")) }.getOrDefault(HomeViewMode.MONTH),
                financeSetupDone = pObj.optBoolean("financeSetupDone", false),
                financeHideWidgetBalances = pObj.optBoolean("financeHideWidgetBalances", false)
            )
        }
        val categories = mutableListOf<CategoryEntity>()
        val catArr = root.optJSONArray("categories")
        if (catArr != null) {
            for (i in 0 until catArr.length()) {
                val o = catArr.getJSONObject(i)
                val cname = o.optString("name").trim()
                if (cname.isEmpty()) continue
                categories.add(CategoryEntity(id = o.optLong("id", 0), name = cname, color = o.optLong("color", 0xFF2196F3.toLong()).toInt(), sortOrder = o.optInt("sortOrder", i)))
            }
        }
        val notes = mutableListOf<DayNoteEntity>()
        val noteArr = root.optJSONArray("notes")
        if (noteArr != null) {
            for (i in 0 until noteArr.length()) {
                val o = noteArr.getJSONObject(i)
                notes.add(DayNoteEntity(epochDay = o.optLong("epochDay", 0), note = o.optString("note"), updatedAt = o.optLong("updatedAt", System.currentTimeMillis())))
            }
        }
        fun <T> jsonList(key: String, make: (JSONObject) -> T): List<T> {
            val arr = root.optJSONArray(key) ?: return emptyList()
            return (0 until arr.length()).mapNotNull { i -> runCatching { make(arr.getJSONObject(i)) }.getOrNull() }
        }
        val cycles = jsonList("disciplineCycles") { o -> DisciplineCycleEntity(o.optString("cycleId"), o.optLong("startedAt"), o.optString("status", "ACTIVE"), o.optLong("completedAt"), o.optLong("grossPenalty")) }
        val failures = jsonList("disciplineFailures") { o -> DisciplineFailureEntity(o.optString("eventId"), o.optLong("habitId"), o.optLong("epochDay"), o.optString("cycleId"), o.optBoolean("active", true), o.optLong("recordedAt")) }
        val levels = jsonList("disciplineLevels") { o -> DisciplineLevelEventEntity(o.optString("eventId"), o.optString("cycleId"), o.optInt("level"), o.optInt("triggerCount"), o.optInt("triggerThreshold"), o.optLong("pointsDeducted"), o.optLong("occurredAt"), o.optString("triggerFailureIds"), o.optLong("reversedAt")) }
        val tasks = jsonList("recoveryTasks") { o -> RecoveryTaskEntity(o.optString("taskId"), o.optString("cycleId"), o.optString("taskType"), o.optInt("durationMinutes"), o.optLong("assignedAt"), o.optLong("completedAt")) }
        val co = root.optJSONObject("disciplineConfig")
        val dconfig = co?.let { DisciplineConfigEntity(1, it.optString("thresholdsCsv", "2,4,6,9,12"), it.optString("deductionsCsv", "10,25,50,75,100"), it.optInt("studyMin",30), it.optInt("studyMax",60), it.optInt("walkMin",20), it.optInt("walkMax",45), it.optString("challengeTypesCsv", "STUDY,WALK,WORKSPACE,PLANNING")) }
        val financeAccounts = mutableListOf<FinanceAccountEntity>()
        val finAccArr = root.optJSONArray("financeAccounts")
        if (finAccArr != null) {
            val seen = mutableSetOf<String>()
            for (i in 0 until finAccArr.length()) {
                val o = finAccArr.getJSONObject(i)
                val id = o.optString("id")
                if (id !in FinanceLogic.ACCOUNT_IDS || !seen.add(id)) continue
                val name = o.optString("name").trim().ifEmpty { id }
                val defaultType = when (id) { FinanceLogic.FAMPAY_ID -> FinanceAccountType.FAMPAY.name; FinanceLogic.CASH_ID -> FinanceAccountType.CASH.name; else -> FinanceAccountType.BANK.name }
                val type = o.optString("type", defaultType)
                financeAccounts.add(FinanceAccountEntity(id = id, name = name.take(40), type = if (runCatching { FinanceAccountType.valueOf(type) }.getOrNull() != null) type else defaultType, openingPaise = o.optLong("openingPaise", 0).coerceIn(0, 99999999999L), sortOrder = o.optInt("sortOrder", i), createdAt = o.optLong("createdAt", System.currentTimeMillis())))
            }
        }
        val validIds = financeAccounts.map { it.id }.toSet()
        val financeTransactions = mutableListOf<FinanceTransactionEntity>()
        val finTxArr = root.optJSONArray("financeTransactions")
        if (finTxArr != null) {
            val seen = mutableSetOf<String>()
            for (i in 0 until finTxArr.length()) {
                val o = finTxArr.getJSONObject(i)
                val id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() }
                if (!seen.add(id)) continue
                val type = runCatching { FinanceTransactionType.valueOf(o.optString("type")) }.getOrNull() ?: continue
                val accountId = o.optString("accountId")
                if (accountId !in validIds) continue
                val amount = o.optLong("amountPaise", 0)
                if (amount <= 0 || amount > 99999999999L) continue
                val counterparty: String? = if (o.isNull("counterpartyAccountId")) null else o.optString("counterpartyAccountId").ifBlank { null }
                if (type == FinanceTransactionType.TRANSFER && (counterparty == null || counterparty !in validIds || counterparty == accountId)) continue
                financeTransactions.add(FinanceTransactionEntity(id = id, type = type.name, amountPaise = amount, accountId = accountId, counterpartyAccountId = if (type == FinanceTransactionType.TRANSFER) counterparty else null, category = FinanceLogic.sanitizedCategory(type, o.optString("category", "Other")), epochDay = o.optLong("epochDay", todayEpoch), description = o.optString("description").take(500), createdAt = o.optLong("createdAt", System.currentTimeMillis()), updatedAt = o.optLong("updatedAt", System.currentTimeMillis())))
            }
        }
        return FullSnapshot(habits, completions, events, transactions, settings, prefs, categories, notes, cycles, failures, levels, tasks, dconfig, financeAccounts, financeTransactions)
    }

    // Known durations are 1..1440 minutes everywhere in the UI/webapp; anything
    // else (0, negative, over a day) on import means unrecorded, never a real 0.
    private fun nullableDurationMinutes(obj: JSONObject, key: String): Int? =
        if (!obj.has(key) || obj.isNull(key)) null else obj.optInt(key, -1).takeIf { it in 1..1440 }

    private fun eventArrItem(arr: JSONArray, index: Int): JSONObject = arr.getJSONObject(index)
}
