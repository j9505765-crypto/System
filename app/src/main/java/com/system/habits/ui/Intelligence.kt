package com.system.habits.ui

import com.system.habits.data.BalanceTransactionEntity
import com.system.habits.data.CategoryEntity
import com.system.habits.data.HabitEntity
import com.system.habits.data.ScheduleType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * LevelUp intelligence engine (v3.6.0) - ONE deterministic, offline, rule-based
 * calculator. No AI, no network, no background work: every number comes from
 * persisted completions / skipped days / bad-habit events / transactions the
 * caller passes in, recomputed whenever those records change.
 *
 * The established screens keep their existing calculations and appearance
 * (UI freeze). This engine feeds only the appended Insights card on the
 * existing Graph screen, in the same card style. The webapp mirrors this
 * exact logic in JavaScript (webapp/index.html INTEL block).
 *
 * ELIGIBILITY (denominator = eligible scheduled slots only):
 * - A slot is a scheduled occurrence in [from, to], never before the habit's
 *   effective start, never after its end date, never a skipped day, and never
 *   a future date (periods are capped at `today`).
 * - Today counts as a slot when scheduled (same convention as the existing
 *   percentages). Streaks reuse [computeStreaks] unchanged: a scheduled today
 *   not yet done does not break a current streak.
 * - WEEKLY good habits: each Mon-Sun week intersecting the period contributes
 *   weeklyTarget slots; successes are that week's completions capped at the
 *   target (same whole-week convention as existing periodTarget).
 * - WEEKLY bad habits: the week is the unit; it succeeds (avoided) when no
 *   occurrence was recorded in it.
 * - Paused/archived habits (current flags) are excluded from every
 *   performance window: the app stores no pause/archive interval history, so
 *   past eligibility uses the current flag, exactly like existing
 *   isScheduledOn. Their transactions still count in Balance intelligence.
 * - Deleted habits have no row (completions/events cascade-delete) and so
 *   contribute nothing to performance; their transactions remain and count
 *   toward Balance totals / per-habit contributors under the stored name.
 * - Good slot succeeds when the date is in the value-aware done set
 *   (Count/Measure count only at/above target - the set the UI already
 *   builds in AppRoot). A completion on an unscheduled day earns points via
 *   the points engine but is not a success slot here.
 * - Bad slot succeeds (avoided) when eligible with NO occurrence event that
 *   day. An unrecorded day is never treated as an occurrence.
 * - Empty denominators yield null (insufficient data), never a fabricated
 *   0%. Percentages round half-up to integers. Period deltas are percentage
 *   points from exact rates, rounded.
 *
 * WINDOWS: last7=[today-6,today]; prev7=[today-13,today-7];
 * last30=[today-29,today]; prev30=[today-59,today-30]; yearly=Jan1..today;
 * allTime per habit=effectiveStart..today. Rolling equal-length windows keep
 * current-vs-previous comparisons fair.
 *
 * BAD-HABIT PROBLEM SCORE (0..100): score = round(50*A + 30*B + 20*C) where
 * A = occurrence-day rate last30 (occDays30/eligible30);
 * B = trend: d = occDays30 - occDaysPrev30; B=1 if occDaysPrev30==0 and
 * occDays30>0; B=0 if both 0; else clamp(0.5 + d/(2*max(occDaysPrev30,1)),0,1)
 * (doubling -> 1, unchanged -> 0.5, gone -> 0);
 * C = impact30 share of all bad-habit impact30 (0 when total is 0).
 * Minimum data: eligible30 >= 7 and occDays30 > 0.
 * Ties: score, then occDays30, then impact30, then name ascending.
 * impact30 = magnitude of the net points of BAD_OCCURRENCE_PENALTY and
 * MANUAL_CORRECTION transactions for the habit in last30, floored at 0.
 *
 * MINIMUM-DATA THRESHOLDS:
 * - Weekday pattern (day-scheduled good habits, all-time): >=5 slots per
 *   reported weekday; strongest/weakest need >=2 qualifying weekdays.
 * - Time-of-day pattern: stored reminder time bounds (morning <12:00,
 *   afternoon 12:00-16:59, evening >=17:00), reminder-enabled habits only,
 *   >=5 slots30 per reported band. This is reminder-time based only; the
 *   app does not record actual activity times.
 * - Best/weakest habit in a window: >=3 slots in that window.
 * - Improving/declining: >=5 slots in each of last30 and prev30;
 *   improving >= +15pp, declining <= -15pp.
 * - Maintained strong: rate30 >= 85% with >=10 slots30.
 * - Goal: raise suggestion at rate30 >= 90% with >=14 slots30; adjust
 *   suggestion at rate30 < 50% with >=14 slots30 and prev30 rate < 60%.
 *   Suggestions are optional text only; targets are NEVER auto-modified.
 * - Weekday/weekend split: >=10 slots30 on each side (good, day-scheduled).
 * - Category focus: >=10 slots30 per compared category.
 * - Forecasts: points pace needs >=5 transactions in last30; monthly
 *   completion projection needs >=14 slots in each of last30/prev30.
 * - Bad-habit worst weekday: >=3 occurrence days all-time.
 * - Repeated struggle: occDays30 >= 3 and occurrence-day rate not improving
 *   (rate30 >= ratePrev30, or no prev30 data).
 */
