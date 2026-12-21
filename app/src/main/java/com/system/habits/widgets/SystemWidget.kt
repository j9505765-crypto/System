package com.system.habits.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.system.habits.MainActivity
import com.system.habits.R
import com.system.habits.SystemApplication
import com.system.habits.ui.BalanceLogic
import com.system.habits.ui.isScheduledOn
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
            val doneDays = completions.filter { !it.isSkipped() }.groupBy({ it.habitId }, { LocalDate.ofEpochDay(it.epochDay) }).mapValues { it.value.toSet() }
            val due = habits.filter { isScheduledOn(it, today) }
            val done = due.count { (doneDays[it.id] ?: emptySet()).contains(today) }
            val pct = if (due.isEmpty()) 0 else ((done * 100.0) / due.size).toInt()
            val lines = due.take(6).joinToString("\n") { habit ->
                val mark = if ((doneDays[habit.id] ?: emptySet()).contains(today)) "✓" else "○"
                "$mark ${habit.name}"
            }.ifEmpty { "No habits due today" }
            val prefs = context.applicationContext.getSharedPreferences("system_widget", Context.MODE_PRIVATE)
            prefs.edit()
                .putInt("pct", pct)
                .putInt("due", due.size)
                .putInt("done", done)
                .putLong("balance", authoritativeBalance)
                .putString("list", lines)
                .apply()
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, SystemWidgetProvider::class.java))
            ids.forEach { id -> SystemWidgetProvider.updateWidget(context, manager, id) }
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
        if (intent.action == ACTION_QUICK_COMPLETE) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val app = context.applicationContext as SystemApplication
                    val repo = app.repository
                    val today = LocalDate.now()
                    val habits = repo.habitsFlow.first().filter { !it.archived && !it.paused }
                    val completions = repo.completionsFlow.first().filter { !it.isSkipped() }
                    val doneDays = completions.groupBy({ it.habitId }, { LocalDate.ofEpochDay(it.epochDay) }).mapValues { it.value.toSet() }
                    val next = habits.firstOrNull { habit ->
                        isScheduledOn(habit, today) && !(doneDays[habit.id] ?: emptySet()).contains(today)
                    }
                    if (next != null) repo.setCompleted(next.id, today, true)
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

        fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_system)
            val prefs = context.applicationContext.getSharedPreferences("system_widget", Context.MODE_PRIVATE)
            val pct = prefs.getInt("pct", 0)
            val done = prefs.getInt("done", 0)
            val due = prefs.getInt("due", 0)
            views.setTextViewText(R.id.widget_progress, "Today: $done/$due · $pct%")
            views.setTextViewText(R.id.widget_balance, "Balance: ${BalanceLogic.formatPoints(prefs.getLong("balance", 0L))} points")
            views.setTextViewText(R.id.widget_list, prefs.getString("list", "No habits due today") ?: "No habits due today")
            val openIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val openPending = PendingIntent.getActivity(
                context, widgetId * 10 + 1, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPending)
            views.setOnClickPendingIntent(R.id.widget_title, openPending)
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
