package com.omniflow.android.ui.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omniflow.android.ui.designsystem.components.AutoSizeNumber
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.expenseColor
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.CalendarDaySummary
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.WeekStartDay
import com.omniflow.core.domain.model.calendarAmountText
import kotlinx.coroutines.delay
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

private val CalendarCellHeight = 58.dp
internal val CalendarMinWidth = 48.dp * 7

internal fun DateRange.calendarCells(weekStartDay: WeekStartDay): List<LocalDate?> {
    val start = startLocalDate()
    val offset = when (weekStartDay) {
        WeekStartDay.MONDAY -> start.dayOfWeek.ordinal
        WeekStartDay.SUNDAY -> (start.dayOfWeek.ordinal + 1) % 7
    }
    return List(offset) { null } + List(daysCount()) { start.plus(it, DateTimeUnit.DAY) }
}

@Composable
internal fun CalendarMonth(
    range: DateRange,
    summaries: List<CalendarDaySummary>,
    onDateSelected: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    weekStartDay: WeekStartDay = WeekStartDay.MONDAY,
) {
    val totals = remember(summaries) { summaries.associateBy(CalendarDaySummary::date) }
    val today by produceState(Clock.System.now().toLocalDateTime(AppTimeZone).date) {
        while (true) {
            val now = Clock.System.now()
            value = now.toLocalDateTime(AppTimeZone).date
            delay((value.plus(1, DateTimeUnit.DAY).atStartOfDayIn(AppTimeZone) - now).inWholeMilliseconds + 1)
        }
    }
    val weekdays = when (weekStartDay) {
        WeekStartDay.MONDAY -> listOf("一", "二", "三", "四", "五", "六", "日")
        WeekStartDay.SUNDAY -> listOf("日", "一", "二", "三", "四", "五", "六")
    }
    val crossesMonth = range.startLocalDate().dayOfMonth != 1
    val cells = remember(range, weekStartDay) { range.calendarCells(weekStartDay) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = maxOf(maxWidth, CalendarMinWidth)
        Column(Modifier.horizontalScroll(rememberScrollState()).width(width), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(Modifier.fillMaxWidth()) {
                weekdays.forEach { weekday ->
                    Text(
                        weekday,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { date ->
                        CalendarCell(date, crossesMonth, date == today, date?.let(totals::get), onDateSelected, Modifier.weight(1f))
                    }
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f).height(CalendarCellHeight)) }
                }
            }
        }
    }
}

@Composable
private fun CalendarCell(
    date: LocalDate?,
    rangeCrossesMonth: Boolean,
    isToday: Boolean,
    summary: CalendarDaySummary?,
    onDateSelected: (LocalDate) -> Unit,
    modifier: Modifier,
) {
    if (date == null) {
        Spacer(modifier.height(CalendarCellHeight))
        return
    }
    val cellDescription = remember(date, isToday, summary) {
        buildString {
            append("${date.monthNumber}月${date.dayOfMonth}日")
            if (isToday) append("，今天")
            summary?.incomeTotal?.takeIf { it.minor > 0 }?.let {
                append("，收入${it.calendarAmountText()}元")
            }
            summary?.expenseTotal?.takeIf { it.minor > 0 }?.let {
                append("，支出${it.calendarAmountText()}元")
            }
        }
    }
    Column(
        modifier = modifier
            .heightIn(min = CalendarCellHeight)
            .padding(horizontal = 1.dp)
            .clip(OmniShapeTokens.small)
            .background(if (summary != null) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
            .clickable(enabled = summary != null) { onDateSelected(date) }
            .semantics { contentDescription = cellDescription }
            .padding(vertical = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .sizeIn(minWidth = 26.dp, minHeight = 26.dp)
                .background(
                    if (isToday) MaterialTheme.colorScheme.primary else Color.Transparent,
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (date.dayOfMonth == 1 && rangeCrossesMonth) "${date.monthNumber}/1" else date.dayOfMonth.toString(),
                color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                fontWeight = FontWeight.SemiBold,
            )
        }
        // 收入在上、支出在下，只显示整数，超过 1000 走 x.xk；金额为 0 的那一行不占位
        summary?.incomeTotal?.takeIf { it.minor > 0 }?.let {
            CalendarAmount(it.calendarAmountText(), incomeColor())
        }
        summary?.expenseTotal?.takeIf { it.minor > 0 }?.let {
            CalendarAmount(it.calendarAmountText(), expenseColor())
        }
    }
}

@Composable
private fun CalendarAmount(text: String, color: Color) {
    AutoSizeNumber(
        text = text,
        color = color,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
        textAlign = TextAlign.Center,
    )
}
