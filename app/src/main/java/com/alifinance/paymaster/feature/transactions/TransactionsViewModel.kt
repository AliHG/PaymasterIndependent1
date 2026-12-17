package com.alifinance.paymaster.feature.transactions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.alifinance.paymaster.core.common.Money
import com.alifinance.paymaster.core.database.entity.AccountEntity
import com.alifinance.paymaster.core.database.entity.AttachmentEntity
import com.alifinance.paymaster.core.database.entity.CategoryEntity
import com.alifinance.paymaster.core.database.entity.CategoryKind
import com.alifinance.paymaster.core.database.entity.Frequency
import com.alifinance.paymaster.core.database.entity.ProjectEntity
import com.alifinance.paymaster.core.database.entity.ScheduleKind
import com.alifinance.paymaster.core.database.entity.ScheduledTransactionEntity
import com.alifinance.paymaster.core.database.entity.SubcategoryEntity
import com.alifinance.paymaster.core.database.entity.TransactionType
import com.alifinance.paymaster.core.database.model.TransactionRow
import com.alifinance.paymaster.data.AccountRepository
import com.alifinance.paymaster.data.AttachmentStore
import com.alifinance.paymaster.data.CategoryRepository
import com.alifinance.paymaster.data.ProjectRepository
import com.alifinance.paymaster.data.ScheduleRepository
import com.alifinance.paymaster.data.SettingsRepository
import com.alifinance.paymaster.data.TransactionDraft
import com.alifinance.paymaster.data.TransactionFilter
import com.alifinance.paymaster.data.TransactionRepository
import com.alifinance.paymaster.data.TransferDraft
import com.alifinance.paymaster.data.ValidationException
import com.alifinance.paymaster.domain.AmountCalculator
import com.alifinance.paymaster.domain.Clock
import com.alifinance.paymaster.domain.Recurrence
import com.alifinance.paymaster.work.BudgetAlertChecker
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class Lookups(
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val subcategories: List<SubcategoryEntity> = emptyList(),
    val projects: List<ProjectEntity> = emptyList(),
)

