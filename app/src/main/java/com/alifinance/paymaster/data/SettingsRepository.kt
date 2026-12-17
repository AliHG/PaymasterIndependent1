package com.alifinance.paymaster.data

import com.alifinance.paymaster.core.common.DateFormatOption
import com.alifinance.paymaster.core.database.dao.SettingsDao
import com.alifinance.paymaster.core.database.entity.AppSettingEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AppLanguage(val tag: String) { SYSTEM(""), ENGLISH("en"), ARABIC("ar") }

data class AppSettings(
    val defaultCurrency: String = "EGP",
    val dateFormat: DateFormatOption = DateFormatOption.SYSTEM,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val notifyScheduled: Boolean = true,
    val notifyBudgets: Boolean = true,
    /** Hide amounts on the dashboard until tapped. */
    val hideBalances: Boolean = false,
    val background: String? = null,
    /** Blocks screenshots and hides content in the recent-apps screen. */
    val secureScreen: Boolean = false,
    val onboarded: Boolean = false,
    /** Whether the dashboard's Accounts/Transactions cards are expanded or collapsed to just their header. */
    val dashboardAccountsExpanded: Boolean = true,
    val dashboardTransactionsExpanded: Boolean = true,
)

@Singleton
class SettingsRepository @Inject constructor(private val dao: SettingsDao) {

    val settings: Flow<AppSettings> = dao.observeAll().map { rows ->
        val m = rows.associate { it.key to it.value }
        AppSettings(
            defaultCurrency = m[KEY_CURRENCY] ?: AppSettings().defaultCurrency,
            dateFormat = m[KEY_DATE_FORMAT].enumOr(DateFormatOption.SYSTEM),
            theme = m[KEY_THEME].enumOr(ThemeMode.SYSTEM),
            language = m[KEY_LANGUAGE].enumOr(AppLanguage.SYSTEM),
            notifyScheduled = m[KEY_NOTIFY_SCHEDULED]?.toBoolean() ?: true,
            notifyBudgets = m[KEY_NOTIFY_BUDGETS]?.toBoolean() ?: true,
            hideBalances = m[KEY_HIDE_BALANCES]?.toBoolean() ?: false,
            background = m[KEY_BACKGROUND],
            secureScreen = m[KEY_SECURE_SCREEN]?.toBoolean() ?: false,
            onboarded = m[KEY_ONBOARDED]?.toBoolean() ?: false,
            dashboardAccountsExpanded = m[KEY_DASHBOARD_ACCOUNTS_EXPANDED]?.toBoolean() ?: true,
            dashboardTransactionsExpanded = m[KEY_DASHBOARD_TRANSACTIONS_EXPANDED]?.toBoolean() ?: true,
        )
    }.distinctUntilChanged()

    suspend fun current(): AppSettings {
        val currency = dao.get(KEY_CURRENCY)
        return AppSettings(
            defaultCurrency = currency ?: AppSettings().defaultCurrency,
            notifyScheduled = dao.get(KEY_NOTIFY_SCHEDULED)?.toBoolean() ?: true,
            notifyBudgets = dao.get(KEY_NOTIFY_BUDGETS)?.toBoolean() ?: true,
            onboarded = dao.get(KEY_ONBOARDED)?.toBoolean() ?: false,
        )
    }

    suspend fun setDefaultCurrency(code: String) = put(KEY_CURRENCY, code.uppercase())
    suspend fun setDateFormat(v: DateFormatOption) = put(KEY_DATE_FORMAT, v.name)
    suspend fun setTheme(v: ThemeMode) = put(KEY_THEME, v.name)
    suspend fun setLanguage(v: AppLanguage) = put(KEY_LANGUAGE, v.name)
    suspend fun setNotifyScheduled(v: Boolean) = put(KEY_NOTIFY_SCHEDULED, v.toString())
    suspend fun setNotifyBudgets(v: Boolean) = put(KEY_NOTIFY_BUDGETS, v.toString())
    suspend fun setHideBalances(v: Boolean) = put(KEY_HIDE_BALANCES, v.toString())
    suspend fun setSecureScreen(v: Boolean) = put(KEY_SECURE_SCREEN, v.toString())
    suspend fun setOnboarded() = put(KEY_ONBOARDED, "true")
    suspend fun setBackground(name: String) = put(KEY_BACKGROUND, name)
    suspend fun setDashboardAccountsExpanded(v: Boolean) = put(KEY_DASHBOARD_ACCOUNTS_EXPANDED, v.toString())
    suspend fun setDashboardTransactionsExpanded(v: Boolean) = put(KEY_DASHBOARD_TRANSACTIONS_EXPANDED, v.toString())

    suspend fun getRaw(key: String): String? = dao.get(key)
    suspend fun putRaw(key: String, value: String) = put(key, value)

    private suspend fun put(key: String, value: String) = dao.put(AppSettingEntity(key, value))

    private inline fun <reified E : Enum<E>> String?.enumOr(default: E): E =
        this?.let { v -> enumValues<E>().firstOrNull { it.name == v } } ?: default

    companion object {
        const val KEY_CURRENCY = "default_currency"
        const val KEY_DATE_FORMAT = "date_format"
        const val KEY_THEME = "theme"
        const val KEY_LANGUAGE = "language"
        const val KEY_NOTIFY_SCHEDULED = "notify_scheduled"
        const val KEY_NOTIFY_BUDGETS = "notify_budgets"
        const val KEY_HIDE_BALANCES = "hide_balances"
        const val KEY_SECURE_SCREEN = "secure_screen"
        const val KEY_ONBOARDED = "onboarded"
        const val KEY_BACKGROUND = "background"
        const val KEY_DASHBOARD_ACCOUNTS_EXPANDED = "dashboard_accounts_expanded"
        const val KEY_DASHBOARD_TRANSACTIONS_EXPANDED = "dashboard_transactions_expanded"
        const val KEY_BUDGET_ALERT_PREFIX = "budget_alert_"
    }
}
