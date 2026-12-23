package com.system.habits.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK, BLACK }

enum class DashboardLayout { CLASSIC, COMPACT, SPLIT }
enum class CardDensity { COMFORTABLE, COMPACT }
enum class DefaultSorting { MANUAL, NAME, PROGRESS, STREAK }

/** Home layout, mirroring the three view modes in the reference screenshots:
 * WIDE = full-width cards with a big check button + dense history grid,
 * TABLE = last-5-days table, MONTH = month-grid cards. */
enum class HomeViewMode { WIDE, TABLE, MONTH }

data class AppPrefs(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentColor: Int = 0xFF2DD4BF.toInt(),
    val cardDensity: CardDensity = CardDensity.COMFORTABLE,
    val defaultSorting: DefaultSorting = DefaultSorting.MANUAL,
    val notificationsEnabled: Boolean = true,
    val seeded: Boolean = false,
    val dashboardLayout: DashboardLayout = DashboardLayout.CLASSIC,
    val dashboardOrder: String = "today,balance,progress",
    val showTodayCard: Boolean = true,
    val showBalanceCard: Boolean = true,
    val showProgressCard: Boolean = true,
    val graceDays: Int = 0,
    val homeViewMode: HomeViewMode = HomeViewMode.MONTH,
    val sampleDataLoaded: Boolean = false,
    val onboardingSeen: Boolean = false,
    val financeSetupDone: Boolean = false,
    val financeHideWidgetBalances: Boolean = false
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "system_prefs")

