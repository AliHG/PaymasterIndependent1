package com.alifinance.paymaster.feature.schedules

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.alifinance.paymaster.feature.transactions.segmentShape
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
import com.alifinance.paymaster.core.database.entity.CategoryKind
import com.alifinance.paymaster.core.database.entity.Frequency
import com.alifinance.paymaster.core.database.entity.ScheduleKind
import com.alifinance.paymaster.core.database.entity.ScheduledTransactionEntity
import com.alifinance.paymaster.core.ui.AmountText
import com.alifinance.paymaster.core.ui.AppScaffold
import com.alifinance.paymaster.core.ui.ConfirmDialog
import com.alifinance.paymaster.core.ui.DateField
import com.alifinance.paymaster.core.ui.EmptyState
import com.alifinance.paymaster.core.ui.LoadingState
import com.alifinance.paymaster.core.ui.LocalSemantic
import com.alifinance.paymaster.core.ui.MoneyField
import com.alifinance.paymaster.core.ui.Selector
import com.alifinance.paymaster.core.ui.messageRes
import com.alifinance.paymaster.core.ui.rememberDateFormatter
import com.alifinance.paymaster.data.AccountRepository
import com.alifinance.paymaster.data.CategoryRepository
import com.alifinance.paymaster.data.ProjectRepository
import com.alifinance.paymaster.data.ScheduleRepository
import com.alifinance.paymaster.data.ValidationException
import com.alifinance.paymaster.domain.Clock
import com.alifinance.paymaster.feature.transactions.Lookups
import com.alifinance.paymaster.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

fun frequencyRes(f: Frequency) = when (f) {
    Frequency.DAILY -> R.string.freq_daily
    Frequency.WEEKLY -> R.string.freq_weekly
    Frequency.MONTHLY -> R.string.freq_monthly
    Frequency.YEARLY -> R.string.freq_yearly
}

@Composable
fun recurrenceText(f: Frequency, interval: Int): String = if (interval <= 1) stringResource(frequencyRes(f)) else when (f) {
    Frequency.DAILY -> pluralStringResource(R.plurals.every_n_days, interval, interval)
    Frequency.WEEKLY -> pluralStringResource(R.plurals.every_n_weeks, interval, interval)
    Frequency.MONTHLY -> pluralStringResource(R.plurals.every_n_months, interval, interval)
    Frequency.YEARLY -> pluralStringResource(R.plurals.every_n_years, interval, interval)
}

