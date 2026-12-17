package com.alifinance.paymaster.feature.goals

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Savings
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.alifinance.paymaster.core.ui.CurrencySelector
import com.alifinance.paymaster.core.ui.PmOutlineButton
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
import com.alifinance.paymaster.core.database.entity.AccountEntity
import com.alifinance.paymaster.core.database.entity.GoalContributionEntity
import com.alifinance.paymaster.core.database.entity.GoalEntity
import com.alifinance.paymaster.core.database.model.GoalWithProgress
import com.alifinance.paymaster.core.ui.AmountText
import com.alifinance.paymaster.core.ui.AppScaffold
import com.alifinance.paymaster.core.ui.ColorPicker
import com.alifinance.paymaster.core.ui.ConfirmDialog
import com.alifinance.paymaster.core.ui.CurrencyChoices
import com.alifinance.paymaster.core.ui.DateField
import com.alifinance.paymaster.core.ui.EmptyState
import com.alifinance.paymaster.core.ui.LoadingState
import com.alifinance.paymaster.core.ui.LocalSemantic
import com.alifinance.paymaster.core.ui.MoneyField
import com.alifinance.paymaster.core.ui.PaletteColors
import com.alifinance.paymaster.core.ui.ProgressLine
import com.alifinance.paymaster.core.ui.SectionCard
import com.alifinance.paymaster.core.ui.Selector
import com.alifinance.paymaster.core.ui.colorOr
import com.alifinance.paymaster.core.ui.messageRes
import com.alifinance.paymaster.core.ui.rememberDateFormatter
import com.alifinance.paymaster.data.AccountRepository
import com.alifinance.paymaster.data.GoalRepository
import com.alifinance.paymaster.data.SettingsRepository
import com.alifinance.paymaster.data.ValidationException
import com.alifinance.paymaster.domain.Clock
import com.alifinance.paymaster.domain.GoalProgress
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
class GoalsViewModel @Inject constructor(repo: GoalRepository, val clock: Clock) : ViewModel() {
    val goals: StateFlow<List<GoalWithProgress>?> = repo.observeGoals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

@Composable
fun GoalProgressBlock(g: GoalWithProgress, clock: Clock) {
    val p = GoalProgress(g.goal.targetMinor, g.savedMinor, g.goal.targetDate, clock.today())
    val fmt = rememberDateFormatter()
    val pm = LocalPm.current
    val done = g.goal.completedAt != null
    ProgressLine(Money.progress(g.savedMinor, g.goal.targetMinor), if (done) pm.income else colorOr(g.goal.color, pm.accent))
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.saved_of, Money.format(g.savedMinor, g.goal.currencyCode), Money.format(g.goal.targetMinor, g.goal.currencyCode)), Modifier.weight(1f), color = pm.text, fontSize = 15.sp)
        Text("${p.percent}%", color = pm.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
    if (done) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CheckCircle, null, Modifier.size(16.dp), tint = pm.income)
            Text(" " + stringResource(R.string.goal_completed), color = pm.income, fontSize = 13.sp)
        }
    } else {
        Text(stringResource(R.string.remaining_amount, Money.format(p.remainingMinor, g.goal.currencyCode)), color = pm.textSecondary, fontSize = 12.sp)
        g.goal.targetDate?.let { d ->
            val monthly = p.monthlyNeededMinor
            Text(
                stringResource(R.string.target_date_value, d.format(fmt)) +
                    (monthly?.let { "  ·  " + stringResource(R.string.monthly_needed, Money.format(it, g.goal.currencyCode)) } ?: ""),
                color = pm.textMuted, fontSize = 12.sp,
            )
        }
    }
}

