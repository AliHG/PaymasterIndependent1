package com.alifinance.paymaster.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.withTransaction
import com.alifinance.paymaster.R
import com.alifinance.paymaster.core.common.Money
import com.alifinance.paymaster.core.database.AppDatabase
import com.alifinance.paymaster.core.database.entity.AccountEntity
import com.alifinance.paymaster.core.database.entity.AccountType
import com.alifinance.paymaster.core.database.entity.BudgetCategoryEntity
import com.alifinance.paymaster.core.database.entity.BudgetEntity
import com.alifinance.paymaster.core.database.entity.BudgetPeriod
import com.alifinance.paymaster.core.database.entity.CategoryEntity
import com.alifinance.paymaster.core.database.entity.CategoryKind
import com.alifinance.paymaster.core.database.entity.GoalContributionEntity
import com.alifinance.paymaster.core.database.entity.GoalEntity
import com.alifinance.paymaster.core.database.entity.ProjectEntity
import com.alifinance.paymaster.core.database.entity.TransactionEntity
import com.alifinance.paymaster.core.database.entity.TransactionType
import com.alifinance.paymaster.domain.Clock
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.util.Currency
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppInitializer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val categories: CategoryRepository,
    private val settings: SettingsRepository,
    private val legacy: LegacyStarterImporter,
    private val attachments: AttachmentStore,
) {
    suspend fun initialize() {
        if (settings.getRaw(SettingsRepository.KEY_CURRENCY) == null) {
            val code = runCatching { Currency.getInstance(Locale.getDefault()).currencyCode }.getOrNull() ?: "EGP"
            settings.setDefaultCurrency(code)
        }
        categories.seedIfEmpty(DefaultCategories.build(context))
        val legacyFile = context.getDatabasePath(LegacyStarterImporter.LEGACY_DB_NAME)
        if (legacyFile.exists()) {
            runCatching {
                val report = legacy.import(legacyFile, settings.current().defaultCurrency)
                settings.putRaw(LegacyStarterImporter.REPORT_KEY, report.toText())
                legacyFile.renameTo(File(legacyFile.path + ".imported"))
            }.onFailure {
                settings.putRaw(LegacyStarterImporter.REPORT_KEY, "FAILED: ${it.message}")
            }
        }
        attachments.cleanupOrphans()
    }
}

object DefaultCategories {
    fun build(context: Context): List<Pair<CategoryEntity, List<String>>> {
        fun s(id: Int) = context.getString(id)
        val e = CategoryKind.EXPENSE
        val i = CategoryKind.INCOME
        return listOf(
            CategoryEntity(name = s(R.string.cat_food), kind = e, color = 0xFFE57373.toInt(), icon = "IC_KEYBORD_FOOD") to listOf(s(R.string.sub_groceries), s(R.string.sub_restaurants)),
            CategoryEntity(name = s(R.string.cat_transport), kind = e, color = 0xFF64B5F6.toInt(), icon = "IC_KEYBORD_CITY_TRANSPOR") to listOf(s(R.string.sub_fuel), s(R.string.sub_taxi)),
            CategoryEntity(name = s(R.string.cat_housing), kind = e, color = 0xFF81C784.toInt(), icon = "IC_KEYBORD_HOUSE") to listOf(s(R.string.sub_rent), s(R.string.sub_utilities)),
            CategoryEntity(name = s(R.string.cat_health), kind = e, color = 0xFFBA68C8.toInt(), icon = "IC_KEYBORD_PILS") to emptyList(),
            CategoryEntity(name = s(R.string.cat_shopping), kind = e, color = 0xFFFFB74D.toInt(), icon = "IC_KEYBORD_BASKET") to emptyList(),
            CategoryEntity(name = s(R.string.cat_entertainment), kind = e, color = 0xFF4DB6AC.toInt(), icon = "IC_KEYBORD_ENTERTAIMNT") to emptyList(),
            CategoryEntity(name = s(R.string.cat_education), kind = e, color = 0xFF7986CB.toInt(), icon = "IC_STUDY") to emptyList(),
            CategoryEntity(name = s(R.string.cat_bills), kind = e, color = 0xFFA1887F.toInt(), icon = "IC_SOCKET") to listOf(s(R.string.sub_phone), s(R.string.sub_internet)),
            CategoryEntity(name = s(R.string.cat_other_expense), kind = e, color = 0xFF90A4AE.toInt()) to emptyList(),
            CategoryEntity(name = s(R.string.cat_salary), kind = i, color = 0xFF66BB6A.toInt(), icon = "IC_MONEY_1") to emptyList(),
            CategoryEntity(name = s(R.string.cat_business), kind = i, color = 0xFF26A69A.toInt(), icon = "IC_SUITCASE_1") to emptyList(),
            CategoryEntity(name = s(R.string.cat_gifts), kind = i, color = 0xFFEC407A.toInt(), icon = "IC_KEYBORD_GIFT") to emptyList(),
            CategoryEntity(name = s(R.string.cat_other_income), kind = i, color = 0xFF9CCC65.toInt(), icon = "IC_1") to emptyList(),
        )
    }
}

/**
 * One-time import of the database created by the original starter build of this app
 * ("finance.db", REAL amounts). Runs automatically when that file exists. The source file is
 * opened read-only and renamed afterwards, never modified.
 */
