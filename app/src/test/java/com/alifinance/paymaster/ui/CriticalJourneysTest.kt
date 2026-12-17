package com.alifinance.paymaster.ui

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.assertTextContains
import com.alifinance.paymaster.core.database.entity.AppSettingEntity
import androidx.compose.ui.test.assertIsSelected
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
        runBlocking {
            db.settingsDao().put(AppSettingEntity("default_currency", "EGP"))
            db.settingsDao().put(AppSettingEntity("onboarded", "true"))
        }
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

    /** Types an amount on the editor's calculator keypad. */
    private fun keypad(text: String) = text.forEach { c ->
        val tag = when (c) { '.' -> "key_dot"; '+' -> "key_op_+"; '=' -> "key_equals"; else -> "key_$c" }
        compose.onNodeWithTag(tag).performClick()
    }

    /** Opens a picker row's bottom sheet, chooses [option] and waits for the sheet to close. */
    private fun pick(selectorTag: String, option: String) {
        compose.onNodeWithTag(selectorTag).performClick()
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        // Same Robolectric quirk for the first touch in a newly opened sheet window.
        compose.onAllNodesWithText(option).onLast().performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        compose.onNodeWithTag(selectorTag).onChild().assertTextContains(option, substring = true)
    }

    private fun openFromDrawer(route: String) {
        waitFor("open_drawer")
        compose.onNodeWithTag("open_drawer").performClick()
        waitFor("nav_$route")
        compose.onNodeWithTag("nav_$route").performClick()
    }

    @Test fun firstRunAddAccountThenExpenseUpdatesDashboard() {
        waitFor("welcome_add_account")
        compose.onNodeWithTag("welcome_add_account").performClick()
        addAccount("Wallet", "1000")

        waitFor("total_balance_EGP")
        waitForText(egp(100_000))

        compose.onNodeWithTag("dashboard_add").performClick()
        waitFor("key_2")
        keypad("250.50")
        compose.onNodeWithTag("note").performTextInput("Coffee beans")
        compose.onNodeWithTag("save").performClick()

        waitForText(egp(74_950))
        compose.waitUntil(10_000) { runBlocking { db.transactionDao().count() } == 1 }
        assertEquals("Coffee beans", runBlocking { db.transactionDao().get(1)!!.note })
        assertEquals(25_050L, runBlocking { db.transactionDao().get(1)!!.amountMinor })
        compose.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("expense_EGP"))
        compose.onNodeWithTag("expense_EGP").assertExists()
    }

    @Test fun invalidAmountShowsErrorAndSavesNothing() {
        waitFor("welcome_add_account")
        compose.onNodeWithTag("welcome_add_account").performClick()
        addAccount("Wallet", "0")
        waitFor("dashboard_add")
        compose.onNodeWithTag("dashboard_add").performClick()
        waitFor("save")
        compose.onNodeWithTag("save").performClick()
        waitFor("form_error")
        assertEquals(0, runBlocking { db.transactionDao().count() })
    }

    @Test fun calculatorResultIsSaved() {
        waitFor("welcome_add_account")
        compose.onNodeWithTag("welcome_add_account").performClick()
        addAccount("Wallet", "100")
        waitFor("dashboard_add")
        compose.onNodeWithTag("dashboard_add").performClick()
        waitFor("key_1")
        keypad("12+3=")
        compose.onNodeWithTag("amount", useUnmergedTree = true).assertTextContains("15", substring = true)
        compose.onNodeWithTag("save").performClick()
        compose.waitUntil(10_000) { runBlocking { db.transactionDao().count() } == 1 }
        assertEquals(1_500L, runBlocking { db.transactionDao().get(1)!!.amountMinor })
    }

    @Test fun transferBetweenAccountsMovesMoney() {
        waitFor("welcome_add_account")
        compose.onNodeWithTag("welcome_add_account").performClick()
        addAccount("Cash", "500")
        openFromDrawer("accounts")
        waitFor("add_account")
        compose.onNodeWithTag("add_account").performClick()
        addAccount("Bank", "0")

        openFromDrawer("transactions")
        waitFor("add_transaction")
        compose.onNodeWithTag("add_transaction").performClick()
        waitFor("mode_TRANSFER")
        compose.onNodeWithTag("mode_TRANSFER").performClick()
        compose.onNodeWithTag("mode_TRANSFER").assertIsSelected()
        keypad("200")
        pick("account_selector", "Cash (EGP)")
        pick("to_account_selector", "Bank (EGP)")
        compose.onNodeWithTag("save").performClick()

        compose.waitUntil(10_000) { runBlocking { db.transactionDao().count() } == 2 }
        val balances = runBlocking { db.accountDao().allWithBalances() }.associate { it.account.name to it.balanceMinor }
        assertEquals(30_000L, balances["Cash"])
        assertEquals(20_000L, balances["Bank"])

        openFromDrawer("accounts")
        waitForText(egp(20_000))
    }

    @Test fun detailScreenDeletesTransaction() {
        waitFor("welcome_add_account")
        compose.onNodeWithTag("welcome_add_account").performClick()
        addAccount("Wallet", "100")
        waitFor("dashboard_add")
        compose.onNodeWithTag("dashboard_add").performClick()
        waitFor("key_5")
        keypad("5")
        compose.onNodeWithTag("save").performClick()
        compose.waitUntil(10_000) { runBlocking { db.transactionDao().count() } == 1 }

        openFromDrawer("transactions")
        waitFor("tx_1")
        // Robolectric can drop the first injected touch after the drawer closes; the row's own
        // click action is the same code path a tap triggers.
        compose.onNodeWithTag("tx_1").performSemanticsAction(SemanticsActions.OnClick)
        waitFor("detail_amount")
        compose.onNodeWithTag("detail_amount").assertTextContains(egp(-500).replace("-", ""), substring = true)
        compose.onNodeWithTag("delete").performClick()
        waitFor("confirm")
        compose.onNodeWithTag("confirm").performClick()
        compose.waitUntil(10_000) { runBlocking { db.transactionDao().count() } == 0 }
        waitFor("add_transaction")
    }
}

@OptIn(ExperimentalTestApi::class)
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, qualifiers = "w411dp-h891dp")
class OnboardingTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var db: AppDatabase

    @Before fun setUp() { hilt.inject() }

    @Test fun firstLaunchShowsOnboardingOnce() {
        compose.waitUntilAtLeastOneExists(hasTestTag("onboarding_next"), 10_000)
        compose.onNodeWithTag("onboarding_skip").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("welcome_add_account"), 10_000)
        compose.waitUntil(10_000) { runBlocking { db.settingsDao().get("onboarded") } == "true" }
    }
}

@OptIn(ExperimentalTestApi::class)
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, qualifiers = "ar-ldrtl-w411dp-h891dp")
class ArabicRtlTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var db: AppDatabase

    @Before fun setUp() {
        hilt.inject()
        runBlocking { db.settingsDao().put(AppSettingEntity("onboarded", "true")) }
    }

    @Test fun drawerAndTitlesAreArabicAndRightToLeft() {
        compose.waitUntilAtLeastOneExists(hasTestTag("open_drawer"), 10_000)
        assertEquals(android.util.LayoutDirection.RTL, compose.activity.window.decorView.layoutDirection)
        compose.onNodeWithTag("open_drawer").performClick()
        compose.waitUntilAtLeastOneExists(hasText("المعاملات المجدولة"), 10_000)
        compose.onNodeWithTag("nav_settings").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("features_card"), 10_000)
    }
}
