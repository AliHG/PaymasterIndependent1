package com.alifinance.paymaster.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Embedded
import com.alifinance.paymaster.core.database.entity.AccountEntity
import com.alifinance.paymaster.core.database.entity.GoalEntity
import com.alifinance.paymaster.core.database.entity.ProjectEntity
import com.alifinance.paymaster.core.database.entity.TransactionType
import java.time.LocalDate

data class AccountWithBalance(
    @Embedded val account: AccountEntity,
    @ColumnInfo(name = "balance_minor") val balanceMinor: Long,
    @ColumnInfo(name = "tx_count") val transactionCount: Int,
)

/** Flattened row used by every transaction list in the app. */
data class TransactionRow(
    val id: Long,
    val type: TransactionType,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "account_name") val accountName: String,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long?,
    @ColumnInfo(name = "category_name") val categoryName: String?,
    @ColumnInfo(name = "category_color") val categoryColor: Int?,
    @ColumnInfo(name = "category_icon") val categoryIcon: String? = null,
    @ColumnInfo(name = "subcategory_name") val subcategoryName: String?,
    val date: LocalDate,
    val note: String,
    val description: String,
    @ColumnInfo(name = "transfer_id") val transferId: Long?,
    @ColumnInfo(name = "counterpart_account_name") val counterpartAccountName: String?,
    @ColumnInfo(name = "project_id") val projectId: Long?,
    @ColumnInfo(name = "project_name") val projectName: String?,
    @ColumnInfo(name = "schedule_id") val scheduleId: Long?,
    @ColumnInfo(name = "attachment_count") val attachmentCount: Int,
) {
    val signedAmountMinor: Long
        get() = if (type == TransactionType.INCOME || type == TransactionType.TRANSFER_IN) amountMinor else -amountMinor
}

data class CurrencyTypeTotal(
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    val type: TransactionType,
    @ColumnInfo(name = "total_minor") val totalMinor: Long,
)

data class CategoryTotal(
    @ColumnInfo(name = "category_id") val categoryId: Long?,
    @ColumnInfo(name = "category_name") val categoryName: String?,
    @ColumnInfo(name = "category_color") val categoryColor: Int?,
    @ColumnInfo(name = "category_icon") val categoryIcon: String? = null,
    @ColumnInfo(name = "total_minor") val totalMinor: Long,
)

data class MonthTypeTotal(
    @ColumnInfo(name = "ym") val yearMonth: String,
    val type: TransactionType,
    @ColumnInfo(name = "total_minor") val totalMinor: Long,
)

data class DailyNet(
    val date: LocalDate,
    @ColumnInfo(name = "net_minor") val netMinor: Long,
)

data class GoalWithProgress(
    @Embedded val goal: GoalEntity,
    @ColumnInfo(name = "saved_minor") val savedMinor: Long,
)

data class ProjectWithTotals(
    @Embedded val project: ProjectEntity,
    @ColumnInfo(name = "income_minor") val incomeMinor: Long,
    @ColumnInfo(name = "expense_minor") val expenseMinor: Long,
    @ColumnInfo(name = "tx_count") val transactionCount: Int,
)

data class CountRow(
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "cnt") val count: Long,
)
