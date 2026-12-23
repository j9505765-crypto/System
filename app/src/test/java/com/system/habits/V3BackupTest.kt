package com.system.habits

import com.system.habits.data.AppPrefs
import com.system.habits.data.Backup
import com.system.habits.data.CategoryEntity
import com.system.habits.data.CompletionEntity
import com.system.habits.data.CountMeasureRule
import com.system.habits.data.DayNoteEntity
import com.system.habits.data.FullSnapshot
import com.system.habits.data.HabitEntity
import com.system.habits.data.HabitType
import com.system.habits.data.TrackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class V3BackupTest {
    @Test
    fun v3RoundTripPreservesCategoriesNotesAndCountHabit() {
        val day = LocalDate.of(2026, 12, 20).toEpochDay()
        val habit = HabitEntity(
            id = 7, name = "Read pages", color = 0xFF2196F3.toInt(), scheduleType = "DAILY",
            createdAt = 1_700_000_000_000L, habitType = HabitType.GOOD.name, plannedMinutes = 45,
            trackType = TrackType.COUNT.name, targetValue = 20.0, unit = "pages",
            countRule = CountMeasureRule.PROPORTIONAL.name, rewardPoints = 40, missedPenalty = 10,
            categoryId = 3, monthlyDay = 15,
            startEpochDay = LocalDate.of(2026, 12, 1).toEpochDay(),
            scoringStartEpochDay = LocalDate.of(2026, 12, 1).toEpochDay()
        )
        val snapshot = FullSnapshot(
            habits = listOf(habit),
            completions = listOf(CompletionEntity(habitId = 7, epochDay = day, completedAt = 42, value = 12.5, status = "DONE", actualMinutes = 37)),
            categories = listOf(CategoryEntity(id = 3, name = "Study", color = 0xFF2196F3.toInt(), sortOrder = 0)),
            notes = listOf(DayNoteEntity(epochDay = day, note = "Felt focused", updatedAt = 99)),
            prefs = AppPrefs(graceDays = 2, dashboardOrder = "balance,today,progress", showBalanceCard = true)
        )
        val json = Backup.exportJson(snapshot)
        assertTrue(json.contains("\"version\": 6"))
        val restored = Backup.importJson(json)
        assertEquals(1, restored.habits.size)
        val h = restored.habits[0]
        assertEquals(TrackType.COUNT.name, h.trackType)
        assertEquals(20.0, h.targetValue, 0.0001)
        assertEquals("pages", h.unit)
        assertEquals(CountMeasureRule.PROPORTIONAL.name, h.countRule)
        assertEquals(3L, h.categoryId)
        assertEquals(15, h.monthlyDay)
        assertEquals(45, h.plannedMinutes)
        assertEquals(12.5, restored.completions[0].value, 0.0001)
        assertEquals("DONE", restored.completions[0].status)
        assertEquals(37, restored.completions[0].actualMinutes)
        assertEquals(1, restored.categories.size)
        assertEquals("Study", restored.categories[0].name)
        assertEquals(1, restored.notes.size)
        assertEquals("Felt focused", restored.notes[0].note)
        assertEquals(2, restored.prefs!!.graceDays)
        assertEquals("balance,today,progress", restored.prefs!!.dashboardOrder)
    }

    @Test
    fun v2ImportDefaultsV3Fields() {
        val day = LocalDate.of(2026, 12, 20).toEpochDay()
        val v2 = """{"app":"System","version":2,"habits":[{"id":1,"name":"Junk","color":-65536,"scheduleType":"DAILY","createdAt":1700000000000,"habitType":"BAD","avoidanceReward":100,"occurrencePenalty":10000,"scoringStartEpochDay":$day}],"completions":[{"habitId":1,"epochDay":$day,"completedAt":7}]}"""
        val restored = Backup.importJson(v2)
        val h = restored.habits[0]
        assertEquals(TrackType.QUIT.name, h.trackType)
        assertEquals(1.0, h.targetValue, 0.0001)
        assertEquals(1, h.monthlyDay)
        assertEquals(0.0, restored.completions[0].value, 0.0001)
        assertEquals("DONE", restored.completions[0].status)
        assertEquals(null, restored.habits[0].plannedMinutes)
        assertEquals(null, restored.completions[0].actualMinutes)
        assertTrue(restored.categories.isEmpty())
        assertTrue(restored.notes.isEmpty())
    }
}
