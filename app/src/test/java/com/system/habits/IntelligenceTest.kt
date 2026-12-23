package com.system.habits

import com.system.habits.data.BalanceTransactionEntity
import com.system.habits.data.CategoryEntity
import com.system.habits.data.HabitEntity
import com.system.habits.data.HabitType
import com.system.habits.data.ScheduleType
import com.system.habits.data.TransactionType
import com.system.habits.ui.IntelligenceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * Hand-verifiable fixtures for IntelligenceEngine. `today` is fixed at
 * Monday 2026-12-21 so every window can be checked by hand:
 * last7 = Dec 15..21, prev7 = Dec 8..14, last30 = Nov 22..Dec 21,
 * prev30 = Oct 23..Nov 21, yearly = Jan 1..Dec 21 (355 days in 2026).
 */
class IntelligenceTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 21) // Monday

    private fun millis(date: LocalDate): Long =
        date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun habit(
        id: Long = 1,
        name: String = "Habit",
        bad: Boolean = false,
        schedule: ScheduleType = ScheduleType.DAILY,
        mask: Int = 0,
        weeklyTarget: Int = 1,
        created: LocalDate,
        categoryId: Long = 0,
        paused: Boolean = false,
        archived: Boolean = false,
        start: LocalDate? = null,
        end: LocalDate? = null,
        reminderEnabled: Boolean = false,
        reminderMinutes: Int = 450
    ) = HabitEntity(
        id = id,
        name = name,
        color = 0xFF2196F3.toInt(),
        scheduleType = schedule.name,
        weekdaysMask = mask,
        weeklyTarget = weeklyTarget,
        createdAt = millis(created),
        habitType = if (bad) HabitType.BAD.name else HabitType.GOOD.name,
        categoryId = categoryId,
        paused = paused,
        archived = archived,
        startEpochDay = start?.toEpochDay() ?: 0L,
        endEpochDay = end?.toEpochDay() ?: 0L,
        reminderEnabled = reminderEnabled,
        reminderMinutes = reminderMinutes
    )

    private fun days(from: LocalDate, count: Int): Set<LocalDate> =
        (0 until count).map { from.plusDays(it.toLong()) }.toSet()

    private fun tx(
        ref: String,
        type: TransactionType,
        habitId: Long?,
        habitName: String,
        points: Long,
        day: LocalDate
    ) = BalanceTransactionEntity(
        referenceKey = ref,
        type = type.name,
        habitId = habitId,
        habitName = habitName,
        points = points,
        epochDay = day.toEpochDay(),
        occurredAt = millis(day)
    )

    private fun win(
        h: HabitEntity,
        from: LocalDate,
        to: LocalDate,
        done: Set<LocalDate> = emptySet(),
        skippedEpoch: Set<Long> = emptySet(),
        occ: Map<LocalDate, Int> = emptyMap()
    ): IntelligenceEngine.RateWindow =
        IntelligenceEngine.windowFor(h, from, to, today, done, skippedEpoch, occ)

    private fun assertWindow(w: IntelligenceEngine.RateWindow, denom: Int, success: Int, percent: Int?) {
        assertEquals(denom, w.denom)
        assertEquals(success, w.success)
        assertEquals(percent, w.percent)
    }

    private fun compute(
        habits: List<HabitEntity>,
        done: Map<Long, Set<LocalDate>> = emptyMap(),
        skipped: Map<Long, Set<LocalDate>> = emptyMap(),
        occ: Map<Long, Map<LocalDate, Int>> = emptyMap(),
        txs: List<BalanceTransactionEntity> = emptyList(),
        cats: List<CategoryEntity> = emptyList()
    ) = IntelligenceEngine.compute(habits, done, skipped, occ, txs, cats, today)

    // ---------------- eligible denominator rules ----------------

    @Test
    fun windowCountsOnlyScheduledWeekdaysAndCapsFuture() {
        // Mon/Wed/Fri habit created Mon Dec 14: slots Dec 14, 16, 18, 21.
        val h = habit(schedule = ScheduleType.WEEKDAYS, mask = 1 or 4 or 16, created = LocalDate.of(2026, 12, 14))
        val done = setOf(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 16))
        // Window extends past today; future dates must not inflate the denominator.
        assertWindow(
            win(h, LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 28), done),
            denom = 4, success = 2, percent = 50
        )
    }

    @Test
    fun windowStartsAtEffectiveStartNotWindowStart() {
        val createdMidWindow = habit(created = LocalDate.of(2026, 12, 18))
        assertWindow(
            win(createdMidWindow, LocalDate.of(2026, 12, 1), today, days(LocalDate.of(2026, 12, 18), 2)),
            denom = 4, success = 2, percent = 50
        )
        // Explicit startEpochDay later than creation pushes eligibility later.
        val startsLater = habit(created = LocalDate.of(2026, 12, 1), start = LocalDate.of(2026, 12, 20))
        assertWindow(
            win(startsLater, LocalDate.of(2026, 12, 1), today, setOf(LocalDate.of(2026, 12, 20))),
            denom = 2, success = 1, percent = 50
        )
    }

    @Test
    fun windowExcludesSkippedDays() {
        val h = habit(created = LocalDate.of(2026, 12, 15))
        val skipped = setOf(LocalDate.of(2026, 12, 16))
        val done = days(LocalDate.of(2026, 12, 15), 6) - LocalDate.of(2026, 12, 21) // 15,17,18,19,20 (16 skipped)
        assertWindow(
            win(
                h, LocalDate.of(2026, 12, 15), today, done,
                skippedEpoch = skipped.map { it.toEpochDay() }.toSet()
            ),
            denom = 6, success = 5, percent = 83
        )
    }

    @Test
    fun pausedOrArchivedHabitWindowIsEmpty() {
        val from = LocalDate.of(2026, 12, 14)
        assertWindow(
            win(habit(paused = true, created = LocalDate.of(2026, 12, 1)), from, today, days(from, 8)),
            denom = 0, success = 0, percent = null
        )
        assertWindow(
            win(habit(archived = true, created = LocalDate.of(2026, 12, 1)), from, today, days(from, 8)),
            denom = 0, success = 0, percent = null
        )
    }

    @Test
    fun emptyWindowHasNullPercentNotZero() {
        val h = habit(created = LocalDate.of(2026, 12, 15))
        val w = win(h, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10))
        assertWindow(w, denom = 0, success = 0, percent = null)
        assertNull(w.exact)
    }

    @Test
    fun weeklyGoodCapsSuccessesAtWeeklyTarget() {
        // Two full weeks (Mon Dec 7 .. Sun Dec 20), target 2/week = 4 slots.
        // Week 1 has 3 completions (capped at 2), week 2 has 1 -> 3/4 = 75%.
        val h = habit(schedule = ScheduleType.WEEKLY, weeklyTarget = 2, created = LocalDate.of(2026, 12, 7))
        val done = setOf(
            LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 9),
            LocalDate.of(2026, 12, 14)
        )
        assertWindow(
            win(h, LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 20), done),
            denom = 4, success = 3, percent = 75
        )
    }

    @Test
    fun weeklyBadCountsOnlyCleanWeeksAsAvoided() {
        val h = habit(
            schedule = ScheduleType.WEEKLY, weeklyTarget = 2, bad = true,
            created = LocalDate.of(2026, 12, 7)
        )
        val occ = mapOf(LocalDate.of(2026, 12, 9) to 1)
        assertWindow(
            win(h, LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 20), occ = occ),
            denom = 4, success = 2, percent = 50
        )
    }

    @Test
    fun badDailyAvoidanceTreatsUnrecordedDaysAsAvoided() {
        // Created Dec 15, occurrences Dec 16 and 18 only: 5 of 7 days avoided.
        val h = habit(bad = true, created = LocalDate.of(2026, 12, 15))
        val occ = mapOf(LocalDate.of(2026, 12, 16) to 2, LocalDate.of(2026, 12, 18) to 1)
        assertWindow(
            win(h, LocalDate.of(2026, 12, 15), today, occ = occ),
            denom = 7, success = 5, percent = 71
        )
    }

    @Test
    fun weeklyWindowCapsAtHabitEndDateAndHonorsSkippedDays() {
        val h = habit(schedule = ScheduleType.WEEKLY, weeklyTarget = 2, created = LocalDate.of(2026, 12, 7), end = LocalDate.of(2026, 12, 10))
        val done = setOf(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 8))
        assertWindow(win(h, LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 20), done), denom = 2, success = 2, percent = 100)
        val skipped = LocalDate.of(2026, 12, 8).toEpochDay()
        assertWindow(win(h, LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 20), done, skippedEpoch = setOf(skipped)), denom = 1, success = 1, percent = 100)
    }


    // ---------------- overall windows & percentage points ----------------

    @Test
    fun overallWindowsAndPercentagePointDelta() {
        // Daily habit from Oct 23 (start of prev30). Prev30: 15/30 done (50%).
        // Last30: 21/30 done (70%) -> +20 percentage points, not +20%.
        val h = habit(created = LocalDate.of(2026, 10, 23))
        val done = days(LocalDate.of(2026, 10, 23), 15) + days(LocalDate.of(2026, 11, 22), 21)
        val r = compute(listOf(h), done = mapOf(1L to done))
        assertWindow(r.prev30, denom = 30, success = 15, percent = 50)
        assertWindow(r.last30, denom = 30, success = 21, percent = 70)
        assertWindow(r.last7, denom = 7, success = 0, percent = 0) // Dec 15..21 none done
        assertWindow(r.prev7, denom = 7, success = 5, percent = 71) // Dec 8..12 done
        assertWindow(r.daily, denom = 1, success = 0, percent = 0) // today pending counts as a slot
        // Yearly/all-time start at effective start Oct 23: 60 days, 36 done.
        assertWindow(r.yearly, denom = 60, success = 36, percent = 60)
        val hp = r.habits.single()
        assertWindow(hp.allTime, denom = 60, success = 36, percent = 60)
        assertEquals(20, hp.deltaPp30)
        // Monthly projection forecast: 70 + (70 - 50) = 90, labelled estimate.
        assertEquals(
            listOf("Next 30 days \u2248 90% completion if the current trend continues (estimate)"),
            r.forecasts
        )
    }

    @Test
    fun yearlyWindowUsesCalendarYearBoundaries() {
        // Completion on Dec 31 2025 is outside 2026 and before effective start.
        val h = habit(created = LocalDate.of(2026, 1, 1))
        val done = setOf(LocalDate.of(2025, 12, 31), LocalDate.of(2026, 1, 2))
        val r = compute(listOf(h), done = mapOf(1L to done))
        assertWindow(r.yearly, denom = 355, success = 1, percent = 0)
    }

    @Test
    fun streakAtRiskUsesExistingTodayPendingRule() {
        // Done Dec 1..20, today (Dec 21) scheduled but not done yet:
        // current streak is still 20 (today pending does not break it).
        val h = habit(name = "Gym", created = LocalDate.of(2026, 12, 1))
        val done = days(LocalDate.of(2026, 12, 1), 20)
        val r = compute(listOf(h), done = mapOf(1L to done))
        val hp = r.habits.single()
        assertEquals(20, hp.streakCurrent)
        assertEquals(20, hp.streakBest)
        assertEquals("Gym", r.streakAtRiskName)
    }

    @Test
    fun pausedExcludedFromRatesButTransactionsStillCount() {
        val paused = habit(id = 1, name = "Paused", paused = true, created = LocalDate.of(2026, 10, 23))
        val active = habit(id = 2, name = "Active", created = LocalDate.of(2026, 12, 20))
        val archivedBad = habit(id = 3, name = "OldBad", bad = true, archived = true, created = LocalDate.of(2026, 10, 23))
        val txs = listOf(
            tx("p1", TransactionType.GOOD_COMPLETION_REWARD, 1L, "Paused", 100, today),
            tx("a1", TransactionType.GOOD_COMPLETION_REWARD, 2L, "Active", 10, today)
        )
        val r = compute(
            listOf(paused, active, archivedBad),
            done = mapOf(1L to days(LocalDate.of(2026, 10, 23), 59), 2L to days(LocalDate.of(2026, 12, 20), 2)),
            occ = mapOf(3L to mapOf(today to 1)),
            txs = txs
        )
        assertEquals(listOf(2L), r.habits.map { it.habitId })
        assertWindow(r.last30, denom = 2, success = 2, percent = 100)
        assertTrue(r.badHabits.isEmpty())
        assertEquals(110L, r.balanceIntel.netAll)
        assertEquals("Paused", r.balanceIntel.largestPositiveName)
        assertEquals(100L, r.balanceIntel.largestPositiveNet)
    }

    // ---------------- bad-habit analysis ----------------

    @Test
    fun badProblemScoreMatchesDocumentedFormula() {
        // prev30: 10 occurrence days; last30: 15. A=15/30=0.5,
        // B=0.5+5/(2*10)=0.75, C=200/200=1 (only bad habit with impact).
        // score = round(50*0.5 + 30*0.75 + 20*1) = round(67.5) = 68.
        val sugar = habit(id = 1, name = "Sugar", bad = true, created = LocalDate.of(2026, 10, 23))
        val occ: Map<LocalDate, Int> =
            (days(LocalDate.of(2026, 10, 23), 10) + days(LocalDate.of(2026, 11, 22), 15))
                .associateWith { 1 }
        val txs = listOf(
            tx("s1", TransactionType.BAD_OCCURRENCE_PENALTY, 1L, "Sugar", -200, LocalDate.of(2026, 12, 1))
        )
        val r = compute(listOf(sugar), occ = mapOf(1L to occ), txs = txs)
        val b = r.badHabits.single()
        assertEquals(30, b.eligible30)
        assertEquals(15, b.occDays30)
        assertEquals(10, b.occDaysPrev30)
        assertEquals(15, b.occCount30)
        assertEquals(50, b.avoidancePercent30)
        assertEquals(200L, b.impact30)
        assertEquals("worsening", b.trend)
        assertEquals(68, b.score)
        assertTrue(b.repeatedStruggle)
    }

    @Test
    fun badProblemHabitsRankedByScoreThenOccurrenceDays() {
        // No impact transactions, so C=0 for all.
        // Beta:  A=24/30, B=1.00 -> 40+30 = 70. Alpha: A=15/30, B=0.75 -> 48.
        // Gamma: A=10/30, B=0.25 -> round(16.67+7.5) = 24.
        fun badHabit(id: Long, name: String, prevDays: Int, lastDays: Int) =
            habit(id = id, name = name, bad = true, created = LocalDate.of(2026, 10, 23)) to
                ((days(LocalDate.of(2026, 10, 23), prevDays) + days(LocalDate.of(2026, 11, 22), lastDays))
                    .associateWith { 1 })
        val (alpha, alphaOcc) = badHabit(1, "Alpha", 10, 15)
        val (beta, betaOcc) = badHabit(2, "Beta", 12, 24)
        val (gamma, gammaOcc) = badHabit(3, "Gamma", 20, 10)
        val r = compute(
            listOf(alpha, beta, gamma),
            occ = mapOf(1L to alphaOcc, 2L to betaOcc, 3L to gammaOcc)
        )
        assertEquals(listOf("Beta", "Alpha", "Gamma"), r.badHabits.map { it.name })
        assertEquals(listOf(70, 48, 24), r.badHabits.map { it.score })
        assertTrue(r.badHabits[0].repeatedStruggle)
        assertFalse(r.badHabits[2].repeatedStruggle) // Gamma occurrence rate is improving
    }

    @Test
    fun badOccurrenceCountCountsMultiplePerDayButDaysOnce() {
        // Created Dec 15 -> eligible30 = 7. Occurrences: Dec 18 x3, Dec 19 x1.
        val h = habit(name = "Sugar", bad = true, created = LocalDate.of(2026, 12, 15))
        val occ = mapOf(LocalDate.of(2026, 12, 18) to 3, LocalDate.of(2026, 12, 19) to 1)
        val r = compute(listOf(h), occ = mapOf(1L to occ))
        val b = r.badHabits.single()
        assertEquals(7, b.eligible30)
        assertEquals(2, b.occDays30)
        assertEquals(4, b.occCount30)
        assertEquals(71, b.avoidancePercent30)
        assertEquals("occurrences recorded", b.trend) // no prev30 data
    }

    @Test
    fun badWorstWeekdayNeedsThreeOccurrenceDays() {
        val h = habit(name = "Sugar", bad = true, created = LocalDate.of(2026, 11, 22))
        val mondays = listOf(
            LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 7),
            LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 21)
        ).associateWith { 1 }
        val r = compute(listOf(h), occ = mapOf(1L to mondays))
        assertEquals("Monday", r.badHabits.single().worstWeekday)
    }

    @Test
    fun weeklyBadAvoidanceInComputeUsesCleanWeeks() {
        // Weekly target 2 from Mon Nov 23: 5 weeks intersect last30 (10 slots).
        // Occurrences in weeks of Dec 7 and Dec 14 -> 3 clean weeks = 6 slots = 60%.
        val h = habit(
            name = "Sugar", bad = true, schedule = ScheduleType.WEEKLY, weeklyTarget = 2,
            created = LocalDate.of(2026, 11, 23)
        )
        val occ = mapOf(LocalDate.of(2026, 12, 9) to 1, LocalDate.of(2026, 12, 16) to 1)
        val r = compute(listOf(h), occ = mapOf(1L to occ))
        val b = r.badHabits.single()
        assertEquals(10, b.eligible30)
        assertEquals(2, b.occDays30) // occurrence weeks in last30
        assertEquals(60, b.avoidancePercent30)
    }

    // ---------------- categories ----------------

    @Test
    fun categoriesComparedIndependently() {
        // Both created Nov 22 (last30 start): Gym 24/30 = 80%, Read 12/30 = 40%.
        val gym = habit(id = 1, name = "Gym", created = LocalDate.of(2026, 11, 22), categoryId = 1)
        val read = habit(id = 2, name = "Read", created = LocalDate.of(2026, 11, 22), categoryId = 2)
        val cats = listOf(CategoryEntity(id = 1, name = "Health"), CategoryEntity(id = 2, name = "Mind"))
        val r = compute(
            listOf(gym, read),
            done = mapOf(
                1L to days(LocalDate.of(2026, 11, 22), 24),
                2L to days(LocalDate.of(2026, 11, 22), 12)
            ),
            cats = cats
        )
        val byName = r.categories.associate { it.name to it.window30.percent }
        assertEquals(80, byName["Health"])
        assertEquals(40, byName["Mind"])
        assertTrue(r.recommendations.any { it.title.contains("Mind") && it.tag == "PROBLEM" })
    }

    // ---------------- balance intelligence ----------------

    @Test
    fun balanceIntelReconcilesToTransactionsAndFindsContributors() {
        val gym = habit(id = 1, name = "Gym", created = LocalDate.of(2026, 12, 20))
        val sugar = habit(id = 2, name = "Sugar", bad = true, created = LocalDate.of(2026, 12, 20))
        val txs = listOf(
            tx("t1", TransactionType.GOOD_COMPLETION_REWARD, 1L, "Gym", 100, today),
            tx("t2", TransactionType.GOOD_COMPLETION_REWARD, 1L, "Gym", 50, LocalDate.of(2026, 11, 25)),
            tx("t3", TransactionType.BAD_OCCURRENCE_PENALTY, 2L, "Sugar", -30, LocalDate.of(2026, 12, 10)),
            tx("t4", TransactionType.MANUAL_CORRECTION, 2L, "Sugar", -20, LocalDate.of(2026, 12, 20)),
            tx("t5", TransactionType.MANUAL_CORRECTION, null, "", 5, LocalDate.of(2026, 12, 20)),
            tx("t6", TransactionType.GOOD_COMPLETION_REWARD, 1L, "Gym", 40, LocalDate.of(2026, 10, 23)) // prev30
        )
        val r = compute(listOf(gym, sugar), txs = txs)
        val b = r.balanceIntel
        assertEquals(txs.sumOf { it.points }, b.netAll)
        assertEquals(145L, b.netAll)
        assertEquals(195L, b.earnedAll)
        assertEquals(50L, b.lostAll)
        assertEquals(105L, b.net30)
        assertEquals(40L, b.netPrev30)
        assertEquals(5, b.txCount30)
        assertEquals(3.5, b.avgDailyNet30, 1e-9)
        assertEquals("Gym", b.largestPositiveName)
        assertEquals(190L, b.largestPositiveNet)
        assertEquals("Sugar", b.largestNegativeName)
        assertEquals(-50L, b.largestNegativeNet)
        // Pace 105/30 = 3.5/day: 145 + 105 = 250 in 30 days;
        // next 1000 milestone needs ceil(855 / 3.5) = 245 days.
        assertEquals(
            listOf(
                "Balance in 30 days \u2248 250 pts at the last-30-days pace (estimate)",
                "\u2248 245 days to 1000 pts at the last-30-days pace (estimate)"
            ),
            r.forecasts
        )
    }

    // ---------------- insufficient data ----------------

    @Test
    fun insufficientDataSuppressesPatternsForecastsAndRecommendations() {
        val empty = compute(emptyList())
        assertFalse(empty.hasAny())
        assertNull(empty.last7.percent)
        assertNull(empty.last30.percent)
        assertTrue(empty.forecasts.isEmpty())
        assertTrue(empty.recommendations.isEmpty())
        assertNull(empty.weekdayStrongest)
        assertNull(empty.weekdayWeakest)
        assertNull(empty.bandStrongest)
        assertNull(empty.bandWeakest)

        // One habit, one day, one transaction: real rate is 100% (1/1) but
        // every pattern/forecast/recommendation threshold stays unmet.
        val h = habit(name = "New", created = today, reminderEnabled = true)
        val r = compute(
            listOf(h),
            done = mapOf(1L to setOf(today)),
            txs = listOf(tx("n1", TransactionType.GOOD_COMPLETION_REWARD, 1L, "New", 10, today))
        )
        assertWindow(r.last30, denom = 1, success = 1, percent = 100)
        assertTrue(r.forecasts.isEmpty())
        assertTrue(r.recommendations.isEmpty())
        assertNull(r.weekdayStrongest)
        assertNull(r.bandWeakest)

        // Bad habit with a single eligible day never enters problem ranking.
        val badNew = habit(name = "BadNew", bad = true, created = today)
        val rb = compute(listOf(badNew), occ = mapOf(1L to mapOf(today to 1)))
        assertTrue(rb.badHabits.isEmpty())
    }

    // ---------------- recommendations ----------------

    @Test
    fun decliningHabitRecommendationUsesPercentagePoints() {
        val h = habit(name = "Exercise", created = LocalDate.of(2026, 10, 23))
        val done = days(LocalDate.of(2026, 10, 23), 24) + days(LocalDate.of(2026, 11, 22), 9)
        val r = compute(listOf(h), done = mapOf(1L to done))
        val rec = r.recommendations.first()
        assertEquals("PROBLEM", rec.tag)
        assertEquals("Exercise is slipping", rec.title)
        assertTrue(rec.detail.contains("30% in the last 30 days vs 80% before (-50 percentage points, 30 scheduled days)"))
        assertTrue(rec.action.contains("smaller step"))
    }

    @Test
    fun improvingHabitRecommendationUsesPercentagePoints() {
        val h = habit(name = "Study", created = LocalDate.of(2026, 10, 23))
        val done = days(LocalDate.of(2026, 10, 23), 9) + days(LocalDate.of(2026, 11, 22), 24)
        val r = compute(listOf(h), done = mapOf(1L to done))
        val rec = r.recommendations.first()
        assertEquals("IMPROVE", rec.tag)
        assertEquals("Study is improving", rec.title)
        assertTrue(rec.detail.contains("+50 percentage points"))
        assertTrue(rec.action.contains("keep the current routine"))
    }

    @Test
    fun consistentlyStrongRecommendationAt85Percent() {
        // 26/30 = 87% (>=85, <90) with a small +7pp move: strong, not goal-raise.
        val h = habit(name = "Read", created = LocalDate.of(2026, 10, 23))
        val done = days(LocalDate.of(2026, 10, 23), 24) + days(LocalDate.of(2026, 11, 22), 26)
        val r = compute(listOf(h), done = mapOf(1L to done))
        val rec = r.recommendations.first()
        assertEquals("IMPROVE", rec.tag)
        assertEquals("Read is consistently strong", rec.title)
        assertTrue(rec.detail.contains("87%"))
    }

    @Test
    fun goalRaiseSuggestionAt90PercentNeverAutoModifies() {
        // 27/30 = 90% over >=14 slots: optional harder-target suggestion only.
        val h = habit(name = "Read", created = LocalDate.of(2026, 10, 23))
        val done = days(LocalDate.of(2026, 10, 23), 24) + days(LocalDate.of(2026, 11, 22), 27)
        val r = compute(listOf(h), done = mapOf(1L to done))
        val rec = r.recommendations.first()
        assertEquals("IMPROVE", rec.tag)
        assertEquals("Read may be ready for a harder target", rec.title)
        assertTrue(rec.action.contains("only if you choose"))
        // The entity itself is untouched by the engine.
        assertEquals(ScheduleType.DAILY.name, h.scheduleType)
    }

    // ---------------- patterns ----------------

    @Test
    fun weekdayPatternRequiresFiveSlotsPerWeekday() {
        // Monday-only habit done 6/6 Mondays; Tuesday-only habit done 1/5 Tuesdays.
        val mon = habit(
            id = 1, name = "MonHabit", schedule = ScheduleType.WEEKDAYS, mask = 1,
            created = LocalDate.of(2026, 11, 16)
        )
        val tue = habit(
            id = 2, name = "TueHabit", schedule = ScheduleType.WEEKDAYS, mask = 2,
            created = LocalDate.of(2026, 11, 17)
        )
        val monDone = listOf(
            LocalDate.of(2026, 11, 16), LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 30),
            LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 21)
        ).toSet()
        val r = compute(
            listOf(mon, tue),
            done = mapOf(1L to monDone, 2L to setOf(LocalDate.of(2026, 11, 17)))
        )
        assertEquals("Monday" to 100, r.weekdayStrongest)
        assertEquals("Tuesday" to 20, r.weekdayWeakest)
    }

    @Test
    fun timeBandPatternUsesReminderTimesAndSuppressionRule() {
        // Reminder-time bands only: morning habit 27/30 (90%), evening 9/30 (30%).
        val morning = habit(
            id = 1, name = "Morning", created = LocalDate.of(2026, 11, 22),
            reminderEnabled = true, reminderMinutes = 450 // 7:30 AM
        )
        val evening = habit(
            id = 2, name = "Evening", created = LocalDate.of(2026, 11, 22),
            reminderEnabled = true, reminderMinutes = 1080 // 6:00 PM
        )
        val r = compute(
            listOf(morning, evening),
            done = mapOf(
                1L to days(LocalDate.of(2026, 11, 22), 27),
                2L to days(LocalDate.of(2026, 11, 22), 9)
            )
        )
        assertEquals("mornings" to 90, r.bandStrongest)
        assertEquals("evenings" to 30, r.bandWeakest)
    }

    @Test
    fun engineConsumesValueAwareDoneSetAsBuiltByAppRoot() {
        // Count habit: caller passes only target-meeting days in the done set.
        // Dec 21 below target -> not in set -> counts as a miss, not a success.
        val h = habit(name = "Pushups", created = LocalDate.of(2026, 12, 20))
        assertWindow(
            win(h, LocalDate.of(2026, 12, 20), today, done = setOf(LocalDate.of(2026, 12, 20))),
            denom = 2, success = 1, percent = 50
        )
    }
}
