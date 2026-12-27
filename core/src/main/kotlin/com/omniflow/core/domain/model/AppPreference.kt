package com.omniflow.core.domain.model

object AppPreferenceKey {
    const val DefaultLedgerId = "default_ledger_id"
    const val HomeLedgerScope = "home_ledger_scope"
    const val AnalyticsLedgerScope = "analytics_ledger_scope"
    const val TransactionDetailDisplayMode = "transaction_detail_display_mode"
    const val AppearanceMode = "appearance_mode"
    const val ThemeColor = "theme_color"
    const val SyncTarget = "sync_target"
    const val BackupRetention = "backup_retention"
    const val UserName = "user_name"
    const val DefaultAccountId = "default_account_id"
    const val HapticFeedbackEnabled = "haptic_feedback_enabled"
    const val DefaultAnalyticsRange = "default_analytics_range"
    const val WeekStartDay = "week_start_day"
    const val MonthStartDay = "month_start_day"

    internal const val InitialDataSeeded = "initial_data_seeded"
}

const val DEFAULT_BACKUP_RETENTION = 5L

enum class TransactionDetailDisplayMode { LIST, CARD }

enum class AppearanceMode { SYSTEM, LIGHT, DARK }

enum class ThemeColor { LAVENDER, MIST_BLUE, SAGE, SOFT_CORAL, WARM_AMBER, GRAPHITE }

enum class SyncTarget { ICLOUD, WEBDAV }

enum class AnalyticsDefaultRange { WEEK, MONTH, YEAR }

enum class WeekStartDay { MONDAY, SUNDAY }

data class AppPreferences(
    val homeLedgerScope: LedgerScope = LedgerScope.All,
    val analyticsLedgerScope: LedgerScope = LedgerScope.All,
    val transactionDetailDisplayMode: TransactionDetailDisplayMode = TransactionDetailDisplayMode.CARD,
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    val themeColor: ThemeColor = ThemeColor.LAVENDER,
    val syncTarget: SyncTarget? = null,
    val backupRetention: Int = DEFAULT_BACKUP_RETENTION.toInt(),
    val userName: String = "我",
    val defaultAccountId: String? = null,
    val hapticFeedbackEnabled: Boolean = true,
    val defaultAnalyticsRange: AnalyticsDefaultRange = AnalyticsDefaultRange.YEAR,
    val weekStartDay: WeekStartDay = WeekStartDay.MONDAY,
    val monthStartDay: Int = 1,
) {
    init {
        require(backupRetention > 0) { "备份保留数必须大于零" }
        require(monthStartDay in 1..28) { "每月起始日必须为 1 到 28" }
    }
}
