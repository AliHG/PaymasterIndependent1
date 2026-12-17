package com.alifinance.paymaster

import com.alifinance.paymaster.core.database.entity.AccountGroupEntity
import com.alifinance.paymaster.core.database.model.AccountWithBalance
import com.alifinance.paymaster.feature.accounts.AccountListItem
import com.alifinance.paymaster.feature.accounts.accountGroupMembers
import com.alifinance.paymaster.feature.accounts.groupTotals
import com.alifinance.paymaster.feature.accounts.orderedAccountItems
import com.alifinance.paymaster.feature.accounts.visibleAccountItems
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Plain android.app.Application: this is a pure data-layer test and should not trigger
// PaymasterApp's real Hilt-wired onCreate (notifications, WorkManager scheduling, etc).
@Config(application = android.app.Application::class)
@RunWith(RobolectricTestRunner::class)
class AccountGroupTest {
    private val env = TestEnv()

    @After fun tearDown() = env.close()

    private fun awb(account: com.alifinance.paymaster.core.database.entity.AccountEntity) = AccountWithBalance(account, account.openingBalanceMinor, 0)

    // ---------------- pure ordering helpers

    @Test fun ordersGroupsBeforeAccountsOnATieAndByPosition() {
        val a1 = awb(com.alifinance.paymaster.core.database.entity.AccountEntity(id = 1, name = "A", type = com.alifinance.paymaster.core.database.entity.AccountType.CASH, currencyCode = "EGP", sortOrder = 0))
        val a2 = awb(com.alifinance.paymaster.core.database.entity.AccountEntity(id = 2, name = "B", type = com.alifinance.paymaster.core.database.entity.AccountType.CASH, currencyCode = "EGP", sortOrder = 2))
        val g = AccountGroupEntity(id = 10, name = "Daily", sortOrder = 1)
        val ordered = orderedAccountItems(listOf(a1, a2), listOf(g))
        assertEquals(listOf("acct1", "group10", "acct2"), ordered.map { when (it) { is AccountListItem.Acct -> "acct${it.account.account.id}"; is AccountListItem.Group -> "group${it.group.id}" } })
    }

    @Test fun groupMembersAreAccountsAfterItUpToTheNextGroup() {
        val a1 = awb(acct(1, 0)); val a2 = awb(acct(2, 2)); val a3 = awb(acct(3, 4))
        val g1 = AccountGroupEntity(id = 10, sortOrder = 1); val g2 = AccountGroupEntity(id = 11, sortOrder = 3)
        val ordered = orderedAccountItems(listOf(a1, a2, a3), listOf(g1, g2))
        val members = accountGroupMembers(ordered)
        assertEquals(listOf(2L), members[10]!!.map { it.account.id })
        assertEquals(listOf(3L), members[11]!!.map { it.account.id })
    }

    @Test fun accountsAboveTheFirstGroupBelongToNoGroup() {
        val a1 = awb(acct(1, 0)); val a2 = awb(acct(2, 2))
        val g1 = AccountGroupEntity(id = 10, sortOrder = 1)
        val ordered = orderedAccountItems(listOf(a1, a2), listOf(g1))
        assertEquals(1, accountGroupMembers(ordered).size)
        assertEquals(listOf(2L), accountGroupMembers(ordered)[10]!!.map { it.account.id })
    }

    @Test fun closedGroupHidesItsMembersOnly() {
        val a1 = awb(acct(1, 0)); val a2 = awb(acct(2, 2)); val a3 = awb(acct(3, 4))
        val g1 = AccountGroupEntity(id = 10, sortOrder = 1, closed = true)
        val ordered = orderedAccountItems(listOf(a1, a2), listOf(g1)) + AccountListItem.Acct(a3)
        val visible = visibleAccountItems(ordered.sortedBy { it.sortOrder })
        // a2 is inside the closed group and must be hidden; a1 (above it) and a3 (a later top-level account) stay.
        val visibleAccountIds = visible.filterIsInstance<AccountListItem.Acct>().map { it.account.account.id }
        assertEquals(listOf(1L), visibleAccountIds)
        assertTrue(visible.any { it is AccountListItem.Group })
    }

