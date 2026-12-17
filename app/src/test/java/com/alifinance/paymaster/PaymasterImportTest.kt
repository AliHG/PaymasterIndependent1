package com.alifinance.paymaster

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.alifinance.paymaster.backup.BackupEngine
import com.alifinance.paymaster.core.database.AppDatabase
import com.alifinance.paymaster.core.database.entity.AccountType
import com.alifinance.paymaster.core.database.entity.BudgetPeriod
import com.alifinance.paymaster.core.database.entity.Frequency
import com.alifinance.paymaster.core.database.entity.ScheduleKind
import com.alifinance.paymaster.core.database.entity.TransactionType
import com.alifinance.paymaster.data.TransactionFilter
import com.alifinance.paymaster.data.TransactionRepository
import com.alifinance.paymaster.migration.paymaster.PaymasterBackupReader
import com.alifinance.paymaster.migration.paymaster.PaymasterBackupReader.ReadException.Code
import com.alifinance.paymaster.migration.paymaster.PaymasterImportReport.Entity
import com.alifinance.paymaster.migration.paymaster.PaymasterImportReport.Note
import com.alifinance.paymaster.migration.paymaster.PaymasterImporter
import java.io.ByteArrayInputStream
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Builds Paymaster 9.5 databases from its real table definitions, filled with synthetic data. */
object PaymasterFixture {
    private val MSK: ZoneId = ZoneId.of("Europe/Moscow")
    fun ms(y: Int, m: Int, d: Int, h: Int = 12, zone: ZoneId = MSK) = ZonedDateTime.of(y, m, d, h, 0, 0, 0, zone).toInstant().toEpochMilli()

    fun create(file: File, version: Int): SQLiteDatabase {
        file.delete()
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        val ddl = javaClass.getResourceAsStream("/paymaster/schema_v$version.sql")!!.bufferedReader().readText()
        ddl.split(";\n")
            .map { chunk -> chunk.lines().filterNot { it.trimStart().startsWith("--") }.joinToString("\n").trim() }
            .filter { it.isNotEmpty() }
            .forEach(db::execSQL)
        db.execSQL("PRAGMA user_version=$version")
        return db
    }

    fun SQLiteDatabase.account(id: String, title: String, balance: String, cur: String, type: String = "ENTITY", member: String? = null, overdraft: String? = null, empty: Int = 0) =
        execSQL("INSERT INTO Account (id,title,balance,currencyCode,empty,orderIndex,color,member_id,overdraft,account_type) VALUES (?,?,?,?,?,0,'#1e88e5',?,?,?)",
            arrayOf(id, title, balance, cur, empty, member, overdraft, type))

    fun SQLiteDatabase.category(id: String, title: String, type: String, parent: String? = null) =
        execSQL("INSERT INTO Category (id,title,type,orderIndex,external,importProject,showChildren,color,parentId) VALUES (?,?,?,0,0,0,1,'#e53935',?)", arrayOf(id, title, type, parent))

    fun SQLiteDatabase.tx(
        id: String, type: String, amount: String?, account: String, date: Long, accTitle: String = "x", accCur: String = "RUB",
        transfer: String? = null, trCur: String? = null, cat: String? = null, catTitle: String? = null, catType: String? = null,
        catParent: String? = null, comment: String? = null, price: String? = null, reversed: Int = 0, tag: String? = null,
    ) = execSQL(
        """INSERT INTO TransactionTable (id,amount,date,comment,type,project,createdAt,editedAt,exceeded_budget,timezone,
           account_id,account_title,account_currencyCode,transfer_id,transfer_title,transfer_currencyCode,
           category_id,category_title,category_type,category_parentId,price,reversed,tag_title)
           VALUES (?,?,?,?,?,0,?,?,0,'Europe/Moscow',?,?,?,?,?,?,?,?,?,?,?,?,?)""",
        arrayOf(id, amount, date, comment, type, date, date, account, accTitle, accCur, transfer, transfer?.let { "dest" }, trCur, cat, catTitle, catType, catParent, price, reversed, tag),
    )

