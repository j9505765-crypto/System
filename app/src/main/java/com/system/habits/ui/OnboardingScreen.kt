package com.system.habits.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class OnboardingRow(val glyph: String, val tile: Color, val title: String, val subtitle: String)

@Composable
fun OnboardingScreen(onContinue: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val rows = listOf(
        OnboardingRow("\u2630", Color(0xFF6C5CE7), "Build new habits", "Add good habits to build and bad habits to quit with +"),
        OnboardingRow("\u2713", Color(0xFF2E9E5B), "Check it off", "Tap a day to mark it done and earn points"),
        OnboardingRow("\u25C9", Color(0xFF2196F3), "Points and Balance", "History and corrections live in Settings > Balance"),
        OnboardingRow("\u2197", Color(0xFF00B4AD), "See the big picture", "Graph lines and the calendar show your progress"),
        OnboardingRow("\u2605", Color(0xFFE5484D), "Streaks keep you going", "See your current and best streak on every habit"),
        OnboardingRow("\u266B", Color(0xFF9C27B0), "Don't miss a day", "Optional reminders fire at each habit's time"),
        OnboardingRow("\u25A6", Color(0xFFFF9800), "Make it yours", "Themes, colours, icons and dashboard views in Settings")
    )
    Column(
        modifier = Modifier.fillMaxSize().navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Welcome to LevelUp", fontSize = 27.sp, fontWeight = FontWeight.Bold, color = scheme.onSurface, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(6.dp))
            rows.forEach { row ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = scheme.surface.copy(alpha = 0.88f), contentColor = scheme.onSurface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.sizeIn(minWidth = 40.dp, minHeight = 40.dp).clip(RoundedCornerShape(12.dp)).background(row.tile.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(row.glyph, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = row.tile)
                        }
                        Spacer(modifier = Modifier.size(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                            Text(row.subtitle, fontSize = 13.sp, color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        Button(
            onClick = onContinue,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
            Text("Continue", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
