package com.alifinance.paymaster.data

import androidx.room.withTransaction
import com.alifinance.paymaster.core.common.DateRange
import com.alifinance.paymaster.core.database.AppDatabase
import com.alifinance.paymaster.core.database.entity.BudgetCategoryEntity
import com.alifinance.paymaster.core.database.entity.BudgetEntity
import com.alifinance.paymaster.core.database.entity.BudgetPeriod
import com.alifinance.paymaster.core.database.entity.GoalContributionEntity
import com.alifinance.paymaster.core.database.entity.GoalEntity
import com.alifinance.paymaster.core.database.entity.ProjectEntity
import com.alifinance.paymaster.core.database.entity.ScheduleKind
import com.alifinance.paymaster.core.database.entity.ScheduledTransactionEntity
import com.alifinance.paymaster.core.database.entity.TransactionType
import com.alifinance.paymaster.core.database.model.GoalWithProgress
import com.alifinance.paymaster.core.database.model.ProjectWithTotals
import com.alifinance.paymaster.domain.BudgetPeriods
import com.alifinance.paymaster.domain.BudgetStatus
import com.alifinance.paymaster.domain.Clock
import com.alifinance.paymaster.domain.Recurrence
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

data class PostedOccurrence(val scheduleId: Long, val date: LocalDate, val transactionId: Long)

@Singleton
class ScheduleRepository @Inject constructor(
    private val db: AppDatabase,
    private val transactions: TransactionRepository,
    private val clock: Clock,
) {
    private val dao = db.scheduleDao()

    fun observeAll(): Flow<List<ScheduledTransactionEntity>> = dao.observeAll()
    fun observeUpcoming(days: Long = 30) = clock.today().let { dao.observeUpcoming(it, it.plusDays(days)) }
    suspend fun get(id: Long) = dao.get(id)

    suspend fun save(s: ScheduledTransactionEntity): Long {
        require(s.amountMinor > 0, ValidationException.Reason.AMOUNT_NOT_POSITIVE)
        require(s.interval in 1..999, ValidationException.Reason.INTERVAL_INVALID)
        require(s.endDate == null || !s.endDate.isBefore(s.startDate), ValidationException.Reason.END_BEFORE_START)
        if (s.kind == ScheduleKind.TRANSFER) {
            require(s.toAccountId != null, ValidationException.Reason.ACCOUNT_REQUIRED)
            require(s.toAccountId != s.accountId, ValidationException.Reason.SAME_ACCOUNT)
        }
        val existing = if (s.id != 0L) dao.get(s.id) else null
        // Editing the start date or rule resets the position; otherwise keep progress.
        val ruleChanged = existing == null || existing.startDate != s.startDate || existing.frequency != s.frequency || existing.interval != s.interval
        val done = if (ruleChanged) 0 else existing!!.occurrencesDone
        val clean = s.copy(
            note = s.note.trim(),
            toAccountId = if (s.kind == ScheduleKind.TRANSFER) s.toAccountId else null,
            toAmountMinor = if (s.kind == ScheduleKind.TRANSFER) (s.toAmountMinor ?: s.amountMinor) else null,
            categoryId = if (s.kind == ScheduleKind.TRANSFER) null else s.categoryId,
            subcategoryId = if (s.kind == ScheduleKind.TRANSFER) null else s.subcategoryId,
            occurrencesDone = done,
        ).let { it.copy(nextDate = Recurrence.nextDate(it, done)) }
        return if (clean.id == 0L) dao.insert(clean) else { dao.update(clean); clean.id }
    }

    suspend fun delete(id: Long) = dao.delete(id)
    suspend fun setPaused(id: Long, paused: Boolean) = dao.setPaused(id, paused)

    /** Moves the schedule past its next occurrence without posting anything. */
    suspend fun skipNext(id: Long) = db.withTransaction {
        val s = dao.get(id) ?: return@withTransaction
        if (s.nextDate == null) return@withTransaction
        val done = s.occurrencesDone + 1
        dao.update(s.copy(occurrencesDone = done, nextDate = Recurrence.nextDate(s, done)))
    }

    /** Posts the next occurrence now, regardless of its date. */
    suspend fun postNext(id: Long): PostedOccurrence? = db.withTransaction {
        val s = dao.get(id) ?: return@withTransaction null
        val date = s.nextDate ?: return@withTransaction null
        val txId = post(s, date)
        val done = s.occurrencesDone + 1
        dao.update(s.copy(occurrencesDone = done, nextDate = Recurrence.nextDate(s, done)))
        PostedOccurrence(s.id, date, txId)
    }

    /**
     * Generates every due occurrence (catching up missed days) for auto-post schedules.
     * Each schedule is processed in its own DB transaction so a failure in one does not block others.
     * Returns posted occurrences plus manual schedules that are due and need the user's attention.
     */
    suspend fun processDue(today: LocalDate = clock.today()): Pair<List<PostedOccurrence>, List<ScheduledTransactionEntity>> {
        val posted = mutableListOf<PostedOccurrence>()
        val reminders = mutableListOf<ScheduledTransactionEntity>()
        for (s in dao.due(today)) {
            if (!s.autoPost) { reminders += s; continue }
            runCatching {
                db.withTransaction {
                    val fresh = dao.get(s.id) ?: return@withTransaction
                    val dates = Recurrence.dueDates(fresh, today)
                    for (d in dates) posted += PostedOccurrence(fresh.id, d, post(fresh, d))
                    val done = fresh.occurrencesDone + dates.size
                    dao.update(fresh.copy(occurrencesDone = done, nextDate = Recurrence.nextDate(fresh, done)))
                }
            }
        }
        return posted to reminders
    }

    private suspend fun post(s: ScheduledTransactionEntity, date: LocalDate): Long = when (s.kind) {
        ScheduleKind.TRANSFER -> transactions.saveTransfer(
            TransferDraft(
                fromAccountId = s.accountId, toAccountId = s.toAccountId!!, fromAmountMinor = s.amountMinor,
                toAmountMinor = s.toAmountMinor ?: s.amountMinor, date = date, note = s.note, scheduleId = s.id,
            ),
        )
        else -> transactions.save(
            TransactionDraft(
                type = if (s.kind == ScheduleKind.INCOME) TransactionType.INCOME else TransactionType.EXPENSE,
                accountId = s.accountId, amountMinor = s.amountMinor, categoryId = s.categoryId,
                subcategoryId = s.subcategoryId, date = date, note = s.note, projectId = s.projectId, scheduleId = s.id,
            ),
        )
    }
}

