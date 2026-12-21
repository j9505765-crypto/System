package com.system.habits.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.system.habits.data.ThemeMode

// v3.4.1 corrections-only readability tokens (dark mode). Primary text is pure
// white, secondary text is a light blue-grey that stays comfortably readable on
// the dark glass surfaces, and outlines are lifted so borders do not vanish.
// Accent colours and the overall visual identity are unchanged.
val DarkBackgroundBase = Color(0xFF0B0C12)
val DarkSurfaceBase = Color(0xFF161922)
val DarkOnSurface = Color(0xFFFFFFFF)
val DarkOnSurfaceVariant = Color(0xFFD8DCE8)
val DarkOutline = Color(0xFF5A6378)
val LightOnSurfaceVariant = Color(0xFF454D5E)

@Composable
fun SystemTheme(
    themeMode: ThemeMode,
    accentColor: Int,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.BLACK -> true
    }
    val accent = Color(accentColor)
    val colorScheme = if (dark) {
        darkColorScheme(
            primary = accent,
            onPrimary = Color(0xFF121212),
            primaryContainer = accent.copy(alpha = 0.25f),
            onPrimaryContainer = DarkOnSurface,
            secondary = Color(0xFFC9CEDB),
            onSecondary = Color(0xFF121212),
            // Glass surfaces: translucent fills over the ambient glow layer drawn
            // in AppRoot. No per-item backdrop blur (scroll performance); the
            // translucency + thin outline borders give the glass feel cheaply.
            background = if (themeMode == ThemeMode.BLACK) Color.Black else DarkBackgroundBase,
            onBackground = DarkOnSurface,
            surface = if (themeMode == ThemeMode.BLACK) Color(0xE60A0A0E) else Color(0xCC161922),
            onSurface = DarkOnSurface,
            surfaceVariant = if (themeMode == ThemeMode.BLACK) Color(0xCC17171C) else Color(0xB3222633),
            surfaceContainerLowest = if (themeMode == ThemeMode.BLACK) Color(0xE60A0A0E) else Color(0xCC12141C),
            surfaceContainerLow = if (themeMode == ThemeMode.BLACK) Color(0xE60C0C10) else Color(0xCC171A24),
            surfaceContainer = if (themeMode == ThemeMode.BLACK) Color(0xE60A0A0E) else Color(0xCC161922),
            surfaceContainerHigh = if (themeMode == ThemeMode.BLACK) Color(0xD914141A) else Color(0xD91E222E),
            surfaceContainerHighest = if (themeMode == ThemeMode.BLACK) Color(0xD91A1A20) else Color(0xD9262A38),
            onSurfaceVariant = DarkOnSurfaceVariant,
            outline = DarkOutline,
            error = Color(0xFFF87171)
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = 0.18f),
            onPrimaryContainer = Color(0xFF1A1A1A),
            secondary = LightOnSurfaceVariant,
            onSecondary = Color.White,
            background = Color(0xFFFAFAFA),
            onBackground = Color(0xFF1A1A1A),
            surface = Color(0xEBFFFFFF),
            onSurface = Color(0xFF1A1A1A),
            surfaceVariant = Color(0xFFEDEDED),
            onSurfaceVariant = LightOnSurfaceVariant,
            outline = Color(0xFFB9BEC9),
            error = Color(0xFFD32F2F)
        )
    }
    // v3.4.1: balanced, phone-friendly type scale. Headings/titles were slightly
    // oversized; body and small text keep comfortable sizes (nothing tiny).
    val typography = Typography(
        headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp),
        headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
        titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
        titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp),
        titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp),
        bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
        bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
        bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp),
        labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 17.sp),
        labelSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp)
    )
    val shapes = Shapes(
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(20.dp)
    )
    MaterialTheme(colorScheme = colorScheme, typography = typography, shapes = shapes, content = content)
}