object IntelligenceEngine {

    data class RateWindow(val denom: Int, val success: Int) {
        val percent: Int? get() = if (denom <= 0) null else ((success * 100.0) / denom).roundToInt()
        val exact: Double? get() = if (denom <= 0) null else (success * 100.0) / denom
    }

    data class HabitPerf(
        val habitId: Long, val name: String, val isBad: Boolean,
        val window7: RateWindow, val windowPrev7: RateWindow,
        val window30: RateWindow, val windowPrev30: RateWindow,
        val allTime: RateWindow,
        val streakCurrent: Int, val streakBest: Int, val missRunCurrent: Int,
        val deltaPp30: Int?
    )

    data class BadPerf(
        val habitId: Long, val name: String,
        val eligible30: Int, val occDays30: Int, val eligiblePrev30: Int, val occDaysPrev30: Int,
        val occCount30: Int, val avoidancePercent30: Int?, val impact30: Long,
        val worstWeekday: String?, val trend: String, val score: Int, val repeatedStruggle: Boolean,
        val eligible7: Int, val occCount7: Int
    )

    data class CategoryPerf(val name: String, val window30: RateWindow, val windowPrev30: RateWindow)

    data class BalanceIntel(
        val earnedAll: Long, val lostAll: Long, val netAll: Long,
        val net7: Long, val netPrev7: Long, val net30: Long, val netPrev30: Long,
        val avgDailyNet30: Double, val txCount30: Int,
        val largestPositiveName: String?, val largestPositiveNet: Long,
        val largestNegativeName: String?, val largestNegativeNet: Long
    )

    data class Recommendation(val tag: String, val title: String, val detail: String, val action: String)

    data class InsightsReport(
        val daily: RateWindow, val last7: RateWindow, val prev7: RateWindow,
        val last30: RateWindow, val prev30: RateWindow, val yearly: RateWindow,
        val habits: List<HabitPerf>, val badHabits: List<BadPerf>,
        val categories: List<CategoryPerf>, val balanceIntel: BalanceIntel,
        val weekdayStrongest: Pair<String, Int>?, val weekdayWeakest: Pair<String, Int>?,
        val bandStrongest: Pair<String, Int>?, val bandWeakest: Pair<String, Int>?,
        val bestDay7: Pair<LocalDate, Int>?, val weakestDay7: Pair<LocalDate, Int>?,
        val forecasts: List<String>, val recommendations: List<Recommendation>,
        val streakAtRiskName: String?
    ) {
        fun hasAny(): Boolean =
            last7.denom > 0 || last30.denom > 0 || badHabits.isNotEmpty() ||
                recommendations.isNotEmpty() || forecasts.isNotEmpty()
    }

    private fun ppDelta(cur: RateWindow, prev: RateWindow): Int? {
        val c = cur.exact ?: return null
        val p = prev.exact ?: return null
        return (c - p).roundToInt()
    }

