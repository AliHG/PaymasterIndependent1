package com.alifinance.paymaster.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

/*
 * Money is stored as Long minor units (cents, piastres, fils...). The number of minor digits
 * comes from the ISO 4217 currency of the owning account/budget/goal/project.
 * Dates are stored as epoch days (LocalDate via TypeConverter). Timestamps are epoch millis.
 */

enum class AccountType { CASH, BANK, CREDIT, SAVINGS, CUSTOM }

enum class CategoryKind { INCOME, EXPENSE }

/** Ledger entry kinds. A transfer creates one TRANSFER_OUT and one TRANSFER_IN row. */
enum class TransactionType { INCOME, EXPENSE, TRANSFER_OUT, TRANSFER_IN }

enum class ScheduleKind { INCOME, EXPENSE, TRANSFER }

enum class Frequency { DAILY, WEEKLY, MONTHLY, YEARLY }

enum class BudgetPeriod { WEEKLY, MONTHLY, YEARLY, CUSTOM }

@Entity(
    tableName = "projects",
    indices = [Index("archived")],
)
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    /** Optional project budget (expense ceiling) in minor units of [currencyCode]. */
    @ColumnInfo(name = "budget_minor") val budgetMinor: Long? = null,
    @ColumnInfo(name = "start_date") val startDate: LocalDate? = null,
    @ColumnInfo(name = "end_date") val endDate: LocalDate? = null,
    val color: Int = 0,
    val archived: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "accounts",
    foreignKeys = [
        ForeignKey(ProjectEntity::class, ["id"], ["project_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("project_id"), Index("archived")],
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: AccountType,
    /** Free-text label used when [type] is CUSTOM. */
    @ColumnInfo(name = "custom_type") val customType: String? = null,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "opening_balance_minor") val openingBalanceMinor: Long = 0,
    /** Credit limit for CREDIT accounts, informational. */
    @ColumnInfo(name = "credit_limit_minor") val creditLimitMinor: Long? = null,
    val color: Int = 0,
    @ColumnInfo(name = "include_in_total") val includeInTotal: Boolean = true,
    val archived: Boolean = false,
    /** Optional: an account dedicated to a project. Its transactions count toward the project. */
    @ColumnInfo(name = "project_id") val projectId: Long? = null,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    /** Icon key (see PmIconCatalog); null shows the default for the account type. Added in schema 2. */
    val icon: String? = null,
)

/**
 * A collapsible group header shown inline with accounts. Group membership is positional, not a
 * foreign key: a group's members are every account whose [AccountEntity.sortOrder] places it after
 * this group and before the next one, in the combined accounts+groups order. Deleting a group never
 * touches its member accounts. Added in schema 3.
 */
@Entity(tableName = "account_groups")
data class AccountGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    /** Whether to show a per-currency total of the group's members under its name. */
    @ColumnInfo(name = "show_sum") val showSum: Boolean = true,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    /** When true, member accounts are hidden from the accounts list until expanded. */
    val closed: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "categories",
    indices = [Index(value = ["kind", "name"], unique = true)],
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: CategoryKind,
    val color: Int = 0,
    val archived: Boolean = false,
    /** Icon key (see PmIconCatalog); null shows the first letter of the name. Added in schema 2. */
    val icon: String? = null,
)

