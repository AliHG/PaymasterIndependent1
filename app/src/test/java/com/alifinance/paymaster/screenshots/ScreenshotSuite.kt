package com.alifinance.paymaster.screenshots

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.alifinance.paymaster.MainActivity
import com.alifinance.paymaster.core.database.AppDatabase
import com.alifinance.paymaster.core.database.entity.AccountEntity
import com.alifinance.paymaster.core.database.entity.AccountType
import com.alifinance.paymaster.core.database.entity.AppSettingEntity
import com.alifinance.paymaster.core.database.entity.BudgetEntity
import com.alifinance.paymaster.core.database.entity.BudgetPeriod
import com.alifinance.paymaster.core.database.entity.CategoryKind
import com.alifinance.paymaster.core.database.entity.Frequency
import com.alifinance.paymaster.core.database.entity.GoalEntity
import com.alifinance.paymaster.core.database.entity.ProjectEntity
import com.alifinance.paymaster.core.database.entity.ScheduleKind
import com.alifinance.paymaster.core.database.entity.ScheduledTransactionEntity
import com.alifinance.paymaster.core.database.entity.TransactionType
import com.alifinance.paymaster.data.AccountRepository
import com.alifinance.paymaster.data.AppInitializer
import com.alifinance.paymaster.data.BudgetRepository
import com.alifinance.paymaster.data.CategoryRepository
import com.alifinance.paymaster.data.GoalRepository
import com.alifinance.paymaster.data.ProjectRepository
import com.alifinance.paymaster.data.ScheduleRepository
import com.alifinance.paymaster.data.TransactionDraft
import com.alifinance.paymaster.data.TransactionRepository
import com.alifinance.paymaster.data.TransferDraft
import com.alifinance.paymaster.navigation.Routes
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.io.File
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every screen with synthetic data and writes PNGs to build/screenshots/<variant>.
 * Runs only with -Pscreenshots=true, since it is slow and produces files rather than assertions.
 */
@OptIn(ExperimentalTestApi::class)
abstract class ScreenshotSuiteBase(private val variant: String, private val theme: String) {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Inject lateinit var db: AppDatabase
    @Inject lateinit var init: AppInitializer
    @Inject lateinit var accounts: AccountRepository
    @Inject lateinit var categories: CategoryRepository
    @Inject lateinit var transactions: TransactionRepository
    @Inject lateinit var schedules: ScheduleRepository
    @Inject lateinit var budgets: BudgetRepository
    @Inject lateinit var goals: GoalRepository
    @Inject lateinit var projects: ProjectRepository

    private val out by lazy { File(System.getProperty("user.dir"), "build/screenshots/$variant").apply { mkdirs() } }

    @Before fun setUp() {
        assumeTrue(System.getProperty("pm.screenshots").orEmpty().isNotEmpty())
        hilt.inject()
    }

    private fun put(k: String, v: String) = runBlocking { db.settingsDao().put(AppSettingEntity(k, v)) }

    private data class Seed(val wallet: Long, val bank: Long, val expenseTx: Long, val transferTx: Long, val food: Long, val budget: Long, val goal: Long, val project: Long, val schedule: Long)

