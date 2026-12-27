package com.omniflow.android.ui.feature.reconciliation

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
import com.omniflow.core.domain.model.RoleId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.toLocalDateTime

enum class ReconciliationViewMode(val label: String) {
    MONTHLY("月度对账"),
    ANNUAL("年度总览"),
}

data class ReconciliationUiState(
    val currentPeriod: String = "",
    val selectedYear: Int = 2026,
    val selectedPeriod: String = "2026-12",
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
    val statusMessage: String? = null,
    val error: String? = null,
) {
    val isCurrentPeriod: Boolean get() = selectedPeriod == currentPeriod
    fun roleNameFor(roleId: RoleId): String = AccountRole.displayNameFor(roleId, roles)
}

@OptIn(ExperimentalCoroutinesApi::class)
class ReconciliationViewModel(
    private val sharedApp: SharedApp,
) : ViewModel() {

    private val today = Clock.System.now().toLocalDateTime(AppTimeZone).date
    private val currentPeriod = "${today.year}-${today.monthNumber.toString().padStart(2, '0')}"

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
            queryFlow.flatMapLatest { params ->
                combine(
                    sharedApp.management.observeAccounts(),
                    sharedApp.management.observeAccountRoles(),
                    sharedApp.reconciliation.observeAllPeriods(),
                    sharedApp.reconciliation.observeAnnualReport(params.year, params.roleId),
                    sharedApp.reconciliation.observePeriodSnapshot(params.period, params.roleId),
                ) { accountsResult, rolesResult, periods, annualResult, periodResult ->
                    CombinedReconciliationData(
                        params = params,
                        accountsResult = accountsResult,
                        rolesResult = rolesResult,
                        periods = periods,
                        annualResult = annualResult,
                        periodResult = periodResult,
                    )
                }
            }.collect { data ->
                val roles = data.rolesResult.getOrDefault(AccountRole.DefaultRoles)
                val effectiveRoleId = data.params.roleId?.takeIf { id -> roles.any { it.id == id } }
                if (effectiveRoleId != data.params.roleId) {
                    queryFlow.update { it.copy(roleId = effectiveRoleId) }
                }
                val allAccounts = data.accountsResult.getOrNull().orEmpty().filter { it.deletedAt == null }
                val includedScoped = allAccounts.filter {
                    it.includeInTotalAssets && (effectiveRoleId == null || it.ownerRole == effectiveRoleId)
                }
                val yearsFromPeriods = data.periods.mapNotNull { it.take(4).toIntOrNull() }
                val years = (yearsFromPeriods + listOf(today.year, today.year - 1, data.params.year))
                    .distinct()
                    .sortedDescending()

                val errorMsg = data.annualResult.exceptionOrNull()?.message
                    ?: data.periodResult.exceptionOrNull()?.message
                    ?: data.accountsResult.exceptionOrNull()?.message

                _state.update {
                    it.copy(
                        selectedYear = data.params.year,
                        selectedPeriod = data.params.period,
                        roles = roles,
                        selectedRoleId = effectiveRoleId,
                        availableYears = years,
                        recordedPeriods = data.periods.toSet(),
                        scopedAccounts = includedScoped,
                        accountById = allAccounts.associateBy { acc -> acc.id },
                        annualReport = data.annualResult.getOrNull(),
                        periodSnapshot = data.periodResult.getOrNull(),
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

    fun addRole(name: String) {
        viewModelScope.launch {
            runCatching { sharedApp.accountRoles.create(name) }
                .onFailure { err -> _state.update { it.copy(error = err.message) } }
                .onSuccess { _state.update { it.copy(error = null) } }
        }
    }

    fun renameRole(roleId: RoleId, newName: String) {
        viewModelScope.launch {
            runCatching { sharedApp.accountRoles.rename(roleId, newName) }
                .onFailure { err -> _state.update { it.copy(error = err.message) } }
                .onSuccess { _state.update { it.copy(error = null) } }
        }
    }

    fun deleteRole(roleId: RoleId, fallbackRoleId: RoleId) {
        viewModelScope.launch {
            runCatching { sharedApp.accountRoles.delete(roleId, fallbackRoleId) }
                .onFailure { err -> _state.update { it.copy(error = err.message) } }
                .onSuccess {
                    if (queryFlow.value.roleId == roleId) {
                        selectRole(null)
                    } else {
                        _state.update { it.copy(error = null) }
                    }
                }
        }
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

    fun clearStatusMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    fun snapshotAllAccounts() {
        val period = _state.value.selectedPeriod
        viewModelScope.launch {
            sharedApp.reconciliation.snapshotAllAccounts(period).fold(
                onSuccess = { count ->
                    _state.update {
                        it.copy(
                            statusMessage = if (count > 0) "已将 $count 个账户当前余额快照至 $period" else "暂无可快照的账户",
                            error = null,
                        )
                    }
                },
                onFailure = { err ->
                    _state.update { it.copy(error = err.message) }
                },
            )
        }
    }

    fun recordAccountAudit(
        accountId: AccountId,
        balance: Money,
        availableLimit: Money?,
        profitLoss: Money,
        syncToLiveAccount: Boolean = _state.value.isCurrentPeriod,
    ) {
        val period = _state.value.selectedPeriod
        viewModelScope.launch {
            sharedApp.reconciliation.recordAccountUpdate(
                accountId = accountId,
                period = period,
                balance = balance,
                availableLimit = availableLimit,
                profitLoss = profitLoss,
                syncToLiveAccount = syncToLiveAccount,
            ).onFailure { err ->
                _state.update { it.copy(error = err.message) }
            }
        }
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

    fun updateMonthlyNotes(notes: String) {
        val period = _state.value.selectedPeriod
        viewModelScope.launch {
            sharedApp.reconciliation.updateMonthlyNotes(period = period, notes = notes)
                .onFailure { err -> _state.update { it.copy(error = err.message) } }
        }
    }

    fun updateMonthlyIncome(roleIncomes: Map<RoleId, Money>) {
        val period = _state.value.selectedPeriod
        val notes = _state.value.periodSnapshot?.meta?.notes.orEmpty()
        viewModelScope.launch {
            sharedApp.reconciliation.updateMonthlyMeta(
                period = period,
                roleIncomes = roleIncomes,
                notes = notes,
            ).onFailure { err -> _state.update { it.copy(error = err.message) } }
        }
    }

    private data class CombinedReconciliationData(
        val params: QueryParams,
        val accountsResult: Result<List<Account>>,
        val rolesResult: Result<List<AccountRole>>,
        val periods: List<String>,
        val annualResult: Result<ReconciliationAnnualReport>,
        val periodResult: Result<PeriodReconciliationSnapshot?>,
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
