package com.alifinance.paymaster.feature.backup

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alifinance.paymaster.R
import com.alifinance.paymaster.core.ui.LocalSemantic
import com.alifinance.paymaster.migration.paymaster.PaymasterImportReport
import com.alifinance.paymaster.migration.paymaster.PaymasterImportReport.Entity
import com.alifinance.paymaster.migration.paymaster.PaymasterImportReport.Note

@StringRes
private fun entityRes(e: Entity) = when (e) {
    Entity.ACCOUNTS -> R.string.nav_accounts
    Entity.CATEGORIES -> R.string.categories
    Entity.TRANSACTIONS -> R.string.pm_entity_transactions
    Entity.TRANSFERS -> R.string.pm_entity_transfers
    Entity.BUDGETS -> R.string.budgets
    Entity.GOALS -> R.string.goals
    Entity.GOAL_OPERATIONS -> R.string.pm_entity_goal_operations
    Entity.PROJECTS -> R.string.projects
    Entity.SCHEDULES -> R.string.scheduled
}

@StringRes
private fun noteRes(n: Note) = when (n) {
    Note.SKIPPED_SHARED_ACCOUNTS -> R.string.pm_note_shared_accounts
    Note.SKIPPED_TX_ON_SHARED_ACCOUNTS -> R.string.pm_note_tx_shared
    Note.SKIPPED_ZERO_AMOUNT -> R.string.pm_note_zero
    Note.SKIPPED_TRANSFER_SAME_ACCOUNT -> R.string.pm_note_same_account
    Note.SKIPPED_UNKNOWN_TYPE -> R.string.pm_note_unknown_type
    Note.RESTORED_DELETED_ACCOUNTS -> R.string.pm_note_deleted_accounts
    Note.RESTORED_DELETED_CATEGORIES -> R.string.pm_note_deleted_categories
    Note.TYPE_FOLLOWS_SIGN -> R.string.pm_note_sign
    Note.CATEGORY_KIND_MISMATCH_DROPPED -> R.string.pm_note_kind
    Note.TRANSFER_RATE_ESTIMATED -> R.string.pm_note_rate_estimated
    Note.TRANSFER_RATE_MISSING -> R.string.pm_note_rate_missing
    Note.UNKNOWN_CURRENCY_REPLACED -> R.string.pm_note_currency
    Note.TAGS_KEPT_IN_DESCRIPTION -> R.string.pm_note_tags
    Note.TX_IN_SEVERAL_PROJECTS -> R.string.pm_note_projects
    Note.SKIPPED_TAG_BUDGETS -> R.string.pm_note_tag_budgets
    Note.SKIPPED_UNSUPPORTED_BUDGET_PERIOD -> R.string.pm_note_budget_period
    Note.BUDGET_SUBCATEGORY_WIDENED -> R.string.pm_note_budget_sub
    Note.SKIPPED_FUNDS -> R.string.pm_note_funds
    Note.GOAL_OPERATION_CONVERTED -> R.string.pm_note_goal_converted
    Note.SKIPPED_UNSUPPORTED_SCHEDULE -> R.string.pm_note_schedule_rule
    Note.SKIPPED_SCHEDULE_ACCOUNT_MISSING -> R.string.pm_note_schedule_account
    Note.SKIPPED_MEMBER_CATEGORIES -> R.string.pm_note_member_categories
    Note.ICON_WITHOUT_EQUIVALENT -> R.string.pm_note_icon_without_equivalent
}

@Composable
fun PaymasterImportDialog(report: PaymasterImportReport, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val sem = LocalSemantic.current
    AlertDialog(
        onDismissRequest = onCancel,
        icon = { Icon(Icons.Default.Restore, null) },
        title = { Text(stringResource(R.string.pm_confirm_title)) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.pm_confirm_msg))
                Spacer(Modifier.height(12.dp))
                Entity.entries.forEach { e ->
                    val c = report.count(e)
                    if (c.found > 0) Row(Modifier.fillMaxWidth()) {
                        Text(stringResource(entityRes(e)), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text(stringResource(R.string.pm_imported_of, c.imported, c.found), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.pm_balances_match, report.balancesMatched, report.balancesChecked),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (report.complete) sem.income else MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("pm_balances"),
                )
                val notes = report.notes.filterValues { it > 0 }
                if (notes.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.pm_notes_heading), style = MaterialTheme.typography.labelLarge)
                    notes.forEach { (n, v) -> Text("• " + stringResource(noteRes(n), v), style = MaterialTheme.typography.bodySmall) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("confirm_import")) {
                Text(stringResource(R.string.replace_my_data), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}
