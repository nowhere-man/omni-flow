package com.omniflow.android.ui.feature.search

import com.omniflow.core.domain.model.Tag
import com.omniflow.core.domain.model.SearchResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.ensureActive
import com.omniflow.android.ui.toMoneyOrNull
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AmountFilter
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.Ledger
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.TransactionSearchQuery
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.searchCategories
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SearchController(
    private val scope: CoroutineScope,
    private val search: suspend (TransactionSearchQuery) -> Result<SearchResult>,
    private val categoriesFor: (String?) -> Flow<Result<List<Category>>>,
    private val tagsFor: (String?) -> Flow<Result<List<Tag>>>,
) {
    private val _searchUiState = MutableStateFlow(SearchUiState())
    val searchUiState: StateFlow<SearchUiState> = _searchUiState.asStateFlow()

    private var searchJob: Job? = null
    private var searchCategoriesJob: Job? = null
    private var searchTagsJob: Job? = null
    private var observedScope: LedgerScope? = null

    init {
        observeSearchScope(LedgerScope.All)
    }

    fun onLedgersUpdated(ledgers: List<Ledger>) {
        val selected = _searchUiState.value.query.scope as? LedgerScope.Single
        if (selected != null && ledgers.none { it.id == selected.ledgerId }) clearSearch()
        _searchUiState.value = _searchUiState.value.copy(ledgers = ledgers)
    }

    fun onAccountsUpdated(accounts: List<Account>) {
        _searchUiState.value = _searchUiState.value.copy(accounts = accounts)
    }

    fun onAccountRolesUpdated(roles: List<com.omniflow.core.domain.model.AccountRole>) {
        _searchUiState.value = _searchUiState.value.copy(accountRoles = roles)
    }

    fun setSearchKeyword(keyword: String) = updateDraft(_searchUiState.value.query.copy(keyword = keyword))

    fun setSearchScope(scope: LedgerScope) {
        updateDraft(_searchUiState.value.query.withScope(scope))
        observeSearchScope(scope)
    }

    fun setSearchType(type: TransactionType?) = updateDraft(_searchUiState.value.query.withType(type))

    fun setSearchCategory(primary: Category?, secondary: Category?) =
        updateDraft(_searchUiState.value.query.withCategory(primary, secondary))

    fun toggleSearchTag(tagName: String) {
        val current = _searchUiState.value.query.tagNames
        val updated = if (tagName in current) current - tagName else current + tagName
        updateDraft(
            _searchUiState.value.query.copy(
                tagNames = updated,
                tagText = if (updated.size == 1) updated.first() else "",
            ),
        )
    }

    fun setSearchNoteText(value: String) = updateDraft(_searchUiState.value.query.copy(noteText = value))

    fun setSearchAmount(minimumText: String, maximumText: String) {
        _searchUiState.value = _searchUiState.value.copy(
            minimumAmountText = minimumText,
            maximumAmountText = maximumText,
            error = null,
        )
        updateDraft(_searchUiState.value.query.copy(amount = AmountFilter()))
    }

    fun setSearchDateRange(range: DateRange?) = updateDraft(_searchUiState.value.query.copy(dateRange = range))

    fun setSearchAccount(accountId: String?) = updateDraft(_searchUiState.value.query.copy(accountId = accountId))

    fun clearSearch() {
        searchJob?.cancel()
        val resetQuery = TransactionSearchQuery()
        _searchUiState.value = _searchUiState.value.copy(
            query = resetQuery,
            result = null,
            minimumAmountText = "",
            maximumAmountText = "",
            isLoading = false,
            error = null,
        )
        observeSearchScope(resetQuery.scope)
    }

    fun runSearch() {
        val state = _searchUiState.value
        val amount = searchAmountFilter(state.minimumAmountText, state.maximumAmountText).getOrElse { error ->
            searchJob?.cancel()
            _searchUiState.value = state.copy(result = null, isLoading = false, error = error.message)
            return
        }
        val query = state.query.copy(amount = amount)
        updateDraft(query)
        runQuery(query)
    }

    fun openSearchFor(query: TransactionSearchQuery) {
        _searchUiState.value = _searchUiState.value.copy(
            query = query,
            result = null,
            minimumAmountText = "",
            maximumAmountText = "",
        )
        runQuery(query)
        observeSearchScope(query.scope)
    }

    private fun updateDraft(query: TransactionSearchQuery) {
        searchJob?.cancel()
        _searchUiState.value = _searchUiState.value.copy(query = query, result = null, isLoading = false, error = null)
    }

    private fun runQuery(query: TransactionSearchQuery) {
        searchJob?.cancel()
        if (!query.hasFilters) {
            _searchUiState.value = _searchUiState.value.copy(result = null, isLoading = false, error = null)
            return
        }
        _searchUiState.value = _searchUiState.value.copy(result = null, isLoading = true, error = null)
        searchJob = scope.launch {
            val response = search(query)
            ensureActive()
            if (_searchUiState.value.query != query) return@launch
            response.onSuccess { result ->
                _searchUiState.value = _searchUiState.value.copy(result = result, isLoading = false)
            }.onFailure { error ->
                _searchUiState.value = _searchUiState.value.copy(isLoading = false, error = error.message)
            }
        }
    }

    private fun observeSearchScope(scope: LedgerScope) {
        if (observedScope == scope) return
        observedScope = scope
        searchCategoriesJob?.cancel()
        searchTagsJob?.cancel()
        _searchUiState.value = _searchUiState.value.copy(categories = emptyList(), tags = emptyList())
        val ledgerId = (scope as? LedgerScope.Single)?.ledgerId
        searchCategoriesJob = this.scope.launch {
            categoriesFor(ledgerId).collect { result ->
                val available = result.getOrDefault(emptyList())
                val categories = if (ledgerId == null) available.searchCategories() else available
                _searchUiState.value = _searchUiState.value.copy(categories = categories)
            }
        }
        searchTagsJob = this.scope.launch {
            tagsFor(ledgerId).collect { result ->
                ensureActive()
                val tags = result.getOrNull()?.distinctBy { it.name } ?: return@collect
                val allowedNames = tags.mapTo(mutableSetOf()) { it.name }
                val currentQuery = _searchUiState.value.query
                val prunedNames = currentQuery.tagNames.filterTo(mutableSetOf()) { it in allowedNames }
                val prunedText = currentQuery.tagText.takeIf { it in allowedNames }.orEmpty()
                val prunedQuery = if (prunedNames != currentQuery.tagNames || prunedText != currentQuery.tagText) {
                    currentQuery.copy(
                        tagNames = prunedNames,
                        tagText = if (prunedNames.size == 1) prunedNames.first() else prunedText,
                    )
                } else {
                    currentQuery
                }
                val state = _searchUiState.value
                if (prunedQuery != currentQuery) {
                    updateDraft(prunedQuery)
                    if (state.isLoading || state.result != null) runQuery(prunedQuery)
                }
                _searchUiState.value = _searchUiState.value.copy(tags = tags)
            }
        }
    }
}

internal fun searchAmountFilter(minimum: String, maximum: String): Result<AmountFilter> = runCatching {
    fun parse(text: String): Money? {
        if (text.isBlank()) return null
        return requireNotNull(text.toMoneyOrNull()) { "金额格式有误，最多输入两位小数" }
    }
    val low = parse(minimum)
    val high = parse(maximum)
    require(low == null || high == null || low <= high) { "最低金额不能大于最高金额" }
    AmountFilter(minimum = low, maximum = high)
}

internal fun List<Category>.searchForCategory(selected: Category): TransactionSearchQuery {
    val parent = firstOrNull { it.id == selected.parentId } ?: selected
    val child = selected.takeIf { it.parentId != null }
    return TransactionSearchQuery(scope = LedgerScope.Single(selected.ledgerId)).withCategory(parent, child)
}
