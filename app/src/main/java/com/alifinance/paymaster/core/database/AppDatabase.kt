package com.alifinance.paymaster.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import com.alifinance.paymaster.core.database.dao.AccountDao
import com.alifinance.paymaster.core.database.dao.BudgetDao
import com.alifinance.paymaster.core.database.dao.CategoryDao
import com.alifinance.paymaster.core.database.dao.GoalDao
import com.alifinance.paymaster.core.database.dao.ProjectDao
import com.alifinance.paymaster.core.database.dao.ScheduleDao
import com.alifinance.paymaster.core.database.dao.SettingsDao
import com.alifinance.paymaster.core.database.dao.TransactionDao
import com.alifinance.paymaster.core.database.entity.AccountEntity
import com.alifinance.paymaster.core.database.entity.AppSettingEntity
import com.alifinance.paymaster.core.database.entity.AttachmentEntity
import com.alifinance.paymaster.core.database.entity.BudgetCategoryEntity
import com.alifinance.paymaster.core.database.entity.BudgetEntity
import com.alifinance.paymaster.core.database.entity.CategoryEntity
import com.alifinance.paymaster.core.database.entity.GoalContributionEntity
import com.alifinance.paymaster.core.database.entity.GoalEntity
import com.alifinance.paymaster.core.database.entity.ProjectEntity
import com.alifinance.paymaster.core.database.entity.ProjectTransactionEntity
import com.alifinance.paymaster.core.database.entity.ScheduledTransactionEntity
import com.alifinance.paymaster.core.database.entity.SubcategoryEntity
import com.alifinance.paymaster.core.database.entity.TransactionEntity
import com.alifinance.paymaster.core.database.entity.TransferEntity
import java.time.LocalDate

class Converters {
    @TypeConverter
    fun fromEpochDay(value: Long?): LocalDate? = value?.let(LocalDate::ofEpochDay)

    @TypeConverter
    fun toEpochDay(date: LocalDate?): Long? = date?.toEpochDay()
}

@Database(
    entities = [
        AccountEntity::class, CategoryEntity::class, SubcategoryEntity::class, TransferEntity::class,
        TransactionEntity::class, ScheduledTransactionEntity::class, BudgetEntity::class,
        BudgetCategoryEntity::class, GoalEntity::class, GoalContributionEntity::class,
        ProjectEntity::class, ProjectTransactionEntity::class, AttachmentEntity::class, AppSettingEntity::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun budgetDao(): BudgetDao
    abstract fun goalDao(): GoalDao
    abstract fun projectDao(): ProjectDao
    abstract fun settingsDao(): SettingsDao

    companion object {
        const val VERSION = 1
        const val NAME = "paymaster.db"

        /** Names of every table a valid database must contain. Used by backup validation. */
        val REQUIRED_TABLES = listOf(
            "accounts", "categories", "subcategories", "transfers", "transactions", "scheduled_transactions",
            "budgets", "budget_categories", "goals", "goal_contributions", "projects", "project_transactions",
            "attachments", "app_settings",
        )

        /**
         * Schema migrations. Every future schema change must add a Migration here and bump VERSION.
         * Destructive fallback is intentionally never enabled: an unknown upgrade path fails loudly
         * instead of wiping user data.
         */
        val MIGRATIONS: Array<Migration> = arrayOf()

        fun build(context: Context, name: String = NAME): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
