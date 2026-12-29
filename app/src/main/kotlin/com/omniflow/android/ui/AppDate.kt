package com.omniflow.android.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.DateRange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

internal val appDates = flow {
    while (true) {
        val now = Clock.System.now()
        val date = now.toLocalDateTime(AppTimeZone).date
        emit(date)
        delay((date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(AppTimeZone) - now).inWholeMilliseconds + 1)
    }
}

internal fun Flow<LocalDate>.monthRanges(): Flow<DateRange> =
    map { DateRange.ofMonth(it, AppTimeZone) }.distinctUntilChanged()

@Composable
internal fun appToday(): LocalDate =
    appDates.collectAsState(Clock.System.now().toLocalDateTime(AppTimeZone).date).value
