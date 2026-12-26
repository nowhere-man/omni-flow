package com.omniflow.android.ui.feature.asset

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.omniflow.core.SharedApp
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountSummary
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.AssetOverview
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.PeriodReconciliationSnapshot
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

data class AssetUiState(
    val overview: AssetOverview = AssetOverview(
        summary = AccountSummary(Money.Zero, Money.Zero),
        debtRatio = 0f,
        liquidAccounts = emptyList(),
        liquidTotal = Money.Zero,
        investmentAccounts = emptyList(),
        investmentTotal = Money.Zero,
        investmentProfitLoss = Money.Zero,
        creditCards = emptyList(),
        creditCardDebt = Money.Zero,
        totalCreditLimit = Money.Zero,
        excludedAccounts = emptyList(),
        breakdown = emptyList(),
        roleBreakdowns = emptyList(),
    ),
    val selectedRole: AccountRole? = null,
    val selectedBreakdownKey: String? = null,
    val hideAmount: Boolean = false,
    val excludedExpanded: Boolean = false,
    val currentPeriod: String = "",
    val latestSnapshotPeriod: String? = null,
    val netWorthDeltaFromLastSnapshot: Money? = null,
    val currentPeriodConfirmedCount: Int = 0,
    val totalIncludedAccountCount: Int = 0,
    val error: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class AssetViewModel(
    private val sharedApp: SharedApp,
) : ViewModel() {

    private val currentPeriod: String = run {
        val today = Clock.System.now().toLocalDateTime(AppTimeZone).date
        "${today.year}-${today.monthNumber.toString().padStart(2, '0')}"
    }

    private val selectedRoleFlow = MutableStateFlow<AccountRole?>(null)
    private val _state = MutableStateFlow(AssetUiState(currentPeriod = currentPeriod))
    val state: StateFlow<AssetUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            selectedRoleFlow.flatMapLatest { role ->
                combine(
                    sharedApp.management.observeAccounts(),
                    sharedApp.reconciliation.observeLatestSnapshot(role),
                    sharedApp.reconciliation.observePeriodSnapshot(currentPeriod, role),
                ) { accountsResult, latestResult, currentPeriodResult ->
                    Triple(accountsResult, latestResult, currentPeriodResult) to role
                }
            }.collect { (results, role) ->
                val (accountsResult, latestResult, currentPeriodResult) = results
                accountsResult.fold(
                    onSuccess = { accounts ->
                        val overview = AccountAggregator.buildAssetOverview(accounts, role)
                        val latestSnapshot: PeriodReconciliationSnapshot? = latestResult.getOrNull()
                        val currentSnapshot: PeriodReconciliationSnapshot? = currentPeriodResult.getOrNull()
                        val totalIncluded = overview.liquidAccounts.size +
                            overview.investmentAccounts.size +
                            overview.creditCards.size

                        val baselineSnapshot = if (latestSnapshot?.period == currentPeriod && latestSnapshot.previousNetAssets != null) {
                            latestSnapshot
                        } else {
                            latestSnapshot
                        }
                        val deltaFromSnapshot = baselineSnapshot?.let { snap ->
                            if (snap.period == currentPeriod && snap.previousNetAssets != null) {
                                overview.summary.netAssets - snap.previousNetAssets!!
                            } else if (snap.period != currentPeriod) {
                                overview.summary.netAssets - snap.netAssets
                            } else {
                                null
                            }
                        }
                        val baselineLabel = baselineSnapshot?.let { snap ->
                            if (snap.period == currentPeriod && snap.previousNetAssets != null) {
                                "较上期"
                            } else if (snap.period != currentPeriod) {
                                "较 ${snap.period}"
                            } else {
                                null
                            }
                        }

                        _state.update {
                            it.copy(
                                overview = overview,
                                selectedRole = role,
                                latestSnapshotPeriod = baselineLabel,
                                netWorthDeltaFromLastSnapshot = deltaFromSnapshot,
                                currentPeriodConfirmedCount = currentSnapshot?.confirmedAccountCount ?: 0,
                                totalIncludedAccountCount = totalIncluded,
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
    }

    fun selectRole(role: AccountRole?) {
        selectedRoleFlow.value = role
        _state.update { it.copy(selectedRole = role, selectedBreakdownKey = null) }
    }

    fun toggleBreakdownSelection(key: String) {
        _state.update {
            it.copy(selectedBreakdownKey = if (it.selectedBreakdownKey == key) null else key)
        }
    }

    fun toggleHideAmount() {
        _state.update { it.copy(hideAmount = !it.hideAmount) }
    }

    fun toggleExcludedExpanded() {
        _state.update { it.copy(excludedExpanded = !it.excludedExpanded) }
    }
}

class AssetViewModelFactory(
    private val sharedApp: SharedApp,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return AssetViewModel(sharedApp) as T
    }
}
