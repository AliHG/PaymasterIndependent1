package com.alifinance.paymaster.feature.budgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.alifinance.paymaster.R
import com.alifinance.paymaster.core.ui.PmGlyph
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.alifinance.paymaster.core.ui.CurrencySelector
import androidx.compose.foundation.layout.Box
import com.alifinance.paymaster.core.ui.LocalPm
import com.alifinance.paymaster.core.ui.PmButton
import com.alifinance.paymaster.core.ui.PmCaption
import com.alifinance.paymaster.core.ui.PmCard
import com.alifinance.paymaster.core.ui.PmDimens
import com.alifinance.paymaster.core.ui.PmDivider
import com.alifinance.paymaster.core.ui.PmFab
import com.alifinance.paymaster.core.ui.PmFormColumn
import com.alifinance.paymaster.core.ui.PmFormError
import com.alifinance.paymaster.core.ui.PmIconBadge
import com.alifinance.paymaster.core.ui.PmRow
import com.alifinance.paymaster.core.ui.PmSaveButton
import com.alifinance.paymaster.core.ui.PmSectionHeader
import com.alifinance.paymaster.core.ui.PmSwitchRow
import com.alifinance.paymaster.core.ui.PmTabs
import com.alifinance.paymaster.core.ui.PmTextField
import com.alifinance.paymaster.core.common.Money
import com.alifinance.paymaster.core.database.entity.BudgetEntity
import com.alifinance.paymaster.core.database.entity.BudgetPeriod
import com.alifinance.paymaster.core.database.entity.CategoryEntity
import com.alifinance.paymaster.core.database.entity.CategoryKind
import com.alifinance.paymaster.core.database.entity.ProjectEntity
import com.alifinance.paymaster.core.database.entity.TransactionType
import com.alifinance.paymaster.core.database.model.TransactionRow
import com.alifinance.paymaster.core.ui.AmountText
import com.alifinance.paymaster.core.ui.AppScaffold
import com.alifinance.paymaster.core.ui.ConfirmDialog
import com.alifinance.paymaster.core.ui.CurrencyChoices
import com.alifinance.paymaster.core.ui.DateField
import com.alifinance.paymaster.core.ui.EmptyState
import com.alifinance.paymaster.core.ui.LoadingState
import com.alifinance.paymaster.core.ui.LocalSemantic
import com.alifinance.paymaster.core.ui.MoneyField
import com.alifinance.paymaster.core.ui.ProgressLine
import com.alifinance.paymaster.core.ui.SectionCard
import com.alifinance.paymaster.core.ui.Selector
import com.alifinance.paymaster.core.ui.messageRes
import com.alifinance.paymaster.core.ui.rememberDateFormatter
import com.alifinance.paymaster.data.BudgetOverview
import com.alifinance.paymaster.data.BudgetRepository
import com.alifinance.paymaster.data.CategoryRepository
import com.alifinance.paymaster.data.ProjectRepository
import com.alifinance.paymaster.data.SettingsRepository
import com.alifinance.paymaster.data.TransactionFilter
import com.alifinance.paymaster.data.TransactionRepository
import com.alifinance.paymaster.data.ValidationException
import com.alifinance.paymaster.domain.BudgetState
import com.alifinance.paymaster.domain.BudgetStatus
import com.alifinance.paymaster.domain.Clock
import com.alifinance.paymaster.feature.transactions.transactionList
import com.alifinance.paymaster.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

fun periodRes(p: BudgetPeriod) = when (p) {
    BudgetPeriod.WEEKLY -> R.string.freq_weekly
    BudgetPeriod.MONTHLY -> R.string.freq_monthly
    BudgetPeriod.YEARLY -> R.string.freq_yearly
    BudgetPeriod.CUSTOM -> R.string.custom_period
}

@Composable
fun budgetColor(state: BudgetState): Color = when (state) {
    BudgetState.OK -> LocalPm.current.accent
    BudgetState.WARNING -> LocalPm.current.edit
    BudgetState.OVER -> LocalPm.current.delete
}

