package com.system.habits

import com.system.habits.data.HabitEntity
import com.system.habits.data.ScheduleType
import com.system.habits.ui.HABIT_GRID_CELLS
import com.system.habits.ui.HABIT_GRID_COLUMNS
import com.system.habits.ui.gridCellSizeDp
import com.system.habits.ui.gridRowCount
import com.system.habits.ui.lastScheduledDays
import com.system.habits.ui.paddedGridDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class GridLogicTest {
    private fun millis(date: LocalDate): Long =
        date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val today: LocalDate = LocalDate.of(2026, 12, 21)

    @Test
    fun emptyHistoryPadsToFullNeutralGrid() {
        val cells = paddedGridDays(emptyList())
        assertEquals(HABIT_GRID_CELLS, cells.size)
        assertTrue(cells.all { it == null })
    }

    @Test
    fun singleDayHistoryPadsFrontWithNeutralCells() {
        // Device regression (A1945388): a habit created today has exactly one
        // scheduled day. It must render as 27 neutral small squares + today,
        // never one giant full-width square.
        val cells = paddedGridDays(listOf(today))
        assertEquals(HABIT_GRID_CELLS, cells.size)
        assertEquals(27, cells.count { it == null })
        assertEquals(today, cells.last())
    }

    @Test
    fun fullHistoryKeepsOrderWithoutPadding() {
        val days = (0 until 28).map { today.minusDays(it.toLong()) }.reversed()
        val cells = paddedGridDays(days)
        assertEquals(28, cells.size)
        assertEquals(0, cells.count { it == null })
        assertEquals(days, cells.filterNotNull())
    }

    @Test
    fun overlongHistoryTakesLast28Days() {
        val days = (0 until 40).map { today.minusDays(it.toLong()) }.reversed()
        val cells = paddedGridDays(days)
        assertEquals(28, cells.size)
        assertEquals(days.takeLast(28), cells.filterNotNull())
        assertEquals(today, cells.last())
    }

    @Test
    fun cellSizeDerivedFromWidthColumnsAndGaps() {
        // ~296dp content width (360dp screen minus padding): cell about 18.4dp.
        val cell = gridCellSizeDp(296f, 14, 3f)
        assertTrue("cell=$cell", cell > 16f && cell < 22f)
        assertTrue(cell * HABIT_GRID_COLUMNS + 3f * 13 <= 296f + 0.01f)
    }

    @Test
    fun cellSizeNeverNegativeOnTinyWidths() {
        assertEquals(0f, gridCellSizeDp(20f, 14, 3f), 0.001f)
        assertEquals(0f, gridCellSizeDp(0f), 0.001f)
        assertEquals(0f, gridCellSizeDp(-10f), 0.001f)
    }

    @Test
    fun rowCountForGrid() {
        assertEquals(2, gridRowCount(28, 14))
        assertEquals(1, gridRowCount(14, 14))
        assertEquals(0, gridRowCount(0, 14))
    }

    @Test
    fun habitCreatedTodayHasOneScheduledDayAndPadsTo28() {
        // Integration regression for the exact A1945388 card ("Wake up 6").
        val habit = HabitEntity(
            id = 1,
            name = "Wake up 6",
            color = 0xFF4ADE80.toInt(),
            scheduleType = ScheduleType.DAILY.name,
            createdAt = millis(today)
        )
        val days = lastScheduledDays(habit, today, HABIT_GRID_CELLS)
        assertEquals(1, days.size)
        val cells = paddedGridDays(days)
        assertEquals(HABIT_GRID_CELLS, cells.size)
        assertEquals(27, cells.count { it == null })
        assertEquals(today, cells.last())
    }
}