    /** Synthetic data, dated relative to today so the dashboard and charts have content. */
    private fun seed(): Seed = runBlocking {
        init.initialize()
        put("default_currency", "EGP")
        val today = LocalDate.now()
        val cats = categories.observeCategories().first()
        fun cat(kind: CategoryKind, i: Int) = cats.filter { it.kind == kind }[i].id
        val food = cat(CategoryKind.EXPENSE, 0)
        val exp = cats.filter { it.kind == CategoryKind.EXPENSE }.map { it.id }
        val salary = cat(CategoryKind.INCOME, 0)
        val wallet = accounts.save(AccountEntity(name = "Wallet", type = AccountType.CASH, currencyCode = "EGP", openingBalanceMinor = 250_000, color = 0xFF1BA19C.toInt()))
        val bank = accounts.save(AccountEntity(name = "Main bank", type = AccountType.BANK, currencyCode = "EGP", openingBalanceMinor = 4_800_000, color = 0xFF395CAA.toInt(), icon = "IC_BANK_3"))
        accounts.save(AccountEntity(name = "Credit card", type = AccountType.CREDIT, currencyCode = "EGP", creditLimitMinor = 2_000_000, color = 0xFFB10060.toInt()))
        val usd = accounts.save(AccountEntity(name = "Dollar savings", type = AccountType.SAVINGS, currencyCode = "USD", openingBalanceMinor = 120_000, color = 0xFFC58920.toInt()))
        val project = projects.save(ProjectEntity(name = "Kitchen renovation", currencyCode = "EGP", budgetMinor = 3_000_000, startDate = today.minusDays(40)))
        var firstExpense = 0L
        val notes = listOf("Weekly groceries", "Lunch with team", "Taxi to office", "Electricity bill", "Pharmacy", "Cinema", "New shoes", "Fuel")
        for (d in 0 until 38) {
            val date = today.minusDays(d.toLong())
            val n = (d * 7 + 3) % 11
            if (d % 2 == 0 || d < 4) {
                val id = transactions.save(
                    TransactionDraft(
                        type = TransactionType.EXPENSE, accountId = if (d % 3 == 0) bank else wallet,
                        amountMinor = (n + 1) * 4_250L + d * 130L, categoryId = exp[(d + n) % exp.size],
                        date = date, note = notes[d % notes.size], projectId = if (d % 9 == 4) project else null,
                    ),
                )
                if (firstExpense == 0L) firstExpense = id
            }
            if (d % 15 == 1) transactions.save(TransactionDraft(type = TransactionType.INCOME, accountId = bank, amountMinor = 3_200_000, categoryId = salary, date = date, note = "Salary"))
        }
        val tid = transactions.saveTransfer(TransferDraft(0, bank, wallet, 150_000, 150_000, today.minusDays(1), "Cash withdrawal"))
        transactions.saveTransfer(TransferDraft(0, bank, usd, 490_000, 10_000, today.minusDays(6), "Savings"))
        val budget = budgets.save(BudgetEntity(name = "Monthly spending", amountMinor = 1_500_000, currencyCode = "EGP", period = BudgetPeriod.MONTHLY, startDate = today.withDayOfMonth(1)), emptyList())
        budgets.save(BudgetEntity(name = "Eating out", amountMinor = 300_000, currencyCode = "EGP", period = BudgetPeriod.MONTHLY, startDate = today.withDayOfMonth(1)), listOf(food))
        val goal = goals.save(GoalEntity(name = "Summer trip", targetMinor = 4_000_000, currencyCode = "EGP", targetDate = today.plusMonths(6), color = 0xFF8962A8.toInt()))
        goals.addContribution(goal, 1_250_000, today.minusDays(20))
        goals.addContribution(goal, 500_000, today.minusDays(3))
        val schedule = schedules.save(
            ScheduledTransactionEntity(
                kind = ScheduleKind.EXPENSE, accountId = bank, amountMinor = 850_000, categoryId = exp[1], note = "Rent",
                frequency = Frequency.MONTHLY, startDate = today.plusDays(5), nextDate = today.plusDays(5),
            ),
        )
        schedules.save(
            ScheduledTransactionEntity(
                kind = ScheduleKind.INCOME, accountId = bank, amountMinor = 3_200_000, categoryId = salary, note = "Salary",
                frequency = Frequency.MONTHLY, startDate = today.plusDays(12), nextDate = today.plusDays(12),
            ),
        )
        Seed(wallet, bank, firstExpense, transactions.outLegId(tid), food, budget, goal, project, schedule)
    }

    private fun shot(name: String, route: String?, action: (() -> Unit)? = null) {
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        if (route != null) intent.putExtra(MainActivity.EXTRA_ROUTE, route)
        ActivityScenario.launch<MainActivity>(intent).use { sc ->
            settle()
            if (action != null) { action(); settle() }
            sc.onActivity { capture(it.window.decorView, File(out, "$name.png")) }
        }
    }

    /** Lets database work on background threads finish and the UI catch up; waitForIdle alone does not wait for them. */
    private fun settle() {
        repeat(10) {
            compose.mainClock.advanceTimeBy(300)
            compose.waitForIdle()
            Thread.sleep(80)
        }
        compose.waitForIdle()
    }

