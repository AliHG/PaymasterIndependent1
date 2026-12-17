package com.alifinance.paymaster

import com.alifinance.paymaster.core.database.entity.AccountType
import com.alifinance.paymaster.core.database.entity.BudgetEntity
import com.alifinance.paymaster.core.database.entity.BudgetPeriod
import com.alifinance.paymaster.core.database.entity.CategoryKind
import com.alifinance.paymaster.core.database.entity.Frequency
import com.alifinance.paymaster.core.database.entity.GoalEntity
import com.alifinance.paymaster.core.database.entity.ProjectEntity
import com.alifinance.paymaster.core.database.entity.ScheduleKind
import com.alifinance.paymaster.core.database.entity.ScheduledTransactionEntity
import com.alifinance.paymaster.core.database.entity.TransactionType
import com.alifinance.paymaster.data.TransactionDraft
import com.alifinance.paymaster.data.TransactionFilter
import com.alifinance.paymaster.data.TransactionSort
import com.alifinance.paymaster.data.TransferDraft
import com.alifinance.paymaster.data.ValidationException
import com.alifinance.paymaster.domain.BudgetState
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RepositoryTest {
    private val env = TestEnv()
    private val today = env.clock.today()

    @After fun tearDown() = env.close()

    private suspend fun expense(account: Long, amount: Long, cat: Long? = null, date: LocalDate = today, project: Long? = null, note: String = "") =
        env.transactions.save(TransactionDraft(type = TransactionType.EXPENSE, accountId = account, amountMinor = amount, categoryId = cat, date = date, projectId = project, note = note))

    private suspend fun income(account: Long, amount: Long, cat: Long? = null, date: LocalDate = today, project: Long? = null) =
        env.transactions.save(TransactionDraft(type = TransactionType.INCOME, accountId = account, amountMinor = amount, categoryId = cat, date = date, projectId = project))

    private inline fun expectValidation(reason: ValidationException.Reason, block: () -> Unit) {
        try { block(); fail("expected $reason") } catch (e: ValidationException) { assertEquals(reason, e.reason) }
    }

    // ---------------- accounts

    @Test fun createAndEditAccount() = runTest {
        val id = env.account("  Wallet  ", opening = 10_000)
        val a = env.accounts.get(id)!!
        assertEquals("Wallet", a.name)
        env.accounts.save(a.copy(name = "Main wallet", type = AccountType.CUSTOM, customType = "Envelope"))
        val edited = env.accounts.get(id)!!
        assertEquals("Main wallet", edited.name)
        assertEquals("Envelope", edited.customType)
        assertEquals(10_000, env.balance(id))
    }

    @Test fun accountValidation() = runTest {
        expectValidation(ValidationException.Reason.NAME_REQUIRED) { env.account("   ") }
        expectValidation(ValidationException.Reason.INVALID_CURRENCY) { env.account("X", currency = "ZZZ") }
    }

    // ---------------- income / expense

    @Test fun incomeAndExpenseUpdateBalance() = runTest {
        val acc = env.account("Bank", opening = 100_000)
        val food = env.category("Food")
        val salary = env.category("Salary", CategoryKind.INCOME)
        income(acc, 500_000, salary)
        val tx = expense(acc, 12_550, food)
        assertEquals(587_450, env.balance(acc))

        env.transactions.save(TransactionDraft(id = tx, type = TransactionType.EXPENSE, accountId = acc, amountMinor = 20_000, categoryId = food, date = today))
        assertEquals(580_000, env.balance(acc))

        env.transactions.delete(tx)
        assertEquals(600_000, env.balance(acc))

        val totals = env.transactions.observeTotals(today.withDayOfMonth(1), today).first()
        assertEquals(500_000, totals.single { it.type == TransactionType.INCOME }.totalMinor)
    }

    @Test fun transactionValidation() = runTest {
        val acc = env.account("Bank")
        val salary = env.category("Salary", CategoryKind.INCOME)
        expectValidation(ValidationException.Reason.AMOUNT_NOT_POSITIVE) { expense(acc, 0) }
        expectValidation(ValidationException.Reason.CATEGORY_KIND_MISMATCH) { expense(acc, 100, salary) }
        expectValidation(ValidationException.Reason.ACCOUNT_REQUIRED) { expense(999, 100) }
    }

    @Test fun searchAndFilters() = runTest {
        val a = env.account("Cash")
        val b = env.account("Bank")
        val food = env.category("Food")
        expense(a, 1_000, food, note = "Bakery")
        expense(b, 2_000, food, date = today.minusMonths(2), note = "Supermarket")
        income(b, 5_000)
        assertEquals(1, env.transactions.rows(TransactionFilter(query = "bake")).size)
        assertEquals(2, env.transactions.rows(TransactionFilter(query = "food")).size)
        assertEquals(2, env.transactions.rows(TransactionFilter(accountId = b)).size)
        assertEquals(2, env.transactions.rows(TransactionFilter(from = today.withDayOfMonth(1))).size)
        assertEquals(1, env.transactions.rows(TransactionFilter(types = setOf(TransactionType.INCOME))).size)
        assertEquals(1, env.transactions.rows(TransactionFilter(minAmountMinor = 1_500, maxAmountMinor = 2_500)).size)
        // LIKE wildcards in user input are treated literally.
        assertEquals(0, env.transactions.rows(TransactionFilter(query = "%")).size)
    }

    @Test fun sortOrders() = runTest {
        val a = env.account("Cash")
        expense(a, 3_000, date = today.minusDays(2), note = "old-big")
        expense(a, 1_000, date = today, note = "new-small")
        expense(a, 2_000, date = today.minusDays(1), note = "mid")
        fun notes(sort: TransactionSort) = kotlinx.coroutines.runBlocking { env.transactions.rows(TransactionFilter(sort = sort)).map { it.note } }
        assertEquals(listOf("new-small", "mid", "old-big"), notes(TransactionSort.DATE_DESC))
        assertEquals(listOf("old-big", "mid", "new-small"), notes(TransactionSort.DATE_ASC))
        assertEquals(listOf("old-big", "mid", "new-small"), notes(TransactionSort.AMOUNT_DESC))
        assertEquals(listOf("new-small", "mid", "old-big"), notes(TransactionSort.AMOUNT_ASC))
        // Sorting composes with filters.
        assertEquals(listOf("mid", "new-small"), env.transactions.rows(TransactionFilter(sort = TransactionSort.AMOUNT_DESC, maxAmountMinor = 2_000)).map { it.note })
    }

    @Test fun observeRowFollowsEditsAndDeletion() = runTest {
        val a = env.account("Cash")
        val id = expense(a, 1_000, note = "x")
        assertEquals(1_000L, env.transactions.observeRow(id).first()!!.amountMinor)
        env.transactions.delete(id)
        assertEquals(null, env.transactions.observeRow(id).first())
    }

    @Test fun deletingCategoryKeepsTransactionsUncategorized() = runTest {
        val acc = env.account("Cash")
        val food = env.category("Food")
        val tx = expense(acc, 1_000, food)
        env.categories.delete(food)
        assertNull(env.transactions.get(tx)!!.categoryId)
        assertEquals(-1_000, env.balance(acc))
    }

    // ---------------- transfers

    @Test fun transferMovesMoneyAtomically() = runTest {
        val cash = env.account("Cash", opening = 50_000)
        val bank = env.account("Bank", opening = 0)
        val id = env.transactions.saveTransfer(TransferDraft(fromAccountId = cash, toAccountId = bank, fromAmountMinor = 20_000, toAmountMinor = 20_000, date = today))
        assertEquals(30_000, env.balance(cash))
        assertEquals(20_000, env.balance(bank))
        // Transfers are not income or expense.
        assertTrue(env.transactions.observeTotals(today, today).first().isEmpty())

        val legs = env.db.transactionDao().legsOfTransfer(id)
        assertEquals(setOf(TransactionType.TRANSFER_OUT, TransactionType.TRANSFER_IN), legs.map { it.type }.toSet())

        // Editing keeps both legs (and therefore their attachments) and updates amounts.
        env.transactions.saveTransfer(TransferDraft(transferId = id, fromAccountId = cash, toAccountId = bank, fromAmountMinor = 5_000, toAmountMinor = 5_000, date = today))
        assertEquals(legs.map { it.id }.toSet(), env.db.transactionDao().legsOfTransfer(id).map { it.id }.toSet())
        assertEquals(45_000, env.balance(cash))
        assertEquals(5_000, env.balance(bank))

        // Deleting one leg removes the whole transfer.
        env.transactions.delete(legs.first().id)
        assertEquals(50_000, env.balance(cash))
        assertEquals(0, env.balance(bank))
        assertNull(env.transactions.getTransfer(id))
    }

    @Test fun crossCurrencyTransfer() = runTest {
        val egp = env.account("EGP wallet", "EGP", opening = 1_000_000)
        val usd = env.account("USD card", "USD")
        env.transactions.saveTransfer(TransferDraft(fromAccountId = egp, toAccountId = usd, fromAmountMinor = 500_000, toAmountMinor = 10_000, date = today))
        assertEquals(500_000, env.balance(egp))
        assertEquals(10_000, env.balance(usd))
    }

    @Test fun transferValidation() = runTest {
        val a = env.account("A")
        expectValidation(ValidationException.Reason.SAME_ACCOUNT) {
            env.transactions.saveTransfer(TransferDraft(fromAccountId = a, toAccountId = a, fromAmountMinor = 1, toAmountMinor = 1, date = today))
        }
    }

    @Test fun deletingAccountRemovesItsTransfersOnBothSides() = runTest {
        val a = env.account("A", opening = 10_000)
        val b = env.account("B", opening = 0)
        env.transactions.saveTransfer(TransferDraft(fromAccountId = a, toAccountId = b, fromAmountMinor = 3_000, toAmountMinor = 3_000, date = today))
        env.accounts.delete(a)
        assertEquals(0, env.balance(b))
        assertEquals(0, env.transactions.count())
    }

    // ---------------- budgets

    @Test fun budgetSpendingAndAlerts() = runTest {
        val acc = env.account("Cash")
        val food = env.category("Food")
        val fun_ = env.category("Fun")
        val id = env.budgets.save(
            BudgetEntity(name = "Food", amountMinor = 100_000, currencyCode = "EGP", period = BudgetPeriod.MONTHLY, startDate = LocalDate.of(2026, 1, 1), alertPercent = 80),
            listOf(food),
        )
        expense(acc, 50_000, food)
        expense(acc, 40_000, fun_) // other category: ignored
        expense(acc, 30_000, food, date = today.minusMonths(1)) // previous month: ignored for current period
        val b = env.budgets.get(id)!!
        var status = env.budgets.status(b, listOf(food))
        assertEquals(50_000, status.spentMinor)
        assertEquals(50_000, status.remainingMinor)
        assertEquals(BudgetState.OK, status.state(b.alertPercent))

        expense(acc, 35_000, food)
        status = env.budgets.status(b, listOf(food))
        assertEquals(BudgetState.WARNING, status.state(b.alertPercent))

        expense(acc, 20_000, food)
        status = env.budgets.status(b, listOf(food))
        assertEquals(BudgetState.OVER, status.state(b.alertPercent))
        assertEquals(-5_000, status.remainingMinor)

        val history = env.budgets.history(id)
        assertEquals(3, history.size)
        assertEquals(30_000, history[1].spentMinor)
    }

    @Test fun budgetWithoutCategoriesCoversAllExpensesInItsCurrency() = runTest {
        val egp = env.account("Cash")
        val usd = env.account("Card", "USD")
        val id = env.budgets.save(BudgetEntity(name = "All", amountMinor = 10_000, currencyCode = "EGP", period = BudgetPeriod.MONTHLY, startDate = today.withDayOfMonth(1)), emptyList())
        expense(egp, 1_000, env.category("A"))
        expense(egp, 2_000)
        expense(usd, 9_999)
        assertEquals(3_000, env.budgets.status(env.budgets.get(id)!!, emptyList()).spentMinor)
    }

    @Test fun customBudgetValidation() = runTest {
        expectValidation(ValidationException.Reason.END_BEFORE_START) {
            env.budgets.save(BudgetEntity(name = "Trip", amountMinor = 1, currencyCode = "EGP", period = BudgetPeriod.CUSTOM, startDate = today, endDate = today.minusDays(1)), emptyList())
        }
    }

    // ---------------- goals

    @Test fun goalContributionsWithdrawalsAndCompletion() = runTest {
        val id = env.goals.save(GoalEntity(name = "Car", targetMinor = 100_000, currencyCode = "EGP"))
        env.goals.addContribution(id, 60_000, today)
        assertEquals(60_000, env.goals.observeGoal(id).first()!!.savedMinor)
        assertNull(env.goals.get(id)!!.completedAt)

        env.goals.addContribution(id, 40_000, today)
        assertNotNull("auto-completes at target", env.goals.get(id)!!.completedAt)

        env.goals.addContribution(id, -10_000, today)
        assertEquals(90_000, env.goals.observeGoal(id).first()!!.savedMinor)
        assertNull("withdrawal below target reopens", env.goals.get(id)!!.completedAt)

        expectValidation(ValidationException.Reason.AMOUNT_NOT_POSITIVE) { env.goals.addContribution(id, -1_000_000, today) }

        env.goals.setCompleted(id, true)
        assertNotNull(env.goals.get(id)!!.completedAt)
    }

    // ---------------- projects

    @Test fun projectSummaryFromLinksAndDedicatedAccounts() = runTest {
        val pid = env.projects.save(ProjectEntity(name = "Renovation", currencyCode = "EGP", budgetMinor = 200_000))
        val personal = env.account("Personal")
        val dedicated = env.accounts.get(env.account("Reno account"))!!.copy(projectId = pid).let { env.accounts.save(it) }
        expense(personal, 50_000, project = pid)
        expense(personal, 7_000) // not in project
        expense(dedicated, 30_000)
        income(dedicated, 100_000)
        val p = env.projects.observeProject(pid).first().single()
        assertEquals(80_000, p.expenseMinor)
        assertEquals(100_000, p.incomeMinor)
        assertEquals(3, p.transactionCount)
        assertEquals(3, env.transactions.observeForProject(pid).first().size)

        // Deleting the project keeps the transactions.
        env.projects.delete(pid)
        assertEquals(4, env.transactions.count())
    }

    // ---------------- schedules

    @Test fun scheduledTransactionsCatchUpPauseAndEnd() = runTest {
        val acc = env.account("Bank")
        val rent = env.category("Rent")
        val id = env.schedules.save(
            ScheduledTransactionEntity(
                kind = ScheduleKind.EXPENSE, accountId = acc, amountMinor = 300_000, categoryId = rent, note = "Rent",
                frequency = Frequency.MONTHLY, startDate = LocalDate.of(2026, 1, 1), nextDate = null, maxOccurrences = 5,
            ),
        )
        assertEquals(LocalDate.of(2026, 1, 1), env.schedules.get(id)!!.nextDate)

        // Today is 2026-03-15: Jan, Feb and Mar are due.
        val (posted, reminders) = env.schedules.processDue()
        assertEquals(3, posted.size)
        assertTrue(reminders.isEmpty())
        assertEquals(-900_000, env.balance(acc))
        assertEquals(LocalDate.of(2026, 4, 1), env.schedules.get(id)!!.nextDate)
        // Running again posts nothing new.
        assertEquals(0, env.schedules.processDue().first.size)

        env.schedules.setPaused(id, true)
        env.clock.date = LocalDate.of(2026, 5, 2)
        assertEquals(0, env.schedules.processDue().first.size)

        env.schedules.setPaused(id, false)
        assertEquals(2, env.schedules.processDue().first.size) // Apr + May, then max 5 reached
        assertNull(env.schedules.get(id)!!.nextDate)
        assertEquals(5, env.transactions.rows(TransactionFilter()).count { it.scheduleId == id })
    }

    @Test fun manualSchedulesOnlyRemindAndSkipWorks() = runTest {
        val acc = env.account("Bank")
        val id = env.schedules.save(
            ScheduledTransactionEntity(kind = ScheduleKind.INCOME, accountId = acc, amountMinor = 1_000, frequency = Frequency.WEEKLY, interval = 2,
                startDate = LocalDate.of(2026, 3, 10), nextDate = null, autoPost = false),
        )
        val (posted, reminders) = env.schedules.processDue()
        assertTrue(posted.isEmpty())
        assertEquals(listOf(id), reminders.map { it.id })
        env.schedules.skipNext(id)
        assertEquals(LocalDate.of(2026, 3, 24), env.schedules.get(id)!!.nextDate)
        assertEquals(LocalDate.of(2026, 3, 24), env.schedules.postNext(id)!!.date)
        assertEquals(1_000, env.balance(acc))
    }

    @Test fun scheduledTransfer() = runTest {
        val a = env.account("A", opening = 10_000)
        val b = env.account("B")
        env.schedules.save(
            ScheduledTransactionEntity(kind = ScheduleKind.TRANSFER, accountId = a, toAccountId = b, amountMinor = 1_000,
                frequency = Frequency.DAILY, startDate = today.minusDays(2), nextDate = null),
        )
        env.schedules.processDue()
        assertEquals(7_000, env.balance(a))
        assertEquals(3_000, env.balance(b))
    }
}
