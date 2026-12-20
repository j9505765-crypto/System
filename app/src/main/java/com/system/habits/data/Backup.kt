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
    val prefs: AppPrefs? = null
)

object Backup {
    const val CURRENT_VERSION = 2

    fun exportJson(snapshot: FullSnapshot): String {
        val root = JSONObject()
        root.put("app", "System")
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
            habitsArr.put(o)
        }
        root.put("habits", habitsArr)
        val compArr = JSONArray()
        snapshot.completions.forEach { c ->
            val o = JSONObject()
            o.put("habitId", c.habitId)
            o.put("epochDay", c.epochDay)
            o.put("completedAt", c.completedAt)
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
        snapshot.prefs?.let { p ->
            val po = JSONObject()
            po.put("themeMode", p.themeMode.name)
            po.put("accentColor", p.accentColor.toLong())
            po.put("cardDensity", p.cardDensity.name)
            po.put("defaultSorting", p.defaultSorting.name)
            po.put("notificationsEnabled", p.notificationsEnabled)
            po.put("backupEnabled", p.backupEnabled)
            po.put("backupWifiOnly", p.backupWifiOnly)
            po.put("backupAutoRetry", p.backupAutoRetry)
            po.put("backupRepo", p.backupRepo)
            // Secrets (GitHub token, recovery passphrase) are never exported.
            root.put("prefs", po)
        }
        return root.toString(2)
    }

    fun exportJson(habits: List<HabitEntity>, completions: List<CompletionEntity>): String =
        exportJson(FullSnapshot(habits, completions))

    fun importJson(text: String): FullSnapshot {
        val root = JSONObject(text)
        val app = root.optString("app", "")
        if (app.isNotEmpty() && app != "System") throw IllegalArgumentException("Not a System backup")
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
                    scoringStartEpochDay = if (scoringStart > 0) scoringStart else todayEpoch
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
                        completedAt = o.optLong("completedAt", System.currentTimeMillis())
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
                        penaltyPoints = o.optLong("penaltyPoints", 0)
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
                backupEnabled = pObj.optBoolean("backupEnabled", true),
                backupWifiOnly = pObj.optBoolean("backupWifiOnly", false),
                backupAutoRetry = pObj.optBoolean("backupAutoRetry", true),
                backupRepo = pObj.optString("backupRepo", "system-backups").ifBlank { "system-backups" }
            )
        }
        return FullSnapshot(habits, completions, events, transactions, settings, prefs)
    }

    private fun eventArrItem(arr: JSONArray, index: Int): JSONObject = arr.getJSONObject(index)
}
