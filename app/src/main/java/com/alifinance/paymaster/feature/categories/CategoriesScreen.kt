package com.alifinance.paymaster.feature.categories

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.lifecycle.SavedStateHandle
import com.alifinance.paymaster.core.ui.AmountText
import com.alifinance.paymaster.core.ui.LocalPm
import com.alifinance.paymaster.core.ui.PmCard
import com.alifinance.paymaster.core.ui.PmDimens
import com.alifinance.paymaster.core.ui.PmDivider
import com.alifinance.paymaster.core.ui.PmFab
import com.alifinance.paymaster.core.ui.PmIconBadge
import com.alifinance.paymaster.core.ui.PmRow
import com.alifinance.paymaster.core.ui.PmSectionHeader
import com.alifinance.paymaster.core.ui.PmSwitchRow
import com.alifinance.paymaster.core.ui.PmTabs
import com.alifinance.paymaster.core.ui.PmTextField
import com.alifinance.paymaster.core.ui.rememberDateFormatter
import com.alifinance.paymaster.data.TransactionFilter
import com.alifinance.paymaster.data.TransactionRepository
import com.alifinance.paymaster.domain.Clock
import com.alifinance.paymaster.feature.transactions.segmentShape
import com.alifinance.paymaster.feature.transactions.transactionList
import com.alifinance.paymaster.navigation.Routes
import java.time.LocalDate
import kotlinx.coroutines.flow.map
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.alifinance.paymaster.R
import androidx.compose.ui.graphics.Color
import com.alifinance.paymaster.core.ui.PmIconCatalog
import com.alifinance.paymaster.core.ui.PmIconPickerSheet
import com.alifinance.paymaster.core.ui.PmGlyph
import com.alifinance.paymaster.core.database.entity.CategoryEntity
import com.alifinance.paymaster.core.database.entity.CategoryKind
import com.alifinance.paymaster.core.database.entity.SubcategoryEntity
import com.alifinance.paymaster.core.ui.AppScaffold
import com.alifinance.paymaster.core.ui.ColorPicker
import com.alifinance.paymaster.core.ui.ConfirmDialog
import com.alifinance.paymaster.core.ui.EmptyState
import com.alifinance.paymaster.core.ui.LoadingState
import com.alifinance.paymaster.core.ui.PaletteColors
import com.alifinance.paymaster.core.ui.colorOr
import com.alifinance.paymaster.core.ui.messageRes
import com.alifinance.paymaster.data.CategoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class CategoriesViewModel @Inject constructor(private val repo: CategoryRepository) : ViewModel() {
    val data = combine(repo.observeCategories(), repo.observeSubcategories()) { c, s -> c to s }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    var error by mutableStateOf<Throwable?>(null)

    fun saveCategory(c: CategoryEntity, onOk: () -> Unit) = viewModelScope.launch {
        error = null
        runCatching { repo.save(c) }.onSuccess { onOk() }.onFailure { error = it }
    }

    fun saveSub(s: SubcategoryEntity, onOk: () -> Unit) = viewModelScope.launch {
        error = null
        runCatching { repo.saveSubcategory(s) }.onSuccess { onOk() }.onFailure { error = it }
    }

    fun deleteCategory(id: Long) = viewModelScope.launch { repo.delete(id) }
    fun deleteSub(id: Long) = viewModelScope.launch { repo.deleteSubcategory(id) }
}

internal sealed interface Editing {
    data class Cat(val c: CategoryEntity) : Editing
    data class Sub(val s: SubcategoryEntity) : Editing
}

