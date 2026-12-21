package com.system.habits

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.system.habits.data.AppDatabase
import com.system.habits.data.AppPrefs
import com.system.habits.data.HabitEntity
import com.system.habits.data.HabitRepository
import com.system.habits.data.HabitType
import com.system.habits.data.PrefsRepository
import com.system.habits.data.SeedResult
import com.system.habits.ui.BalanceLogic
import com.system.habits.ui.MainTab
import com.system.habits.ui.redirectedTab
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/**
 * v3.5.2 sample-data + onboarding rules on a real Room database (Robolectric):
 * fresh installs auto-seed through the points engine, upgrades with real data
 * are never seeded/overwritten and never see onboarding, Reset leaves an empty
 * app with sample loadable again and onboarding re-shown, and a saved BALANCE
 * tab redirects to Settings > Balance (no standalone Balance screen).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SampleDataOnboardingTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var prefs: PrefsRepository
    private lateinit var repo: HabitRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val file = File(context.cacheDir, "sample-test-${System.nanoTime()}.preferences_pb")
        file.delete()
        prefs = PrefsRepository(PreferenceDataStoreFactory.create(produceFile = { file }))
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = HabitRepository(db, prefs)
        runBlocking { repo.ensureInitialized() }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun habits() = runBlocking { repo.habitsFlow.first() }
    private fun txs() = runBlocking { repo.transactionsFlow.first() }
    private fun completions() = runBlocking { repo.completionsFlow.first() }
    private fun events() = runBlocking { repo.eventsFlow.first() }
    private fun prefsNow() = runBlocking { prefs.current() }

    private fun realHabit(name: String, reward: Long = 20): Long = runBlocking {
        repo.addHabit(
            HabitEntity(
                name = name,
                color = 0xFF2196F3.toInt(),
                habitType = HabitType.GOOD.name,
                rewardPoints = reward,
                missedPenalty = 0
            )
        )
    }

    private fun assertBalanceAgreesWithLedger() {
        val all = txs()
        val sum = BalanceLogic.balanceFromTransactions(all)
        assertEquals(sum, runBlocking { db.balanceDao().getSettings() }?.balance)
    }

    @Test
    fun freshSeed_contentsPatternsAndBalanceEqualsTransactionSum() {
        val today = LocalDate.now()
        val result = runBlocking { repo.seedIfNeeded() }
        assertEquals(SeedResult.FRESH_SEEDED, result)

        val byName = habits().associateBy { it.name }
        assertEquals(setOf("Gym", "Study", "Sleep", "Reading", "Sugar"), byName.keys)
        assertTrue(byName.getValue("Sugar").isBad())
        assertTrue(byName.getValue("Gym").isGood())
        assertTrue(byName.getValue("Study").isGood())
        assertTrue(byName.getValue("Sleep").isGood())
        assertTrue(byName.getValue("Reading").isGood())

        val doneDays = completions().filter { !it.isSkipped() }
            .groupBy({ it.habitId }, { LocalDate.ofEpochDay(it.epochDay) })
            .mapValues { it.value.toSet() }
        // Gym (~45 days): mostly done, at least one good habit done today.
        val gymId = byName.getValue("Gym").id
        val gymDays = doneDays[gymId].orEmpty()
        assertTrue("gym days=$gymDays", gymDays.size in 20..45)
        assertTrue(gymDays.contains(today))
        assertTrue(gymDays.all { !it.isBefore(today.minusDays(45)) && !it.isAfter(today) })
        // Reading (~14 days) and not done today by design.
        val readingId = byName.getValue("Reading").id
        val readingDays = doneDays[readingId].orEmpty()
        assertTrue("reading days=$readingDays", readingDays.size in 3..14)
        assertFalse(readingDays.contains(today))
        assertTrue(readingDays.all { !it.isBefore(today.minusDays(14)) && !it.isAfter(today) })
        // Sugar: exactly the three seeded occurrence days, none recent (clean streak).
        val sugarId = byName.getValue("Sugar").id
        val sugarEvents = events().filter { it.habitId == sugarId }
        assertEquals(3, sugarEvents.size)
        assertTrue(sugarEvents.none { LocalDate.ofEpochDay(it.epochDay) == today })
        assertTrue(sugarEvents.none { LocalDate.ofEpochDay(it.epochDay).isAfter(today.minusDays(5)) })

        assertTrue(txs().isNotEmpty())
        assertBalanceAgreesWithLedger()
        // Deterministic demo set nets a positive balance on this machine's date.
        assertTrue("balance=${BalanceLogic.balanceFromTransactions(txs())}", BalanceLogic.balanceFromTransactions(txs()) > 0)
        assertTrue(prefsNow().seeded)
        assertTrue(prefsNow().sampleDataLoaded)
    }

    @Test
    fun seedAndLoad_areIdempotent_noDuplicates() {
        assertEquals(SeedResult.FRESH_SEEDED, runBlocking { repo.seedIfNeeded() })
        val habitCount = habits().size
        val txCount = txs().size
        val completionCount = completions().size

        // Second seed pass sees existing data and changes nothing.
        assertEquals(SeedResult.EXISTING_DATA, runBlocking { repo.seedIfNeeded() })
        // One-time Load button refuses after the flag is set.
        assertFalse(runBlocking { repo.loadSampleData() })

        assertEquals(habitCount, habits().size)
        assertEquals(txCount, txs().size)
        assertEquals(completionCount, completions().size)
        assertEquals(habits().size, habits().map { it.name.lowercase() }.distinct().size)
        assertBalanceAgreesWithLedger()
    }

    @Test
    fun loadSampleData_skipsExistingSleep_keepsOriginalUntouched() {
        val originalSleepId = realHabit("Sleep", reward = 99)
        val added = runBlocking { repo.loadSampleData() }
        assertTrue(added)

        val sleeps = habits().filter { it.name.equals("Sleep", ignoreCase = true) }
        assertEquals(1, sleeps.size)
        assertEquals(originalSleepId, sleeps.single().id)
        assertEquals(99L, sleeps.single().rewardPoints)
        // The other four demos were added; no duplicate Sleep completions for the original.
        assertEquals(setOf("Gym", "Study", "Sleep", "Reading", "Sugar"), habits().map { it.name }.toSet())
        assertTrue(completions().none { it.habitId == originalSleepId })
        assertTrue(prefsNow().sampleDataLoaded)

        val txCount = txs().size
        assertFalse(runBlocking { repo.loadSampleData() })
        assertEquals(txCount, txs().size)
        assertBalanceAgreesWithLedger()
    }

    @Test
    fun existingDataUpgrade_neverSeeds_andOnboardingSilentlySeen() {
        val today = LocalDate.now()
        val id = realHabit("Real habit", reward = 20)
        runBlocking { repo.setCompleted(id, today, true) }
        val txCount = txs().size

        val result = runBlocking { repo.seedIfNeeded() }
        assertEquals(SeedResult.EXISTING_DATA, result)
        assertEquals(listOf("Real habit"), habits().map { it.name })
        assertEquals(txCount, txs().size)
        assertEquals(20L, BalanceLogic.balanceFromTransactions(txs()))

        // Upgraded installs never see onboarding; the flag is silently set.
        assertFalse(runBlocking { repo.resolveOnboardingAfterSeed(result) })
        assertTrue(prefsNow().onboardingSeen)
        assertFalse(prefsNow().sampleDataLoaded)
    }

    @Test
    fun onboarding_freshShows_untilSeen_thenNeverAgain() {
        val result = runBlocking { repo.seedIfNeeded() }
        assertEquals(SeedResult.FRESH_SEEDED, result)
        assertTrue(runBlocking { repo.resolveOnboardingAfterSeed(result) })
        runBlocking { prefs.markOnboardingSeen() }
        assertFalse(runBlocking { repo.resolveOnboardingAfterSeed(result) })
    }

    @Test
    fun restoreImport_forcesSampleLoadedAndOnboardingSeen() {
        runBlocking { prefs.applyImportedPrefs(AppPrefs()) }
        val now = prefsNow()
        assertTrue(now.sampleDataLoaded)
        assertTrue(now.onboardingSeen)
        assertTrue(now.seeded)
        assertFalse(runBlocking { repo.loadSampleData() })
        assertTrue(habits().isEmpty())
    }

    @Test
    fun reset_leavesEmpty_flagsCleared_sampleLoadableAgain_onboardingReshows() {
        assertEquals(SeedResult.FRESH_SEEDED, runBlocking { repo.seedIfNeeded() })
        runBlocking { prefs.markOnboardingSeen() }
        runBlocking { repo.resetAllUserData() }

        assertTrue(habits().isEmpty())
        assertTrue(txs().isEmpty())
        assertTrue(completions().isEmpty())
        val now = prefsNow()
        assertTrue(now.seeded)
        assertFalse(now.sampleDataLoaded)
        assertFalse(now.onboardingSeen)

        // No auto-reseed after Reset; onboarding shows again on the empty app.
        val result = runBlocking { repo.seedIfNeeded() }
        assertEquals(SeedResult.EMPTY, result)
        assertTrue(habits().isEmpty())
        assertTrue(runBlocking { repo.resolveOnboardingAfterSeed(result) })

        // ...but the one-time action is available again.
        assertTrue(runBlocking { repo.loadSampleData() })
        assertEquals(setOf("Gym", "Study", "Sleep", "Reading", "Sugar"), habits().map { it.name }.toSet())
        assertBalanceAgreesWithLedger()
    }

    @Test
    fun savedBalanceTab_redirectsToSettings_otherTabsUnchanged() {
        assertEquals(MainTab.SETTINGS, MainTab.BALANCE.redirectedTab())
        assertEquals(MainTab.DASHBOARD, MainTab.DASHBOARD.redirectedTab())
        assertEquals(MainTab.CALENDAR, MainTab.CALENDAR.redirectedTab())
        assertEquals(MainTab.STATISTICS, MainTab.STATISTICS.redirectedTab())
        assertEquals(MainTab.SETTINGS, MainTab.SETTINGS.redirectedTab())
    }
}