@HiltViewModel
class BudgetsViewModel @Inject constructor(repo: BudgetRepository, transactions: TransactionRepository) : ViewModel() {
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val budgets: StateFlow<List<BudgetOverview>?> =
        combine(repo.observeBudgets(), repo.observeLinks(), transactions.observeChanges()) { b, l, _ -> b to l }
            .mapLatest { (b, l) -> repo.overview(b, l) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

@Composable
fun BudgetStatusBlock(budget: BudgetEntity, status: BudgetStatus) {
    val fmt = rememberDateFormatter()
    val state = status.state(budget.alertPercent)
    val pm = LocalPm.current
    Text("${status.period.start.format(fmt)} – ${status.period.end.format(fmt)}", color = pm.textMuted, fontSize = 12.sp)
    Spacer(Modifier.height(6.dp))
    ProgressLine(Money.progress(status.spentMinor, status.limitMinor), budgetColor(state))
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.spent_of, Money.format(status.spentMinor, budget.currencyCode), Money.format(status.limitMinor, budget.currencyCode)),
            Modifier.weight(1f), color = pm.text, fontSize = 15.sp,
        )
        Text("${status.percent}%", color = budgetColor(state), fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
    if (status.remainingMinor >= 0) {
        Text(stringResource(R.string.remaining_amount, Money.format(status.remainingMinor, budget.currencyCode)), color = pm.textSecondary, fontSize = 12.sp)
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Warning, null, Modifier.size(16.dp), tint = pm.delete)
            Text(" " + stringResource(R.string.overspent_by, Money.format(-status.remainingMinor, budget.currencyCode)), color = pm.delete, fontSize = 12.sp)
        }
    }
}