class PrefsRepository(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.dataStore)

    val prefs: Flow<AppPrefs> = store.data.map { p ->
        AppPrefs(
            themeMode = runCatching { ThemeMode.valueOf(p[THEME] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            accentColor = (p[ACCENT] ?: 0xFF2DD4BF).toInt(),
            cardDensity = runCatching { CardDensity.valueOf(p[DENSITY] ?: "COMFORTABLE") }.getOrDefault(CardDensity.COMFORTABLE),
            defaultSorting = runCatching { DefaultSorting.valueOf(p[SORTING] ?: "MANUAL") }.getOrDefault(DefaultSorting.MANUAL),
            notificationsEnabled = p[NOTIFICATIONS] ?: true,
            seeded = p[SEEDED] ?: false,
            dashboardLayout = runCatching { DashboardLayout.valueOf(p[DASH_LAYOUT] ?: "CLASSIC") }.getOrDefault(DashboardLayout.CLASSIC),
            dashboardOrder = p[DASH_ORDER] ?: "today,balance,progress",
            showTodayCard = p[SHOW_TODAY] ?: true,
            showBalanceCard = p[SHOW_BALANCE_CARD] ?: true,
            showProgressCard = p[SHOW_PROGRESS_CARD] ?: true,
            graceDays = (p[GRACE_DAYS] ?: 0).coerceIn(0, 30),
            homeViewMode = runCatching { HomeViewMode.valueOf(p[HOME_VIEW] ?: "MONTH") }.getOrDefault(HomeViewMode.MONTH),
            sampleDataLoaded = p[SAMPLE_DATA_LOADED] ?: false,
            onboardingSeen = p[ONBOARDING_SEEN] ?: false,
            financeSetupDone = p[FINANCE_SETUP_DONE] ?: false,
            financeHideWidgetBalances = p[FINANCE_HIDE_WIDGET_BALANCES] ?: false
        )
    }

    suspend fun current(): AppPrefs = prefs.first()

    suspend fun setThemeMode(mode: ThemeMode) { store.edit { it[THEME] = mode.name } }
    suspend fun setAccentColor(argb: Int) { store.edit { it[ACCENT] = argb.toLong() } }
    suspend fun setCardDensity(density: CardDensity) { store.edit { it[DENSITY] = density.name } }
    suspend fun setDefaultSorting(sorting: DefaultSorting) { store.edit { it[SORTING] = sorting.name } }
    suspend fun setNotificationsEnabled(enabled: Boolean) { store.edit { it[NOTIFICATIONS] = enabled } }
    suspend fun markSeeded() { store.edit { it[SEEDED] = true } }
    suspend fun markSampleDataLoaded() { store.edit { it[SAMPLE_DATA_LOADED] = true } }
    suspend fun markOnboardingSeen() { store.edit { it[ONBOARDING_SEEN] = true } }
    suspend fun markFinanceSetupDone() { store.edit { it[FINANCE_SETUP_DONE] = true } }
    suspend fun setFinanceSetupDone(done: Boolean) { store.edit { it[FINANCE_SETUP_DONE] = done } }
    suspend fun setFinanceHideWidgetBalances(hidden: Boolean) { store.edit { it[FINANCE_HIDE_WIDGET_BALANCES] = hidden } }
    suspend fun setDashboardLayout(layout: DashboardLayout) { store.edit { it[DASH_LAYOUT] = layout.name } }
    suspend fun setDashboardOrder(order: String) { store.edit { it[DASH_ORDER] = order } }
    suspend fun setDashboardVisibility(today: Boolean, balance: Boolean, progress: Boolean) {
        store.edit { it[SHOW_TODAY] = today; it[SHOW_BALANCE_CARD] = balance; it[SHOW_PROGRESS_CARD] = progress }
    }
    suspend fun setGraceDays(days: Int) { store.edit { it[GRACE_DAYS] = days.coerceIn(0, 30) } }
    suspend fun setHomeViewMode(mode: HomeViewMode) { store.edit { it[HOME_VIEW] = mode.name } }

    suspend fun applyImportedPrefs(imported: AppPrefs) {
        store.edit { p ->
            p[THEME] = imported.themeMode.name
            p[ACCENT] = imported.accentColor.toLong()
            p[DENSITY] = imported.cardDensity.name
            p[SORTING] = imported.defaultSorting.name
            p[NOTIFICATIONS] = imported.notificationsEnabled
            p[SEEDED] = true
            p[SAMPLE_DATA_LOADED] = true
            p[ONBOARDING_SEEN] = true
            // Legacy cloud-sync keys from older installs/files are dropped, never imported.
            p.remove(BACKUP_ENABLED); p.remove(BACKUP_WIFI_ONLY); p.remove(BACKUP_AUTO_RETRY)
            p.remove(BACKUP_REPO); p.remove(BACKUP_OWNER); p.remove(GITHUB_USER)
            p.remove(LAST_BACKUP_SUCCESS); p.remove(NEXT_BACKUP_ATTEMPT)
            p.remove(BACKUP_STATUS); p.remove(BACKUP_MESSAGE); p.remove(HAS_RECOVERY)
            p[DASH_LAYOUT] = imported.dashboardLayout.name
            p[DASH_ORDER] = imported.dashboardOrder
            p[SHOW_TODAY] = imported.showTodayCard
            p[SHOW_BALANCE_CARD] = imported.showBalanceCard
            p[SHOW_PROGRESS_CARD] = imported.showProgressCard
            p[GRACE_DAYS] = imported.graceDays.coerceIn(0, 30)
            p[HOME_VIEW] = imported.homeViewMode.name
            p[FINANCE_SETUP_DONE] = imported.financeSetupDone
            p[FINANCE_HIDE_WIDGET_BALANCES] = imported.financeHideWidgetBalances
        }
    }

    /** One-time v3.2.0 cleanup: drop every legacy cloud-sync preference key. Local habits/history are untouched. */
    suspend fun clearLegacyCloudData() {
        store.edit { p ->
            p.remove(BACKUP_ENABLED); p.remove(BACKUP_WIFI_ONLY); p.remove(BACKUP_AUTO_RETRY)
            p.remove(BACKUP_REPO); p.remove(BACKUP_OWNER); p.remove(GITHUB_USER)
            p.remove(LAST_BACKUP_SUCCESS); p.remove(NEXT_BACKUP_ATTEMPT)
            p.remove(BACKUP_STATUS); p.remove(BACKUP_MESSAGE); p.remove(HAS_RECOVERY)
        }
    }

    /** Reset App: clear every preference and end in the fresh state.
     * seeded=true is deliberate: with an empty database the sample habits must never reappear.
     * sampleDataLoaded=false makes "Load sample data" available again, and
     * onboardingSeen=false means onboarding shows again on next launch. */
    suspend fun resetAll() {
        store.edit { p ->
            p.clear()
            p[SEEDED] = true
            p[SAMPLE_DATA_LOADED] = false
            p[ONBOARDING_SEEN] = false
        }
    }

    companion object {
        private val THEME = stringPreferencesKey("theme_mode")
        private val ACCENT = longPreferencesKey("accent_color")
        private val DENSITY = stringPreferencesKey("card_density")
        private val SORTING = stringPreferencesKey("default_sorting")
        private val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        private val SEEDED = booleanPreferencesKey("seeded")
        private val BACKUP_ENABLED = booleanPreferencesKey("backup_enabled")
        private val BACKUP_WIFI_ONLY = booleanPreferencesKey("backup_wifi_only")
        private val BACKUP_AUTO_RETRY = booleanPreferencesKey("backup_auto_retry")
        private val BACKUP_REPO = stringPreferencesKey("backup_repo")
        private val BACKUP_OWNER = stringPreferencesKey("backup_owner")
        private val GITHUB_USER = stringPreferencesKey("github_user")
        private val LAST_BACKUP_SUCCESS = longPreferencesKey("last_backup_success")
        private val NEXT_BACKUP_ATTEMPT = longPreferencesKey("next_backup_attempt")
        private val BACKUP_STATUS = stringPreferencesKey("backup_status")
        private val BACKUP_MESSAGE = stringPreferencesKey("backup_message")
        private val HAS_RECOVERY = booleanPreferencesKey("has_recovery_passphrase")
        private val DASH_LAYOUT = stringPreferencesKey("dashboard_layout")
        private val DASH_ORDER = stringPreferencesKey("dashboard_order")
        private val SHOW_TODAY = booleanPreferencesKey("show_today_card")
        private val SHOW_BALANCE_CARD = booleanPreferencesKey("show_balance_card")
        private val SHOW_PROGRESS_CARD = booleanPreferencesKey("show_progress_card")
        private val GRACE_DAYS = intPreferencesKey("grace_days")
        private val HOME_VIEW = stringPreferencesKey("home_view_mode")
        private val SAMPLE_DATA_LOADED = booleanPreferencesKey("sample_data_loaded")
        private val ONBOARDING_SEEN = booleanPreferencesKey("onboarding_seen")
        private val FINANCE_SETUP_DONE = booleanPreferencesKey("finance_setup_done")
        private val FINANCE_HIDE_WIDGET_BALANCES = booleanPreferencesKey("finance_hide_widget_balances")
    }
}