@Composable
fun CategoriesScreen(nav: NavController, vm: CategoriesViewModel = hiltViewModel()) {
    val data by vm.data.collectAsStateWithLifecycle()
    var kind by rememberSaveable { mutableStateOf(CategoryKind.EXPENSE) }
    var editing by remember { mutableStateOf<Editing?>(null) }
    val pm = LocalPm.current
    AppScaffold(
        title = stringResource(R.string.categories),
        onBack = { nav.popBackStack() },
        floatingActionButton = {
            PmFab(onClick = { editing = Editing.Cat(CategoryEntity(name = "", kind = kind, color = PaletteColors[0])) }, modifier = Modifier.testTag("add_category")) {
                Icon(PmGlyph.Add, stringResource(R.string.add))
            }
        },
    ) { padding ->
        val (cats, subs) = data ?: run { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        Column(Modifier.padding(padding).fillMaxSize()) {
            PmTabs(
                CategoryKind.entries, kind, label = { k -> stringResource(if (k == CategoryKind.EXPENSE) R.string.expenses else R.string.income) },
                onSelect = { kind = it }, tag = { "kind_${it.name}" },
                modifier = Modifier.padding(horizontal = PmDimens.cardInset, vertical = 4.dp),
            )
            val shown = cats.filter { it.kind == kind }
            if (shown.isEmpty()) {
                EmptyState(Icons.Default.Category, R.string.empty_categories_title, R.string.empty_categories_msg)
                return@Column
            }
            LazyColumn(contentPadding = PaddingValues(start = PmDimens.cardInset, end = PmDimens.cardInset, top = 4.dp, bottom = 96.dp)) {
                shown.forEachIndexed { i, c ->
                    val mySubs = subs.filter { it.categoryId == c.id }
                    item(key = "c${c.id}") {
                        Column(
                            Modifier.clip(segmentShape(i == 0, i == shown.lastIndex && mySubs.isEmpty())).background(pm.card)
                                .clickable { nav.navigate(Routes.category(c.id)) }.testTag("category_${c.id}"),
                        ) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                PmIconBadge(colorOr(c.color, pm.accent), letter = c.name, size = 34, iconKey = c.icon)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    c.name, color = if (c.archived) pm.textMuted else pm.text, fontSize = 17.sp, modifier = Modifier.weight(1f),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                if (c.archived) Text(stringResource(R.string.archived), color = pm.textMuted, fontSize = 12.sp)
                                IconButton(onClick = { editing = Editing.Sub(SubcategoryEntity(categoryId = c.id, name = "")) }) {
                                    Icon(PmGlyph.Add, stringResource(R.string.add_subcategory), tint = pm.accent)
                                }
                            }
                            PmDivider()
                        }
                    }
                    mySubs.forEachIndexed { j, s ->
                        item(key = "s${s.id}") {
                            Column(
                                Modifier.clip(segmentShape(false, i == shown.lastIndex && j == mySubs.lastIndex)).background(pm.card)
                                    .clickable { editing = Editing.Sub(s) },
                            ) {
                                Row(Modifier.fillMaxWidth().height(PmDimens.row).padding(start = 56.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(6.dp).clip(CircleShape).background(colorOr(c.color, pm.accent)))
                                    Spacer(Modifier.width(10.dp))
                                    Text(s.name, color = if (s.archived) pm.textMuted else pm.textSecondary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                PmDivider()
                            }
                        }
                    }
                }
            }
        }
    }
    CategoryEditors(vm, editing, onClose = { editing = null }, onDeleted = {})
}

/** Edit dialogs for a category or subcategory, plus delete confirmation. */
@Composable
internal fun CategoryEditors(vm: CategoriesViewModel, editing: Editing?, onClose: () -> Unit, onDeleted: (Editing) -> Unit) {
    var deleting by remember { mutableStateOf<Editing?>(null) }
    val pm = LocalPm.current
    editing?.let { e ->
        var name by remember(e) { mutableStateOf(if (e is Editing.Cat) e.c.name else (e as Editing.Sub).s.name) }
        var color by remember(e) { mutableIntStateOf((e as? Editing.Cat)?.c?.color?.takeIf { it != 0 } ?: PaletteColors[0]) }
        var icon by remember(e) { mutableStateOf((e as? Editing.Cat)?.c?.icon) }
        var pickIcon by remember(e) { mutableStateOf(false) }
        var archived by remember(e) { mutableStateOf(if (e is Editing.Cat) e.c.archived else (e as Editing.Sub).s.archived) }
        val isNew = if (e is Editing.Cat) e.c.id == 0L else (e as Editing.Sub).s.id == 0L
        AlertDialog(
            onDismissRequest = { onClose(); vm.error = null },
            shape = RoundedCornerShape(PmDimens.cardRadius),
            containerColor = pm.card,
            title = { Text(stringResource(if (e is Editing.Cat) R.string.category else R.string.subcategory), color = pm.text) },
            text = {
                Column(Modifier.clip(RoundedCornerShape(4.dp)).background(pm.card)) {
                    PmTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.testTag("category_name"))
                    if (e is Editing.Cat) {
                        PmRow(stringResource(R.string.icon), Modifier.testTag("category_icon"), onClick = { pickIcon = true }) {
                            PmIconBadge(Color(color), letter = name.ifBlank { "?" }, size = 30, iconKey = icon)
                        }
                        ColorPicker(color) { color = it }
                    }
                    if (!isNew) PmSwitchRow(stringResource(R.string.archived), null, archived) { archived = it }
                    if (!isNew) TextButton(onClick = { deleting = e; onClose() }) { Text(stringResource(R.string.delete).uppercase(), color = pm.delete) }
                    vm.error?.let { Text(stringResource(it.messageRes()), color = pm.delete, modifier = Modifier.padding(8.dp)) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when (e) {
                        is Editing.Cat -> vm.saveCategory(e.c.copy(name = name, color = color, archived = archived, icon = icon)) { onClose() }
                        is Editing.Sub -> vm.saveSub(e.s.copy(name = name, archived = archived)) { onClose() }
                    }
                }, modifier = Modifier.testTag("save_category")) { Text(stringResource(R.string.save).uppercase(), color = pm.accent) }
            },
            dismissButton = { TextButton(onClick = { onClose(); vm.error = null }) { Text(stringResource(R.string.cancel).uppercase(), color = pm.accent) } },
        )
        if (pickIcon && e is Editing.Cat) {
            PmIconPickerSheet(
                stringResource(R.string.choose_icon), PmIconCatalog.categoryPages, icon, Color(color),
                onPick = { icon = it; pickIcon = false }, onDismiss = { pickIcon = false },
            )
        }
    }
    deleting?.let { d ->
        ConfirmDialog(
            stringResource(R.string.delete_category_title), stringResource(R.string.delete_category_msg),
            onConfirm = { if (d is Editing.Cat) vm.deleteCategory(d.c.id) else vm.deleteSub((d as Editing.Sub).s.id); onDeleted(d) },
            onDismiss = { deleting = null },
        )
    }
}

