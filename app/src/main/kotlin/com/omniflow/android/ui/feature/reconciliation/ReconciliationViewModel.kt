package com.omniflow.android.ui.feature.reconciliation

import com.omniflow.android.ui.appDates
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.omniflow.core.SharedApp
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.MonthlyLedgerIncomeReference
import com.omniflow.core.domain.model.PeriodReconciliationSnapshot
import com.omniflow.core.domain.model.ReconciliationAnnualReport
import com.omniflow.core.domain.model.ReconciliationHistory
import com.omniflow.core.domain.model.RoleId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.toLocalDateTime

enum class ReconciliationViewMode(val label: String) {
    MONTHLY("月度对账"),
    ANNUAL("年度分析"),
}

data class ReconciliationUiState(
    val currentPeriod: String,
    val selectedYear: Int,
    val selectedPeriod: String = currentPeriod,
    val roles: List<AccountRole> = AccountRole.DefaultRoles,
    val selectedRoleId: RoleId? = null,
    val viewMode: ReconciliationViewMode = ReconciliationViewMode.MONTHLY,
    val hideAmount: Boolean = false,
    val showUnrecordedMonthsInAnnual: Boolean = false,
    val availableYears: List<Int> = emptyList(),
    val recordedPeriods: Set<String> = emptySet(),
    val scopedAccounts: List<Account> = emptyList(),
    val accountById: Map<AccountId, Account> = emptyMap(),
    val annualReport: ReconciliationAnnualReport? = null,
    val periodSnapshot: PeriodReconciliationSnapshot? = null,
    val ledgerIncomeRef: MonthlyLedgerIncomeReference? = null,
    val error: String? = null,
) {
    val isCurrentPeriod: Boolean get() = selectedPeriod == currentPeriod
    fun roleNameFor(roleId: RoleId): String = AccountRole.displayNameFor(roleId, roles)
}

