package com.alifinance.paymaster.feature.projects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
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
import com.alifinance.paymaster.core.database.entity.ProjectEntity
import com.alifinance.paymaster.core.database.entity.TransactionType
import com.alifinance.paymaster.core.database.model.ProjectWithTotals
import com.alifinance.paymaster.core.database.model.TransactionRow
import com.alifinance.paymaster.core.ui.AmountText
import com.alifinance.paymaster.core.ui.AppScaffold
import com.alifinance.paymaster.core.ui.ColorPicker
import com.alifinance.paymaster.core.ui.ConfirmDialog
import com.alifinance.paymaster.core.ui.CurrencyChoices
import com.alifinance.paymaster.core.ui.DateField
import com.alifinance.paymaster.core.ui.DonutChart
import com.alifinance.paymaster.core.ui.EmptyState
import com.alifinance.paymaster.core.ui.LabeledValue
import com.alifinance.paymaster.core.ui.LoadingState
import com.alifinance.paymaster.core.ui.LocalSemantic
import com.alifinance.paymaster.core.ui.MoneyField
import com.alifinance.paymaster.core.ui.PaletteColors
import com.alifinance.paymaster.core.ui.ProgressLine
import com.alifinance.paymaster.core.ui.SectionCard
import com.alifinance.paymaster.core.ui.Selector
import com.alifinance.paymaster.core.ui.Slice
import com.alifinance.paymaster.core.ui.colorOr
import com.alifinance.paymaster.core.ui.messageRes
import com.alifinance.paymaster.core.ui.rememberDateFormatter
import com.alifinance.paymaster.core.ui.signedColor
import com.alifinance.paymaster.data.ProjectRepository
import com.alifinance.paymaster.data.SettingsRepository
import com.alifinance.paymaster.data.TransactionRepository
import com.alifinance.paymaster.data.ValidationException
import com.alifinance.paymaster.domain.ProjectSummary
import com.alifinance.paymaster.feature.transactions.transactionList
import com.alifinance.paymaster.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class ProjectsViewModel @Inject constructor(repo: ProjectRepository) : ViewModel() {
    val projects: StateFlow<List<ProjectWithTotals>?> = repo.observeProjects().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

@Composable
fun ProjectSummaryBlock(p: ProjectWithTotals) {
    val s = ProjectSummary(p.incomeMinor, p.expenseMinor, p.project.budgetMinor)
    val sem = LocalSemantic.current
    val cur = p.project.currencyCode
    Row(Modifier.fillMaxWidth()) {
        LabeledValue(stringResource(R.string.income), Modifier.weight(1f)) { AmountText(s.incomeMinor, cur, color = sem.income) }
        LabeledValue(stringResource(R.string.expenses), Modifier.weight(1f)) { AmountText(s.expenseMinor, cur, color = sem.expense) }
        LabeledValue(stringResource(R.string.balance), Modifier.weight(1f)) { AmountText(s.balanceMinor, cur, color = signedColor(s.balanceMinor), modifier = Modifier.testTag("project_balance")) }
    }
    s.budgetMinor?.let { budget ->
        Spacer(Modifier.height(8.dp))
        ProgressLine(Money.progress(s.expenseMinor, budget), if (s.expenseMinor > budget) sem.expense else MaterialTheme.colorScheme.primary)
        Text(
            stringResource(R.string.spent_of, Money.format(s.expenseMinor, cur), Money.format(budget, cur)) + " (${s.budgetPercent}%)",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
fun ProjectsScreen(nav: NavController, vm: ProjectsViewModel = hiltViewModel()) {
    val projects by vm.projects.collectAsStateWithLifecycle()
    AppScaffold(
        title = stringResource(R.string.projects),
        onBack = { nav.popBackStack() },
        floatingActionButton = { PmFab(onClick = { nav.navigate(Routes.projectEdit()) }, Modifier.testTag("add_project")) { Icon(PmGlyph.Add, stringResource(R.string.add)) } },
    ) { padding ->
        val l = projects
        when {
            l == null -> LoadingState(Modifier.padding(padding))
            l.isEmpty() -> EmptyState(Icons.Default.Work, R.string.empty_projects_title, R.string.empty_projects_msg, Modifier.padding(padding))
            else -> LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(8.dp, 4.dp, 8.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(l, key = { it.project.id }) { p ->
                    SectionCard(
                        title = p.project.name + if (p.project.archived) " · " + stringResource(R.string.archived) else "",
                        onClick = { nav.navigate(Routes.project(p.project.id)) },
                    ) { ProjectSummaryBlock(p) }
                }
            }
        }
    }
}

@HiltViewModel
class ProjectEditViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: ProjectRepository,
    settings: SettingsRepository,
) : ViewModel() {
    private val id: Long = handle["id"] ?: 0L
    val isNew = id == 0L
    var loaded by mutableStateOf(false); private set
    var name by mutableStateOf("")
    var description by mutableStateOf("")
    var currency by mutableStateOf("EGP")
    var budget by mutableStateOf("")
    var startDate by mutableStateOf<java.time.LocalDate?>(null)
    var endDate by mutableStateOf<java.time.LocalDate?>(null)
    var color by mutableIntStateOf(PaletteColors[2])
    var archived by mutableStateOf(false)
    var error by mutableStateOf<Throwable?>(null)
    private var original: ProjectEntity? = null
    private val _done = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
    val done = _done.asSharedFlow()

    init {
        viewModelScope.launch {
            val p = repo.get(id)
            if (p != null) {
                original = p
                name = p.name; description = p.description; currency = p.currencyCode
                budget = p.budgetMinor?.let { Money.toInput(it, p.currencyCode) }.orEmpty()
                startDate = p.startDate; endDate = p.endDate; if (p.color != 0) color = p.color; archived = p.archived
            } else currency = settings.current().defaultCurrency
            loaded = true
        }
    }

    fun save() = viewModelScope.launch {
        error = null
        try {
            val budgetMinor = if (budget.isBlank()) null else Money.parse(budget, currency) ?: throw ValidationException(ValidationException.Reason.AMOUNT_REQUIRED)
            val base = original ?: ProjectEntity(name = name, currencyCode = currency)
            repo.save(base.copy(name = name, description = description, currencyCode = currency, budgetMinor = budgetMinor, startDate = startDate, endDate = endDate, color = color, archived = archived))
            _done.tryEmit(false)
        } catch (e: Exception) { error = e }
    }

    fun delete() = viewModelScope.launch { repo.delete(id); _done.tryEmit(true) }
}

@Composable
fun ProjectEditScreen(nav: NavController, vm: ProjectEditViewModel = hiltViewModel()) {
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.done.collect { deleted -> if (deleted) nav.popBackStack(Routes.PROJECTS, false) else nav.popBackStack() } }
    AppScaffold(
        title = stringResource(if (vm.isNew) R.string.new_project else R.string.edit_project),
        onBack = { nav.popBackStack() },
        actions = { if (!vm.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(PmGlyph.Delete, stringResource(R.string.delete)) } },
    ) { padding ->
        if (!vm.loaded) { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        PmFormColumn(padding) {
            PmTextField(vm.name, { vm.name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("project_name"))
            PmTextField(vm.description, { vm.description = it }, label = { Text(stringResource(R.string.description)) }, minLines = 2, modifier = Modifier.fillMaxWidth())
            com.alifinance.paymaster.core.ui.CurrencySelector(stringResource(R.string.currency), vm.currency, { vm.currency = it })
            MoneyField(vm.budget, { vm.budget = it }, stringResource(R.string.project_budget_optional), vm.currency)
            DateField(stringResource(R.string.start_date), vm.startDate, { vm.startDate = it }, clearable = true)
            DateField(stringResource(R.string.end_date), vm.endDate, { vm.endDate = it }, clearable = true)
            PmCaption(stringResource(R.string.color))
            ColorPicker(vm.color) { vm.color = it }
            if (!vm.isNew) PmSwitchRow(stringResource(R.string.archive_project), null, vm.archived) { vm.archived = it }
            PmCaption(stringResource(R.string.project_hint))
            vm.error?.let { Box(Modifier.padding(12.dp)) { PmFormError(it) } }
            PmSaveButton(onClick = { vm.save() })
        }
    }
    if (confirmDelete) ConfirmDialog(stringResource(R.string.delete_project_title), stringResource(R.string.delete_project_msg), onConfirm = { vm.delete() }, onDismiss = { confirmDelete = false })
}

@HiltViewModel
class ProjectDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    repo: ProjectRepository,
    transactions: TransactionRepository,
) : ViewModel() {
    val id: Long = checkNotNull(handle["id"])
    val project = repo.observeProject(id).map { it.firstOrNull() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val rows: StateFlow<List<TransactionRow>?> = transactions.observeForProject(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

@Composable
fun ProjectDetailScreen(nav: NavController, vm: ProjectDetailViewModel = hiltViewModel()) {
    val project by vm.project.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val fmt = rememberDateFormatter()
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    AppScaffold(
        title = project?.project?.name ?: "",
        onBack = { nav.popBackStack() },
        actions = { IconButton(onClick = { nav.navigate(Routes.projectEdit(vm.id)) }) { Icon(PmGlyph.Edit, stringResource(R.string.edit)) } },
        floatingActionButton = { PmFab(onClick = { nav.navigate(Routes.txEdit(projectId = vm.id)) }) { Icon(PmGlyph.Add, stringResource(R.string.add_transaction)) } },
    ) { padding ->
        val p = project
        val r = rows
        if (p == null || r == null) { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
            item {
                SectionCard(Modifier.padding(horizontal = 8.dp), title = stringResource(R.string.project_report)) {
                    if (p.project.description.isNotBlank()) Text(p.project.description, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
                    if (p.project.startDate != null || p.project.endDate != null) {
                        Text(listOfNotNull(p.project.startDate?.format(fmt), p.project.endDate?.format(fmt)).joinToString(" – "), style = MaterialTheme.typography.bodySmall)
                    }
                    ProjectSummaryBlock(p)
                }
            }
            val expenses = r.filter { it.type == TransactionType.EXPENSE && it.currencyCode == p.project.currencyCode }
            if (expenses.isNotEmpty()) item {
                val unc = stringResource(R.string.uncategorized)
                val fallback = MaterialTheme.colorScheme.outline
                val slices = expenses.groupBy { it.categoryId }.map { (cid, items) ->
                    Slice(cid ?: -1L, items.first().categoryName ?: unc, items.sumOf { it.amountMinor }, colorOr(items.first().categoryColor, fallback))
                }.sortedByDescending { it.value }
                SectionCard(Modifier.padding(horizontal = 8.dp), title = stringResource(R.string.expense_breakdown)) {
                    DonutChart(slices, p.project.currencyCode, selected, { selected = it }, stringResource(R.string.expenses))
                }
            }
            item { PmSectionHeader(stringResource(R.string.nav_transactions), Icons.AutoMirrored.Filled.ReceiptLong, Modifier.padding(horizontal = 8.dp)) }
            if (r.isEmpty()) item { EmptyState(Icons.Default.Work, R.string.empty_tx_title, R.string.empty_project_tx_msg) }
            val shown = if (selected == null) r else r.filter { (it.categoryId ?: -1L) == selected && it.type == TransactionType.EXPENSE }
            transactionList(shown, fmt) { nav.navigate(Routes.transaction(it.id)) }
        }
    }
}
