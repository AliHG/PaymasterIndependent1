package com.alifinance.paymaster.feature.accounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.alifinance.paymaster.core.ui.CurrencySelector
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
import com.alifinance.paymaster.core.ui.PmTextField
import com.alifinance.paymaster.feature.transactions.segmentShape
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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.graphics.Color
import com.alifinance.paymaster.core.ui.PmIconCatalog
import com.alifinance.paymaster.core.ui.PmIconPickerSheet
import com.alifinance.paymaster.core.ui.defaultAccountIcon
import com.alifinance.paymaster.core.ui.PmGlyph
import com.alifinance.paymaster.core.ui.accountIconKey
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
import com.alifinance.paymaster.core.ui.PmOutlineButton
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

/** The accounts list as shown, plus each group's full membership (independent of whether it's shown). */
data class AccountListState(
    val visible: List<AccountListItem>,
    val membersByGroup: Map<Long, List<AccountWithBalance>>,
)

@HiltViewModel
class AccountsViewModel @Inject constructor(private val repo: AccountRepository) : ViewModel() {
    val accounts: StateFlow<List<AccountWithBalance>?> = repo.observeAccounts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Accounts and groups, combined and ordered; null while first loading. */
    val listState: StateFlow<AccountListState?> = kotlinx.coroutines.flow.combine(accounts, repo.observeGroups()) { accounts, groups ->
        if (accounts == null) null else {
            val ordered = orderedAccountItems(accounts, groups)
            AccountListState(visibleAccountItems(ordered), accountGroupMembers(ordered))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun addGroup() = viewModelScope.launch { repo.addGroup() }
    fun saveGroup(group: com.alifinance.paymaster.core.database.entity.AccountGroupEntity) = viewModelScope.launch { repo.saveGroup(group) }
    fun toggleGroupClosed(id: Long, closed: Boolean) = viewModelScope.launch { repo.setGroupClosed(id, closed) }
    fun moveGroup(id: Long, delta: Int) = viewModelScope.launch { repo.moveGroup(id, delta) }
    fun deleteGroup(id: Long) = viewModelScope.launch { repo.deleteGroup(id) }
    fun restoreGroup(group: com.alifinance.paymaster.core.database.entity.AccountGroupEntity) = viewModelScope.launch { repo.restoreGroup(group) }
}

/** Paymaster's account row: coloured type badge, 18sp name, balance at the end and a small type line. */
@Composable
fun AccountRowItem(a: AccountWithBalance, onClick: () -> Unit) {
    val pm = LocalPm.current
    Column(Modifier.fillMaxWidth().background(pm.card).clickable(onClick = onClick).testTag("account_${a.account.name}")) {
        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            PmIconBadge(colorOr(a.account.color, pm.accent), size = 36, iconKey = accountIconKey(a.account))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(a.account.name, color = if (a.account.archived) pm.textMuted else pm.text, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    accountTypeLabel(a.account) + if (a.account.archived) " · " + stringResource(R.string.archived) else "",
                    color = pm.textMuted, fontSize = 12.sp, maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                AmountText(a.balanceMinor, a.account.currencyCode, color = if (a.balanceMinor < 0) pm.expense else pm.text, sensitive = true, style = TextStyle(fontSize = 17.sp))
                a.account.creditLimitMinor?.let { limit ->
                    AmountText(limit + a.balanceMinor, a.account.currencyCode, color = pm.textMuted, style = TextStyle(fontSize = 12.sp), sensitive = true)
                }
            }
        }
        PmDivider()
    }
}

/** Header row with the total per currency, used above account lists. */
@Composable
fun AccountTotals(list: List<AccountWithBalance>, preferred: String? = null) {
    val pm = LocalPm.current
    val totals = list.filter { it.account.includeInTotal && !it.account.archived }.groupBy { it.account.currencyCode }
        .toSortedMap(compareBy<String> { it != preferred }.thenBy { it })
    Row(Modifier.fillMaxWidth().background(pm.listItem).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.total_balance), color = pm.textSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            totals.forEach { (cur, items) ->
                val sum = items.sumOf { it.balanceMinor }
                AmountText(sum, cur, color = if (sum < 0) pm.expense else pm.text, sensitive = true, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium), modifier = Modifier.testTag("total_balance_$cur"))
            }
        }
    }
}

