package com.omniflow.android.ui

import com.omniflow.android.ui.feature.home.calendarCells
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.StatementTable
import com.omniflow.core.domain.model.TransactionDetailQuery
import com.omniflow.core.domain.model.TransactionSummary
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.WeekStartDay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate

class RangeDetailTest {
    @Test
    fun statementMonthsUseTheDisplayedYearAndNaturalMonth() {
        val table = StatementTable(2024, emptyList(), TransactionSummary(Money.Zero, Money.Zero))
        val scope = LedgerScope.Single("year")
        for (type in listOf(null, TransactionType.EXPENSE, TransactionType.INCOME)) {
            val query = table.monthDetail(scope, 2, type)
            assertEquals(TransactionDetailQuery(scope, DateRange.ofMonth(2024, 2), type), query)
            assertEquals(29, query.date.daysCount())
        }
    }

    @Test
    fun billingCalendarHasOnlyLeadingBlanksAndEveryDateAcrossNewYear() {
        val range = DateRange.ofBillingMonth(LocalDate(2026, 1, 2), 15)
        val dates = (15..31).map { LocalDate(2025, 12, it) } + (1..14).map { LocalDate(2026, 1, it) }
        assertEquals(dates, range.calendarCells(WeekStartDay.MONDAY))
        assertEquals(listOf(null) + dates, range.calendarCells(WeekStartDay.SUNDAY))
    }

    @Test
    fun leapDayAndSundayStartAreNotDropped() {
        val leap = DateRange.ofBillingMonth(LocalDate(2024, 2, 29), 25)
        val days = leap.calendarCells(WeekStartDay.SUNDAY)
        assertEquals(29, days.size)
        assertEquals(LocalDate(2024, 2, 29), days[4])
        assertEquals(LocalDate(2024, 3, 24), days.last())
        assertEquals(List(6) { null } + days, leap.calendarCells(WeekStartDay.MONDAY))
    }

    @Test
    fun preservesAnalyticsRangeLedgerAndType() {
        val year = DateRange.ofYear(2026)
        val scope = LedgerScope.Single("analytics")
        val query = TransactionDetailQuery(scope, year, TransactionType.EXPENSE)
        assertEquals(query, OmniRoute.RangeDetail(query).query)
    }

    @Test
    fun preservesDayAndBillingMonthAcrossAllLedgers() {
        val day = LocalDate(2026, 2, 12)
        for (range in listOf(DateRange.ofDay(day), DateRange.ofBillingMonth(day, 15))) {
            val query = TransactionDetailQuery(LedgerScope.All, range)
            assertEquals(query, OmniRoute.RangeDetail(query).query)
        }
    }
}
