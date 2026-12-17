package com.alifinance.paymaster.feature.reports

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.alifinance.paymaster.R
import com.alifinance.paymaster.core.ui.PmGlyph
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp
import com.alifinance.paymaster.core.ui.LocalPm
import com.alifinance.paymaster.core.ui.PmCard
import com.alifinance.paymaster.core.ui.PmTabs
import com.alifinance.paymaster.core.common.DateRange
import com.alifinance.paymaster.core.common.Dates
import com.alifinance.paymaster.core.common.Money
import com.alifinance.paymaster.core.database.entity.AccountEntity
import com.alifinance.paymaster.core.database.entity.TransactionType
import com.alifinance.paymaster.core.database.model.CategoryTotal
import com.alifinance.paymaster.core.database.model.CurrencyTypeTotal
import com.alifinance.paymaster.core.database.model.MonthTypeTotal
import com.alifinance.paymaster.core.ui.AmountText
import com.alifinance.paymaster.core.ui.AppScaffold
import com.alifinance.paymaster.core.ui.BarGroup
import com.alifinance.paymaster.core.ui.DateField
import com.alifinance.paymaster.core.ui.DonutChart
import com.alifinance.paymaster.core.ui.GroupedBarChart
import com.alifinance.paymaster.core.ui.LabeledValue
import com.alifinance.paymaster.core.ui.Legend
import com.alifinance.paymaster.core.ui.LineChart
import com.alifinance.paymaster.core.ui.LoadingState
import com.alifinance.paymaster.core.ui.LocalSemantic
import com.alifinance.paymaster.core.ui.SectionCard
import com.alifinance.paymaster.core.ui.Selector
import com.alifinance.paymaster.core.ui.Slice
import com.alifinance.paymaster.core.ui.colorOr
import com.alifinance.paymaster.core.ui.signedColor
import com.alifinance.paymaster.data.AccountRepository
import com.alifinance.paymaster.data.CsvExporter
import com.alifinance.paymaster.data.SettingsRepository
import com.alifinance.paymaster.data.TransactionFilter
import com.alifinance.paymaster.data.TransactionRepository
import com.alifinance.paymaster.domain.Clock
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class RangePreset { THIS_MONTH, LAST_MONTH, LAST_3_MONTHS, THIS_YEAR, LAST_YEAR, CUSTOM }

data class ReportQuery(
    val preset: RangePreset,
    val range: DateRange,
    val categoryType: TransactionType = TransactionType.EXPENSE,
    /** Interactive filter: tapping a category slice narrows the trend chart to it. */
    val categoryId: Long? = null,
    val accountId: Long? = null,
)

data class ReportData(
    val currency: String,
    val query: ReportQuery,
    val categories: List<CategoryTotal>,
    val totals: List<CurrencyTypeTotal>,
    val months: List<MonthTypeTotal>,
    val balanceHistory: List<Pair<LocalDate, Long>>,
    val accounts: List<AccountEntity>,
)

