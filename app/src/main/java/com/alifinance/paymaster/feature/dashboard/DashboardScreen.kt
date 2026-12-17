package com.alifinance.paymaster.feature.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.alifinance.paymaster.core.database.entity.ScheduleKind
import com.alifinance.paymaster.core.ui.LocalPm
import com.alifinance.paymaster.core.ui.PmButton
import com.alifinance.paymaster.core.ui.PmCard
import com.alifinance.paymaster.core.ui.PmDimens
import com.alifinance.paymaster.core.ui.PmDivider
import com.alifinance.paymaster.core.ui.PmFab
import com.alifinance.paymaster.core.ui.PmRow
import com.alifinance.paymaster.core.ui.PmSectionHeader
import com.alifinance.paymaster.core.ui.PmTabs
import com.alifinance.paymaster.feature.accounts.AccountRowItem
import com.alifinance.paymaster.feature.accounts.AccountTotals
import com.alifinance.paymaster.feature.transactions.dayLabel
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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import com.alifinance.paymaster.core.ui.PmGlyph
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
import kotlinx.coroutines.launch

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
    val accountsExpanded: Boolean,
    val transactionsExpanded: Boolean,
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    accounts: AccountRepository,
    private val transactions: TransactionRepository,
    schedules: ScheduleRepository,
    private val settings: SettingsRepository,
    clock: Clock,
) : ViewModel() {
    val period = MutableStateFlow(DashboardPeriod(PeriodMode.MONTH, YearMonth.from(clock.today())))

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<DashboardState?> = combine(period, settings.settings) { p, s -> Triple(p, s.defaultCurrency, s) }
        .flatMapLatest { (p, currency, s) ->
            val r = p.range
            val t = p.trendRange
            combine(
                combine(accounts.observeAccounts(includeArchived = false), transactions.observeTotals(r.start, r.end)) { a, tot -> a to tot },
                transactions.observeCategoryTotals(r.start, r.end, TransactionType.EXPENSE, currency),
                transactions.observeMonthTotals(t.start, t.end, currency),
                transactions.observeRecent(8),
                schedules.observeUpcoming(14),
            ) { (a, tot), cats, trend, recent, upcoming ->
                DashboardState(currency, p, a, tot, cats, trend, recent, upcoming, s.dashboardAccountsExpanded, s.dashboardTransactionsExpanded)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setMode(m: PeriodMode) = period.update { it.copy(mode = m) }
    fun shift(n: Long) = period.update { it.shift(n) }
    fun toggleAccountsExpanded() = viewModelScope.launch { settings.setDashboardAccountsExpanded(!(state.value?.accountsExpanded ?: true)) }
    fun toggleTransactionsExpanded() = viewModelScope.launch { settings.setDashboardTransactionsExpanded(!(state.value?.transactionsExpanded ?: true)) }
}

@Composable
fun DashboardScreen(nav: NavController, vm: DashboardViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    AppScaffold(
        title = stringResource(R.string.nav_dashboard),
        actions = { IconButton(onClick = { nav.navigate(Routes.TRANSACTIONS) }) { Icon(PmGlyph.Search, stringResource(R.string.search)) } },
        floatingActionButton = {
            PmFab(onClick = { nav.navigate(Routes.txEdit()) }, modifier = Modifier.testTag("dashboard_add")) {
                Icon(PmGlyph.Add, stringResource(R.string.add_transaction))
            }
        },
    ) { padding ->
        val s = state
        if (s == null) { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        if (s.accounts.isEmpty()) {
            EmptyState(Icons.Default.Insights, R.string.welcome_title, R.string.welcome_msg, Modifier.padding(padding)) {
                PmButton(onClick = { nav.navigate(Routes.accountEdit()) }, modifier = Modifier.testTag("welcome_add_account")) { Text(stringResource(R.string.add_first_account).uppercase()) }
            }
            return@AppScaffold
        }
        DashboardContent(s, nav, vm, Modifier.padding(padding))
    }
}

/**
 * Same structure as Paymaster's main screen: an Accounts card and a Transactions card, each under a
 * white section header on the background, followed by this app's period summary and charts.
 */
@Composable
private fun DashboardContent(s: DashboardState, nav: NavController, vm: DashboardViewModel, modifier: Modifier) {
    val pm = LocalPm.current
    var selectedCategory by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedBar by rememberSaveable { mutableStateOf<Int?>(null) }
    val fmt = rememberDateFormatter()
    val inset = Modifier.padding(horizontal = PmDimens.cardInset)
    LazyColumn(modifier.fillMaxSize().testTag("dashboard_list"), contentPadding = PaddingValues(bottom = 96.dp)) {
        item {
            PmSectionHeader(stringResource(R.string.nav_accounts), Icons.Default.AccountBalanceWallet, inset.clickable { nav.navigate(Routes.ACCOUNTS) }) {
                CollapseChevron(s.accountsExpanded, R.string.nav_accounts, Modifier.testTag("accounts_section")) { vm.toggleAccountsExpanded() }
            }
            if (s.accountsExpanded) {
                PmCard(inset) {
                    AccountTotals(s.accounts, s.currency)
                    s.accounts.take(6).forEach { a -> AccountRowItem(a) { nav.navigate(Routes.account(a.account.id)) } }
                    if (s.accounts.size > 6) SeeAll { nav.navigate(Routes.ACCOUNTS) }
                }
            }
        }
        item {
            PmSectionHeader(stringResource(R.string.nav_transactions), Icons.AutoMirrored.Filled.ReceiptLong, inset.clickable { nav.navigate(Routes.TRANSACTIONS) }) {
                CollapseChevron(s.transactionsExpanded, R.string.nav_transactions, Modifier.testTag("transactions_section")) { vm.toggleTransactionsExpanded() }
            }
            if (s.transactionsExpanded) {
                PmCard(inset) {
                    if (s.recent.isEmpty()) Text(stringResource(R.string.empty_tx_msg), color = pm.textSecondary, modifier = Modifier.padding(12.dp))
                    s.recent.forEach { r -> TransactionRowItem(r, showDate = true) { nav.navigate(Routes.transaction(r.id)) } }
                    SeeAll { nav.navigate(Routes.TRANSACTIONS) }
                }
            }
        }
        if (s.upcoming.isNotEmpty()) item {
            val names = s.accounts.associate { it.account.id to it.account }
            PmSectionHeader(stringResource(R.string.upcoming), Icons.Default.EventRepeat, inset.clickable { nav.navigate(Routes.SCHEDULES) })
            PmCard(inset) {
                s.upcoming.take(5).forEach { u ->
                    PmRow((u.nextDate?.let { dayLabel(it, fmt) } ?: "") + "  " + u.note.ifBlank { stringResource(R.string.scheduled_transaction) }, onClick = { nav.navigate(Routes.scheduleEdit(u.id)) }, chevron = false) {
                        AmountText(u.amountMinor, names[u.accountId]?.currencyCode ?: s.currency, color = if (u.kind == ScheduleKind.INCOME) pm.income else if (u.kind == ScheduleKind.EXPENSE) pm.expense else pm.text)
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(12.dp))
            PmTabs(
                PeriodMode.entries, s.period.mode, label = { m -> stringResource(if (m == PeriodMode.MONTH) R.string.monthly else R.string.yearly) },
                onSelect = { vm.setMode(it); selectedBar = null }, modifier = inset,
            )
            PeriodNavigator(
                if (s.period.mode == PeriodMode.MONTH) Dates.monthLabel(s.period.month) else s.period.month.year.toString(),
                onPrev = { vm.shift(-1); selectedBar = null }, onNext = { vm.shift(1); selectedBar = null },
            )
        }
        item {
            PmCard(inset) {
                val currencies = s.totals.map { it.currencyCode }.distinct().sortedBy { it != s.currency }.ifEmpty { listOf(s.currency) }
                currencies.forEach { cur ->
                    val inc = s.totals.filter { it.currencyCode == cur && it.type == TransactionType.INCOME }.sumOf { it.totalMinor }
                    val exp = s.totals.filter { it.currencyCode == cur && it.type == TransactionType.EXPENSE }.sumOf { it.totalMinor }
                    Row(Modifier.fillMaxWidth().padding(12.dp)) {
                        LabeledValue(stringResource(R.string.income), Modifier.weight(1f)) { AmountText(inc, cur, color = pm.income, modifier = Modifier.testTag("income_$cur")) }
                        LabeledValue(stringResource(R.string.expenses), Modifier.weight(1f)) { AmountText(exp, cur, color = pm.expense, modifier = Modifier.testTag("expense_$cur")) }
                        LabeledValue(stringResource(R.string.net), Modifier.weight(1f)) { AmountText(inc - exp, cur, color = if (inc - exp < 0) pm.expense else pm.text) }
                    }
                    PmDivider()
                }
            }
        }
        item {
            PmSectionHeader(stringResource(R.string.income_vs_expense), Icons.Default.BarChart, inset.clickable { nav.navigate(Routes.REPORTS) })
            PmCard(inset) {
                Column(Modifier.padding(12.dp)) {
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
                    Legend(listOf(stringResource(R.string.income) to pm.income, stringResource(R.string.expenses) to pm.expense))
                    Spacer(Modifier.height(8.dp))
                    GroupedBarChart(groups, listOf(pm.income, pm.expense), s.currency, selectedBar, { selectedBar = it })
                    selectedBar?.let { i ->
                        val g = groups[i]
                        Text(
                            "${g.label}: " + stringResource(R.string.income) + " " + com.alifinance.paymaster.core.common.Money.format(g.values[0], s.currency) +
                                " · " + stringResource(R.string.expenses) + " " + com.alifinance.paymaster.core.common.Money.format(g.values[1], s.currency),
                            color = pm.textSecondary, fontSize = 12.sp,
                        )
                    }
                }
            }
        }
        item {
            PmSectionHeader(stringResource(R.string.expense_breakdown), Icons.Default.PieChart, inset)
            PmCard(inset) {
                Column(Modifier.padding(12.dp)) {
                    if (s.categories.isEmpty()) {
                        Text(stringResource(R.string.no_expenses_period), color = pm.textSecondary)
                    } else {
                        val uncategorized = stringResource(R.string.uncategorized)
                        DonutChart(
                            s.categories.map { Slice(it.categoryId ?: -1L, it.categoryName ?: uncategorized, it.totalMinor, colorOr(it.categoryColor, pm.textMuted)) },
                            s.currency, selectedCategory, { selectedCategory = it }, stringResource(R.string.expenses),
                        )
                    }
                }
            }
        }
    }
}

/** Chevron toggle for a collapsible dashboard section, matching the Flying Colors home-screen pattern. */
@Composable
private fun CollapseChevron(expanded: Boolean, titleRes: Int, modifier: Modifier = Modifier, onToggle: () -> Unit) {
    val title = stringResource(titleRes)
    IconButton(onClick = onToggle, modifier = modifier) {
        Icon(
            if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = stringResource(if (expanded) R.string.collapse else R.string.expand) + " " + title,
        )
    }
}

@Composable
private fun SeeAll(onClick: () -> Unit) {
    val pm = LocalPm.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.End) {
        Text(stringResource(R.string.see_all).uppercase(), color = pm.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