@HiltViewModel
class CategoryDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    repo: CategoryRepository,
    transactions: TransactionRepository,
    clock: Clock,
) : ViewModel() {
    val id: Long = handle["id"] ?: 0L
    private val today = clock.today()
    val monthStart: LocalDate = today.withDayOfMonth(1)

    val category = repo.observeCategories().map { l -> l.firstOrNull { it.id == id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val subcategories = repo.observeSubcategories().map { l -> l.filter { it.categoryId == id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val monthTotals = transactions.observeTotals(monthStart, today.withDayOfMonth(today.lengthOfMonth()), categoryId = id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val rows = transactions.observeFiltered(TransactionFilter(categoryId = id))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

@Composable
fun CategoryDetailScreen(nav: NavController, vm: CategoryDetailViewModel = hiltViewModel(), edit: CategoriesViewModel = hiltViewModel()) {
    val cat by vm.category.collectAsStateWithLifecycle()
    val subs by vm.subcategories.collectAsStateWithLifecycle()
    val totals by vm.monthTotals.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Editing?>(null) }
    val fmt = rememberDateFormatter()
    val pm = LocalPm.current
    AppScaffold(
        title = cat?.name ?: stringResource(R.string.category_details),
        onBack = { nav.popBackStack() },
        actions = { cat?.let { c -> IconButton(onClick = { editing = Editing.Cat(c) }, modifier = Modifier.testTag("edit_category")) { Icon(PmGlyph.Edit, stringResource(R.string.edit)) } } },
        floatingActionButton = {
            cat?.let { c ->
                PmFab(onClick = { nav.navigate(Routes.txEdit(type = if (c.kind == CategoryKind.INCOME) "INCOME" else "EXPENSE")) }) { Icon(PmGlyph.Add, stringResource(R.string.add_transaction)) }
            }
        },
    ) { padding ->
        val c = cat ?: run { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                PmCard(Modifier.padding(horizontal = PmDimens.cardInset, vertical = 8.dp)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        PmIconBadge(colorOr(c.color, pm.accent), letter = c.name, size = 52, iconKey = c.icon)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, color = pm.text, fontSize = 19.sp)
                            Text(stringResource(if (c.kind == CategoryKind.EXPENSE) R.string.expense else R.string.income), color = pm.textSecondary, fontSize = 13.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(stringResource(R.string.this_category_total), color = pm.textMuted, fontSize = 12.sp)
                            if (totals.isEmpty()) Text("—", color = pm.textMuted)
                            totals.forEach { t ->
                                AmountText(t.totalMinor, t.currencyCode, color = if (c.kind == CategoryKind.EXPENSE) pm.expense else pm.income)
                            }
                        }
                    }
                }
            }
            item {
                PmSectionHeader(stringResource(R.string.subcategories), modifier = Modifier.padding(horizontal = PmDimens.cardInset)) {
                    IconButton(onClick = { editing = Editing.Sub(SubcategoryEntity(categoryId = c.id, name = "")) }) { Icon(PmGlyph.Add, stringResource(R.string.add_subcategory)) }
                }
            }
            if (subs.isNotEmpty()) item {
                PmCard(Modifier.padding(horizontal = PmDimens.cardInset)) {
                    subs.forEach { s -> PmRow(s.name, onClick = { editing = Editing.Sub(s) }, chevron = false) { if (s.archived) Text(stringResource(R.string.archived), color = pm.textMuted, fontSize = 12.sp) } }
                }
            }
            item { PmSectionHeader(stringResource(R.string.nav_transactions), Icons.AutoMirrored.Filled.ReceiptLong, Modifier.padding(horizontal = PmDimens.cardInset)) }
            val list = rows
            when {
                list == null -> item { LoadingState() }
                list.isEmpty() -> item { EmptyState(Icons.AutoMirrored.Filled.ReceiptLong, R.string.empty_tx_title, R.string.empty_tx_msg) }
                else -> transactionList(list, fmt) { nav.navigate(Routes.transaction(it.id)) }
            }
        }
    }
    CategoryEditors(edit, editing, onClose = { editing = null }, onDeleted = { d -> if (d is Editing.Cat) nav.popBackStack() })
}
