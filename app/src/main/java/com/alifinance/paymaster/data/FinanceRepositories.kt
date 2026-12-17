package com.alifinance.paymaster.data

import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import com.alifinance.paymaster.core.database.AppDatabase
import com.alifinance.paymaster.core.database.dao.TX_ORDER
import com.alifinance.paymaster.core.database.dao.TX_ROW_SELECT
import com.alifinance.paymaster.core.database.entity.AccountEntity
import com.alifinance.paymaster.core.database.entity.AccountGroupEntity
import com.alifinance.paymaster.core.database.entity.CategoryEntity
import com.alifinance.paymaster.core.database.entity.CategoryKind
import com.alifinance.paymaster.core.database.entity.ProjectTransactionEntity
import com.alifinance.paymaster.core.database.entity.SubcategoryEntity
import com.alifinance.paymaster.core.database.entity.TransactionEntity
import com.alifinance.paymaster.core.database.entity.TransactionType
import com.alifinance.paymaster.core.database.entity.TransferEntity
import com.alifinance.paymaster.core.database.model.AccountWithBalance
import com.alifinance.paymaster.core.database.model.TransactionRow
import com.alifinance.paymaster.domain.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ValidationException(val reason: Reason) : IllegalArgumentException(reason.name) {
    enum class Reason {
        NAME_REQUIRED, AMOUNT_REQUIRED, AMOUNT_NOT_POSITIVE, ACCOUNT_REQUIRED, SAME_ACCOUNT,
        INVALID_CURRENCY, END_BEFORE_START, CATEGORY_KIND_MISMATCH, INTERVAL_INVALID, DUPLICATE_NAME,
    }
}

internal fun require(condition: Boolean, reason: ValidationException.Reason) {
    if (!condition) throw ValidationException(reason)
}

internal fun isValidCurrency(code: String) = runCatching { java.util.Currency.getInstance(code) }.isSuccess

@Singleton
class AccountRepository @Inject constructor(private val db: AppDatabase) {
    private val dao = db.accountDao()

    fun observeAccounts(includeArchived: Boolean = true): Flow<List<AccountWithBalance>> = dao.observeWithBalances(includeArchived)
    fun observeAccount(id: Long): Flow<AccountWithBalance?> = dao.observeWithBalance(id)
    suspend fun get(id: Long) = dao.get(id)
    suspend fun all() = dao.all()
    suspend fun balanceAt(id: Long, date: LocalDate) = dao.balanceAt(id, date)
    suspend fun dailyNet(id: Long, from: LocalDate, to: LocalDate) = dao.dailyNet(id, from, to)

    suspend fun save(account: AccountEntity): Long {
        val name = account.name.trim()
        require(name.isNotEmpty(), ValidationException.Reason.NAME_REQUIRED)
        require(isValidCurrency(account.currencyCode), ValidationException.Reason.INVALID_CURRENCY)
        var clean = account.copy(name = name, customType = account.customType?.trim()?.ifEmpty { null })
        // New accounts always get the next free position, so they interleave predictably with account
        // groups instead of all starting at the same default sort_order.
        if (clean.id == 0L) clean = clean.copy(sortOrder = nextSortOrder())
        return if (clean.id == 0L) dao.insert(clean) else { dao.update(clean); clean.id }
    }

    private suspend fun nextSortOrder(): Int = maxOf(
        dao.all().maxOfOrNull { it.sortOrder } ?: -1,
        groupDao.all().maxOfOrNull { it.sortOrder } ?: -1,
    ) + 1

    /** Deletes an account together with its transactions and any transfer that touches it. */
    suspend fun delete(id: Long) = dao.delete(id)

    // ------------------------------------------------------------------ account groups (dividers)

    private val groupDao = db.accountGroupDao()

    fun observeGroups(): Flow<List<AccountGroupEntity>> = groupDao.observeAll()

    /** Appends a new, open group at the end of the combined accounts+groups order. */
    suspend fun addGroup(name: String = ""): Long = groupDao.insert(AccountGroupEntity(name = name, sortOrder = nextSortOrder()))

    suspend fun saveGroup(group: AccountGroupEntity) = groupDao.update(group.copy(name = group.name.trim()))

    /** Deletes the group header only; its member accounts are untouched and simply become ungrouped. */
    suspend fun deleteGroup(id: Long) = groupDao.delete(id)

    /** Re-creates a previously deleted group, e.g. for an Undo snackbar action. Gets a new id. */
    suspend fun restoreGroup(group: AccountGroupEntity): Long = groupDao.insert(group.copy(id = 0))

    suspend fun setGroupClosed(id: Long, closed: Boolean) = groupDao.setClosed(id, closed)

