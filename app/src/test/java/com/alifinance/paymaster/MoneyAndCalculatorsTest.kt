package com.alifinance.paymaster

import com.alifinance.paymaster.core.common.DateRange
import com.alifinance.paymaster.core.common.Money
import com.alifinance.paymaster.core.database.entity.BudgetEntity
import com.alifinance.paymaster.core.database.entity.BudgetPeriod
import com.alifinance.paymaster.core.database.entity.Frequency
import com.alifinance.paymaster.core.database.entity.ScheduleKind
import com.alifinance.paymaster.core.database.entity.ScheduledTransactionEntity
import com.alifinance.paymaster.data.CsvExporter
import com.alifinance.paymaster.domain.BudgetPeriods
import com.alifinance.paymaster.domain.BudgetState
import com.alifinance.paymaster.domain.BudgetStatus
import com.alifinance.paymaster.domain.GoalProgress
import com.alifinance.paymaster.domain.ProjectSummary
import com.alifinance.paymaster.domain.Recurrence
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyTest {
    @Test fun parsesCommonFormats() {
        assertEquals(125050L, Money.parse("1250.50", "EGP"))
        assertEquals(125050L, Money.parse("1,250.50", "EGP"))
        assertEquals(125050L, Money.parse("1.250,50", "EUR"))
        assertEquals(125000L, Money.parse("1,250", "EGP"))
        assertEquals(1250L, Money.parse("12,5", "EGP"))
        assertEquals(125050L, Money.parse("١٢٥٠٫٥٠", "EGP"))
        assertEquals(-500L, Money.parse("-5", "EGP"))
    }

    @Test fun respectsCurrencyPrecision() {
        assertEquals(1500L, Money.parse("1500", "JPY"))
        assertNull(Money.parse("1500.5", "JPY"))
        assertEquals(1500250L, Money.parse("1500.250", "KWD"))
        assertNull(Money.parse("1.234", "USD"))
        assertEquals(123L, Money.parse("1.230", "USD"))
    }

    @Test fun rejectsGarbage() {
        assertNull(Money.parse("", "EGP"))
        assertNull(Money.parse("abc", "EGP"))
        assertNull(Money.parse(".", "EGP"))
    }

    @Test fun noFloatingPointDrift() {
        // 0.1 + 0.2 in minor units is exact.
        assertEquals(Money.parse("0.3", "USD"), Money.parse("0.1", "USD")!! + Money.parse("0.2", "USD")!!)
        assertEquals("1250.50", Money.toInput(125050, "EGP"))
        assertEquals("1500.250", Money.toInput(1500250, "KWD"))
    }

    @Test fun percentAndProgress() {
        assertEquals(50, Money.percent(50, 100))
        assertEquals(0, Money.percent(10, 0))
        assertEquals(1f, Money.progress(200, 100))
    }

    @Test fun csvEscapesAndBlocksFormulas() {
        assertEquals("\"a,b\"", CsvExporter.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", CsvExporter.escape("say \"hi\""))
        assertEquals("'=SUM(A1)", CsvExporter.escape("=SUM(A1)"))
        assertEquals("-12.50", CsvExporter.escape("-12.50"))
    }
}

class RecurrenceTest {
    private fun schedule(start: LocalDate, f: Frequency, interval: Int = 1, end: LocalDate? = null, max: Int? = null, done: Int = 0) =
        ScheduledTransactionEntity(
            kind = ScheduleKind.EXPENSE, accountId = 1, amountMinor = 100, frequency = f, interval = interval,
            startDate = start, endDate = end, maxOccurrences = max, occurrencesDone = done, nextDate = start,
        )

    @Test fun monthEndDoesNotDrift() {
        val start = LocalDate.of(2026, 1, 31)
        assertEquals(LocalDate.of(2026, 2, 28), Recurrence.occurrence(start, Frequency.MONTHLY, 1, 1))
        assertEquals(LocalDate.of(2026, 3, 31), Recurrence.occurrence(start, Frequency.MONTHLY, 1, 2))
    }

    @Test fun customIntervals() {
        val start = LocalDate.of(2026, 1, 1)
        assertEquals(LocalDate.of(2026, 1, 15), Recurrence.occurrence(start, Frequency.WEEKLY, 2, 1))
        assertEquals(LocalDate.of(2026, 4, 1), Recurrence.occurrence(start, Frequency.MONTHLY, 3, 1))
        assertEquals(LocalDate.of(2026, 1, 11), Recurrence.occurrence(start, Frequency.DAILY, 10, 1))
        assertEquals(LocalDate.of(2028, 1, 1), Recurrence.occurrence(start, Frequency.YEARLY, 2, 1))
    }

