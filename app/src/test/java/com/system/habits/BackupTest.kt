package com.system.habits

import com.system.habits.data.AppPrefs
import com.system.habits.data.Backup
import com.system.habits.data.BalanceSettingsEntity
import com.system.habits.data.BalanceTransactionEntity
import com.system.habits.data.CardDensity
import com.system.habits.data.CompletionEntity
import com.system.habits.data.DefaultSorting
import com.system.habits.data.FullSnapshot
import com.system.habits.data.HabitEntity
import com.system.habits.data.HabitEventEntity
import com.system.habits.data.HabitType
import com.system.habits.data.PenaltyFrequency
import com.system.habits.data.ThemeMode
import com.system.habits.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate

class BackupTest {
    private fun snapshot(): FullSnapshot {
        val today = LocalDate.of(2026, 12, 20).toEpochDay()
        val good = HabitEntity(
            id = 1, name = "Read", description = "10 pages", color = 0xFF2196F3.toInt(),
            scheduleType = "DAILY", createdAt = 1_700_000_000_000L,
            habitType = HabitType.GOOD.name, rewardPoints = 50, missedPenalty = 20,
            scoringStartEpochDay = LocalDate.of(2026, 12, 10).toEpochDay()
        )
        val bad = HabitEntity(
            id = 2, name = "Junk food", description = "", color = 0xFFF44336.toInt(),
            scheduleType = "DAILY", createdAt = 1_700_000_100_000L,
            habitType = HabitType.BAD.name, avoidanceReward = 100, occurrencePenalty = 10000,
            penaltyFrequency = PenaltyFrequency.PER_DAY.name,
            scoringStartEpochDay = LocalDate.of(2026, 12, 10).toEpochDay()
        )
        val prefs = AppPrefs(
            themeMode = ThemeMode.DARK,
            accentColor = 0xFFA78BFA.toInt(),
            cardDensity = CardDensity.COMPACT,
            defaultSorting = DefaultSorting.NAME,
            notificationsEnabled = false,
            seeded = true,
        )
        return FullSnapshot(
            habits = listOf(good, bad),
            completions = listOf(
                CompletionEntity(habitId = 1, epochDay = today, completedAt = 123),
                CompletionEntity(habitId = 2, epochDay = today - 1, completedAt = 124)
            ),
            events = listOf(
                HabitEventEntity(id = 9, habitId = 2, epochDay = today, occurredAt = 999, occurrenceCount = 3, description = "ate junk", penaltyPoints = -10000)
            ),
            transactions = listOf(
                BalanceTransactionEntity(referenceKey = "good-reward:1:$today", type = TransactionType.GOOD_COMPLETION_REWARD.name, habitId = 1, habitName = "Read", points = 50, epochDay = today, occurredAt = 1000, description = "Read completed"),
                BalanceTransactionEntity(referenceKey = "bad-occ-day:2:$today", type = TransactionType.BAD_OCCURRENCE_PENALTY.name, habitId = 2, habitName = "Junk food", points = -10000, epochDay = today, occurredAt = 1001, description = "Junk food occurred"),
                BalanceTransactionEntity(referenceKey = "manual:abc", type = TransactionType.MANUAL_CORRECTION.name, habitId = null, habitName = "", points = -25, epochDay = today, occurredAt = 1002, description = "Negative balance charge")
            ),
            balanceSettings = BalanceSettingsEntity(
                balance = -9975, chargeAmount = 25, intervalMillis = 86_400_000L,
                lastProcessedTimestamp = 111, nextChargeTimestamp = 222,
                processingStartEpochDay = LocalDate.of(2026, 12, 10).toEpochDay()
            ),
            prefs = prefs
        )
    }

    @Test
    fun importSanitisesNonFiniteValuesAndUnknownDurations() {
        val json = """{"app":"LevelUp","version":2,"habits":[{"id":1,"name":"Read","targetValue":1e999,"plannedMinutes":0},{"id":2,"name":"Run","targetValue":5,"plannedMinutes":30}],"completions":[{"habitId":1,"epochDay":20819,"value":-3,"actualMinutes":0},{"habitId":2,"epochDay":20819,"value":1e999,"actualMinutes":5000}],"events":[{"habitId":1,"epochDay":20819,"actualMinutes":45}],"transactions":[]}"""
        val snap = Backup.importJson(json)
        assertEquals(1.0, snap.habits[0].targetValue, 0.0001)
        assertEquals(null, snap.habits[0].plannedMinutes)
        assertEquals(5.0, snap.habits[1].targetValue, 0.0001)
        assertEquals(30, snap.habits[1].plannedMinutes)
        assertEquals(0.0, snap.completions[0].value, 0.0001)
        assertEquals(null, snap.completions[0].actualMinutes)
        assertEquals(0.0, snap.completions[1].value, 0.0001)
        assertEquals(null, snap.completions[1].actualMinutes)
        assertEquals(45, snap.events[0].actualMinutes)
    }

