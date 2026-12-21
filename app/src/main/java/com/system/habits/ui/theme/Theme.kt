package com.system.habits.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
val DarkBackgroundBase = Color(0xFF111318)
val DarkSurfaceBase = Color(0xFF1B1F27)
val DarkOnSurface = Color(0xFFF5F6FA)
val DarkOnSurfaceVariant = Color(0xFFB4BAC7)
val DarkOutline = Color(0xFF5F6B82)
val DarkDivider = Color(0xFF343A46)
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
            secondary = Color(0xFFB4BAC7),
            onSecondary = Color(0xFF121212),
            // Glass surfaces: translucent fills over the ambient glow layer drawn
            // in AppRoot. No per-item backdrop blur (scroll performance); the
            // translucency + thin outline borders give the glass feel cheaply.
            background = if (themeMode == ThemeMode.BLACK) Color.Black else DarkBackgroundBase,
            onBackground = DarkOnSurface,
            surface = if (themeMode == ThemeMode.BLACK) Color(0xE60A0A0E) else Color(0xCC1B1F27),
            onSurface = DarkOnSurface,
            surfaceVariant = if (themeMode == ThemeMode.BLACK) Color(0xCC17171C) else Color(0xB3222733),
            surfaceContainerLowest = if (themeMode == ThemeMode.BLACK) Color(0xE60A0A0E) else Color(0xCC14171F),
            surfaceContainerLow = if (themeMode == ThemeMode.BLACK) Color(0xE60C0C10) else Color(0xCC171B23),
            surfaceContainer = if (themeMode == ThemeMode.BLACK) Color(0xE60A0A0E) else Color(0xCC1B1F27),
            surfaceContainerHigh = if (themeMode == ThemeMode.BLACK) Color(0xD914141A) else Color(0xD9222733),
            surfaceContainerHighest = if (themeMode == ThemeMode.BLACK) Color(0xD91A1A20) else Color(0xD9262D3B),
            onSurfaceVariant = DarkOnSurfaceVariant,
            outline = DarkOutline,
            outlineVariant = DarkDivider,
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
            outlineVariant = Color(0xFFD9DEE8),
            error = Color(0xFFD32F2F)
        )
    }
    // v3.4.1: balanced, phone-friendly type scale. Headings/titles were slightly
    // oversized; body and small text keep comfortable sizes (nothing tiny).
    // v3.5.1: exact T93 target scale. Screen titles 20sp SemiBold, section
    // headings 16sp SemiBold, card/habit text 14sp Medium, body 13sp,
    // description 12sp, buttons 13sp Medium, large stats 24sp SemiBold.
    // labelSmall is 11sp (not 10sp) as a readability floor; nav labels are
    // set explicitly to 10sp in the bottom bar per spec.
    val typography = Typography(
        headlineMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp),
        headlineSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
        titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
        titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp),
        titleSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 19.sp),
        bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
        bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
        bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
        labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 17.sp),
        labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
        labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp)
    )
    val shapes = Shapes(
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(14.dp),
        large = RoundedCornerShape(14.dp)
    )
    // v3.5.2 root-cause fix: typography styles carry no colour, and v3.5.1 had
    // no LocalContentColor provider, so text inside translucent Cards/Boxes on
    // the dark glass background inherited Material's black default. Provide the
    // scheme onSurface explicitly for the whole tree (all four themes).
    MaterialTheme(colorScheme = colorScheme, typography = typography, shapes = shapes) {
        CompositionLocalProvider(LocalContentColor provides colorScheme.onSurface, content = content)
    }
}
