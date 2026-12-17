package com.alifinance.paymaster.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import com.alifinance.paymaster.core.database.entity.AccountEntity
import com.alifinance.paymaster.core.database.entity.AppSettingEntity
import com.alifinance.paymaster.core.database.entity.AttachmentEntity
import com.alifinance.paymaster.core.database.entity.BudgetCategoryEntity
import com.alifinance.paymaster.core.database.entity.BudgetEntity
import com.alifinance.paymaster.core.database.entity.CategoryEntity
import com.alifinance.paymaster.core.database.entity.CategoryKind
import com.alifinance.paymaster.core.database.entity.GoalContributionEntity
import com.alifinance.paymaster.core.database.entity.GoalEntity
import com.alifinance.paymaster.core.database.entity.ProjectEntity
import com.alifinance.paymaster.core.database.entity.ProjectTransactionEntity
import com.alifinance.paymaster.core.database.entity.ScheduledTransactionEntity
import com.alifinance.paymaster.core.database.entity.SubcategoryEntity
import com.alifinance.paymaster.core.database.entity.TransactionEntity
import com.alifinance.paymaster.core.database.entity.TransferEntity
import com.alifinance.paymaster.core.database.model.AccountWithBalance
import com.alifinance.paymaster.core.database.model.CategoryTotal
import com.alifinance.paymaster.core.database.model.CurrencyTypeTotal
import com.alifinance.paymaster.core.database.model.DailyNet
import com.alifinance.paymaster.core.database.model.GoalWithProgress
import com.alifinance.paymaster.core.database.model.MonthTypeTotal
import com.alifinance.paymaster.core.database.model.ProjectWithTotals
import com.alifinance.paymaster.core.database.model.TransactionRow
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Signed ledger amount: income and incoming transfers add, everything else subtracts. */
const val SIGNED_AMOUNT =
    "CASE WHEN t.type IN ('INCOME','TRANSFER_IN') THEN t.amount_minor ELSE -t.amount_minor END"

const val ACCOUNT_WITH_BALANCE_SELECT = """
SELECT a.*,
  a.opening_balance_minor + COALESCE((SELECT SUM($SIGNED_AMOUNT) FROM transactions t WHERE t.account_id = a.id), 0) AS balance_minor,
  (SELECT COUNT(*) FROM transactions t WHERE t.account_id = a.id) AS tx_count
FROM accounts a
"""

const val TX_ROW_SELECT = """
SELECT t.id, t.type, t.account_id, a.name AS account_name, a.currency_code, t.amount_minor,
  t.category_id, c.name AS category_name, c.color AS category_color, c.icon AS category_icon, s.name AS subcategory_name,
  t.date, t.note, t.description, t.transfer_id,
  (SELECT a2.name FROM transactions t2 JOIN accounts a2 ON a2.id = t2.account_id
     WHERE t.transfer_id IS NOT NULL AND t2.transfer_id = t.transfer_id AND t2.id != t.id) AS counterpart_account_name,
  COALESCE(pt.project_id, a.project_id) AS project_id, p.name AS project_name,
  t.schedule_id,
  (SELECT COUNT(*) FROM attachments x WHERE x.transaction_id = t.id) AS attachment_count
FROM transactions t
JOIN accounts a ON a.id = t.account_id
LEFT JOIN categories c ON c.id = t.category_id
LEFT JOIN subcategories s ON s.id = t.subcategory_id
LEFT JOIN project_transactions pt ON pt.transaction_id = t.id
LEFT JOIN projects p ON p.id = COALESCE(pt.project_id, a.project_id)
"""

const val TX_ORDER = " ORDER BY t.date DESC, t.created_at DESC, t.id DESC"

@Dao
interface AccountDao {
    @Query("$ACCOUNT_WITH_BALANCE_SELECT WHERE (:includeArchived OR a.archived = 0) ORDER BY a.archived, a.sort_order, a.name COLLATE NOCASE")
    fun observeWithBalances(includeArchived: Boolean = true): Flow<List<AccountWithBalance>>