    /** Draws the activity window and any dialog or sheet windows above it. */
    private fun capture(decor: View, file: File) {
        val bmp = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val roots = runCatching {
            val wmg = Class.forName("android.view.WindowManagerGlobal")
            val inst = wmg.getMethod("getInstance").invoke(null)
            val f = wmg.getDeclaredField("mViews").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            (f.get(inst) as List<View>).toList()
        }.getOrDefault(listOf(decor))
        val start = roots.indexOf(decor).coerceAtLeast(0)
        for (v in roots.drop(start)) {
            if (v.width == 0 || v.height == 0) continue
            if (v !== decor) canvas.drawARGB(0x66, 0, 0, 0)
            // Robolectric reports dialog windows at 0,0; centre smaller ones as the platform would.
            val x = (decor.width - v.width) / 2f
            val y = if (v.height < decor.height * 0.9f) (decor.height - v.height) / 2f else 0f
            canvas.save(); canvas.translate(x, y); v.draw(canvas); canvas.restore()
        }
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun renderAllScreens() {
        put("theme", theme)
        put("onboarded", "false")
        shot("00_onboarding", null)
        put("onboarded", "true")
        shot("01_dashboard_empty", null)
        val s = seed()
        shot("02_dashboard", null)
        shot("03_drawer", null) { compose.onNodeWithTag("open_drawer").performClick() }
        shot("04_accounts", Routes.ACCOUNTS)
        shot("05_account_detail", Routes.account(s.bank))
        shot("06_account_edit", Routes.accountEdit(s.wallet))
        shot("07_transactions", Routes.TRANSACTIONS)
        shot("08_transactions_sort", Routes.TRANSACTIONS) { compose.onNodeWithTag("sort").performClick() }
        shot("09_transactions_filters", Routes.TRANSACTIONS) { compose.onNodeWithTag("filters").performClick() }
        shot("10_transaction_detail", Routes.transaction(s.expenseTx))
        shot("11_transfer_detail", Routes.transaction(s.transferTx))
        shot("12_transaction_new", Routes.txEdit())
        shot("13_transaction_edit", Routes.txEdit(s.expenseTx))
        shot("14_category_picker", Routes.txEdit()) { compose.onNodeWithTag("category_selector").performClick() }
        shot("15_account_picker", Routes.txEdit()) { compose.onNodeWithTag("account_selector").performClick() }
        shot("16_transfer_new", Routes.txEdit(type = "TRANSFER"))
        shot("17_schedules", Routes.SCHEDULES)
        shot("18_schedule_edit", Routes.scheduleEdit(s.schedule))
        shot("19_budgets", Routes.BUDGETS)
        shot("20_budget_detail", Routes.budget(s.budget))
        shot("21_budget_edit", Routes.budgetEdit(s.budget))
        shot("22_charts", Routes.REPORTS)
        shot("23_categories", Routes.CATEGORIES)
        shot("24_category_detail", Routes.category(s.food))
        shot("25_projects", Routes.PROJECTS)
        shot("26_project_detail", Routes.project(s.project))
        shot("27_project_edit", Routes.projectEdit(s.project))
        shot("28_goals", Routes.GOALS)
        shot("29_goal_detail", Routes.goal(s.goal))
        shot("30_goal_edit", Routes.goalEdit(s.goal))
        shot("31_backup", Routes.BACKUP)
        shot("32_settings", Routes.SETTINGS)
        shot("33_delete_dialog", Routes.transaction(s.expenseTx)) { compose.onNodeWithTag("delete").performClick() }
        shot("34_search_empty", Routes.TRANSACTIONS) {
            compose.waitUntilAtLeastOneExists(hasTestTag("search"), 5_000)
            compose.onNodeWithTag("search").performClick()
        }
    }
}

private const val SIZE = "w411dp-h891dp-xxhdpi"

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = HiltTestApplication::class, qualifiers = "en-$SIZE", sdk = [34])
class ScreenshotsLightEn : ScreenshotSuiteBase("light-en", "LIGHT")

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = HiltTestApplication::class, qualifiers = "en-$SIZE", sdk = [34])
class ScreenshotsDarkEn : ScreenshotSuiteBase("dark-en", "DARK")

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = HiltTestApplication::class, qualifiers = "ar-ldrtl-$SIZE", sdk = [34])
class ScreenshotsLightAr : ScreenshotSuiteBase("light-ar", "LIGHT")
