package com.omniflow.core.domain.model

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

data class HomeQuery(
    val scope: LedgerScope,
    val month: DateRange,
) {
    fun withPreferences(preferences: AppPreferences, today: LocalDate): HomeQuery {
        val range = if (month.startLocalDate().dayOfMonth == preferences.monthStartDay) {
            month
        } else {
            DateRange.ofBillingMonth(today, preferences.monthStartDay)
        }
        return HomeQuery(preferences.homeLedgerScope, range)
    }
}

data class TransactionDetailQuery(
    val scope: LedgerScope,
    val date: DateRange,
    val type: TransactionType? = null,
    val primaryCategoryName: String? = null,
    val secondaryCategoryName: String? = null,
    val directPrimaryOnly: Boolean = false,
)

data class TransactionListItem(
    val id: TransactionId,
    val ledgerId: LedgerId,
    val ledgerName: String,
    val accountId: AccountId,
    val accountName: String,
    val categoryId: CategoryId,
    val categoryName: String,
    val primaryCategoryName: String,
    val categoryIconKey: String?,
    val amount: Money,
    val type: TransactionType,
    val occurredAt: Instant,
    val note: String?,
    val isExcluded: Boolean,
    val source: TransactionSource?,
) {
    val categoryDisplayName: String
        get() = when {
            primaryCategoryName == categoryName -> categoryName
            else -> "$primaryCategoryName - $categoryName"
        }
}

data class TransactionRecordDetail(
    val transaction: Transaction,
    val ledgerName: String,
    val accountName: String,
    val primaryCategoryName: String,
    val secondaryCategoryName: String?,
    val categoryIconKey: String?,
    val tagNames: List<String>,
)

data class TransactionActivity(
    val count: Int,
    val summary: TransactionSummary,
    val recent: List<TransactionListItem>,
)

data class DayTransactionGroup(
    val date: LocalDate,
    val items: List<TransactionListItem>,
    val expenseTotal: Money,
    val incomeTotal: Money,
)

fun List<TransactionListItem>.groupByDay(timeZone: TimeZone = AppTimeZone): List<DayTransactionGroup> =
    groupBy { it.occurredAt.toLocalDateTime(timeZone).date }
        .map { (date, entries) ->
            fun total(type: TransactionType) = Money(entries.sumOf {
                if (it.type == type && !it.isExcluded) it.amount.minor else 0L
            })
            DayTransactionGroup(
                date = date,
                items = entries,
                expenseTotal = total(TransactionType.EXPENSE),
                incomeTotal = total(TransactionType.INCOME),
            )
        }
        .sortedByDescending(DayTransactionGroup::date)

data class CalendarDaySummary(
    val date: LocalDate,
    val expenseTotal: Money,
    val incomeTotal: Money,
)

fun Money.calendarAmountText(): String {
    val absoluteMinor = kotlin.math.abs(minor)
    val prefix = if (minor < 0) "-" else ""
    if (absoluteMinor <= 100_000) return "$prefix${absoluteMinor / 100}"
    if (absoluteMinor >= 10_000_000_000L) {
        val tenths = absoluteMinor / 1_000_000_000
        return "$prefix${tenths / 10}.${tenths % 10}亿"
    }
    if (absoluteMinor >= 1_000_000_000) return "$prefix${absoluteMinor / 1_000_000}万"
    val tenths = absoluteMinor / 10_000
    return "$prefix${tenths / 10}.${tenths % 10}k"
}

fun LocalDate.yearMonthText(): String = "${year.toString().padStart(4, '0')}年${monthNumber.twoDigits()}月"

fun Instant.hourMinuteText(timeZone: TimeZone = AppTimeZone): String {
    val value = toLocalDateTime(timeZone)
    return "${value.hour.twoDigits()}:${value.minute.twoDigits()}"
}

fun Instant.transactionDateTimeText(timeZone: TimeZone = AppTimeZone): String {
    val value = toLocalDateTime(timeZone)
    return "${value.year.toString().padStart(4, '0')}-${value.monthNumber.twoDigits()}-${value.dayOfMonth.twoDigits()} " +
        "${value.hour.twoDigits()}:${value.minute.twoDigits()}"
}

private fun Int.twoDigits(): String = toString().padStart(2, '0')

data class TransactionSummary(
    val expenseTotal: Money,
    val incomeTotal: Money,
) {
    val netIncome: Money get() = incomeTotal - expenseTotal
}

data class HomeState(
    val scope: LedgerScope,
    val month: DateRange,
    val summary: TransactionSummary,
    val calendar: List<CalendarDaySummary>,
    val groups: List<DayTransactionGroup>,
)

data class TransactionDetailState(
    val scope: LedgerScope,
    val date: DateRange,
    val type: TransactionType?,
    val summary: TransactionSummary,
    val items: List<TransactionListItem>,
)

fun List<TransactionListItem>.categoryTargets(): Map<LedgerId, Map<TransactionType, List<TransactionId>>> =
    groupBy(TransactionListItem::ledgerId).mapValues { (_, items) ->
        items.groupBy(TransactionListItem::type, TransactionListItem::id)
    }