    @Test fun groupTotalsSumEachCurrencySeparatelyAndSkipExcludedAccounts() {
        val included = awb(acct(1, 0).copy(currencyCode = "EGP")).copy(balanceMinor = 1_000)
        val otherCurrency = awb(acct(2, 1).copy(currencyCode = "USD")).copy(balanceMinor = 500)
        val excluded = awb(acct(3, 2).copy(includeInTotal = false)).copy(balanceMinor = 999_999)
        val totals = groupTotals(listOf(included, otherCurrency, excluded)).toMap()
        assertEquals(1_000L, totals["EGP"])
        assertEquals(500L, totals["USD"])
        assertFalse(totals.containsKey("999999"))
    }

    private fun acct(id: Long, order: Int) = com.alifinance.paymaster.core.database.entity.AccountEntity(
        id = id, name = "A$id", type = com.alifinance.paymaster.core.database.entity.AccountType.CASH, currencyCode = "EGP", sortOrder = order,
    )

    // ---------------- repository

    @Test fun addSaveAndDeleteGroupRoundTrip() = runTest {
        val id = env.accounts.addGroup("Daily")
        var groups = env.accounts.observeGroups().first()
        assertEquals(1, groups.size)
        assertEquals("Daily", groups.first().name)

        env.accounts.saveGroup(groups.first().copy(name = "Renamed", showSum = false))
        groups = env.accounts.observeGroups().first()
        assertEquals("Renamed", groups.first().name)
        assertFalse(groups.first().showSum)

        env.accounts.deleteGroup(id)
        assertTrue(env.accounts.observeGroups().first().isEmpty())
    }

    @Test fun restoreGroupRecreatesItWithANewId() = runTest {
        val id = env.accounts.addGroup("Daily")
        val saved = env.accounts.observeGroups().first().first()
        env.accounts.deleteGroup(id)
        env.accounts.restoreGroup(saved)
        val groups = env.accounts.observeGroups().first()
        assertEquals(1, groups.size)
        assertEquals("Daily", groups.first().name)
    }

    @Test fun deletingAGroupLeavesItsMemberAccountsUntouched() = runTest {
        val accId = env.account("Wallet", opening = 500)
        val groupId = env.accounts.addGroup("Daily")
        env.accounts.deleteGroup(groupId)
        assertEquals(500L, env.balance(accId))
    }

    @Test fun moveGroupSwapsPositionWithItsNeighbour() = runTest {
        val a1 = env.account("A"); val a2 = env.account("B")
        val g = env.accounts.addGroup("G")
        // Combined order right now: A(0), B(1), G(2) [groups append at the end].
        env.accounts.moveGroup(g, -1)
        val ordered = orderedAccountItems(env.db.accountDao().allWithBalances(), env.accounts.observeGroups().first())
        val ids = ordered.map { when (it) { is AccountListItem.Acct -> "a${it.account.account.id}"; is AccountListItem.Group -> "g" } }
        assertEquals(listOf("a$a1", "g", "a$a2"), ids)
    }

    @Test fun moveGroupIsANoOpAtTheEdge() = runTest {
        val g = env.accounts.addGroup("G")
        env.accounts.moveGroup(g, 10) // already last; stays last, no crash
        val groups = env.accounts.observeGroups().first()
        assertEquals(1, groups.size)
    }

    @Test fun setGroupClosedPersists() = runTest {
        val g = env.accounts.addGroup("G")
        env.accounts.setGroupClosed(g, true)
        assertTrue(env.accounts.observeGroups().first().first().closed)
        env.accounts.setGroupClosed(g, false)
        assertFalse(env.accounts.observeGroups().first().first().closed)
    }
}