    /** Eligible slots/successes for one habit in [from, to] capped at today. */
    fun windowFor(
        habit: HabitEntity, from: LocalDate, to: LocalDate, today: LocalDate,
        done: Set<LocalDate>, skippedEpoch: Set<Long>, occByDay: Map<LocalDate, Int>
    ): RateWindow {
        if (habit.paused || habit.archived) return RateWindow(0, 0)
        val endByHabit = if (habit.endEpochDay > 0) LocalDate.ofEpochDay(habit.endEpochDay) else to
        val end = minOf(to, today, endByHabit)
        val startEff = maxOf(from, effectiveStart(habit))
        if (end.isBefore(startEff)) return RateWindow(0, 0)
        if (habit.schedule() == ScheduleType.WEEKLY) {
            val target = habit.weeklyTarget.coerceIn(1, 7)
            var denom = 0; var success = 0
            var ws = weekRange(startEff).first
            val lastWs = weekRange(end).first
            while (!ws.isAfter(lastWs)) {
                val activeStart = maxOf(ws, startEff)
                val activeEnd = minOf(ws.plusDays(6), end)
                val skipped = skippedEpoch.count { it in activeStart.toEpochDay()..activeEnd.toEpochDay() }
                val hasEligibleDay = skipped < ChronoUnit.DAYS.between(activeStart, activeEnd).toInt() + 1
                val weeklySlots = if (hasEligibleDay) (target - skipped).coerceAtLeast(0) else 0
                denom += weeklySlots
                if (weeklySlots > 0) {
                    if (habit.isGood()) {
                        var cnt = 0
                        var d = activeStart
                        while (!d.isAfter(activeEnd)) {
                            if (d.toEpochDay() !in skippedEpoch && done.contains(d)) cnt++
                            d = d.plusDays(1)
                        }
                        success += minOf(cnt, weeklySlots)
                    } else {
                        var occurred = false
                        var d = activeStart
                        while (!d.isAfter(activeEnd)) {
                            if (d.toEpochDay() !in skippedEpoch && (occByDay[d] ?: 0) > 0) occurred = true
                            d = d.plusDays(1)
                        }
                        if (!occurred) success += weeklySlots
                    }
                }
                ws = ws.plusWeeks(1)
            }
            return RateWindow(denom, success)
        }
        val days = scheduledDays(habit, startEff, end, skippedEpoch)
        if (days.isEmpty()) return RateWindow(0, 0)
        var success = 0
        for (d in days) {
            val ok = if (habit.isGood()) done.contains(d) else (occByDay[d] ?: 0) == 0
            if (ok) success++
        }
        return RateWindow(days.size, success)
    }

    private fun sumWindow(windows: List<RateWindow>): RateWindow =
        RateWindow(windows.sumOf { it.denom }, windows.sumOf { it.success })

    private fun weekdayName(d: DayOfWeek): String = when (d) {
        DayOfWeek.MONDAY -> "Monday"; DayOfWeek.TUESDAY -> "Tuesday"
        DayOfWeek.WEDNESDAY -> "Wednesday"; DayOfWeek.THURSDAY -> "Thursday"
        DayOfWeek.FRIDAY -> "Friday"; DayOfWeek.SATURDAY -> "Saturday"
        DayOfWeek.SUNDAY -> "Sunday"
    }

    /** Bad-habit avoidance streaks (mirror good streak today-pending rule). */
    fun badStreaks(habit: HabitEntity, occByDay: Map<LocalDate, Int>, today: LocalDate, skippedEpoch: Set<Long>): Streaks {
        if (habit.schedule() == ScheduleType.WEEKLY) {
            var ws = weekRange(effectiveStart(habit)).first
            val curWs = weekRange(today).first
            var best = 0; var run = 0; var runBeforeCur = 0
            while (!ws.isAfter(curWs)) {
                var occurred = false; var d = ws
                while (!d.isAfter(ws.plusDays(6))) { if ((occByDay[d] ?: 0) > 0) occurred = true; d = d.plusDays(1) }
                if (ws == curWs) runBeforeCur = run
                if (!occurred) { run++; if (run > best) best = run } else run = 0
                ws = ws.plusWeeks(1)
            }
            var occurredCur = false; var d = curWs
            while (!d.isAfter(minOf(curWs.plusDays(6), today))) { if ((occByDay[d] ?: 0) > 0) occurredCur = true; d = d.plusDays(1) }
            return Streaks(if (occurredCur) runBeforeCur else maxOf(run, runBeforeCur), best)
        }
        val days = scheduledDays(habit, effectiveStart(habit), today, skippedEpoch)
        if (days.isEmpty()) return Streaks(0, 0)
        var best = 0; var run = 0; var current = 0
        for ((idx, day) in days.withIndex()) {
            val clean = (occByDay[day] ?: 0) == 0
            if (clean) { run++; if (run > best) best = run } else run = 0
            if (idx == days.lastIndex) {
                current = if (day == today && clean) {
                    var r = 0; var i = idx - 1
                    while (i >= 0 && (occByDay[days[i]] ?: 0) == 0) { r++; i-- }
                    r
                } else run
            }
        }
        return Streaks(current, best)
    }

    private fun missRun(habit: HabitEntity, done: Set<LocalDate>, today: LocalDate, skippedEpoch: Set<Long>): Int {
        if (habit.schedule() == ScheduleType.WEEKLY) {
            val target = habit.weeklyTarget.coerceIn(1, 7)
            var ws = weekRange(today).first.minusWeeks(1)
            var run = 0
            while (!ws.isBefore(weekRange(effectiveStart(habit)).first)) {
                var cnt = 0; var d = ws
                while (!d.isAfter(ws.plusDays(6))) { if (done.contains(d)) cnt++; d = d.plusDays(1) }
                if (cnt < target) run++ else break
                ws = ws.minusWeeks(1)
            }
            return run
        }
        val days = scheduledDays(habit, effectiveStart(habit), today.minusDays(1), skippedEpoch)
        var run = 0
        for (i in days.indices.reversed()) { if (!done.contains(days[i])) run++ else break }
        return run
    }