    /**
     * Moves a group by [delta] positions in the combined accounts+groups order, swapping sort_order
     * with whichever item currently sits there. A no-op at either end of the list.
     */
    suspend fun moveGroup(id: Long, delta: Int) = db.withTransaction {
        data class Entry(val isGroup: Boolean, val id: Long, val order: Int)
        val accounts = dao.all().map { Entry(false, it.id, it.sortOrder) }
        val groups = groupDao.all().map { Entry(true, it.id, it.sortOrder) }
        val combined = (groups + accounts).sortedWith(compareBy({ it.order }, { !it.isGroup }))
        val from = combined.indexOfFirst { it.isGroup && it.id == id }
        if (from == -1) return@withTransaction
        val to = (from + delta).coerceIn(0, combined.lastIndex)
        if (from == to) return@withTransaction
        val a = combined[from]
        val b = combined[to]
        if (a.isGroup) groupDao.setSortOrder(a.id, b.order) else dao.setSortOrder(a.id, b.order)
        if (b.isGroup) groupDao.setSortOrder(b.id, a.order) else dao.setSortOrder(b.id, a.order)
    }
}

@Singleton
class CategoryRepository @Inject constructor(private val db: AppDatabase) {
    private val dao = db.categoryDao()

    fun observeCategories(): Flow<List<CategoryEntity>> = dao.observeAll()
    fun observeSubcategories(): Flow<List<SubcategoryEntity>> = dao.observeAllSubcategories()
    suspend fun byKind(kind: CategoryKind) = dao.byKind(kind)
    suspend fun get(id: Long) = dao.get(id)
    suspend fun usageCount(id: Long) = dao.usageCount(id)

    suspend fun save(category: CategoryEntity): Long {
        val name = category.name.trim()
        require(name.isNotEmpty(), ValidationException.Reason.NAME_REQUIRED)
        val existing = dao.findByName(category.kind, name)
        require(existing == null || existing.id == category.id, ValidationException.Reason.DUPLICATE_NAME)
        val clean = category.copy(name = name)
        return if (clean.id == 0L) dao.insert(clean) else { dao.update(clean); clean.id }
    }

    suspend fun saveSubcategory(sub: SubcategoryEntity): Long {
        val name = sub.name.trim()
        require(name.isNotEmpty(), ValidationException.Reason.NAME_REQUIRED)
        val existing = dao.findSubcategory(sub.categoryId, name)
        require(existing == null || existing.id == sub.id, ValidationException.Reason.DUPLICATE_NAME)
        val clean = sub.copy(name = name)
        return if (clean.id == 0L) dao.insertSubcategory(clean) else { dao.updateSubcategory(clean); clean.id }
    }

    /** Transactions that used the category keep existing, uncategorized (FK SET NULL). */
    suspend fun delete(id: Long) = dao.delete(id)
    suspend fun deleteSubcategory(id: Long) = dao.deleteSubcategory(id)

    /** Inserts the default category set once, on an empty database. */
    suspend fun seedIfEmpty(defaults: List<Pair<CategoryEntity, List<String>>>) = db.withTransaction {
        if (dao.count() > 0) return@withTransaction
        for ((cat, subs) in defaults) {
            val id = dao.insert(cat)
            subs.forEach { dao.insertSubcategory(SubcategoryEntity(categoryId = id, name = it)) }
        }
    }
}

/** Search/filter criteria for transaction lists. Every field is optional. */
data class TransactionFilter(
    val query: String = "",
    val types: Set<TransactionType> = emptySet(),
    val accountId: Long? = null,
    val categoryId: Long? = null,
    val projectId: Long? = null,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val minAmountMinor: Long? = null,
    val maxAmountMinor: Long? = null,
    val sort: TransactionSort = TransactionSort.DATE_DESC,
) {
    val isActive: Boolean
        get() = query.isNotBlank() || types.isNotEmpty() || accountId != null || categoryId != null ||
            projectId != null || from != null || to != null || minAmountMinor != null || maxAmountMinor != null

    fun toQuery(limit: Int? = null): SimpleSQLiteQuery {
        val where = mutableListOf<String>()
        val args = mutableListOf<Any>()
        if (query.isNotBlank()) {
            val like = "%" + query.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
            where += "(t.note LIKE ? ESCAPE '\\' OR t.description LIKE ? ESCAPE '\\' OR c.name LIKE ? ESCAPE '\\' OR s.name LIKE ? ESCAPE '\\' OR a.name LIKE ? ESCAPE '\\')"
            repeat(5) { args += like }
        }
        if (types.isNotEmpty()) {
            where += "t.type IN (" + types.joinToString(",") { "?" } + ")"
            args.addAll(types.map { it.name })
        }
        accountId?.let { where += "t.account_id = ?"; args += it }
        categoryId?.let { where += "t.category_id = ?"; args += it }
        projectId?.let { where += "COALESCE(pt.project_id, a.project_id) = ?"; args += it }
        from?.let { where += "t.date >= ?"; args += it.toEpochDay() }
        to?.let { where += "t.date <= ?"; args += it.toEpochDay() }
        minAmountMinor?.let { where += "t.amount_minor >= ?"; args += it }
        maxAmountMinor?.let { where += "t.amount_minor <= ?"; args += it }
        val sql = buildString {
            append(TX_ROW_SELECT)
            if (where.isNotEmpty()) append(" WHERE ").append(where.joinToString(" AND "))
            append(sort.orderBy)
            if (limit != null) append(" LIMIT ").append(limit)
        }
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }
}

