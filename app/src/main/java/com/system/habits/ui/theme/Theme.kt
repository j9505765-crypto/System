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
    }
    val accent = Color(accentColor)
    val colorScheme = if (dark) {
        darkColorScheme(
            primary = accent,
            onPrimary = Color(0xFF121212),
            primaryContainer = accent.copy(alpha = 0.25f),
            onPrimaryContainer = Color(0xFFF5F5F5),
            secondary = Color(0xFFA8A8A8),
            onSecondary = Color(0xFF121212),
            background = Color(0xFF121212),
            onBackground = Color(0xFFF5F5F5),
            surface = Color(0xFF1E1E1E),
            onSurface = Color(0xFFF5F5F5),
            surfaceVariant = Color(0xFF2C2C2C),
            onSurfaceVariant = Color(0xFFB8B8B8),
            outline = Color(0xFF3A3A3A),
            error = Color(0xFFF87171)
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = 0.18f),
            onPrimaryContainer = Color(0xFF1A1A1A),
            secondary = Color(0xFF616161),
            onSecondary = Color.White,
            background = Color(0xFFFAFAFA),
            onBackground = Color(0xFF1A1A1A),
            surface = Color.White,
            onSurface = Color(0xFF1A1A1A),
            surfaceVariant = Color(0xFFEDEDED),
            onSurfaceVariant = Color(0xFF616161),
            outline = Color(0xFFD6D6D6),
            error = Color(0xFFD32F2F)
        )
    }
    val typography = Typography(
        headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
        titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp),
        titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
        bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
        bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
        labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 17.sp)
    )
    val shapes = Shapes(
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(20.dp)
    )
    MaterialTheme(colorScheme = colorScheme, typography = typography, shapes = shapes, content = content)
}