@HiltViewModel
class ReportsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transactions: TransactionRepository,
    private val accounts: AccountRepository,
    settings: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {
    val query = MutableStateFlow(ReportQuery(RangePreset.THIS_MONTH, rangeFor(RangePreset.THIS_MONTH)))
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 2)

    fun rangeFor(p: RangePreset, custom: DateRange? = null): DateRange {
        val ym = YearMonth.from(clock.today())
        return when (p) {
            RangePreset.THIS_MONTH -> DateRange.month(ym)
            RangePreset.LAST_MONTH -> DateRange.month(ym.minusMonths(1))
            RangePreset.LAST_3_MONTHS -> DateRange(ym.minusMonths(2).atDay(1), ym.atEndOfMonth())
            RangePreset.THIS_YEAR -> DateRange.year(ym.year)
            RangePreset.LAST_YEAR -> DateRange.year(ym.year - 1)
            RangePreset.CUSTOM -> custom ?: query.value.range
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val data: StateFlow<ReportData?> = combine(query, settings.settings.map { it.defaultCurrency }) { q, c -> q to c }
        .flatMapLatest { (q, currency) ->
            // Trend always shows at least 6 months so short ranges still have context.
            val trendStart = minOf(q.range.start.withDayOfMonth(1), YearMonth.from(q.range.end).minusMonths(5).atDay(1))
            combine(
                transactions.observeCategoryTotals(q.range.start, q.range.end, q.categoryType, currency, q.accountId),
                transactions.observeMonthTotals(trendStart, q.range.end, currency, q.categoryId, q.accountId),
                accounts.observeAccounts(),
                transactions.observeTotals(q.range.start, q.range.end, q.accountId, q.categoryId),
            ) { cats, months, accs, totals -> listOf(cats, months, accs, totals) }
                .mapLatest { (cats, months, accs, totals) ->
                    val history = q.accountId?.let { balanceHistory(it, q.range) }.orEmpty()
                    @Suppress("UNCHECKED_CAST")
                    ReportData(
                        currency, q, cats as List<CategoryTotal>,
                        (totals as List<CurrencyTypeTotal>).filter { it.currencyCode == currency },
                        months as List<MonthTypeTotal>, history,
                        (accs as List<com.alifinance.paymaster.core.database.model.AccountWithBalance>).map { it.account },
                    )
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Balance at the end of each month (or each day for ranges up to 62 days). */
    private suspend fun balanceHistory(accountId: Long, range: DateRange): List<Pair<LocalDate, Long>> {
        val days = range.end.toEpochDay() - range.start.toEpochDay()
        val points = if (days <= 62) {
            generateSequence(range.start) { it.plusDays(maxOf(1, days / 20)) }.takeWhile { !it.isAfter(range.end) }.toList() + range.end
        } else {
            generateSequence(YearMonth.from(range.start)) { it.plusMonths(1) }.takeWhile { !it.isAfter(YearMonth.from(range.end)) }
                .map { minOf(it.atEndOfMonth(), range.end) }.toList()
        }
        return points.distinct().map { it to accounts.balanceAt(accountId, it) }
    }

    fun setPreset(p: RangePreset) = query.update { it.copy(preset = p, range = rangeFor(p), categoryId = null) }
    fun setCustom(start: LocalDate?, end: LocalDate?) = query.update { q ->
        val s = start ?: q.range.start
        val e = end ?: q.range.end
        q.copy(preset = RangePreset.CUSTOM, range = if (e.isBefore(s)) DateRange(s, s) else DateRange(s, e))
    }
    fun setType(t: TransactionType) = query.update { it.copy(categoryType = t, categoryId = null) }
    fun selectCategory(id: Long?) = query.update { it.copy(categoryId = id) }
    fun selectAccount(id: Long?) = query.update { it.copy(accountId = id) }

    fun suggestedName(): String {
        val q = query.value
        return "paymaster-report-${q.range.start}_${q.range.end}.csv"
    }

    fun exportCsv(uri: Uri) = viewModelScope.launch {
        val q = query.value
        runCatching {
            val rows = transactions.rows(TransactionFilter(from = q.range.start, to = q.range.end, accountId = q.accountId))
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter(Charsets.UTF_8).use { CsvExporter.writeTransactions(rows, it) }
            }
            rows.size
        }.onSuccess { messages.tryEmit(context.getString(R.string.export_done, it)) }
            .onFailure { messages.tryEmit(context.getString(R.string.export_failed, it.message ?: "")) }
    }
}

private fun presetRes(p: RangePreset) = when (p) {
    RangePreset.THIS_MONTH -> R.string.this_month
    RangePreset.LAST_MONTH -> R.string.last_month
    RangePreset.LAST_3_MONTHS -> R.string.last_3_months
    RangePreset.THIS_YEAR -> R.string.this_year
    RangePreset.LAST_YEAR -> R.string.last_year
    RangePreset.CUSTOM -> R.string.custom_range
}

@Composable
fun ReportsScreen(nav: NavController, vm: ReportsViewModel = hiltViewModel()) {
    val data by vm.data.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> uri?.let(vm::exportCsv) }
    val sem = LocalPm.current.let { com.alifinance.paymaster.core.ui.Semantic(it.income, it.expense) }
    AppScaffold(
        title = stringResource(R.string.nav_charts),
        snackbar = snackbar,
        actions = { IconButton(onClick = { exporter.launch(vm.suggestedName()) }) { Icon(PmGlyph.Export, stringResource(R.string.export_csv)) } },
    ) { padding ->
        val d = data ?: run { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        val q = d.query
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(8.dp, 4.dp, 8.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RangePreset.entries.forEach { p ->
                        val on = q.preset == p
                        Text(
                            stringResource(presetRes(p)), color = if (on) LocalPm.current.text else Color.White, fontSize = 14.sp,
                            modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) Color.White else Color(0x33FFFFFF))
                                .clickable { vm.setPreset(p) }.padding(horizontal = 14.dp, vertical = 7.dp).testTag("preset_${p.name}"),
                        )
                    }
                }
                PmCard(Modifier.padding(top = 4.dp)) {
                    if (q.preset == RangePreset.CUSTOM) {
                        DateField(stringResource(R.string.from), q.range.start, { vm.setCustom(it, null) })
                        DateField(stringResource(R.string.to), q.range.end, { vm.setCustom(null, it) })
                    }
                    Selector(stringResource(R.string.account), d.accounts, d.accounts.firstOrNull { it.id == q.accountId }, { it.name }, { vm.selectAccount(it.id) },
                        noneLabel = stringResource(R.string.all_accounts), onNone = { vm.selectAccount(null) })
                }
            }
            item {
                val inc = d.totals.filter { it.type == TransactionType.INCOME }.sumOf { it.totalMinor }
                val exp = d.totals.filter { it.type == TransactionType.EXPENSE }.sumOf { it.totalMinor }
                SectionCard(title = stringResource(R.string.summary)) {
                    Row(Modifier.fillMaxWidth()) {
                        LabeledValue(stringResource(R.string.income), Modifier.weight(1f)) { AmountText(inc, d.currency, color = sem.income) }
                        LabeledValue(stringResource(R.string.expenses), Modifier.weight(1f)) { AmountText(exp, d.currency, color = sem.expense) }
                        LabeledValue(stringResource(R.string.net), Modifier.weight(1f)) { AmountText(inc - exp, d.currency, color = signedColor(inc - exp)) }
                    }
                    if (q.categoryId != null) Text(stringResource(R.string.summary_filtered_hint), style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                SectionCard(title = stringResource(R.string.category_breakdown)) {
                    PmTabs(
                        listOf(TransactionType.EXPENSE, TransactionType.INCOME), q.categoryType,
                        label = { t -> stringResource(if (t == TransactionType.EXPENSE) R.string.expenses else R.string.income) },
                        onSelect = { vm.setType(it) }, modifier = Modifier.border(1.dp, LocalPm.current.divider, RoundedCornerShape(4.dp)),
                    )
                    Spacer(Modifier.height(8.dp))
                    if (d.categories.isEmpty()) {
                        Text(stringResource(R.string.no_data_range), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        val unc = stringResource(R.string.uncategorized)
                        val fallback = MaterialTheme.colorScheme.outline
                        DonutChart(
                            d.categories.map { Slice(it.categoryId ?: -1L, it.categoryName ?: unc, it.totalMinor, colorOr(it.categoryColor, fallback)) },
                            d.currency, q.categoryId,
                            { key -> vm.selectCategory(key?.takeIf { it != -1L }) },
                            stringResource(if (q.categoryType == TransactionType.EXPENSE) R.string.expenses else R.string.income),
                        )
                        Text(stringResource(R.string.tap_to_filter), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                val start = minOf(YearMonth.from(q.range.start), YearMonth.from(q.range.end).minusMonths(5))
                val months = generateSequence(start) { it.plusMonths(1) }.takeWhile { !it.isAfter(YearMonth.from(q.range.end)) }.toList()
                val groups = months.map { ym ->
                    val k = ym.toString()
                    BarGroup(
                        if (months.size > 12) ym.format(DateTimeFormatter.ofPattern("MM/yy")) else Dates.shortMonth(ym),
                        listOf(
                            d.months.filter { it.yearMonth == k && it.type == TransactionType.INCOME }.sumOf { it.totalMinor },
                            d.months.filter { it.yearMonth == k && it.type == TransactionType.EXPENSE }.sumOf { it.totalMinor },
                        ),
                    )
                }
                var selected by remember(q) { androidx.compose.runtime.mutableStateOf<Int?>(null) }
                SectionCard(title = stringResource(if (q.categoryId != null) R.string.monthly_trend_filtered else R.string.monthly_trend)) {
                    if (q.categoryId != null) TextButton(onClick = { vm.selectCategory(null) }) { Text(stringResource(R.string.clear_filter)) }
                    Legend(listOf(stringResource(R.string.income) to sem.income, stringResource(R.string.expenses) to sem.expense))
                    Spacer(Modifier.height(8.dp))
                    GroupedBarChart(groups, listOf(sem.income, sem.expense), d.currency, selected, { selected = it })
                    selected?.let { i ->
                        val g = groups[i]
                        Text("${g.label}: +${Money.format(g.values[0], d.currency)} / -${Money.format(g.values[1], d.currency)}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (months.size >= 12) {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.yearly_trend), style = MaterialTheme.typography.titleSmall)
                        months.groupBy { it.year }.forEach { (year, yms) ->
                            val keys = yms.map { it.toString() }.toSet()
                            val yi = d.months.filter { it.yearMonth in keys && it.type == TransactionType.INCOME }.sumOf { it.totalMinor }
                            val ye = d.months.filter { it.yearMonth in keys && it.type == TransactionType.EXPENSE }.sumOf { it.totalMinor }
                            Row(Modifier.fillMaxWidth()) {
                                Text(year.toString(), Modifier.weight(1f))
                                AmountText(yi - ye, d.currency, color = signedColor(yi - ye))
                            }
                        }
                    }
                }
            }
            item {
                SectionCard(title = stringResource(R.string.balance_history)) {
                    if (q.accountId == null) {
                        Text(stringResource(R.string.pick_account_for_history), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (d.balanceHistory.isNotEmpty()) {
                        val acc = d.accounts.firstOrNull { it.id == q.accountId }
                        val df = DateTimeFormatter.ofPattern("d MMM")
                        LineChart(d.balanceHistory.map { it.second }, d.balanceHistory.map { it.first.format(df) }, acc?.currencyCode ?: d.currency, LocalPm.current.accent)
                    }
                }
            }
        }
    }
}
