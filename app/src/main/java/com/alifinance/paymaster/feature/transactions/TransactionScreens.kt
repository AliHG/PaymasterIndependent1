package com.alifinance.paymaster.feature.transactions

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.alifinance.paymaster.R
import com.alifinance.paymaster.core.common.Money
import com.alifinance.paymaster.core.database.entity.TransactionType
import com.alifinance.paymaster.core.database.model.TransactionRow
import com.alifinance.paymaster.core.ui.AmountText
import com.alifinance.paymaster.core.ui.AppScaffold
import com.alifinance.paymaster.core.ui.ColorDot
import com.alifinance.paymaster.core.ui.ConfirmDialog
import com.alifinance.paymaster.core.ui.DateField
import com.alifinance.paymaster.core.ui.EmptyState
import com.alifinance.paymaster.core.ui.LoadingState
import com.alifinance.paymaster.core.ui.MoneyField
import com.alifinance.paymaster.core.ui.Selector
import com.alifinance.paymaster.core.ui.colorOr
import com.alifinance.paymaster.core.ui.messageRes
import com.alifinance.paymaster.core.ui.rememberDateFormatter
import com.alifinance.paymaster.core.ui.signedColor
import com.alifinance.paymaster.navigation.Routes
import java.io.File

@Composable
fun TransactionRowItem(row: TransactionRow, onClick: () -> Unit) {
    val title = when {
        row.transferId != null -> stringResource(
            if (row.type == TransactionType.TRANSFER_OUT) R.string.transfer_to else R.string.transfer_from,
            row.counterpartAccountName.orEmpty(),
        )
        row.note.isNotBlank() -> row.note
        else -> row.categoryName ?: stringResource(if (row.type == TransactionType.INCOME) R.string.income else R.string.expense)
    }
    val subtitle = buildList {
        if (row.transferId == null) row.categoryName?.let { c -> add(row.subcategoryName?.let { "$c › $it" } ?: c) }
        add(row.accountName)
        row.projectName?.let { add(it) }
    }.joinToString(" · ")
    ListItem(
        modifier = Modifier.clickable(onClick = onClick).testTag("tx_${row.id}"),
        leadingContent = {
            if (row.transferId != null) Icon(Icons.Default.SwapHoriz, null)
            else ColorDot(colorOr(row.categoryColor, MaterialTheme.colorScheme.outline), size = 14)
        },
        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                AmountText(row.signedAmountMinor, row.currencyCode, color = signedColor(row.signedAmountMinor), showSign = true)
                Row {
                    if (row.scheduleId != null) Icon(Icons.Default.Repeat, null, Modifier.padding(start = 2.dp))
                    if (row.attachmentCount > 0) Icon(Icons.Default.AttachFile, null, Modifier.padding(start = 2.dp))
                }
            }
        },
    )
}