    @Test
    fun v2ExportImportRoundTripPreservesV2DataAndNeverExportsSecrets() {
        val original = snapshot()
        val json = Backup.exportJson(original)
        assertFalse(json.contains("should-not-appear-owner"))
        assertFalse(json.contains("should-not-appear-user"))
        assertFalse(json.contains("backupOwner"))
        assertFalse(json.contains("githubUser"))
        assertFalse(json.contains("hasRecoveryPassphrase"))
        assertFalse(json.contains("backupEnabled"))
        assertFalse(json.contains("backupRepo"))
        assertTrue(json.contains("\"version\": 6"))

        val restored = Backup.importJson(json)
        assertEquals(2, restored.habits.size)
        val good = restored.habits.first { it.name == "Read" }
        assertEquals(HabitType.GOOD.name, good.habitType)
        assertEquals(50, good.rewardPoints)
        assertEquals(20, good.missedPenalty)
        assertEquals(LocalDate.of(2026, 12, 10).toEpochDay(), good.scoringStartEpochDay)

        val bad = restored.habits.first { it.name == "Junk food" }
        assertEquals(HabitType.BAD.name, bad.habitType)
        assertEquals(100, bad.avoidanceReward)
        assertEquals(10000, bad.occurrencePenalty)
        assertEquals(PenaltyFrequency.PER_DAY.name, bad.penaltyFrequency)

        assertEquals(2, restored.completions.size)
        assertEquals(1, restored.events.size)
        assertEquals(-10000, restored.events[0].penaltyPoints)
        assertEquals(3, restored.events[0].occurrenceCount)

        assertEquals(3, restored.transactions.size)
        val big = restored.transactions.first { it.referenceKey.startsWith("bad-occ-day") }
        assertEquals(-10000, big.points)
        assertEquals("Junk food", big.habitName)
        assertEquals(2L, big.habitId)

        val settings = restored.balanceSettings!!
        assertEquals(-9975, settings.balance)
        assertEquals(111, settings.lastProcessedTimestamp)
        assertEquals(222, settings.nextChargeTimestamp)

        val prefs = restored.prefs!!
        assertEquals(ThemeMode.DARK, prefs.themeMode)
        assertEquals(CardDensity.COMPACT, prefs.cardDensity)
        assertEquals(DefaultSorting.NAME, prefs.defaultSorting)
        assertEquals(false, prefs.notificationsEnabled)
    }

    @Test
    fun v1ImportDefaultsToGoodZeroPointsAndScoringStartToday() {
        val today = LocalDate.now().toEpochDay()
        val v1 = """
            {"app":"System","version":1,"habits":[
              {"id":5,"name":"Meditate","description":"","icon":"✓","color":-16776961,"scheduleType":"DAILY","weekdaysMask":0,"weeklyTarget":1,"customIntervalDays":1,"reminderEnabled":false,"reminderMinutes":450,"sortOrder":0,"createdAt":1700000000000}
            ],"completions":[{"habitId":5,"epochDay":$today,"completedAt":42}]}
        """.trimIndent()
        val restored = Backup.importJson(v1)
        assertEquals(1, restored.habits.size)
        val h = restored.habits[0]
        assertEquals("Meditate", h.name)
        assertEquals(HabitType.GOOD.name, h.habitType)
        assertEquals(0, h.rewardPoints)
        assertEquals(0, h.missedPenalty)
        assertEquals(0, h.avoidanceReward)
        assertEquals(0, h.occurrencePenalty)
        assertEquals(today, h.scoringStartEpochDay)
        assertEquals(1, restored.completions.size)
        assertTrue(restored.transactions.isEmpty())
    }

    @Test
    fun duplicateTransactionReferenceKeysAreDedupedKeepingFirst() {
        val today = LocalDate.of(2026, 12, 20).toEpochDay()
        val json = """
            {"app":"System","version":2,"habits":[
              {"id":1,"name":"Read","color":-16776961,"scheduleType":"DAILY","createdAt":1700000000000,"scoringStartEpochDay":$today}
            ],"transactions":[
              {"referenceKey":"dup","type":"MANUAL_CORRECTION","habitId":null,"habitName":"","points":10,"epochDay":$today,"occurredAt":1,"description":"first"},
              {"referenceKey":"dup","type":"MANUAL_CORRECTION","habitId":null,"habitName":"","points":999,"epochDay":$today,"occurredAt":2,"description":"second"},
              {"referenceKey":"other","type":"MANUAL_CORRECTION","habitId":null,"habitName":"","points":5,"epochDay":$today,"occurredAt":3,"description":"other"}
            ]}
        """.trimIndent()
        val restored = Backup.importJson(json)
        assertEquals(2, restored.transactions.size)
        assertEquals(10, restored.transactions.first { it.referenceKey == "dup" }.points)
        assertEquals("first", restored.transactions.first { it.referenceKey == "dup" }.description)
    }

    @Test
    fun invalidAppAndUnsupportedVersionAreRejected() {
        try {
            Backup.importJson("""{"app":"Other","version":2,"habits":[]}""")
            fail("expected invalid app rejection")
        } catch (e: IllegalArgumentException) {
            // expected
        }
        try {
            Backup.importJson("""{"app":"System","version":99,"habits":[]}""")
            fail("expected unsupported version rejection")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }
}
