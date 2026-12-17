package com.alifinance.paymaster.core.common

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

data class DateRange(val start: LocalDate, val end: LocalDate) {
    init { require(!end.isBefore(start)) { "end before start" } }

    operator fun contains(date: LocalDate) = !date.isBefore(start) && !date.isAfter(end)

    companion object {
        fun month(ym: YearMonth) = DateRange(ym.atDay(1), ym.atEndOfMonth())
        fun year(year: Int) = DateRange(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
        fun week(date: LocalDate, firstDay: DayOfWeek = DayOfWeek.MONDAY) = date
            .with(TemporalAdjusters.previousOrSame(firstDay))
            .let { DateRange(it, it.plusDays(6)) }
    }
}

/** Supported date display formats. The key is persisted in settings. */
enum class DateFormatOption(val pattern: String?) {
    SYSTEM(null),
    DMY("dd/MM/yyyy"),
    MDY("MM/dd/yyyy"),
    YMD("yyyy-MM-dd"),
    LONG("d MMM yyyy");

    fun formatter(locale: Locale = Locale.getDefault()): DateTimeFormatter =
        pattern?.let { DateTimeFormatter.ofPattern(it, locale) }
            ?: DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
}

object Dates {
    fun monthLabel(ym: YearMonth, locale: Locale = Locale.getDefault()): String =
        ym.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))

    fun shortMonth(ym: YearMonth, locale: Locale = Locale.getDefault()): String =
        ym.format(DateTimeFormatter.ofPattern("LLL", locale))
}