/**
 * A collapsible group header shown inline with accounts. Tap toggles the group open/closed; a
 * trailing edit button opens [GroupDialog] to rename it, toggle its total, move it, or delete it.
 */
@Composable
fun GroupDividerRow(
    group: com.alifinance.paymaster.core.database.entity.AccountGroupEntity,
    members: List<AccountWithBalance>,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
) {
    val pm = LocalPm.current
    Column(Modifier.fillMaxWidth().background(pm.listItem).clickable(onClick = onToggle).testTag("group_${group.id}")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (group.closed) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                contentDescription = stringResource(if (group.closed) R.string.expand else R.string.collapse),
                tint = pm.textSecondary,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                group.name.ifBlank { stringResource(R.string.account_group) }, color = pm.text, fontSize = 15.sp,
                fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (group.showSum) {
                Column(horizontalAlignment = Alignment.End) {
                    val totals = groupTotals(members)
                    if (totals.isEmpty()) {
                        Text("–", color = pm.textMuted, fontSize = 14.sp)
                    } else {
                        totals.forEach { (cur, sum) -> AmountText(sum, cur, color = if (sum < 0) pm.expense else pm.text, sensitive = true, style = TextStyle(fontSize = 14.sp)) }
                    }
                }
            }
            IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_group_${group.id}")) { Icon(PmGlyph.Edit, stringResource(R.string.edit), tint = pm.textSecondary) }
        }
    }
}

/** Name, whether to show a total, and move/delete actions for a group header. */
@Composable
fun GroupDialog(
    group: com.alifinance.paymaster.core.database.entity.AccountGroupEntity,
    onSave: (com.alifinance.paymaster.core.database.entity.AccountGroupEntity) -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(group.name) }
    var showSum by remember { mutableStateOf(group.showSum) }
    var confirmDelete by remember { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.account_group)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.group_name_optional)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth().testTag("group_name"),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.show_total), modifier = Modifier.weight(1f))
                    Switch(checked = showSum, onCheckedChange = { showSum = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PmOutlineButton(onClick = { onMove(-1) }, modifier = Modifier.weight(1f).testTag("group_up")) { Text(stringResource(R.string.move_up)) }
                    PmOutlineButton(onClick = { onMove(1) }, modifier = Modifier.weight(1f).testTag("group_down")) { Text(stringResource(R.string.move_down)) }
                }
                androidx.compose.material3.TextButton(onClick = { confirmDelete = true }, modifier = Modifier.testTag("group_delete")) {
                    Text(stringResource(R.string.delete), color = LocalPm.current.expense)
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { onSave(group.copy(name = name.trim(), showSum = showSum)) }, modifier = Modifier.testTag("group_save")) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    if (confirmDelete) {
        ConfirmDialog(stringResource(R.string.delete_group_title), stringResource(R.string.delete_group_msg), onConfirm = onDelete, onDismiss = { confirmDelete = false })
    }
}

