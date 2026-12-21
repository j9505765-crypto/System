package com.system.habits

import androidx.compose.ui.graphics.Color
import com.system.habits.ui.theme.DarkBackgroundBase
import com.system.habits.ui.theme.DarkOnSurface
import com.system.habits.ui.theme.DarkOnSurfaceVariant
import com.system.habits.ui.theme.DarkOutline
import com.system.habits.ui.theme.DarkSurfaceBase
import com.system.habits.ui.theme.LightOnSurfaceVariant
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class UiContrastTest {
    private fun lum(c: Color): Double {
        fun ch(v: Float): Double {
            val x = v.toDouble()
            return if (x <= 0.03928) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
    }
    private fun cr(a: Color, b: Color): Double {
        val l1 = lum(a); val l2 = lum(b)
        val hi = maxOf(l1, l2); val lo = minOf(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }
    @Test fun darkPrimaryTextReadable() {
        assertTrue(cr(DarkOnSurface, DarkBackgroundBase) >= 7.0)
        assertTrue(cr(DarkOnSurface, DarkSurfaceBase) >= 7.0)
    }
    @Test fun darkSecondaryTextReadable() {
        assertTrue(cr(DarkOnSurfaceVariant, DarkBackgroundBase) >= 7.0)
        assertTrue(cr(DarkOnSurfaceVariant, DarkSurfaceBase) >= 7.0)
    }
    @Test fun darkOutlineVisible() {
        assertTrue(cr(DarkOutline, DarkBackgroundBase) >= 2.8)
        assertTrue(cr(DarkOutline, DarkSurfaceBase) >= 2.8)
    }
    @Test fun lightSecondaryTextReadable() {
        assertTrue(cr(LightOnSurfaceVariant, Color(0xFFFFFFFF)) >= 7.0)
        assertTrue(cr(LightOnSurfaceVariant, Color(0xFFFAFAFA)) >= 7.0)
    }
}
