package com.omniflow.android.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import com.omniflow.core.domain.model.AppTimeZone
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

@Composable
internal fun appToday(): LocalDate =
    appDates.collectAsState(Clock.System.now().toLocalDateTime(AppTimeZone).date).value
