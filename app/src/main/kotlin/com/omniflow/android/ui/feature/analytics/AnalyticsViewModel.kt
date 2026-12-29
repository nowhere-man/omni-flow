package com.omniflow.android.ui.feature.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.omniflow.core.SharedApp
import com.omniflow.core.domain.facade.AnalyticsFacade
import com.omniflow.core.domain.facade.AppPreferenceFacade
import com.omniflow.core.domain.facade.ManagementFacade
import com.omniflow.core.domain.model.AnalyticsDashboardState
import com.omniflow.core.domain.model.AnalyticsDefaultRange
import com.omniflow.core.domain.model.AnalyticsQuery
import com.omniflow.core.domain.model.AppPreferences
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.Ledger
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.StatementTable
import com.omniflow.core.domain.model.TimeGranularity
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.TrendTimeWindowCalculator
import com.omniflow.core.domain.model.WeekStartDay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import java.time.LocalDate as JavaLocalDate

enum class AnalyticsRangeMode { WEEK, MONTH, YEAR, CUSTOM }

data class AnalyticsUiState(
    val dashboard: AnalyticsDashboardState? = null,
    val statementTable: StatementTable? = null,
    val loadingStatement: Boolean = false,
    val statementError: String? = null,
    val ledgers: List<Ledger> = emptyList(),
    val scope: LedgerScope = LedgerScope.All,
    val rangeMode: AnalyticsRangeMode = AnalyticsRangeMode.YEAR,
    val range: DateRange = analyticsRange(
        AnalyticsRangeMode.YEAR,
        Clock.System.now().toLocalDateTime(AppTimeZone).date,
    ),
    val categoryShareType: TransactionType = TransactionType.EXPENSE,
    val rankingType: TransactionType = TransactionType.EXPENSE,
    val isLoading: Boolean = true,
    val error: String? = null,
)

