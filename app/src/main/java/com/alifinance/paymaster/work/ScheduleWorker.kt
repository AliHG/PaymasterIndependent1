package com.alifinance.paymaster.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.alifinance.paymaster.R
import com.alifinance.paymaster.core.common.Money
import com.alifinance.paymaster.data.AccountRepository
import com.alifinance.paymaster.data.BudgetRepository
import com.alifinance.paymaster.data.ScheduleRepository
import com.alifinance.paymaster.data.SettingsRepository
import com.alifinance.paymaster.domain.BudgetState
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/** Posts due scheduled transactions, then checks budgets. Runs every few hours and at app start. */
@HiltWorker
class ScheduleWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val schedules: ScheduleRepository,
    private val accounts: AccountRepository,
    private val settings: SettingsRepository,
    private val budgetAlerts: BudgetAlertChecker,
    private val notifier: Notifier,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = runCatching {
        val (posted, reminders) = schedules.processDue()
        val prefs = settings.current()
        if (prefs.notifyScheduled) {
            val schedulesById = posted.map { it.scheduleId }.distinct().mapNotNull { schedules.get(it) }.associateBy { it.id }
            for ((scheduleId, items) in posted.groupBy { it.scheduleId }) {
                val s = schedulesById[scheduleId] ?: continue
                if (!s.notify) continue
                val currency = accounts.get(s.accountId)?.currencyCode ?: prefs.defaultCurrency
                val label = s.note.ifBlank { applicationContext.getString(R.string.scheduled_transaction) }
                notifier.show(
                    Notifier.CHANNEL_SCHEDULED, NOTIFY_BASE_POSTED + scheduleId.toInt(),
                    applicationContext.getString(R.string.notif_posted_title, label),
                    applicationContext.resources.getQuantityString(
                        R.plurals.notif_posted_text, items.size, items.size, Money.format(s.amountMinor, currency),
                    ),
                    route = "schedules",
                )
            }
            for (s in reminders.filter { it.notify }) {
                val currency = accounts.get(s.accountId)?.currencyCode ?: prefs.defaultCurrency
                notifier.show(
                    Notifier.CHANNEL_SCHEDULED, NOTIFY_BASE_DUE + s.id.toInt(),
                    applicationContext.getString(R.string.notif_due_title, s.note.ifBlank { applicationContext.getString(R.string.scheduled_transaction) }),
                    applicationContext.getString(R.string.notif_due_text, Money.format(s.amountMinor, currency)),
                    route = "schedules",
                )
            }
        }
        budgetAlerts.check()
        Result.success()
    }.getOrElse { Result.retry() }

    companion object {
        private const val PERIODIC = "schedule-periodic"
        private const val NOW = "schedule-now"
        private const val NOTIFY_BASE_POSTED = 10_000
        private const val NOTIFY_BASE_DUE = 20_000

        fun enqueue(context: Context) {
            val wm = WorkManager.getInstance(context)
            wm.enqueueUniquePeriodicWork(
                PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ScheduleWorker>(6, TimeUnit.HOURS).build(),
            )
            wm.enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ScheduleWorker>().build())
        }
    }
}

/** Sends at most one warning and one overspend alert per budget period. */
@Singleton
class BudgetAlertChecker @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context,
    private val budgets: BudgetRepository,
    private val settings: SettingsRepository,
    private val notifier: Notifier,
) {
    suspend fun check() {
        if (!settings.current().notifyBudgets) return
        val list = budgets.observeBudgets().first()
        val links = budgets.observeLinks().first()
        for (o in budgets.overview(list, links)) {
            val state = o.status.state(o.budget.alertPercent)
            if (state == BudgetState.OK) continue
            val key = SettingsRepository.KEY_BUDGET_ALERT_PREFIX + o.budget.id
            val marker = "${o.status.period.start}:${state.name}"
            val last = settings.getRaw(key)
            // Already alerted for this period at this level (or OVER already sent when now WARNING).
            if (last == marker || (state == BudgetState.WARNING && last == "${o.status.period.start}:OVER")) continue
            val title = if (state == BudgetState.OVER) {
                context.getString(R.string.notif_budget_over_title, o.budget.name)
            } else {
                context.getString(R.string.notif_budget_warn_title, o.budget.name)
            }
            val text = context.getString(
                R.string.notif_budget_text,
                Money.format(o.status.spentMinor, o.budget.currencyCode),
                Money.format(o.status.limitMinor, o.budget.currencyCode),
                o.status.percent,
            )
            notifier.show(Notifier.CHANNEL_BUDGETS, 30_000 + o.budget.id.toInt(), title, text, route = "budgets/${o.budget.id}")
            settings.putRaw(key, marker)
        }
    }
}
