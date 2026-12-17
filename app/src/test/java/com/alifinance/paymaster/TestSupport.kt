package com.alifinance.paymaster

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.alifinance.paymaster.core.database.AppDatabase
import com.alifinance.paymaster.core.database.entity.AccountEntity
import com.alifinance.paymaster.core.database.entity.AccountType
import com.alifinance.paymaster.core.database.entity.CategoryEntity
import com.alifinance.paymaster.core.database.entity.CategoryKind
import com.alifinance.paymaster.data.AccountRepository
import com.alifinance.paymaster.data.BudgetRepository
import com.alifinance.paymaster.data.CategoryRepository
import com.alifinance.paymaster.data.GoalRepository
import com.alifinance.paymaster.data.ProjectRepository
import com.alifinance.paymaster.data.ScheduleRepository
import com.alifinance.paymaster.data.TransactionRepository
import com.alifinance.paymaster.domain.Clock
import java.time.LocalDate

class FixedClock(var date: LocalDate) : Clock {
    override fun today(): LocalDate = date
    override fun nowMillis(): Long = date.toEpochDay() * 86_400_000L
}

/** Fresh in-memory database with every repository wired to a controllable clock. */
class TestEnv(today: LocalDate = LocalDate.of(2026, 3, 15)) {
    val context: Context = ApplicationProvider.getApplicationContext()
    val db: AppDatabase = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    val clock = FixedClock(today)
    val accounts = AccountRepository(db)
    val categories = CategoryRepository(db)
    val transactions = TransactionRepository(db, clock)
    val schedules = ScheduleRepository(db, transactions, clock)
    val budgets = BudgetRepository(db, clock)
    val goals = GoalRepository(db, clock)
    val projects = ProjectRepository(db)

    suspend fun account(name: String, currency: String = "EGP", opening: Long = 0, type: AccountType = AccountType.CASH): Long =
        accounts.save(AccountEntity(name = name, type = type, currencyCode = currency, openingBalanceMinor = opening))

    suspend fun category(name: String, kind: CategoryKind = CategoryKind.EXPENSE): Long =
        categories.save(CategoryEntity(name = name, kind = kind))

    suspend fun balance(id: Long): Long = db.accountDao().allWithBalances().first { it.account.id == id }.balanceMinor

    fun close() = db.close()
}
