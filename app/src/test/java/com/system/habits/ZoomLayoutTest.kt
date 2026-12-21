package com.system.habits

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import com.system.habits.data.AppPrefs
import com.system.habits.data.CategoryEntity
import com.system.habits.data.CompletionEntity
import com.system.habits.data.HabitEntity
import com.system.habits.data.HabitEventEntity
import com.system.habits.data.HabitType
import com.system.habits.data.HomeViewMode
import com.system.habits.data.ThemeMode
import com.system.habits.data.TrackType
import com.system.habits.ui.KitHomeScreen
import com.system.habits.ui.OnboardingScreen
import com.system.habits.ui.ProgressGraphScreen
import com.system.habits.ui.SettingsScreen
import com.system.habits.ui.SettingsTab
import com.system.habits.ui.theme.SystemTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId

/**
 * v3.6.1 zoom-hardening regression coverage: key screens composed at
 * fontScale 1.3 must lay out without crashing and keep their essential
 * labels (graph axis/legend, selected Settings tabs, table habit names,
 * onboarding Continue) displayed instead of clipped or off-screen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xhdpi")
class ZoomLayoutTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.now()
    private fun habit(id: Long, name: String, color: Int, bad: Boolean = false) = HabitEntity(
        id = id,
        name = name,
        description = "$name description",
        icon = "*",
        color = color,
        rewardPoints = 40,
        missedPenalty = 10,
        habitType = if (bad) HabitType.BAD.name else HabitType.GOOD.name,
        trackType = if (bad) TrackType.QUIT.name else TrackType.YES_NO.name,
        avoidanceReward = 30,
        occurrencePenalty = 20,
        createdAt = today.minusDays(40 + id * 7).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        scoringStartEpochDay = today.minusDays(40 + id * 7).toEpochDay()
    )

    private val habits = listOf(
        habit(1, "Gym", 0xFF2196F3.toInt()),
        habit(2, "Study", 0xFF00B4AD.toInt()),
        habit(3, "Sleep", 0xFF9C27B0.toInt()),
        habit(4, "Reading", 0xFFFF9800.toInt()),
        habit(5, "Sugar", 0xFFF44336.toInt(), bad = true),
        habit(6, "Read twenty pages every morning", 0xFF4CAF50.toInt())
    )
    private val completions: List<CompletionEntity> = habits.flatMap { h ->
        (0..44).filter { ago -> ((today.minusDays(ago.toLong()).toEpochDay() * 31 + h.id * 101) % 100 + 100) % 100 < 72 && ago != 1 }
            .map { ago -> CompletionEntity(habitId = h.id, epochDay = today.minusDays(ago.toLong()).toEpochDay()) }
    } + listOf(CompletionEntity(habitId = 1, epochDay = today.toEpochDay()))
    private val completionsByHabit = completions.filter { !it.isSkipped() }
        .groupBy({ it.habitId }, { LocalDate.ofEpochDay(it.epochDay) }).mapValues { it.value.toSet() }
    private val categories = listOf(CategoryEntity(id = 1, name = "Health and fitness"))
    private val events = listOf(
        HabitEventEntity(habitId = 5, epochDay = today.minusDays(2).toEpochDay(), occurredAt = System.currentTimeMillis() - 172800_000, occurrenceCount = 1)
    )

    private fun setZoomContent(content: @Composable () -> Unit) {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1.3f)) {
                SystemTheme(themeMode = ThemeMode.DARK, accentColor = 0xFF2DD4BF.toInt()) { content() }
            }
        }
    }

    private fun prefs(mode: HomeViewMode) = AppPrefs(themeMode = ThemeMode.DARK, homeViewMode = mode, sampleDataLoaded = true)

    @Test fun graph_axisAndLegendVisibleAtZoom13() {
        setZoomContent {
            ProgressGraphScreen(
                habits = habits,
                completionsByHabit = completionsByHabit,
                skippedByHabit = emptyMap(),
                onBack = {},
                onOpenHabit = {},
                balance = 1250,
                events = events,
                categories = categories
            )
        }
        composeRule.onNodeWithText("100%").assertIsDisplayed()
        composeRule.onNodeWithText("Read twenty pages every morning").assertIsDisplayed()
    }

    @Test fun settings_behaviourTabVisibleAtZoom13() {
        setZoomContent {
            SettingsScreen(
                prefs = prefs(HomeViewMode.MONTH),
                habitCount = habits.size,
                completionCount = completions.size,
                onThemeChange = {}, onAccentChange = {}, onDensityChange = {}, onSortingChange = {},
                onNotificationsChange = {}, onExportJson = { "{}" }, onImportJson = { true },
                balance = 1250, initialTab = SettingsTab.BEHAVIOUR, onBack = {}
            )
        }
        composeRule.onNodeWithContentDescription("Behaviour").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Notifications").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Data & Reset").assertIsDisplayed()
    }

    @Test fun settings_notificationsTabVisibleAtZoom13() {
        setZoomContent {
            SettingsScreen(
                prefs = prefs(HomeViewMode.MONTH),
                habitCount = habits.size,
                completionCount = completions.size,
                onThemeChange = {}, onAccentChange = {}, onDensityChange = {}, onSortingChange = {},
                onNotificationsChange = {}, onExportJson = { "{}" }, onImportJson = { true },
                balance = 1250, initialTab = SettingsTab.NOTIFICATIONS, onBack = {}
            )
        }
        composeRule.onNodeWithContentDescription("Behaviour").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Notifications").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Data & Reset").assertIsDisplayed()
    }

    @Test fun homeTable_habitNamesVisibleAtZoom13() {
        setZoomContent {
            KitHomeScreen(
                habits = habits,
                completionsByHabit = completionsByHabit,
                skippedByHabit = emptyMap(),
                prefs = prefs(HomeViewMode.TABLE),
                onSortingChange = {}, onOpenSettings = {}, onOpenGraph = {}, onOpenCalendar = {},
                onAdd = {}, onOpenHabit = {}, onToggleDay = { _, _, _ -> }, onViewModeChange = {},
                balance = 1250, onOpenBalance = {}
            )
        }
        composeRule.onNodeWithText("Gym").assertIsDisplayed()
        composeRule.onNodeWithText("Reading").assertIsDisplayed()
        composeRule.onNodeWithText("Sugar").assertIsDisplayed()
    }

    @Test fun onboarding_continueVisibleAtZoom13() {
        setZoomContent { OnboardingScreen(onContinue = {}) }
        composeRule.onNodeWithText("Continue").assertIsDisplayed()
        composeRule.onNodeWithText("Welcome to LevelUp").assertIsDisplayed()
    }
}
