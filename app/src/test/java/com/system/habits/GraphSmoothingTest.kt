package com.system.habits

import com.system.habits.ui.catmullRomControls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphSmoothingTest {
    @Test fun emptyAndSinglePointHaveNoSegments() {
        assertTrue(catmullRomControls(emptyList()).isEmpty())
        assertTrue(catmullRomControls(listOf(1f to 2f)).isEmpty())
    }

    @Test fun oneControlPairPerSegment() {
        val pts = listOf(0f to 0f, 10f to 5f, 20f to 0f, 30f to 5f)
        assertEquals(3, catmullRomControls(pts).size)
    }

    @Test fun straightLineControlsStayOnTheLine() {
        val pts = listOf(0f to 0f, 10f to 0f, 20f to 0f, 30f to 0f)
        catmullRomControls(pts).forEach { (c1, c2) ->
            assertEquals(0f, c1.second, 0.001f)
            assertEquals(0f, c2.second, 0.001f)
        }
    }

    @Test fun firstSegmentDuplicatesStartPoint() {
        // Segment 0 runs point0->point1 with p0 duplicated: c1 x = 0 + (10 - 0)/6, c2 x = 10 - (20 - 0)/6.
        val pts = listOf(0f to 0f, 10f to 0f, 20f to 0f)
        val (c1, c2) = catmullRomControls(pts)[0]
        assertEquals(10f / 6f, c1.first, 0.001f)
        assertEquals(10f - 20f / 6f, c2.first, 0.001f)
    }

    @Test fun flatRunControlsKeepConstantY() {
        val pts = (0..5).map { (it * 10f) to 42f }
        catmullRomControls(pts).forEach { (c1, c2) ->
            assertEquals(42f, c1.second, 0.001f)
            assertEquals(42f, c2.second, 0.001f)
        }
    }
}
