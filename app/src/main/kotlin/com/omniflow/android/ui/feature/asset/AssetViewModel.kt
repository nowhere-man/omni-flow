package com.omniflow.android.ui.feature.asset

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.omniflow.core.SharedApp
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountSummary
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.AssetOverview
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.PeriodReconciliationSnapshot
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
    val roles: List<AccountRole> = AccountRole.DefaultRoles,
    val selectedRoleId: RoleId? = null,
    val selectedBreakdownKey: String? = null,
    val latestSnapshotPeriod: String? = null,
    val netWorthDeltaFromLastSnapshot: Money? = null,
    val error: String? = null,
) {
    fun roleNameFor(roleId: RoleId): String = AccountRole.displayNameFor(roleId, roles)
}

@OptIn(ExperimentalCoroutinesApi::class)
class AssetViewModel(
    private val sharedApp: SharedApp,
) : ViewModel() {

    private val currentPeriod: String = run {
        val today = Clock.System.now().toLocalDateTime(AppTimeZone).date
        "${today.year}-${today.monthNumber.toString().padStart(2, '0')}"
    }

    private val selectedRoleFlow = MutableStateFlow<RoleId?>(null)
    private val _state = MutableStateFlow(AssetUiState())
    val state: StateFlow<AssetUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            selectedRoleFlow.flatMapLatest { roleId ->
                combine(
                    sharedApp.management.observeAccounts(),
                    sharedApp.management.observeAccountRoles(),
                    sharedApp.reconciliation.observeLatestSnapshot(roleId),
                ) { accountsResult, rolesResult, latestResult ->
                    Triple(accountsResult, rolesResult, latestResult) to roleId
                }
            }.collect { (results, roleId) ->
                val (accountsResult, rolesResult, latestResult) = results
                val roles = rolesResult.getOrDefault(AccountRole.DefaultRoles)
                val effectiveRoleId = roleId?.takeIf { id -> roles.any { it.id == id } }
                if (effectiveRoleId != roleId) {
                    selectedRoleFlow.value = effectiveRoleId
                }
                accountsResult.fold(
                    onSuccess = { accounts ->
                        val overview = AccountAggregator.buildAssetOverview(accounts, effectiveRoleId, roles)
                        val latestSnapshot: PeriodReconciliationSnapshot? = latestResult.getOrNull()

                        val deltaFromSnapshot = latestSnapshot?.let { snap ->
                            if (snap.period == currentPeriod && snap.previousNetAssets != null) {
                                overview.summary.netAssets - snap.previousNetAssets!!
                            } else if (snap.period != currentPeriod) {
                                overview.summary.netAssets - snap.netAssets
                            } else {
                                null
                            }
                        }
                        val baselineLabel = latestSnapshot?.let { snap ->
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
                                selectedBreakdownKey = it.selectedBreakdownKey?.takeIf { key -> overview.breakdown.any { entry -> entry.key == key } },
                                roles = roles,
                                selectedRoleId = effectiveRoleId,
                                latestSnapshotPeriod = baselineLabel,
                                netWorthDeltaFromLastSnapshot = deltaFromSnapshot,
                                error = null,
                            )
                        }
                    },
                    onFailure = { err ->
                        _state.update { it.copy(roles = roles, error = err.message) }
                    },
                )
            }
        }
    }

    fun selectRole(roleId: RoleId?) {
        selectedRoleFlow.value = roleId
        _state.update { it.copy(selectedRoleId = roleId, selectedBreakdownKey = null) }
    }

    fun toggleBreakdownSelection(key: String) {
        _state.update {
            it.copy(selectedBreakdownKey = if (it.selectedBreakdownKey == key) null else key)
        }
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