/** Lists rows with a date header above each new day. */
fun androidx.compose.foundation.lazy.LazyListScope.transactionList(
    rows: List<TransactionRow>,
    formatter: java.time.format.DateTimeFormatter,
    onClick: (TransactionRow) -> Unit,
) {
    var lastDate: java.time.LocalDate? = null
    for (r in rows) {
        if (r.date != lastDate) {
            lastDate = r.date
            val d = r.date
            item(key = "h_${d}_${r.id}") {
                Text(
                    d.format(formatter), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                )
            }
        }
        item(key = r.id) { TransactionRowItem(r) { onClick(r) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(nav: NavController, vm: TransactionsViewModel = hiltViewModel()) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val lookups by vm.lookups.collectAsStateWithLifecycle()
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val fmt = rememberDateFormatter()

    AppScaffold(
        title = stringResource(R.string.nav_transactions),
        actions = {
            IconButton(onClick = { showFilters = true }) {
                Icon(Icons.Default.FilterList, stringResource(R.string.filters), tint = if (filter.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { nav.navigate(Routes.txEdit()) }, modifier = Modifier.testTag("add_transaction")) {
                Icon(Icons.Default.Add, stringResource(R.string.add_transaction))
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = filter.query,
                onValueChange = { q -> vm.update { it.copy(query = q) } },
                placeholder = { Text(stringResource(R.string.search_transactions)) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = { if (filter.query.isNotEmpty()) IconButton(onClick = { vm.update { it.copy(query = "") } }) { Icon(Icons.Default.Close, stringResource(R.string.clear)) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("search"),
            )
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val typeChips = listOf(
                    R.string.expense to setOf(TransactionType.EXPENSE),
                    R.string.income to setOf(TransactionType.INCOME),
                    R.string.transfer to setOf(TransactionType.TRANSFER_IN, TransactionType.TRANSFER_OUT),
                )
                typeChips.forEach { (label, types) ->
                    val on = filter.types.containsAll(types)
                    FilterChip(selected = on, onClick = {
                        vm.update { f -> f.copy(types = if (on) f.types - types else f.types + types) }
                    }, label = { Text(stringResource(label)) })
                }
            }
            when {
                rows == null -> LoadingState()
                rows!!.isEmpty() -> EmptyState(
                    Icons.AutoMirrored.Filled.ReceiptLong,
                    if (filter.isActive) R.string.empty_filtered_title else R.string.empty_tx_title,
                    if (filter.isActive) R.string.empty_filtered_msg else R.string.empty_tx_msg,
                )
                else -> {
                    val list = rows!!
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
                        item {
                            val byCurrency = list.filter { it.transferId == null }.groupBy { it.currencyCode }
                            if (filter.isActive && byCurrency.isNotEmpty()) {
                                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                                    Text(stringResource(R.string.results_count, list.size), style = MaterialTheme.typography.labelMedium)
                                    byCurrency.forEach { (cur, items) ->
                                        AmountText(items.sumOf { it.signedAmountMinor }, cur, color = signedColor(items.sumOf { it.signedAmountMinor }))
                                    }
                                }
                            }
                        }
                        transactionList(list, fmt) { nav.navigate(Routes.txEdit(it.id)) }
                    }
                }
            }
        }
    }

    if (showFilters) {
        ModalBottomSheet(onDismissRequest = { showFilters = false }) {
            Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.filters), style = MaterialTheme.typography.titleLarge)
                Selector(
                    stringResource(R.string.account), lookups.accounts, lookups.accounts.firstOrNull { it.id == filter.accountId },
                    { it.name }, { a -> vm.update { it.copy(accountId = a.id) } },
                    noneLabel = stringResource(R.string.all), onNone = { vm.update { it.copy(accountId = null) } },
                )
                Selector(
                    stringResource(R.string.category), lookups.categories, lookups.categories.firstOrNull { it.id == filter.categoryId },
                    { it.name }, { c -> vm.update { it.copy(categoryId = c.id) } },
                    noneLabel = stringResource(R.string.all), onNone = { vm.update { it.copy(categoryId = null) } },
                )
                Selector(
                    stringResource(R.string.project), lookups.projects, lookups.projects.firstOrNull { it.id == filter.projectId },
                    { it.name }, { p -> vm.update { it.copy(projectId = p.id) } },
                    noneLabel = stringResource(R.string.all), onNone = { vm.update { it.copy(projectId = null) } },
                )
                DateField(stringResource(R.string.from), filter.from, { d -> vm.update { it.copy(from = d) } }, clearable = true)
                DateField(stringResource(R.string.to), filter.to, { d -> vm.update { it.copy(to = d) } }, clearable = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { vm.update { TransactionFilter() } }) { Text(stringResource(R.string.clear_filters)) }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = { showFilters = false }) { Text(stringResource(R.string.done)) }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private typealias TransactionFilter = com.alifinance.paymaster.data.TransactionFilter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditScreen(nav: NavController, vm: TransactionEditViewModel = hiltViewModel()) {
    val lookups by vm.lookups.collectAsStateWithLifecycle()
    val attachments by vm.attachments.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.done.collect { nav.popBackStack() } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.pendingAttachments.add(it) } }

    AppScaffold(
        title = stringResource(if (vm.isNew) R.string.new_transaction else R.string.edit_transaction),
        onBack = { nav.popBackStack() },
        actions = {
            if (!vm.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, stringResource(R.string.delete)) }
        },
    ) { padding ->
        if (!vm.loaded) { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        if (lookups.accounts.isEmpty()) {
            EmptyState(
                Icons.AutoMirrored.Filled.ReceiptLong, R.string.need_account_title, R.string.need_account_msg, Modifier.padding(padding),
            ) { Button(onClick = { nav.navigate(Routes.accountEdit()) }) { Text(stringResource(R.string.add_account)) } }
            return@AppScaffold
        }
        Column(
            Modifier.padding(padding).padding(16.dp).fillMaxSize().imePadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                EntryMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = vm.mode == m, onClick = { vm.changeMode(m) }, enabled = vm.canSwitchTo(m),
                        shape = SegmentedButtonDefaults.itemShape(i, EntryMode.entries.size),
                        modifier = Modifier.testTag("mode_${m.name}"),
                    ) {
                        Text(stringResource(when (m) { EntryMode.EXPENSE -> R.string.expense; EntryMode.INCOME -> R.string.income; EntryMode.TRANSFER -> R.string.transfer }))
                    }
                }
            }
            val cur = vm.currencyOf(vm.accountId)
            MoneyField(vm.amount, { vm.amount = it }, stringResource(R.string.amount), cur, Modifier.testTag("amount"))
            Selector(
                stringResource(if (vm.mode == EntryMode.TRANSFER) R.string.from_account else R.string.account),
                lookups.accounts, lookups.accounts.firstOrNull { it.id == vm.accountId }, { "${it.name} (${it.currencyCode})" },
                { vm.accountId = it.id }, testTag = "account_selector",
            )
            if (vm.mode == EntryMode.TRANSFER) {
                Selector(
                    stringResource(R.string.to_account), lookups.accounts.filter { it.id != vm.accountId },
                    lookups.accounts.firstOrNull { it.id == vm.toAccountId }, { "${it.name} (${it.currencyCode})" },
                    { vm.toAccountId = it.id }, testTag = "to_account_selector",
                )
                if (vm.crossCurrency) {
                    MoneyField(vm.toAmount, { vm.toAmount = it }, stringResource(R.string.amount_received), vm.currencyOf(vm.toAccountId))
                    Text(stringResource(R.string.cross_currency_hint), style = MaterialTheme.typography.bodySmall)
                }
            } else {
                val cats = vm.categoriesForMode()
                Selector(
                    stringResource(R.string.category), cats, cats.firstOrNull { it.id == vm.categoryId }, { it.name },
                    { vm.categoryId = it.id; vm.subcategoryId = null },
                    noneLabel = stringResource(R.string.uncategorized), onNone = { vm.categoryId = null; vm.subcategoryId = null },
                    testTag = "category_selector",
                )
                val subs = vm.subcategoriesFor(vm.categoryId)
                if (subs.isNotEmpty()) {
                    Selector(
                        stringResource(R.string.subcategory), subs, subs.firstOrNull { it.id == vm.subcategoryId }, { it.name },
                        { vm.subcategoryId = it.id }, noneLabel = stringResource(R.string.none), onNone = { vm.subcategoryId = null },
                    )
                }
                if (lookups.projects.isNotEmpty()) {
                    Selector(
                        stringResource(R.string.project), lookups.projects, lookups.projects.firstOrNull { it.id == vm.projectId }, { it.name },
                        { vm.projectId = it.id }, noneLabel = stringResource(R.string.none), onNone = { vm.projectId = null },
                    )
                }
            }
            DateField(stringResource(R.string.date), vm.date, { it?.let { d -> vm.date = d } })
            OutlinedTextField(vm.note, { vm.note = it }, label = { Text(stringResource(R.string.note)) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("note"))
            if (vm.mode != EntryMode.TRANSFER) {
                OutlinedTextField(vm.description, { vm.description = it }, label = { Text(stringResource(R.string.description)) }, minLines = 2, modifier = Modifier.fillMaxWidth())
            }
            if (vm.isNew) {
                Selector(
                    stringResource(R.string.repeat), RepeatOption.entries, vm.repeat,
                    { stringResource(repeatLabel(it)) }, { vm.repeat = it },
                )
                if (vm.repeat != RepeatOption.NONE) {
                    OutlinedTextField(
                        vm.repeatInterval, { v -> vm.repeatInterval = v.filter(Char::isDigit).take(3) },
                        label = { Text(stringResource(R.string.repeat_every)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.attachments), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { picker.launch(arrayOf("image/*", "application/pdf")) }) {
                    Icon(Icons.Default.AttachFile, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.add))
                }
            }
            attachments.forEach { a ->
                AssistChip(
                    onClick = {
                        val file = File(File(context.filesDir, "attachments"), a.storedName)
                        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
                        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, a.mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        runCatching { context.startActivity(Intent.createChooser(view, a.displayName)) }
                    },
                    label = { Text(a.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = { Icon(Icons.Default.Close, stringResource(R.string.remove), Modifier.clickable { vm.removeAttachment(a.id) }) },
                )
            }
            vm.pendingAttachments.forEachIndexed { i, uri ->
                AssistChip(onClick = {}, label = { Text(uri.lastPathSegment ?: "file", maxLines = 1) },
                    trailingIcon = { Icon(Icons.Default.Close, stringResource(R.string.remove), Modifier.clickable { vm.pendingAttachments.removeAt(i) }) })
            }
            vm.error?.let { Text(stringResource(it.messageRes()), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("form_error")) }
            Button(onClick = vm::save, enabled = !vm.saving, modifier = Modifier.fillMaxWidth().testTag("save")) { Text(stringResource(R.string.save)) }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            stringResource(R.string.delete_transaction_title), stringResource(R.string.delete_transaction_msg),
            onConfirm = { vm.delete() }, onDismiss = { confirmDelete = false },
        )
    }
}

fun repeatLabel(o: RepeatOption) = when (o) {
    RepeatOption.NONE -> R.string.repeat_none
    RepeatOption.DAILY -> R.string.freq_daily
    RepeatOption.WEEKLY -> R.string.freq_weekly
    RepeatOption.MONTHLY -> R.string.freq_monthly
    RepeatOption.YEARLY -> R.string.freq_yearly
}