@Composable
fun AccountsScreen(nav: NavController, vm: AccountsViewModel = hiltViewModel()) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val listState by vm.listState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    var editingGroup by remember { mutableStateOf<com.alifinance.paymaster.core.database.entity.AccountGroupEntity?>(null) }
    val groupDeletedMsg = stringResource(R.string.group_deleted_undo)
    val undoLabel = stringResource(R.string.undo)
    AppScaffold(
        title = stringResource(R.string.nav_accounts),
        snackbar = snackbar,
        floatingActionButton = {
            PmFab(onClick = { nav.navigate(Routes.accountEdit()) }, modifier = Modifier.testTag("add_account")) {
                Icon(PmGlyph.Add, stringResource(R.string.add_account))
            }
        },
    ) { padding ->
        val accts = accounts
        val state = listState
        when {
            accts == null || state == null -> LoadingState(Modifier.padding(padding))
            accts.isEmpty() -> EmptyState(Icons.Default.AccountBalanceWallet, R.string.empty_accounts_title, R.string.empty_accounts_msg, Modifier.padding(padding)) {
                PmButton(onClick = { nav.navigate(Routes.accountEdit()) }) { Text(stringResource(R.string.add_account).uppercase()) }
            }
            else -> {
                val visible = state.visible
                // A "run" is a stretch of consecutive accounts between group headers; each run is its own
                // rounded card, same as before groups existed. Group headers are their own rounded bar.
                val runStart = IntArray(visible.size)
                var start = 0
                visible.forEachIndexed { i, item ->
                    if (item is AccountListItem.Group || i == 0) start = i
                    runStart[i] = start
                }
                LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(start = PmDimens.cardInset, end = PmDimens.cardInset, top = 4.dp, bottom = 96.dp)) {
                    item(key = "totals") { Box(Modifier.padding(bottom = 4.dp).clip(RoundedCornerShape(PmDimens.cardRadius))) { AccountTotals(accts) } }
                    visible.forEachIndexed { i, item ->
                        val isLastInRun = i == visible.lastIndex || visible[i + 1] is AccountListItem.Group
                        val isFirstInRun = runStart[i] == i
                        when (item) {
                            is AccountListItem.Group -> item(key = "group_${item.group.id}") {
                                Box(Modifier.padding(top = 8.dp).clip(RoundedCornerShape(PmDimens.cardRadius))) {
                                    GroupDividerRow(
                                        item.group, state.membersByGroup[item.group.id].orEmpty(),
                                        onToggle = { vm.toggleGroupClosed(item.group.id, !item.group.closed) },
                                        onEdit = { editingGroup = item.group },
                                    )
                                }
                            }
                            is AccountListItem.Acct -> item(key = "acct_${item.account.account.id}") {
                                Box(Modifier.clip(segmentShape(isFirstInRun, isLastInRun))) {
                                    AccountRowItem(item.account) { nav.navigate(Routes.account(item.account.account.id)) }
                                }
                            }
                        }
                    }
                    item(key = "add_group") {
                        androidx.compose.material3.TextButton(onClick = { vm.addGroup() }, modifier = Modifier.padding(top = 8.dp).testTag("add_group")) {
                            Text(stringResource(R.string.add_account_group))
                        }
                    }
                }
            }
        }
    }
    editingGroup?.let { group ->
        GroupDialog(
            group,
            onSave = { vm.saveGroup(it); editingGroup = null },
            onMove = { delta -> vm.moveGroup(group.id, delta) },
            onDelete = {
                editingGroup = null
                vm.deleteGroup(group.id)
                scope.launch {
                    val result = snackbar.showSnackbar(message = groupDeletedMsg, actionLabel = undoLabel)
                    if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) vm.restoreGroup(group)
                }
            },
            onDismiss = { editingGroup = null },
        )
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
    var color by mutableIntStateOf(PaletteColors.first())
    /** Chosen icon key; null means the default for the account type. */
    var icon by mutableStateOf<String?>(null)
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
                includeInTotal = a.includeInTotal; archived = a.archived; projectId = a.projectId; icon = a.icon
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
                    color = color, includeInTotal = includeInTotal, archived = archived, projectId = projectId, icon = icon,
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
        actions = { if (!vm.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(PmGlyph.Delete, stringResource(R.string.delete)) } },
    ) { padding ->
        if (!vm.loaded) { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        PmFormColumn(padding) {
            PmTextField(vm.name, { vm.name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.testTag("account_name"))
            Selector(stringResource(R.string.account_type), AccountType.entries, vm.type, { stringResource(accountTypeRes(it)) }, { vm.type = it })
            if (vm.type == AccountType.CUSTOM) {
                PmTextField(vm.customType, { vm.customType = it }, label = { Text(stringResource(R.string.custom_type_label)) }, singleLine = true)
            }
            CurrencySelector(stringResource(R.string.currency), vm.currency, { vm.currency = it })
            MoneyField(vm.opening, { vm.opening = it }, stringResource(R.string.opening_balance), vm.currency, Modifier.testTag("opening_balance"), allowNegative = true)
            if (vm.type == AccountType.CREDIT) {
                MoneyField(vm.creditLimit, { vm.creditLimit = it }, stringResource(R.string.credit_limit), vm.currency)
                PmCaption(stringResource(R.string.credit_hint))
            }
            if (projects.isNotEmpty()) {
                Selector(
                    stringResource(R.string.project_account), projects, projects.firstOrNull { it.id == vm.projectId }, { it.name },
                    { vm.projectId = it.id }, noneLabel = stringResource(R.string.none), onNone = { vm.projectId = null },
                )
            }
            var pickIcon by remember { mutableStateOf(false) }
            val shownIcon = vm.icon?.takeIf { it in PmIconCatalog.drawables } ?: defaultAccountIcon(vm.type)
            PmRow(
                stringResource(R.string.icon), Modifier.testTag("account_icon"), onClick = { pickIcon = true },
            ) { PmIconBadge(Color(vm.color), size = 30, iconKey = shownIcon) }
            if (pickIcon) {
                PmIconPickerSheet(
                    stringResource(R.string.choose_icon), listOf(PmIconCatalog.accountKeys), vm.icon, Color(vm.color),
                    onPick = { vm.icon = it; pickIcon = false }, onDismiss = { pickIcon = false },
                )
            }
            PmCaption(stringResource(R.string.color))
            ColorPicker(vm.color) { vm.color = it }
            PmDivider()
            PmSwitchRow(stringResource(R.string.include_in_total), null, vm.includeInTotal) { vm.includeInTotal = it }
            if (!vm.isNew) PmSwitchRow(stringResource(R.string.archive_account), null, vm.archived) { vm.archived = it }
            vm.error?.let { Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) { PmFormError(it) } }
            PmSaveButton(onClick = { vm.save() })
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
        actions = { IconButton(onClick = { nav.navigate(Routes.accountEdit(vm.id)) }) { Icon(PmGlyph.Edit, stringResource(R.string.edit)) } },
        floatingActionButton = {
            PmFab(onClick = { nav.navigate(Routes.txEdit(accountId = vm.id)) }) { Icon(PmGlyph.Add, stringResource(R.string.add_transaction)) }
        },
    ) { padding ->
        if (a == null || rows == null) { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        val pm = LocalPm.current
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                PmCard(Modifier.padding(horizontal = PmDimens.cardInset, vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        PmIconBadge(colorOr(a.account.color, pm.accent), size = 46, iconKey = accountIconKey(a.account))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(accountTypeLabel(a.account), color = pm.textSecondary, fontSize = 13.sp)
                            AmountText(a.balanceMinor, a.account.currencyCode, style = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Light), color = if (a.balanceMinor < 0) pm.expense else pm.text, sensitive = true)
                        }
                    }
                    PmDivider()
                    PmRow(stringResource(R.string.opening_balance)) { Text(Money.format(a.account.openingBalanceMinor, a.account.currencyCode)) }
                    a.account.creditLimitMinor?.let { limit ->
                        PmRow(stringResource(R.string.available_credit)) { Text(Money.format(limit + a.balanceMinor, a.account.currencyCode)) }
                    }
                    if (vm.history.size > 1) {
                        PmCaption(stringResource(R.string.balance_history))
                        val mf = DateTimeFormatter.ofPattern("MMM yy")
                        Box(Modifier.padding(12.dp)) {
                            LineChart(vm.history.map { it.second }, vm.history.map { it.first.format(mf) }, a.account.currencyCode, pm.accent)
                        }
                    }
                }
            }
            item { PmSectionHeader(stringResource(R.string.nav_transactions), Icons.AutoMirrored.Filled.ReceiptLong, Modifier.padding(horizontal = PmDimens.cardInset)) }
            if (rows!!.isEmpty()) {
                item { EmptyState(Icons.Default.AccountBalanceWallet, R.string.empty_tx_title, R.string.empty_account_tx_msg) }
            } else transactionList(rows!!, fmt) { nav.navigate(Routes.transaction(it.id)) }
        }
    }
}
