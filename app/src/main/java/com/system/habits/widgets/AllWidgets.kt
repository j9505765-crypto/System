package com.system.habits.widgets

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.RemoteViews
import com.system.habits.MainActivity
import com.system.habits.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

internal fun widgetPrefs(context: Context) =
    context.applicationContext.getSharedPreferences("system_widget", Context.MODE_PRIVATE)

internal fun financeAccountPrefs(context: Context) =
    context.applicationContext.getSharedPreferences("finance_account_widgets", Context.MODE_PRIVATE)

internal fun openDestinationIntent(context: Context, destination: String, accountId: String? = null): Intent =
    Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        putExtra(MainActivity.EXTRA_DESTINATION, destination)
        if (accountId != null) putExtra(MainActivity.EXTRA_ACCOUNT_ID, accountId)
    }

internal fun openPending(context: Context, requestCode: Int, destination: String, accountId: String? = null): PendingIntent =
    PendingIntent.getActivity(
        context, requestCode, openDestinationIntent(context, destination, accountId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

internal fun bucketFor(manager: AppWidgetManager, widgetId: Int): String {
    val options: Bundle = manager.getAppWidgetOptions(widgetId)
    val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
    val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
    return WidgetData.sizeBucket(w, h)
}

internal fun refreshAsync(context: Context, provider: AppWidgetProvider) {
    @Suppress("DEPRECATION")
    val pending = provider.goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try { WidgetUpdater.updateAll(context.applicationContext) } catch (_: Exception) {
        } finally { pending.finish() }
    }
}

class HabitProgressWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { updateWidget(context, mgr, it) }
        refreshAsync(context, this)
    }
    companion object {
        fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_habit_progress)
            val p = widgetPrefs(context)
            views.setTextViewText(R.id.wp_today, "Today: ${p.getInt("done", 0)}/${p.getInt("due", 0)} · ${p.getInt("pct", 0)}%")
            views.setTextViewText(R.id.wp_week, "This week: ${p.getInt("week_pct", 0)}%")
            views.setTextViewText(R.id.wp_streak, "Best current habit streak: ${p.getInt("streak_current", 0)} days")
            views.setTextViewText(R.id.wp_best, "Best streak: ${p.getInt("streak_best", 0)} days")
            views.setViewVisibility(R.id.wp_best, if (bucketFor(manager, widgetId) == "small") View.GONE else View.VISIBLE)
            val intent = openPending(context, widgetId * 31 + 1, "habit_progress")
            views.setOnClickPendingIntent(R.id.wp_root, intent)
            views.setOnClickPendingIntent(R.id.wp_title, intent)
            manager.updateAppWidget(widgetId, views)
        }
    }
}

class HabitBalanceWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { updateWidget(context, mgr, it) }
        refreshAsync(context, this)
    }
    companion object {
        fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_habit_balance)
            val p = widgetPrefs(context)
            val balance = p.getLong("balance", 0L)
            views.setTextViewText(R.id.wb_balance, "${com.system.habits.ui.BalanceLogic.formatPoints(balance)} points")
            views.setTextViewText(R.id.wb_earned, "Earned today: +${com.system.habits.ui.BalanceLogic.formatPoints(p.getLong("earned_today", 0L))}")
            views.setTextViewText(R.id.wb_lost, "Lost today: ${com.system.habits.ui.BalanceLogic.formatPoints(p.getLong("lost_today", 0L))}")
            views.setViewVisibility(R.id.wb_hint, if (bucketFor(manager, widgetId) == "small") View.GONE else View.VISIBLE)
            val intent = openPending(context, widgetId * 37 + 1, "habit_balance")
            views.setOnClickPendingIntent(R.id.wb_root, intent)
            views.setOnClickPendingIntent(R.id.wb_balance, intent)
            manager.updateAppWidget(widgetId, views)
        }
    }
}

class FinanceTotalWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { updateWidget(context, mgr, it) }
        refreshAsync(context, this)
    }
    companion object {
        fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_finance_total)
            val p = widgetPrefs(context)
            val hide = p.getBoolean("fin_hide", false)
            val names = listOf("bank1", "bank2", "fampay", "cash")
            val defaultNames = listOf("Bank Account 1", "Bank Account 2", "FamPay", "Cash")
            val idsRes = listOf(R.id.ft_bank1, R.id.ft_bank2, R.id.ft_fampay, R.id.ft_cash)
            views.setTextViewText(R.id.ft_total, WidgetData.masked(p.getLong("fin_total", 0L), hide))
            for (i in names.indices) {
                val id = names[i]
                val viewId = idsRes[i]
                val defName = defaultNames[i]
                val name = p.getString("fin_name_$id", defName) ?: defName
                views.setTextViewText(viewId, "$name: ${WidgetData.masked(p.getLong("fin_bal_$id", 0L), hide)}")
            }
            val small = bucketFor(manager, widgetId) == "small"
            views.setViewVisibility(R.id.ft_fampay, if (small) View.GONE else View.VISIBLE)
            views.setViewVisibility(R.id.ft_cash, if (small) View.GONE else View.VISIBLE)
            val intent = openPending(context, widgetId * 41 + 1, "finance_dashboard")
            views.setOnClickPendingIntent(R.id.ft_root, intent)
            views.setOnClickPendingIntent(R.id.ft_total, intent)
            manager.updateAppWidget(widgetId, views)
        }
    }
}

class DailyFinanceWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { updateWidget(context, mgr, it) }
        refreshAsync(context, this)
    }
    companion object {
        fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_finance_daily)
            val p = widgetPrefs(context)
            val hide = p.getBoolean("fin_hide", false)
            views.setTextViewText(R.id.fd_in, "In: ${WidgetData.masked(p.getLong("fin_today_in", 0L), hide)}")
            views.setTextViewText(R.id.fd_out, "Out: ${WidgetData.masked(p.getLong("fin_today_out", 0L), hide)}")
            views.setTextViewText(R.id.fd_net, "Net: ${WidgetData.maskedSigned(p.getLong("fin_today_net", 0L), hide)}")
            views.setOnClickPendingIntent(R.id.fd_root, openPending(context, widgetId * 43 + 1, "finance_dashboard"))
            views.setOnClickPendingIntent(R.id.fd_add_expense, openPending(context, widgetId * 43 + 2, "finance_add_expense"))
            views.setOnClickPendingIntent(R.id.fd_add_income, openPending(context, widgetId * 43 + 3, "finance_add_income"))
            manager.updateAppWidget(widgetId, views)
        }
    }
}

class FinanceAccountWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { updateWidget(context, mgr, it) }
        refreshAsync(context, this)
    }
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val prefs = financeAccountPrefs(context)
        prefs.edit().apply {
            appWidgetIds.forEach { remove(WidgetData.accountKey(it)) }
        }.apply()
        super.onDeleted(context, appWidgetIds)
    }
    companion object {
        fun selectedAccountId(context: Context, widgetId: Int): String =
            financeAccountPrefs(context).getString(WidgetData.accountKey(widgetId), "bank1") ?: "bank1"

        fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_finance_account)
            val p = widgetPrefs(context)
            val hide = p.getBoolean("fin_hide", false)
            val accountId = selectedAccountId(context, widgetId).takeIf { it in listOf("bank1", "bank2", "fampay", "cash") } ?: "bank1"
            val defaultName = when (accountId) { "bank2" -> "Bank Account 2"; "fampay" -> "FamPay"; "cash" -> "Cash"; else -> "Bank Account 1" }
            val name = p.getString("fin_name_$accountId", defaultName) ?: defaultName
            views.setTextViewText(R.id.fa_name, name)
            views.setTextViewText(R.id.fa_balance, WidgetData.masked(p.getLong("fin_bal_$accountId", 0L), hide))
            views.setTextViewText(R.id.fa_recent, p.getString("fin_recent_$accountId", "No recent activity") ?: "No recent activity")
            views.setViewVisibility(R.id.fa_recent, if (bucketFor(manager, widgetId) == "small") View.GONE else View.VISIBLE)
            val intent = openPending(context, widgetId * 47 + 1, "finance_account", accountId)
            views.setOnClickPendingIntent(R.id.fa_root, intent)
            views.setOnClickPendingIntent(R.id.fa_name, intent)
            views.setOnClickPendingIntent(R.id.fa_balance, intent)
            manager.updateAppWidget(widgetId, views)
        }
    }
}

class FinanceAccountWidgetConfigureActivity : Activity() {
    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)
        setContentView(R.layout.widget_account_configure)
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }

        fun choose(accountId: String) {
            financeAccountPrefs(this).edit().putString(WidgetData.accountKey(appWidgetId), accountId).apply()
            val manager = AppWidgetManager.getInstance(this)
            val ids = manager.getAppWidgetIds(ComponentName(this, FinanceAccountWidgetProvider::class.java))
            ids.forEach { FinanceAccountWidgetProvider.updateWidget(this, manager, it) }
            // Refresh data too, in case the snapshot is stale.
            WidgetUpdater.updateAllAsync(applicationContext)
            val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            setResult(Activity.RESULT_OK, result)
            finish()
        }

        findViewById<Button>(R.id.cfg_bank1).setOnClickListener { choose("bank1") }
        findViewById<Button>(R.id.cfg_bank2).setOnClickListener { choose("bank2") }
        findViewById<Button>(R.id.cfg_fampay).setOnClickListener { choose("fampay") }
        findViewById<Button>(R.id.cfg_cash).setOnClickListener { choose("cash") }
    }
}