@Composable
fun GoalsScreen(nav: NavController, vm: GoalsViewModel = hiltViewModel()) {
    val goals by vm.goals.collectAsStateWithLifecycle()
    val pm = LocalPm.current
    AppScaffold(
        title = stringResource(R.string.goals),
        onBack = { nav.popBackStack() },
        floatingActionButton = { PmFab(onClick = { nav.navigate(Routes.goalEdit()) }, Modifier.testTag("add_goal")) { Icon(PmGlyph.Add, stringResource(R.string.add)) } },
    ) { padding ->
        val l = goals
        when {
            l == null -> LoadingState(Modifier.padding(padding))
            l.isEmpty() -> EmptyState(Icons.Default.Flag, R.string.empty_goals_title, R.string.empty_goals_msg, Modifier.padding(padding))
            else -> LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(PmDimens.cardInset, 4.dp, PmDimens.cardInset, 96.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(l, key = { it.goal.id }) { g ->
                    PmCard(onClick = { nav.navigate(Routes.goal(g.goal.id)) }, modifier = Modifier.testTag("goal_${g.goal.id}")) {
                        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            PmIconBadge(colorOr(g.goal.color, pm.accent), icon = Icons.Default.Flag, size = 34)
                            Spacer(Modifier.width(10.dp))
                            Text(g.goal.name, color = pm.text, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Column(Modifier.padding(12.dp)) { GoalProgressBlock(g, vm.clock) }
                    }
                }
            }
        }
    }
}

@HiltViewModel
class GoalEditViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: GoalRepository,
    accounts: AccountRepository,
    settings: SettingsRepository,
) : ViewModel() {
    private val id: Long = handle["id"] ?: 0L
    val isNew = id == 0L
    var loaded by mutableStateOf(false); private set
    var name by mutableStateOf("")
    var target by mutableStateOf("")
    var currency by mutableStateOf("EGP")
    var targetDate by mutableStateOf<java.time.LocalDate?>(null)
    var accountId by mutableStateOf<Long?>(null)
    var note by mutableStateOf("")
    var color by mutableIntStateOf(PaletteColors[1])
    var error by mutableStateOf<Throwable?>(null)
    private var original: GoalEntity? = null
    private val _done = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
    val done = _done.asSharedFlow()
    val accounts: StateFlow<List<AccountEntity>> = accounts.observeAccounts(false).map { l -> l.map { it.account } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch {
            val g = repo.get(id)
            if (g != null) {
                original = g
                name = g.name; target = Money.toInput(g.targetMinor, g.currencyCode); currency = g.currencyCode
                targetDate = g.targetDate; accountId = g.accountId; note = g.note; if (g.color != 0) color = g.color
            } else currency = settings.current().defaultCurrency
            loaded = true
        }
    }

    fun save() = viewModelScope.launch {
        error = null
        try {
            val minor = Money.parse(target, currency) ?: throw ValidationException(ValidationException.Reason.AMOUNT_REQUIRED)
            val base = original ?: GoalEntity(name = name, targetMinor = minor, currencyCode = currency)
            repo.save(base.copy(name = name, targetMinor = minor, currencyCode = currency, targetDate = targetDate, accountId = accountId, note = note, color = color))
            _done.tryEmit(false)
        } catch (e: Exception) { error = e }
    }

    fun delete() = viewModelScope.launch { repo.delete(id); _done.tryEmit(true) }
}

