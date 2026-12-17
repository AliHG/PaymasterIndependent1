package com.alifinance.paymaster.feature.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.alifinance.paymaster.R
import com.alifinance.paymaster.core.ui.PmGlyph
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import com.alifinance.paymaster.core.ui.LocalPm
import com.alifinance.paymaster.core.ui.PmButton
import com.alifinance.paymaster.core.ui.PmCard
import com.alifinance.paymaster.core.ui.PmOutlineButton
import com.alifinance.paymaster.backup.BackupEngine
import com.alifinance.paymaster.backup.BackupEngine.BackupException.Code
import com.alifinance.paymaster.backup.BackupManager
import com.alifinance.paymaster.core.ui.AppScaffold
import com.alifinance.paymaster.core.ui.LocalSemantic
import com.alifinance.paymaster.core.ui.SectionCard
import com.alifinance.paymaster.data.CsvExporter
import com.alifinance.paymaster.data.SettingsRepository
import com.alifinance.paymaster.data.LegacyStarterImporter
import com.alifinance.paymaster.data.TransactionFilter
import com.alifinance.paymaster.data.TransactionRepository
import com.alifinance.paymaster.migration.paymaster.PaymasterBackupReader
import com.alifinance.paymaster.migration.paymaster.PaymasterImportManager
import com.alifinance.paymaster.migration.paymaster.PaymasterImporter
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface BackupUi {
    data object Idle : BackupUi
    data object Working : BackupUi
    data class Success(val message: String) : BackupUi
    data class Failure(val message: String) : BackupUi
    data class ConfirmRestore(val staged: BackupEngine.StagedRestore) : BackupUi
    data object Restored : BackupUi
    data class ConfirmImport(val prepared: PaymasterImportManager.Prepared) : BackupUi
}