    fun compute(
        habits: List<HabitEntity>,
        doneByHabit: Map<Long, Set<LocalDate>>,
        skippedByHabit: Map<Long, Set<LocalDate>>,
        occByHabitDay: Map<Long, Map<LocalDate, Int>>,
        transactions: List<BalanceTransactionEntity>,
        categories: List<CategoryEntity>,
        today: LocalDate
    ): InsightsReport {
        val included = habits.filter { !it.paused && !it.archived }
        fun doneOf(h: HabitEntity): Set<LocalDate> = doneByHabit[h.id] ?: emptySet()
        fun skipOf(h: HabitEntity): Set<Long> = (skippedByHabit[h.id] ?: emptySet()).map { it.toEpochDay() }.toSet()
        fun occOf(h: HabitEntity): Map<LocalDate, Int> = occByHabitDay[h.id] ?: emptyMap()
        fun win(h: HabitEntity, from: LocalDate, to: LocalDate): RateWindow =
            windowFor(h, from, to, today, doneOf(h), skipOf(h), occOf(h))

        val last7From = today.minusDays(6); val prev7From = today.minusDays(13); val prev7To = today.minusDays(7)
        val last30From = today.minusDays(29); val prev30From = today.minusDays(59); val prev30To = today.minusDays(30)
        val yearFrom = today.withDayOfYear(1)

        val perHabit = included.map { h ->
            val w7 = win(h, last7From, today); val wp7 = win(h, prev7From, prev7To)
            val w30 = win(h, last30From, today); val wp30 = win(h, prev30From, prev30To)
            val all = win(h, effectiveStart(h), today)
            val streaks = if (h.isGood()) computeStreaks(h, doneOf(h), today, skipOf(h))
                          else badStreaks(h, occOf(h), today, skipOf(h))
            HabitPerf(
                habitId = h.id, name = h.name, isBad = h.isBad(),
                window7 = w7, windowPrev7 = wp7, window30 = w30, windowPrev30 = wp30,
                allTime = all, streakCurrent = streaks.current, streakBest = streaks.best,
                missRunCurrent = if (h.isGood()) missRun(h, doneOf(h), today, skipOf(h)) else 0,
                deltaPp30 = ppDelta(w30, wp30)
            )
        }
        fun overall(from: LocalDate, to: LocalDate): RateWindow =
            sumWindow(included.map { win(it, from, to) })

        // ---- Balance intelligence (reconciles to persisted transactions) ----
        fun netBetween(from: LocalDate, to: LocalDate): Long {
            val f = from.toEpochDay(); val t = to.toEpochDay()
            return transactions.filter { it.epochDay in f..t }
                .fold(0L) { acc, tx -> BalanceLogic.saturatingAdd(acc, tx.points) }
        }
        val earnedAll = transactions.filter { it.points > 0 }.sumOf { it.points }
        val lostAll = transactions.filter { it.points < 0 }.sumOf { -it.points }
        val net30 = netBetween(last30From, today); val netPrev30 = netBetween(prev30From, prev30To)
        val net7 = netBetween(last7From, today); val netPrev7 = netBetween(prev7From, prev7To)
        val tx30Count = transactions.count { it.epochDay in last30From.toEpochDay()..today.toEpochDay() }
        val perHabitNet = mutableMapOf<Long, Long>()
        val perHabitName = mutableMapOf<Long, String>()
        transactions.forEach { tx ->
            val hid = tx.habitId ?: return@forEach
            perHabitNet[hid] = BalanceLogic.saturatingAdd(perHabitNet[hid] ?: 0L, tx.points)
            if (tx.habitName.isNotBlank()) perHabitName[hid] = tx.habitName
        }
        val habitNames = included.associate { it.id to it.name } + habits.associate { it.id to it.name }
        fun nameFor(hid: Long): String = perHabitName[hid] ?: habitNames[hid] ?: "Habit $hid"
        val posBest = perHabitNet.entries.filter { it.value > 0 }
            .sortedWith(compareByDescending<Map.Entry<Long, Long>> { it.value }.thenBy { nameFor(it.key) }).firstOrNull()
        val negBest = perHabitNet.entries.filter { it.value < 0 }
            .sortedWith(compareBy<Map.Entry<Long, Long>> { it.value }.thenBy { nameFor(it.key) }).firstOrNull()
        val balanceIntel = BalanceIntel(
            earnedAll = earnedAll, lostAll = lostAll,
            netAll = BalanceLogic.balanceFromTransactions(transactions),
            net7 = net7, netPrev7 = netPrev7, net30 = net30, netPrev30 = netPrev30,
            avgDailyNet30 = net30 / 30.0, txCount30 = tx30Count,
            largestPositiveName = posBest?.let { nameFor(it.key) }, largestPositiveNet = posBest?.value ?: 0L,
            largestNegativeName = negBest?.let { nameFor(it.key) }, largestNegativeNet = negBest?.value ?: 0L
        )

        // ---- Bad-habit analysis ----
        fun occDaysIn(h: HabitEntity, from: LocalDate, to: LocalDate): Int {
            val occ = occOf(h); val end = minOf(to, today)
            if (h.schedule() == ScheduleType.WEEKLY) {
                var cnt = 0; var ws = weekRange(maxOf(from, effectiveStart(h))).first
                val lastWs = weekRange(end).first
                while (!ws.isAfter(lastWs)) {
                    var c = 0; var d = maxOf(ws, from); val we = minOf(ws.plusDays(6), end)
                    while (!d.isAfter(we)) { c += occ[d] ?: 0; d = d.plusDays(1) }
                    if (c > 0) cnt++
                    ws = ws.plusWeeks(1)
                }
                return cnt
            }
            val days = scheduledDays(h, maxOf(from, effectiveStart(h)), end, skipOf(h)).toSet()
            return occ.entries.count { (day, c) -> c > 0 && days.contains(day) }
        }
        fun occCountIn(h: HabitEntity, from: LocalDate, to: LocalDate): Int {
            val f = maxOf(from, effectiveStart(h)).toEpochDay(); val t = minOf(to, today).toEpochDay()
            return occOf(h).entries.filter { it.key.toEpochDay() in f..t }.sumOf { it.value }
        }
        fun impactIn(h: HabitEntity, from: LocalDate, to: LocalDate): Long {
            val f = from.toEpochDay(); val t = to.toEpochDay()
            val sum = transactions.filter {
                it.habitId == h.id && it.epochDay in f..t &&
                    (it.type == "BAD_OCCURRENCE_PENALTY" || it.type == "MANUAL_CORRECTION")
            }.fold(0L) { acc, tx -> BalanceLogic.saturatingAdd(acc, tx.points) }
            return maxOf(0L, -sum)
        }
        val badRaw = included.filter { it.isBad() }.map { h ->
            val e30 = win(h, last30From, today); val ep30 = win(h, prev30From, prev30To)
            val od30 = occDaysIn(h, last30From, today); val odp30 = occDaysIn(h, prev30From, prev30To)
            val oc30 = occCountIn(h, last30From, today); val oc7 = occCountIn(h, last7From, today)
            val e7 = win(h, last7From, today)
            val impact = impactIn(h, last30From, today)
            val occByWeekday = mutableMapOf<DayOfWeek, Int>()
            occOf(h).entries.filter { it.value > 0 }.forEach { (day, _) ->
                if (!day.isAfter(today) && !day.isBefore(effectiveStart(h))) {
                    val dow = day.dayOfWeek
                    occByWeekday[dow] = (occByWeekday[dow] ?: 0) + 1
                }
            }
            val worstEntry = occByWeekday.entries.filter { it.value >= 3 }
                .sortedWith(compareByDescending<Map.Entry<DayOfWeek, Int>> { it.value }.thenBy { it.key.value }).firstOrNull()
            // Occurrence-day RATES from the windows themselves: for non-weekly
            // bad habits exact = avoided-day %, so 100-exact = occurrence-day %;
            // for weekly bad habits exact = clean-week %, same reading.
            val rateCur = e30.exact?.let { 100.0 - it }
            val ratePrev = ep30.exact?.let { 100.0 - it }
            val trend = when {
                rateCur == null -> "not enough data"
                ratePrev == null -> if (od30 > 0) "occurrences recorded" else "no occurrences"
                rateCur > ratePrev -> "worsening"
                rateCur < ratePrev -> "improving"
                else -> "steady"
            }
            val repeated = od30 >= 3 && (ratePrev == null || rateCur == null || rateCur >= ratePrev)
            Triple(h, BadPerf(
                habitId = h.id, name = h.name, eligible30 = e30.denom, occDays30 = od30,
                eligiblePrev30 = ep30.denom, occDaysPrev30 = odp30, occCount30 = oc30,
                avoidancePercent30 = e30.percent, impact30 = impact,
                worstWeekday = worstEntry?.let { weekdayName(it.key) }, trend = trend,
                score = 0, repeatedStruggle = repeated,
                eligible7 = e7.denom, occCount7 = oc7
            ), impact)
        }
        val totalImpact = badRaw.sumOf { it.third }
        val badPerf = badRaw.map { (h, p, impact) ->
            if (p.eligible30 < 7 || p.occDays30 <= 0) p.copy(score = 0)
            else {
                val a = p.occDays30.toDouble() / p.eligible30.toDouble()
                val d = p.occDays30 - p.occDaysPrev30
                val b = when {
                    p.occDaysPrev30 == 0 && p.occDays30 > 0 -> 1.0
                    p.occDays30 == 0 && p.occDaysPrev30 == 0 -> 0.0
                    else -> (0.5 + d.toDouble() / (2.0 * maxOf(p.occDaysPrev30, 1).toDouble())).coerceIn(0.0, 1.0)
                }
                val c = if (totalImpact > 0) impact.toDouble() / totalImpact.toDouble() else 0.0
                p.copy(score = (50.0 * a + 30.0 * b + 20.0 * c).roundToInt().coerceIn(0, 100))
            }
        }.filter { it.eligible30 >= 7 && it.occDays30 > 0 }
            .sortedWith(
                compareByDescending<BadPerf> { it.score }
                    .thenByDescending { it.occDays30 }
                    .thenByDescending { it.impact30 }
                    .thenBy { it.name.lowercase() }
            )

        // ---- Categories ----
        val catNames = categories.associate { it.id to it.name }
        val catPerf = included.groupBy { it.categoryId }.map { (cid, hs) ->
            val name = if (cid == 0L) "Uncategorised" else (catNames[cid] ?: "Uncategorised")
            CategoryPerf(
                name = name,
                window30 = sumWindow(hs.map { win(it, last30From, today) }),
                windowPrev30 = sumWindow(hs.map { win(it, prev30From, prev30To) })
            )
        }.filter { it.window30.denom > 0 || it.windowPrev30.denom > 0 }
            .sortedBy { it.name.lowercase() }

        // ---- Weekday pattern (good, day-scheduled, all-time) ----
        val dayGood = included.filter { it.isGood() && it.schedule() != ScheduleType.WEEKLY }
        val weekdaySlots = mutableMapOf<DayOfWeek, RateWindow>()
        for (dow in DayOfWeek.entries) {
            var denom = 0; var success = 0
            dayGood.forEach { h ->
                val days = scheduledDays(h, effectiveStart(h), today, skipOf(h)).filter { it.dayOfWeek == dow }
                denom += days.size
                success += days.count { doneOf(h).contains(it) }
            }
            weekdaySlots[dow] = RateWindow(denom, success)
        }
        val qualifyingWeekdays = weekdaySlots.entries.filter { it.value.denom >= 5 && it.value.percent != null }
        val weekdayStrongest = if (qualifyingWeekdays.size >= 2)
            qualifyingWeekdays.maxWithOrNull(compareBy<Map.Entry<DayOfWeek, RateWindow>> { it.value.percent ?: -1 }.thenByDescending { it.key.value })
                ?.let { weekdayName(it.key) to (it.value.percent ?: 0) } else null
        val weekdayWeakest = if (qualifyingWeekdays.size >= 2)
            qualifyingWeekdays.minWithOrNull(compareBy<Map.Entry<DayOfWeek, RateWindow>> { it.value.percent ?: 101 }.thenBy { it.key.value })
                ?.let { weekdayName(it.key) to (it.value.percent ?: 0) } else null

        // ---- Time-of-day bands from reminder times (good, reminder-enabled) ----
        fun bandOf(h: HabitEntity): String = when {
            h.reminderMinutes < 720 -> "mornings"
            h.reminderMinutes < 1020 -> "afternoons"
            else -> "evenings"
        }
        val bandWindows = dayGood.filter { it.reminderEnabled }.groupBy { bandOf(it) }
            .mapValues { (_, hs) -> sumWindow(hs.map { win(it, last30From, today) }) }
        val qualifyingBands = bandWindows.entries.filter { it.value.denom >= 5 && it.value.percent != null }
        val bandStrongest = if (qualifyingBands.size >= 2)
            qualifyingBands.maxByOrNull { it.value.percent ?: -1 }?.let { it.key to (it.value.percent ?: 0) } else null
        val bandWeakest = if (qualifyingBands.size >= 2)
            qualifyingBands.minByOrNull { it.value.percent ?: 101 }?.let { it.key to (it.value.percent ?: 0) } else null

        // ---- Best / weakest day in last 7 days ----
        val dayPercents = (6 downTo 0).map { i ->
            val day = today.minusDays(i.toLong())
            day to overall(day, day)
        }.filter { it.second.denom > 0 && it.second.percent != null }
        val bestDay7 = dayPercents.maxByOrNull { it.second.percent ?: -1 }?.let { it.first to (it.second.percent ?: 0) }
        val weakestDay7 = dayPercents.minByOrNull { it.second.percent ?: 101 }?.let { it.first to (it.second.percent ?: 0) }

        // ---- Forecasts (labelled estimates; suppressed on thin data) ----
        val forecasts = mutableListOf<String>()
        val overall30 = overall(last30From, today); val overallPrev30 = overall(prev30From, prev30To)
        if (balanceIntel.txCount30 >= 5) {
            val pace = balanceIntel.avgDailyNet30
            val projected = (balanceIntel.netAll + pace * 30.0).roundToInt()
            forecasts += "Balance in 30 days ≈ $projected pts at the last-30-days pace (estimate)"
            if (pace > 0) {
                val milestone = if (balanceIntel.netAll < 0) 0L else (balanceIntel.netAll / 1000L + 1L) * 1000L
                val daysNeeded = ceil((milestone - balanceIntel.netAll).toDouble() / pace).toInt()
                if (daysNeeded > 0) forecasts += "≈ $daysNeeded days to $milestone pts at the last-30-days pace (estimate)"
            }
        }
        if (overall30.denom >= 14 && overallPrev30.denom >= 14 && overall30.exact != null && overallPrev30.exact != null) {
            val proj = ((overall30.exact ?: 0.0) + ((overall30.exact ?: 0.0) - (overallPrev30.exact ?: 0.0)))
                .coerceIn(0.0, 100.0).roundToInt()
            forecasts += "Next 30 days ≈ $proj% completion if the current trend continues (estimate)"
        }

        // ---- Streak at risk: scheduled today, not done, streak >= 3 ----
        val streakAtRisk = included.filter { it.isGood() }
            .map { h -> h to computeStreaks(h, doneOf(h), today, skipOf(h)).current }
            .filter { (h, cur) ->
                cur >= 3 && isScheduledOn(h, today, skipOf(h)) && !doneOf(h).contains(today)
            }
            .maxByOrNull { it.second }?.first?.name

        // ---- Recommendations (priority order, max 3, no invented causes) ----
        val recs = mutableListOf<Recommendation>()
        val usedHabits = mutableSetOf<Long>()
        fun deltaOf(p: HabitPerf): Int? = p.deltaPp30
        val goodPerf = perHabit.filter { !it.isBad }
        // 1. Declining habit
        goodPerf.filter { (deltaOf(it) ?: 0) <= -15 && it.window30.denom >= 5 && it.windowPrev30.denom >= 5 }
            .minByOrNull { it.deltaPp30 ?: 0 }?.let { p ->
                val habit = included.first { it.id == p.habitId }
                recs += Recommendation("PROBLEM", "${p.name} is slipping",
                    "${p.window30.percent}% in the last 30 days vs ${p.windowPrev30.percent}% before (${p.deltaPp30} percentage points, ${p.window30.denom} scheduled days)",
                    "Action: try a smaller step or an easier schedule for ${habit.name}.")
                usedHabits += p.habitId
            }
        // 2. Biggest bad-habit challenge
        badPerf.firstOrNull { it.occDays30 >= 3 }?.let { b ->
            recs += Recommendation("PROBLEM", "${b.name} is your biggest bad-habit challenge",
                "${b.occDays30} occurrence days in the last 30 days · avoidance ${b.avoidancePercent30}% · ${b.impact30} pts lost" +
                    (b.worstWeekday?.let { " · most often on ${it}s" } ?: ""),
                "Action: plan what you will do instead on those days.")
        }
        // 3. Repeatedly missing a goal -> adjust suggestion
        goodPerf.firstOrNull { p ->
            p.habitId !in usedHabits && p.window30.denom >= 14 &&
                (p.window30.percent ?: 101) < 50 && (p.windowPrev30.percent ?: 0) < 60 && p.windowPrev30.denom > 0
        }?.let { p ->
            recs += Recommendation("PROBLEM", "${p.name} keeps missing its target",
                "${p.window30.percent}% over the last 30 days (prior ${p.windowPrev30.percent}%) across ${p.window30.denom} scheduled days",
                "Action: consider an easier target or schedule — only if you choose.")
            usedHabits += p.habitId
        }
        // 4. Weakest weekday
        if (weekdayStrongest != null && weekdayWeakest != null && weekdayWeakest.second <= weekdayStrongest.second - 20) {
            recs += Recommendation("PROBLEM", "${weekdayWeakest.first} is your weakest day",
                "${weekdayWeakest.second}% completion vs ${weekdayStrongest.second}% on ${weekdayStrongest.first}",
                "Action: lighten ${weekdayWeakest.first}s or set reminders for that day.")
        }
        // 5. Weekday/weekend split (good, day-scheduled, last30)
        run {
            var wdD = 0; var wdS = 0; var weD = 0; var weS = 0
            dayGood.forEach { h ->
                scheduledDays(h, maxOf(last30From, effectiveStart(h)), today, skipOf(h)).forEach { d ->
                    val done = doneOf(h).contains(d)
                    if (d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY) { weD++; if (done) weS++ }
                    else { wdD++; if (done) wdS++ }
                }
            }
            val wdPct = if (wdD > 0) ((wdS * 100.0) / wdD).roundToInt() else null
            val wePct = if (weD > 0) ((weS * 100.0) / weD).roundToInt() else null
            if (wdPct != null && wePct != null && wdD >= 10 && weD >= 10 && kotlin.math.abs(wdPct - wePct) >= 20) {
                if (wePct < wdPct) recs += Recommendation("PROBLEM", "Weekends are weaker than weekdays",
                    "Weekend $wePct% vs weekday $wdPct% in the last 30 days",
                    "Action: schedule fewer or smaller weekend targets.")
                else recs += Recommendation("PROBLEM", "Weekdays are weaker than weekends",
                    "Weekday $wdPct% vs weekend $wePct% in the last 30 days",
                    "Action: schedule fewer or smaller weekday targets.")
            }
        }
        // 6. Category focus
        run {
            val qs = catPerf.filter { it.window30.denom >= 10 && it.window30.percent != null }
            if (qs.size >= 2) {
                val strong = qs.maxByOrNull { it.window30.percent ?: -1 }
                val weak = qs.minByOrNull { it.window30.percent ?: 101 }
                if (strong != null && weak != null && (weak.window30.percent ?: 0) <= 60 &&
                    (weak.window30.percent ?: 0) <= (strong.window30.percent ?: 0) - 10) {
                    recs += Recommendation("PROBLEM", "${weak.name} needs attention",
                        "${weak.window30.percent}% this month vs ${strong.window30.percent}% for ${strong.name}",
                        "Action: focus effort on ${weak.name} first.")
                }
            }
        }
        // 7. Weakest time band (reminder-time based)
        if (bandStrongest != null && bandWeakest != null && bandWeakest.second <= bandStrongest.second - 20) {
            recs += Recommendation("PROBLEM", "Your ${bandWeakest.first} habits lag behind",
                "${bandWeakest.second}% vs ${bandStrongest.second}% for ${bandStrongest.first} (last 30 days, by reminder time)",
                "Action: move one reminder to your strongest time band.")
        }
        // 8. Improving habit
        goodPerf.filter { p ->
            p.habitId !in usedHabits && (deltaOf(p) ?: 0) >= 15 && p.window30.denom >= 5 && p.windowPrev30.denom >= 5
        }.maxByOrNull { it.deltaPp30 ?: 0 }?.let { p ->
            recs += Recommendation("IMPROVE", "${p.name} is improving",
                "${p.windowPrev30.percent}% to ${p.window30.percent}% (+${p.deltaPp30} percentage points, last 30 days)",
                "Action: keep the current routine.")
            usedHabits += p.habitId
        }
        // 9. Ready for a harder target (suggestion only; checked before the
        // generic strong-habit line because >=90% also satisfies >=85%)
        goodPerf.firstOrNull { p ->
            p.habitId !in usedHabits && (p.window30.percent ?: 0) >= 90 && p.window30.denom >= 14
        }?.let { p ->
            recs += Recommendation("IMPROVE", "${p.name} may be ready for a harder target",
                "${p.window30.percent}% over the last 30 days across ${p.window30.denom} scheduled days",
                "Action: consider raising the target or adding a day \u2014 only if you choose.")
            usedHabits += p.habitId
        }
        // 10. Consistently strong habit
        goodPerf.firstOrNull { p ->
            p.habitId !in usedHabits && (p.window30.percent ?: 0) >= 85 && p.window30.denom >= 10
        }?.let { p ->
            recs += Recommendation("IMPROVE", "${p.name} is consistently strong",
                "${p.window30.percent}% completion over ${p.window30.denom} scheduled days in the last 30 days",
                "Action: keep maintaining it.")
            usedHabits += p.habitId
        }
        return InsightsReport(
            daily = overall(today, today),
            last7 = overall(last7From, today), prev7 = overall(prev7From, prev7To),
            last30 = overall30, prev30 = overallPrev30,
            yearly = overall(yearFrom, today),
            habits = perHabit, badHabits = badPerf, categories = catPerf,
            balanceIntel = balanceIntel,
            weekdayStrongest = weekdayStrongest, weekdayWeakest = weekdayWeakest,
            bandStrongest = bandStrongest, bandWeakest = bandWeakest,
            bestDay7 = bestDay7, weakestDay7 = weakestDay7,
            forecasts = forecasts, recommendations = recs.take(3),
            streakAtRiskName = streakAtRisk
        )
    }
}
