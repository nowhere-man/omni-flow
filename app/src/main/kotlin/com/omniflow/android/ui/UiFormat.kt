package com.omniflow.android.ui

import com.omniflow.android.ui.feature.analytics.AnalyticsRangeMode
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.ReminderScheduleKind
import com.omniflow.core.domain.model.ReminderType
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.yearMonthText
import java.time.LocalDate as JavaLocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime

internal fun Money.asRmb(): String {
    val absolute = kotlin.math.abs(minor)
    val prefix = if (minor < 0) "-" else ""
    return "$prefix¥${(absolute / 100).grouped()}.${(absolute % 100).toString().padStart(2, '0')}"
}

/**
 * 明细行和卡片用：不带货币符号，整数金额不拖一个 `.00`。
 * 一屏几十个金额，`¥` 和恒定的 `.00` 只是噪音，去掉之后同样宽度能多放两位数字。
 */
internal fun Money.asPlainAmount(): String {
    val absolute = kotlin.math.abs(minor)
    val prefix = if (minor < 0) "-" else ""
    val yuan = (absolute / 100).grouped()
    val cents = absolute % 100
    return if (cents == 0L) "$prefix$yuan" else "$prefix$yuan.${cents.toString().padStart(2, '0')}"
}

/** 汇总卡用：只保留整数，横向只有三分之一屏宽，小数位占的位置留给数量级更有用。 */
internal fun Money.asWholeAmount(): String {
    val prefix = if (minor < 0) "-" else ""
    return "$prefix${(kotlin.math.abs(minor) / 100).grouped()}"
}

internal fun Money.asCompactRmb(): String = "¥${(minor / 100).grouped()}"

internal fun formatPercent(value: Double, signed: Boolean = false): String =
    String.format(Locale.US, if (signed) "%+.1f%%" else "%.1f%%", value)

/** 三位分组，长金额不加分隔符读起来很吃力。 */
internal fun Long.grouped(): String {
    val negative = this < 0
    val digits = kotlin.math.abs(this).toString()
    val builder = StringBuilder()
    digits.forEachIndexed { index, char ->
        if (index > 0 && (digits.length - index) % 3 == 0) builder.append(',')
        builder.append(char)
    }
    return if (negative) "-$builder" else builder.toString()
}

internal fun Int.grouped(): String = toLong().grouped()

internal fun LocalDate.displayName(): String {
    val day = JavaLocalDate.of(year, monthNumber, dayOfMonth)
    return "${monthNumber}月${dayOfMonth}日 ${day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.CHINA)}"
}

internal fun Instant.displayTime(): String = toLocalDateTime(AppTimeZone).time.toString().take(5)

/** 备份列表用的本地时间，精确到秒。 */
internal fun Instant.backupTimeText(): String {
    val local = toLocalDateTime(AppTimeZone)
    return "${local.year}-${local.monthNumber.twoDigits()}-${local.dayOfMonth.twoDigits()} " +
        "${local.hour.twoDigits()}:${local.minute.twoDigits()}:${local.second.twoDigits()}"
}

internal fun DateRange.billingLabel(): String {
    val start = startLocalDate()
    val end = endLocalDateInclusive()
    return if (start.monthNumber == end.monthNumber) start.yearMonthText()
    else if (start.year == end.year) "${start.year}年 ${start.monthDay()} 至 ${end.monthDay()}"
    else detailLabel()
}

internal fun DateRange.displayLabel(mode: AnalyticsRangeMode): String {
    val start = startLocalDate(AppTimeZone)
    val end = endLocalDateInclusive(AppTimeZone)
    return when (mode) {
        AnalyticsRangeMode.WEEK -> "${start.monthDay()} 至 ${end.monthDay()}"
        AnalyticsRangeMode.MONTH -> if (start.dayOfMonth == 1) "${start.year}-${start.monthNumber.twoDigits()}" else billingLabel()
        AnalyticsRangeMode.YEAR -> start.year.toString()
        AnalyticsRangeMode.CUSTOM -> "${start.fullDate()} 至 ${end.fullDate()}"
    }
}

internal fun DateRange.detailLabel(): String {
    val start = startLocalDate(AppTimeZone)
    val end = endLocalDateInclusive(AppTimeZone)
    return if (start == end) start.displayName() else "${start.fullDate()} 至 ${end.fullDate()}"
}

internal fun Money.toDecimal(): String = java.math.BigDecimal.valueOf(minor, 2).toPlainString()

internal val com.omniflow.core.domain.model.AccountType.label: String
    get() = when (this) {
        com.omniflow.core.domain.model.AccountType.BANK -> "银行账户"
        com.omniflow.core.domain.model.AccountType.E_WALLET -> "电子钱包"
        com.omniflow.core.domain.model.AccountType.INVESTMENT -> "投资账户"
        com.omniflow.core.domain.model.AccountType.CASH -> "现金"
    }

private fun LocalDate.monthDay(): String = "${monthNumber.twoDigits()}-${dayOfMonth.twoDigits()}"

private fun LocalDate.fullDate(): String = "$year-${monthNumber.twoDigits()}-${dayOfMonth.twoDigits()}"

private fun Int.twoDigits(): String = toString().padStart(2, '0')

internal val TransactionType.label: String get() = when (this) {
    TransactionType.EXPENSE -> "支出"
    TransactionType.INCOME -> "收入"
}

internal val ReminderType.label: String get() = when (this) {
    ReminderType.REPAYMENT -> "账单还款"
    ReminderType.SUBSCRIPTION -> "周期记账"
}

internal val ReminderScheduleKind.label: String get() = when (this) {
    ReminderScheduleKind.FIXED_REPAYMENT_DAY -> "固定还款日"
    ReminderScheduleKind.DAYS_AFTER_STATEMENT -> "账单日后 N 天"
    ReminderScheduleKind.DAILY -> "每天"
    ReminderScheduleKind.WEEKLY -> "每周"
    ReminderScheduleKind.MONTHLY -> "每月"
    ReminderScheduleKind.YEARLY -> "每年"
}

internal fun String.toMoneyOrNull(): Money? {
    val value = trim().toBigDecimalOrNull() ?: return null
    if (value.scale() > 2) return null
    return runCatching { Money(value.movePointRight(2).longValueExact()) }.getOrNull()
}
