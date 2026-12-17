package com.alifinance.paymaster.backup

import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject

/**
 * Backup file layout (a ZIP with the extension .pmbackup):
 *
 *   manifest.json       format id, format version, schema version, checksums, record counts
 *   database.sqlite     a consistent, self-contained SQLite file (no WAL)
 *   attachments/<name>  copies of attachment files
 *
 * Restore is staged: the incoming file is extracted and fully validated in a work directory.
 * Only then is the live database closed and swapped in by rename. The previous database and
 * attachments are moved aside first and put back automatically if anything fails.
 */
class BackupEngine(
    private val dbFile: File,
    private val attachmentsDir: File,
    private val workDir: File,
    private val schemaVersion: Int,
    private val appVersion: String,
    private val requiredTables: List<String>,
    /** Runs [block] while holding the database write lock so nothing changes mid-copy. */
    private val withWriteLock: (block: () -> Unit) -> Unit,
    /** Closes every open connection to the live database before the swap. */
    private val closeDatabase: () -> Unit,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {

    class BackupException(val code: Code, message: String? = null, cause: Throwable? = null) :
        Exception(message ?: code.name, cause) {
        enum class Code {
            NOT_A_BACKUP, UNSUPPORTED_FORMAT_VERSION, NEWER_SCHEMA, CHECKSUM_MISMATCH, CORRUPT_DATABASE,
            MISSING_TABLES, FOREIGN_KEY_VIOLATION, UNSAFE_ENTRY, TOO_LARGE, IO_FAILURE, RESTORE_FAILED_ROLLED_BACK,
        }
    }

    data class Manifest(
        val formatVersion: Int,
        val schemaVersion: Int,
        val appVersion: String,
        val createdAt: Long,
        val databaseSha256: String,
        val counts: Map<String, Long>,
        val attachments: List<AttachmentInfo>,
    )

    data class AttachmentInfo(val name: String, val size: Long, val sha256: String)

    /** Result of a successful validation; pass to [restore] after the user confirms. */
    data class StagedRestore(val manifest: Manifest, val stagingDir: File) {
        val database: File get() = File(stagingDir, DB_ENTRY)
        val attachments: File get() = File(stagingDir, ATTACHMENTS_DIR)
    }

    // ---------------------------------------------------------------- backup

    fun createBackup(out: OutputStream): Manifest {
        val dir = freshDir("create")
        try {
            val snapshot = File(dir, "snapshot.sqlite")
            val snapshotWal = File(dir, "snapshot.sqlite-wal")
            withWriteLock {
                dbFile.copyTo(snapshot, overwrite = true)
                val wal = File(dbFile.path + "-wal")
                if (wal.exists() && wal.length() > 0) wal.copyTo(snapshotWal, overwrite = true)
            }
            foldWal(snapshot)
            val check = validateDatabase(snapshot)
            val dbHash = sha256(snapshot)

            val attachmentFiles = attachmentsDir.listFiles()?.filter { it.isFile && isSafeName(it.name) }.orEmpty()
            val infos = attachmentFiles.map { AttachmentInfo(it.name, it.length(), sha256(it)) }
            val manifest = Manifest(FORMAT_VERSION, check.userVersion, appVersion, nowMillis(), dbHash, check.counts, infos)

            ZipOutputStream(out.buffered()).use { zip ->
                zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
                zip.write(manifestToJson(manifest).toString(2).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                zip.putNextEntry(ZipEntry(DB_ENTRY))
                snapshot.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                for (f in attachmentFiles) {
                    zip.putNextEntry(ZipEntry("$ATTACHMENTS_DIR/${f.name}"))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            return manifest
        } finally {
            dir.deleteRecursively()
        }
    }

    // ---------------------------------------------------------------- validate

    /** Copies [input] to private storage, extracts it and validates everything. Never touches live data. */
    fun stage(input: InputStream): StagedRestore {
        val dir = freshDir("staging")
        try {
            val zipFile = File(dir, "incoming.zip")
            copyLimited(input, zipFile, MAX_BACKUP_BYTES)
            if (!looksLikeZip(zipFile)) throw BackupException(BackupException.Code.NOT_A_BACKUP)

            val manifest = ZipFile(zipFile).use { zip ->
                for (e in zip.entries()) {
                    if (!isAllowedEntry(e.name)) throw BackupException(BackupException.Code.UNSAFE_ENTRY, e.name)
                }
                val mEntry = zip.getEntry(MANIFEST_ENTRY) ?: throw BackupException(BackupException.Code.NOT_A_BACKUP)
                val json = zip.getInputStream(mEntry).use { String(it.readBytes(), Charsets.UTF_8) }
                val manifest = runCatching { manifestFromJson(JSONObject(json)) }
                    .getOrElse { throw BackupException(BackupException.Code.NOT_A_BACKUP, cause = it) }
                if (manifest.formatVersion > FORMAT_VERSION || manifest.formatVersion < 1) {
                    throw BackupException(BackupException.Code.UNSUPPORTED_FORMAT_VERSION)
                }
                if (manifest.schemaVersion > schemaVersion) throw BackupException(BackupException.Code.NEWER_SCHEMA)

                val dbEntry = zip.getEntry(DB_ENTRY) ?: throw BackupException(BackupException.Code.NOT_A_BACKUP)
                val staged = File(dir, DB_ENTRY)
                zip.getInputStream(dbEntry).use { copyLimited(it, staged, MAX_BACKUP_BYTES) }
                if (sha256(staged) != manifest.databaseSha256) throw BackupException(BackupException.Code.CHECKSUM_MISMATCH)

                val attDir = File(dir, ATTACHMENTS_DIR).apply { mkdirs() }
                for (info in manifest.attachments) {
                    val entry = zip.getEntry("$ATTACHMENTS_DIR/${info.name}")
                        ?: throw BackupException(BackupException.Code.CHECKSUM_MISMATCH, info.name)
                    val target = File(attDir, info.name)
                    zip.getInputStream(entry).use { copyLimited(it, target, MAX_BACKUP_BYTES) }
                    if (target.length() != info.size || sha256(target) != info.sha256) {
                        throw BackupException(BackupException.Code.CHECKSUM_MISMATCH, info.name)
                    }
                }
                manifest
            }
            zipFile.delete()

            val check = validateDatabase(File(dir, DB_ENTRY))
            if (check.userVersion != manifest.schemaVersion) throw BackupException(BackupException.Code.CORRUPT_DATABASE, "user_version")
            return StagedRestore(manifest.copy(counts = check.counts), dir)
        } catch (e: BackupException) {
            dir.deleteRecursively(); throw e
        } catch (e: Exception) {
            dir.deleteRecursively(); throw BackupException(BackupException.Code.IO_FAILURE, e.message, e)
        }
    }

    /**
     * Stages a database built outside a .pmbackup file (for example by an importer) so it goes
     * through the same validation, confirmation, swap and rollback as a normal restore.
     * The staged copy has no attachments.
     */
    fun stageDatabase(database: File): StagedRestore {
        val dir = freshDir("staging")
        try {
            val staged = File(dir, DB_ENTRY)
            database.copyTo(staged, overwrite = true)
            File(database.path + "-wal").takeIf { it.exists() }?.copyTo(File(staged.path + "-wal"), overwrite = true)
            foldWal(staged)
            File(dir, ATTACHMENTS_DIR).mkdirs()
            val check = validateDatabase(staged)
            if (check.userVersion > schemaVersion) throw BackupException(BackupException.Code.NEWER_SCHEMA)
            val manifest = Manifest(FORMAT_VERSION, check.userVersion, appVersion, nowMillis(), sha256(staged), check.counts, emptyList())
            return StagedRestore(manifest, dir)
        } catch (e: BackupException) {
            dir.deleteRecursively(); throw e
        } catch (e: Exception) {
            dir.deleteRecursively(); throw BackupException(BackupException.Code.IO_FAILURE, e.message, e)
        }
    }

    // ---------------------------------------------------------------- restore

    /**
     * Replaces the live database and attachments with [staged].
     * [prepare] runs on the staged copy before the swap (e.g. opening it with Room so schema
     * migrations run). [verify] runs on the swapped-in live file; if either throws, the previous
     * data is put back and [BackupException.Code.RESTORE_FAILED_ROLLED_BACK] is thrown.
     */
    fun restore(
        staged: StagedRestore,
        prepare: (File) -> Unit = {},
        verify: (File) -> Unit = { validateDatabase(it) },
    ) {
        val dbDir = dbFile.parentFile!!.apply { mkdirs() }
        // Same directory as the live file so the final rename is atomic.
        val incoming = File(dbDir, dbFile.name + ".incoming")
        incoming.delete()
        try {
            staged.database.copyTo(incoming, overwrite = true)
            prepare(incoming)
            foldWal(incoming)
            validateDatabase(incoming)
        } catch (e: Exception) {
            incoming.delete(); File(incoming.path + "-wal").delete(); File(incoming.path + "-shm").delete()
            staged.stagingDir.deleteRecursively()
            throw if (e is BackupException) e else BackupException(BackupException.Code.CORRUPT_DATABASE, e.message, e)
        }

        val rollback = freshDir("rollback")
        val sideFiles = listOf("", "-wal", "-shm", "-journal")
        closeDatabase()
        var swapped = false
        try {
            // 1. Move current data aside.
            for (suffix in sideFiles) {
                val f = File(dbFile.path + suffix)
                if (f.exists()) moveOrThrow(f, File(rollback, dbFile.name + suffix))
            }
            if (attachmentsDir.exists()) moveOrThrow(attachmentsDir, File(rollback, ATTACHMENTS_DIR))
            swapped = true

            // 2. Swap in the new data.
            moveOrThrow(incoming, dbFile)
            val newAtt = staged.attachments
            if (newAtt.exists()) moveOrThrow(newAtt, attachmentsDir) else attachmentsDir.mkdirs()

            // 3. Verify the live file.
            verify(dbFile)
        } catch (e: Exception) {
            if (swapped) rollBack(rollback, sideFiles)
            incoming.delete()
            staged.stagingDir.deleteRecursively()
            throw BackupException(BackupException.Code.RESTORE_FAILED_ROLLED_BACK, e.message, e)
        }
        staged.stagingDir.deleteRecursively()
        // Keep the previous data until the next restore as an extra safety net.
        val keep = File(workDir, "previous")
        keep.deleteRecursively()
        rollback.renameTo(keep)
    }

    private fun rollBack(rollback: File, sideFiles: List<String>) {
        for (suffix in sideFiles) File(dbFile.path + suffix).delete()
        attachmentsDir.deleteRecursively()
        for (suffix in sideFiles) {
            val saved = File(rollback, dbFile.name + suffix)
            if (saved.exists()) saved.renameTo(File(dbFile.path + suffix)) || run { saved.copyTo(File(dbFile.path + suffix), true); true }
        }
        val savedAtt = File(rollback, ATTACHMENTS_DIR)
        if (savedAtt.exists()) savedAtt.renameTo(attachmentsDir)
        rollback.deleteRecursively()
    }

    // ---------------------------------------------------------------- helpers

    data class DbCheck(val userVersion: Int, val counts: Map<String, Long>)

    /** integrity_check, foreign_key_check, required tables, row counts. */
    fun validateDatabase(file: File): DbCheck {
        if (!file.exists() || file.length() < 100 || !hasSqliteHeader(file)) {
            throw BackupException(BackupException.Code.CORRUPT_DATABASE, "header")
        }
        val db = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        } catch (e: Exception) {
            throw BackupException(BackupException.Code.CORRUPT_DATABASE, e.message, e)
        }
        try {
            db.rawQuery("PRAGMA integrity_check", null).use { c ->
                if (!c.moveToFirst() || c.getString(0) != "ok") throw BackupException(BackupException.Code.CORRUPT_DATABASE, "integrity")
            }
            val version = db.rawQuery("PRAGMA user_version", null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
            // An older backup (version < schemaVersion) hasn't been through Room's migrations yet,
            // so a table added in a later schema version (e.g. account_groups in v3) is legitimately
            // absent at this point; migrations run afterwards (see BackupEngine.restore's `prepare`).
            // Only a database already claiming the current schema version must have every table.
            if (version >= schemaVersion) {
                val tables = mutableSetOf<String>()
                db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
                    while (c.moveToNext()) tables += c.getString(0)
                }
                val missing = requiredTables.filterNot { it in tables }
                if (missing.isNotEmpty()) throw BackupException(BackupException.Code.MISSING_TABLES, missing.joinToString())
            }
            db.rawQuery("PRAGMA foreign_key_check", null).use { c ->
                if (c.moveToFirst()) throw BackupException(BackupException.Code.FOREIGN_KEY_VIOLATION, c.getString(0))
            }
            val counts = COUNTED_TABLES.associateWith { t ->
                db.rawQuery("SELECT COUNT(*) FROM $t", null).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
            }
            return DbCheck(version, counts)
        } finally {
            db.close()
        }
    }

    /** Merges a sibling -wal file into the main file and switches the file to rollback-journal mode. */
    private fun foldWal(file: File) {
        val db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            db.rawQuery("PRAGMA journal_mode=DELETE", null).use { it.moveToFirst() }
        } finally {
            db.close()
        }
        File(file.path + "-wal").delete()
        File(file.path + "-shm").delete()
    }

    private fun freshDir(name: String): File = File(workDir, name).apply { deleteRecursively(); mkdirs() }

    private fun moveOrThrow(from: File, to: File) {
        to.parentFile?.mkdirs()
        if (to.exists()) to.deleteRecursively()
        if (!from.renameTo(to)) {
            if (from.isDirectory) {
                from.copyRecursively(to, overwrite = true); from.deleteRecursively()
            } else {
                from.copyTo(to, overwrite = true)
                FileOutputStream(to, true).use { it.fd.sync() }
                from.delete()
            }
        }
    }

    private fun copyLimited(input: InputStream, target: File, limit: Long) {
        target.parentFile?.mkdirs()
        var total = 0L
        target.outputStream().use { out ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > limit) throw BackupException(BackupException.Code.TOO_LARGE)
                out.write(buf, 0, n)
            }
            out.fd.sync()
        }
    }

    companion object {
        const val FORMAT_ID = "paymaster-independent-backup"
        const val FORMAT_VERSION = 1
        const val MANIFEST_ENTRY = "manifest.json"
        const val DB_ENTRY = "database.sqlite"
        const val ATTACHMENTS_DIR = "attachments"
        const val FILE_EXTENSION = "pmbackup"
        const val MIME_TYPE = "application/zip"
        const val MAX_BACKUP_BYTES = 512L * 1024 * 1024

        val COUNTED_TABLES = listOf(
            "accounts", "transactions", "categories", "scheduled_transactions", "budgets", "goals", "projects", "attachments",
        )

        fun isSafeName(name: String) = name.isNotEmpty() && name.length <= 128 &&
            name.all { it.isLetterOrDigit() || it == '-' || it == '_' || it == '.' } && !name.startsWith(".")

        fun isAllowedEntry(name: String): Boolean = when {
            name == MANIFEST_ENTRY || name == DB_ENTRY -> true
            name == "$ATTACHMENTS_DIR/" -> true
            name.startsWith("$ATTACHMENTS_DIR/") -> isSafeName(name.removePrefix("$ATTACHMENTS_DIR/"))
            else -> false
        }

        fun sha256(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }

        private fun looksLikeZip(f: File) = f.length() > 4 && f.inputStream().use { s ->
            val b = ByteArray(4); s.read(b) == 4 && b[0] == 0x50.toByte() && b[1] == 0x4B.toByte()
        }

        fun hasSqliteHeader(f: File) = f.inputStream().use { s ->
            val b = ByteArray(16); s.read(b) == 16 && String(b, 0, 15, Charsets.US_ASCII) == "SQLite format 3"
        }

        fun manifestToJson(m: Manifest) = JSONObject().apply {
            put("format", FORMAT_ID)
            put("formatVersion", m.formatVersion)
            put("schemaVersion", m.schemaVersion)
            put("appVersion", m.appVersion)
            put("createdAt", m.createdAt)
            put("databaseSha256", m.databaseSha256)
            put("counts", JSONObject().apply { m.counts.forEach { (k, v) -> put(k, v) } })
            put(
                "attachments",
                JSONArray().apply {
                    m.attachments.forEach { a -> put(JSONObject().put("name", a.name).put("size", a.size).put("sha256", a.sha256)) }
                },
            )
        }

        fun manifestFromJson(o: JSONObject): Manifest {
            require(o.getString("format") == FORMAT_ID)
            val counts = o.optJSONObject("counts")?.let { c -> c.keys().asSequence().associateWith { c.getLong(it) } }.orEmpty()
            val atts = o.optJSONArray("attachments")?.let { arr ->
                (0 until arr.length()).map { i ->
                    val a = arr.getJSONObject(i)
                    AttachmentInfo(a.getString("name").also { require(isSafeName(it)) }, a.getLong("size"), a.getString("sha256"))
                }
            }.orEmpty()
            return Manifest(
                formatVersion = o.getInt("formatVersion"),
                schemaVersion = o.getInt("schemaVersion"),
                appVersion = o.optString("appVersion"),
                createdAt = o.optLong("createdAt"),
                databaseSha256 = o.getString("databaseSha256"),
                counts = counts,
                attachments = atts,
            )
        }
    }
}
