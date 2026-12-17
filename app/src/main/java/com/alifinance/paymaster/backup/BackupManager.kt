package com.alifinance.paymaster.backup

import android.content.Context
import android.net.Uri
import com.alifinance.paymaster.BuildConfig
import com.alifinance.paymaster.core.database.AppDatabase
import com.alifinance.paymaster.data.AttachmentStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Android-facing wrapper around [BackupEngine] working with Storage Access Framework URIs. */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
) {
    private val mutex = Mutex()

    val engine: BackupEngine by lazy {
        BackupEngine(
            dbFile = context.getDatabasePath(AppDatabase.NAME),
            attachmentsDir = File(context.filesDir, AttachmentStore.DIR),
            workDir = File(context.noBackupFilesDir, "backup-work"),
            schemaVersion = AppDatabase.VERSION,
            appVersion = BuildConfig.VERSION_NAME,
            requiredTables = AppDatabase.REQUIRED_TABLES,
            withWriteLock = { block -> db.runInTransaction { block() } },
            closeDatabase = { db.close() },
        )
    }

    fun suggestedFileName(): String =
        "paymaster-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + "." + BackupEngine.FILE_EXTENSION

    suspend fun backupTo(uri: Uri): BackupEngine.Manifest = mutex.withLock {
        withContext(Dispatchers.IO) {
            // Make sure the open database is reachable before taking the write lock.
            db.openHelper.writableDatabase
            val out = context.contentResolver.openOutputStream(uri, "wt")
                ?: throw BackupEngine.BackupException(BackupEngine.BackupException.Code.IO_FAILURE, "cannot open destination")
            out.use { engine.createBackup(it) }
        }
    }

    suspend fun stage(uri: Uri): BackupEngine.StagedRestore = mutex.withLock {
        withContext(Dispatchers.IO) {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw BackupEngine.BackupException(BackupEngine.BackupException.Code.IO_FAILURE, "cannot open source")
            input.use { engine.stage(it) }
        }
    }

    /**
     * Swaps in the staged backup. Older schema versions are upgraded by opening the staged copy
     * with Room (running the normal migrations) before the swap. After success the process must
     * restart because the live Room instance has been closed.
     */
    suspend fun restore(staged: BackupEngine.StagedRestore) = mutex.withLock {
        withContext(Dispatchers.IO) {
            engine.restore(
                staged,
                prepare = { file ->
                    val room = AppDatabase.build(context, file.absolutePath)
                    try {
                        room.openHelper.writableDatabase.query("SELECT COUNT(*) FROM accounts").use { it.moveToFirst() }
                    } finally {
                        room.close()
                    }
                },
            )
        }
    }

    fun discard(staged: BackupEngine.StagedRestore) {
        staged.stagingDir.deleteRecursively()
    }
}
