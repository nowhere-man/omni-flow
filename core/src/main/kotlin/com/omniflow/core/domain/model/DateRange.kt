package com.omniflow.core.domain.model

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime

data class DateRange(
    val startInclusive: Instant,
    val endExclusive: Instant,
) {
    init {
        require(startInclusive <= endExclusive) {
            "startInclusive ($startInclusive) must be <= endExclusive ($endExclusive)"
        }
    }

    operator fun contains(instant: Instant): Boolean =
        instant >= startInclusive && instant < endExclusive

    fun startLocalDate(timeZone: TimeZone = AppTimeZone): LocalDate =
        startInclusive.toLocalDateTime(timeZone).date

    fun endLocalDateInclusive(timeZone: TimeZone = AppTimeZone): LocalDate =
        Instant.fromEpochMilliseconds(endExclusive.toEpochMilliseconds() - 1).toLocalDateTime(timeZone).date

    fun daysCount(timeZone: TimeZone = AppTimeZone): Int {
        val start = startLocalDate(timeZone)
        val end = endLocalDateInclusive(timeZone)
        val jStart = java.time.LocalDate.of(start.year, start.monthNumber, start.dayOfMonth)
        val jEnd = java.time.LocalDate.of(end.year, end.monthNumber, end.dayOfMonth)
        return (java.time.temporal.ChronoUnit.DAYS.between(jStart, jEnd) + 1).toInt().coerceAtLeast(1)
    }

    companion object {
        fun ofDay(date: LocalDate, timeZone: TimeZone = AppTimeZone): DateRange {
            val start = date.atStartOfDayIn(timeZone)
            val next = java.time.LocalDate.of(date.year, date.monthNumber, date.dayOfMonth).plusDays(1)
            val end = LocalDate(next.year, next.monthValue, next.dayOfMonth).atStartOfDayIn(timeZone)
            return DateRange(start, end)
        }

        fun ofMonth(year: Int, monthNumber: Int, timeZone: TimeZone = AppTimeZone): DateRange {
            val start = LocalDate(year, monthNumber, 1).atStartOfDayIn(timeZone)
            val next = java.time.YearMonth.of(year, monthNumber).plusMonths(1)
            val end = LocalDate(next.year, next.monthValue, 1).atStartOfDayIn(timeZone)
            return DateRange(start, end)
        }

        fun ofMonth(date: LocalDate, timeZone: TimeZone = AppTimeZone): DateRange =
            ofMonth(date.year, date.monthNumber, timeZone)

        /**
         * 按自定义「每月起始日」(1..28) 计算包含 [anchor] 的账单月区间。
         * startDay == 1 时等同于自然月；startDay > 1 时，若 anchor.dayOfMonth >= startDay，
         * 区间为 [当月 startDay, 下月 startDay)，否则为 [上月 startDay, 当月 startDay)。
         */
        fun ofBillingMonth(
            anchor: LocalDate,
            startDay: Int = 1,
            timeZone: TimeZone = AppTimeZone,
        ): DateRange {
            val day = startDay.coerceIn(1, 28)
            if (day == 1) return ofMonth(anchor, timeZone)
            val anchorYm = java.time.YearMonth.of(anchor.year, anchor.monthNumber)
            val startYm = if (anchor.dayOfMonth >= day) anchorYm else anchorYm.minusMonths(1)
            val endYm = startYm.plusMonths(1)
            val start = LocalDate(startYm.year, startYm.monthValue, day).atStartOfDayIn(timeZone)
            val end = LocalDate(endYm.year, endYm.monthValue, day).atStartOfDayIn(timeZone)
            return DateRange(start, end)
        }

        fun ofClosedDates(start: LocalDate, endInclusive: LocalDate, timeZone: TimeZone = AppTimeZone): DateRange {
            val actualStart = minOf(start, endInclusive)
            val actualEnd = maxOf(start, endInclusive)
            val startInstant = actualStart.atStartOfDayIn(timeZone)
            val next = java.time.LocalDate.of(actualEnd.year, actualEnd.monthNumber, actualEnd.dayOfMonth).plusDays(1)
            val endInstant = LocalDate(next.year, next.monthValue, next.dayOfMonth).atStartOfDayIn(timeZone)
            return DateRange(startInstant, endInstant)
        }

        fun ofYear(year: Int, timeZone: TimeZone = AppTimeZone): DateRange {
            val start = LocalDate(year, 1, 1).atStartOfDayIn(timeZone)
            val end = LocalDate(year + 1, 1, 1).atStartOfDayIn(timeZone)
            return DateRange(start, end)
        }

        fun ofWeek(
            anchor: LocalDate,
            timeZone: TimeZone = AppTimeZone,
            weekStartDay: WeekStartDay = WeekStartDay.MONDAY,
        ): DateRange {
            val jAnchor = java.time.LocalDate.of(anchor.year, anchor.monthNumber, anchor.dayOfMonth)
            val offset = when (weekStartDay) {
                WeekStartDay.MONDAY -> (jAnchor.dayOfWeek.value - 1).toLong()
                WeekStartDay.SUNDAY -> (jAnchor.dayOfWeek.value % 7).toLong()
            }
            val jStart = jAnchor.minusDays(offset)
            val jEnd = jStart.plusDays(7)
            val start = LocalDate(jStart.year, jStart.monthValue, jStart.dayOfMonth).atStartOfDayIn(timeZone)
            val end = LocalDate(jEnd.year, jEnd.monthValue, jEnd.dayOfMonth).atStartOfDayIn(timeZone)
            return DateRange(start, end)
        }
    }
}