@HiltViewModel
class BackupViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val manager: BackupManager,
    private val transactions: TransactionRepository,
    private val settings: SettingsRepository,
    private val paymasterImport: PaymasterImportManager,
) : ViewModel() {
    var ui by mutableStateOf<BackupUi>(BackupUi.Idle); private set
    var legacyReport by mutableStateOf<String?>(null); private set
    var paymasterReport by mutableStateOf<String?>(null); private set

    init {
        viewModelScope.launch {
            legacyReport = settings.getRaw(LegacyStarterImporter.REPORT_KEY)
            paymasterReport = settings.getRaw(PaymasterImportManager.REPORT_KEY)
        }
    }

    fun pickPaymaster(uri: Uri) = run {
        ui = BackupUi.Working
        viewModelScope.launch {
            ui = runCatching { paymasterImport.prepare(uri) }.fold({ BackupUi.ConfirmImport(it) }, { BackupUi.Failure(importErrorText(it)) })
        }
    }

    fun cancelImport() {
        (ui as? BackupUi.ConfirmImport)?.let { paymasterImport.discard(it.prepared) }
        ui = BackupUi.Idle
    }

    fun confirmImport() {
        val prepared = (ui as? BackupUi.ConfirmImport)?.prepared ?: return
        ui = BackupUi.Working
        viewModelScope.launch {
            ui = runCatching { paymasterImport.apply(prepared) }.fold({ BackupUi.Restored }, { BackupUi.Failure(errorText(it)) })
        }
    }

    private fun importErrorText(t: Throwable): String {
        val res = when ((t as? PaymasterBackupReader.ReadException)?.code) {
            PaymasterBackupReader.ReadException.Code.NOT_PAYMASTER_BACKUP, PaymasterBackupReader.ReadException.Code.NO_DATABASE_IN_BACKUP -> R.string.pm_err_not_backup
            PaymasterBackupReader.ReadException.Code.CANNOT_DECRYPT -> R.string.pm_err_decrypt
            PaymasterBackupReader.ReadException.Code.TOO_LARGE -> R.string.backup_err_too_large
            PaymasterBackupReader.ReadException.Code.IO_FAILURE -> R.string.backup_err_io
            null -> if (t is PaymasterImporter.UnsupportedSourceException || t is android.database.sqlite.SQLiteException) R.string.pm_err_not_backup else return errorText(t)
        }
        return context.getString(res)
    }

    fun fileName() = manager.suggestedFileName()

    fun backup(uri: Uri) = run {
        ui = BackupUi.Working
        viewModelScope.launch {
            ui = runCatching { manager.backupTo(uri) }.fold(
                { m -> BackupUi.Success(context.getString(R.string.backup_done, m.counts["transactions"] ?: 0, m.counts["accounts"] ?: 0)) },
                { BackupUi.Failure(errorText(it)) },
            )
        }
    }

    fun pickRestore(uri: Uri) = run {
        ui = BackupUi.Working
        viewModelScope.launch {
            ui = runCatching { manager.stage(uri) }.fold({ BackupUi.ConfirmRestore(it) }, { BackupUi.Failure(errorText(it)) })
        }
    }

    fun cancelRestore() {
        (ui as? BackupUi.ConfirmRestore)?.let { manager.discard(it.staged) }
        ui = BackupUi.Idle
    }

    fun confirmRestore() {
        val staged = (ui as? BackupUi.ConfirmRestore)?.staged ?: return
        ui = BackupUi.Working
        viewModelScope.launch {
            ui = runCatching { manager.restore(staged) }.fold({ BackupUi.Restored }, { BackupUi.Failure(errorText(it)) })
        }
    }

    fun exportCsv(uri: Uri) = run {
        ui = BackupUi.Working
        viewModelScope.launch {
            ui = runCatching {
                val rows = transactions.rows(TransactionFilter())
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter(Charsets.UTF_8).use { CsvExporter.writeTransactions(rows, it) }
                }
                rows.size
            }.fold({ BackupUi.Success(context.getString(R.string.export_done, it)) }, { BackupUi.Failure(context.getString(R.string.export_failed, it.message ?: "")) })
        }
    }

    fun dismiss() { ui = BackupUi.Idle }

    private fun errorText(t: Throwable): String {
        val code = (t as? BackupEngine.BackupException)?.code
        val res = when (code) {
            Code.NOT_A_BACKUP -> R.string.backup_err_not_backup
            Code.UNSUPPORTED_FORMAT_VERSION -> R.string.backup_err_format
            Code.NEWER_SCHEMA -> R.string.backup_err_newer
            Code.CHECKSUM_MISMATCH -> R.string.backup_err_checksum
            Code.CORRUPT_DATABASE, Code.MISSING_TABLES, Code.FOREIGN_KEY_VIOLATION -> R.string.backup_err_corrupt
            Code.UNSAFE_ENTRY -> R.string.backup_err_unsafe
            Code.TOO_LARGE -> R.string.backup_err_too_large
            Code.RESTORE_FAILED_ROLLED_BACK -> R.string.backup_err_rolled_back
            Code.IO_FAILURE, null -> R.string.backup_err_io
        }
        return context.getString(res)
    }

    /** Restarts the app so every component reopens the restored database. */
    fun restartApp() {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        exitProcess(0)
    }
}

