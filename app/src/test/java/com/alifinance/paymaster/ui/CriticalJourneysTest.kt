package com.alifinance.paymaster.ui

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.semantics.SemanticsActions
import androidx.room.Room
import com.alifinance.paymaster.MainActivity
import com.alifinance.paymaster.core.common.Money
import com.alifinance.paymaster.core.database.AppDatabase
import com.alifinance.paymaster.di.DatabaseModule
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Replaces the on-disk database with an in-memory one for UI tests. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [DatabaseModule::class])
object TestDatabaseModule {
    @Provides @Singleton
    fun db(@ApplicationContext c: Context): AppDatabase = Room.inMemoryDatabaseBuilder(c, AppDatabase::class.java).build()
    @Provides fun accountDao(db: AppDatabase) = db.accountDao()
    @Provides fun categoryDao(db: AppDatabase) = db.categoryDao()
    @Provides fun transactionDao(db: AppDatabase) = db.transactionDao()
    @Provides fun scheduleDao(db: AppDatabase) = db.scheduleDao()
    @Provides fun budgetDao(db: AppDatabase) = db.budgetDao()
    @Provides fun goalDao(db: AppDatabase) = db.goalDao()
    @Provides fun projectDao(db: AppDatabase) = db.projectDao()
    @Provides fun settingsDao(db: AppDatabase) = db.settingsDao()
}

@OptIn(ExperimentalTestApi::class)
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, qualifiers = "w411dp-h891dp")
class CriticalJourneysTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var db: AppDatabase

    @Before fun setUp() {
        hilt.inject()
        runBlocking { db.settingsDao().put(com.alifinance.paymaster.core.database.entity.AppSettingEntity("default_currency", "EGP")) }
    }

    /** Waits for the node and for navigation transitions to finish. */
    private fun waitFor(tag: String) {
        compose.waitUntilAtLeastOneExists(hasTestTag(tag), 10_000)
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }
    private fun waitForText(text: String) = compose.waitUntilAtLeastOneExists(hasText(text, substring = true), 10_000)
    private fun egp(minor: Long) = Money.format(minor, "EGP")

    private fun addAccount(name: String, opening: String) {
        waitFor("account_name")
        compose.onNodeWithTag("account_name").performTextInput(name)
        compose.onNodeWithTag("opening_balance").performTextInput(opening)
        compose.onNodeWithTag("save").performScrollTo().performClick()
    }

    @Test fun firstRunAddAccountThenExpenseUpdatesDashboard() {
        waitFor("welcome_add_account")
        compose.onNodeWithTag("welcome_add_account").performClick()
        addAccount("Wallet", "1000")

        waitFor("total_balance_EGP")
        waitForText(egp(100_000))

        compose.onNodeWithTag("dashboard_add").performClick()
        waitFor("amount")
        compose.onNodeWithTag("amount").performTextInput("250.50")
        compose.onNodeWithTag("note").performTextInput("Coffee beans")
        compose.onNodeWithTag("save").performScrollTo().performClick()

        waitForText(egp(74_950))
        compose.waitUntil(10_000) { runBlocking { db.transactionDao().count() } == 1 }
        assertEquals("Coffee beans", runBlocking { db.transactionDao().get(1)!!.note })
        compose.onNodeWithTag("expense_EGP").assertExists()
        val stored = runBlocking { db.transactionDao().count() }
        assertEquals(1, stored)
    }

    @Test fun invalidAmountShowsErrorAndSavesNothing() {
        waitFor("welcome_add_account")
        compose.onNodeWithTag("welcome_add_account").performClick()
        addAccount("Wallet", "0")
        waitFor("dashboard_add")
        compose.onNodeWithTag("dashboard_add").performClick()
        waitFor("amount")
        compose.onNodeWithTag("save").performScrollTo().performClick()
        waitFor("form_error")
        assertEquals(0, runBlocking { db.transactionDao().count() })
    }

    @Test fun transferBetweenAccountsMovesMoney() {
        waitFor("welcome_add_account")
        compose.onNodeWithTag("welcome_add_account").performClick()
        addAccount("Cash", "500")
        waitFor("nav_accounts")
        compose.onNodeWithTag("nav_accounts").performClick()
        waitFor("add_account")
        compose.onNodeWithTag("add_account").performClick()
        addAccount("Bank", "0")

        waitFor("nav_transactions")
        compose.onNodeWithTag("nav_transactions").performClick()
        waitFor("add_transaction")
        compose.onNodeWithTag("add_transaction").performClick()
        waitFor("mode_TRANSFER")
        // Robolectric drops injected touches on this M3 segmented button when it is the first control
        // touched on a freshly opened screen; the control's own click action is the same code path.
        compose.onNodeWithTag("mode_TRANSFER").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag("mode_TRANSFER").assertIsSelected()
        compose.onNodeWithTag("amount").performTextInput("200")
        compose.onNodeWithTag("account_selector").performClick()
        compose.onAllNodesWithText("Cash (EGP)").onLast().performClick()
        compose.onNodeWithTag("to_account_selector").performClick()
        compose.onAllNodesWithText("Bank (EGP)").onLast().performClick()
        compose.onNodeWithTag("save").performScrollTo().performClick()

        compose.waitUntil(10_000) { runBlocking { db.transactionDao().count() } == 2 }
        val balances = runBlocking { db.accountDao().allWithBalances() }.associate { it.account.name to it.balanceMinor }
        assertEquals(30_000L, balances["Cash"])
        assertEquals(20_000L, balances["Bank"])

        waitFor("nav_accounts")
        compose.onNodeWithTag("nav_accounts").performClick()
        waitForText(egp(20_000))
    }
}