@Composable
fun GoalEditScreen(nav: NavController, vm: GoalEditViewModel = hiltViewModel()) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.done.collect { deleted -> if (deleted) nav.popBackStack(Routes.GOALS, false) else nav.popBackStack() } }
    AppScaffold(
        title = stringResource(if (vm.isNew) R.string.new_goal else R.string.edit_goal),
        onBack = { nav.popBackStack() },
        actions = { if (!vm.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(PmGlyph.Delete, stringResource(R.string.delete)) } },
    ) { padding ->
        if (!vm.loaded) { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        PmFormColumn(padding) {
            PmTextField(vm.name, { vm.name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("goal_name"))
            MoneyField(vm.target, { vm.target = it }, stringResource(R.string.target_amount), vm.currency, Modifier.testTag("goal_target"))
            CurrencySelector(stringResource(R.string.currency), vm.currency, { vm.currency = it })
            DateField(stringResource(R.string.target_date), vm.targetDate, { vm.targetDate = it }, clearable = true)
            if (accounts.isNotEmpty()) Selector(stringResource(R.string.savings_account), accounts, accounts.firstOrNull { it.id == vm.accountId }, { it.name },
                { vm.accountId = it.id }, noneLabel = stringResource(R.string.none), onNone = { vm.accountId = null })
            PmTextField(vm.note, { vm.note = it }, label = { Text(stringResource(R.string.note)) }, modifier = Modifier.fillMaxWidth())
            PmCaption(stringResource(R.string.color))
            ColorPicker(vm.color) { vm.color = it }
            vm.error?.let { Box(Modifier.padding(12.dp)) { PmFormError(it) } }
            PmSaveButton(onClick = { vm.save() })
        }
    }
    if (confirmDelete) ConfirmDialog(stringResource(R.string.delete_goal_title), stringResource(R.string.delete_goal_msg), onConfirm = { vm.delete() }, onDismiss = { confirmDelete = false })
}

@HiltViewModel
class GoalDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: GoalRepository,
    val clock: Clock,
) : ViewModel() {
    val id: Long = checkNotNull(handle["id"])
    val goal = repo.observeGoal(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val contributions: StateFlow<List<GoalContributionEntity>> = repo.observeContributions(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    var error by mutableStateOf<Throwable?>(null)

    fun add(amountText: String, currency: String, withdraw: Boolean, date: java.time.LocalDate, note: String, onOk: () -> Unit) = viewModelScope.launch {
        error = null
        try {
            val minor = Money.parse(amountText, currency) ?: throw ValidationException(ValidationException.Reason.AMOUNT_REQUIRED)
            if (minor <= 0) throw ValidationException(ValidationException.Reason.AMOUNT_NOT_POSITIVE)
            repo.addContribution(id, if (withdraw) -minor else minor, date, note)
            onOk()
        } catch (e: Exception) { error = e }
    }

    fun remove(c: GoalContributionEntity) = viewModelScope.launch { runCatching { repo.deleteContribution(c) } }
    fun setCompleted(done: Boolean) = viewModelScope.launch { repo.setCompleted(id, done) }
}

@Composable
fun GoalDetailScreen(nav: NavController, vm: GoalDetailViewModel = hiltViewModel()) {
    val goal by vm.goal.collectAsStateWithLifecycle()
    val contributions by vm.contributions.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<Boolean?>(null) } // true = withdraw
    val fmt = rememberDateFormatter()
    val sem = LocalSemantic.current
    AppScaffold(
        title = goal?.goal?.name ?: "",
        onBack = { nav.popBackStack() },
        actions = { IconButton(onClick = { nav.navigate(Routes.goalEdit(vm.id)) }) { Icon(PmGlyph.Edit, stringResource(R.string.edit)) } },
    ) { padding ->
        val g = goal ?: run { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        val pm = LocalPm.current
        val inset = Modifier.padding(horizontal = PmDimens.cardInset)
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                PmCard(inset.padding(top = 4.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        GoalProgressBlock(g, vm.clock)
                        if (g.goal.note.isNotBlank()) Text(g.goal.note, color = pm.textSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PmButton(onClick = { dialog = false }, Modifier.weight(1f).testTag("contribute")) { Icon(PmGlyph.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.contribute)) }
                            PmOutlineButton(onClick = { dialog = true }, Modifier.weight(1f), enabled = g.savedMinor > 0) { Icon(Icons.Default.Remove, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.withdraw)) }
                        }
                        TextButton(onClick = { vm.setCompleted(g.goal.completedAt == null) }) {
                            Text(stringResource(if (g.goal.completedAt == null) R.string.mark_complete else R.string.reopen_goal).uppercase(), color = pm.accent)
                        }
                    }
                }
            }
            item { PmSectionHeader(stringResource(R.string.contributions), Icons.Default.Savings, inset) }
            if (contributions.isEmpty()) item { PmCard(inset) { Text(stringResource(R.string.no_contributions), color = pm.textSecondary, modifier = Modifier.padding(12.dp)) } }
            item {
                if (contributions.isNotEmpty()) PmCard(inset) {
                    contributions.forEach { c ->
                        PmRow(c.date.format(fmt) + if (c.note.isNotBlank()) " · ${c.note}" else "", chevron = false) {
                            AmountText(c.amountMinor, g.goal.currencyCode, color = if (c.amountMinor >= 0) pm.income else pm.expense, showSign = true)
                            IconButton(onClick = { vm.remove(c) }) { Icon(PmGlyph.Delete, stringResource(R.string.delete), tint = pm.textSecondary) }
                        }
                    }
                }
            }
        }
        dialog?.let { withdraw ->
            ContributionDialog(withdraw, g.goal.currencyCode, vm, onDismiss = { dialog = null })
        }
    }
}

@Composable
private fun ContributionDialog(withdraw: Boolean, currency: String, vm: GoalDetailViewModel, onDismiss: () -> Unit) {
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(vm.clock.today()) }
    val pm = LocalPm.current
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(PmDimens.cardRadius),
        containerColor = pm.card,
        title = { Text(stringResource(if (withdraw) R.string.withdraw else R.string.contribute), color = pm.text) },
        text = {
            Column {
                MoneyField(amount, { amount = it }, stringResource(R.string.amount), currency, Modifier.testTag("contribution_amount"))
                DateField(stringResource(R.string.date), date, { it?.let { d -> date = d } })
                PmTextField(note, { note = it }, label = { Text(stringResource(R.string.note)) }, singleLine = true)
                vm.error?.let { Box(Modifier.padding(12.dp)) { PmFormError(it) } }
            }
        },
        confirmButton = { TextButton(onClick = { vm.add(amount, currency, withdraw, date, note, onDismiss) }, Modifier.testTag("contribution_save")) { Text(stringResource(R.string.save).uppercase(), color = pm.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel).uppercase(), color = pm.accent) } },
    )
}

