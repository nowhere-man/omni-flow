package com.omniflow.android.ui

import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.TransactionDetailQuery
import com.omniflow.core.domain.model.TransactionType
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class RangeDetailTest {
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
