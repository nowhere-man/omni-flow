package com.omniflow.android.ui.feature.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.omniflow.core.SharedApp
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.RoleId
import com.omniflow.core.domain.model.TransactionListItem
import com.omniflow.core.domain.model.TransactionSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock

data class AccountListUiState(
    val accounts: List<Account> = emptyList(),
    val filteredAccounts: List<Account> = emptyList(),
    val roles: List<AccountRole> = AccountRole.DefaultRoles,
    val selectedRoleId: RoleId? = null,
    val error: String? = null,
) {
    fun roleNameFor(roleId: RoleId): String = AccountRole.displayNameFor(roleId, roles)
}

data class AccountDetailUiState(
    val account: Account? = null,
    val roles: List<AccountRole> = AccountRole.DefaultRoles,
    val transactions: List<TransactionListItem> = emptyList(),
    val summary: TransactionSummary = TransactionSummary(Money.Zero, Money.Zero),
    val totalCount: Int = 0,
    val isLoading: Boolean = false,
    val error: String? = null,
)

class AccountViewModel(
    private val sharedApp: SharedApp,
) : ViewModel() {

    private val _listState = MutableStateFlow(AccountListUiState())
    val listState: StateFlow<AccountListUiState> = _listState.asStateFlow()

    private val _detailState = MutableStateFlow(AccountDetailUiState())
    val detailState: StateFlow<AccountDetailUiState> = _detailState.asStateFlow()

    private var currentDetailAccountId: AccountId? = null
    private var detailJob: kotlinx.coroutines.Job? = null

    init {
        observeAccountsAndRoles()
    }

    private fun observeAccountsAndRoles() {
        viewModelScope.launch {
            combine(
                sharedApp.management.observeAccounts(),
                sharedApp.management.observeAccountRoles(),
            ) { accountsResult, rolesResult ->
                accountsResult to rolesResult
            }.collect { (accountsResult, rolesResult) ->
                val roles = rolesResult.getOrDefault(AccountRole.DefaultRoles)
                _detailState.update { it.copy(roles = roles) }
                accountsResult.fold(
                    onSuccess = { accounts ->
                        val activeRoleId = _listState.value.selectedRoleId?.takeIf { id ->
                            roles.any { it.id == id }
                        }
                        recomputeState(accounts = accounts, roles = roles, selectedRoleId = activeRoleId)
                        currentDetailAccountId?.let { activeId ->
                            val updated = accounts.find { it.id == activeId }
                            _detailState.update { it.copy(account = updated) }
                        }
                    },
                    onFailure = { err ->
                        _listState.update { it.copy(roles = roles, error = err.message) }
                    },
                )
            }
        }
    }

    private fun recomputeState(
        accounts: List<Account>,
        roles: List<AccountRole>,
        selectedRoleId: RoleId?,
    ) {
        val filtered = if (selectedRoleId == null) {
            accounts
        } else {
            accounts.filter { it.ownerRole == selectedRoleId }
        }

        _listState.update {
            it.copy(
                accounts = accounts,
                filteredAccounts = filtered,
                roles = roles,
                selectedRoleId = selectedRoleId,
                error = null,
            )
        }
    }

    fun selectRole(roleId: RoleId?) {
        val current = _listState.value
        recomputeState(accounts = current.accounts, roles = current.roles, selectedRoleId = roleId)
    }

    fun closeAccountDetail() {
        detailJob?.cancel()
        currentDetailAccountId = null
        _detailState.value = AccountDetailUiState(roles = _listState.value.roles)
    }

    fun addRole(name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { sharedApp.accountRoles.create(name) }
                .onFailure { err -> _listState.update { it.copy(error = err.message) } }
                .onSuccess { _listState.update { it.copy(error = null) } }
        }
    }

    fun renameRole(roleId: RoleId, newName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { sharedApp.accountRoles.rename(roleId, newName) }
                .onFailure { err -> _listState.update { it.copy(error = err.message) } }
                .onSuccess { _listState.update { it.copy(error = null) } }
        }
    }

    fun deleteRole(roleId: RoleId, fallbackRoleId: RoleId) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { sharedApp.accountRoles.delete(roleId, fallbackRoleId) }
                .onFailure { err -> _listState.update { it.copy(error = err.message) } }
                .onSuccess {
                    if (_listState.value.selectedRoleId == roleId) {
                        selectRole(null)
                    } else {
                        _listState.update { it.copy(error = null) }
                    }
                }
        }
    }

    fun loadAccountDetail(accountId: AccountId) {
        detailJob?.cancel()
        currentDetailAccountId = accountId
        val account = _listState.value.accounts.find { it.id == accountId }
        _detailState.update { it.copy(account = account, isLoading = true, error = null) }
        detailJob = viewModelScope.launch {
            sharedApp.management.observeAccountActivity(accountId, limit = 15).collect { result ->
                val activity = result.getOrNull()
                _detailState.update {
                    it.copy(
                        transactions = activity?.recent.orEmpty(),
                        summary = activity?.summary ?: TransactionSummary(Money.Zero, Money.Zero),
                        totalCount = activity?.count ?: 0,
                        isLoading = false,
                        error = result.exceptionOrNull()?.message,
                    )
                }
            }
        }
    }

    fun createAccount(
        name: String,
        type: AccountType,
        iconKey: String,
        note: String?,
        balance: Money,
        includeInTotalAssets: Boolean,
        roleId: RoleId = _listState.value.roles.firstOrNull()?.id ?: AccountRole.DEFAULT_HUSBAND_ID,
        creditLimit: Money = Money.Zero,
        availableLimit: Money? = null,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val account = Account(
                id = "acc-${Clock.System.now().toEpochMilliseconds()}",
                name = name,
                type = type,
                iconKey = iconKey,
                note = note,
                balance = balance,
                creditLimit = creditLimit,
                availableLimit = availableLimit,
                ownerRole = roleId,
                includeInTotalAssets = includeInTotalAssets,
            )
            sharedApp.createAccount(account).onFailure { err ->
                _listState.update { it.copy(error = err.message) }
            }
        }
    }

    fun updateAccount(
        id: AccountId,
        name: String,
        type: AccountType,
        iconKey: String,
        note: String?,
        balance: Money,
        includeInTotalAssets: Boolean,
        roleId: RoleId = _listState.value.roles.firstOrNull()?.id ?: AccountRole.DEFAULT_HUSBAND_ID,
        creditLimit: Money = Money.Zero,
        availableLimit: Money? = null,
        sortOrder: Int = 0,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val existingProfitLoss = _listState.value.accounts.firstOrNull { it.id == id }?.profitLoss
                ?: _detailState.value.account?.takeIf { it.id == id }?.profitLoss
                ?: Money.Zero
            val account = Account(
                id = id,
                name = name,
                type = type,
                iconKey = iconKey,
                note = note,
                balance = balance,
                creditLimit = creditLimit,
                availableLimit = availableLimit,
                profitLoss = existingProfitLoss,
                ownerRole = roleId,
                includeInTotalAssets = includeInTotalAssets,
                sortOrder = sortOrder,
            )
            sharedApp.updateAccount(account).onFailure { err ->
                _listState.update { it.copy(error = err.message) }
            }
        }
    }

    fun reorderAccounts(orderedIds: List<AccountId>) {
        viewModelScope.launch(Dispatchers.IO) {
            sharedApp.reorderAccounts(orderedIds).onFailure { err ->
                _listState.update { it.copy(error = err.message) }
            }
        }
    }

    fun calibrateAccountFinance(
        accountId: AccountId,
        balance: Money,
        availableLimit: Money?,
        profitLoss: Money,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            sharedApp.calibrateAccountFinance(accountId, balance, availableLimit, profitLoss).onFailure { err ->
                _detailState.update { it.copy(error = err.message) }
            }
        }
    }

    fun deleteAccount(accountId: AccountId, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { sharedApp.deleteAccount(accountId) }.fold(
                onSuccess = { onSuccess() },
                onFailure = { err -> _detailState.update { it.copy(error = err.message) } },
            )
        }
    }
}

class AccountViewModelFactory(
    private val sharedApp: SharedApp,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return AccountViewModel(sharedApp) as T
    }
}
