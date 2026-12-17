package com.alifinance.paymaster.feature.accounts

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Category
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.alifinance.paymaster.core.common.Money
import com.alifinance.paymaster.core.database.entity.AccountEntity
import com.alifinance.paymaster.core.database.entity.AccountType
import com.alifinance.paymaster.core.database.entity.ProjectEntity
import com.alifinance.paymaster.core.database.model.AccountWithBalance
import com.alifinance.paymaster.core.database.model.TransactionRow
import com.alifinance.paymaster.core.ui.AmountText
import com.alifinance.paymaster.core.ui.AppScaffold
import com.alifinance.paymaster.core.ui.ColorPicker
import com.alifinance.paymaster.core.ui.ConfirmDialog
import com.alifinance.paymaster.core.ui.CurrencyChoices
import com.alifinance.paymaster.core.ui.EmptyState
import com.alifinance.paymaster.core.ui.LineChart
import com.alifinance.paymaster.core.ui.LoadingState
import com.alifinance.paymaster.core.ui.MoneyField
import com.alifinance.paymaster.core.ui.PaletteColors
import com.alifinance.paymaster.core.ui.SectionCard
import com.alifinance.paymaster.core.ui.Selector
import com.alifinance.paymaster.core.ui.colorOr
import com.alifinance.paymaster.core.ui.messageRes
import com.alifinance.paymaster.core.ui.rememberDateFormatter
import com.alifinance.paymaster.core.ui.signedColor
import com.alifinance.paymaster.data.AccountRepository
import com.alifinance.paymaster.data.AttachmentStore
import com.alifinance.paymaster.data.ProjectRepository
import com.alifinance.paymaster.data.SettingsRepository
import com.alifinance.paymaster.data.TransactionRepository
import com.alifinance.paymaster.data.ValidationException
import com.alifinance.paymaster.domain.Clock
import com.alifinance.paymaster.feature.transactions.transactionList
import com.alifinance.paymaster.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

fun accountTypeIcon(t: AccountType): ImageVector = when (t) {
    AccountType.CASH -> Icons.Default.Payments
    AccountType.BANK -> Icons.Default.AccountBalance
    AccountType.CREDIT -> Icons.Default.CreditCard
    AccountType.SAVINGS -> Icons.Default.Savings
    AccountType.CUSTOM -> Icons.Default.Category
}

@Composable
fun accountTypeLabel(a: AccountEntity): String =
    if (a.type == AccountType.CUSTOM && !a.customType.isNullOrBlank()) a.customType else stringResource(accountTypeRes(a.type))

fun accountTypeRes(t: AccountType) = when (t) {
    AccountType.CASH -> R.string.type_cash
    AccountType.BANK -> R.string.type_bank
    AccountType.CREDIT -> R.string.type_credit
    AccountType.SAVINGS -> R.string.type_savings
    AccountType.CUSTOM -> R.string.type_custom
}

