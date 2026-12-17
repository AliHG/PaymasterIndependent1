package com.alifinance.paymaster.migration.paymaster

/** What was found in the Paymaster database, what was imported, and why anything was left out. */
data class PaymasterImportReport(
    val sourceSchemaVersion: Int,
    val entities: Map<Entity, Count>,
    val notes: Map<Note, Int>,
    /** Accounts whose imported balance equals the balance Paymaster showed, out of all live accounts. */
    val balancesMatched: Int,
    val balancesChecked: Int,
) {
    enum class Entity { ACCOUNTS, CATEGORIES, TRANSACTIONS, TRANSFERS, BUDGETS, GOALS, GOAL_OPERATIONS, PROJECTS, SCHEDULES }

    /** [found] = imported + skipped, always. */
    data class Count(val found: Int, val imported: Int) {
        val skipped: Int get() = found - imported
    }

    enum class Note {
        /** Accounts that belong to other family members in Paymaster's shared mode. */
        SKIPPED_SHARED_ACCOUNTS,
        SKIPPED_TX_ON_SHARED_ACCOUNTS,
        SKIPPED_ZERO_AMOUNT,
        SKIPPED_TRANSFER_SAME_ACCOUNT,
        SKIPPED_UNKNOWN_TYPE,
        /** Accounts deleted in Paymaster but still referenced by history; imported as archived. */
        RESTORED_DELETED_ACCOUNTS,
        /** Categories deleted in Paymaster but still used by history; imported as archived. */
        RESTORED_DELETED_CATEGORIES,
        /** Sign of the amount disagreed with the type; the sign was kept so balances stay correct. */
        TYPE_FOLLOWS_SIGN,
        CATEGORY_KIND_MISMATCH_DROPPED,
        /** Cross-currency transfers without a stored rate; received amount estimated from saved rates. */
        TRANSFER_RATE_ESTIMATED,
        /** Cross-currency transfers with no rate at all; received amount set equal to the amount sent. */
        TRANSFER_RATE_MISSING,
        UNKNOWN_CURRENCY_REPLACED,
        TAGS_KEPT_IN_DESCRIPTION,
        TX_IN_SEVERAL_PROJECTS,
        SKIPPED_TAG_BUDGETS,
        SKIPPED_UNSUPPORTED_BUDGET_PERIOD,
        BUDGET_SUBCATEGORY_WIDENED,
        SKIPPED_FUNDS,
        GOAL_OPERATION_CONVERTED,
        SKIPPED_UNSUPPORTED_SCHEDULE,
        SKIPPED_SCHEDULE_ACCOUNT_MISSING,
        /** Unused categories that belong to other family members. */
        SKIPPED_MEMBER_CATEGORIES,
        /** Icon keys this app has no picture for; kept, and shown with the default look. */
        ICON_WITHOUT_EQUIVALENT,
    }

    fun count(e: Entity): Count = entities[e] ?: Count(0, 0)

    val complete: Boolean get() = balancesMatched == balancesChecked

    /** Plain-text summary stored with the imported data and shown on the Backup screen. */
    fun toText(): String = buildString {
        append("Paymaster 9.5 import (database version ").append(sourceSchemaVersion).append(")\n")
        Entity.entries.forEach { e ->
            val c = count(e)
            if (c.found > 0) append("${e.name.lowercase()}: ${c.imported}/${c.found}").append(if (c.skipped > 0) " (${c.skipped} skipped)" else "").append('\n')
        }
        append("balances matching Paymaster: $balancesMatched/$balancesChecked\n")
        notes.filterValues { it > 0 }.forEach { (n, v) -> append("- ").append(n.name.lowercase()).append(": ").append(v).append('\n') }
    }
}