@HiltViewModel
class SchedulesViewModel @Inject constructor(
    private val repo: ScheduleRepository,
    accounts: AccountRepository,
) : ViewModel() {
    val schedules: StateFlow<List<ScheduledTransactionEntity>?> = repo.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val accountCurrency: StateFlow<Map<Long, Pair<String, String>>> = accounts.observeAccounts()
        .map { l -> l.associate { it.account.id to (it.account.name to it.account.currencyCode) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
    val messages = MutableSharedFlow<Int>(extraBufferCapacity = 4)

    fun setPaused(id: Long, paused: Boolean) = viewModelScope.launch { repo.setPaused(id, paused) }
    fun skip(id: Long) = viewModelScope.launch { repo.skipNext(id); messages.tryEmit(R.string.schedule_skipped) }
    fun postNow(id: Long) = viewModelScope.launch {
        runCatching { repo.postNext(id) }
            .onSuccess { messages.tryEmit(if (it != null) R.string.schedule_posted else R.string.schedule_finished) }
            .onFailure { messages.tryEmit(it.messageRes()) }
    }
}

@Composable
fun SchedulesScreen(nav: NavController, vm: SchedulesViewModel = hiltViewModel()) {
    val list by vm.schedules.collectAsStateWithLifecycle()
    val accounts by vm.accountCurrency.collectAsStateWithLifecycle()
    val fmt = rememberDateFormatter()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(context.getString(it)) } }
    val sem = LocalSemantic.current
    AppScaffold(
        title = stringResource(R.string.nav_scheduled),
        onBack = { nav.popBackStack() },
        snackbar = snackbar,
        floatingActionButton = { PmFab(onClick = { nav.navigate(Routes.scheduleEdit()) }) { Icon(PmGlyph.Add, stringResource(R.string.add)) } },
    ) { padding ->
        val l = list
        when {
            l == null -> LoadingState(Modifier.padding(padding))
            l.isEmpty() -> EmptyState(Icons.Default.EventRepeat, R.string.empty_schedules_title, R.string.empty_schedules_msg, Modifier.padding(padding))
            else -> LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
                items(l, key = { it.id }) { s ->
                    var menu by remember { mutableStateOf(false) }
                    val (accName, cur) = accounts[s.accountId] ?: ("" to "USD")
                    val status = when {
                        s.nextDate == null -> stringResource(R.string.schedule_ended)
                        s.paused -> stringResource(R.string.paused)
                        else -> stringResource(R.string.next_on, s.nextDate.format(fmt))
                    }
                    val pm = LocalPm.current
                    val idx = l.indexOf(s)
                    Column(
                        Modifier.padding(horizontal = PmDimens.cardInset).padding(top = if (idx == 0) 4.dp else 0.dp)
                            .clip(segmentShape(idx == 0, idx == l.lastIndex)).background(pm.card)
                            .clickable { nav.navigate(Routes.scheduleEdit(s.id)) }.testTag("schedule_${s.id}"),
                    ) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 10.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            val color = when (s.kind) { ScheduleKind.INCOME -> pm.income; ScheduleKind.EXPENSE -> pm.expense; else -> pm.textSecondary }
                            PmIconBadge(if (s.paused || s.nextDate == null) pm.textMuted else color, icon = if (s.kind == ScheduleKind.TRANSFER) PmGlyph.Transfer else Icons.Default.EventRepeat, size = 36)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.note.ifBlank { stringResource(kindRes(s.kind)) }, color = pm.text, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(recurrenceText(s.frequency, s.interval) + " · " + accName, color = pm.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(status, color = if (s.paused) pm.edit else pm.textMuted, fontSize = 12.sp)
                            }
                            AmountText(s.amountMinor, cur, color = if (s.kind == ScheduleKind.TRANSFER) pm.text else color)
                            IconButton(onClick = { menu = true }) { Icon(PmGlyph.More, stringResource(R.string.more_options), tint = pm.textSecondary) }
                            DropdownMenu(menu, { menu = false }, containerColor = pm.card) {
                                if (s.nextDate != null) {
                                    DropdownMenuItem({ Text(stringResource(R.string.post_now)) }, { menu = false; vm.postNow(s.id) })
                                    DropdownMenuItem({ Text(stringResource(R.string.skip_next)) }, { menu = false; vm.skip(s.id) })
                                    DropdownMenuItem(
                                        { Text(stringResource(if (s.paused) R.string.resume else R.string.pause)) },
                                        { menu = false; vm.setPaused(s.id, !s.paused) },
                                    )
                                }
                                DropdownMenuItem({ Text(stringResource(R.string.edit)) }, { menu = false; nav.navigate(Routes.scheduleEdit(s.id)) })
                            }
                        }
                        PmDivider()
                    }
                }
            }
        }
    }
}

fun kindRes(k: ScheduleKind) = when (k) {
    ScheduleKind.INCOME -> R.string.income
    ScheduleKind.EXPENSE -> R.string.expense
    ScheduleKind.TRANSFER -> R.string.transfer
}

