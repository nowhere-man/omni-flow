package com.omniflow.core.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

class CalendarDaySummaryTest {
    @Test
    fun changingMonthStartRefreshesTheActiveQueryAndOtherSettingsKeepTheViewedMonth() {
        val today = LocalDate(2026, 12, 29)
        val saved = AppPreferences(monthStartDay = 15, homeLedgerScope = LedgerScope.Single("one"))
        val initial = HomeQuery(LedgerScope.All, DateRange.ofMonth(2026, 12))
        val updated = initial.withPreferences(saved, today)
        assertEquals(HomeQuery(saved.homeLedgerScope, DateRange.ofBillingMonth(today, 15)), updated)
        val previous = updated.copy(month = DateRange.ofBillingMonth(LocalDate(2026, 11, 29), 15))
        assertEquals(previous, previous.withPreferences(saved.copy(hapticFeedbackEnabled = false), today))
        assertEquals(initial, previous.withPreferences(AppPreferences(), today))
    }

    @Test
    fun calendarAmountsUseTruncatedThousandsAboveOneThousandYuan() {
        assertEquals("999", Money(99_999).calendarAmountText())
        assertEquals("1000", Money(100_000).calendarAmountText())
        assertEquals("1.0k", Money(100_001).calendarAmountText())
        assertEquals("25.6k", Money(2_567_499).calendarAmountText())
        assertEquals("1000万", Money(1_000_000_000).calendarAmountText())
        assertEquals("987.6亿", Money(9_876_543_210_123).calendarAmountText())
    }

    @Test
    fun sharedHomeAndTransactionDateFormatsAreStable() {
        assertEquals("2026年07月", LocalDate(2026, 7, 13).yearMonthText())
        val instant = Instant.parse("2026-07-13T06:05:00Z")
        val china = TimeZone.of("Asia/Shanghai")
        assertEquals("14:05", instant.hourMinuteText(china))
        assertEquals("2026-07-13 14:05", instant.transactionDateTimeText(china))
    }

}
