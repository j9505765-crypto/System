package com.system.habits.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.system.habits.R
import com.system.habits.SystemApplication
import com.system.habits.data.FinanceLogic
import com.system.habits.ui.BalanceLogic
import com.system.habits.ui.isScheduledOn
import com.system.habits.ui.overallStats
import com.system.habits.ui.weekRange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

object WidgetUpdater {
    suspend fun updateAll(context: Context) {
        try {
            val app = context.applicationContext as? SystemApplication ?: return
            val repo = app.repository
            repo.ensureInitialized()
            val habits = repo.habitsFlow.first().filter { !it.archived && !it.paused }
            val completions = repo.completionsFlow.first()
            val transactions = repo.transactionsFlow.first()
            val authoritativeBalance = BalanceLogic.balanceFromTransactions(transactions)
            val today = LocalDate.now()
            val todayEpoch = today.toEpochDay()
            val doneDays = completions.filter { !it.isSkipped() }
                .groupBy({ it.habitId }, { LocalDate.ofEpochDay(it.epochDay) })
                .mapValues { it.value.toSet() }
            val due = habits.filter { isScheduledOn(it, today) }
            val done = due.count { (doneDays[it.id] ?: emptySet()).contains(today) }
            val pct = WidgetData.progressPercent(done, due.size)
            val lines = due.take(6).joinToString("\n") { habit ->
                val isDone = (doneDays[habit.id] ?: emptySet()).contains(today)
                WidgetData.todaySlotText(habit.name, isDone)
            }.ifEmpty { "No habits due today" }

            // This-week completion: scheduled vs completed Mon..today, existing rules.
            val weekStart = weekRange(today).first
            var weekDue = 0; var weekDone = 0
            var day = weekStart
            while (!day.isAfter(today)) {
                habits.forEach { habit ->
                    if (isScheduledOn(habit, day)) {
                        weekDue++
                        if ((doneDays[habit.id] ?: emptySet()).contains(day)) weekDone++
                    }
                }
                day = day.plusDays(1)
            }
            val weekPct = WidgetData.progressPercent(weekDone, weekDue)
            // Streaks use the Statistics engine: overallStats current/best are the
            // max, across habits, of computeStreaks (scheduled-day / weekly-target runs).
            val stats = overallStats(habits, doneDays, today)

            // Finance snapshot (same Room tables as the Finance screens).
            val financeAccounts = repo.financeAccountsOnce().sortedBy { it.sortOrder }
            val financeTransactions = repo.financeTransactionsOnce()
            val hideBalances = repo.prefs.current().financeHideWidgetBalances
            val finTotal = FinanceLogic.totalBalance(financeAccounts, financeTransactions)
            val finToday = FinanceLogic.todaySummary(financeTransactions, today)

            val prefs = context.applicationContext.getSharedPreferences("system_widget", Context.MODE_PRIVATE)
            val edit = prefs.edit()
                .putInt("pct", pct)
                .putInt("due", due.size)
                .putInt("done", done)
                .putInt("week_pct", weekPct)
                .putInt("streak_current", stats.currentStreak)
                .putInt("streak_best", stats.bestStreak)
                .putLong("balance", authoritativeBalance)
                .putLong("earned_today", WidgetData.earnedOn(transactions, todayEpoch))
                .putLong("lost_today", WidgetData.lostOn(transactions, todayEpoch))
                .putString("list", lines)
                .putBoolean("fin_hide", hideBalances)
                .putLong("fin_total", finTotal)
                .putLong("fin_today_in", finToday.incomePaise)
                .putLong("fin_today_out", finToday.expensePaise)
                .putLong("fin_today_net", finToday.netPaise)
            due.take(5).forEachIndexed { index, habit ->
                val n = index + 1
                edit.putLong("slot_${n}_id", habit.id)
                    .putString("slot_${n}_name", habit.name)
                    .putBoolean("slot_${n}_done", (doneDays[habit.id] ?: emptySet()).contains(today))
            }
            for (n in due.take(5).size + 1..5) {
                edit.remove("slot_${n}_id").remove("slot_${n}_name").remove("slot_${n}_done")
            }
            financeAccounts.forEach { account ->
                edit.putString("fin_name_${account.id}", account.name)
                    .putLong("fin_bal_${account.id}", FinanceLogic.balanceFor(account.id, financeAccounts, financeTransactions))
                    .putString(
                        "fin_recent_${account.id}",
                        WidgetData.financeRecentLines(account.id, financeTransactions, hideBalances, 3).joinToString("\n").ifEmpty { "No recent activity" }
                    )
            }
            edit.apply()

            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, SystemWidgetProvider::class.java))
                .forEach { SystemWidgetProvider.updateWidget(context, manager, it) }
            manager.getAppWidgetIds(ComponentName(context, HabitProgressWidgetProvider::class.java))
                .forEach { HabitProgressWidgetProvider.updateWidget(context, manager, it) }
            manager.getAppWidgetIds(ComponentName(context, HabitBalanceWidgetProvider::class.java))
                .forEach { HabitBalanceWidgetProvider.updateWidget(context, manager, it) }
            manager.getAppWidgetIds(ComponentName(context, FinanceTotalWidgetProvider::class.java))
                .forEach { FinanceTotalWidgetProvider.updateWidget(context, manager, it) }
            manager.getAppWidgetIds(ComponentName(context, DailyFinanceWidgetProvider::class.java))
                .forEach { DailyFinanceWidgetProvider.updateWidget(context, manager, it) }
            manager.getAppWidgetIds(ComponentName(context, FinanceAccountWidgetProvider::class.java))
                .forEach { FinanceAccountWidgetProvider.updateWidget(context, manager, it) }
        } catch (_: Exception) {
        }
    }

    fun updateAllAsync(context: Context) {
        CoroutineScope(Dispatchers.IO).launch { updateAll(context.applicationContext) }
    }
}

class SystemWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { updateWidget(context, appWidgetManager, it) }
        WidgetUpdater.updateAllAsync(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_QUICK_COMPLETE || intent.action == ACTION_QUICK_COMPLETE_HABIT) {
            val requestedHabitId = intent.getLongExtra(EXTRA_HABIT_ID, -1L)
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val app = context.applicationContext as SystemApplication
                    val repo = app.repository
                    val today = LocalDate.now()
                    val habits = repo.habitsFlow.first().filter { !it.archived && !it.paused }
                    val completions = repo.completionsFlow.first().filter { !it.isSkipped() }
                    val doneDays = completions.groupBy({ it.habitId }, { LocalDate.ofEpochDay(it.epochDay) }).mapValues { it.value.toSet() }
                    fun isDone(habitId: Long) = (doneDays[habitId] ?: emptySet()).contains(today)
                    if (intent.action == ACTION_QUICK_COMPLETE_HABIT && requestedHabitId > 0) {
                        // Persist through the same repository path as the app, which
                        // rewards exactly once per completion cycle. Already-done
                        // habits are skipped here as well, so a repeated tap can
                        // never duplicate a reward.
                        if (!isDone(requestedHabitId) && habits.any { it.id == requestedHabitId && isScheduledOn(it, today) }) {
                            repo.setCompleted(requestedHabitId, today, true)
                        }
                    } else {
                        val next = habits.firstOrNull { habit -> isScheduledOn(habit, today) && !isDone(habit.id) }
                        if (next != null) repo.setCompleted(next.id, today, true)
                    }
                    WidgetUpdater.updateAll(context)
                } catch (_: Exception) {
                } finally {
                    pending.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_QUICK_COMPLETE = "com.system.habits.QUICK_COMPLETE"
        const val ACTION_QUICK_COMPLETE_HABIT = "com.system.habits.QUICK_COMPLETE_HABIT"
        const val EXTRA_HABIT_ID = "habit_id"

        private val slotRowIds = listOf(R.id.slot_row_1, R.id.slot_row_2, R.id.slot_row_3, R.id.slot_row_4, R.id.slot_row_5)
        private val slotTextIds = listOf(R.id.slot_1_text, R.id.slot_2_text, R.id.slot_3_text, R.id.slot_4_text, R.id.slot_5_text)
        private val slotDoneIds = listOf(R.id.slot_1_done, R.id.slot_2_done, R.id.slot_3_done, R.id.slot_4_done, R.id.slot_5_done)

        fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_system)
            val prefs = context.applicationContext.getSharedPreferences("system_widget", Context.MODE_PRIVATE)
            val pct = prefs.getInt("pct", 0)
            val done = prefs.getInt("done", 0)
            val due = prefs.getInt("due", 0)
            views.setTextViewText(R.id.widget_progress, "Today: $done/$due · $pct%")
            views.setTextViewText(R.id.widget_balance, "Balance: ${BalanceLogic.formatPoints(prefs.getLong("balance", 0L))} points")
            views.setTextViewText(R.id.widget_list, prefs.getString("list", "No habits due today") ?: "No habits due today")

            val small = bucketFor(manager, widgetId) == "small"
            slotRowIds.forEachIndexed { index, rowId ->
                val n = index + 1
                val habitId = prefs.getLong("slot_${n}_id", -1L)
                val hasSlot = habitId > 0 && !prefs.getString("slot_${n}_name", null).isNullOrBlank()
                if (!hasSlot) {
                    views.setViewVisibility(rowId, View.GONE)
                } else {
                    // Small sizes show the first two habits only; no overlap/clipping.
                    views.setViewVisibility(rowId, if (small && n > 2) View.GONE else View.VISIBLE)
                    val isDone = prefs.getBoolean("slot_${n}_done", false)
                    views.setTextViewText(slotTextIds[index], WidgetData.todaySlotText(prefs.getString("slot_${n}_name", "") ?: "", isDone))
                    views.setTextColor(slotDoneIds[index], if (isDone) 0xFF4ADE80.toInt() else 0xFFFFFFFF.toInt())
                    val quickIntent = Intent(context, SystemWidgetProvider::class.java).apply {
                        action = ACTION_QUICK_COMPLETE_HABIT
                        putExtra(EXTRA_HABIT_ID, habitId)
                    }
                    val quickPending = PendingIntent.getBroadcast(
                        context, widgetId * 100 + n, quickIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(slotDoneIds[index], quickPending)
                }
            }

            val openPending = openPending(context, widgetId * 10 + 1, "habits_today")
            views.setOnClickPendingIntent(R.id.widget_root, openPending)
            views.setOnClickPendingIntent(R.id.widget_title, openPending)
            views.setOnClickPendingIntent(R.id.widget_progress, openPending)
            views.setOnClickPendingIntent(R.id.widget_list, openPending)
            val quickIntent = Intent(context, SystemWidgetProvider::class.java).apply { action = ACTION_QUICK_COMPLETE }
            val quickPending = PendingIntent.getBroadcast(
                context, widgetId * 10 + 2, quickIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_complete, quickPending)
            manager.updateAppWidget(widgetId, views)
        }
    }
}
