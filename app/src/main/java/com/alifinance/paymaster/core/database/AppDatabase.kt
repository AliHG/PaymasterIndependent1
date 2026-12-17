package com.alifinance.paymaster.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import com.alifinance.paymaster.core.database.dao.AccountDao
import com.alifinance.paymaster.core.database.dao.AccountGroupDao
import com.alifinance.paymaster.core.database.dao.BudgetDao
import com.alifinance.paymaster.core.database.dao.CategoryDao
import com.alifinance.paymaster.core.database.dao.GoalDao
import com.alifinance.paymaster.core.database.dao.ProjectDao
import com.alifinance.paymaster.core.database.dao.ScheduleDao
import com.alifinance.paymaster.core.database.dao.SettingsDao
import com.alifinance.paymaster.core.database.dao.TransactionDao
import com.alifinance.paymaster.core.database.entity.AccountEntity
import com.alifinance.paymaster.core.database.entity.AccountGroupEntity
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
        AccountGroupEntity::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun accountGroupDao(): AccountGroupDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun budgetDao(): BudgetDao
    abstract fun goalDao(): GoalDao
    abstract fun projectDao(): ProjectDao
    abstract fun settingsDao(): SettingsDao

    companion object {
        const val VERSION = 3
        const val NAME = "paymaster.db"

        /** Names of every table a valid database must contain. Used by backup validation. */
        val REQUIRED_TABLES = listOf(
            "accounts", "categories", "subcategories", "transfers", "transactions", "scheduled_transactions",
            "budgets", "budget_categories", "goals", "goal_contributions", "projects", "project_transactions",
            "attachments", "app_settings", "account_groups",
        )

        /**
         * Schema migrations. Every future schema change must add a Migration here and bump VERSION.
         * Destructive fallback is intentionally never enabled: an unknown upgrade path fails loudly
         * instead of wiping user data.
         */
        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)

        fun build(context: Context, name: String = NAME): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}

/** Schema 2: an optional icon key on accounts and categories. Existing rows keep null (default icon). */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE accounts ADD COLUMN icon TEXT")
        db.execSQL("ALTER TABLE categories ADD COLUMN icon TEXT")
    }
}

/** Schema 3: collapsible account group headers. A new, independent table; no existing data changes. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `account_groups` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `name` TEXT NOT NULL,
                `show_sum` INTEGER NOT NULL,
                `sort_order` INTEGER NOT NULL,
                `closed` INTEGER NOT NULL,
                `created_at` INTEGER NOT NULL
            )""",
        )
    }
}
