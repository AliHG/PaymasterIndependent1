package com.alifinance.paymaster.migration.paymaster

import android.content.Context
import android.net.Uri
import com.alifinance.paymaster.backup.BackupEngine
import com.alifinance.paymaster.backup.BackupManager
import com.alifinance.paymaster.core.database.AppDatabase
import com.alifinance.paymaster.core.database.dao.SettingsDao
import com.alifinance.paymaster.core.database.entity.AppSettingEntity
import com.alifinance.paymaster.data.SettingsRepository
import com.alifinance.paymaster.domain.Clock
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Turns a Paymaster 9.5 backup into a staged restore:
 *  1. copy the chosen file into private storage and extract its database (the original file is only read),
 *  2. import into a brand-new database file, never the live one,
 *  3. carry over this app's own settings so theme, language and currency survive,
 *  4. hand the result to [BackupEngine.stageDatabase] for the usual validation.
 * The user then confirms, and [BackupManager.restore] swaps it in with rollback on failure.
 */
@Singleton
class PaymasterImportManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backupManager: BackupManager,
    private val liveSettings: SettingsDao,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    data class Prepared(val staged: BackupEngine.StagedRestore, val report: PaymasterImportReport)

    suspend fun prepare(uri: Uri): Prepared = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw PaymasterBackupReader.ReadException(PaymasterBackupReader.ReadException.Code.IO_FAILURE, "cannot open source")
        input.use { prepare(it) }
    }

    suspend fun prepare(input: InputStream): Prepared = withContext(Dispatchers.IO) {
        val work = File(context.noBackupFilesDir, "paymaster-import")
        try {
            val source = PaymasterBackupReader().extract(input, work)
            val target = File(work, "converted.db")
            val db = AppDatabase.build(context, target.absolutePath)
            val report = try {
                val r = PaymasterImporter(clock).import(source, db, settings.current().defaultCurrency)
                liveSettings.observeAll().first().forEach { db.settingsDao().put(it) }
                db.settingsDao().put(AppSettingEntity(REPORT_KEY, r.toText()))
                r
            } finally {
                db.close()
            }
            Prepared(backupManager.engine.stageDatabase(target), report)
        } finally {
            work.deleteRecursively()
        }
    }

    suspend fun apply(prepared: Prepared) = backupManager.restore(prepared.staged)

    fun discard(prepared: Prepared) = backupManager.discard(prepared.staged)

    companion object {
        const val REPORT_KEY = "paymaster_import_report"
    }
}