    @Test fun dueDatesCatchUpAndRespectLimits() {
        val s = schedule(LocalDate.of(2026, 1, 10), Frequency.MONTHLY)
        assertEquals(3, Recurrence.dueDates(s, LocalDate.of(2026, 3, 10)).size)
        val capped = schedule(LocalDate.of(2026, 1, 10), Frequency.MONTHLY, max = 2)
        assertEquals(2, Recurrence.dueDates(capped, LocalDate.of(2026, 6, 1)).size)
        val ended = schedule(LocalDate.of(2026, 1, 10), Frequency.MONTHLY, end = LocalDate.of(2026, 2, 15))
        assertEquals(2, Recurrence.dueDates(ended, LocalDate.of(2026, 6, 1)).size)
        assertNull(Recurrence.nextDate(ended, 2))
        assertTrue(Recurrence.dueDates(s.copy(paused = true), LocalDate.of(2026, 6, 1)).isEmpty())
    }
}

class BudgetPeriodTest {
    private fun budget(period: BudgetPeriod, start: LocalDate, end: LocalDate? = null) =
        BudgetEntity(name = "b", amountMinor = 1000, currencyCode = "EGP", period = period, startDate = start, endDate = end)

    @Test fun monthlyPeriodsAreContiguousEvenFromThe31st() {
        val b = budget(BudgetPeriod.MONTHLY, LocalDate.of(2026, 1, 31))
        var day = LocalDate.of(2026, 1, 31)
        var previous: DateRange? = null
        while (day.isBefore(LocalDate.of(2026, 12, 31))) {
            val p = BudgetPeriods.periodContaining(b, day)!!
            assertTrue("$day not in $p", day in p)
            if (previous != null && p != previous) assertEquals(previous.end.plusDays(1), p.start)
            previous = p
            day = day.plusDays(1)
        }
    }

    @Test fun calendarMonth() {
        val b = budget(BudgetPeriod.MONTHLY, LocalDate.of(2026, 1, 1))
        assertEquals(DateRange(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31)), BudgetPeriods.current(b, LocalDate.of(2026, 3, 15)))
    }

    @Test fun weeklyYearlyAndCustom() {
        val w = budget(BudgetPeriod.WEEKLY, LocalDate.of(2026, 3, 2))
        assertEquals(DateRange(LocalDate.of(2026, 3, 9), LocalDate.of(2026, 3, 15)), BudgetPeriods.current(w, LocalDate.of(2026, 3, 12)))
        val y = budget(BudgetPeriod.YEARLY, LocalDate.of(2025, 7, 1))
        assertEquals(DateRange(LocalDate.of(2025, 7, 1), LocalDate.of(2026, 6, 30)), BudgetPeriods.current(y, LocalDate.of(2026, 3, 12)))
        val c = budget(BudgetPeriod.CUSTOM, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 20))
        assertNull(BudgetPeriods.periodContaining(c, LocalDate.of(2026, 3, 21)))
        assertEquals(1, BudgetPeriods.history(c, LocalDate.of(2026, 5, 1), 12).size)
    }

    @Test fun historyStopsAtStart() {
        val b = budget(BudgetPeriod.MONTHLY, LocalDate.of(2026, 1, 1))
        val h = BudgetPeriods.history(b, LocalDate.of(2026, 3, 15), 12)
        assertEquals(3, h.size)
        assertEquals(LocalDate.of(2026, 3, 1), h.first().start)
    }

    @Test fun statusStates() {
        val r = DateRange(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31))
        assertEquals(BudgetState.OK, BudgetStatus(r, 1000, 500).state(80))
        assertEquals(BudgetState.WARNING, BudgetStatus(r, 1000, 800).state(80))
        assertEquals(BudgetState.OVER, BudgetStatus(r, 1000, 1001).state(80))
        assertEquals(-1, BudgetStatus(r, 1000, 1001).remainingMinor)
    }
}

class GoalAndProjectMathTest {
    @Test fun goalProgress() {
        val today = LocalDate.of(2026, 3, 15)
        val g = GoalProgress(targetMinor = 120_000, savedMinor = 30_000, targetDate = LocalDate.of(2026, 12, 1), today = today)
        assertEquals(25, g.percent)
        assertEquals(90_000, g.remainingMinor)
        assertEquals(10_000L, g.monthlyNeededMinor) // 9 months left
        assertFalse(g.reached)
        val done = GoalProgress(100, 150, null, today)
        assertTrue(done.reached)
        assertEquals(100, done.percent)
        assertEquals(0, done.remainingMinor)
    }

    @Test fun projectSummary() {
        val s = ProjectSummary(incomeMinor = 50_000, expenseMinor = 70_000, budgetMinor = 100_000)
        assertEquals(-20_000, s.balanceMinor)
        assertEquals(30_000L, s.budgetRemainingMinor)
        assertEquals(70, s.budgetPercent!!)
        assertNull(ProjectSummary(1, 1, null).budgetPercent)
    }
}