@HiltViewModel
class ScheduleEditViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: ScheduleRepository,
    accounts: AccountRepository,
    categories: CategoryRepository,
    projects: ProjectRepository,
    clock: Clock,
) : ViewModel() {
    private val id: Long = handle["id"] ?: 0L
    val isNew = id == 0L
    var loaded by mutableStateOf(false); private set
    var kind by mutableStateOf(ScheduleKind.EXPENSE)
    var amount by mutableStateOf("")
    var toAmount by mutableStateOf("")
    var accountId by mutableStateOf<Long?>(null)
    var toAccountId by mutableStateOf<Long?>(null)
    var categoryId by mutableStateOf<Long?>(null)
    var subcategoryId by mutableStateOf<Long?>(null)
    var projectId by mutableStateOf<Long?>(null)
    var note by mutableStateOf("")
    var frequency by mutableStateOf(Frequency.MONTHLY)
    var interval by mutableStateOf("1")
    var startDate by mutableStateOf(clock.today())
    var endDate by mutableStateOf<java.time.LocalDate?>(null)
    var maxOccurrences by mutableStateOf("")
    var autoPost by mutableStateOf(true)
    var notify by mutableStateOf(true)
    var paused by mutableStateOf(false)
    var error by mutableStateOf<Throwable?>(null)
    private var original: ScheduledTransactionEntity? = null
    private val _done = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val done = _done.asSharedFlow()

    val lookups: StateFlow<Lookups> = combine(
        accounts.observeAccounts(includeArchived = false).map { l -> l.map { it.account } },
        categories.observeCategories(), categories.observeSubcategories(), projects.observeActive(),
    ) { a, c, s, p -> Lookups(a, c, s, p) }.stateIn(viewModelScope, SharingStarted.Eagerly, Lookups())

    init {
        viewModelScope.launch {
            val s = repo.get(id)
            if (s != null) {
                original = s
                val accs = accounts.all()
                val cur = accs.firstOrNull { it.id == s.accountId }?.currencyCode ?: "USD"
                val toCur = accs.firstOrNull { it.id == s.toAccountId }?.currencyCode ?: cur
                kind = s.kind; amount = Money.toInput(s.amountMinor, cur); toAmount = s.toAmountMinor?.let { Money.toInput(it, toCur) }.orEmpty()
                accountId = s.accountId; toAccountId = s.toAccountId; categoryId = s.categoryId; subcategoryId = s.subcategoryId
                projectId = s.projectId; note = s.note; frequency = s.frequency; interval = s.interval.toString()
                startDate = s.startDate; endDate = s.endDate; maxOccurrences = s.maxOccurrences?.toString().orEmpty()
                autoPost = s.autoPost; notify = s.notify; paused = s.paused
            } else {
                accountId = accounts.all().firstOrNull { !it.archived }?.id
            }
            loaded = true
        }
    }

    fun currencyOf(id: Long?) = lookups.value.accounts.firstOrNull { it.id == id }?.currencyCode ?: "USD"
    val crossCurrency get() = kind == ScheduleKind.TRANSFER && toAccountId != null && currencyOf(accountId) != currencyOf(toAccountId)

    fun save() = viewModelScope.launch {
        error = null
        try {
            val acc = accountId ?: throw ValidationException(ValidationException.Reason.ACCOUNT_REQUIRED)
            val minor = Money.parse(amount, currencyOf(acc)) ?: throw ValidationException(ValidationException.Reason.AMOUNT_REQUIRED)
            val toMinor = if (crossCurrency) Money.parse(toAmount, currencyOf(toAccountId)) ?: throw ValidationException(ValidationException.Reason.AMOUNT_REQUIRED) else null
            val base = original ?: ScheduledTransactionEntity(kind = kind, accountId = acc, amountMinor = minor, frequency = frequency, startDate = startDate, nextDate = startDate)
            repo.save(
                base.copy(
                    kind = kind, accountId = acc, toAccountId = toAccountId, amountMinor = minor, toAmountMinor = toMinor,
                    categoryId = categoryId, subcategoryId = subcategoryId, projectId = projectId, note = note,
                    frequency = frequency, interval = interval.toIntOrNull() ?: 0, startDate = startDate, endDate = endDate,
                    maxOccurrences = maxOccurrences.toIntOrNull()?.takeIf { it > 0 }, autoPost = autoPost, notify = notify, paused = paused,
                ),
            )
            _done.tryEmit(Unit)
        } catch (e: Exception) { error = e }
    }

    fun delete() = viewModelScope.launch { repo.delete(id); _done.tryEmit(Unit) }
}