data class BudgetOverview(
    val budget: BudgetEntity,
    val categoryIds: List<Long>,
    val status: BudgetStatus,
)

@Singleton
class BudgetRepository @Inject constructor(
    private val db: AppDatabase,
    private val clock: Clock,
) {
    private val dao = db.budgetDao()

    fun observeBudgets() = dao.observeAll()
    fun observeLinks() = dao.observeAllLinks()
    suspend fun get(id: Long) = dao.get(id)
    suspend fun categoryIds(id: Long) = dao.categoryIds(id)

    suspend fun save(b: BudgetEntity, categoryIds: List<Long>): Long {
        require(b.name.isNotBlank(), ValidationException.Reason.NAME_REQUIRED)
        require(b.amountMinor > 0, ValidationException.Reason.AMOUNT_NOT_POSITIVE)
        require(isValidCurrency(b.currencyCode), ValidationException.Reason.INVALID_CURRENCY)
        if (b.period == BudgetPeriod.CUSTOM) {
            require(b.endDate != null && !b.endDate.isBefore(b.startDate), ValidationException.Reason.END_BEFORE_START)
        }
        val clean = b.copy(
            name = b.name.trim(), alertPercent = b.alertPercent.coerceIn(1, 100),
            endDate = if (b.period == BudgetPeriod.CUSTOM) b.endDate else null,
        )
        return db.withTransaction {
            val id = if (clean.id == 0L) dao.insert(clean) else { dao.update(clean); clean.id }
            dao.replaceCategories(id, categoryIds)
            id
        }
    }

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun spent(b: BudgetEntity, categoryIds: List<Long>, range: DateRange): Long =
        db.transactionDao().spent(range.start, range.end, b.currencyCode, categoryIds.isEmpty(), categoryIds, b.projectId)

    suspend fun status(b: BudgetEntity, categoryIds: List<Long>, range: DateRange = BudgetPeriods.current(b, clock.today())) =
        BudgetStatus(range, b.amountMinor, spent(b, categoryIds, range))

    suspend fun overview(budgets: List<BudgetEntity>, links: List<BudgetCategoryEntity>): List<BudgetOverview> {
        val byBudget = links.groupBy({ it.budgetId }, { it.categoryId })
        return budgets.map { b ->
            val cats = byBudget[b.id].orEmpty()
            BudgetOverview(b, cats, status(b, cats))
        }
    }

    suspend fun history(id: Long, count: Int = 12): List<BudgetStatus> {
        val b = dao.get(id) ?: return emptyList()
        val cats = dao.categoryIds(id)
        return BudgetPeriods.history(b, clock.today(), count).map { status(b, cats, it) }
    }
}

