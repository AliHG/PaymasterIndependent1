package com.alifinance.paymaster.domain

import com.alifinance.paymaster.core.common.DateRange
import com.alifinance.paymaster.core.common.Money
import com.alifinance.paymaster.core.database.entity.BudgetEntity
import com.alifinance.paymaster.core.database.entity.BudgetPeriod
import com.alifinance.paymaster.core.database.entity.Frequency
import com.alifinance.paymaster.core.database.entity.ScheduledTransactionEntity
import java.time.LocalDate
import java.time.temporal.ChronoUnit

interface Clock {
    fun today(): LocalDate
    fun nowMillis(): Long
}

object SystemClock : Clock {
    override fun today(): LocalDate = LocalDate.now()
    override fun nowMillis(): Long = System.currentTimeMillis()
}

object Recurrence {
    /**
     * Date of occurrence number [index] (0-based) counted from [start]. Always computed from the
     * anchor so a schedule on the 31st lands on Feb 28/29 and returns to the 31st in March,
     * instead of drifting.
     */
    fun occurrence(start: LocalDate, frequency: Frequency, interval: Int, index: Int): LocalDate {
        val step = interval.coerceAtLeast(1).toLong() * index
        return when (frequency) {
            Frequency.DAILY -> start.plusDays(step)
            Frequency.WEEKLY -> start.plusWeeks(step)
            Frequency.MONTHLY -> start.plusMonths(step)
            Frequency.YEARLY -> start.plusYears(step)
        }
    }

    /** Next pending date for a schedule after [done] occurrences, or null when it has ended. */
    fun nextDate(
        start: LocalDate, frequency: Frequency, interval: Int, done: Int, endDate: LocalDate?, maxOccurrences: Int?,
    ): LocalDate? {
        if (maxOccurrences != null && done >= maxOccurrences) return null
        val next = occurrence(start, frequency, interval, done)
        if (endDate != null && next.isAfter(endDate)) return null
        return next
    }

    fun nextDate(s: ScheduledTransactionEntity, done: Int = s.occurrencesDone): LocalDate? =
        nextDate(s.startDate, s.frequency, s.interval, done, s.endDate, s.maxOccurrences)

    /** All dates of [s] that are due on or before [today], starting at its current position. */
    fun dueDates(s: ScheduledTransactionEntity, today: LocalDate, limit: Int = 1000): List<LocalDate> {
        if (s.paused) return emptyList()
        val out = mutableListOf<LocalDate>()
        var done = s.occurrencesDone
        while (out.size < limit) {
            val d = nextDate(s, done) ?: break
            if (d.isAfter(today)) break
            out += d
            done++
        }
        return out
    }
}

enum class BudgetState { OK, WARNING, OVER }

data class BudgetStatus(
    val period: DateRange,
    val limitMinor: Long,
    val spentMinor: Long,
) {
    val remainingMinor: Long get() = limitMinor - spentMinor
    val percent: Int get() = Money.percent(spentMinor, limitMinor)
    fun state(alertPercent: Int): BudgetState = when {
        spentMinor > limitMinor -> BudgetState.OVER
        percent >= alertPercent -> BudgetState.WARNING
        else -> BudgetState.OK
    }
}

object BudgetPeriods {
    /** The budget window that contains [date], or null if the budget does not cover it. */
    fun periodContaining(b: BudgetEntity, date: LocalDate): DateRange? {
        if (date.isBefore(b.startDate)) return null
        return when (b.period) {
            BudgetPeriod.CUSTOM -> {
                val end = b.endDate ?: return null
                DateRange(b.startDate, end).takeIf { date in it }
            }
            BudgetPeriod.WEEKLY -> {
                val n = ChronoUnit.WEEKS.between(b.startDate, date)
                b.startDate.plusWeeks(n).let { DateRange(it, it.plusWeeks(1).minusDays(1)) }
            }
            BudgetPeriod.MONTHLY -> anchored(b.startDate, date, ChronoUnit.MONTHS.between(b.startDate, date)) { s, n -> s.plusMonths(n) }
            BudgetPeriod.YEARLY -> anchored(b.startDate, date, ChronoUnit.YEARS.between(b.startDate, date)) { s, n -> s.plusYears(n) }
        }
    }

    /**
     * Period n spans [anchor+n, anchor+(n+1)-1day]. Steps are always computed from the anchor so
     * a budget starting on the 31st covers every day without gaps or overlaps.
     */
    private inline fun anchored(anchor: LocalDate, date: LocalDate, guess: Long, plus: (LocalDate, Long) -> LocalDate): DateRange {
        var n = guess.coerceAtLeast(0)
        while (n > 0 && plus(anchor, n).isAfter(date)) n--
        while (!plus(anchor, n + 1).isAfter(date)) n++
        return DateRange(plus(anchor, n), plus(anchor, n + 1).minusDays(1))
    }

    /** Current period, or for a finished custom budget its only period. */
    fun current(b: BudgetEntity, today: LocalDate): DateRange = when {
        b.period == BudgetPeriod.CUSTOM -> DateRange(b.startDate, b.endDate ?: b.startDate)
        today.isBefore(b.startDate) -> periodContaining(b, b.startDate)!!
        else -> periodContaining(b, today)!!
    }

    /** Up to [count] periods ending with the current one, newest first. */
    fun history(b: BudgetEntity, today: LocalDate, count: Int): List<DateRange> {
        if (b.period == BudgetPeriod.CUSTOM) return listOf(current(b, today))
        val out = mutableListOf<DateRange>()
        var p = current(b, today)
        while (out.size < count) {
            out += p
            val prevDay = p.start.minusDays(1)
            if (prevDay.isBefore(b.startDate)) break
            p = periodContaining(b, prevDay) ?: break
        }
        return out
    }
}

data class GoalProgress(val targetMinor: Long, val savedMinor: Long, val targetDate: LocalDate?, val today: LocalDate) {
    val remainingMinor: Long get() = (targetMinor - savedMinor).coerceAtLeast(0)
    val percent: Int get() = Money.percent(savedMinor.coerceAtLeast(0), targetMinor).coerceAtMost(100)
    val reached: Boolean get() = targetMinor in 1..savedMinor

    /** Amount to save per month to hit the target date, rounded up to the next minor unit. */
    val monthlyNeededMinor: Long?
        get() {
            val d = targetDate ?: return null
            if (reached || !d.isAfter(today)) return null
            val months = ChronoUnit.MONTHS.between(today.withDayOfMonth(1), d.withDayOfMonth(1)).coerceAtLeast(1)
            return (remainingMinor + months - 1) / months
        }
}

data class ProjectSummary(val incomeMinor: Long, val expenseMinor: Long, val budgetMinor: Long?) {
    val balanceMinor: Long get() = incomeMinor - expenseMinor
    val budgetRemainingMinor: Long? get() = budgetMinor?.let { it - expenseMinor }
    val budgetPercent: Int? get() = budgetMinor?.let { Money.percent(expenseMinor, it) }
}