@HiltViewModel
class TransactionsViewModel @Inject constructor(
    private val transactions: TransactionRepository,
    private val attachments: AttachmentStore,
    accounts: AccountRepository,
    categories: CategoryRepository,
    projects: ProjectRepository,
) : ViewModel() {
    val filter = MutableStateFlow(TransactionFilter())

    @OptIn(ExperimentalCoroutinesApi::class)
    val rows: StateFlow<List<TransactionRow>?> = filter
        .flatMapLatest { transactions.observeFiltered(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val lookups: StateFlow<Lookups> = combine(
        accounts.observeAccounts().map { l -> l.map { it.account } },
        categories.observeCategories(),
        categories.observeSubcategories(),
        projects.observeActive(),
    ) { a, c, s, p -> Lookups(a, c, s, p) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Lookups())

    fun update(block: (TransactionFilter) -> TransactionFilter) = filter.update(block)

    fun delete(id: Long) = viewModelScope.launch {
        transactions.delete(id)
        attachments.cleanupOrphans()
    }
}

enum class EntryMode { EXPENSE, INCOME, TRANSFER }

enum class RepeatOption { NONE, DAILY, WEEKLY, MONTHLY, YEARLY }

@HiltViewModel
class TransactionEditViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val transactions: TransactionRepository,
    private val schedules: ScheduleRepository,
    private val attachmentStore: AttachmentStore,
    private val budgetAlerts: BudgetAlertChecker,
    private val settings: SettingsRepository,
    accounts: AccountRepository,
    categories: CategoryRepository,
    projects: ProjectRepository,
    private val clock: Clock,
) : ViewModel() {
    private val editId: Long = handle["id"] ?: 0L
    val isNew get() = editId == 0L

    var loaded by mutableStateOf(false); private set
    var mode by mutableStateOf(EntryMode.EXPENSE)
    var amount by mutableStateOf("")
    var toAmount by mutableStateOf("")
    var accountId by mutableStateOf<Long?>(null)
    var toAccountId by mutableStateOf<Long?>(null)
    var categoryId by mutableStateOf<Long?>(null)
    var subcategoryId by mutableStateOf<Long?>(null)
    var projectId by mutableStateOf<Long?>(null)
    var date by mutableStateOf(clock.today())
    var note by mutableStateOf("")
    var description by mutableStateOf("")
    var repeat by mutableStateOf(RepeatOption.NONE)
    var repeatInterval by mutableStateOf("1")
    var error by mutableStateOf<Throwable?>(null)
    var saving by mutableStateOf(false); private set
    val pendingAttachments = mutableStateListOf<Uri>()

    private var transferId: Long = 0
    private var linkedTxId: Long = editId

    private val _done = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val done = _done.asSharedFlow()

    val lookups: StateFlow<Lookups> = combine(
        accounts.observeAccounts(includeArchived = false).map { l -> l.map { it.account } },
        categories.observeCategories(),
        categories.observeSubcategories(),
        projects.observeActive(),
    ) { a, c, s, p -> Lookups(a, c, s, p) }.stateIn(viewModelScope, SharingStarted.Eagerly, Lookups())

    @OptIn(ExperimentalCoroutinesApi::class)
    val attachments: StateFlow<List<AttachmentEntity>> = MutableStateFlow(editId)
        .flatMapLatest { transactions.observeAttachments(linkedTxId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            if (editId != 0L) {
                val tx = transactions.get(editId)
                if (tx != null) {
                    if (tx.transferId != null) {
                        val t = transactions.getTransfer(tx.transferId)!!
                        transferId = t.id
                        mode = EntryMode.TRANSFER
                        accountId = t.fromAccountId
                        toAccountId = t.toAccountId
                        val fromCur = accounts.get(t.fromAccountId)?.currencyCode ?: "USD"
                        val toCur = accounts.get(t.toAccountId)?.currencyCode ?: fromCur
                        amount = Money.toInput(t.fromAmountMinor, fromCur)
                        toAmount = Money.toInput(t.toAmountMinor, toCur)
                        date = t.date
                        note = t.note
                    } else {
                        mode = if (tx.type == TransactionType.INCOME) EntryMode.INCOME else EntryMode.EXPENSE
                        accountId = tx.accountId
                        amount = Money.toInput(tx.amountMinor, accounts.get(tx.accountId)?.currencyCode ?: "USD")
                        categoryId = tx.categoryId
                        subcategoryId = tx.subcategoryId
                        date = tx.date
                        note = tx.note
                        description = tx.description
                        projectId = transactions.projectOf(tx.id)
                    }
                }
            } else {
                handle.get<String>("type")?.let { t -> EntryMode.entries.firstOrNull { it.name == t }?.let { mode = it } }
                val preAccount = handle.get<Long>("accountId") ?: 0L
                val accs = accounts.all().filterNot { it.archived }
                accountId = accs.firstOrNull { it.id == preAccount }?.id ?: accs.firstOrNull()?.id
                handle.get<Long>("projectId")?.takeIf { it > 0 }?.let { projectId = it }
            }
            loaded = true
        }
    }

    fun currencyOf(id: Long?): String =
        lookups.value.accounts.firstOrNull { it.id == id }?.currencyCode ?: "USD"

    val crossCurrency: Boolean
        get() = mode == EntryMode.TRANSFER && toAccountId != null && currencyOf(accountId) != currencyOf(toAccountId)

    fun categoriesForMode(): List<CategoryEntity> {
        val kind = if (mode == EntryMode.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
        return lookups.value.categories.filter { it.kind == kind && (!it.archived || it.id == categoryId) }
    }

    fun subcategoriesFor(catId: Long?) = lookups.value.subcategories.filter { it.categoryId == catId && (!it.archived || it.id == subcategoryId) }

    /** An existing transfer stays a transfer, and an existing income/expense cannot become one. */
    fun canSwitchTo(m: EntryMode): Boolean =
        isNew || (mode != EntryMode.TRANSFER && m != EntryMode.TRANSFER)

    fun changeMode(m: EntryMode) {
        if (m == mode || !canSwitchTo(m)) return
        mode = m
        categoryId = null; subcategoryId = null
    }

    fun save() {
        if (saving) return
        error = null
        viewModelScope.launch {
            saving = true
            try {
                val acc = accountId ?: throw ValidationException(ValidationException.Reason.ACCOUNT_REQUIRED)
                val cur = currencyOf(acc)
                val minor = resolveAmount(amount, cur) ?: throw ValidationException(ValidationException.Reason.AMOUNT_REQUIRED)
                var savedTxId: Long
                if (mode == EntryMode.TRANSFER) {
                    val to = toAccountId ?: throw ValidationException(ValidationException.Reason.ACCOUNT_REQUIRED)
                    val toMinor = if (crossCurrency) {
                        Money.parse(toAmount, currencyOf(to)) ?: throw ValidationException(ValidationException.Reason.AMOUNT_REQUIRED)
                    } else minor
                    val tid = transactions.saveTransfer(TransferDraft(transferId, acc, to, minor, toMinor, date, note))
                    savedTxId = if (transferId != 0L) editId else transactions.outLegId(tid)
                } else {
                    savedTxId = transactions.save(
                        TransactionDraft(
                            id = if (transferId == 0L) editId else 0, type = if (mode == EntryMode.INCOME) TransactionType.INCOME else TransactionType.EXPENSE,
                            accountId = acc, amountMinor = minor, categoryId = categoryId, subcategoryId = subcategoryId,
                            date = date, note = note, description = description, projectId = projectId,
                        ),
                    )
                }
                for (uri in pendingAttachments) runCatching { attachmentStore.add(savedTxId, uri) }
                pendingAttachments.clear()
                if (isNew && repeat != RepeatOption.NONE) createSchedule(acc, minor)
                launch { runCatching { budgetAlerts.check() } }
                _done.tryEmit(Unit)
            } catch (e: Exception) {
                error = e
            } finally {
                saving = false
            }
        }
    }

    private suspend fun createSchedule(acc: Long, minor: Long) {
        val freq = Frequency.valueOf(repeat.name)
        val interval = repeatInterval.toIntOrNull()?.coerceIn(1, 999) ?: 1
        // This entry is the first occurrence, so the schedule starts at the next one.
        val start = Recurrence.occurrence(date, freq, interval, 1)
        schedules.save(
            ScheduledTransactionEntity(
                kind = when (mode) { EntryMode.INCOME -> ScheduleKind.INCOME; EntryMode.EXPENSE -> ScheduleKind.EXPENSE; EntryMode.TRANSFER -> ScheduleKind.TRANSFER },
                accountId = acc, toAccountId = toAccountId, amountMinor = minor,
                toAmountMinor = if (crossCurrency) Money.parse(toAmount, currencyOf(toAccountId)) else null,
                categoryId = categoryId, subcategoryId = subcategoryId, projectId = projectId,
                note = note, frequency = freq, interval = interval, startDate = start, nextDate = start,
                notify = settings.current().notifyScheduled,
            ),
        )
    }

    fun delete() = viewModelScope.launch {
        if (editId != 0L) {
            transactions.delete(editId)
            attachmentStore.cleanupOrphans()
        }
        _done.tryEmit(Unit)
    }

    /** Replaces a keypad expression such as "12+3×2" with its result, rounded to the currency. */
    fun evaluateAmount() {
        if (!AmountCalculator.isExpression(amount)) return
        val cur = currencyOf(accountId)
        resolveAmount(amount, cur)?.let { amount = Money.toInput(it, cur) }
    }

    private fun resolveAmount(text: String, cur: String): Long? {
        if (!AmountCalculator.isExpression(text)) return Money.parse(text, cur)
        val value = AmountCalculator.evaluate(text) ?: return null
        val rounded = value.setScale(Money.fractionDigits(cur), java.math.RoundingMode.HALF_UP)
        return Money.parse(rounded.toPlainString(), cur)
    }

    fun removeAttachment(id: Long) = viewModelScope.launch { attachmentStore.remove(id) }

    fun today(): LocalDate = clock.today()
}


@HiltViewModel
class TransactionDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val transactions: TransactionRepository,
    private val attachmentStore: AttachmentStore,
    private val clock: Clock,
) : ViewModel() {
    private val id: Long = handle["id"] ?: 0L
    private var seen = false

    /** True once the transaction no longer exists (deleted here or from the editor). */
    var gone by mutableStateOf(false); private set

    val row: StateFlow<TransactionRow?> = transactions.observeRow(id)
        .map { r -> if (r != null) seen = true else if (seen) gone = true; r }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val attachments: StateFlow<List<AttachmentEntity>> = transactions.observeAttachments(id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun delete() = viewModelScope.launch {
        transactions.delete(id)
        attachmentStore.cleanupOrphans()
        gone = true
    }

    /** Copies an income or expense to today. Transfers are not duplicated from here. */
    fun duplicate(onCreated: (Long) -> Unit) = viewModelScope.launch {
        val tx = transactions.get(id) ?: return@launch
        if (tx.transferId != null) return@launch
        val newId = transactions.save(
            TransactionDraft(
                type = tx.type, accountId = tx.accountId, amountMinor = tx.amountMinor, categoryId = tx.categoryId,
                subcategoryId = tx.subcategoryId, date = clock.today(), note = tx.note, description = tx.description,
                projectId = transactions.projectOf(tx.id),
            ),
        )
        onCreated(newId)
    }
}
