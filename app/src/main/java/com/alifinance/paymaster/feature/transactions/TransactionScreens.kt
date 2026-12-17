package com.alifinance.paymaster.feature.transactions

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.alifinance.paymaster.R
import com.alifinance.paymaster.core.ui.PmGlyph
import com.alifinance.paymaster.core.ui.accountIconKey
import com.alifinance.paymaster.core.database.entity.CategoryEntity
import com.alifinance.paymaster.core.database.entity.TransactionType
import com.alifinance.paymaster.core.database.model.TransactionRow
import com.alifinance.paymaster.core.ui.AmountText
import com.alifinance.paymaster.core.ui.AppScaffold
import com.alifinance.paymaster.core.ui.ConfirmDialog
import com.alifinance.paymaster.core.ui.DateField
import com.alifinance.paymaster.core.ui.EmptyState
import com.alifinance.paymaster.core.ui.LoadingState
import com.alifinance.paymaster.core.ui.LocalPm
import com.alifinance.paymaster.core.ui.MoneyField
import com.alifinance.paymaster.core.ui.PmButton
import com.alifinance.paymaster.core.ui.PmCard
import com.alifinance.paymaster.core.ui.PmDimens
import com.alifinance.paymaster.core.ui.PmDivider
import com.alifinance.paymaster.core.ui.PmFab
import com.alifinance.paymaster.core.ui.PmForm
import com.alifinance.paymaster.core.ui.PmFormError
import com.alifinance.paymaster.core.ui.PmIconBadge
import com.alifinance.paymaster.core.ui.PmOutlineButton
import com.alifinance.paymaster.core.ui.PmPickerSheet
import com.alifinance.paymaster.core.ui.PmRow
import com.alifinance.paymaster.core.ui.PmSearchField
import com.alifinance.paymaster.core.ui.PmSectionHeader
import com.alifinance.paymaster.core.ui.PmTabs
import com.alifinance.paymaster.core.ui.PmTextField
import com.alifinance.paymaster.core.ui.Selector
import com.alifinance.paymaster.core.ui.colorOr
import com.alifinance.paymaster.core.ui.isolatedJoin
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.alifinance.paymaster.core.ui.rememberDateFormatter
import com.alifinance.paymaster.data.TransactionSort
import com.alifinance.paymaster.domain.AmountCalculator
import com.alifinance.paymaster.navigation.Routes
import java.io.File
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

// --------------------------------------------------------------------------------- rows

@Composable
fun transactionTitle(row: TransactionRow): String = when {
    row.transferId != null -> stringResource(
        if (row.type == TransactionType.TRANSFER_OUT) R.string.transfer_to else R.string.transfer_from,
        row.counterpartAccountName.orEmpty(),
    )
    else -> row.categoryName?.let { c -> row.subcategoryName?.let { "$c › $it" } ?: c }
        ?: stringResource(if (row.type == TransactionType.INCOME) R.string.income else R.string.expense)
}

@Composable
fun amountColor(row: TransactionRow): Color = when (row.type) {
    TransactionType.INCOME, TransactionType.TRANSFER_IN -> LocalPm.current.income
    TransactionType.EXPENSE, TransactionType.TRANSFER_OUT -> LocalPm.current.expense
}