@OptIn(ExperimentalCoroutinesApi::class)
class ReconciliationViewModel(
    private val sharedApp: SharedApp,
) : ViewModel() {

    private val today get() = Clock.System.now().toLocalDateTime(AppTimeZone).date
    private val currentPeriod get() = today.toString().take(7)

    private data class QueryParams(
        val year: Int,
        val period: String,
        val roleId: RoleId?,
    )

    private val queryFlow = MutableStateFlow(
        QueryParams(
            year = today.year,
            period = currentPeriod,
            roleId = null,
        ),
    )

    private val _state = MutableStateFlow(
        ReconciliationUiState(
            currentPeriod = currentPeriod,
            selectedYear = today.year,
            selectedPeriod = currentPeriod,
            availableYears = listOf(today.year, today.year - 1),
        ),
    )
    val state: StateFlow<ReconciliationUiState> = _state.asStateFlow()

    private var ledgerIncomeRefJob: kotlinx.coroutines.Job? = null

    init {
        viewModelScope.launch {
            appDates.collect { date ->
                _state.update { state ->
                    state.copy(
                        currentPeriod = date.toString().take(7),
                        availableYears = (state.availableYears + date.year).distinct().sortedDescending(),
                    )
                }
            }
        }
        viewModelScope.launch {
            val history = queryFlow.map { it.roleId }.distinctUntilChanged()
                .flatMapLatest { roleId -> sharedApp.reconciliation.observeHistory(roleId).map { roleId to it } }
            combine(queryFlow, sharedApp.management.observeAccounts(), history) { params, accounts, (roleId, result) ->
                if (params.roleId == roleId) CombinedReconciliationData(params, accounts, result) else null
            }.collect { data ->
                if (data == null) return@collect
                val snapshots = data.history.getOrNull()
                val roles = snapshots?.roles ?: AccountRole.DefaultRoles
                val periods = snapshots?.recordedPeriods.orEmpty()
                val effectiveRoleId = data.params.roleId?.takeIf { id -> roles.any { it.id == id } }
                if (effectiveRoleId != data.params.roleId) {
                    queryFlow.update { it.copy(roleId = effectiveRoleId) }
                }
                val allAccounts = data.accountsResult.getOrNull().orEmpty()
                val includedScoped = allAccounts.filter {
                    it.includeInTotalAssets && (effectiveRoleId == null || it.ownerRole == effectiveRoleId)
                }
                val yearsFromPeriods = periods.mapNotNull { it.take(4).toIntOrNull() }
                val years = (yearsFromPeriods + listOf(today.year, today.year - 1, data.params.year))
                    .distinct()
                    .sortedDescending()

                val errorMsg = data.history.exceptionOrNull()?.message
                    ?: data.accountsResult.exceptionOrNull()?.message

                _state.update {
                    it.copy(
                        selectedYear = data.params.year,
                        selectedPeriod = data.params.period,
                        roles = roles,
                        selectedRoleId = effectiveRoleId,
                        availableYears = years,
                        recordedPeriods = periods.toSet(),
                        scopedAccounts = includedScoped,
                        accountById = allAccounts.associateBy { acc -> acc.id },
                        annualReport = snapshots?.annualReport(data.params.year),
                        periodSnapshot = snapshots?.period(data.params.period),
                        ledgerIncomeRef = if (it.selectedPeriod != data.params.period) null else it.ledgerIncomeRef,
                        error = errorMsg,
                    )
                }
            }
        }
    }

    fun selectYear(year: Int) {
        val monthPart = queryFlow.value.period.takeLast(2)
        val nextPeriod = "$year-$monthPart"
        queryFlow.update { it.copy(year = year, period = nextPeriod) }
    }

    fun selectPeriod(period: String) {
        val year = period.take(4).toIntOrNull() ?: queryFlow.value.year
        queryFlow.update { it.copy(year = year, period = period) }
    }

    fun shiftMonth(delta: Int) {
        val parts = queryFlow.value.period.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: today.year
        val month = parts.getOrNull(1)?.toIntOrNull() ?: today.monthNumber
        val totalMonths = year * 12 + (month - 1) + delta
        val nextYear = totalMonths / 12
        val nextMonth = (totalMonths % 12) + 1
        val nextPeriod = "$nextYear-${nextMonth.toString().padStart(2, '0')}"
        queryFlow.update { it.copy(year = nextYear, period = nextPeriod) }
    }

    fun selectRole(roleId: RoleId?) {
        queryFlow.update { it.copy(roleId = roleId) }
    }

    fun setViewMode(mode: ReconciliationViewMode) {
        _state.update { it.copy(viewMode = mode) }
    }

    fun toggleHideAmount() {
        _state.update { it.copy(hideAmount = !it.hideAmount) }
    }

    fun toggleShowUnrecordedMonths() {
        _state.update { it.copy(showUnrecordedMonthsInAnnual = !it.showUnrecordedMonthsInAnnual) }
    }

    suspend fun recordAccountAudit(
        accountId: AccountId,
        balance: Money,
        availableLimit: Money?,
        profitLoss: Money,
    ): Result<Unit> {
        val state = _state.value
        return sharedApp.reconciliation.recordAccountUpdate(
            accountId, state.selectedPeriod, balance, availableLimit, profitLoss, state.isCurrentPeriod,
            snapshotPeriod = state.periodSnapshot?.accountItems?.firstOrNull { it.accountId == accountId }
                ?.entry?.period ?: state.selectedPeriod,
        )
    }

    fun loadLedgerIncomeReference() {
        val period = _state.value.selectedPeriod
        ledgerIncomeRefJob?.cancel()
        ledgerIncomeRefJob = viewModelScope.launch {
            sharedApp.reconciliation.getLedgerIncomeReference(period).onSuccess { ref ->
                if (_state.value.selectedPeriod == period) {
                    _state.update { it.copy(ledgerIncomeRef = ref) }
                }
            }
        }
    }

    fun updateMonthlyIncome(roleIncomes: Map<RoleId, Money>) {
        val state = _state.value
        viewModelScope.launch(Dispatchers.IO) {
            sharedApp.reconciliation.updateMonthlyMeta(
                period = state.selectedPeriod,
                roleIncomes = roleIncomes,
                notes = state.periodSnapshot?.meta?.notes.orEmpty(),
            ).onFailure { err -> _state.update { it.copy(error = err.message) } }
        }
    }

    private data class CombinedReconciliationData(
        val params: QueryParams,
        val accountsResult: Result<List<Account>>,
        val history: Result<ReconciliationHistory>,
    )
}

class ReconciliationViewModelFactory(
    private val sharedApp: SharedApp,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return ReconciliationViewModel(sharedApp) as T
    }
}