    /** A v94 database exercising every mapping rule. Today in tests is 2026-03-15. */
    fun full(file: File) {
        create(file, 94).use { db ->
            db.account("A1", "Card", "15234.567", "RUB")
            db.account("A2", "Cash USD", "200", "USD")
            db.account("A3", "Credit", "-5000.00", "RUB", overdraft = "30000")
            db.account("S1", "Header", "0", "RUB", type = "SEPARATOR_EXPANDED", empty = 1)
            db.account("A4", "Spouse card", "999", "RUB", member = "m1")
            db.execSQL("INSERT INTO unbalance_account (id,balanceExcluded) VALUES ('A2',1)")
            db.execSQL("INSERT INTO CurrencyPair (baseCode,quoteCode,price) VALUES ('USD','RUB','90')")

            db.category("C1", "Food", "EXPENSE")
            db.category("C2", "Groceries", "EXPENSE", parent = "C1")
            db.category("C3", "Salary", "INCOME")
            db.category("C4", "Gifts", "INCOME") // defined but never used: must still be imported
            db.execSQL("INSERT INTO Category (id,title,type,orderIndex,external,importProject,showChildren,memberId) VALUES ('C5','Their stuff','EXPENSE',0,1,0,1,'m1')")
            db.execSQL("INSERT INTO Tag (id,title,order_index) VALUES ('T1','family',0)")

            db.tx("t1", "EXPENSES", "-1250.50", "A1", ms(2026, 3, 10, h = 0), cat = "C2", catTitle = "Groceries", catType = "EXPENSE", catParent = "C1", comment = "Weekly shop\nlots of stuff", tag = "family")
            db.tx("t2", "INCOMES", "50000", "A1", ms(2026, 3, 1), cat = "C3", catTitle = "Salary", catType = "INCOME")
            db.tx("t3", "EXPENSES", "-300", "A1", ms(2026, 2, 20), cat = "C9", catTitle = "Taxi", catType = "EXPENSE")
            db.tx("t4", "TRANSFER", "7000", "A1", ms(2026, 2, 21), transfer = "A2", trCur = "USD", price = "70", reversed = 1)
            db.tx("t5", "TRANSFER", "10", "A2", ms(2026, 2, 22), accCur = "USD", transfer = "A1", trCur = "RUB", price = "64.5", reversed = 0)
            db.tx("t6", "TRANSFER", "5", "A2", ms(2026, 2, 23), accCur = "USD", transfer = "A1", trCur = "RUB")
            db.tx("t7", "DIVIDER", null, "A1", ms(2026, 2, 1))
            db.tx("t8", "EXPENSES", "-100", "A4", ms(2026, 2, 2), cat = "C1", catTitle = "Food", catType = "EXPENSE")
            db.tx("t9", "EXPENSES", "0", "A1", ms(2026, 2, 3))
            db.tx("t10", "EXPENSES", "-42", "D1", ms(2025, 12, 1), accTitle = "Old wallet", accCur = "RUB")
            db.tx("t11", "EXPENSES", "20", "A1", ms(2026, 2, 4), cat = "C1", catTitle = "Food", catType = "EXPENSE")
            db.tx("t12", "EXPENSES", "-500", "A3", ms(2026, 2, 5), cat = "C1", catTitle = "Food", catType = "EXPENSE")

            db.execSQL("INSERT INTO project_data (id,title,currencyCode,separatorListItemType,orderIndex) VALUES ('P1','Renovation','RUB','ENTITY',0)")
            db.execSQL("INSERT INTO NestedCategory (id,ownerId,category_id,category_title,category_type) VALUES ('n1','P1','C9','Taxi','EXPENSE')")

            db.execSQL("INSERT INTO Budget (id,title,amount,period,currencyCode,budgetType,order_index,showNotifications,budget_list_type) VALUES ('B1','Food budget','20000','MONTH','RUB','CATEGORY_BUDGET',0,1,'ENTITY')")
            db.execSQL("INSERT INTO NestedCategory (id,ownerId,category_id,category_title,category_type,category_parentId) VALUES ('n2','B1','C2','Groceries','EXPENSE','C1')")
            db.execSQL("INSERT INTO Budget (id,title,amount,period,currencyCode,budgetType,order_index,showNotifications,budget_list_type) VALUES ('B2','Tags','100','MONTH','RUB','TAG_BUDGET',0,1,'ENTITY')")
            db.execSQL("INSERT INTO Budget (id,title,amount,period,currencyCode,budgetType,order_index,showNotifications,budget_list_type,startTime,endTime) VALUES ('B3','Trip','900','ONE_SHOT','USD','ONE_TIME_BUDGET',0,1,'ENTITY',?,?)",
                arrayOf(ms(2026, 6, 1), ms(2026, 6, 14)))
            db.execSQL("INSERT INTO Budget (id,title,amount,period,currencyCode,budgetType,order_index,showNotifications,budget_list_type) VALUES ('B4','Daily','10','DAY','RUB','CATEGORY_BUDGET',0,1,'ENTITY')")
            db.execSQL("INSERT INTO Budget (id,title,amount,period,currencyCode,budgetType,order_index,showNotifications,budget_list_type) VALUES ('B5','Empty','0','MONTH','RUB','CATEGORY_BUDGET',0,1,'ENTITY')")
            db.execSQL("INSERT INTO Budget (id,title,amount,period,currencyCode,budgetType,order_index,showNotifications,budget_list_type) VALUES ('B0','hdr','0','MONTH','RUB','CATEGORY_BUDGET',0,1,'BASE_SEPARATOR')")
            db.execSQL("INSERT INTO Budget (id,title,amount,period,currencyCode,budgetType,order_index,showNotifications,budget_list_type,startTime,endTime) VALUES ('G1','Car','100000','UNCERTAIN','RUB','GOAL',0,1,'ENTITY',0,?)",
                arrayOf(ms(2027, 1, 1)))
            db.execSQL("INSERT INTO GoalOperation (id,operationType,date,amount,goalId,price,reversed,operation_currency_quoteCode) VALUES ('o1','REPLENISHMENT',?,'30000','G1','1',0,'RUB')", arrayOf(ms(2026, 1, 5)))
            db.execSQL("INSERT INTO GoalOperation (id,operationType,date,amount,goalId,price,reversed,operation_currency_quoteCode) VALUES ('o2','EXPENSE',?,'5000','G1','1',0,'RUB')", arrayOf(ms(2026, 2, 5)))

            fun periodic(period: String, month: Int, days: Int, type: String, amount: String, account: String, transfer: String? = null, price: String? = null, reversed: Int = 0, cat: String? = null) =
                db.execSQL(
                    """INSERT INTO PeriodicTransaction (period,month,days,order_index,transaction_amount,transaction_date,transaction_comment,transaction_type,
                       transaction_account_id,transaction_transfer_id,transaction_price,transaction_reversed,transaction_category_id,transaction_category_title,transaction_category_type)
                       VALUES (?,?,?,0,?,?,?,?,?,?,?,?,?,?,?)""",
                    arrayOf(period, month, days, amount, ms(2026, 1, 1), "$period rule", type, account, transfer, price, reversed, cat, cat?.let { "Food" }, cat?.let { "EXPENSE" }),
                )
            periodic("MONTH", 0, 30, "EXPENSES", "-15000", "A1", cat = "C1")
            periodic("WEEK", 0, 4, "INCOMES", "1000", "A2")
            periodic("YEAR", 1, 28, "EXPENSES", "-50", "A1")
            periodic("UNCERTAIN", 0, 0, "EXPENSES", "-1", "A1")
            periodic("MONTH", 0, 0, "TRANSFER", "8000", "A1", transfer = "A2", price = "80", reversed = 1)

            db.execSQL("INSERT INTO Fund (id,title,amount,currencyCode,separatorListItemType,createdAt,orderIndex) VALUES ('F1','Vacation','100','RUB','ENTITY',0,0)")
        }
    }