@Composable
fun ScheduleEditScreen(nav: NavController, vm: ScheduleEditViewModel = hiltViewModel()) {
    val lookups by vm.lookups.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.done.collect { nav.popBackStack() } }
    AppScaffold(
        title = stringResource(if (vm.isNew) R.string.new_schedule else R.string.edit_schedule),
        onBack = { nav.popBackStack() },
        actions = { if (!vm.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(PmGlyph.Delete, stringResource(R.string.delete)) } },
    ) { padding ->
        if (!vm.loaded) { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        PmFormColumn(padding) {
            PmTabs(
                ScheduleKind.entries, vm.kind, label = { stringResource(kindRes(it)) },
                onSelect = { k -> vm.kind = k; vm.categoryId = null; vm.subcategoryId = null }, tag = { "kind_${it.name}" },
            )
            MoneyField(vm.amount, { vm.amount = it }, stringResource(R.string.amount), vm.currencyOf(vm.accountId))
            Selector(stringResource(if (vm.kind == ScheduleKind.TRANSFER) R.string.from_account else R.string.account), lookups.accounts,
                lookups.accounts.firstOrNull { it.id == vm.accountId }, { "${it.name} (${it.currencyCode})" }, { vm.accountId = it.id })
            if (vm.kind == ScheduleKind.TRANSFER) {
                Selector(stringResource(R.string.to_account), lookups.accounts.filter { it.id != vm.accountId },
                    lookups.accounts.firstOrNull { it.id == vm.toAccountId }, { "${it.name} (${it.currencyCode})" }, { vm.toAccountId = it.id })
                if (vm.crossCurrency) MoneyField(vm.toAmount, { vm.toAmount = it }, stringResource(R.string.amount_received), vm.currencyOf(vm.toAccountId))
            } else {
                val kindCat = if (vm.kind == ScheduleKind.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
                val cats = lookups.categories.filter { it.kind == kindCat && !it.archived }
                Selector(stringResource(R.string.category), cats, cats.firstOrNull { it.id == vm.categoryId }, { it.name }, { vm.categoryId = it.id; vm.subcategoryId = null },
                    noneLabel = stringResource(R.string.uncategorized), onNone = { vm.categoryId = null; vm.subcategoryId = null })
                val subs = lookups.subcategories.filter { it.categoryId == vm.categoryId }
                if (subs.isNotEmpty()) Selector(stringResource(R.string.subcategory), subs, subs.firstOrNull { it.id == vm.subcategoryId }, { it.name }, { vm.subcategoryId = it.id },
                    noneLabel = stringResource(R.string.none), onNone = { vm.subcategoryId = null })
                if (lookups.projects.isNotEmpty()) Selector(stringResource(R.string.project), lookups.projects, lookups.projects.firstOrNull { it.id == vm.projectId }, { it.name },
                    { vm.projectId = it.id }, noneLabel = stringResource(R.string.none), onNone = { vm.projectId = null })
            }
            PmTextField(vm.note, { vm.note = it }, label = { Text(stringResource(R.string.note)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Selector(stringResource(R.string.frequency), Frequency.entries, vm.frequency, { stringResource(frequencyRes(it)) }, { vm.frequency = it })
            PmTextField(vm.interval, { v -> vm.interval = v.filter(Char::isDigit).take(3) }, label = { Text(stringResource(R.string.repeat_every)) },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            DateField(stringResource(R.string.start_date), vm.startDate, { it?.let { d -> vm.startDate = d } })
            DateField(stringResource(R.string.end_date), vm.endDate, { vm.endDate = it }, clearable = true)
            PmTextField(vm.maxOccurrences, { v -> vm.maxOccurrences = v.filter(Char::isDigit).take(4) }, label = { Text(stringResource(R.string.max_occurrences)) },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            SwitchRow(stringResource(R.string.auto_post), stringResource(R.string.auto_post_hint), vm.autoPost) { vm.autoPost = it }
            SwitchRow(stringResource(R.string.notify), null, vm.notify) { vm.notify = it }
            SwitchRow(stringResource(R.string.paused), null, vm.paused) { vm.paused = it }
            if (!vm.isNew) PmCaption(stringResource(R.string.schedule_edit_hint))
            vm.error?.let { Box(Modifier.padding(12.dp)) { PmFormError(it) } }
            PmSaveButton(onClick = { vm.save() })
        }
    }
    if (confirmDelete) ConfirmDialog(stringResource(R.string.delete_schedule_title), stringResource(R.string.delete_schedule_msg), onConfirm = { vm.delete() }, onDismiss = { confirmDelete = false })
}

@Composable
fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) = PmSwitchRow(title, subtitle, checked, onChange)
