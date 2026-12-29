package com.omniflow.android.ui.feature.ledger

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.omniflow.core.SharedApp
import com.omniflow.core.domain.model.DayTransactionGroup
import com.omniflow.core.domain.model.Ledger
import com.omniflow.core.domain.model.LedgerAggregator
import com.omniflow.core.domain.model.LedgerId
import com.omniflow.core.domain.model.LedgerOverview
import com.omniflow.core.domain.model.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LedgerListUiState(
    val ledgers: List<Ledger> = emptyList(),
    val defaultLedgerId: LedgerId? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
)

data class LedgerDetailUiState(
    val ledger: Ledger? = null,
    val isDefault: Boolean = false,
    val overview: LedgerOverview = LedgerOverview(0, Money.Zero, Money.Zero),
    val groups: List<DayTransactionGroup> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
)

class LedgerViewModel(
    private val sharedApp: SharedApp,
) : ViewModel() {
    private val covers = sharedApp.covers

    private val _listState = MutableStateFlow(LedgerListUiState())
    val listState: StateFlow<LedgerListUiState> = _listState.asStateFlow()

    private val _detailState = MutableStateFlow(LedgerDetailUiState())
    val detailState: StateFlow<LedgerDetailUiState> = _detailState.asStateFlow()

    private var currentDetailLedgerId: LedgerId? = null
    private var detailJob: kotlinx.coroutines.Job? = null

    init {
        observeLedgers()
    }

    private fun observeLedgers() {
        viewModelScope.launch {
            sharedApp.management.observeLedgers().collect { result ->
                result.fold(
                    onSuccess = { ledgers ->
                        val keys = ledgers.mapNotNullTo(mutableSetOf()) { it.coverKey }
                        withContext(Dispatchers.IO) { covers.reconcile(keys) }
                        _listState.update { it.copy(ledgers = ledgers) }
                        currentDetailLedgerId?.let { activeId ->
                            val updated = ledgers.find { it.id == activeId }
                            _detailState.update { it.copy(ledger = updated) }
                        }
                    },
                    onFailure = { err -> _listState.update { it.copy(error = err.message) } },
                )
            }
        }
        viewModelScope.launch {
            sharedApp.management.observeDefaultLedgerId().collect { result ->
                val defaultId = result.getOrNull()
                _listState.update { it.copy(defaultLedgerId = defaultId) }
                _detailState.update { it.copy(isDefault = currentDetailLedgerId != null && currentDetailLedgerId == defaultId) }
            }
        }
    }

    fun loadLedgerDetail(ledgerId: LedgerId) {
        currentDetailLedgerId = ledgerId
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            _detailState.update { it.copy(isLoading = true, error = null) }
            val result = sharedApp.management.ledgerGroups(ledgerId)
            if (currentDetailLedgerId != ledgerId) return@launch
            val groups = result.getOrNull().orEmpty()
            val overview = LedgerAggregator.calculateOverview(groups)
            _detailState.update {
                it.copy(
                    ledger = _listState.value.ledgers.find { ledger -> ledger.id == ledgerId },
                    isDefault = _listState.value.defaultLedgerId == ledgerId,
                    overview = overview,
                    groups = groups,
                    isLoading = false,
                    error = result.exceptionOrNull()?.message,
                )
            }
        }
    }

    fun closeLedgerDetail() {
        detailJob?.cancel()
        currentDetailLedgerId = null
        _detailState.value = LedgerDetailUiState()
    }

    fun clearError() {
        _listState.update { it.copy(error = null) }
    }

    fun saveLedger(original: Ledger?, name: String, cover: String, draft: Bitmap?) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val key = draft?.let(covers::save) ?: cover
                val ledger = Ledger(original?.id ?: java.util.UUID.randomUUID().toString(), name, key)
                val result = if (original == null) sharedApp.createLedger(ledger) else sharedApp.updateLedger(ledger)
                if (result.isFailure && draft != null) covers.delete(key)
                result.getOrThrow()
            }.onFailure { err ->
                _listState.update { it.copy(error = err.message) }
                if (original != null && _detailState.value.ledger?.id == original.id) {
                    _detailState.update { it.copy(error = err.message) }
                }
            }
        }
    }

    fun setDefaultLedger(id: LedgerId) {
        viewModelScope.launch(Dispatchers.IO) {
            sharedApp.setDefaultLedger(id).fold(
                onSuccess = {
                    _listState.update { it.copy(defaultLedgerId = id) }
                    if (_detailState.value.ledger?.id == id) {
                        _detailState.update { it.copy(isDefault = true) }
                    }
                },
                onFailure = { err -> _listState.update { it.copy(error = err.message) } },
            )
        }
    }

    fun deleteLedger(id: LedgerId) {
        viewModelScope.launch(Dispatchers.IO) {
            sharedApp.deleteLedger(id).onFailure { err ->
                _listState.update { it.copy(error = err.message) }
            }
        }
    }
}

class LedgerViewModelFactory(
    private val sharedApp: SharedApp,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return LedgerViewModel(sharedApp) as T
    }
}
