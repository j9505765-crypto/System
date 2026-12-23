package com.system.habits

import com.system.habits.data.BalanceTransactionEntity
import com.system.habits.data.CategoryEntity
import com.system.habits.data.CompletionEntity
import com.system.habits.data.DisciplineCycleEntity
import com.system.habits.data.DisciplineFailureEntity
import com.system.habits.data.DisciplineLevelEventEntity
import com.system.habits.data.HabitEntity
import com.system.habits.data.HabitEventEntity
import com.system.habits.data.HabitType
import com.system.habits.data.RecoveryTaskEntity
import com.system.habits.data.TransactionType
import com.system.habits.ui.StatisticsAnalytics
import com.system.habits.ui.statsDateFromPicker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class StatisticsAnalyticsTest {
    private fun created(date: LocalDate) = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun sumsOnlyKnownDurationsAndSeparatesPlannedFromActual() {
        val start = LocalDate.of(2026, 12, 7)
        val habit = HabitEntity(id=1, name="Study", color=0xff000000.toInt(), createdAt=created(start), plannedMinutes=30, categoryId=2)
        val rows = listOf(
            CompletionEntity(habitId=1, epochDay=start.toEpochDay(), actualMinutes=25),
            CompletionEntity(habitId=1, epochDay=start.plusDays(2).toEpochDay(), actualMinutes=null)
        )
        val out = StatisticsAnalytics.calculate(listOf(habit), rows, emptyList(), emptyList(), listOf(CategoryEntity(id=2,name="Learning")), emptyList(), emptyList(), emptyList(), emptyList(), start.plusDays(2), StatisticsAnalytics.Period.WEEK)
        assertEquals(100, out.daily.completionPercent)
        assertEquals(30, out.daily.plannedMinutes)
        assertNull(out.daily.completedMinutes)
        assertEquals(1, out.daily.unrecordedCompleted)
        assertEquals(90, out.period.plannedMinutes)
        assertEquals(25, out.period.completedMinutes)
        assertEquals(66, out.period.completionPercent)
        assertEquals("Learning", out.categories.single().name)
        assertEquals(25, out.categories.single().completedMinutes)
        assertEquals(25, out.tasks.single().actualMinutes)
        assertTrue(!out.freeTimeAvailable)
    }

    @Test fun skippedDaysLeaveDenominatorAndEmptyPeriodsHaveNoPercent() {
        val start = LocalDate.of(2026, 12, 1)
        val habit = HabitEntity(id=1, name="Walk", color=1, createdAt=created(start), plannedMinutes=null)
        val rows = listOf(
            CompletionEntity(habitId=1, epochDay=start.toEpochDay(), status="SKIPPED"),
            CompletionEntity(habitId=1, epochDay=start.plusDays(1).toEpochDay(), status="DONE")
        )
        val out=StatisticsAnalytics.calculate(listOf(habit),rows,emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),start.plusDays(1),StatisticsAnalytics.Period.WEEK)
        assertEquals(1,out.daily.eligible)
        assertEquals(1,out.daily.completed)
        assertEquals(100,out.daily.completionPercent)
        assertNull(out.daily.plannedMinutes)
        val empty=StatisticsAnalytics.calculate(emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),start,StatisticsAnalytics.Period.MONTH)
        assertNull(empty.daily.completionPercent)
        assertNull(empty.period.completionPercent)
        assertTrue(empty.insights.isNotEmpty())
    }

    @Test fun badHabitDisciplineAndBalanceAreReadFromPersistedEvents() {
        val date=LocalDate.of(2026,12,22)
        val bad=HabitEntity(id=7,name="Soda",color=1,createdAt=created(date.minusDays(10)),habitType=HabitType.BAD.name,occurrencePenalty=4)
        val event=HabitEventEntity(id=1,habitId=7,epochDay=date.toEpochDay(),occurrenceCount=2,penaltyPoints=-8)
        val tx=listOf(
            BalanceTransactionEntity(referenceKey="gain",type=TransactionType.GOOD_COMPLETION_REWARD.name,points=12,epochDay=date.toEpochDay(),occurredAt=1),
            BalanceTransactionEntity(referenceKey="loss",type=TransactionType.DISCIPLINE_PENALTY.name,points=-8,epochDay=date.toEpochDay(),occurredAt=2)
        )
        val failure=DisciplineFailureEntity(eventId="f",habitId=7,epochDay=date.toEpochDay(),cycleId="c",active=true,recordedAt=1)
        val level=DisciplineLevelEventEntity(eventId="l",cycleId="c",level=2,triggerCount=2,triggerThreshold=2,pointsDeducted=8,occurredAt=3)
        val recovery=RecoveryTaskEntity(taskId="r",cycleId="c",taskType="STUDY",durationMinutes=30,assignedAt=1,completedAt=2)
        val cycle = DisciplineCycleEntity(cycleId="c", startedAt=1, status="ACTIVE")
        val out=StatisticsAnalytics.calculate(listOf(bad),emptyList(),listOf(event),tx,emptyList(),listOf(cycle),listOf(failure),listOf(level),listOf(recovery),date,StatisticsAnalytics.Period.WEEK)
        assertEquals(2,out.badHabits.single().occurrences)
        assertEquals(2,out.discipline.currentLevel)
        assertEquals(1,out.discipline.rollingFailures)
        assertEquals(8L,out.discipline.punishmentPoints)
        assertEquals(1,out.discipline.completedRecovery)
        assertEquals(12L,out.points.earned)
        assertEquals(8L,out.points.lost)
        assertEquals(4L,out.points.net)
        assertEquals(12L,out.points.allTimeEarned)
        assertEquals(8L,out.points.allTimeLost)
        assertEquals(4L,out.points.allTimeNet)
        assertEquals(8L,out.points.punishmentLoss)
    }
    @Test fun pausedHabitsAndBadHabitsDoNotInflateScheduledTaskCompletion() {
        val date = LocalDate.of(2026, 12, 22)
        val created = created(date.minusDays(10))
        val paused = HabitEntity(id=1,name="Paused",color=1,createdAt=created,paused=true)
        val bad = HabitEntity(id=2,name="Avoid",color=1,createdAt=created,habitType=HabitType.BAD.name)
        val good = HabitEntity(id=3,name="Read",color=1,createdAt=created)
        val rows = listOf(CompletionEntity(habitId=3,epochDay=date.toEpochDay()))
        val out = StatisticsAnalytics.calculate(listOf(paused,bad,good),rows,emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),date,StatisticsAnalytics.Period.WEEK)
        assertEquals(1,out.daily.eligible)
        assertEquals(1,out.daily.completed)
        assertEquals(100,out.daily.completionPercent)
        assertEquals(listOf("Read"),out.tasks.map { it.name })
    }

    @Test fun badHabitAvoidanceUsesOnlyScheduledRecordedPeriods() {
        val date=LocalDate.of(2026,12,22)
        val bad=HabitEntity(id=2,name="Soda",color=1,createdAt=created(date.minusDays(2)),habitType=HabitType.BAD.name)
        val event=HabitEventEntity(id=1,habitId=2,epochDay=date.minusDays(1).toEpochDay(),occurrenceCount=1)
        val out=StatisticsAnalytics.calculate(listOf(bad),emptyList(),listOf(event),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),date,StatisticsAnalytics.Period.WEEK)
        assertEquals(50,out.badHabits.single().avoidancePercent)
    }

    @Test fun weeklyComparisonUsesMatchingWeekdaysFromPreviousWeek() {
        val selected=LocalDate.of(2026,12,22)
        val habit=HabitEntity(id=1,name="Read",color=1,createdAt=created(selected.minusDays(30)))
        val rows=listOf(
            CompletionEntity(habitId=1,epochDay=selected.minusDays(1).toEpochDay()),
            CompletionEntity(habitId=1,epochDay=selected.toEpochDay())
        )
        val out=StatisticsAnalytics.calculate(listOf(habit),rows,emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),selected,StatisticsAnalytics.Period.WEEK)
        assertEquals(100,out.period.completionPercent)
        assertEquals(0,out.period.previousCompletionPercent)
        assertEquals(100,out.period.completionPointChange)
    }


    @Test fun monthlyAndYearlyTrendsExposeAverageBestDayAndTimeShares() {
        val start = LocalDate.of(2026, 12, 20)
        val selected = LocalDate.of(2026, 12, 22)
        val first = HabitEntity(id=1,name="Study",color=1,createdAt=created(start),plannedMinutes=30,categoryId=1)
        val second = HabitEntity(id=2,name="Work",color=1,createdAt=created(start),plannedMinutes=60,categoryId=2)
        val completions = listOf(
            CompletionEntity(habitId=1,epochDay=start.toEpochDay(),actualMinutes=20),
            CompletionEntity(habitId=2,epochDay=start.toEpochDay(),actualMinutes=50),
            CompletionEntity(habitId=2,epochDay=start.plusDays(1).toEpochDay(),actualMinutes=40),
            CompletionEntity(habitId=1,epochDay=selected.toEpochDay(),actualMinutes=25)
        )
        val categories=listOf(CategoryEntity(id=1,name="Learning"),CategoryEntity(id=2,name="Work"))
        val month=StatisticsAnalytics.calculate(listOf(first,second),completions,emptyList(),emptyList(),categories,emptyList(),emptyList(),emptyList(),emptyList(),selected,StatisticsAnalytics.Period.MONTH)
        assertEquals(4,month.period.completed)
        assertEquals(6,month.period.eligible)
        assertEquals(66,month.period.completionPercent)
        assertEquals(66,month.period.averageDailyCompletionPercent)
        assertEquals(start to 100,month.period.bestCompletionDay)
        assertEquals(start.plusDays(1) to 50,month.period.lowestCompletionDay)
        assertEquals(270,month.period.plannedMinutes)
        assertEquals(135,month.period.completedMinutes)
        assertEquals(33,month.categories.single { it.categoryId==1L }.plannedTimeSharePercent)
        assertEquals(66,month.categories.single { it.categoryId==2L }.plannedTimeSharePercent)
        val year=StatisticsAnalytics.calculate(listOf(first,second),completions,emptyList(),emptyList(),categories,emptyList(),emptyList(),emptyList(),emptyList(),selected,StatisticsAnalytics.Period.YEAR)
        assertEquals(12,year.trend.size)
        assertEquals(66,year.trend.last().completionPercent)
        assertEquals(135,year.period.completedMinutes)
    }

    @Test fun badHabitTotalsIncludeAllActiveBadRecordsNotOnlyTopThree() {
        val selected=LocalDate.of(2026,12,22)
        val start=selected.minusDays(9)
        val bads=(1L..4L).map { id -> HabitEntity(id=id,name="Bad $id",color=1,createdAt=created(start),habitType=HabitType.BAD.name,occurrencePenalty=id) }
        val paused=HabitEntity(id=5,name="Paused bad",color=1,createdAt=created(start),habitType=HabitType.BAD.name,paused=true)
        val good=HabitEntity(id=6,name="Good",color=1,createdAt=created(start))
        val events=bads.mapIndexed { i,h -> HabitEventEntity(id=i.toLong()+1,habitId=h.id,epochDay=selected.toEpochDay(),occurrenceCount=i+1) } +
            listOf(HabitEventEntity(id=8,habitId=paused.id,epochDay=selected.toEpochDay(),occurrenceCount=50),HabitEventEntity(id=9,habitId=good.id,epochDay=selected.toEpochDay(),occurrenceCount=70))
        val out=StatisticsAnalytics.calculate(bads+paused+good,emptyList(),events,emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),selected,StatisticsAnalytics.Period.WEEK)
        assertEquals(10,out.badHabitOccurrences)
        assertEquals(10,out.badHabitOccurrences7)
        assertEquals(10,out.badHabitOccurrencesMonth)
        assertEquals(3,out.badHabits.size)
        assertTrue(out.badHabits.none { it.name=="Paused bad" || it.name=="Good" })
    }

    @Test fun completedRowsRespectHabitEndDateAndPickerUtcCalendarDay() {
        val selected=LocalDate.of(2026,12,22)
        val habit=HabitEntity(id=1,name="Short run",color=1,createdAt=created(selected.minusDays(5)),endEpochDay=selected.minusDays(1).toEpochDay(),plannedMinutes=20)
        val rows=listOf(CompletionEntity(habitId=1,epochDay=selected.minusDays(1).toEpochDay(),actualMinutes=15),CompletionEntity(habitId=1,epochDay=selected.toEpochDay(),actualMinutes=10))
        val out=StatisticsAnalytics.calculate(listOf(habit),rows,emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),emptyList(),selected,StatisticsAnalytics.Period.WEEK)
        assertEquals(1,out.period.eligible)
        assertEquals(15,out.period.completedMinutes)
        assertEquals(0,out.daily.eligible)
        val pickerDay=LocalDate.of(2026,12,22)
        assertEquals(pickerDay,statsDateFromPicker(pickerDay.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()))
    }

}