@Composable
fun BudgetsScreen(nav: NavController, vm: BudgetsViewModel = hiltViewModel()) {
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val pm = LocalPm.current
    AppScaffold(
        title = stringResource(R.string.budgets),
        onBack = { nav.popBackStack() },
        floatingActionButton = { PmFab(onClick = { nav.navigate(Routes.budgetEdit()) }, Modifier.testTag("add_budget")) { Icon(PmGlyph.Add, stringResource(R.string.add)) } },
    ) { padding ->
        val l = budgets
        when {
            l == null -> LoadingState(Modifier.padding(padding))
            l.isEmpty() -> EmptyState(Icons.Default.PieChart, R.string.empty_budgets_title, R.string.empty_budgets_msg, Modifier.padding(padding))
            else -> LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(PmDimens.cardInset, 4.dp, PmDimens.cardInset, 96.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(l, key = { it.budget.id }) { o ->
                    PmCard(onClick = { nav.navigate(Routes.budget(o.budget.id)) }, modifier = Modifier.testTag("budget_${o.budget.id}")) {
                        Row(Modifier.fillMaxWidth().background(pm.listItem).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            PmIconBadge(budgetColor(o.status.state(o.budget.alertPercent)), icon = Icons.Default.PieChart, size = 28)
                            Spacer(Modifier.width(10.dp))
                            Text(o.budget.name, color = pm.text, fontSize = 17.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(stringResource(periodRes(o.budget.period)), color = pm.textSecondary, fontSize = 12.sp)
                        }
                        Column(Modifier.padding(12.dp)) { BudgetStatusBlock(o.budget, o.status) }
                    }
                }
            }
        }
    }
}

@HiltViewModel
class BudgetEditViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: BudgetRepository,
    categories: CategoryRepository,
    projects: ProjectRepository,
    settings: SettingsRepository,
    clock: Clock,
) : ViewModel() {
    private val id: Long = handle["id"] ?: 0L
    val isNew = id == 0L
    var loaded by mutableStateOf(false); private set
    var name by mutableStateOf("")
    var amount by mutableStateOf("")
    var currency by mutableStateOf("EGP")
    var period by mutableStateOf(BudgetPeriod.MONTHLY)
    var startDate by mutableStateOf(clock.today().withDayOfMonth(1))
    var endDate by mutableStateOf<java.time.LocalDate?>(null)
    var alertPercent by mutableFloatStateOf(80f)
    var projectId by mutableStateOf<Long?>(null)
    val selectedCategories = mutableStateListOf<Long>()
    var error by mutableStateOf<Throwable?>(null)
    private var original: BudgetEntity? = null
    private val _done = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
    val done = _done.asSharedFlow()

    val expenseCategories: StateFlow<List<CategoryEntity>> = categories.observeCategories()
        .mapLatest { l -> l.filter { it.kind == CategoryKind.EXPENSE && !it.archived } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val projects: StateFlow<List<ProjectEntity>> = projects.observeActive().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch {
            val b = repo.get(id)
            if (b != null) {
                original = b
                name = b.name; amount = Money.toInput(b.amountMinor, b.currencyCode); currency = b.currencyCode
                period = b.period; startDate = b.startDate; endDate = b.endDate; alertPercent = b.alertPercent.toFloat()
                projectId = b.projectId
                selectedCategories.addAll(repo.categoryIds(id))
            } else {
                currency = settings.current().defaultCurrency
            }
            loaded = true
        }
    }

    fun toggle(catId: Long) { if (catId in selectedCategories) selectedCategories.remove(catId) else selectedCategories.add(catId) }

    fun save() = viewModelScope.launch {
        error = null
        try {
            val minor = Money.parse(amount, currency) ?: throw ValidationException(ValidationException.Reason.AMOUNT_REQUIRED)
            val base = original ?: BudgetEntity(name = name, amountMinor = minor, currencyCode = currency, period = period, startDate = startDate)
            repo.save(
                base.copy(name = name, amountMinor = minor, currencyCode = currency, period = period, startDate = startDate, endDate = endDate,
                    alertPercent = alertPercent.toInt(), projectId = projectId),
                selectedCategories.toList(),
            )
            _done.tryEmit(false)
        } catch (e: Exception) { error = e }
    }

    fun delete() = viewModelScope.launch { repo.delete(id); _done.tryEmit(true) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BudgetEditScreen(nav: NavController, vm: BudgetEditViewModel = hiltViewModel()) {
    val categories by vm.expenseCategories.collectAsStateWithLifecycle()
    val projects by vm.projects.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.done.collect { deleted -> if (deleted) nav.popBackStack(Routes.BUDGETS, false) else nav.popBackStack() } }
    AppScaffold(
        title = stringResource(if (vm.isNew) R.string.new_budget else R.string.edit_budget),
        onBack = { nav.popBackStack() },
        actions = { if (!vm.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(PmGlyph.Delete, stringResource(R.string.delete)) } },
    ) { padding ->
        if (!vm.loaded) { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        PmFormColumn(padding) {
            PmTextField(vm.name, { vm.name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("budget_name"))
            MoneyField(vm.amount, { vm.amount = it }, stringResource(R.string.budget_limit), vm.currency, Modifier.testTag("budget_amount"))
            CurrencySelector(stringResource(R.string.currency), vm.currency, { vm.currency = it })
            Selector(stringResource(R.string.period), BudgetPeriod.entries, vm.period, { stringResource(periodRes(it)) }, { vm.period = it })
            DateField(stringResource(R.string.start_date), vm.startDate, { it?.let { d -> vm.startDate = d } })
            if (vm.period == BudgetPeriod.CUSTOM) DateField(stringResource(R.string.end_date), vm.endDate, { vm.endDate = it })
            PmCaption(stringResource(R.string.alert_at_percent, vm.alertPercent.toInt()))
            Slider(vm.alertPercent, { vm.alertPercent = it }, valueRange = 10f..100f, steps = 17, modifier = Modifier.padding(horizontal = 12.dp))
            PmDivider()
            if (projects.isNotEmpty()) Selector(stringResource(R.string.project), projects, projects.firstOrNull { it.id == vm.projectId }, { it.name },
                { vm.projectId = it.id }, noneLabel = stringResource(R.string.all_projects), onNone = { vm.projectId = null })
            PmCaption(stringResource(R.string.budget_categories) + " · " + stringResource(R.string.budget_categories_hint))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 12.dp)) {
                categories.forEach { c -> FilterChip(c.id in vm.selectedCategories, { vm.toggle(c.id) }, { Text(c.name) }) }
            }
            vm.error?.let { Box(Modifier.padding(12.dp)) { PmFormError(it) } }
            PmSaveButton(onClick = { vm.save() })
        }
    }
    if (confirmDelete) ConfirmDialog(stringResource(R.string.delete_budget_title), stringResource(R.string.delete_budget_msg), onConfirm = { vm.delete() }, onDismiss = { confirmDelete = false })
}

data class BudgetDetail(val budget: BudgetEntity, val history: List<BudgetStatus>, val rows: List<TransactionRow>)

@HiltViewModel
class BudgetDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: BudgetRepository,
    private val transactions: TransactionRepository,
) : ViewModel() {
    val id: Long = checkNotNull(handle["id"])

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val detail: StateFlow<BudgetDetail?> = combine(repo.observeBudgets(), repo.observeLinks(), transactions.observeChanges()) { b, _, _ -> b }
        .mapLatest { list ->
            val b = list.firstOrNull { it.id == id } ?: return@mapLatest null
            val history = repo.history(id, 12)
            val cats = repo.categoryIds(id).toSet()
            val current = history.first().period
            val rows = transactions.rows(TransactionFilter(types = setOf(TransactionType.EXPENSE), from = current.start, to = current.end, projectId = b.projectId))
                .filter { it.currencyCode == b.currencyCode && (cats.isEmpty() || it.categoryId in cats) }
            BudgetDetail(b, history, rows)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

@Composable
fun BudgetDetailScreen(nav: NavController, vm: BudgetDetailViewModel = hiltViewModel()) {
    val d by vm.detail.collectAsStateWithLifecycle()
    val fmt = rememberDateFormatter()
    AppScaffold(
        title = d?.budget?.name ?: "",
        onBack = { nav.popBackStack() },
        actions = { IconButton(onClick = { nav.navigate(Routes.budgetEdit(vm.id)) }) { Icon(PmGlyph.Edit, stringResource(R.string.edit)) } },
    ) { padding ->
        val detail = d ?: run { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        val pm = LocalPm.current
        val inset = Modifier.padding(horizontal = PmDimens.cardInset)
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                PmSectionHeader(stringResource(R.string.current_period), Icons.Default.PieChart, inset)
                PmCard(inset) { Column(Modifier.padding(12.dp)) { BudgetStatusBlock(detail.budget, detail.history.first()) } }
            }
            if (detail.history.size > 1) item {
                PmSectionHeader(stringResource(R.string.budget_history), null, inset)
                PmCard(inset) {
                    detail.history.drop(1).forEach { h ->
                        val state = h.state(detail.budget.alertPercent)
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Row {
                                Text("${h.period.start.format(fmt)} – ${h.period.end.format(fmt)}", Modifier.weight(1f), color = pm.textSecondary, fontSize = 12.sp)
                                AmountText(h.spentMinor, detail.budget.currencyCode, color = budgetColor(state))
                            }
                            ProgressLine(Money.progress(h.spentMinor, h.limitMinor), budgetColor(state))
                        }
                        PmDivider()
                    }
                }
            }
            item { PmSectionHeader(stringResource(R.string.transactions_this_period), Icons.AutoMirrored.Filled.ReceiptLong, inset) }
            if (detail.rows.isEmpty()) item { PmCard(inset) { Text(stringResource(R.string.no_expenses_period), color = pm.textSecondary, modifier = Modifier.padding(12.dp)) } }
            transactionList(detail.rows, fmt) { nav.navigate(Routes.transaction(it.id)) }
        }
    }
}