@Singleton
class GoalRepository @Inject constructor(
    private val db: AppDatabase,
    private val clock: Clock,
) {
    private val dao = db.goalDao()

    fun observeGoals(): Flow<List<GoalWithProgress>> = dao.observeAll()
    fun observeGoal(id: Long) = dao.observe(id)
    fun observeContributions(id: Long) = dao.observeContributions(id)
    suspend fun get(id: Long) = dao.get(id)

    suspend fun save(g: GoalEntity): Long {
        require(g.name.isNotBlank(), ValidationException.Reason.NAME_REQUIRED)
        require(g.targetMinor > 0, ValidationException.Reason.AMOUNT_NOT_POSITIVE)
        require(isValidCurrency(g.currencyCode), ValidationException.Reason.INVALID_CURRENCY)
        val clean = g.copy(name = g.name.trim(), note = g.note.trim())
        return db.withTransaction {
            val id = if (clean.id == 0L) dao.insert(clean) else { dao.update(clean); clean.id }
            syncCompletion(id)
            id
        }
    }

    suspend fun delete(id: Long) = dao.delete(id)

    /** [amountMinor] > 0 adds to the goal, < 0 withdraws. Withdrawals cannot exceed the saved amount. */
    suspend fun addContribution(goalId: Long, amountMinor: Long, date: LocalDate, note: String = "") {
        require(amountMinor != 0L, ValidationException.Reason.AMOUNT_NOT_POSITIVE)
        db.withTransaction {
            if (amountMinor < 0) require(dao.saved(goalId) + amountMinor >= 0, ValidationException.Reason.AMOUNT_NOT_POSITIVE)
            dao.insertContribution(GoalContributionEntity(goalId = goalId, amountMinor = amountMinor, date = date, note = note.trim()))
            syncCompletion(goalId)
        }
    }

    suspend fun deleteContribution(c: GoalContributionEntity) = db.withTransaction {
        dao.deleteContribution(c)
        syncCompletion(c.goalId)
    }

    /** Manually mark as complete or reopen. */
    suspend fun setCompleted(goalId: Long, completed: Boolean) {
        val g = dao.get(goalId) ?: return
        dao.update(g.copy(completedAt = if (completed) (g.completedAt ?: clock.nowMillis()) else null))
    }

    /** Auto-complete when saved reaches the target; reopen if a withdrawal drops it below. */
    private suspend fun syncCompletion(goalId: Long) {
        val g = dao.get(goalId) ?: return
        val reached = dao.saved(goalId) >= g.targetMinor
        if (reached && g.completedAt == null) dao.update(g.copy(completedAt = clock.nowMillis()))
        if (!reached && g.completedAt != null) dao.update(g.copy(completedAt = null))
    }
}

@Singleton
class ProjectRepository @Inject constructor(private val db: AppDatabase) {
    private val dao = db.projectDao()

    fun observeProjects(): Flow<List<ProjectWithTotals>> = dao.observeWithTotals()
    fun observeProject(id: Long) = dao.observeWithTotals(id)
    fun observeActive() = dao.observeActive()
    suspend fun get(id: Long) = dao.get(id)

    suspend fun save(p: ProjectEntity): Long {
        require(p.name.isNotBlank(), ValidationException.Reason.NAME_REQUIRED)
        require(isValidCurrency(p.currencyCode), ValidationException.Reason.INVALID_CURRENCY)
        require(p.budgetMinor == null || p.budgetMinor > 0, ValidationException.Reason.AMOUNT_NOT_POSITIVE)
        require(p.startDate == null || p.endDate == null || !p.endDate.isBefore(p.startDate), ValidationException.Reason.END_BEFORE_START)
        val clean = p.copy(name = p.name.trim(), description = p.description.trim())
        return if (clean.id == 0L) dao.insert(clean) else { dao.update(clean); clean.id }
    }

    /** Transactions survive; they just lose the project link. Project budgets are removed. */
    suspend fun delete(id: Long) = dao.delete(id)
}