    @Query("$ACCOUNT_WITH_BALANCE_SELECT WHERE a.id = :id")
    fun observeWithBalance(id: Long): Flow<AccountWithBalance?>

    @Query("$ACCOUNT_WITH_BALANCE_SELECT ORDER BY a.sort_order, a.name COLLATE NOCASE")
    suspend fun allWithBalances(): List<AccountWithBalance>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun get(id: Long): AccountEntity?

    @Query("SELECT * FROM accounts ORDER BY sort_order, name COLLATE NOCASE")
    suspend fun all(): List<AccountEntity>

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun count(): Int

    @Insert
    suspend fun insert(account: AccountEntity): Long

    @Update
    suspend fun update(account: AccountEntity)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun delete(id: Long)

    /** Balance at the end of [date] (opening balance plus all movements up to and including it). */
    @Query("""SELECT a.opening_balance_minor + COALESCE((SELECT SUM($SIGNED_AMOUNT) FROM transactions t
              WHERE t.account_id = a.id AND t.date <= :date), 0) FROM accounts a WHERE a.id = :accountId""")
    suspend fun balanceAt(accountId: Long, date: LocalDate): Long

    @Query("""SELECT t.date AS date, SUM($SIGNED_AMOUNT) AS net_minor FROM transactions t
              WHERE t.account_id = :accountId AND t.date BETWEEN :from AND :to GROUP BY t.date ORDER BY t.date""")
    suspend fun dailyNet(accountId: Long, from: LocalDate, to: LocalDate): List<DailyNet>

    @Query("UPDATE accounts SET sort_order = :order WHERE id = :id")
    suspend fun setSortOrder(id: Long, order: Int)
}

@Dao
interface AccountGroupDao {
    @Query("SELECT * FROM account_groups ORDER BY sort_order")
    fun observeAll(): Flow<List<com.alifinance.paymaster.core.database.entity.AccountGroupEntity>>

    @Query("SELECT * FROM account_groups ORDER BY sort_order")
    suspend fun all(): List<com.alifinance.paymaster.core.database.entity.AccountGroupEntity>

    @Query("SELECT * FROM account_groups WHERE id = :id")
    suspend fun get(id: Long): com.alifinance.paymaster.core.database.entity.AccountGroupEntity?

    @Insert
    suspend fun insert(group: com.alifinance.paymaster.core.database.entity.AccountGroupEntity): Long

    @Update
    suspend fun update(group: com.alifinance.paymaster.core.database.entity.AccountGroupEntity)

    @Query("DELETE FROM account_groups WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE account_groups SET sort_order = :order WHERE id = :id")
    suspend fun setSortOrder(id: Long, order: Int)