@Entity(
    tableName = "subcategories",
    foreignKeys = [
        ForeignKey(CategoryEntity::class, ["id"], ["category_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["category_id", "name"], unique = true)],
)
data class SubcategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "category_id") val categoryId: Long,
    val name: String,
    val archived: Boolean = false,
)

@Entity(
    tableName = "transfers",
    foreignKeys = [
        ForeignKey(AccountEntity::class, ["id"], ["from_account_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(AccountEntity::class, ["id"], ["to_account_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("from_account_id"), Index("to_account_id"), Index("date")],
)
data class TransferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "from_account_id") val fromAccountId: Long,
    @ColumnInfo(name = "to_account_id") val toAccountId: Long,
    /** Amount leaving the source account, in source currency minor units. */
    @ColumnInfo(name = "from_amount_minor") val fromAmountMinor: Long,
    /** Amount arriving in the destination account, in destination currency minor units. */
    @ColumnInfo(name = "to_amount_minor") val toAmountMinor: Long,
    val date: LocalDate,
    val note: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "scheduled_transactions",
    foreignKeys = [
        ForeignKey(AccountEntity::class, ["id"], ["account_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(AccountEntity::class, ["id"], ["to_account_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(CategoryEntity::class, ["id"], ["category_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(SubcategoryEntity::class, ["id"], ["subcategory_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(ProjectEntity::class, ["id"], ["project_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [
        Index("account_id"), Index("to_account_id"), Index("category_id"),
        Index("subcategory_id"), Index("project_id"), Index(value = ["paused", "next_date"]),
    ],
)
data class ScheduledTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: ScheduleKind,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "to_account_id") val toAccountId: Long? = null,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "to_amount_minor") val toAmountMinor: Long? = null,
    @ColumnInfo(name = "category_id") val categoryId: Long? = null,
    @ColumnInfo(name = "subcategory_id") val subcategoryId: Long? = null,
    @ColumnInfo(name = "project_id") val projectId: Long? = null,
    val note: String = "",
    val frequency: Frequency,
    /** Repeat every [interval] units of [frequency], e.g. every 2 weeks. */
    val interval: Int = 1,
    @ColumnInfo(name = "start_date") val startDate: LocalDate,
    @ColumnInfo(name = "end_date") val endDate: LocalDate? = null,
    @ColumnInfo(name = "next_date") val nextDate: LocalDate?,
    @ColumnInfo(name = "max_occurrences") val maxOccurrences: Int? = null,
    @ColumnInfo(name = "occurrences_done") val occurrencesDone: Int = 0,
    /** When true due occurrences are posted automatically; otherwise only a reminder is shown. */
    @ColumnInfo(name = "auto_post") val autoPost: Boolean = true,
    val notify: Boolean = true,
    val paused: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(AccountEntity::class, ["id"], ["account_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(CategoryEntity::class, ["id"], ["category_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(SubcategoryEntity::class, ["id"], ["subcategory_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(TransferEntity::class, ["id"], ["transfer_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ScheduledTransactionEntity::class, ["id"], ["schedule_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [
        Index(value = ["account_id", "date"]), Index("category_id"), Index("subcategory_id"),
        Index("transfer_id"), Index("schedule_id"), Index(value = ["date", "type"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TransactionType,
    @ColumnInfo(name = "account_id") val accountId: Long,
    /** Always positive. The sign comes from [type]. */
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long? = null,
    @ColumnInfo(name = "subcategory_id") val subcategoryId: Long? = null,
    val date: LocalDate,
    /** Short label shown in lists (payee, merchant, source). */
    val note: String = "",
    /** Longer free-text description. */
    val description: String = "",
    @ColumnInfo(name = "transfer_id") val transferId: Long? = null,
    @ColumnInfo(name = "schedule_id") val scheduleId: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "project_transactions",
    primaryKeys = ["project_id", "transaction_id"],
    foreignKeys = [
        ForeignKey(ProjectEntity::class, ["id"], ["project_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(TransactionEntity::class, ["id"], ["transaction_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["transaction_id"], unique = true)],
)
data class ProjectTransactionEntity(
    @ColumnInfo(name = "project_id") val projectId: Long,
    @ColumnInfo(name = "transaction_id") val transactionId: Long,
)

@Entity(
    tableName = "attachments",
    foreignKeys = [
        ForeignKey(TransactionEntity::class, ["id"], ["transaction_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("transaction_id")],
)
data class AttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "transaction_id") val transactionId: Long,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    /** File name inside the app's private attachments directory. */
    @ColumnInfo(name = "stored_name") val storedName: String,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(ProjectEntity::class, ["id"], ["project_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("project_id")],
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    val period: BudgetPeriod,
    /** Anchor date: first period starts here. For CUSTOM it is the fixed start. */
    @ColumnInfo(name = "start_date") val startDate: LocalDate,
    /** Only used for CUSTOM budgets. */
    @ColumnInfo(name = "end_date") val endDate: LocalDate? = null,
    /** Alert when spending reaches this percentage of the limit (1..100). */
    @ColumnInfo(name = "alert_percent") val alertPercent: Int = 80,
    /** Optional: limit the budget to one project's transactions. */
    @ColumnInfo(name = "project_id") val projectId: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "budget_categories",
    primaryKeys = ["budget_id", "category_id"],
    foreignKeys = [
        ForeignKey(BudgetEntity::class, ["id"], ["budget_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(CategoryEntity::class, ["id"], ["category_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("category_id")],
)
data class BudgetCategoryEntity(
    @ColumnInfo(name = "budget_id") val budgetId: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long,
)

@Entity(
    tableName = "goals",
    foreignKeys = [
        ForeignKey(AccountEntity::class, ["id"], ["account_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("account_id")],
)
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "target_minor") val targetMinor: Long,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "target_date") val targetDate: LocalDate? = null,
    /** Optional account the savings are kept in (informational link). */
    @ColumnInfo(name = "account_id") val accountId: Long? = null,
    val note: String = "",
    val color: Int = 0,
    @ColumnInfo(name = "completed_at") val completedAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "goal_contributions",
    foreignKeys = [
        ForeignKey(GoalEntity::class, ["id"], ["goal_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["goal_id", "date"])],
)
data class GoalContributionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "goal_id") val goalId: Long,
    /** Positive = contribution, negative = withdrawal. */
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    val date: LocalDate,
    val note: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "app_settings")
data class AppSettingEntity(
    @PrimaryKey val key: String,
    val value: String,
)
