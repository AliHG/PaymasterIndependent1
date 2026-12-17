package com.alifinance.paymaster.feature.accounts

import com.alifinance.paymaster.core.database.entity.AccountGroupEntity
import com.alifinance.paymaster.core.database.model.AccountWithBalance

/**
 * Accounts and groups share one ordered list. A group's members are the accounts that follow it,
 * up to the next group (or the end of the list); accounts above the first group belong to none.
 * Pure data shaping only — no DB access here, so it's trivial to unit test.
 */
sealed interface AccountListItem {
    val sortOrder: Int

    data class Acct(val account: AccountWithBalance) : AccountListItem {
        override val sortOrder get() = account.account.sortOrder
    }

    data class Group(val group: AccountGroupEntity) : AccountListItem {
        override val sortOrder get() = group.sortOrder
    }
}

/** Position first, then groups before accounts on a tie, so two items can never swap order by chance. */
fun orderedAccountItems(accounts: List<AccountWithBalance>, groups: List<AccountGroupEntity>): List<AccountListItem> =
    (groups.map { AccountListItem.Group(it) } + accounts.map { AccountListItem.Acct(it) }).sortedWith(
        compareBy<AccountListItem> { it.sortOrder }.thenBy { it !is AccountListItem.Group },
    )

/** The accounts belonging to each group, keyed by group id. */
fun accountGroupMembers(items: List<AccountListItem>): Map<Long, List<AccountWithBalance>> {
    val groups = LinkedHashMap<Long, MutableList<AccountWithBalance>>()
    var current: MutableList<AccountWithBalance>? = null
    for (item in items) {
        when (item) {
            is AccountListItem.Group -> current = mutableListOf<AccountWithBalance>().also { groups[item.group.id] = it }
            is AccountListItem.Acct -> current?.add(item.account)
        }
    }
    return groups
}

/** The list as shown: accounts under a closed group are left out. */
fun visibleAccountItems(items: List<AccountListItem>): List<AccountListItem> {
    var hiding = false
    return items.filter { item ->
        when (item) {
            is AccountListItem.Group -> { hiding = item.group.closed; true }
            is AccountListItem.Acct -> !hiding
        }
    }
}

/** A group's balances, one entry per currency present among its members (no cross-currency conversion). */
fun groupTotals(members: List<AccountWithBalance>): List<Pair<String, Long>> =
    members.filter { it.account.includeInTotal && !it.account.archived }
        .groupBy { it.account.currencyCode }
        .map { (currency, items) -> currency to items.sumOf { it.balanceMinor } }
        .sortedBy { it.first }