/** Paymaster-style row: coloured category badge, category title, comment, account; amount on the end. */
@Composable
fun TransactionRowItem(row: TransactionRow, showDate: Boolean = false, onClick: () -> Unit) {
    val pm = LocalPm.current
    val fmt = rememberDateFormatter()
    Column(Modifier.fillMaxWidth().background(pm.card).clickable(onClick = onClick).testTag("tx_${row.id}")) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (row.transferId != null) PmIconBadge(pm.textSecondary, icon = PmGlyph.Transfer, size = 36)
            else {
                val title = row.categoryName ?: "?"
                PmIconBadge(colorOr(row.categoryColor, pm.accent), letter = title, size = 36, iconKey = row.categoryIcon)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(transactionTitle(row), color = pm.text, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (row.note.isNotBlank()) Text(row.note, color = pm.textSecondary, fontSize = 15.sp, fontWeight = FontWeight.Light, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = buildList {
                    add(row.accountName)
                    row.projectName?.let { add(it) }
                    if (showDate) add(row.date.format(fmt))
                }.let { isolatedJoin(it) }
                Text(sub, color = pm.textMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                AmountText(row.signedAmountMinor, row.currencyCode, color = amountColor(row), showSign = true, style = androidx.compose.ui.text.TextStyle(fontSize = 17.sp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (row.scheduleId != null) Icon(PmGlyph.Repeat, null, Modifier.size(14.dp).padding(start = 2.dp), tint = pm.textMuted)
                    if (row.attachmentCount > 0) Icon(PmGlyph.Attach, null, Modifier.size(14.dp).padding(start = 2.dp), tint = pm.textMuted)
                }
            }
        }
        PmDivider()
    }
}

@Composable
fun dayLabel(date: LocalDate, fmt: DateTimeFormatter): String {
    val today = LocalDate.now()
    return when (date) {
        today -> stringResource(R.string.today)
        today.minusDays(1) -> stringResource(R.string.yesterday)
        else -> date.format(fmt)
    }
}

/** Shape for an item that is part of a card spread over several list items. */
fun segmentShape(first: Boolean, last: Boolean, r: Dp = PmDimens.cardRadius): Shape =
    RoundedCornerShape(if (first) r else 0.dp, if (first) r else 0.dp, if (last) r else 0.dp, if (last) r else 0.dp)

/**
 * Lists rows grouped by day, each day a card with a header that shows the date and the day's
 * total per currency (transfers left out, as they move money rather than spend it).
 */
fun LazyListScope.transactionList(
    rows: List<TransactionRow>,
    formatter: DateTimeFormatter,
    onClick: (TransactionRow) -> Unit,
) {
    val days = rows.groupBy { it.date }
    for ((date, items) in days) {
        item(key = "h_${date}_${items.first().id}") {
            val pm = LocalPm.current
            val totals = items.filter { it.transferId == null }.groupBy { it.currencyCode }.mapValues { (_, l) -> l.sumOf { it.signedAmountMinor } }
            Column(Modifier.padding(horizontal = PmDimens.cardInset).padding(top = 8.dp)) {
                Row(
                    Modifier.fillMaxWidth().clip(segmentShape(first = true, last = false)).background(pm.listItem).height(32.dp).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(dayLabel(date, formatter), color = pm.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    totals.forEach { (cur, v) ->
                        AmountText(v, cur, color = pm.textSecondary, showSign = true, style = androidx.compose.ui.text.TextStyle(fontSize = 13.sp), modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
        items.forEachIndexed { i, r ->
            item(key = r.id) {
                Box(Modifier.padding(horizontal = PmDimens.cardInset).clip(segmentShape(first = false, last = i == items.lastIndex))) {
                    TransactionRowItem(r) { onClick(r) }
                }
            }
        }
    }
}

/** A month header: the month's label, its net per currency, and a chevron that opens/closes it. */
@Composable
private fun MonthRow(month: YearMonth, rows: List<TransactionRow>, open: Boolean, onToggle: () -> Unit) {
    val pm = LocalPm.current
    val totals = rows.filter { it.transferId == null }.groupBy { it.currencyCode }.mapValues { (_, l) -> l.sumOf { it.signedAmountMinor } }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).testTag("month_${month}")
            .padding(horizontal = PmDimens.cardInset).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = if (open) stringResource(R.string.collapse) else stringResource(R.string.expand),
            tint = pm.textSecondary,
        )
        Spacer(Modifier.width(8.dp))
        Text(com.alifinance.paymaster.core.common.Dates.monthLabel(month), color = pm.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            totals.forEach { (cur, v) -> AmountText(v, cur, color = pm.textSecondary, showSign = true, style = androidx.compose.ui.text.TextStyle(fontSize = 13.sp)) }
        }
    }
}

/**
 * [transactionList], grouped one level further by month: each month is its own collapsible section,
 * showing its net per currency in the header; days (and their rows) render only while that month is
 * open. [openMonths] holds the currently expanded months (empty collapses everything).
 */
fun LazyListScope.monthGroupedTransactionList(
    rows: List<TransactionRow>,
    formatter: DateTimeFormatter,
    openMonths: Set<YearMonth>,
    onToggleMonth: (YearMonth) -> Unit,
    onClick: (TransactionRow) -> Unit,
) {
    val months = rows.groupBy { YearMonth.from(it.date) }
    for ((month, monthRows) in months) {
        item(key = "month_$month") { MonthRow(month, monthRows, month in openMonths) { onToggleMonth(month) } }
        if (month in openMonths) transactionList(monthRows, formatter, onClick)
    }
}

// --------------------------------------------------------------------------------- list

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(nav: NavController, vm: TransactionsViewModel = hiltViewModel()) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val lookups by vm.lookups.collectAsStateWithLifecycle()
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var showSort by rememberSaveable { mutableStateOf(false) }
    // Which months are expanded, as "yyyy-MM" strings (YearMonth itself isn't Saveable). Null = not
    // yet initialized; initialized to the newest month only, once the list has loaded.
    var openMonthsText by rememberSaveable { mutableStateOf<String?>(null) }
    val fmt = rememberDateFormatter()
    val pm = LocalPm.current

    AppScaffold(
        title = stringResource(R.string.nav_transactions),
        actions = {
            IconButton(onClick = { showSort = true }, modifier = Modifier.testTag("sort")) { Icon(PmGlyph.Sort, stringResource(R.string.sort)) }
            IconButton(onClick = { showFilters = true }, modifier = Modifier.testTag("filters")) {
                Icon(PmGlyph.Filter, stringResource(R.string.filters), tint = if (filter.isActive) pm.search else Color.White)
            }
        },
        floatingActionButton = {
            PmFab(onClick = { nav.navigate(Routes.txEdit()) }, modifier = Modifier.testTag("add_transaction")) {
                Icon(PmGlyph.Add, stringResource(R.string.add_transaction))
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            PmSearchField(
                filter.query, { q -> vm.update { it.copy(query = q) } }, stringResource(R.string.search_transactions),
                Modifier.padding(horizontal = PmDimens.cardInset, vertical = 4.dp),
            )
            val typeTabs = listOf(null, TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER_OUT)
            val selectedType = when {
                filter.types.isEmpty() -> null
                filter.types == setOf(TransactionType.EXPENSE) -> TransactionType.EXPENSE
                filter.types == setOf(TransactionType.INCOME) -> TransactionType.INCOME
                filter.types == setOf(TransactionType.TRANSFER_IN, TransactionType.TRANSFER_OUT) -> TransactionType.TRANSFER_OUT
                else -> null
            }
            PmTabs(
                typeTabs, selectedType,
                label = { t -> stringResource(when (t) { null -> R.string.all; TransactionType.EXPENSE -> R.string.expense; TransactionType.INCOME -> R.string.income; else -> R.string.transfer }) },
                onSelect = { t ->
                    vm.update { f ->
                        f.copy(types = when (t) {
                            null -> emptySet()
                            TransactionType.TRANSFER_OUT -> setOf(TransactionType.TRANSFER_IN, TransactionType.TRANSFER_OUT)
                            else -> setOf(t)
                        })
                    }
                },
                tag = { t -> "type_${t?.name ?: "ALL"}" },
                modifier = Modifier.padding(horizontal = PmDimens.cardInset, vertical = 4.dp),
            )
            when {
                rows == null -> LoadingState()
                rows!!.isEmpty() -> EmptyState(
                    Icons.AutoMirrored.Filled.ReceiptLong,
                    if (filter.isActive) R.string.empty_filtered_title else R.string.empty_tx_title,
                    if (filter.isActive) R.string.empty_filtered_msg else R.string.empty_tx_msg,
                )
                else -> {
                    val list = rows!!
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                        val byCurrency = list.filter { it.transferId == null }.groupBy { it.currencyCode }
                        if (filter.isActive && byCurrency.isNotEmpty()) item(key = "summary") {
                            PmCard(Modifier.padding(horizontal = PmDimens.cardInset, vertical = 4.dp)) {
                                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(stringResource(R.string.results_count, list.size), color = pm.textSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                    Column(horizontalAlignment = Alignment.End) {
                                        byCurrency.forEach { (cur, items) ->
                                            val sum = items.sumOf { it.signedAmountMinor }
                                            AmountText(sum, cur, color = if (sum < 0) pm.expense else pm.income, showSign = true)
                                        }
                                    }
                                }
                            }
                        }
                        if (filter.sort == TransactionSort.DATE_DESC || filter.sort == TransactionSort.DATE_ASC) {
                            val months = list.map { YearMonth.from(it.date) }.distinct()
                            if (openMonthsText == null) openMonthsText = months.firstOrNull()?.toString().orEmpty()
                            val openMonths = openMonthsText.orEmpty().split(",").filter { it.isNotBlank() }.mapNotNull { runCatching { YearMonth.parse(it) }.getOrNull() }.toSet()
                            monthGroupedTransactionList(
                                list, fmt, openMonths,
                                onToggleMonth = { m ->
                                    openMonthsText = (if (m in openMonths) openMonths - m else openMonths + m).joinToString(",")
                                },
                            ) { nav.navigate(Routes.transaction(it.id)) }
                        } else {
                            // Sorted by amount: one card, each row with its date.
                            list.forEachIndexed { i, r ->
                                item(key = r.id) {
                                    Box(Modifier.padding(horizontal = PmDimens.cardInset).padding(top = if (i == 0) 8.dp else 0.dp).clip(segmentShape(i == 0, i == list.lastIndex))) {
                                        TransactionRowItem(r, showDate = true) { nav.navigate(Routes.transaction(r.id)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSort) {
        val labels = sortLabels
        PmPickerSheet(
            title = stringResource(R.string.sort), items = TransactionSort.entries, selected = filter.sort,
            labelOf = { s -> labels[s.ordinal] }, onPick = { s -> s?.let { v -> vm.update { it.copy(sort = v) } }; showSort = false },
            onDismiss = { showSort = false },
        )
    }

    if (showFilters) {
        ModalBottomSheet(
            onDismissRequest = { showFilters = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = pm.card, shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp), dragHandle = null,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.filters), color = pm.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(16.dp))
                PmDivider()
                Selector(
                    stringResource(R.string.account), lookups.accounts, lookups.accounts.firstOrNull { it.id == filter.accountId },
                    { it.name }, { a -> vm.update { it.copy(accountId = a.id) } },
                    noneLabel = stringResource(R.string.all), onNone = { vm.update { it.copy(accountId = null) } },
                )
                Selector(
                    stringResource(R.string.category), lookups.categories, lookups.categories.firstOrNull { it.id == filter.categoryId },
                    { it.name }, { c -> vm.update { it.copy(categoryId = c.id) } },
                    noneLabel = stringResource(R.string.all), onNone = { vm.update { it.copy(categoryId = null) } },
                    leading = { c -> PmIconBadge(colorOr(c.color, pm.accent), letter = c.name, size = 28, iconKey = c.icon) },
                )
                Selector(
                    stringResource(R.string.project), lookups.projects, lookups.projects.firstOrNull { it.id == filter.projectId },
                    { it.name }, { p -> vm.update { it.copy(projectId = p.id) } },
                    noneLabel = stringResource(R.string.all), onNone = { vm.update { it.copy(projectId = null) } },
                )
                DateField(stringResource(R.string.from), filter.from, { d -> vm.update { it.copy(from = d) } }, clearable = true)
                DateField(stringResource(R.string.to), filter.to, { d -> vm.update { it.copy(to = d) } }, clearable = true)
                Row(Modifier.fillMaxWidth().padding(12.dp).navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PmOutlineButton(onClick = { vm.update { com.alifinance.paymaster.data.TransactionFilter(sort = it.sort) } }, Modifier.weight(1f)) { Text(stringResource(R.string.clear_filters)) }
                    PmButton(onClick = { showFilters = false }, Modifier.weight(1f)) { Text(stringResource(R.string.done).uppercase()) }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

private val sortLabels: List<String>
    @Composable get() = listOf(
        stringResource(R.string.sort_date_desc), stringResource(R.string.sort_date_asc),
        stringResource(R.string.sort_amount_desc), stringResource(R.string.sort_amount_asc),
    )

// --------------------------------------------------------------------------------- details

@Composable
fun TransactionDetailScreen(nav: NavController, vm: TransactionDetailViewModel = hiltViewModel()) {
    val row by vm.row.collectAsStateWithLifecycle()
    val attachments by vm.attachments.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    val fmt = rememberDateFormatter()
    val pm = LocalPm.current
    val context = LocalContext.current
    LaunchedEffect(vm.gone) { if (vm.gone) nav.popBackStack() }

    AppScaffold(
        title = stringResource(R.string.transaction_details),
        onBack = { nav.popBackStack() },
        actions = {
            IconButton(onClick = { confirmDelete = true }, modifier = Modifier.testTag("delete")) { Icon(PmGlyph.Delete, stringResource(R.string.delete)) }
        },
        floatingActionButton = {
            row?.let { r -> PmFab(onClick = { nav.navigate(Routes.txEdit(r.id)) }, modifier = Modifier.testTag("edit")) { Icon(PmGlyph.Edit, stringResource(R.string.edit)) } }
        },
    ) { padding ->
        val r = row
        if (r == null) { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = PmDimens.cardInset)) {
            PmCard(Modifier.padding(top = 8.dp)) {
                Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (r.transferId != null) PmIconBadge(pm.textSecondary, icon = PmGlyph.Transfer, size = 56)
                    else PmIconBadge(colorOr(r.categoryColor, pm.accent), letter = r.categoryName ?: "?", size = 56, iconKey = r.categoryIcon)
                    Spacer(Modifier.height(10.dp))
                    Text(transactionTitle(r), color = pm.text, fontSize = 19.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp))
                    Spacer(Modifier.height(6.dp))
                    AmountText(r.signedAmountMinor, r.currencyCode, color = amountColor(r), showSign = true, style = androidx.compose.ui.text.TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Light), modifier = Modifier.testTag("detail_amount"))
                }
            }
            PmSectionHeader(stringResource(R.string.summary))
            PmCard {
                PmRow(stringResource(R.string.account), onClick = { nav.navigate(Routes.account(r.accountId)) }) { Text(r.accountName) }
                if (r.transferId != null) PmRow(stringResource(if (r.type == TransactionType.TRANSFER_OUT) R.string.to_account else R.string.from_account)) { Text(r.counterpartAccountName.orEmpty()) }
                r.categoryId?.let { cid -> PmRow(stringResource(R.string.category), onClick = { nav.navigate(Routes.category(cid)) }) { Text(r.categoryName.orEmpty()) } }
                r.subcategoryName?.let { PmRow(stringResource(R.string.subcategory)) { Text(it) } }
                PmRow(stringResource(R.string.date)) { Text(dayLabel(r.date, fmt)) }
                r.projectName?.let { name -> PmRow(stringResource(R.string.project), onClick = { r.projectId?.let { nav.navigate(Routes.project(it)) } }) { Icon(Icons.Default.Work, null, Modifier.size(16.dp), tint = pm.textSecondary); Spacer(Modifier.width(4.dp)); Text(name) } }
                if (r.scheduleId != null) PmRow(stringResource(R.string.repeat)) { Icon(PmGlyph.Repeat, null, Modifier.size(18.dp), tint = pm.textSecondary) }
            }
            if (r.note.isNotBlank() || r.description.isNotBlank()) {
                PmSectionHeader(stringResource(R.string.comment))
                PmCard {
                    Column(Modifier.padding(12.dp)) {
                        if (r.note.isNotBlank()) Text(r.note, color = pm.text, fontSize = 17.sp)
                        if (r.description.isNotBlank()) Text(r.description, color = pm.textSecondary, fontSize = 15.sp, fontWeight = FontWeight.Light)
                    }
                }
            }
            if (attachments.isNotEmpty()) {
                PmSectionHeader(stringResource(R.string.attachments), PmGlyph.Attach)
                PmCard {
                    attachments.forEach { a ->
                        PmRow(a.displayName, onClick = {
                            val file = File(File(context.filesDir, "attachments"), a.storedName)
                            val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
                            val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, a.mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            runCatching { context.startActivity(Intent.createChooser(view, a.displayName)) }
                        })
                    }
                }
            }
            if (r.transferId == null) {
                Spacer(Modifier.height(12.dp))
                PmOutlineButton(onClick = { vm.duplicate { nav.navigate(Routes.transaction(it)) } }, Modifier.fillMaxWidth().background(pm.card, RoundedCornerShape(4.dp)).testTag("duplicate")) {
                    Icon(PmGlyph.Copy, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.duplicate))
                }
            }
            Spacer(Modifier.height(96.dp))
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            stringResource(R.string.delete_transaction_title), stringResource(R.string.delete_transaction_msg),
            onConfirm = { vm.delete() }, onDismiss = { confirmDelete = false },
        )
    }
}

// --------------------------------------------------------------------------------- editor

@Composable
fun TransactionEditScreen(nav: NavController, vm: TransactionEditViewModel = hiltViewModel()) {
    val lookups by vm.lookups.collectAsStateWithLifecycle()
    val attachments by vm.attachments.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var keypad by rememberSaveable { mutableStateOf(vm.isNew) }
    var pickCategory by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val pm = LocalPm.current
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.done.collect { nav.popBackStack() } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.pendingAttachments.add(it) } }

    AppScaffold(
        title = stringResource(if (vm.isNew) R.string.new_transaction else R.string.edit_transaction),
        onBack = { nav.popBackStack() },
        actions = {
            if (!vm.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(PmGlyph.Delete, stringResource(R.string.delete)) }
            IconButton(onClick = vm::save, enabled = !vm.saving, modifier = Modifier.testTag("save")) { Icon(PmGlyph.Check, stringResource(R.string.save)) }
        },
    ) { padding ->
        if (!vm.loaded) { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        if (lookups.accounts.isEmpty()) {
            EmptyState(
                Icons.AutoMirrored.Filled.ReceiptLong, R.string.need_account_title, R.string.need_account_msg, Modifier.padding(padding),
            ) { PmButton(onClick = { nav.navigate(Routes.accountEdit()) }) { Text(stringResource(R.string.add_account).uppercase()) } }
            return@AppScaffold
        }
        Column(Modifier.padding(padding).fillMaxSize()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = PmDimens.cardInset),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PmTabs(
                    EntryMode.entries, vm.mode,
                    label = { m -> stringResource(when (m) { EntryMode.EXPENSE -> R.string.expense; EntryMode.INCOME -> R.string.income; EntryMode.TRANSFER -> R.string.transfer }) },
                    onSelect = vm::changeMode, enabled = vm::canSwitchTo, tag = { "mode_${it.name}" },
                    modifier = Modifier.padding(top = 4.dp),
                )
                val cur = vm.currencyOf(vm.accountId)
                PmForm {
                    AmountRow(vm.amount, cur, active = keypad, color = when (vm.mode) { EntryMode.EXPENSE -> pm.expense; EntryMode.INCOME -> pm.income; else -> pm.text }) {
                        focus.clearFocus(); keypad = true
                    }
                    Selector(
                        stringResource(if (vm.mode == EntryMode.TRANSFER) R.string.from_account else R.string.account),
                        lookups.accounts, lookups.accounts.firstOrNull { it.id == vm.accountId }, { "${it.name} (${it.currencyCode})" },
                        { vm.accountId = it.id }, testTag = "account_selector",
                        leading = { a -> PmIconBadge(colorOr(a.color, pm.accent), size = 28, iconKey = accountIconKey(a)) },
                    )
                    if (vm.mode == EntryMode.TRANSFER) {
                        Selector(
                            stringResource(R.string.to_account), lookups.accounts.filter { it.id != vm.accountId },
                            lookups.accounts.firstOrNull { it.id == vm.toAccountId }, { "${it.name} (${it.currencyCode})" },
                            { vm.toAccountId = it.id }, testTag = "to_account_selector",
                            leading = { a -> PmIconBadge(colorOr(a.color, pm.accent), size = 28, iconKey = accountIconKey(a)) },
                        )
                        if (vm.crossCurrency) {
                            MoneyField(vm.toAmount, { vm.toAmount = it }, stringResource(R.string.amount_received), vm.currencyOf(vm.toAccountId), Modifier.testTag("to_amount"))
                            Text(stringResource(R.string.cross_currency_hint), color = pm.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                        }
                    }
                }
                if (vm.mode != EntryMode.TRANSFER) {
                    PmForm {
                        val cat = lookups.categories.firstOrNull { it.id == vm.categoryId }
                        PmRow(
                            stringResource(R.string.category), Modifier.testTag("category_selector"), onClick = { focus.clearFocus(); pickCategory = true },
                            leading = { Box(Modifier.padding(start = 10.dp)) { PmIconBadge(colorOr(cat?.color, pm.textMuted), letter = cat?.name ?: "?", size = 28, iconKey = cat?.icon) } },
                        ) { Text(cat?.name ?: stringResource(R.string.uncategorized), color = if (cat == null) pm.textMuted else pm.text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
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
                }
                PmForm {
                    DateField(stringResource(R.string.date), vm.date, { it?.let { d -> vm.date = d } })
                    if (vm.isNew) {
                        Selector(stringResource(R.string.repeat), RepeatOption.entries, vm.repeat, { stringResource(repeatLabel(it)) }, { vm.repeat = it })
                        if (vm.repeat != RepeatOption.NONE) {
                            PmTextField(
                                vm.repeatInterval, { v -> vm.repeatInterval = v.filter(Char::isDigit).take(3) },
                                label = { Text(stringResource(R.string.repeat_every)) }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.onFocusChanged { if (it.isFocused) keypad = false },
                            )
                        }
                    }
                    PmTextField(
                        vm.note, { vm.note = it }, singleLine = true,
                        placeholder = { Text(stringResource(R.string.comment)) },
                        modifier = Modifier.testTag("note").onFocusChanged { if (it.isFocused) keypad = false },
                    )
                    if (vm.mode != EntryMode.TRANSFER) {
                        PmTextField(
                            vm.description, { vm.description = it }, minLines = 2,
                            placeholder = { Text(stringResource(R.string.description)) },
                            modifier = Modifier.onFocusChanged { if (it.isFocused) keypad = false },
                        )
                    }
                }
                PmForm {
                    PmRow(stringResource(R.string.attachments), onClick = { picker.launch(arrayOf("image/*", "application/pdf")) }, chevron = false,
                        leading = { Box(Modifier.padding(start = 12.dp)) { Icon(PmGlyph.Attach, null, Modifier.size(22.dp), tint = pm.textSecondary) } },
                    ) { Icon(PmGlyph.Add, stringResource(R.string.add), tint = pm.accent) }
                    attachments.forEach { a ->
                        PmRow(a.displayName, onClick = {
                            val file = File(File(context.filesDir, "attachments"), a.storedName)
                            val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
                            val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, a.mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            runCatching { context.startActivity(Intent.createChooser(view, a.displayName)) }
                        }, chevron = false) {
                            IconButton(onClick = { vm.removeAttachment(a.id) }) { Icon(PmGlyph.Close, stringResource(R.string.remove), tint = pm.textSecondary) }
                        }
                    }
                    vm.pendingAttachments.forEachIndexed { i, uri ->
                        PmRow(uri.lastPathSegment ?: "file", chevron = false) {
                            IconButton(onClick = { vm.pendingAttachments.removeAt(i) }) { Icon(PmGlyph.Close, stringResource(R.string.remove), tint = pm.textSecondary) }
                        }
                    }
                }
                PmFormError(vm.error)
                Spacer(Modifier.height(16.dp))
            }
            if (keypad) {
                AmountKeypad(
                    onKey = { k -> vm.amount = AmountCalculator.press(vm.amount, k) },
                    onBackspace = { vm.amount = AmountCalculator.backspace(vm.amount) },
                    onEquals = { vm.evaluateAmount() },
                    onDone = { vm.evaluateAmount(); keypad = false },
                )
            }
        }
    }
    if (pickCategory) {
        CategoryGridSheet(
            categories = vm.categoriesForMode(), selectedId = vm.categoryId,
            onPick = { c -> vm.categoryId = c?.id; vm.subcategoryId = null; pickCategory = false },
            onDismiss = { pickCategory = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            stringResource(R.string.delete_transaction_title), stringResource(R.string.delete_transaction_msg),
            onConfirm = { vm.delete() }, onDismiss = { confirmDelete = false },
        )
    }
}

/** Large amount display with the currency in its own cell, as in Paymaster's editor. */
@Composable
private fun AmountRow(text: String, currency: String, active: Boolean, color: Color, onClick: () -> Unit) {
    val pm = LocalPm.current
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(58.dp).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.amount), color = pm.textSecondary, fontSize = 15.sp, modifier = Modifier.padding(start = 12.dp))
            Text(
                text.ifEmpty { "0" }, color = if (text.isEmpty()) pm.textMuted else color, fontSize = 28.sp, fontWeight = FontWeight.Light,
                textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp).testTag("amount"),
            )
            Box(Modifier.width(PmDimens.currencyCell).fillMaxHeight().background(if (active) pm.listItem else Color.Transparent), contentAlignment = Alignment.Center) {
                Text(currency, color = pm.textSecondary, fontSize = 17.sp)
            }
        }
        PmDivider()
    }
}

/** Calculator keypad: an operator row and a 3×4 digit grid, like Paymaster's. */
@Composable
fun AmountKeypad(onKey: (Char) -> Unit, onBackspace: () -> Unit, onEquals: () -> Unit, onDone: () -> Unit) {
    val pm = LocalPm.current
    val opBg = if (pm.dark) Color(0xFF3E3C4A) else Color(0xFF819BAF)
    val keyBg = if (pm.dark) Color(0xFF2B2B33) else Color(0xFFC0CED8)
    val keyText = if (pm.dark) Color.White else Color(0xFF134763)
    val line = if (pm.dark) Color(0xFF1C1C22) else Color(0xFFE0E6EB)
    // Calculator keys keep their usual left-to-right order in Arabic too.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Column(Modifier.fillMaxWidth().background(line).navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(PmDimens.keyRow)) {
            listOf(AmountCalculator.DIVIDE, AmountCalculator.TIMES, AmountCalculator.MINUS, AmountCalculator.PLUS).forEach { op ->
                Key(op.toString(), opBg, Color.White, Modifier.weight(1f), "key_op_$op") { onKey(op) }
            }
            Key("=", opBg, Color.White, Modifier.weight(2f), "key_equals", onEquals)
        }
        val rows = listOf("789", "456", "123")
        rows.forEach { r ->
            Row(Modifier.fillMaxWidth().height(52.dp).padding(top = 1.dp)) {
                r.forEach { d -> Key(d.toString(), keyBg, keyText, Modifier.weight(1f).padding(start = 1.dp), "key_$d") { onKey(d) } }
            }
        }
        Row(Modifier.fillMaxWidth().height(52.dp).padding(top = 1.dp)) {
            Key(".", keyBg, keyText, Modifier.weight(1f).padding(start = 1.dp), "key_dot") { onKey('.') }
            Key("0", keyBg, keyText, Modifier.weight(1f).padding(start = 1.dp), "key_0") { onKey('0') }
            Box(Modifier.weight(1f).fillMaxHeight().padding(start = 1.dp).background(keyBg).clickable(onClick = onBackspace).testTag("key_back"), contentAlignment = Alignment.Center) {
                Icon(PmGlyph.Backspace, stringResource(R.string.remove), tint = keyText)
            }
        }
        Box(Modifier.fillMaxWidth().height(44.dp).background(pm.accent).clickable(onClick = onDone).testTag("key_done"), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.done).uppercase(), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
    }
}

@Composable
private fun Key(label: String, bg: Color, fg: Color, modifier: Modifier, tag: String, onClick: () -> Unit) {
    Box(modifier.fillMaxHeight().background(bg).clickable(onClick = onClick).testTag(tag), contentAlignment = Alignment.Center) {
        Text(label, color = fg, fontSize = 23.sp)
    }
}

/** Category picker laid out as a grid of coloured badges. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryGridSheet(categories: List<CategoryEntity>, selectedId: Long?, onPick: (CategoryEntity?) -> Unit, onDismiss: () -> Unit) {
    val pm = LocalPm.current
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = pm.card, shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp), dragHandle = null,
    ) {
        Text(stringResource(R.string.choose_category), color = pm.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(16.dp))
        PmDivider()
        LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxWidth().heightIn(max = 520.dp), contentPadding = PaddingValues(8.dp)) {
            item {
                CategoryCell(stringResource(R.string.uncategorized), pm.textMuted, selectedId == null, "cat_none") { onPick(null) }
            }
            items(categories, key = { it.id }) { c ->
                CategoryCell(c.name, colorOr(c.color, pm.accent), c.id == selectedId, "cat_${c.id}", c.icon) { onPick(c) }
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(16.dp))
    }
}

@Composable
private fun CategoryCell(name: String, color: Color, selected: Boolean, tag: String, iconKey: String? = null, onClick: () -> Unit) {
    val pm = LocalPm.current
    Column(
        Modifier.padding(4.dp).clip(RoundedCornerShape(4.dp)).background(if (selected) pm.listItem else Color.Transparent)
            .clickable(onClick = onClick).padding(vertical = 8.dp).testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PmIconBadge(color, letter = name, size = 44, iconKey = iconKey)
        Spacer(Modifier.height(4.dp))
        Text(name, color = pm.text, fontSize = 12.sp, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
    }
}

fun repeatLabel(o: RepeatOption) = when (o) {
    RepeatOption.NONE -> R.string.repeat_none
    RepeatOption.DAILY -> R.string.freq_daily
    RepeatOption.WEEKLY -> R.string.freq_weekly
    RepeatOption.MONTHLY -> R.string.freq_monthly
    RepeatOption.YEARLY -> R.string.freq_yearly
}