/** Sort orders offered on the transactions list; the default matches [TX_ORDER]. */
enum class TransactionSort(val orderBy: String) {
    DATE_DESC(TX_ORDER),
    DATE_ASC(" ORDER BY t.date ASC, t.created_at ASC, t.id ASC"),
    AMOUNT_DESC(" ORDER BY t.amount_minor DESC, t.date DESC, t.id DESC"),
    AMOUNT_ASC(" ORDER BY t.amount_minor ASC, t.date DESC, t.id DESC"),
}

/** Input for creating or editing an income/expense entry. */
data class TransactionDraft(
    val id: Long = 0,
    val type: TransactionType,
    val accountId: Long,
    val amountMinor: Long,
    val categoryId: Long? = null,
    val subcategoryId: Long? = null,
    val date: LocalDate,
    val note: String = "",
    val description: String = "",
    val projectId: Long? = null,
    val scheduleId: Long? = null,
)

data class TransferDraft(
    val transferId: Long = 0,
    val fromAccountId: Long,
    val toAccountId: Long,
    val fromAmountMinor: Long,
    /** For same-currency transfers this equals [fromAmountMinor]. */
    val toAmountMinor: Long,
    val date: LocalDate,
    val note: String = "",
    val scheduleId: Long? = null,
)

@Singleton
class TransactionRepository @Inject constructor(
    private val db: AppDatabase,
    private val clock: Clock,
) {
    private val dao = db.transactionDao()

    fun observeRecent(limit: Int = 10) = dao.observeRecent(limit)
    fun observeFiltered(filter: TransactionFilter): Flow<List<TransactionRow>> = dao.observeRows(filter.toQuery())
    /** One list row by transaction id; emits null once it is deleted. */
    fun observeRow(id: Long): Flow<TransactionRow?> =
        dao.observeRows(androidx.sqlite.db.SimpleSQLiteQuery("$TX_ROW_SELECT WHERE t.id = ?", arrayOf<Any>(id))).map { it.firstOrNull() }
    suspend fun rows(filter: TransactionFilter): List<TransactionRow> = dao.rows(filter.toQuery())
    fun observeForAccount(accountId: Long) = dao.observeForAccount(accountId)
    fun observeForProject(projectId: Long) = dao.observeForProject(projectId)
    fun observeTotals(from: LocalDate, to: LocalDate, accountId: Long? = null, categoryId: Long? = null) =
        dao.observeTotals(from, to, accountId, categoryId)
    fun observeCategoryTotals(from: LocalDate, to: LocalDate, type: TransactionType, currency: String, accountId: Long? = null) =
        dao.observeCategoryTotals(from, to, type.name, currency, accountId)
    fun observeMonthTotals(from: LocalDate, to: LocalDate, currency: String, categoryId: Long? = null, accountId: Long? = null) =
        dao.observeMonthTotals(from, to, currency, categoryId, accountId)
    fun observeAttachments(txId: Long) = dao.observeAttachments(txId)

    suspend fun get(id: Long) = dao.get(id)
    suspend fun getTransfer(id: Long) = dao.getTransfer(id)
    suspend fun projectOf(txId: Long) = dao.projectOf(txId)

    suspend fun save(d: TransactionDraft): Long {
        require(d.type == TransactionType.INCOME || d.type == TransactionType.EXPENSE, ValidationException.Reason.CATEGORY_KIND_MISMATCH)
        require(d.amountMinor > 0, ValidationException.Reason.AMOUNT_NOT_POSITIVE)
        return db.withTransaction {
            require(db.accountDao().get(d.accountId) != null, ValidationException.Reason.ACCOUNT_REQUIRED)
            d.categoryId?.let { cid ->
                val cat = db.categoryDao().get(cid)
                val expected = if (d.type == TransactionType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
                require(cat != null && cat.kind == expected, ValidationException.Reason.CATEGORY_KIND_MISMATCH)
            }
            val now = clock.nowMillis()
            val id = if (d.id == 0L) {
                dao.insert(
                    TransactionEntity(
                        type = d.type, accountId = d.accountId, amountMinor = d.amountMinor,
                        categoryId = d.categoryId, subcategoryId = d.subcategoryId?.takeIf { d.categoryId != null },
                        date = d.date, note = d.note.trim(), description = d.description.trim(),
                        scheduleId = d.scheduleId, createdAt = now, updatedAt = now,
                    ),
                )
            } else {
                val old = dao.get(d.id) ?: throw IllegalStateException("Transaction ${d.id} not found")
                check(old.transferId == null) { "Use saveTransfer for transfers" }
                dao.update(
                    old.copy(
                        type = d.type, accountId = d.accountId, amountMinor = d.amountMinor,
                        categoryId = d.categoryId, subcategoryId = d.subcategoryId?.takeIf { d.categoryId != null },
                        date = d.date, note = d.note.trim(), description = d.description.trim(), updatedAt = now,
                    ),
                )
                d.id
            }
            dao.clearProject(id)
            d.projectId?.let { dao.setProject(ProjectTransactionEntity(it, id)) }
            id
        }
    }

    /** Creates or updates a transfer and both ledger legs atomically. Returns the transfer id. */
    suspend fun saveTransfer(d: TransferDraft): Long {
        require(d.fromAccountId != d.toAccountId, ValidationException.Reason.SAME_ACCOUNT)
        require(d.fromAmountMinor > 0 && d.toAmountMinor > 0, ValidationException.Reason.AMOUNT_NOT_POSITIVE)
        return db.withTransaction {
            val accounts = db.accountDao()
            require(accounts.get(d.fromAccountId) != null && accounts.get(d.toAccountId) != null, ValidationException.Reason.ACCOUNT_REQUIRED)
            val now = clock.nowMillis()
            val transfer = TransferEntity(
                id = d.transferId, fromAccountId = d.fromAccountId, toAccountId = d.toAccountId,
                fromAmountMinor = d.fromAmountMinor, toAmountMinor = d.toAmountMinor, date = d.date, note = d.note.trim(),
                createdAt = now,
            )
            if (d.transferId != 0L) {
                // Update both legs in place so their ids and attachments survive the edit.
                val old = dao.getTransfer(d.transferId) ?: throw IllegalStateException("Transfer not found")
                dao.updateTransfer(transfer.copy(createdAt = old.createdAt))
                for (leg in dao.legsOfTransfer(d.transferId)) {
                    val out = leg.type == TransactionType.TRANSFER_OUT
                    dao.update(
                        leg.copy(
                            accountId = if (out) d.fromAccountId else d.toAccountId,
                            amountMinor = if (out) d.fromAmountMinor else d.toAmountMinor,
                            date = d.date, note = d.note.trim(), updatedAt = now,
                        ),
                    )
                }
                return@withTransaction d.transferId
            }
            val transferId = dao.insertTransfer(transfer)
            dao.insert(
                TransactionEntity(
                    type = TransactionType.TRANSFER_OUT, accountId = d.fromAccountId, amountMinor = d.fromAmountMinor,
                    date = d.date, note = d.note.trim(), transferId = transferId, scheduleId = d.scheduleId, createdAt = now, updatedAt = now,
                ),
            )
            dao.insert(
                TransactionEntity(
                    type = TransactionType.TRANSFER_IN, accountId = d.toAccountId, amountMinor = d.toAmountMinor,
                    date = d.date, note = d.note.trim(), transferId = transferId, scheduleId = d.scheduleId, createdAt = now, updatedAt = now,
                ),
            )
            transferId
        }
    }

    /** Deleting either leg of a transfer removes the whole transfer. Attachments cascade. */
    suspend fun delete(txId: Long): List<String> = db.withTransaction {
        val tx = dao.get(txId) ?: return@withTransaction emptyList()
        val files = if (tx.transferId != null) {
            dao.legsOfTransfer(tx.transferId).flatMap { dao.attachments(it.id) }
        } else dao.attachments(txId)
        if (tx.transferId != null) dao.deleteTransfer(tx.transferId) else dao.delete(txId)
        files.map { it.storedName }
    }

    suspend fun count() = dao.count()
    fun observeChanges() = dao.observeChanges()

    /** Id of the outgoing ledger row of a transfer (attachments for new transfers go there). */
    suspend fun outLegId(transferId: Long): Long =
        dao.legsOfTransfer(transferId).first { it.type == TransactionType.TRANSFER_OUT }.id
}