@HiltViewModel
class AccountsViewModel @Inject constructor(repo: AccountRepository) : ViewModel() {
    val accounts: StateFlow<List<AccountWithBalance>?> = repo.observeAccounts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

@Composable
fun AccountsScreen(nav: NavController, vm: AccountsViewModel = hiltViewModel()) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    AppScaffold(
        title = stringResource(R.string.nav_accounts),
        floatingActionButton = {
            FloatingActionButton(onClick = { nav.navigate(Routes.accountEdit()) }, modifier = Modifier.testTag("add_account")) {
                Icon(Icons.Default.Add, stringResource(R.string.add_account))
            }
        },
    ) { padding ->
        val list = accounts
        when {
            list == null -> LoadingState(Modifier.padding(padding))
            list.isEmpty() -> EmptyState(Icons.Default.AccountBalanceWallet, R.string.empty_accounts_title, R.string.empty_accounts_msg, Modifier.padding(padding)) {
                Button(onClick = { nav.navigate(Routes.accountEdit()) }) { Text(stringResource(R.string.add_account)) }
            }
            else -> LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
                item {
                    val totals = list.filter { it.account.includeInTotal && !it.account.archived }.groupBy { it.account.currencyCode }
                    SectionCard(Modifier.padding(16.dp), title = stringResource(R.string.total_balance)) {
                        totals.forEach { (cur, items) ->
                            val sum = items.sumOf { it.balanceMinor }
                            AmountText(sum, cur, style = MaterialTheme.typography.headlineSmall, color = signedColor(sum), sensitive = true)
                        }
                    }
                }
                items(list, key = { it.account.id }) { a ->
                    run {
                        ListItem(
                            modifier = Modifier.testTag("account_${a.account.name}")
                                .clickable { nav.navigate(Routes.account(a.account.id)) },
                            leadingContent = { Icon(accountTypeIcon(a.account.type), null, tint = colorOr(a.account.color, MaterialTheme.colorScheme.primary)) },
                            headlineContent = { Text(a.account.name) },
                            supportingContent = {
                                Text(accountTypeLabel(a.account) + if (a.account.archived) " · " + stringResource(R.string.archived) else "")
                            },
                            trailingContent = { AmountText(a.balanceMinor, a.account.currencyCode, color = signedColor(a.balanceMinor), sensitive = true) },
                        )
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ edit

@HiltViewModel
class AccountEditViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: AccountRepository,
    private val settings: SettingsRepository,
    private val attachments: AttachmentStore,
    projects: ProjectRepository,
) : ViewModel() {
    private val id: Long = handle["id"] ?: 0L
    val isNew = id == 0L
    var loaded by mutableStateOf(false); private set
    var name by mutableStateOf("")
    var type by mutableStateOf(AccountType.CASH)
    var customType by mutableStateOf("")
    var currency by mutableStateOf("EGP")
    var opening by mutableStateOf("")
    var creditLimit by mutableStateOf("")
    var color by mutableStateOf(PaletteColors.first())
    var includeInTotal by mutableStateOf(true)
    var archived by mutableStateOf(false)
    var projectId by mutableStateOf<Long?>(null)
    var error by mutableStateOf<Throwable?>(null)
    private var original: AccountEntity? = null
    private val _done = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
    /** Emits true when the account was deleted. */
    val done = _done.asSharedFlow()
    val projects: StateFlow<List<ProjectEntity>> = projects.observeActive().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch {
            val a = repo.get(id)
            if (a != null) {
                original = a
                name = a.name; type = a.type; customType = a.customType.orEmpty(); currency = a.currencyCode
                opening = Money.toInput(a.openingBalanceMinor, a.currencyCode)
                creditLimit = a.creditLimitMinor?.let { Money.toInput(it, a.currencyCode) }.orEmpty()
                color = if (a.color != 0) a.color else PaletteColors.first()
                includeInTotal = a.includeInTotal; archived = a.archived; projectId = a.projectId
            } else {
                currency = settings.current().defaultCurrency
            }
            loaded = true
        }
    }

    fun save() = viewModelScope.launch {
        error = null
        try {
            val openingMinor = if (opening.isBlank()) 0L else Money.parse(opening, currency) ?: throw ValidationException(ValidationException.Reason.AMOUNT_REQUIRED)
            val limitMinor = if (type == AccountType.CREDIT && creditLimit.isNotBlank()) {
                Money.parse(creditLimit, currency) ?: throw ValidationException(ValidationException.Reason.AMOUNT_REQUIRED)
            } else null
            val base = original ?: AccountEntity(name = "", type = type, currencyCode = currency)
            repo.save(
                base.copy(
                    name = name, type = type, customType = if (type == AccountType.CUSTOM) customType else null,
                    currencyCode = currency, openingBalanceMinor = openingMinor, creditLimitMinor = limitMinor,
                    color = color, includeInTotal = includeInTotal, archived = archived, projectId = projectId,
                ),
            )
            _done.tryEmit(false)
        } catch (e: Exception) {
            error = e
        }
    }

    fun delete() = viewModelScope.launch {
        repo.delete(id)
        attachments.cleanupOrphans()
        _done.tryEmit(true)
    }
}

@Composable
fun AccountEditScreen(nav: NavController, vm: AccountEditViewModel = hiltViewModel()) {
    var confirmDelete by remember { mutableStateOf(false) }
    val projects by vm.projects.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        vm.done.collect { deleted ->
            if (deleted) nav.popBackStack(Routes.ACCOUNTS, inclusive = false) else nav.popBackStack()
        }
    }
    AppScaffold(
        title = stringResource(if (vm.isNew) R.string.new_account else R.string.edit_account),
        onBack = { nav.popBackStack() },
        actions = { if (!vm.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, stringResource(R.string.delete)) } },
    ) { padding ->
        if (!vm.loaded) { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        Column(
            Modifier.padding(padding).padding(16.dp).imePadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(vm.name, { vm.name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("account_name"))
            Selector(stringResource(R.string.account_type), AccountType.entries, vm.type, { stringResource(accountTypeRes(it)) }, { vm.type = it })
            if (vm.type == AccountType.CUSTOM) {
                OutlinedTextField(vm.customType, { vm.customType = it }, label = { Text(stringResource(R.string.custom_type_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            Selector(stringResource(R.string.currency), CurrencyChoices, vm.currency, { it }, { vm.currency = it })
            MoneyField(vm.opening, { vm.opening = it }, stringResource(R.string.opening_balance), vm.currency, Modifier.testTag("opening_balance"), allowNegative = true)
            if (vm.type == AccountType.CREDIT) {
                MoneyField(vm.creditLimit, { vm.creditLimit = it }, stringResource(R.string.credit_limit), vm.currency)
                Text(stringResource(R.string.credit_hint), style = MaterialTheme.typography.bodySmall)
            }
            if (projects.isNotEmpty()) {
                Selector(
                    stringResource(R.string.project_account), projects, projects.firstOrNull { it.id == vm.projectId }, { it.name },
                    { vm.projectId = it.id }, noneLabel = stringResource(R.string.none), onNone = { vm.projectId = null },
                )
            }
            Text(stringResource(R.string.color), style = MaterialTheme.typography.labelLarge)
            ColorPicker(vm.color) { vm.color = it }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.include_in_total), Modifier.weight(1f))
                Switch(vm.includeInTotal, { vm.includeInTotal = it })
            }
            if (!vm.isNew) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.archive_account), Modifier.weight(1f))
                Switch(vm.archived, { vm.archived = it })
            }
            vm.error?.let { Text(stringResource(it.messageRes()), color = MaterialTheme.colorScheme.error) }
            Button(onClick = { vm.save() }, modifier = Modifier.fillMaxWidth().testTag("save")) { Text(stringResource(R.string.save)) }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(stringResource(R.string.delete_account_title), stringResource(R.string.delete_account_msg), onConfirm = { vm.delete() }, onDismiss = { confirmDelete = false })
    }
}

// ------------------------------------------------------------------ detail

@HiltViewModel
class AccountDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: AccountRepository,
    transactions: TransactionRepository,
    private val clock: Clock,
) : ViewModel() {
    val id: Long = checkNotNull(handle["id"])
    val account = repo.observeAccount(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val rows: StateFlow<List<TransactionRow>?> = transactions.observeForAccount(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    var history by mutableStateOf<List<Pair<java.time.LocalDate, Long>>>(emptyList()); private set

    /** End-of-month balance for the last 12 months. */
    fun loadHistory() = viewModelScope.launch {
        val today = clock.today()
        history = (11 downTo 0).map { back ->
            val ym = java.time.YearMonth.from(today).minusMonths(back.toLong())
            val end = if (back == 0) today else ym.atEndOfMonth()
            end to repo.balanceAt(id, end)
        }
    }
}

@Composable
fun AccountDetailScreen(nav: NavController, vm: AccountDetailViewModel = hiltViewModel()) {
    val account by vm.account.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val fmt = rememberDateFormatter()
    LaunchedEffect(rows) { vm.loadHistory() }
    val a = account
    AppScaffold(
        title = a?.account?.name ?: "",
        onBack = { nav.popBackStack() },
        actions = { IconButton(onClick = { nav.navigate(Routes.accountEdit(vm.id)) }) { Icon(Icons.Default.Edit, stringResource(R.string.edit)) } },
        floatingActionButton = {
            FloatingActionButton(onClick = { nav.navigate(Routes.txEdit(accountId = vm.id)) }) { Icon(Icons.Default.Add, stringResource(R.string.add_transaction)) }
        },
    ) { padding ->
        if (a == null || rows == null) { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
            item {
                SectionCard(Modifier.padding(16.dp)) {
                    Text(accountTypeLabel(a.account), style = MaterialTheme.typography.labelLarge)
                    AmountText(a.balanceMinor, a.account.currencyCode, style = MaterialTheme.typography.headlineMedium, color = signedColor(a.balanceMinor), sensitive = true)
                    Text(stringResource(R.string.opening_balance) + ": " + Money.format(a.account.openingBalanceMinor, a.account.currencyCode), style = MaterialTheme.typography.bodySmall)
                    a.account.creditLimitMinor?.let { limit ->
                        val available = limit + a.balanceMinor
                        Text(stringResource(R.string.available_credit) + ": " + Money.format(available, a.account.currencyCode), style = MaterialTheme.typography.bodySmall)
                    }
                    if (vm.history.size > 1) {
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(R.string.balance_history), style = MaterialTheme.typography.titleSmall)
                        val mf = DateTimeFormatter.ofPattern("MMM yy")
                        LineChart(vm.history.map { it.second }, vm.history.map { it.first.format(mf) }, a.account.currencyCode, MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (rows!!.isEmpty()) {
                item { EmptyState(Icons.Default.AccountBalanceWallet, R.string.empty_tx_title, R.string.empty_account_tx_msg) }
            } else transactionList(rows!!, fmt) { nav.navigate(Routes.txEdit(it.id)) }
        }
    }
}
