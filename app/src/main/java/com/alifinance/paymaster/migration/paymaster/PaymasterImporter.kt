package com.alifinance.paymaster.migration.paymaster

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.room.withTransaction
import com.alifinance.paymaster.core.common.Money
import com.alifinance.paymaster.core.database.AppDatabase
import com.alifinance.paymaster.core.database.entity.AccountEntity
import com.alifinance.paymaster.core.database.entity.AccountType
import com.alifinance.paymaster.core.database.entity.BudgetCategoryEntity
import com.alifinance.paymaster.core.database.entity.BudgetEntity
import com.alifinance.paymaster.core.database.entity.BudgetPeriod
import com.alifinance.paymaster.core.database.entity.CategoryEntity
import com.alifinance.paymaster.core.database.entity.CategoryKind
import com.alifinance.paymaster.core.ui.PmIconCatalog
import com.alifinance.paymaster.core.database.entity.Frequency
import com.alifinance.paymaster.core.database.entity.GoalContributionEntity
import com.alifinance.paymaster.core.database.entity.GoalEntity
import com.alifinance.paymaster.core.database.entity.ProjectEntity
import com.alifinance.paymaster.core.database.entity.ProjectTransactionEntity
import com.alifinance.paymaster.core.database.entity.ScheduleKind
import com.alifinance.paymaster.core.database.entity.ScheduledTransactionEntity
import com.alifinance.paymaster.core.database.entity.SubcategoryEntity
import com.alifinance.paymaster.core.database.entity.TransactionEntity
import com.alifinance.paymaster.core.database.entity.TransactionType
import com.alifinance.paymaster.core.database.entity.TransferEntity
import com.alifinance.paymaster.domain.Clock
import com.alifinance.paymaster.domain.Recurrence
import com.alifinance.paymaster.migration.paymaster.PaymasterImportReport.Entity
import com.alifinance.paymaster.migration.paymaster.PaymasterImportReport.Note
import java.io.File
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Currency

/**
 * Maps a Paymaster 9.5 database (Room schema versions 56 to 94) into an empty Paymaster
 * Independent database. The source is opened read-only and never changed.
 *
 * Facts about the source format (from the 9.5 code and its bundled database):
 *  - Amounts are decimal TEXT. Expenses are negative, income positive, transfers positive.
 *  - Account.balance is the live balance: Paymaster adds every transaction to it.
 *  - A transfer is one row: account_id sends `amount`; transfer_id receives `amount` when the
 *    currencies match, otherwise `amount * price`, or `amount / price` when `reversed` is set.
 *  - Dates are epoch milliseconds with the row's own `timezone`.
 *  - Transactions embed a snapshot of their account and category, so history survives deletion.
 *  - Goals are Budget rows with budgetType 'GOAL' plus GoalOperation rows.
 *  - Projects (project_data) own a set of categories through NestedCategory(ownerId).
 *  - PeriodicTransaction: WEEK days 0..6 = Monday..Sunday, BIWEEK days 0..13 across two weeks,
 *    MONTH day = days + 1, QUARTER month-of-quarter = month and day = days + 1,
 *    YEAR month = month + 1 and day = days + 1.
 */
class PaymasterImporter(private val clock: Clock, private val systemZone: ZoneId = ZoneId.systemDefault()) {

    class UnsupportedSourceException(message: String) : Exception(message)

    suspend fun import(sourceFile: File, target: AppDatabase, fallbackCurrency: String): PaymasterImportReport {
        val src = SQLiteDatabase.openDatabase(sourceFile.path, null, SQLiteDatabase.OPEN_READONLY)
        try {
            val s = Source(src)
            if (!s.has("Account") || !s.has("TransactionTable")) throw UnsupportedSourceException("missing core tables")
            val run = Run(s, target, fallbackCurrency)
            target.withTransaction { run.execute() }
            return run.report(s.userVersion)
        } finally {
            src.close()
        }
    }

    // ------------------------------------------------------------------------------------ source

    private class Source(val db: SQLiteDatabase) {
        val userVersion: Int = db.rawQuery("PRAGMA user_version", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        private val tables: Set<String> = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
            buildSet { while (c.moveToNext()) add(c.getString(0)) }
        }
        private val columnCache = mutableMapOf<String, Set<String>>()

        fun has(table: String) = table in tables

