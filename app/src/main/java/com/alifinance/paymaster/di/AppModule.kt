package com.alifinance.paymaster.di

import android.content.Context
import com.alifinance.paymaster.core.database.AppDatabase
import com.alifinance.paymaster.core.database.dao.AccountDao
import com.alifinance.paymaster.core.database.dao.BudgetDao
import com.alifinance.paymaster.core.database.dao.CategoryDao
import com.alifinance.paymaster.core.database.dao.GoalDao
import com.alifinance.paymaster.core.database.dao.ProjectDao
import com.alifinance.paymaster.core.database.dao.ScheduleDao
import com.alifinance.paymaster.core.database.dao.SettingsDao
import com.alifinance.paymaster.core.database.dao.TransactionDao
import com.alifinance.paymaster.domain.Clock
import com.alifinance.paymaster.domain.SystemClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AppScope

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase = AppDatabase.build(context)

    @Provides fun accountDao(db: AppDatabase): AccountDao = db.accountDao()
    @Provides fun categoryDao(db: AppDatabase): CategoryDao = db.categoryDao()
    @Provides fun transactionDao(db: AppDatabase): TransactionDao = db.transactionDao()
    @Provides fun scheduleDao(db: AppDatabase): ScheduleDao = db.scheduleDao()
    @Provides fun budgetDao(db: AppDatabase): BudgetDao = db.budgetDao()
    @Provides fun goalDao(db: AppDatabase): GoalDao = db.goalDao()
    @Provides fun projectDao(db: AppDatabase): ProjectDao = db.projectDao()
    @Provides fun settingsDao(db: AppDatabase): SettingsDao = db.settingsDao()
}

@Module
@InstallIn(SingletonComponent::class)
object CoroutinesModule {
    @Provides
    @IoDispatcher
    fun io(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Singleton
    @AppScope
    fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    fun clock(): Clock = SystemClock
}
