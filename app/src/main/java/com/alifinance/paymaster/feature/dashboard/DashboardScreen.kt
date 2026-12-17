package com.alifinance.paymaster.feature.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.alifinance.paymaster.R
import com.alifinance.paymaster.core.common.DateRange
import com.alifinance.paymaster.core.common.Dates
import com.alifinance.paymaster.core.database.entity.ScheduledTransactionEntity
import com.alifinance.paymaster.core.database.entity.TransactionType
import com.alifinance.paymaster.core.database.model.AccountWithBalance
import com.alifinance.paymaster.core.database.model.CategoryTotal
import com.alifinance.paymaster.core.database.model.CurrencyTypeTotal
import com.alifinance.paymaster.core.database.model.MonthTypeTotal
import com.alifinance.paymaster.core.database.model.TransactionRow
import com.alifinance.paymaster.core.ui.AmountText
import com.alifinance.paymaster.core.ui.BarGroup
import com.alifinance.paymaster.core.ui.DonutChart
import com.alifinance.paymaster.core.ui.EmptyState
import com.alifinance.paymaster.core.ui.GroupedBarChart
import com.alifinance.paymaster.core.ui.LabeledValue
import com.alifinance.paymaster.core.ui.Legend
import com.alifinance.paymaster.core.ui.LoadingState
import com.alifinance.paymaster.core.ui.LocalSemantic
import com.alifinance.paymaster.core.ui.PeriodNavigator
import com.alifinance.paymaster.core.ui.SectionCard
import com.alifinance.paymaster.core.ui.Slice
import com.alifinance.paymaster.core.ui.AppScaffold
import com.alifinance.paymaster.core.ui.colorOr
import com.alifinance.paymaster.core.ui.rememberDateFormatter
import com.alifinance.paymaster.core.ui.signedColor
import com.alifinance.paymaster.data.AccountRepository
import com.alifinance.paymaster.data.ScheduleRepository
import com.alifinance.paymaster.data.SettingsRepository
import com.alifinance.paymaster.data.TransactionRepository
import com.alifinance.paymaster.domain.Clock
import com.alifinance.paymaster.feature.accounts.accountTypeIcon
import com.alifinance.paymaster.feature.transactions.TransactionRowItem
import com.alifinance.paymaster.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

enum class PeriodMode { MONTH, YEAR }

data class DashboardPeriod(val mode: PeriodMode, val month: YearMonth) {
    val range: DateRange get() = if (mode == PeriodMode.MONTH) DateRange.month(month) else DateRange.year(month.year)
    /** Trend window: last 6 months up to the selected month, or the whole selected year. */
    val trendRange: DateRange get() = if (mode == PeriodMode.MONTH) DateRange(month.minusMonths(5).atDay(1), month.atEndOfMonth()) else DateRange.year(month.year)
    val trendMonths: List<YearMonth> get() = if (mode == PeriodMode.MONTH) (5 downTo 0).map { month.minusMonths(it.toLong()) } else (1..12).map { YearMonth.of(month.year, it) }
    fun shift(n: Long) = copy(month = if (mode == PeriodMode.MONTH) month.plusMonths(n) else month.plusYears(n))
}