        fun columns(table: String): Set<String> = columnCache.getOrPut(table) {
            db.rawQuery("PRAGMA table_info(\"$table\")", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(1)) } }
        }

        /** Reads only columns that exist in this schema version; missing ones read as null. */
        fun forEach(table: String, wanted: List<String>, where: String? = null, block: (Row) -> Unit) {
            if (!has(table)) return
            val present = wanted.filter { it in columns(table) }
            if (present.isEmpty()) return
            val sql = "SELECT " + present.joinToString(",") { "\"$it\"" } + " FROM \"$table\"" + (where?.let { " WHERE $it" } ?: "")
            db.rawQuery(sql, null).use { c ->
                val idx = present.associateWith { c.getColumnIndexOrThrow(it) }
                while (c.moveToNext()) block(Row(c, idx))
            }
        }
    }

    private class Row(private val c: Cursor, private val idx: Map<String, Int>) {
        fun str(col: String): String? = idx[col]?.let { if (c.isNull(it)) null else c.getString(it) }
        fun long(col: String): Long? = idx[col]?.let { if (c.isNull(it)) null else c.getLong(it) }
        fun int(col: String): Int? = long(col)?.toInt()
        fun bool(col: String): Boolean = (long(col) ?: 0L) != 0L
        fun dec(col: String): BigDecimal? = str(col)?.trim()?.takeIf { it.isNotEmpty() }?.let { runCatching { BigDecimal(it) }.getOrNull() }
    }

    // ------------------------------------------------------------------------------------ run

    private inner class Run(val s: Source, val db: AppDatabase, fallbackCurrency: String) {
        val fallback = fallbackCurrency.takeIf(::isIso) ?: "USD"
        val counts = Entity.entries.associateWith { intArrayOf(0, 0) }.toMutableMap()
        val notes = mutableMapOf<Note, Int>()
        fun found(e: Entity, n: Int = 1) { counts[e]!![0] += n }
        fun imported(e: Entity, n: Int = 1) { counts[e]!![1] += n }
        fun note(n: Note, k: Int = 1) { notes[n] = (notes[n] ?: 0) + k }

        // source account id -> target id and currency; live balances; shared (skipped) ids
        val accountIds = mutableMapOf<String, Long>()
        val accountCurrency = mutableMapOf<Long, String>()
        val liveBalance = mutableMapOf<Long, Long>()
        val movements = mutableMapOf<Long, Long>()
        val sharedAccounts = mutableSetOf<String>()
        var balancesMatched = 0

        // category definitions (source id -> def), from the Category table and from snapshots
        inner class CatDef(val title: String, val kind: CategoryKind, val parentId: String?, val color: Int, val live: Boolean, val ownedByOther: Boolean = false, val icon: String? = null)
        val catDefs = mutableMapOf<String, CatDef>()
        val resolvedCats = mutableMapOf<String, Pair<Long, Long?>>()
        val topByName = mutableMapOf<Pair<CategoryKind, String>, Long>()
        val subByName = mutableMapOf<Pair<Long, String>, Long>()

        val tagTitles = mutableMapOf<String, String>()
        val usdRates = mutableMapOf<String, BigDecimal>()

        // projects: target id -> (category source ids, (kind,title) pairs)
        inner class ProjectRule(val id: Long, val catIds: Set<String>, val titles: Set<Pair<String, String>>)
        val projectRules = mutableListOf<ProjectRule>()

        var earliest: LocalDate? = null

        suspend fun execute() {
            loadRates()
            loadTags()
            loadCategoryDefinitions()
            importAccounts()
            importProjects()
            importTransactions()
            settleOpeningBalances()
            importBudgetsAndGoals()
            importSchedules()
            importUnusedCategories()
            countFunds()
        }

        fun report(version: Int) = PaymasterImportReport(
            sourceSchemaVersion = version,
            entities = counts.mapValues { (_, v) -> PaymasterImportReport.Count(v[0], v[1]) },
            notes = notes.toMap(),
            balancesMatched = balancesMatched,
            balancesChecked = liveBalance.size,
        )

        // ---------------- helpers

        fun isIso(code: String?) = code != null && runCatching { Currency.getInstance(code) }.isSuccess

        fun currencyOrFallback(code: String?): String =
            if (isIso(code)) code!!.uppercase() else { note(Note.UNKNOWN_CURRENCY_REPLACED); fallback }

        fun minor(value: BigDecimal, currency: String): Long =
            value.setScale(Money.fractionDigits(currency), RoundingMode.HALF_UP).movePointRight(Money.fractionDigits(currency)).longValueExact()

        /**
         * Paymaster stores a chosen icon as a key such as IC_KEYBORD_FOOD. It is kept as-is so the
         * choice survives; keys this app has no picture for still fall back to the default look.
         */
        fun iconKey(raw: String?): String? {
            val key = raw?.trim()?.uppercase()?.takeIf { it.isNotEmpty() && it != "NONE" } ?: return null
            if (key !in PmIconCatalog.drawables) note(Note.ICON_WITHOUT_EQUIVALENT)
            return key
        }

        fun color(hex: String?): Int = runCatching {
            val h = hex!!.trim().removePrefix("#")
            when (h.length) {
                6 -> (0xFF000000L or h.toLong(16)).toInt()
                8 -> h.toLong(16).toInt()
                else -> 0
            }
        }.getOrDefault(0)

        fun date(ms: Long?, tz: String?): LocalDate {
            val zone = tz?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: systemZone
            return Instant.ofEpochMilli(ms ?: 0L).atZone(zone).toLocalDate()
        }

        fun isEntity(listType: String?) = listType == null || listType.isEmpty() || listType == "ENTITY"

        /** Amount received for a transfer of [amount] from [from] to [to] currency. */
        fun received(amount: BigDecimal, from: String, to: String, price: BigDecimal?, reversed: Boolean): BigDecimal? {
            if (from == to) return amount
            if (price != null && price.signum() > 0) {
                return if (reversed) amount.divide(price, MathContext.DECIMAL64) else amount.multiply(price)
            }
            return null
        }

        /** Converts using the backup's saved rates (quote per USD), or null when unknown. */
        fun estimate(amount: BigDecimal, from: String, to: String): BigDecimal? {
            val f = if (from == "USD") BigDecimal.ONE else usdRates[from] ?: return null
            val t = if (to == "USD") BigDecimal.ONE else usdRates[to] ?: return null
            if (f.signum() <= 0) return null
            return amount.multiply(t).divide(f, MathContext.DECIMAL64)
        }

        fun loadRates() {
            s.forEach("CurrencyPair", listOf("baseCode", "quoteCode", "price")) { r ->
                val q = r.str("quoteCode")?.uppercase() ?: return@forEach
                if ((r.str("baseCode") ?: "USD").uppercase() == "USD") r.dec("price")?.let { usdRates[q] = it }
            }
        }

        fun loadTags() {
            s.forEach("Tag", listOf("id", "title")) { r -> r.str("id")?.let { id -> r.str("title")?.let { tagTitles[id] = it } } }
        }

        fun kindOf(type: String?): CategoryKind? = when (type?.uppercase()) {
            "EXPENSE", "EXPENSES" -> CategoryKind.EXPENSE
            "INCOME", "INCOMES" -> CategoryKind.INCOME
            else -> null
        }

        fun loadCategoryDefinitions() {
            s.forEach("Category", listOf("id", "title", "type", "parentId", "color", "memberId", "image")) { r ->
                val id = r.str("id") ?: return@forEach
                val kind = kindOf(r.str("type")) ?: return@forEach
                catDefs[id] = CatDef(
                    r.str("title")?.trim().orEmpty().ifEmpty { "?" }, kind, r.str("parentId"), color(r.str("color")),
                    live = true, ownedByOther = !r.str("memberId").isNullOrEmpty(), icon = r.str("image"),
                )
            }
            // Snapshots keep deleted categories that history still uses.
            fun snapshot(table: String, p: String) = s.forEach(
                table, listOf("${p}id", "${p}title", "${p}type", "${p}parentId", "${p}color"),
            ) { r ->
                val id = r.str("${p}id") ?: return@forEach
                if (id in catDefs) return@forEach
                val kind = kindOf(r.str("${p}type")) ?: return@forEach
                catDefs[id] = CatDef(r.str("${p}title")?.trim().orEmpty().ifEmpty { "?" }, kind, r.str("${p}parentId"), color(r.str("${p}color")), live = false)
            }
            snapshot("TransactionTable", "category_")
            snapshot("NestedCategory", "category_")
            snapshot("PeriodicTransaction", "transaction_category_")
        }

        /** Returns (category id, subcategory id) in the target database, creating them on first use. */
        suspend fun resolveCategory(sourceId: String?): Pair<Long, Long?>? {
            if (sourceId == null) return null
            resolvedCats[sourceId]?.let { return it }
            val def = catDefs[sourceId] ?: return null
            val parent = def.parentId?.let { catDefs[it] }?.takeIf { it.kind == def.kind }
            val result = if (parent != null) {
                val top = topCategory(parent)
                top to subCategory(top, def)
            } else topCategory(def) to null
            resolvedCats[sourceId] = result
            return result
        }

        suspend fun topCategory(d: CatDef): Long {
            val key = d.kind to d.title.lowercase()
            topByName[key]?.let { return it }
            val id = db.categoryDao().insert(CategoryEntity(name = d.title, kind = d.kind, color = d.color, archived = !d.live, icon = iconKey(d.icon)))
            if (!d.live) note(Note.RESTORED_DELETED_CATEGORIES)
            found(Entity.CATEGORIES); imported(Entity.CATEGORIES)
            topByName[key] = id
            return id
        }

        suspend fun subCategory(top: Long, d: CatDef): Long {
            val key = top to d.title.lowercase()
            subByName[key]?.let { return it }
            val id = db.categoryDao().insertSubcategory(SubcategoryEntity(categoryId = top, name = d.title, archived = !d.live))
            if (!d.live) note(Note.RESTORED_DELETED_CATEGORIES)
            found(Entity.CATEGORIES); imported(Entity.CATEGORIES)
            subByName[key] = id
            return id
        }

        /** Categories the user defined but never used still come across, so nothing they set up is lost. */
        suspend fun importUnusedCategories() {
            catDefs.filter { (_, d) -> d.live && !d.ownedByOther }.keys.toList().forEach { resolveCategory(it) }
            val others = catDefs.filter { (id, d) -> d.ownedByOther && id !in resolvedCats }.size
            if (others > 0) { found(Entity.CATEGORIES, others); note(Note.SKIPPED_MEMBER_CATEGORIES, others) }
        }

        // ---------------- accounts

        suspend fun importAccounts() {
            val excluded = mutableSetOf<String>()
            s.forEach("unbalance_account", listOf("id", "balanceExcluded")) { r -> if (r.bool("balanceExcluded")) r.str("id")?.let(excluded::add) }
            val rows = mutableListOf<AccountEntity>()
            val meta = mutableListOf<Pair<String, BigDecimal>>()
            s.forEach(
                "Account",
                listOf("id", "title", "balance", "currencyCode", "empty", "orderIndex", "color", "member_id", "overdraft", "account_type", "image"),
            ) { r ->
                val id = r.str("id") ?: return@forEach
                val type = r.str("account_type")
                // Separators are list headings in Paymaster's UI, not accounts.
                if (!isEntity(type) || (type.isNullOrEmpty() && r.bool("empty"))) return@forEach
                found(Entity.ACCOUNTS)
                if (!r.str("member_id").isNullOrEmpty()) { sharedAccounts += id; note(Note.SKIPPED_SHARED_ACCOUNTS); return@forEach }
                val currency = currencyOrFallback(r.str("currencyCode"))
                val overdraft = r.dec("overdraft")?.takeIf { it.signum() > 0 }
                rows += AccountEntity(
                    name = r.str("title")?.trim().orEmpty().ifEmpty { "Account" },
                    type = if (overdraft != null) AccountType.CREDIT else AccountType.CASH,
                    currencyCode = currency,
                    creditLimitMinor = overdraft?.let { minor(it, currency) },
                    color = color(r.str("color")),
                    includeInTotal = id !in excluded,
                    icon = iconKey(r.str("image")),
                    sortOrder = r.int("orderIndex") ?: 0,
                )
                meta += id to (r.dec("balance") ?: BigDecimal.ZERO)
            }
            rows.zip(meta).forEach { (entity, m) ->
                val newId = db.accountDao().insert(entity)
                accountIds[m.first] = newId
                accountCurrency[newId] = entity.currencyCode
                liveBalance[newId] = minor(m.second, entity.currencyCode)
                imported(Entity.ACCOUNTS)
            }
        }

        /** Live account, or an archived stand-in rebuilt from the row's snapshot when it was deleted. */
        suspend fun account(id: String?, row: Snap, prefix: String): Long? {
            if (id == null || id in sharedAccounts) return null
            accountIds[id]?.let { return it }
            val currency = currencyOrFallback(row.str("${prefix}currencyCode"))
            val newId = db.accountDao().insert(
                AccountEntity(
                    name = row.str("${prefix}title")?.trim().orEmpty().ifEmpty { "Deleted account" },
                    type = AccountType.CASH, currencyCode = currency, color = color(row.str("${prefix}color")),
                    includeInTotal = false, archived = true,
                ),
            )
            accountIds[id] = newId
            accountCurrency[newId] = currency
            note(Note.RESTORED_DELETED_ACCOUNTS)
            found(Entity.ACCOUNTS); imported(Entity.ACCOUNTS)
            return newId
        }

        // ---------------- projects

        suspend fun importProjects() {
            val members = mutableMapOf<String, MutableList<Pair<String?, Pair<String, String>?>>>()
            s.forEach("NestedCategory", listOf("ownerId", "category_id", "category_title", "category_type")) { r ->
                val owner = r.str("ownerId") ?: return@forEach
                val t = r.str("category_title"); val k = r.str("category_type")
                members.getOrPut(owner) { mutableListOf() } += r.str("category_id") to (if (t != null && k != null) (k.uppercase() to t.lowercase()) else null)
            }
            val defs = mutableListOf<Pair<String, ProjectEntity>>()
            s.forEach("project_data", listOf("id", "title", "currencyCode", "color", "separatorListItemType", "orderIndex")) { r ->
                val id = r.str("id") ?: return@forEach
                if (!isEntity(r.str("separatorListItemType"))) return@forEach
                found(Entity.PROJECTS)
                defs += id to ProjectEntity(
                    name = r.str("title")?.trim().orEmpty().ifEmpty { "Project" },
                    currencyCode = currencyOrFallback(r.str("currencyCode")),
                    color = color(r.str("color")),
                )
            }
            for ((sourceId, p) in defs) {
                val newId = db.projectDao().insert(p)
                val m = members[sourceId].orEmpty()
                projectRules += ProjectRule(newId, m.mapNotNull { it.first }.toSet(), m.mapNotNull { it.second }.toSet())
                imported(Entity.PROJECTS)
            }
        }

        fun projectFor(catId: String?, parentId: String?, kind: String?, title: String?): List<Long> {
            if (projectRules.isEmpty()) return emptyList()
            val key = if (kind != null && title != null) kind.uppercase().removeSuffix("S") to title.lowercase() else null
            return projectRules.filter { r ->
                (catId != null && catId in r.catIds) || (parentId != null && parentId in r.catIds) ||
                    (key != null && r.titles.any { (k, t) -> k.removeSuffix("S") == key.first && t == key.second })
            }.map { it.id }
        }

        // ---------------- transactions

        suspend fun importTransactions() {
            val tagCols = (listOf("tag_") + (2..5).map { "tag${it}_" }).flatMap { listOf("${it}id", "${it}title") }
            val cols = listOf(
                "id", "amount", "date", "comment", "type", "createdAt", "timezone", "price", "reversed",
                "account_id", "account_title", "account_currencyCode", "account_color",
                "transfer_id", "transfer_title", "transfer_currencyCode", "transfer_color",
                "category_id", "category_title", "category_type", "category_parentId",
            ) + tagCols
            s.forEach("TransactionTable", cols, "type IS NULL OR type != 'DIVIDER'") { r -> pending += r.snapshot(cols) }
            for (r in pending) importOne(r)
            pending.clear()
        }

        val pending = mutableListOf<Snap>()

        suspend fun importOne(r: Snap) {
            val type = r.str("type")
            val isTransfer = type == "TRANSFER"
            found(if (isTransfer) Entity.TRANSFERS else Entity.TRANSACTIONS)
            if (type != "TRANSFER" && type != "EXPENSES" && type != "INCOMES") { note(Note.SKIPPED_UNKNOWN_TYPE); return }
            val amount = r.dec("amount")
            if (amount == null || amount.signum() == 0) { note(Note.SKIPPED_ZERO_AMOUNT); return }
            val fromId = r.str("account_id")
            if (fromId in sharedAccounts || (isTransfer && r.str("transfer_id") in sharedAccounts)) { note(Note.SKIPPED_TX_ON_SHARED_ACCOUNTS); return }
            val from = account(fromId, r, "account_") ?: run { note(Note.SKIPPED_TX_ON_SHARED_ACCOUNTS); return }
            val day = date(r.long("date"), r.str("timezone"))
            if (earliest == null || day.isBefore(earliest)) earliest = day
            val created = r.long("createdAt")?.takeIf { it > 0 } ?: clock.nowMillis()
            val comment = r.str("comment")?.trim().orEmpty()
            val tags = listOf("tag_", "tag2_", "tag3_", "tag4_", "tag5_")
                .mapNotNull { p -> r.str("${p}title") ?: r.str("${p}id")?.let(tagTitles::get) }.distinct()
            if (tags.isNotEmpty()) note(Note.TAGS_KEPT_IN_DESCRIPTION)
            val (note, description) = splitComment(comment, tags)

            if (isTransfer) {
                val to = account(r.str("transfer_id"), r, "transfer_") ?: run { note(Note.SKIPPED_TX_ON_SHARED_ACCOUNTS); return }
                if (to == from) { note(Note.SKIPPED_TRANSFER_SAME_ACCOUNT); return }
                val sent = amount.abs()
                val fromCur = accountCurrency[from]!!
                val toCur = accountCurrency[to]!!
                val recv = received(sent, fromCur, toCur, r.dec("price"), r.bool("reversed"))
                    ?: estimate(sent, fromCur, toCur)?.also { note(Note.TRANSFER_RATE_ESTIMATED) }
                    ?: sent.also { note(Note.TRANSFER_RATE_MISSING) }
                val sentMinor = minor(sent, fromCur)
                val recvMinor = minor(recv, toCur).coerceAtLeast(1)
                val tid = db.transactionDao().insertTransfer(
                    TransferEntity(fromAccountId = from, toAccountId = to, fromAmountMinor = sentMinor, toAmountMinor = recvMinor, date = day, note = note, createdAt = created),
                )
                db.transactionDao().insert(TransactionEntity(type = TransactionType.TRANSFER_OUT, accountId = from, amountMinor = sentMinor, date = day, note = note, description = description, transferId = tid, createdAt = created, updatedAt = created))
                db.transactionDao().insert(TransactionEntity(type = TransactionType.TRANSFER_IN, accountId = to, amountMinor = recvMinor, date = day, note = note, description = description, transferId = tid, createdAt = created, updatedAt = created))
                movements[from] = (movements[from] ?: 0) - sentMinor
                movements[to] = (movements[to] ?: 0) + recvMinor
                imported(Entity.TRANSFERS)
                return
            }

            // The sign decides the direction so the account balance always matches Paymaster.
            val txType = if (amount.signum() < 0) TransactionType.EXPENSE else TransactionType.INCOME
            val declared = if (type == "EXPENSES") TransactionType.EXPENSE else TransactionType.INCOME
            if (declared != txType) note(Note.TYPE_FOLLOWS_SIGN)
            var cat = resolveCategory(r.str("category_id"))
            if (cat != null) {
                val wanted = if (txType == TransactionType.EXPENSE) CategoryKind.EXPENSE else CategoryKind.INCOME
                if (catDefs[r.str("category_id")]?.kind != wanted) { cat = null; note(Note.CATEGORY_KIND_MISMATCH_DROPPED) }
            }
            val cur = accountCurrency[from]!!
            val value = minor(amount.abs(), cur)
            if (value == 0L) { note(Note.SKIPPED_ZERO_AMOUNT); return }
            val txId = db.transactionDao().insert(
                TransactionEntity(
                    type = txType, accountId = from, amountMinor = value, categoryId = cat?.first, subcategoryId = cat?.second,
                    date = day, note = note, description = description, createdAt = created, updatedAt = created,
                ),
            )
            movements[from] = (movements[from] ?: 0) + if (txType == TransactionType.INCOME) value else -value
            val projects = projectFor(r.str("category_id"), r.str("category_parentId"), r.str("category_type"), r.str("category_title"))
            if (projects.size > 1) note(Note.TX_IN_SEVERAL_PROJECTS)
            projects.firstOrNull()?.let { db.transactionDao().setProject(ProjectTransactionEntity(it, txId)) }
            imported(Entity.TRANSACTIONS)
        }

        fun splitComment(comment: String, tags: List<String>): Pair<String, String> {
            val firstLine = comment.lineSequence().firstOrNull().orEmpty().trim()
            val short = if (firstLine.length <= 120) firstLine else firstLine.take(117) + "..."
            val rest = if (short == comment) "" else comment
            val tagText = tags.joinToString(" ") { "#" + it.replace(' ', '_') }
            return short to listOf(rest, tagText).filter { it.isNotBlank() }.joinToString("\n")
        }

        /** Opening = Paymaster's live balance minus all imported movements, so balances match exactly. */
        suspend fun settleOpeningBalances() {
            for ((acc, balance) in liveBalance) {
                val opening = balance - (movements[acc] ?: 0)
                db.accountDao().get(acc)?.let { db.accountDao().update(it.copy(openingBalanceMinor = opening)) }
            }
            val computed = db.accountDao().allWithBalances().associate { it.account.id to it.balanceMinor }
            balancesMatched = liveBalance.count { (id, b) -> computed[id] == b }
        }

        // ---------------- budgets and goals

        suspend fun importBudgetsAndGoals() {
            val budgetCats = mutableMapOf<String, MutableList<String>>()
            s.forEach("NestedCategory", listOf("ownerId", "category_id")) { r ->
                val o = r.str("ownerId") ?: return@forEach
                r.str("category_id")?.let { budgetCats.getOrPut(o) { mutableListOf() } += it }
            }
            data class B(val id: String, val title: String, val amount: BigDecimal?, val period: String?, val currency: String?, val type: String?, val start: Long?, val end: Long?, val color: Int)
            val budgets = mutableListOf<B>()
            s.forEach(
                "Budget",
                listOf("id", "title", "amount", "period", "currencyCode", "budgetType", "budget_list_type", "startTime", "endTime", "color"),
            ) { r ->
                if (!isEntity(r.str("budget_list_type"))) return@forEach
                budgets += B(
                    r.str("id") ?: return@forEach, r.str("title")?.trim().orEmpty().ifEmpty { "Budget" }, r.dec("amount"),
                    r.str("period"), r.str("currencyCode"), r.str("budgetType"), r.long("startTime"), r.long("endTime"), color(r.str("color")),
                )
            }
            val anchorDay = earliest ?: clock.today()
            for (b in budgets) {
                if (b.type == "GOAL") { importGoal(b.id, b.title, b.amount, b.currency, b.end, b.color); continue }
                found(Entity.BUDGETS)
                if (b.type == "TAG_BUDGET") { note(Note.SKIPPED_TAG_BUDGETS); continue }
                val amount = b.amount?.abs()?.takeIf { it.signum() > 0 }
                if (amount == null) { note(Note.SKIPPED_ZERO_AMOUNT); continue }
                val currency = currencyOrFallback(b.currency)
                val (period, start, end) = when {
                    b.type == "ONE_TIME_BUDGET" || b.period == "ONE_SHOT" -> {
                        val st = b.start?.takeIf { it > 0 }
                        val en = b.end?.takeIf { st != null && it > st }
                        if (st == null || en == null) { note(Note.SKIPPED_UNSUPPORTED_BUDGET_PERIOD); continue }
                        Triple(BudgetPeriod.CUSTOM, date(st, null), date(en, null))
                    }
                    b.period == "MONTH" -> Triple(BudgetPeriod.MONTHLY, anchorDay.withDayOfMonth(1), null)
                    b.period == "WEEK" -> Triple(BudgetPeriod.WEEKLY, anchorDay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), null)
                    b.period == "YEAR" -> Triple(BudgetPeriod.YEARLY, anchorDay.withDayOfYear(1), null)
                    else -> { note(Note.SKIPPED_UNSUPPORTED_BUDGET_PERIOD); continue }
                }
                val cats = budgetCats[b.id].orEmpty().mapNotNull { sid ->
                    val def = catDefs[sid] ?: return@mapNotNull null
                    if (def.kind != CategoryKind.EXPENSE) return@mapNotNull null
                    if (def.parentId != null && catDefs[def.parentId] != null) note(Note.BUDGET_SUBCATEGORY_WIDENED)
                    resolveCategory(sid)?.first
                }.distinct()
                val id = db.budgetDao().insert(
                    BudgetEntity(name = b.title, amountMinor = minor(amount, currency), currencyCode = currency, period = period, startDate = start, endDate = end),
                )
                db.budgetDao().insertCategories(cats.map { BudgetCategoryEntity(id, it) })
                imported(Entity.BUDGETS)
            }
        }

        suspend fun importGoal(sourceId: String, title: String, target: BigDecimal?, currencyCode: String?, end: Long?, color: Int) {
            found(Entity.GOALS)
            val currency = currencyOrFallback(currencyCode)
            val targetMinor = target?.abs()?.let { minor(it, currency) }?.takeIf { it > 0 } ?: 1L
            val goalId = db.goalDao().insert(
                GoalEntity(name = title, targetMinor = targetMinor, currencyCode = currency, targetDate = end?.takeIf { it > 0 }?.let { date(it, null) }, color = color),
            )
            imported(Entity.GOALS)
            var saved = 0L
            s.forEach(
                "GoalOperation",
                listOf("operationType", "date", "amount", "goalId", "price", "reversed", "operation_currency_quoteCode", "goal_currency_quoteCode"),
                "goalId = '" + sourceId.replace("'", "''") + "'",
            ) { r -> goalOps += r.snapshot(listOf("operationType", "date", "amount", "price", "reversed", "operation_currency_quoteCode")) }
            for (op in goalOps) {
                found(Entity.GOAL_OPERATIONS)
                var amount = op.dec("amount") ?: continue
                val opCur = op.str("operation_currency_quoteCode")?.uppercase()
                if (opCur != null && opCur != currency && isIso(opCur)) {
                    val price = op.dec("price")?.takeIf { it.signum() > 0 }
                    amount = (price?.let { if (op.bool("reversed")) amount.divide(it, MathContext.DECIMAL64) else amount.multiply(it) } ?: estimate(amount, opCur, currency) ?: amount)
                    note(Note.GOAL_OPERATION_CONVERTED)
                }
                val signed = when (op.str("operationType")) {
                    "REPLENISHMENT", "EXECUTION" -> amount.abs()
                    "EXPENSE" -> amount.abs().negate()
                    else -> amount // adjustments carry their own sign
                }
                val m = minor(signed, currency)
                if (m == 0L) continue
                db.goalDao().insertContribution(GoalContributionEntity(goalId = goalId, amountMinor = m, date = date(op.long("date"), null), note = "Paymaster"))
                saved += m
                imported(Entity.GOAL_OPERATIONS)
            }
            goalOps.clear()
            if (saved >= targetMinor) db.goalDao().get(goalId)?.let { db.goalDao().update(it.copy(completedAt = clock.nowMillis())) }
        }

        val goalOps = mutableListOf<Snap>()

        // ---------------- schedules

        suspend fun importSchedules() {
            val cols = listOf(
                "period", "month", "days", "biweekStart", "transaction_amount", "transaction_date", "transaction_comment",
                "transaction_type", "transaction_price", "transaction_reversed", "transaction_timezone",
                "transaction_account_id", "transaction_account_title", "transaction_account_currencyCode", "transaction_account_color",
                "transaction_transfer_id", "transaction_category_id",
            )
            val rows = mutableListOf<Snap>()
            s.forEach("PeriodicTransaction", cols) { rows += it.snapshot(cols) }
            for (r in rows) {
                found(Entity.SCHEDULES)
                val amount = r.dec("transaction_amount")?.takeIf { it.signum() != 0 }
                if (amount == null) { note(Note.SKIPPED_ZERO_AMOUNT); continue }
                val from = r.str("transaction_account_id")?.let { accountIds[it] }
                if (from == null) { note(Note.SKIPPED_SCHEDULE_ACCOUNT_MISSING); continue }
                val type = r.str("transaction_type")
                val kind = when {
                    type == "TRANSFER" -> ScheduleKind.TRANSFER
                    amount.signum() < 0 -> ScheduleKind.EXPENSE
                    else -> ScheduleKind.INCOME
                }
                val to = if (kind == ScheduleKind.TRANSFER) r.str("transaction_transfer_id")?.let { accountIds[it] } else null
                if (kind == ScheduleKind.TRANSFER && (to == null || to == from)) { note(Note.SKIPPED_SCHEDULE_ACCOUNT_MISSING); continue }
                val rule = rule(r)
                if (rule == null) { note(Note.SKIPPED_UNSUPPORTED_SCHEDULE); continue }
                val cur = accountCurrency[from]!!
                val toAmount = to?.let { t ->
                    val tc = accountCurrency[t]!!
                    val recv = received(amount.abs(), cur, tc, r.dec("transaction_price"), r.bool("transaction_reversed")) ?: estimate(amount.abs(), cur, tc) ?: amount.abs()
                    minor(recv, tc)
                }
                var cat: Pair<Long, Long?>? = null
                if (kind != ScheduleKind.TRANSFER) {
                    val wanted = if (kind == ScheduleKind.EXPENSE) CategoryKind.EXPENSE else CategoryKind.INCOME
                    val sid = r.str("transaction_category_id")
                    if (sid != null && catDefs[sid]?.kind == wanted) cat = resolveCategory(sid)
                }
                db.scheduleDao().insert(
                    ScheduledTransactionEntity(
                        kind = kind, accountId = from, toAccountId = to, amountMinor = minor(amount.abs(), cur), toAmountMinor = toAmount,
                        categoryId = cat?.first, subcategoryId = cat?.second, note = r.str("transaction_comment")?.trim().orEmpty(),
                        frequency = rule.frequency, interval = rule.interval, startDate = rule.anchor, nextDate = rule.next,
                        occurrencesDone = rule.done, autoPost = true, notify = true,
                    ),
                )
                imported(Entity.SCHEDULES)
            }
        }

        inner class Rule(val frequency: Frequency, val interval: Int, val anchor: LocalDate, val done: Int, val next: LocalDate)

        /**
         * Builds an anchor on the exact rule day, then skips to the first occurrence after today so
         * nothing Paymaster already posted is posted twice. Anchoring on the real day (e.g. the 31st)
         * keeps month-end rules from drifting after a short month.
         */
        fun rule(r: Snap): Rule? {
            val today = clock.today()
            val days = r.int("days") ?: 0
            val month = r.int("month") ?: 0
            val (freq, interval, anchor) = when (r.str("period")) {
                "DAY" -> Triple(Frequency.DAILY, 1, today)
                "WEEK" -> Triple(Frequency.WEEKLY, 1, today.with(TemporalAdjusters.previousOrSame(DayOfWeek.of(days.mod(7) + 1))))
                "BIWEEK" -> {
                    val base = r.long("biweekStart") ?: r.long("transaction_date") ?: return null
                    val monday = date(base, r.str("transaction_timezone")).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    Triple(Frequency.WEEKLY, 2, monday.plusDays(days.coerceIn(0, 13).toLong()))
                }
                "MONTH" -> Triple(Frequency.MONTHLY, 1, LocalDate.of(2000, 1, (days + 1).coerceIn(1, 31)))
                "QUARTER" -> {
                    val m = month.coerceIn(0, 2) + 1
                    val first = LocalDate.of(2000, m, 1)
                    Triple(Frequency.MONTHLY, 3, first.withDayOfMonth((days + 1).coerceIn(1, first.lengthOfMonth())))
                }
                "YEAR" -> {
                    val first = LocalDate.of(2000, month.coerceIn(0, 11) + 1, 1) // 2000 is a leap year, so Feb 29 survives
                    Triple(Frequency.YEARLY, 1, first.withDayOfMonth((days + 1).coerceIn(1, first.lengthOfMonth())))
                }
                else -> return null
            }
            var n = 0
            var next = Recurrence.occurrence(anchor, freq, interval, 0)
            // Jump close first so daily rules anchored long ago stay cheap, then step exactly.
            while (!next.isAfter(today)) {
                n++
                next = Recurrence.occurrence(anchor, freq, interval, n)
            }
            return Rule(freq, interval, anchor, n, next)
        }

        fun countFunds() {
            var n = 0
            s.forEach("Fund", listOf("id", "separatorListItemType")) { r -> if (isEntity(r.str("separatorListItemType"))) n++ }
            if (n > 0) note(Note.SKIPPED_FUNDS, n)
        }
    }

    /** Detached copy of the columns of one row, so rows can be processed after the cursor closes. */
    private class Snap(private val values: Map<String, Any?>) {
        fun str(c: String) = values[c] as String?
        fun long(c: String) = values[c] as Long?
        fun int(c: String) = long(c)?.toInt()
        fun bool(c: String) = (long(c) ?: 0L) != 0L
        fun dec(c: String): BigDecimal? = str(c)?.trim()?.takeIf { it.isNotEmpty() }?.let { runCatching { BigDecimal(it) }.getOrNull() }
    }

    private fun Row.snapshot(cols: List<String>): Snap {
        val m = HashMap<String, Any?>(cols.size)
        for (c in cols) {
            val asLong = long(c)
            m[c] = when {
                asLong == null -> null
                c in NUMERIC -> asLong
                else -> str(c)
            }
        }
        return Snap(m)
    }

    private companion object {
        val NUMERIC = setOf("date", "createdAt", "reversed", "month", "days", "biweekStart", "transaction_date", "transaction_reversed")
    }
}
