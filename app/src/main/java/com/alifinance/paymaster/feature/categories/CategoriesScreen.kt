package com.alifinance.paymaster.feature.categories

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.alifinance.paymaster.core.database.entity.CategoryEntity
import com.alifinance.paymaster.core.database.entity.CategoryKind
import com.alifinance.paymaster.core.database.entity.SubcategoryEntity
import com.alifinance.paymaster.core.ui.AppScaffold
import com.alifinance.paymaster.core.ui.ColorDot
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

private sealed interface Editing {
    data class Cat(val c: CategoryEntity) : Editing
    data class Sub(val s: SubcategoryEntity) : Editing
}

@Composable
fun CategoriesScreen(nav: NavController, vm: CategoriesViewModel = hiltViewModel()) {
    val data by vm.data.collectAsStateWithLifecycle()
    var kind by rememberSaveable { mutableStateOf(CategoryKind.EXPENSE) }
    var editing by remember { mutableStateOf<Editing?>(null) }
    var deleting by remember { mutableStateOf<Editing?>(null) }
    AppScaffold(
        title = stringResource(R.string.categories),
        onBack = { nav.popBackStack() },
        floatingActionButton = {
            FloatingActionButton(onClick = { editing = Editing.Cat(CategoryEntity(name = "", kind = kind, color = PaletteColors[0])) }) {
                Icon(Icons.Default.Add, stringResource(R.string.add))
            }
        },
    ) { padding ->
        val (cats, subs) = data ?: run { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        Column(Modifier.padding(padding).fillMaxSize()) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(16.dp)) {
                CategoryKind.entries.forEachIndexed { i, k ->
                    SegmentedButton(kind == k, { kind = k }, SegmentedButtonDefaults.itemShape(i, 2)) {
                        Text(stringResource(if (k == CategoryKind.EXPENSE) R.string.expenses else R.string.income))
                    }
                }
            }
            val shown = cats.filter { it.kind == kind }
            if (shown.isEmpty()) {
                EmptyState(Icons.Default.Category, R.string.empty_categories_title, R.string.empty_categories_msg)
                return@Column
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                shown.forEach { c ->
                    item(key = "c${c.id}") {
                        ListItem(
                            modifier = Modifier.clickable { editing = Editing.Cat(c) },
                            leadingContent = { ColorDot(colorOr(c.color, MaterialTheme.colorScheme.outline), size = 16) },
                            headlineContent = { Text(c.name + if (c.archived) " (" + stringResource(R.string.archived) + ")" else "") },
                            trailingContent = {
                                TextButton(onClick = { editing = Editing.Sub(SubcategoryEntity(categoryId = c.id, name = "")) }) { Text(stringResource(R.string.add_subcategory)) }
                            },
                        )
                    }
                    items(subs.filter { it.categoryId == c.id }, key = { "s${it.id}" }) { s ->
                        ListItem(
                            modifier = Modifier.clickable { editing = Editing.Sub(s) }.padding(start = 24.dp),
                            leadingContent = { Icon(Icons.Default.SubdirectoryArrowRight, null) },
                            headlineContent = { Text(s.name + if (s.archived) " (" + stringResource(R.string.archived) + ")" else "") },
                        )
                    }
                }
            }
        }
    }

    editing?.let { e ->
        var name by remember(e) { mutableStateOf(if (e is Editing.Cat) e.c.name else (e as Editing.Sub).s.name) }
        var color by remember(e) { mutableStateOf((e as? Editing.Cat)?.c?.color?.takeIf { it != 0 } ?: PaletteColors[0]) }
        var archived by remember(e) { mutableStateOf(if (e is Editing.Cat) e.c.archived else (e as Editing.Sub).s.archived) }
        val isNew = if (e is Editing.Cat) e.c.id == 0L else (e as Editing.Sub).s.id == 0L
        AlertDialog(
            onDismissRequest = { editing = null; vm.error = null },
            title = { Text(stringResource(if (e is Editing.Cat) R.string.category else R.string.subcategory)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true)
                    if (e is Editing.Cat) ColorPicker(color) { color = it }
                    if (!isNew) androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.archived), Modifier.weight(1f)); Switch(archived, { archived = it })
                    }
                    if (!isNew) TextButton(onClick = { deleting = e; editing = null }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                    vm.error?.let { Text(stringResource(it.messageRes()), color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when (e) {
                        is Editing.Cat -> vm.saveCategory(e.c.copy(name = name, color = color, archived = archived)) { editing = null }
                        is Editing.Sub -> vm.saveSub(e.s.copy(name = name, archived = archived)) { editing = null }
                    }
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { editing = null; vm.error = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    deleting?.let { d ->
        ConfirmDialog(
            stringResource(R.string.delete_category_title), stringResource(R.string.delete_category_msg),
            onConfirm = { if (d is Editing.Cat) vm.deleteCategory(d.c.id) else vm.deleteSub((d as Editing.Sub).s.id) },
            onDismiss = { deleting = null },
        )
    }
}