    /** Writes [db] into an AES-256 ZIP the way Paymaster 9.5 does (`od.c.k`). */
    fun pbk(db: File, out: File, password: String = "retsamyap") {
        out.delete()
        val prefs = File(db.parentFile, "prefs.xml").apply { writeText("<map/>") }
        ZipFile(out, password.toCharArray()).addFiles(
            listOf(db, prefs),
            ZipParameters().apply { isEncryptFiles = true; encryptionMethod = EncryptionMethod.AES; aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256 },
        )
    }
}

@RunWith(RobolectricTestRunner::class)
class PaymasterImportTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var dir: File
    private lateinit var target: AppDatabase
    private val clock = FixedClock(LocalDate.of(2026, 3, 15))

    @Before fun setUp() {
        dir = File(context.cacheDir, "pm-${System.nanoTime()}").apply { mkdirs() }
        target = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    }

    @After fun tearDown() { target.close(); dir.deleteRecursively() }

    private fun runImport(db: File) = runBlocking { PaymasterImporter(clock, ZoneId.of("UTC")).import(db, target, "EGP") }

    private fun balances() = runBlocking { target.accountDao().allWithBalances() }.associate { it.account.name to it.balanceMinor }

    @Test fun balancesMatchPaymasterExactly() {
        val src = File(dir, "paymaster.db"); PaymasterFixture.full(src)
        val report = runImport(src)
        val b = balances()
        assertEquals(1_523_457L, b["Card"]) // 15234.567 rounded half-up to kopecks
        assertEquals(20_000L, b["Cash USD"])
        assertEquals(-500_000L, b["Credit"])
        assertEquals(3, report.balancesChecked)
        assertEquals(3, report.balancesMatched)
        assertTrue(report.complete)
    }

    @Test fun iconChoicesSurviveImport() {
        val src = File(dir, "paymaster.db"); PaymasterFixture.full(src)
        SQLiteDatabase.openDatabase(src.path, null, SQLiteDatabase.OPEN_READWRITE).use { d ->
            d.execSQL("UPDATE Category SET image = 'IC_KEYBORD_FOOD' WHERE id = 'C1'")
            d.execSQL("UPDATE Category SET image = 'NONE' WHERE id = 'C3'")
            d.execSQL("UPDATE Account SET image = 'IC_BANK_CARD_1' WHERE id = 'A1'")
            d.execSQL("UPDATE Account SET image = 'IC_FUTURE_ICON' WHERE id = 'A2'")
        }
        val r = runImport(src)
        val cats = runBlocking { target.categoryDao().observeAll().first() }.associate { it.name to it.icon }
        assertEquals("IC_KEYBORD_FOOD", cats["Food"])
        assertNull(cats["Salary"]) // NONE means no icon
        val accs = runBlocking { target.accountDao().allWithBalances() }.associate { it.account.name to it.account.icon }
        assertEquals("IC_BANK_CARD_1", accs["Card"])
        // Unknown keys are kept rather than dropped, and counted in the report.
        assertEquals("IC_FUTURE_ICON", accs["Cash USD"])
        assertEquals(1, r.notes[Note.ICON_WITHOUT_EQUIVALENT])
        assertTrue(r.complete)
    }

    @Test fun everyRecordIsAccountedFor() {
        val src = File(dir, "paymaster.db"); PaymasterFixture.full(src)
        val r = runImport(src)
        // Card, Cash USD, Credit, shared Spouse card, deleted Old wallet. Separators are not accounts.
        assertEquals(5, r.count(Entity.ACCOUNTS).found); assertEquals(4, r.count(Entity.ACCOUNTS).imported)
        // t1 t2 t3 t8 t9 t10 t11 t12; t8 is on a shared account and t9 is zero. Dividers are not data.
        assertEquals(8, r.count(Entity.TRANSACTIONS).found); assertEquals(6, r.count(Entity.TRANSACTIONS).imported)
        assertEquals(3, r.count(Entity.TRANSFERS).imported)
        // Food, Tags, Trip, Daily, Empty. The separator row is a list heading and the goal is counted as a goal.
        assertEquals(5, r.count(Entity.BUDGETS).found); assertEquals(2, r.count(Entity.BUDGETS).imported)
        // Every skipped budget has a stated reason: tag budget, daily period, zero limit.
        assertEquals(2, r.notes[Note.SKIPPED_ZERO_AMOUNT]) // the zero transaction and the zero budget
        // Food, Groceries, Salary, Gifts, Taxi imported; the other member's unused category is counted and explained.
        assertEquals(6, r.count(Entity.CATEGORIES).found); assertEquals(5, r.count(Entity.CATEGORIES).imported)
        assertEquals(1, r.notes[Note.SKIPPED_MEMBER_CATEGORIES])
        assertEquals(1, r.count(Entity.GOALS).imported)
        assertEquals(2, r.count(Entity.GOAL_OPERATIONS).imported)
        assertEquals(1, r.count(Entity.PROJECTS).imported)
        assertEquals(5, r.count(Entity.SCHEDULES).found); assertEquals(4, r.count(Entity.SCHEDULES).imported)
        assertEquals(1, r.notes[Note.SKIPPED_SHARED_ACCOUNTS]); assertEquals(1, r.notes[Note.SKIPPED_TX_ON_SHARED_ACCOUNTS])
        assertEquals(1, r.notes[Note.RESTORED_DELETED_ACCOUNTS])
        assertEquals(1, r.notes[Note.SKIPPED_TAG_BUDGETS]); assertEquals(1, r.notes[Note.SKIPPED_UNSUPPORTED_BUDGET_PERIOD])
        assertEquals(1, r.notes[Note.SKIPPED_UNSUPPORTED_SCHEDULE]); assertEquals(1, r.notes[Note.SKIPPED_FUNDS])
        assertTrue(r.toText().contains("balances matching Paymaster: 3/3"))
    }

    @Test fun transfersUsePaymasterRateConventions() {
        val src = File(dir, "paymaster.db"); PaymasterFixture.full(src)
        val r = runImport(src)
        val transfers = runBlocking { target.query("SELECT from_amount_minor, to_amount_minor FROM transfers ORDER BY date", null).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0) to c.getLong(1)) } } }
        assertEquals(700_000L to 10_000L, transfers[0]) // 7000 RUB, reversed, price 70 -> 100.00 USD
        assertEquals(1_000L to 64_500L, transfers[1])   // 10 USD, price 64.5 -> 645.00 RUB
        assertEquals(500L to 45_000L, transfers[2])     // 5 USD, no price -> backup rate 90 -> 450.00 RUB
        assertEquals(1, r.notes[Note.TRANSFER_RATE_ESTIMATED])
    }

    @Test fun historyDetailsSurvive() {
        val src = File(dir, "paymaster.db"); PaymasterFixture.full(src)
        val r = runImport(src)
        val rows = runBlocking { TransactionRepository(target, clock).rows(TransactionFilter()) }
        val t1 = rows.single { it.note == "Weekly shop" }
        assertEquals("Food", t1.categoryName); assertEquals("Groceries", t1.subcategoryName)
        assertEquals(LocalDate.of(2026, 3, 10), t1.date) // 00:00 Moscow is still the 10th, though the 9th in UTC
        assertTrue(t1.description.contains("lots of stuff")); assertTrue(t1.description.contains("#family"))
        assertEquals(125_050L, t1.amountMinor)

        val taxi = rows.single { it.categoryName == "Taxi" }
        assertEquals("Renovation", taxi.projectName)
        assertTrue(runBlocking { target.categoryDao().findByName(com.alifinance.paymaster.core.database.entity.CategoryKind.EXPENSE, "Taxi") }!!.archived)

        // Positive "expense": recorded as income by sign, expense category dropped.
        val refund = rows.single { it.amountMinor == 2_000L }
        assertEquals(TransactionType.INCOME, refund.type); assertNull(refund.categoryName)
        assertEquals(1, r.notes[Note.TYPE_FOLLOWS_SIGN]); assertEquals(1, r.notes[Note.CATEGORY_KIND_MISMATCH_DROPPED])

        val accounts = runBlocking { target.accountDao().all() }.associateBy { it.name }
        assertTrue(accounts["Old wallet"]!!.archived)
        assertFalse(accounts["Cash USD"]!!.includeInTotal)
        assertEquals(AccountType.CREDIT, accounts["Credit"]!!.type)
        assertEquals(3_000_000L, accounts["Credit"]!!.creditLimitMinor)
    }

    @Test fun budgetsGoalsAndSchedules() {
        val src = File(dir, "paymaster.db"); PaymasterFixture.full(src)
        runImport(src)
        val budgets = runBlocking { target.budgetDao().all() }.associateBy { it.name }
        val food = budgets["Food budget"]!!
        assertEquals(BudgetPeriod.MONTHLY, food.period); assertEquals(2_000_000L, food.amountMinor)
        assertEquals(LocalDate.of(2025, 12, 1), food.startDate) // month of the earliest imported entry
        val foodCats = runBlocking { target.budgetDao().categoryIds(food.id) }
        assertEquals(listOf(runBlocking { target.categoryDao().findByName(com.alifinance.paymaster.core.database.entity.CategoryKind.EXPENSE, "Food") }!!.id), foodCats)
        val trip = budgets["Trip"]!!
        assertEquals(BudgetPeriod.CUSTOM, trip.period); assertEquals("USD", trip.currencyCode)

        val goal = runBlocking { target.goalDao().observeAll().first() }.single()
        assertEquals("Car", goal.goal.name); assertEquals(10_000_000L, goal.goal.targetMinor)
        assertEquals(2_500_000L, goal.savedMinor); assertNull(goal.goal.completedAt)

        val all = runBlocking { target.scheduleDao().observeAll().first() }
        val schedules = all.filter { it.kind != ScheduleKind.TRANSFER }.associateBy { it.note }
        val rent = all.single { it.frequency == Frequency.MONTHLY && it.kind == ScheduleKind.EXPENSE }
        assertEquals(LocalDate.of(2026, 3, 31), rent.nextDate) // day 31, anchored so it never drifts
        assertEquals(LocalDate.of(2026, 3, 20), schedules["WEEK rule"]!!.nextDate) // Friday
        assertEquals(LocalDate.of(2027, 2, 28), schedules["YEAR rule"]!!.nextDate) // Feb 29 rule in a common year
        val tr = all.single { it.kind == ScheduleKind.TRANSFER }
        assertEquals(LocalDate.of(2026, 4, 1), tr.nextDate); assertEquals(10_000L, tr.toAmountMinor)
        // Nothing is due today, so starting the app does not repost what Paymaster already posted.
        assertTrue(runBlocking { target.scheduleDao().due(clock.today()) }.isEmpty())
    }

    @Test fun olderSchemaVersion56Imports() {
        val src = File(dir, "paymaster.db")
        PaymasterFixture.create(src, 56).use { db ->
            with(PaymasterFixture) {
                db.account("A1", "Wallet", "100.5", "EUR")
                db.tx("t1", "EXPENSES", "-10.25", "A1", ms(2020, 5, 5), accCur = "EUR")
            }
        }
        val r = runImport(src)
        assertEquals(56, r.sourceSchemaVersion)
        assertEquals(10_050L, balances()["Wallet"])
        assertEquals(1, r.count(Entity.TRANSACTIONS).imported)
    }

    // ---------------------------------------------------------------- container

    @Test fun readsEncryptedPbkWithoutChangingIt() {
        val db = File(dir, "paymaster.db"); PaymasterFixture.full(db)
        val pbk = File(dir, "Paymaster_2026-03-15.pbk"); PaymasterFixture.pbk(db, pbk)
        val before = pbk.readBytes()
        val out = pbk.inputStream().use { PaymasterBackupReader().extract(it, File(dir, "work")) }
        assertArrayEquals(db.readBytes(), out.readBytes())
        assertArrayEquals(before, pbk.readBytes())
        assertTrue(runImport(out).complete)
    }

    @Test fun acceptsBareDatabaseFile() {
        val db = File(dir, "paymaster.db"); PaymasterFixture.full(db)
        val out = db.inputStream().use { PaymasterBackupReader().extract(it, File(dir, "work")) }
        assertEquals(db.length(), out.length())
    }

    private fun expect(code: Code, block: () -> Unit) {
        try { block(); fail("expected $code") } catch (e: PaymasterBackupReader.ReadException) { assertEquals(code, e.code) }
    }

    @Test fun rejectsOtherFiles() {
        expect(Code.NOT_PAYMASTER_BACKUP) { PaymasterBackupReader().extract(ByteArrayInputStream("not a backup at all".toByteArray()), File(dir, "w1")) }
        val other = File(dir, "other.zip")
        ZipFile(other).addFile(File(dir, "x.txt").apply { writeText("hello") })
        expect(Code.NO_DATABASE_IN_BACKUP) { other.inputStream().use { PaymasterBackupReader().extract(it, File(dir, "w2")) } }
        val db = File(dir, "paymaster.db"); PaymasterFixture.full(db)
        val wrong = File(dir, "wrong.pbk"); PaymasterFixture.pbk(db, wrong, password = "something-else")
        expect(Code.CANNOT_DECRYPT) { wrong.inputStream().use { PaymasterBackupReader().extract(it, File(dir, "w3")) } }
    }

    @Test fun archivePathsCannotEscapeTheWorkFolder() {
        val db = File(dir, "src/paymaster.db").apply { parentFile!!.mkdirs() }; PaymasterFixture.full(db)
        val evil = File(dir, "evil.pbk")
        ZipFile(evil, "retsamyap".toCharArray()).addFile(db, ZipParameters().apply {
            fileNameInZip = "../../paymaster.db"; isEncryptFiles = true; encryptionMethod = EncryptionMethod.AES
        })
        val work = File(dir, "deep/work")
        val out = evil.inputStream().use { PaymasterBackupReader().extract(it, work) }
        assertEquals(File(work, "paymaster.db"), out)
        // "../../paymaster.db" from deep/work would land in this test's root folder.
        assertFalse(File(dir, "paymaster.db").exists())
        assertEquals(listOf("paymaster.db"), work.list()!!.toList())
    }

    @Test fun endToEndReplacesLiveDataThroughStagedRestore() {
        val src = File(dir, "paymaster.db"); PaymasterFixture.full(src)
        // A live database with existing data that the import must replace.
        val liveFile = File(dir, "live/paymaster-live.db").apply { parentFile!!.mkdirs() }
        var live: AppDatabase? = Room.databaseBuilder(context, AppDatabase::class.java, liveFile.absolutePath).allowMainThreadQueries().build()
        runBlocking { TestEnvAccounts.add(live!!, "Existing") }
        // Convert into a separate file, as PaymasterImportManager does.
        val converted = File(dir, "converted.db")
        val conv = Room.databaseBuilder(context, AppDatabase::class.java, converted.absolutePath).build()
        runBlocking { PaymasterImporter(clock, ZoneId.of("UTC")).import(src, conv, "EGP") }
        conv.close()
        val engine = BackupEngine(
            liveFile, File(dir, "live-att"), File(dir, "bk-work"), AppDatabase.VERSION, "t", AppDatabase.REQUIRED_TABLES,
            withWriteLock = { b -> live!!.runInTransaction { b() } }, closeDatabase = { live?.close(); live = null },
        )
        val staged = engine.stageDatabase(converted)
        assertEquals(4L, staged.manifest.counts["accounts"])
        engine.restore(staged)
        val reopened = Room.databaseBuilder(context, AppDatabase::class.java, liveFile.absolutePath).allowMainThreadQueries().build()
        val names = runBlocking { reopened.accountDao().all() }.map { it.name }.toSet()
        assertEquals(setOf("Card", "Cash USD", "Credit", "Old wallet"), names)
        assertNotNull(File(dir, "bk-work/previous/paymaster-live.db").takeIf { it.exists() })
        reopened.close()
    }
}

private object TestEnvAccounts {
    suspend fun add(db: AppDatabase, name: String) {
        db.accountDao().insert(com.alifinance.paymaster.core.database.entity.AccountEntity(name = name, type = AccountType.CASH, currencyCode = "EGP"))
    }
}