data class DashboardState(
    val currency: String,
    val period: DashboardPeriod,
    val accounts: List<AccountWithBalance>,
    val totals: List<CurrencyTypeTotal>,
    val categories: List<CategoryTotal>,
    val trend: List<MonthTypeTotal>,
    val recent: List<TransactionRow>,
    val upcoming: List<ScheduledTransactionEntity>,
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    accounts: AccountRepository,
    private val transactions: TransactionRepository,
    schedules: ScheduleRepository,
    settings: SettingsRepository,
    clock: Clock,
) : ViewModel() {
    val period = MutableStateFlow(DashboardPeriod(PeriodMode.MONTH, YearMonth.from(clock.today())))

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<DashboardState?> = combine(period, settings.settings.map { it.defaultCurrency }) { p, c -> p to c }
        .flatMapLatest { (p, currency) ->
            val r = p.range
            val t = p.trendRange
            combine(
                combine(accounts.observeAccounts(includeArchived = false), transactions.observeTotals(r.start, r.end)) { a, tot -> a to tot },
                transactions.observeCategoryTotals(r.start, r.end, TransactionType.EXPENSE, currency),
                transactions.observeMonthTotals(t.start, t.end, currency),
                transactions.observeRecent(8),
                schedules.observeUpcoming(14),
            ) { (a, tot), cats, trend, recent, upcoming ->
                DashboardState(currency, p, a, tot, cats, trend, recent, upcoming)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setMode(m: PeriodMode) = period.update { it.copy(mode = m) }
    fun shift(n: Long) = period.update { it.shift(n) }
}

@Composable
fun DashboardScreen(nav: NavController, vm: DashboardViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    AppScaffold(
        title = stringResource(R.string.app_name),
        actions = { IconButton(onClick = { nav.navigate(Routes.SETTINGS) }) { Icon(Icons.Default.Settings, stringResource(R.string.settings)) } },
        floatingActionButton = {
            FloatingActionButton(onClick = { nav.navigate(Routes.txEdit()) }, modifier = Modifier.testTag("dashboard_add")) {
                Icon(Icons.Default.Add, stringResource(R.string.add_transaction))
            }
        },
    ) { padding ->
        val s = state
        if (s == null) { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        if (s.accounts.isEmpty()) {
            EmptyState(Icons.Default.Insights, R.string.welcome_title, R.string.welcome_msg, Modifier.padding(padding)) {
                Button(onClick = { nav.navigate(Routes.accountEdit()) }, modifier = Modifier.testTag("welcome_add_account")) { Text(stringResource(R.string.add_first_account)) }
            }
            return@AppScaffold
        }
        DashboardContent(s, nav, vm, Modifier.padding(padding))
    }
}

@Composable
private fun DashboardContent(s: DashboardState, nav: NavController, vm: DashboardViewModel, modifier: Modifier) {
    val sem = LocalSemantic.current
    var selectedCategory by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedBar by rememberSaveable { mutableStateOf<Int?>(null) }
    val fmt = rememberDateFormatter()
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard(title = stringResource(R.string.total_balance)) {
                val byCurrency = s.accounts.filter { it.account.includeInTotal }.groupBy { it.account.currencyCode }
                    .toSortedMap(compareBy<String> { it != s.currency }.thenBy { it })
                byCurrency.forEach { (cur, items) ->
                    val sum = items.sumOf { it.balanceMinor }
                    AmountText(sum, cur, style = MaterialTheme.typography.headlineMedium, color = signedColor(sum), sensitive = true, modifier = Modifier.testTag("total_balance_$cur"))
                }
            }
        }
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                PeriodMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(s.period.mode == m, { vm.setMode(m) }, SegmentedButtonDefaults.itemShape(i, 2)) {
                        Text(stringResource(if (m == PeriodMode.MONTH) R.string.monthly else R.string.yearly))
                    }
                }
            }
            PeriodNavigator(
                if (s.period.mode == PeriodMode.MONTH) Dates.monthLabel(s.period.month) else s.period.month.year.toString(),
                onPrev = { vm.shift(-1); selectedBar = null }, onNext = { vm.shift(1); selectedBar = null },
            )
        }
        item {
            SectionCard(title = stringResource(R.string.summary)) {
                val currencies = s.totals.map { it.currencyCode }.distinct().sortedBy { it != s.currency }.ifEmpty { listOf(s.currency) }
                currencies.forEach { cur ->
                    val inc = s.totals.filter { it.currencyCode == cur && it.type == TransactionType.INCOME }.sumOf { it.totalMinor }
                    val exp = s.totals.filter { it.currencyCode == cur && it.type == TransactionType.EXPENSE }.sumOf { it.totalMinor }
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        LabeledValue(stringResource(R.string.income), Modifier.weight(1f)) { AmountText(inc, cur, color = sem.income, modifier = Modifier.testTag("income_$cur")) }
                        LabeledValue(stringResource(R.string.expenses), Modifier.weight(1f)) { AmountText(exp, cur, color = sem.expense, modifier = Modifier.testTag("expense_$cur")) }
                        LabeledValue(stringResource(R.string.net), Modifier.weight(1f)) { AmountText(inc - exp, cur, color = signedColor(inc - exp)) }
                    }
                }
            }
        }
        item {
            SectionCard(title = stringResource(R.string.income_vs_expense)) {
                val groups = s.period.trendMonths.map { ym ->
                    val key = ym.toString()
                    BarGroup(
                        Dates.shortMonth(ym),
                        listOf(
                            s.trend.filter { it.yearMonth == key && it.type == TransactionType.INCOME }.sumOf { it.totalMinor },
                            s.trend.filter { it.yearMonth == key && it.type == TransactionType.EXPENSE }.sumOf { it.totalMinor },
                        ),
                    )
                }
                Legend(listOf(stringResource(R.string.income) to sem.income, stringResource(R.string.expenses) to sem.expense))
                Spacer(Modifier.height(8.dp))
                GroupedBarChart(groups, listOf(sem.income, sem.expense), s.currency, selectedBar, { selectedBar = it })
                selectedBar?.let { i ->
                    val g = groups[i]
                    Text(
                        "${g.label}: " + stringResource(R.string.income) + " " + com.alifinance.paymaster.core.common.Money.format(g.values[0], s.currency) +
                            " · " + stringResource(R.string.expenses) + " " + com.alifinance.paymaster.core.common.Money.format(g.values[1], s.currency),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        item {
            SectionCard(title = stringResource(R.string.expense_breakdown)) {
                if (s.categories.isEmpty()) {
                    Text(stringResource(R.string.no_expenses_period), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    val uncategorized = stringResource(R.string.uncategorized)
                    val fallback = MaterialTheme.colorScheme.outline
                    DonutChart(
                        s.categories.map { Slice(it.categoryId ?: -1L, it.categoryName ?: uncategorized, it.totalMinor, colorOr(it.categoryColor, fallback)) },
                        s.currency, selectedCategory, { selectedCategory = it }, stringResource(R.string.expenses),
                    )
                }
            }
        }
        item {
            SectionCard(title = stringResource(R.string.nav_accounts), onClick = { nav.navigate(Routes.ACCOUNTS) }) {
                s.accounts.take(6).forEach { a ->
                    Row(Modifier.fillMaxWidth().clickable { nav.navigate(Routes.account(a.account.id)) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(accountTypeIcon(a.account.type), null, tint = colorOr(a.account.color, MaterialTheme.colorScheme.primary))
                        Text(a.account.name, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        AmountText(a.balanceMinor, a.account.currencyCode, color = signedColor(a.balanceMinor), sensitive = true)
                    }
                }
            }
        }
        if (s.upcoming.isNotEmpty()) item {
            val names = s.accounts.associate { it.account.id to it.account }
            SectionCard(title = stringResource(R.string.upcoming), onClick = { nav.navigate(Routes.SCHEDULES) }) {
                s.upcoming.take(5).forEach { u ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text((u.nextDate?.format(fmt) ?: "") + "  " + u.note.ifBlank { stringResource(R.string.scheduled_transaction) }, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        AmountText(u.amountMinor, names[u.accountId]?.currencyCode ?: s.currency)
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.recent_transactions), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { nav.navigate(Routes.TRANSACTIONS) }) { Text(stringResource(R.string.see_all)) }
            }
        }
        if (s.recent.isEmpty()) item {
            Text(stringResource(R.string.empty_tx_msg), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        s.recent.forEach { r -> item(key = "recent_${r.id}") { TransactionRowItem(r) { nav.navigate(Routes.txEdit(r.id)) } } }
    }
}