    @Query("UPDATE account_groups SET closed = :closed WHERE id = :id")
    suspend fun setClosed(id: Long, closed: Boolean)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY kind, archived, name COLLATE NOCASE")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM subcategories ORDER BY name COLLATE NOCASE")
    fun observeAllSubcategories(): Flow<List<SubcategoryEntity>>

    @Query("SELECT * FROM categories WHERE kind = :kind AND archived = 0 ORDER BY name COLLATE NOCASE")
    suspend fun byKind(kind: CategoryKind): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun get(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories WHERE kind = :kind AND name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(kind: CategoryKind, name: String): CategoryEntity?

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Insert
    suspend fun insert(category: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<CategoryEntity>): List<Long>

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert
    suspend fun insertSubcategory(subcategory: SubcategoryEntity): Long

    @Update
    suspend fun updateSubcategory(subcategory: SubcategoryEntity)

    @Query("DELETE FROM subcategories WHERE id = :id")
    suspend fun deleteSubcategory(id: Long)

    @Query("SELECT * FROM subcategories WHERE category_id = :categoryId AND name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findSubcategory(categoryId: Long, name: String): SubcategoryEntity?

    @Query("SELECT COUNT(*) FROM transactions WHERE category_id = :categoryId")
    suspend fun usageCount(categoryId: Long): Int
}

@Dao
interface TransactionDao {
    @Query("$TX_ROW_SELECT $TX_ORDER LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TransactionRow>>

    @Query("$TX_ROW_SELECT WHERE t.account_id = :accountId $TX_ORDER")
    fun observeForAccount(accountId: Long): Flow<List<TransactionRow>>

    @Query("$TX_ROW_SELECT WHERE COALESCE(pt.project_id, a.project_id) = :projectId $TX_ORDER")
    fun observeForProject(projectId: Long): Flow<List<TransactionRow>>

    @RawQuery(
        observedEntities = [
            TransactionEntity::class, AccountEntity::class, CategoryEntity::class, SubcategoryEntity::class,
            ProjectEntity::class, ProjectTransactionEntity::class, AttachmentEntity::class,
        ],
    )
    fun observeRows(query: SupportSQLiteQuery): Flow<List<TransactionRow>>

    @RawQuery
    suspend fun rows(query: SupportSQLiteQuery): List<TransactionRow>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun get(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE transfer_id = :transferId")
    suspend fun legsOfTransfer(transferId: Long): List<TransactionEntity>

    @Insert
    suspend fun insert(tx: TransactionEntity): Long

    @Update
    suspend fun update(tx: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun count(): Int

    /** Re-emits on every change to the ledger; used to refresh derived figures such as budgets. */
    @Query("SELECT COUNT(*) FROM transactions")
    fun observeChanges(): Flow<Int>

    @Insert
    suspend fun insertTransfer(transfer: TransferEntity): Long

    @Update
    suspend fun updateTransfer(transfer: TransferEntity)

    @Query("SELECT * FROM transfers WHERE id = :id")
    suspend fun getTransfer(id: Long): TransferEntity?

    @Query("DELETE FROM transfers WHERE id = :id")
    suspend fun deleteTransfer(id: Long)

    @Query("SELECT project_id FROM project_transactions WHERE transaction_id = :txId")
    suspend fun projectOf(txId: Long): Long?

    @Query("DELETE FROM project_transactions WHERE transaction_id = :txId")
    suspend fun clearProject(txId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setProject(link: ProjectTransactionEntity)

    /** Income/expense totals per currency in a date range (transfers excluded). */
    @Query("""SELECT a.currency_code AS currency_code, t.type AS type, SUM(t.amount_minor) AS total_minor
              FROM transactions t JOIN accounts a ON a.id = t.account_id
              WHERE t.date BETWEEN :from AND :to AND t.type IN ('INCOME','EXPENSE')
                AND (:accountId IS NULL OR t.account_id = :accountId)
                AND (:categoryId IS NULL OR t.category_id = :categoryId)
              GROUP BY a.currency_code, t.type""")
    fun observeTotals(from: LocalDate, to: LocalDate, accountId: Long? = null, categoryId: Long? = null): Flow<List<CurrencyTypeTotal>>

    @Query("""SELECT t.category_id AS category_id, c.name AS category_name, c.color AS category_color, c.icon AS category_icon,
                 SUM(t.amount_minor) AS total_minor
              FROM transactions t JOIN accounts a ON a.id = t.account_id
              LEFT JOIN categories c ON c.id = t.category_id
              WHERE t.date BETWEEN :from AND :to AND t.type = :type AND a.currency_code = :currency
                AND (:accountId IS NULL OR t.account_id = :accountId)
              GROUP BY t.category_id ORDER BY total_minor DESC""")
    fun observeCategoryTotals(
        from: LocalDate, to: LocalDate, type: String, currency: String, accountId: Long? = null,
    ): Flow<List<CategoryTotal>>

    @Query("""SELECT strftime('%Y-%m', t.date * 86400, 'unixepoch') AS ym, t.type AS type, SUM(t.amount_minor) AS total_minor
              FROM transactions t JOIN accounts a ON a.id = t.account_id
              WHERE t.date BETWEEN :from AND :to AND t.type IN ('INCOME','EXPENSE') AND a.currency_code = :currency
                AND (:categoryId IS NULL OR t.category_id = :categoryId)
                AND (:accountId IS NULL OR t.account_id = :accountId)
              GROUP BY ym, t.type ORDER BY ym""")
    fun observeMonthTotals(
        from: LocalDate, to: LocalDate, currency: String, categoryId: Long? = null, accountId: Long? = null,
    ): Flow<List<MonthTypeTotal>>

    /** Expense spent for a budget window. Empty category list means "all expense categories". */
    @Query("""SELECT COALESCE(SUM(t.amount_minor), 0) FROM transactions t
              JOIN accounts a ON a.id = t.account_id
              LEFT JOIN project_transactions pt ON pt.transaction_id = t.id
              WHERE t.type = 'EXPENSE' AND t.date BETWEEN :from AND :to AND a.currency_code = :currency
                AND (:allCategories OR t.category_id IN (:categoryIds))
                AND (:projectId IS NULL OR COALESCE(pt.project_id, a.project_id) = :projectId)""")
    suspend fun spent(
        from: LocalDate, to: LocalDate, currency: String, allCategories: Boolean, categoryIds: List<Long>, projectId: Long?,
    ): Long

    @Query("SELECT * FROM attachments WHERE transaction_id = :txId ORDER BY created_at")
    fun observeAttachments(txId: Long): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE transaction_id = :txId")
    suspend fun attachments(txId: Long): List<AttachmentEntity>

    @Query("SELECT * FROM attachments")
    suspend fun allAttachments(): List<AttachmentEntity>

    @Insert
    suspend fun insertAttachment(attachment: AttachmentEntity): Long

    @Query("DELETE FROM attachments WHERE id = :id")
    suspend fun deleteAttachment(id: Long)

    @Query("SELECT * FROM attachments WHERE id = :id")
    suspend fun getAttachment(id: Long): AttachmentEntity?
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM scheduled_transactions ORDER BY paused, next_date IS NULL, next_date, id")
    fun observeAll(): Flow<List<ScheduledTransactionEntity>>

    @Query("SELECT * FROM scheduled_transactions WHERE id = :id")
    suspend fun get(id: Long): ScheduledTransactionEntity?

    @Query("SELECT * FROM scheduled_transactions WHERE paused = 0 AND next_date IS NOT NULL AND next_date <= :today ORDER BY next_date")
    suspend fun due(today: LocalDate): List<ScheduledTransactionEntity>

    @Query("SELECT * FROM scheduled_transactions WHERE paused = 0 AND next_date IS NOT NULL AND next_date BETWEEN :from AND :to ORDER BY next_date")
    fun observeUpcoming(from: LocalDate, to: LocalDate): Flow<List<ScheduledTransactionEntity>>

    @Insert
    suspend fun insert(schedule: ScheduledTransactionEntity): Long

    @Update
    suspend fun update(schedule: ScheduledTransactionEntity)

    @Query("DELETE FROM scheduled_transactions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE scheduled_transactions SET paused = :paused WHERE id = :id")
    suspend fun setPaused(id: Long, paused: Boolean)
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY name COLLATE NOCASE")
    suspend fun all(): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE id = :id")
    suspend fun get(id: Long): BudgetEntity?

    @Query("SELECT * FROM budget_categories")
    fun observeAllLinks(): Flow<List<BudgetCategoryEntity>>

    @Query("SELECT category_id FROM budget_categories WHERE budget_id = :budgetId")
    suspend fun categoryIds(budgetId: Long): List<Long>

    @Insert
    suspend fun insert(budget: BudgetEntity): Long

    @Update
    suspend fun update(budget: BudgetEntity)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM budget_categories WHERE budget_id = :budgetId")
    suspend fun clearCategories(budgetId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategories(links: List<BudgetCategoryEntity>)

    @Transaction
    suspend fun replaceCategories(budgetId: Long, categoryIds: List<Long>) {
        clearCategories(budgetId)
        insertCategories(categoryIds.distinct().map { BudgetCategoryEntity(budgetId, it) })
    }
}

@Dao
interface GoalDao {
    @Query("""SELECT g.*, COALESCE((SELECT SUM(c.amount_minor) FROM goal_contributions c WHERE c.goal_id = g.id), 0) AS saved_minor
              FROM goals g ORDER BY g.completed_at IS NOT NULL, g.target_date IS NULL, g.target_date, g.name COLLATE NOCASE""")
    fun observeAll(): Flow<List<GoalWithProgress>>

    @Query("""SELECT g.*, COALESCE((SELECT SUM(c.amount_minor) FROM goal_contributions c WHERE c.goal_id = g.id), 0) AS saved_minor
              FROM goals g WHERE g.id = :id""")
    fun observe(id: Long): Flow<GoalWithProgress?>

    @Query("SELECT COALESCE(SUM(amount_minor), 0) FROM goal_contributions WHERE goal_id = :goalId")
    suspend fun saved(goalId: Long): Long

    @Query("SELECT * FROM goals WHERE id = :id")
    suspend fun get(id: Long): GoalEntity?

    @Query("SELECT * FROM goal_contributions WHERE goal_id = :goalId ORDER BY date DESC, id DESC")
    fun observeContributions(goalId: Long): Flow<List<GoalContributionEntity>>

    @Insert
    suspend fun insert(goal: GoalEntity): Long

    @Update
    suspend fun update(goal: GoalEntity)

    @Query("DELETE FROM goals WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert
    suspend fun insertContribution(c: GoalContributionEntity): Long

    @Delete
    suspend fun deleteContribution(c: GoalContributionEntity)
}

@Dao
interface ProjectDao {
    @Query("""SELECT p.*,
          COALESCE((SELECT SUM(t.amount_minor) FROM transactions t JOIN accounts a ON a.id = t.account_id
             LEFT JOIN project_transactions pt ON pt.transaction_id = t.id
             WHERE COALESCE(pt.project_id, a.project_id) = p.id AND t.type = 'INCOME' AND a.currency_code = p.currency_code), 0) AS income_minor,
          COALESCE((SELECT SUM(t.amount_minor) FROM transactions t JOIN accounts a ON a.id = t.account_id
             LEFT JOIN project_transactions pt ON pt.transaction_id = t.id
             WHERE COALESCE(pt.project_id, a.project_id) = p.id AND t.type = 'EXPENSE' AND a.currency_code = p.currency_code), 0) AS expense_minor,
          (SELECT COUNT(*) FROM transactions t JOIN accounts a ON a.id = t.account_id
             LEFT JOIN project_transactions pt ON pt.transaction_id = t.id
             WHERE COALESCE(pt.project_id, a.project_id) = p.id) AS tx_count
        FROM projects p WHERE (:projectId IS NULL OR p.id = :projectId)
        ORDER BY p.archived, p.name COLLATE NOCASE""")
    fun observeWithTotals(projectId: Long? = null): Flow<List<ProjectWithTotals>>

    @Query("SELECT * FROM projects WHERE archived = 0 ORDER BY name COLLATE NOCASE")
    fun observeActive(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun get(id: Long): ProjectEntity?

    @Insert
    suspend fun insert(project: ProjectEntity): Long

    @Update
    suspend fun update(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM app_settings")
    fun observeAll(): Flow<List<AppSettingEntity>>

    @Query("SELECT value FROM app_settings WHERE `key` = :key")
    suspend fun get(key: String): String?

    @Upsert
    suspend fun put(setting: AppSettingEntity)

    @Query("DELETE FROM app_settings WHERE `key` = :key")
    suspend fun remove(key: String)
}
