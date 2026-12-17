package com.alifinance.paymaster

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.alifinance.paymaster.backup.BackupEngine
import com.alifinance.paymaster.backup.BackupEngine.BackupException.Code
import com.alifinance.paymaster.core.database.AppDatabase
import com.alifinance.paymaster.core.database.MIGRATION_1_2
import com.alifinance.paymaster.core.database.entity.AccountEntity
import com.alifinance.paymaster.core.database.entity.AccountType
import com.alifinance.paymaster.core.database.entity.TransactionType
import com.alifinance.paymaster.data.AccountRepository
import com.alifinance.paymaster.data.LegacyStarterImporter
import com.alifinance.paymaster.data.TransactionDraft
import com.alifinance.paymaster.data.TransactionRepository
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupEngineTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var root: File
    private lateinit var dbFile: File
    private lateinit var attachments: File
    private var db: AppDatabase? = null
    private val clock = FixedClock(LocalDate.of(2026, 3, 15))

    @Before fun setUp() {
        root = File(context.filesDir, "bk-test-${System.nanoTime()}").apply { mkdirs() }
        dbFile = File(root, "databases/paymaster.db")
        attachments = File(root, "attachments").apply { mkdirs() }
    }

    @After fun tearDown() {
        db?.close()
        root.deleteRecursively()
    }

    private fun openDb(): AppDatabase {
        dbFile.parentFile!!.mkdirs()
        return Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath).allowMainThreadQueries().build().also { db = it }
    }

    private fun engine(work: File = File(root, "work")) = BackupEngine(
        dbFile = dbFile, attachmentsDir = attachments, workDir = work, schemaVersion = AppDatabase.VERSION, appVersion = "test",
        requiredTables = AppDatabase.REQUIRED_TABLES,
        withWriteLock = { block -> db!!.runInTransaction { block() } },
        closeDatabase = { db?.close(); db = null },
        nowMillis = { 1_700_000_000_000 },
    )

    private fun seed(accounts: Int, txPerAccount: Int, label: String) = runBlocking {
        val d = openDb()
        val repo = AccountRepository(d)
        val tx = TransactionRepository(d, clock)
        repeat(accounts) { i ->
            val id = repo.save(AccountEntity(name = "$label $i", type = AccountType.BANK, currencyCode = "EGP", openingBalanceMinor = 1000L * i))
            repeat(txPerAccount) { j -> tx.save(TransactionDraft(type = TransactionType.EXPENSE, accountId = id, amountMinor = 100L + j, date = clock.date)) }
        }
    }

    private fun accountNames(): List<String> {
        val d = SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY)
        return d.rawQuery("SELECT name FROM accounts ORDER BY name", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }.also { d.close() }
    }

    private fun makeBackup(): ByteArray {
        val out = ByteArrayOutputStream()
        engine().createBackup(out)
        return out.toByteArray()
    }

    private fun expectCode(code: Code, block: () -> Unit) {
        try { block(); fail("expected $code") } catch (e: BackupEngine.BackupException) { assertEquals(code, e.code) }
    }

    @Test fun backupContainsConsistentDatabaseAndAttachments() {
        seed(3, 4, "Orig")
        File(attachments, "receipt.jpg").writeBytes(byteArrayOf(1, 2, 3))
        val bytes = makeBackup()

        val names = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z -> while (true) { val e = z.nextEntry ?: break; names += e.name } }
        assertTrue(names.containsAll(listOf("manifest.json", "database.sqlite", "attachments/receipt.jpg")))

        val staged = engine().stage(ByteArrayInputStream(bytes))
        assertEquals(3L, staged.manifest.counts["accounts"])
        assertEquals(12L, staged.manifest.counts["transactions"])
        assertEquals(1, staged.manifest.attachments.size)
    }

    @Test fun restoreReplacesDataAndAttachments() {
        seed(2, 1, "Backup")
        File(attachments, "a.pdf").writeBytes(byteArrayOf(9, 9))
        val bytes = makeBackup()
        db!!.close(); db = null
        dbFile.parentFile!!.deleteRecursively(); attachments.deleteRecursively(); attachments.mkdirs()

        seed(5, 0, "Current")
        File(attachments, "other.png").writeBytes(byteArrayOf(7))

        val e = engine()
        e.restore(e.stage(ByteArrayInputStream(bytes)))

        assertEquals(listOf("Backup 0", "Backup 1"), accountNames())
        assertArrayEquals(byteArrayOf(9, 9), File(attachments, "a.pdf").readBytes())
        assertFalse(File(attachments, "other.png").exists())
        // Previous data is retained once as a safety copy.
        assertTrue(File(root, "work/previous/paymaster.db").exists())
        // Restored database opens with Room.
        val reopened = openDb()
        assertEquals(2, reopened.query("SELECT COUNT(*) FROM transactions", null).use { it.moveToFirst(); it.getInt(0) })
    }

    @Test fun failedVerificationRollsBackEverything() {
        seed(1, 1, "Backup")
        val bytes = makeBackup()
        db!!.close(); db = null
        dbFile.parentFile!!.deleteRecursively()
        seed(2, 3, "Live")
        File(attachments, "keep.jpg").writeBytes(byteArrayOf(5))
        db!!.close(); db = null
        val before = accountNames()

        val e = engine()
        val staged = e.stage(ByteArrayInputStream(bytes))
        expectCode(Code.RESTORE_FAILED_ROLLED_BACK) { e.restore(staged, verify = { throw IllegalStateException("simulated failure") }) }

        assertEquals(before, accountNames())
        assertTrue(File(attachments, "keep.jpg").exists())
        assertFalse(File(dbFile.path + ".incoming").exists())
    }

    @Test fun failedPreparationNeverTouchesLiveData() {
        seed(1, 0, "Backup")
        val bytes = makeBackup()
        db!!.close(); db = null
        dbFile.parentFile!!.deleteRecursively()
        seed(1, 0, "Live")
        var closed = false
        val e = BackupEngine(dbFile, attachments, File(root, "work"), AppDatabase.VERSION, "t", AppDatabase.REQUIRED_TABLES,
            withWriteLock = { it() }, closeDatabase = { closed = true })
        val staged = e.stage(ByteArrayInputStream(bytes))
        expectCode(Code.CORRUPT_DATABASE) { e.restore(staged, prepare = { throw RuntimeException("migration failed") }) }
        assertFalse("live database must stay open", closed)
        assertEquals(listOf("Live 0"), accountNames())
    }

    @Test fun rejectsNonBackupFiles() {
        seed(1, 0, "X")
        expectCode(Code.NOT_A_BACKUP) { engine().stage(ByteArrayInputStream("hello world, not a zip".toByteArray())) }
        val zip = ByteArrayOutputStream().also { ZipOutputStream(it).use { z -> z.putNextEntry(ZipEntry("database.sqlite")); z.write(1) } }.toByteArray()
        expectCode(Code.NOT_A_BACKUP) { engine().stage(ByteArrayInputStream(zip)) }
    }

    @Test fun rejectsTamperedDatabase() {
        seed(2, 2, "X")
        val bytes = makeBackup()
        val tampered = rewrite(bytes) { name, data ->
            if (name == "database.sqlite") data.copyOf().also { it[it.size - 10] = (it[it.size - 10] + 1).toByte() } else data
        }
        expectCode(Code.CHECKSUM_MISMATCH) { engine().stage(ByteArrayInputStream(tampered)) }
    }

    @Test fun rejectsPathTraversalEntries() {
        seed(1, 0, "X")
        val bytes = makeBackup()
        val evil = rewrite(bytes, extra = "../../evil.so" to byteArrayOf(1))
        expectCode(Code.UNSAFE_ENTRY) { engine().stage(ByteArrayInputStream(evil)) }
    }

    @Test fun rejectsBackupFromNewerSchema() {
        seed(1, 0, "X")
        val bytes = makeBackup()
        val newer = rewrite(bytes) { name, data ->
            if (name == "manifest.json") String(data).also { assertTrue("manifest format changed", it.contains("\"schemaVersion\": ${AppDatabase.VERSION}")) }.replace("\"schemaVersion\": ${AppDatabase.VERSION}", "\"schemaVersion\": 99").toByteArray() else data
        }
        expectCode(Code.NEWER_SCHEMA) { engine().stage(ByteArrayInputStream(newer)) }
    }

    @Test fun rejectedStagingLeavesNoFilesBehind() {
        seed(1, 0, "X")
        runCatching { engine().stage(ByteArrayInputStream(ByteArray(10))) }
        assertTrue(File(root, "work/staging").listFiles().isNullOrEmpty())
    }

    private fun rewrite(src: ByteArray, extra: Pair<String, ByteArray>? = null, transform: (String, ByteArray) -> ByteArray = { _, d -> d }): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zo ->
            ZipInputStream(ByteArrayInputStream(src)).use { zi ->
                while (true) {
                    val e = zi.nextEntry ?: break
                    val data = transform(e.name, zi.readBytes())
                    zo.putNextEntry(ZipEntry(e.name)); zo.write(data); zo.closeEntry()
                }
            }
            extra?.let { (n, d) -> zo.putNextEntry(ZipEntry(n)); zo.write(d); zo.closeEntry() }
        }
        return out.toByteArray()
    }
}

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java, emptyList(), FrameworkSQLiteOpenHelperFactory())

    @Test fun exportedSchemaMatchesEntitiesAndAllMigrationsValidate() {
        helper.createDatabase(TEST_DB, 1).apply {
            execSQL("INSERT INTO accounts (name, type, currency_code, opening_balance_minor, color, include_in_total, archived, sort_order, created_at) VALUES ('A','CASH','EGP',100,0,1,0,0,0)")
            close()
        }
        // Validates every migration up to the current version against the exported JSON schema.
        helper.runMigrationsAndValidate(TEST_DB, AppDatabase.VERSION, true, *AppDatabase.MIGRATIONS).close()
    }

    @Test fun migration1To2AddsIconColumnsAndKeepsRows() {
        helper.createDatabase(TEST_DB, 1).apply {
            execSQL("INSERT INTO accounts (name, type, currency_code, opening_balance_minor, color, include_in_total, archived, sort_order, created_at) VALUES ('Wallet','CASH','EGP',100,0,1,0,0,0)")
            execSQL("INSERT INTO categories (name, kind, color, archived) VALUES ('Food','EXPENSE',0,0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 2, true, MIGRATION_1_2)
        db.query("SELECT name, opening_balance_minor, icon FROM accounts").use { c ->
            assertTrue(c.moveToFirst()); assertEquals("Wallet", c.getString(0)); assertEquals(100L, c.getLong(1)); assertTrue(c.isNull(2))
        }
        db.query("SELECT name, icon FROM categories").use { c -> assertTrue(c.moveToFirst()); assertEquals("Food", c.getString(0)); assertTrue(c.isNull(1)) }
        db.execSQL("UPDATE categories SET icon = 'IC_KEYBORD_FOOD'")
        db.query("SELECT icon FROM categories").use { c -> c.moveToFirst(); assertEquals("IC_KEYBORD_FOOD", c.getString(0)) }
        db.close()
    }

    @Test fun migration2To3CreatesAccountGroupsTableAndKeepsExistingData() {
        helper.createDatabase(TEST_DB, 2).apply {
            execSQL("INSERT INTO accounts (name, type, currency_code, opening_balance_minor, color, include_in_total, archived, sort_order, created_at) VALUES ('Wallet','CASH','EGP',100,0,1,0,0,0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 3, true, com.alifinance.paymaster.core.database.MIGRATION_2_3)
        db.query("SELECT name FROM accounts").use { c -> assertTrue(c.moveToFirst()); assertEquals("Wallet", c.getString(0)) }
        db.execSQL("INSERT INTO account_groups (name, show_sum, sort_order, closed, created_at) VALUES ('Daily',1,0,0,0)")
        db.query("SELECT name, show_sum, closed FROM account_groups").use { c ->
            assertTrue(c.moveToFirst()); assertEquals("Daily", c.getString(0)); assertEquals(1, c.getInt(1)); assertEquals(0, c.getInt(2))
        }
        db.close()
    }

    /** A backup made by app version 2.0.0 (schema 1) restores into schema 2 through Room's migrations. */
    @Test fun restoringSchema1BackupUpgradesIt() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val root = File(context.cacheDir, "old-backup-${System.nanoTime()}").apply { mkdirs() }
        helper.createDatabase("v1.db", 1).apply {
            execSQL("INSERT INTO accounts (name, type, currency_code, opening_balance_minor, color, include_in_total, archived, sort_order, created_at) VALUES ('Old','CASH','EGP',4200,0,1,0,0,0)")
            close()
        }
        val v1 = context.getDatabasePath("v1.db")
        val liveFile = File(root, "live/paymaster.db").apply { parentFile!!.mkdirs() }
        var live: AppDatabase? = Room.databaseBuilder(context, AppDatabase::class.java, liveFile.absolutePath).addMigrations(*AppDatabase.MIGRATIONS).build()
        live!!.openHelper.writableDatabase
        val engine = BackupEngine(
            liveFile, File(root, "att").apply { mkdirs() }, File(root, "work"), AppDatabase.VERSION, "t", AppDatabase.REQUIRED_TABLES,
            withWriteLock = { it() }, closeDatabase = { live?.close(); live = null },
        )
        engine.restore(engine.stageDatabase(v1), prepare = { f ->
            Room.databaseBuilder(context, AppDatabase::class.java, f.absolutePath).addMigrations(*AppDatabase.MIGRATIONS).build()
                .also { it.openHelper.writableDatabase }.close()
        })
        val reopened = Room.databaseBuilder(context, AppDatabase::class.java, liveFile.absolutePath).addMigrations(*AppDatabase.MIGRATIONS).build()
        val r = reopened.openHelper.readableDatabase
        assertEquals(AppDatabase.VERSION, r.query("PRAGMA user_version").use { it.moveToFirst(); it.getInt(0) })
        r.query("SELECT name, opening_balance_minor, icon FROM accounts").use { c ->
            assertTrue(c.moveToFirst()); assertEquals("Old", c.getString(0)); assertEquals(4200L, c.getLong(1)); assertTrue(c.isNull(2))
        }
        reopened.close()
    }

    @Test fun foreignKeysAreEnforced() {
        val db = helper.createDatabase(TEST_DB, AppDatabase.VERSION)
        db.execSQL("PRAGMA foreign_keys=ON")
        try {
            db.execSQL("INSERT INTO transactions (type, account_id, amount_minor, date, note, description, created_at, updated_at) VALUES ('EXPENSE', 999, 1, 0, '', '', 0, 0)")
            fail("orphan transaction was accepted")
        } catch (_: Exception) {
        } finally { db.close() }
    }

    @Test fun importsStarterDatabaseWithoutLosingRecords(): Unit = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val legacy = File(context.cacheDir, "finance-${System.nanoTime()}.db")
        SQLiteDatabase.openOrCreateDatabase(legacy, null).use { d ->
            d.execSQL("CREATE TABLE accounts(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,balance REAL NOT NULL DEFAULT 0)")
            d.execSQL("CREATE TABLE transactions(id INTEGER PRIMARY KEY AUTOINCREMENT,type TEXT NOT NULL,amount REAL NOT NULL,note TEXT,account_id INTEGER,created_at INTEGER NOT NULL)")
            d.execSQL("CREATE TABLE budgets(id INTEGER PRIMARY KEY AUTOINCREMENT,category TEXT NOT NULL,amount REAL NOT NULL)")
            d.execSQL("CREATE TABLE goals(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,target REAL NOT NULL,saved REAL NOT NULL DEFAULT 0)")
            d.execSQL("CREATE TABLE projects(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,description TEXT)")
            d.execSQL("INSERT INTO accounts(name,balance) VALUES('Wallet', 1250.55)")
            d.execSQL("INSERT INTO transactions(type,amount,note,account_id,created_at) VALUES('expense', 19.99, 'Lunch', 1, 1767225600)")
            d.execSQL("INSERT INTO transactions(type,amount,note,account_id,created_at) VALUES('income', 0.1, 'Interest', NULL, 1767225600)")
            d.execSQL("INSERT INTO budgets(category,amount) VALUES('Food', 3000)")
            d.execSQL("INSERT INTO goals(name,target,saved) VALUES('Car', 500000, 1200.5)")
            d.execSQL("INSERT INTO projects(name,description) VALUES('Kitchen','Reno')")
        }
        val sourceBytes = legacy.readBytes()

        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val report = LegacyStarterImporter(db, FixedClock(LocalDate.of(2026, 3, 1))).import(legacy, "EGP")

        assertTrue(report.toText(), report.complete)
        assertArrayEquals("source file must be untouched", sourceBytes, legacy.readBytes())
        val accounts = db.accountDao().all()
        assertEquals(125_055L, accounts.first { it.name == "Wallet" }.openingBalanceMinor)
        val tx = db.query("SELECT amount_minor, date FROM transactions ORDER BY amount_minor", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getLong(0) to c.getLong(1)) }
        }
        assertEquals(listOf(10L, 1_999L), tx.map { it.first })
        assertEquals(LocalDate.of(2026, 1, 1).toEpochDay(), tx[0].second)
        assertEquals(120_050L, db.goalDao().saved(db.query("SELECT id FROM goals", null).use { it.moveToFirst(); it.getLong(0) }))
        assertEquals(1, db.budgetDao().all().size)
        db.close()
        legacy.delete()
    }

    private companion object { const val TEST_DB = "migration-test" }
}