class AnalyticsViewModel(
    private val analytics: AnalyticsFacade,
    private val management: ManagementFacade,
    private val preferences: AppPreferenceFacade,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalyticsUiState())
    val uiState: StateFlow<AnalyticsUiState> = _uiState.asStateFlow()

    private var anchorDate: LocalDate = Clock.System.now().toLocalDateTime(AppTimeZone).date
    private var observeJob: Job? = null
    private var appPreferences: AppPreferences = AppPreferences()
    private var appliedDefaultRange: Boolean = false

    init {
        viewModelScope.launch {
            management.observeLedgers().collect { result ->
                val ledgers = result.getOrDefault(emptyList())
                _uiState.value = _uiState.value.copy(ledgers = ledgers)
            }
        }
        viewModelScope.launch {
            preferences.observe().collect { result ->
                result.onSuccess { saved ->
                    val scopeChanged = _uiState.value.scope != saved.analyticsLedgerScope
                    val weekChanged = appPreferences.weekStartDay != saved.weekStartDay
                    val monthChanged = appPreferences.monthStartDay != saved.monthStartDay
                    val defaultRangeChanged = !appliedDefaultRange || appPreferences.defaultAnalyticsRange != saved.defaultAnalyticsRange
                    appPreferences = saved
                    val targetMode = if (defaultRangeChanged) {
                        appliedDefaultRange = true
                        saved.defaultAnalyticsRange.toRangeMode()
                    } else {
                        _uiState.value.rangeMode
                    }
                    if (scopeChanged || weekChanged || monthChanged || defaultRangeChanged) {
                        val updatedRange = if (targetMode == AnalyticsRangeMode.CUSTOM) {
                            _uiState.value.range
                        } else {
                            analyticsRange(targetMode, anchorDate, saved.weekStartDay, saved.monthStartDay)
                        }
                        _uiState.value = _uiState.value.copy(
                            scope = saved.analyticsLedgerScope,
                            rangeMode = targetMode,
                            range = updatedRange,
                        )
                        observeAnalytics()
                    }
                }
            }
        }
    }

    fun setScope(scope: LedgerScope) {
        dismissStatementTable()
        _uiState.value = _uiState.value.copy(scope = scope)
        viewModelScope.launch {
            preferences.save(appPreferences.copy(analyticsLedgerScope = scope))
        }
        observeAnalytics()
    }

    fun setRangeMode(mode: AnalyticsRangeMode) {
        val newRange = analyticsRange(mode, anchorDate, appPreferences.weekStartDay, appPreferences.monthStartDay)
        _uiState.value = _uiState.value.copy(rangeMode = mode, range = newRange)
        observeAnalytics()
    }

    fun shiftRange(delta: Long) {
        anchorDate = when (_uiState.value.rangeMode) {
            AnalyticsRangeMode.WEEK -> anchorDate.minus(-7 * delta.toInt(), DateTimeUnit.DAY)
            AnalyticsRangeMode.MONTH -> javaDate(anchorDate).plusMonths(delta).toKotlinDate()
            AnalyticsRangeMode.YEAR -> javaDate(anchorDate).plusYears(delta).toKotlinDate()
            AnalyticsRangeMode.CUSTOM -> anchorDate
        }
        _uiState.value = _uiState.value.copy(
            range = analyticsRange(_uiState.value.rangeMode, anchorDate, appPreferences.weekStartDay, appPreferences.monthStartDay),
        )
        observeAnalytics()
    }

    fun resetRange() {
        val mode = _uiState.value.rangeMode
        if (mode == AnalyticsRangeMode.CUSTOM) return
        anchorDate = Clock.System.now().toLocalDateTime(AppTimeZone).date
        _uiState.value = _uiState.value.copy(
            range = analyticsRange(mode, anchorDate, appPreferences.weekStartDay, appPreferences.monthStartDay),
        )
        observeAnalytics()
    }

    fun setCustomRange(range: DateRange) {
        _uiState.value = _uiState.value.copy(rangeMode = AnalyticsRangeMode.CUSTOM, range = range)
        observeAnalytics()
    }

    fun setCategoryShareType(type: TransactionType) {
        _uiState.value = _uiState.value.copy(categoryShareType = type)
        observeAnalytics()
    }

    fun setRankingType(type: TransactionType) {
        _uiState.value = _uiState.value.copy(rankingType = type)
        observeAnalytics()
    }

    fun selectMonth(year: Int, month: Int) {
        dismissStatementTable()
        anchorDate = LocalDate(year, month, 1)
        _uiState.value = _uiState.value.copy(
            rangeMode = AnalyticsRangeMode.MONTH,
            range = DateRange.ofMonth(anchorDate, AppTimeZone),
        )
        observeAnalytics()
    }

    private var statementTableJob: Job? = null

    fun loadStatementTable(year: Int) {
        statementTableJob?.cancel()
        val current = _uiState.value.dashboard?.yearStatement
        if (current?.year == year) {
            _uiState.value = _uiState.value.copy(statementTable = current, loadingStatement = false, statementError = null)
            return
        }
        _uiState.value = _uiState.value.copy(loadingStatement = true, statementError = null)
        statementTableJob = viewModelScope.launch {
            analytics.statementTable(_uiState.value.scope, year).onSuccess { table ->
                _uiState.value = _uiState.value.copy(statementTable = table, loadingStatement = false)
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(loadingStatement = false, statementError = error.message ?: "加载失败")
            }
        }
    }

    fun dismissStatementTable() {
        statementTableJob?.cancel()
        _uiState.value = _uiState.value.copy(statementTable = null, loadingStatement = false, statementError = null)
    }

    fun retry() {
        observeAnalytics()
    }

    private fun observeAnalytics() {
        observeJob?.cancel()
        val current = _uiState.value
        val tRange = trendRange(
            mode = current.rangeMode,
            anchor = anchorDate,
            customRange = current.range,
            weekStartDay = appPreferences.weekStartDay,
            monthStartDay = appPreferences.monthStartDay,
        )
        _uiState.value = current.copy(isLoading = true, error = null)
        observeJob = viewModelScope.launch {
            analytics.observeDashboard(
                AnalyticsQuery(
                    scope = current.scope,
                    range = current.range,
                    rankingType = current.rankingType,
                    categoryShareType = current.categoryShareType,
                    tagAnalysisType = TransactionType.EXPENSE,
                    trendGranularity = analyticsGranularity(current.rangeMode, current.range),
                    trendRange = tRange,
                ),
            ).collect { result ->
                _uiState.value = _uiState.value.copy(
                    dashboard = result.getOrNull() ?: _uiState.value.dashboard?.takeIf {
                        it.query.scope == current.scope && it.query.range == current.range
                    },
                    isLoading = false,
                    error = result.exceptionOrNull()?.message,
                )
            }
        }
    }

    private fun javaDate(date: LocalDate) = JavaLocalDate.of(date.year, date.monthNumber, date.dayOfMonth)
    private fun JavaLocalDate.toKotlinDate() = LocalDate(year, monthValue, dayOfMonth)
}