@Singleton
class LegacyStarterImporter @Inject constructor(
    private val db: AppDatabase,
    private val clock: Clock,
) {
    data class Report(
        val sourceCounts: Map<String, Int>,
        val importedCounts: Map<String, Int>,
        val notes: List<String>,
    ) {
        val complete: Boolean get() = sourceCounts.all { (k, v) -> (importedCounts[k] ?: 0) == v }
        fun toText() = buildString {
            append(if (complete) "OK" else "PARTIAL").append('\n')
            sourceCounts.forEach { (k, v) -> append("$k: ${importedCounts[k] ?: 0}/$v\n") }
            notes.forEach { append("- ").append(it).append('\n') }
        }
    }

    suspend fun import(file: File, currency: String): Report {
        val src = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        val source = mutableMapOf<String, Int>()
        val imported = mutableMapOf<String, Int>()
        val notes = mutableListOf<String>()
        try {
            val tables = src.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
                buildSet { while (c.moveToNext()) add(c.getString(0)) }
            }
            val zone = ZoneId.systemDefault()
            fun minor(v: Double) = BigDecimal(v.toString()).setScale(Money.fractionDigits(currency), RoundingMode.HALF_UP).unscaledValue().toLong()

            db.withTransaction {
                val accountMap = mutableMapOf<Long, Long>()
                if ("accounts" in tables) src.rawQuery("SELECT id, name, balance FROM accounts", null).use { c ->
                    source["accounts"] = c.count
                    while (c.moveToNext()) {
                        val newId = db.accountDao().insert(
                            AccountEntity(name = c.getString(1).ifBlank { "Account" }, type = AccountType.CASH, currencyCode = currency, openingBalanceMinor = minor(c.getDouble(2))),
                        )
                        accountMap[c.getLong(0)] = newId
                        imported["accounts"] = (imported["accounts"] ?: 0) + 1
                    }
                }
                if ("transactions" in tables) src.rawQuery("SELECT type, amount, note, account_id, created_at FROM transactions", null).use { c ->
                    source["transactions"] = c.count
                    var fallback: Long? = null
                    while (c.moveToNext()) {
                        val amount = minor(c.getDouble(1))
                        val type = if (c.getString(0).equals("income", true)) TransactionType.INCOME else TransactionType.EXPENSE
                        val acc = (if (c.isNull(3)) null else accountMap[c.getLong(3)]) ?: fallback ?: db.accountDao().insert(
                            AccountEntity(name = "Imported", type = AccountType.CASH, currencyCode = currency),
                        ).also { fallback = it; notes += "Transactions without a valid account were placed in a new 'Imported' account." }
                        val date = Instant.ofEpochSecond(c.getLong(4)).atZone(zone).toLocalDate()
                        db.transactionDao().insert(
                            TransactionEntity(
                                type = if (amount < 0) (if (type == TransactionType.INCOME) TransactionType.EXPENSE else TransactionType.INCOME) else type,
                                accountId = acc, amountMinor = kotlin.math.abs(amount), date = date, note = c.getString(2).orEmpty(),
                            ),
                        )
                        imported["transactions"] = (imported["transactions"] ?: 0) + 1
                    }
                }
                if ("budgets" in tables) src.rawQuery("SELECT category, amount FROM budgets", null).use { c ->
                    source["budgets"] = c.count
                    while (c.moveToNext()) {
                        val name = c.getString(0).ifBlank { "Budget" }
                        val amount = minor(c.getDouble(1))
                        if (amount <= 0) { notes += "Skipped budget '$name' with a non-positive limit."; continue }
                        val cat = db.categoryDao().findByName(CategoryKind.EXPENSE, name)?.id
                            ?: db.categoryDao().insert(CategoryEntity(name = name, kind = CategoryKind.EXPENSE))
                        val id = db.budgetDao().insert(
                            BudgetEntity(name = name, amountMinor = amount, currencyCode = currency, period = BudgetPeriod.MONTHLY, startDate = clock.today().withDayOfMonth(1)),
                        )
                        db.budgetDao().insertCategories(listOf(BudgetCategoryEntity(id, cat)))
                        imported["budgets"] = (imported["budgets"] ?: 0) + 1
                    }
                }
                if ("goals" in tables) src.rawQuery("SELECT name, target, saved FROM goals", null).use { c ->
                    source["goals"] = c.count
                    while (c.moveToNext()) {
                        val target = minor(c.getDouble(1))
                        if (target <= 0) { notes += "Skipped goal '${c.getString(0)}' with a non-positive target."; continue }
                        val id = db.goalDao().insert(GoalEntity(name = c.getString(0).ifBlank { "Goal" }, targetMinor = target, currencyCode = currency))
                        val saved = minor(c.getDouble(2))
                        if (saved > 0) db.goalDao().insertContribution(GoalContributionEntity(goalId = id, amountMinor = saved, date = clock.today(), note = "Imported"))
                        imported["goals"] = (imported["goals"] ?: 0) + 1
                    }
                }
                if ("projects" in tables) src.rawQuery("SELECT name, description FROM projects", null).use { c ->
                    source["projects"] = c.count
                    while (c.moveToNext()) {
                        db.projectDao().insert(ProjectEntity(name = c.getString(0).ifBlank { "Project" }, description = c.getString(1).orEmpty(), currencyCode = currency))
                        imported["projects"] = (imported["projects"] ?: 0) + 1
                    }
                }
            }
        } finally {
            src.close()
        }
        return Report(source, imported, notes.distinct())
    }

    companion object {
        const val LEGACY_DB_NAME = "finance.db"
        const val REPORT_KEY = "legacy_import_report"
    }
}