@Composable
fun BackupScreen(nav: NavController, vm: BackupViewModel = hiltViewModel()) {
    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupEngine.MIME_TYPE)) { uri -> uri?.let(vm::backup) }
    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::pickRestore) }
    val paymasterDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::pickPaymaster) }
    val csvDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> uri?.let(vm::exportCsv) }
    val sem = LocalSemantic.current
    val working = vm.ui is BackupUi.Working

    AppScaffold(title = stringResource(R.string.nav_data), onBack = { nav.popBackStack() }) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 8.dp).verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SectionCard(title = stringResource(R.string.create_backup)) {
                Text(stringResource(R.string.create_backup_desc))
                Spacer(Modifier.height(8.dp))
                PmButton(onClick = { createDoc.launch(vm.fileName()) }, enabled = !working, modifier = Modifier.testTag("create_backup")) {
                    Icon(Icons.Default.Backup, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.create_backup))
                }
            }
            SectionCard(title = stringResource(R.string.restore_backup)) {
                Text(stringResource(R.string.restore_backup_desc))
                Spacer(Modifier.height(8.dp))
                PmOutlineButton(onClick = { openDoc.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }, enabled = !working) {
                    Icon(Icons.Default.Restore, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.restore_backup))
                }
            }
            SectionCard(title = stringResource(R.string.pm_import_title)) {
                Text(stringResource(R.string.pm_import_desc))
                Spacer(Modifier.height(8.dp))
                PmOutlineButton(onClick = { paymasterDoc.launch(arrayOf("*/*")) }, enabled = !working, modifier = Modifier.testTag("import_paymaster")) {
                    Icon(Icons.Default.Restore, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.pm_import_button))
                }
            }
            SectionCard(title = stringResource(R.string.data_export)) {
                Text(stringResource(R.string.data_export_desc))
                Spacer(Modifier.height(8.dp))
                PmOutlineButton(onClick = { csvDoc.launch("paymaster-transactions.csv") }, enabled = !working) {
                    Icon(PmGlyph.Export, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.export_csv))
                }
            }
            vm.paymasterReport?.let { report ->
                SectionCard(title = stringResource(R.string.pm_import_report)) { Text(report, style = MaterialTheme.typography.bodySmall) }
            }
            vm.legacyReport?.let { report ->
                SectionCard(title = stringResource(R.string.legacy_import_report)) { Text(report, style = MaterialTheme.typography.bodySmall) }
            }
            when (val s = vm.ui) {
                BackupUi.Working -> CircularProgressIndicator(Modifier.padding(16.dp), color = Color.White)
                is BackupUi.Success -> StatusLine(Icons.Default.CheckCircle, s.message, LocalPm.current.income)
                is BackupUi.Failure -> StatusLine(Icons.Default.ErrorOutline, s.message, LocalPm.current.delete)
                else -> Unit
            }
        }
    }

    when (val s = vm.ui) {
        is BackupUi.ConfirmRestore -> {
            val m = s.staged.manifest
            val created = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(m.createdAt))
            AlertDialog(
                onDismissRequest = vm::cancelRestore,
                icon = { Icon(Icons.Default.Restore, null) },
                title = { Text(stringResource(R.string.confirm_restore_title)) },
                text = {
                    Column {
                        Text(stringResource(R.string.confirm_restore_msg))
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.backup_created_at, created), style = MaterialTheme.typography.bodySmall)
                        Text(
                            stringResource(
                                R.string.backup_contents,
                                m.counts["accounts"] ?: 0, m.counts["transactions"] ?: 0, m.counts["budgets"] ?: 0,
                                m.counts["goals"] ?: 0, m.counts["projects"] ?: 0, m.attachments.size,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = vm::confirmRestore, modifier = Modifier.testTag("confirm_restore")) {
                        Text(stringResource(R.string.replace_my_data), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = { TextButton(onClick = vm::cancelRestore) { Text(stringResource(R.string.cancel)) } },
            )
        }
        is BackupUi.ConfirmImport -> PaymasterImportDialog(s.prepared.report, onConfirm = vm::confirmImport, onCancel = vm::cancelImport)
        BackupUi.Restored -> AlertDialog(
            onDismissRequest = {},
            icon = { Icon(Icons.Default.CheckCircle, null) },
            title = { Text(stringResource(R.string.restore_done_title)) },
            text = { Text(stringResource(R.string.restore_done_msg)) },
            confirmButton = { TextButton(onClick = vm::restartApp) { Text(stringResource(R.string.restart)) } },
        )
        else -> Unit
    }
}

@Composable
private fun StatusLine(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, color: androidx.compose.ui.graphics.Color) {
    PmCard(Modifier.padding(top = 8.dp)) {
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(12.dp)) {
            Icon(icon, null, tint = color); Spacer(Modifier.width(8.dp)); Text(text, color = color, modifier = Modifier.testTag("backup_status"))
        }
    }
}

