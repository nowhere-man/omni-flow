package com.omniflow.core.data.facade

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.omniflow.core.data.local.databaseResult
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.facade.AppPreferenceFacade
import com.omniflow.core.domain.model.AnalyticsDefaultRange
import com.omniflow.core.domain.model.AppPreferenceKey
import com.omniflow.core.domain.model.AppPreferences
import com.omniflow.core.domain.model.AppearanceMode
import com.omniflow.core.domain.model.DEFAULT_BACKUP_RETENTION
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.SyncTarget
import com.omniflow.core.domain.model.ThemeColor
import com.omniflow.core.domain.model.TransactionDetailDisplayMode
import com.omniflow.core.domain.model.WeekStartDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

class SqlDelightAppPreferenceFacade(
    private val database: OmniFlowDatabase,
    private val now: () -> Instant = { Clock.System.now() },
) : AppPreferenceFacade {
    override fun observe(): Flow<Result<AppPreferences>> = database.appPreferenceQueries
        .allPreferences()
        .asFlow()
        .mapToList(Dispatchers.Default)
        .map { rows -> runCatching { decode(rows.associate { it.key to it.value_ }) } }

    private val writes = Mutex()

    override suspend fun save(preferences: AppPreferences): Result<Unit> = writes.withLock {
        databaseResult {
            val timestamp = now().toEpochMilliseconds()
            database.transaction {
                val current = database.appPreferenceQueries.allPreferences().executeAsList().associate { it.key to it.value_ }
                fun save(key: String, value: String?) {
                    if (current[key] == value) return
                    if (value == null) database.appPreferenceQueries.deletePreference(key)
                    else database.appPreferenceQueries.upsertPreference(key, value, timestamp)
                }
                save(AppPreferenceKey.HomeLedgerScope, encode(preferences.homeLedgerScope))
                save(AppPreferenceKey.AnalyticsLedgerScope, encode(preferences.analyticsLedgerScope))
                save(AppPreferenceKey.TransactionDetailDisplayMode, preferences.transactionDetailDisplayMode.name)
                save(AppPreferenceKey.AppearanceMode, preferences.appearanceMode.name)
                save(AppPreferenceKey.ThemeColor, preferences.themeColor.name)
                save(AppPreferenceKey.SyncTarget, preferences.syncTarget?.name)
                save(AppPreferenceKey.BackupRetention, preferences.backupRetention.toString())
                save(AppPreferenceKey.UserName, preferences.userName)
                save(AppPreferenceKey.DefaultAccountId, preferences.defaultAccountId)
                save(AppPreferenceKey.HapticFeedbackEnabled, preferences.hapticFeedbackEnabled.toString())
                save(AppPreferenceKey.DefaultAnalyticsRange, preferences.defaultAnalyticsRange.name)
                save(AppPreferenceKey.WeekStartDay, preferences.weekStartDay.name)
                save(AppPreferenceKey.MonthStartDay, preferences.monthStartDay.toString())
            }
        }
    }

    private fun decode(values: Map<String, String>) = AppPreferences(
        homeLedgerScope = decodeScope(values[AppPreferenceKey.HomeLedgerScope]),
        analyticsLedgerScope = decodeScope(values[AppPreferenceKey.AnalyticsLedgerScope]),
        transactionDetailDisplayMode = values[AppPreferenceKey.TransactionDetailDisplayMode]
            ?.let { runCatching { TransactionDetailDisplayMode.valueOf(it.trim().uppercase()) }.getOrNull() }
            ?: TransactionDetailDisplayMode.CARD,
        appearanceMode = values[AppPreferenceKey.AppearanceMode]
            ?.let { runCatching { AppearanceMode.valueOf(it.trim().uppercase()) }.getOrNull() }
            ?: AppearanceMode.SYSTEM,
        themeColor = values[AppPreferenceKey.ThemeColor]
            ?.let { runCatching { ThemeColor.valueOf(it.trim().uppercase()) }.getOrNull() }
            ?: ThemeColor.LAVENDER,
        syncTarget = values[AppPreferenceKey.SyncTarget]
            ?.let { runCatching { SyncTarget.valueOf(it.trim().uppercase()) }.getOrNull() },
        backupRetention = values[AppPreferenceKey.BackupRetention]
            ?.trim()
            ?.toIntOrNull()
            ?.takeIf { it > 0 }
            ?: DEFAULT_BACKUP_RETENTION.toInt(),
        userName = values[AppPreferenceKey.UserName]?.trim()?.takeIf { it.isNotEmpty() } ?: "我",
        defaultAccountId = values[AppPreferenceKey.DefaultAccountId]?.trim()?.takeIf { it.isNotEmpty() },
        hapticFeedbackEnabled = values[AppPreferenceKey.HapticFeedbackEnabled]
            ?.trim()
            ?.lowercase()
            ?.toBooleanStrictOrNull()
            ?: true,
        defaultAnalyticsRange = values[AppPreferenceKey.DefaultAnalyticsRange]
            ?.let { runCatching { AnalyticsDefaultRange.valueOf(it.trim().uppercase()) }.getOrNull() }
            ?: AnalyticsDefaultRange.YEAR,
        weekStartDay = values[AppPreferenceKey.WeekStartDay]
            ?.let { runCatching { WeekStartDay.valueOf(it.trim().uppercase()) }.getOrNull() }
            ?: WeekStartDay.MONDAY,
        monthStartDay = values[AppPreferenceKey.MonthStartDay]
            ?.trim()
            ?.toIntOrNull()
            ?.takeIf { it in 1..28 }
            ?: 1,
    )

    private fun encode(scope: LedgerScope): String = when (scope) {
        LedgerScope.All -> "all"
        is LedgerScope.Single -> "ledger:${scope.ledgerId}"
    }

    private fun decodeScope(value: String?): LedgerScope = value
        ?.removePrefix("ledger:")
        ?.takeIf { value.startsWith("ledger:") && it.isNotBlank() }
        ?.let(LedgerScope::Single)
        ?: LedgerScope.All
}