internal fun analyticsRange(
    mode: AnalyticsRangeMode,
    anchor: LocalDate,
    weekStartDay: WeekStartDay = WeekStartDay.MONDAY,
    monthStartDay: Int = 1,
): DateRange = when (mode) {
    AnalyticsRangeMode.WEEK -> DateRange.ofWeek(anchor, AppTimeZone, weekStartDay)
    AnalyticsRangeMode.MONTH -> DateRange.ofBillingMonth(anchor, monthStartDay, AppTimeZone)
    AnalyticsRangeMode.YEAR -> DateRange.ofYear(anchor.year, AppTimeZone)
    AnalyticsRangeMode.CUSTOM -> DateRange.ofBillingMonth(anchor, monthStartDay, AppTimeZone)
}

internal fun trendRange(
    mode: AnalyticsRangeMode,
    anchor: LocalDate,
    today: LocalDate = Clock.System.now().toLocalDateTime(AppTimeZone).date,
    customRange: DateRange = DateRange.ofMonth(anchor, AppTimeZone),
    weekStartDay: WeekStartDay = WeekStartDay.MONDAY,
    monthStartDay: Int = 1,
): DateRange = when (mode) {
    AnalyticsRangeMode.WEEK -> DateRange.ofWeek(anchor, AppTimeZone, weekStartDay)
    AnalyticsRangeMode.MONTH -> if (monthStartDay == 1) {
        TrendTimeWindowCalculator.monthToDate(anchor, today, AppTimeZone)
    } else {
        DateRange.ofBillingMonth(anchor, monthStartDay, AppTimeZone)
    }
    AnalyticsRangeMode.YEAR -> TrendTimeWindowCalculator.rolling12Months(anchor, AppTimeZone)
    AnalyticsRangeMode.CUSTOM -> customRange
}

private fun AnalyticsDefaultRange.toRangeMode(): AnalyticsRangeMode = when (this) {
    AnalyticsDefaultRange.WEEK -> AnalyticsRangeMode.WEEK
    AnalyticsDefaultRange.MONTH -> AnalyticsRangeMode.MONTH
    AnalyticsDefaultRange.YEAR -> AnalyticsRangeMode.YEAR
}

internal fun analyticsGranularity(mode: AnalyticsRangeMode, range: DateRange): TimeGranularity = when (mode) {
    AnalyticsRangeMode.WEEK, AnalyticsRangeMode.MONTH -> TimeGranularity.DAY
    AnalyticsRangeMode.YEAR -> TimeGranularity.MONTH
    AnalyticsRangeMode.CUSTOM -> {
        if (range.daysCount() <= 90) TimeGranularity.DAY else TimeGranularity.MONTH
    }
}

class AnalyticsViewModelFactory(
    private val sharedApp: SharedApp,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        AnalyticsViewModel(sharedApp.analytics, sharedApp.management, sharedApp.preferences) as T
}
