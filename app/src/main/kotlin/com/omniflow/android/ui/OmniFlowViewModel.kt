package com.omniflow.android.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.omniflow.android.ui.feature.batch.BatchCallbacks
import com.omniflow.android.ui.feature.search.SearchController
import com.omniflow.android.ui.feature.search.SearchUiState
import com.omniflow.android.ui.feature.search.searchForCategory
import com.omniflow.core.SharedApp
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.AnalyticsDefaultRange
import com.omniflow.core.domain.model.AppPreferences
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.AppearanceMode
import com.omniflow.core.domain.model.BatchOperationResult
import com.omniflow.core.domain.model.BudgetProgress
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.CsvExportRequest
import com.omniflow.core.domain.model.CsvExportResult
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.HomeQuery
import com.omniflow.core.domain.model.HomeState
import com.omniflow.core.domain.model.ImportAccountBatchEdit
import com.omniflow.core.domain.model.ImportCategoryBatchEdit
import com.omniflow.core.domain.model.ImportExcludeBatchEdit
import com.omniflow.core.domain.model.ImportGroupMode
import com.omniflow.core.domain.model.ImportPreviewEdit
import com.omniflow.core.domain.model.ImportPreviewState
import com.omniflow.core.domain.model.ImportRequest
import com.omniflow.core.domain.model.Ledger
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.Reminder
import com.omniflow.core.domain.model.ReminderSchedule
import com.omniflow.core.domain.model.ReminderType
import com.omniflow.core.domain.model.RemoteBackupMeta
import com.omniflow.core.domain.model.Rule
import com.omniflow.core.domain.model.RuleActionType
import com.omniflow.core.domain.model.RuleConditionType
import com.omniflow.core.domain.model.SyncConfig
import com.omniflow.core.domain.model.SyncState
import com.omniflow.core.domain.model.Tag
import com.omniflow.core.domain.model.ThemeColor
import com.omniflow.core.domain.model.Transaction
import com.omniflow.core.domain.model.TransactionDetailDisplayMode
import com.omniflow.core.domain.model.TransactionListItem
import com.omniflow.core.domain.model.TransactionSearchQuery
import com.omniflow.core.domain.model.TransactionSummary
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.WeekStartDay
import com.omniflow.core.domain.model.occurredDateBounds
import com.omniflow.core.domain.usecase.CreateTransactionCommand
import com.omniflow.core.parser.ImportFormat
import java.time.LocalDate as JavaLocalDate
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

data class HomeUiState(
    val home: HomeState? = null,
    val ledgers: List<Ledger> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val displayMode: TransactionDetailDisplayMode = TransactionDetailDisplayMode.CARD,
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
)

data class TransactionRecordDetailUiState(
    val transaction: Transaction? = null,
    val ledgerName: String = "",
    val accountName: String = "",
    val primaryCategoryName: String = "",
    val secondaryCategoryName: String? = null,
    val categoryIconKey: String? = null,
    val tagNames: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val isDeleting: Boolean = false,
    val error: String? = null,
) {
    val categoryDisplayName: String get() = secondaryCategoryName?.let { "$primaryCategoryName - $it" } ?: primaryCategoryName
}

data class TransactionEditorUiState(
    val editingId: String? = null,
    val ledgers: List<Ledger> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val accountRoles: List<com.omniflow.core.domain.model.AccountRole> = emptyList(),
    val categories: List<Category> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val ledgerId: String? = null,
    val accountId: String? = null,
    val categoryId: String? = null,
    val selectedTagIds: Set<String> = emptySet(),
    val type: TransactionType = TransactionType.EXPENSE,
    val occurredAt: Instant = Clock.System.now(),
    val amountInput: String = "",
    val note: String = "",
    val isExcluded: Boolean = false,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null,
    val completed: Boolean = false,
)

data class CategoryDetailUiState(
    val category: Category? = null,
    val children: List<Category> = emptyList(),
    val searchQuery: TransactionSearchQuery? = null,
    val summary: TransactionSummary = TransactionSummary(Money.Zero, Money.Zero),
    val count: Int = 0,
    val items: List<TransactionListItem> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
)

data class MoreUiState(
    val ledgers: List<Ledger> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val accountRoles: List<com.omniflow.core.domain.model.AccountRole> = emptyList(),
    val defaultLedgerId: String? = null,
    val selectedLedgerId: String? = null,
    val categories: List<Category> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val rules: List<Rule> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
    val remindersLoaded: Boolean = false,
    val budgets: List<BudgetProgress> = emptyList(),
    val preferences: AppPreferences = AppPreferences(),
    val earliestTransactionOccurredAt: kotlinx.datetime.Instant? = null,
    val syncState: SyncState = SyncState(),
    val checkReminderPermission: Boolean = false,
    val importPreview: ImportPreviewState? = null,
    val importGroupMode: ImportGroupMode = ImportGroupMode.SOURCE,
    val importFilter: ImportFilter = ImportFilter.IMPORTABLE,
    val importDateFilter: ImportDateFilterState? = null,
    val importUpdateAccountBalances: Boolean = false,
    val importFileName: String? = null,
    val importFormat: ImportFormat? = null,
    val importBatchTotal: Int = 0,
    val importBatchIndex: Int = 0,
    val importQueueRemaining: Int = 0,
    val importMessage: String? = null,
    val exportPreview: CsvExportResult? = null,
    val isImporting: Boolean = false,
    val isResuggestingAi: Boolean = false,
    val isExporting: Boolean = false,
    val isLoadingBackups: Boolean = false,
    val error: String? = null,
)

class OmniFlowViewModel(
    internal val sharedApp: SharedApp,
) : ViewModel() {
    private val _homeUiState = MutableStateFlow(HomeUiState())
    val homeUiState: StateFlow<HomeUiState> = _homeUiState.asStateFlow()
    private val searchController = SearchController(
        viewModelScope, sharedApp.search::invoke, sharedApp.management::observeCategories, sharedApp.management::observeTags,
    )
    val searchUiState: StateFlow<SearchUiState> = searchController.searchUiState
    private val _transactionRecordDetailUiState = MutableStateFlow(TransactionRecordDetailUiState())
    val transactionRecordDetailUiState: StateFlow<TransactionRecordDetailUiState> =
        _transactionRecordDetailUiState.asStateFlow()
    private val _transactionUiState = MutableStateFlow(TransactionEditorUiState())
    val transactionUiState: StateFlow<TransactionEditorUiState> = _transactionUiState.asStateFlow()
    private val _categoryDetailUiState = MutableStateFlow(CategoryDetailUiState())
    val categoryDetailUiState: StateFlow<CategoryDetailUiState> = _categoryDetailUiState.asStateFlow()
    private val _moreUiState = MutableStateFlow(MoreUiState())
    val moreUiState: StateFlow<MoreUiState> = _moreUiState.asStateFlow()

    private var homeQuery = HomeQuery(LedgerScope.All, DateRange.ofMonth(Clock.System.now().toLocalDateTime(AppTimeZone).date))
    private var preferences = AppPreferences()
    private var defaultLedgerId: String? = null
    private var editingTransaction: Transaction? = null
    private var homeJob: Job? = null
    private var editorCategoriesJob: Job? = null
    private var editorTagsJob: Job? = null
    private var moreTagsJob: Job? = null
    private var moreRulesJob: Job? = null
    private var moreBudgetsJob: Job? = null
    private var exportJob: Job? = null
    private var importJob: Job? = null
    private val pendingImportQueue = ArrayDeque<PendingImportFile>()
    private var batchImportedTotal: Int = 0
    private var batchExcludedTotal: Int = 0
    private var batchTotalFiles: Int = 0
    private var batchCurrentIndex: Int = 0
    private var loadBackupsJob: Job? = null
    private var categoryDetailJob: Job? = null

    init {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { sharedApp.initialize() }
            collectManagement()
            collectPreferences()
            collectSync()
        }
    }

    private fun collectManagement() {
        viewModelScope.launch {
            sharedApp.management.observeLedgers().collect { result ->
                val ledgers = result.getOrDefault(emptyList())
                _homeUiState.value = _homeUiState.value.copy(ledgers = ledgers)
                searchController.onLedgersUpdated(ledgers)
                _transactionUiState.value = _transactionUiState.value.copy(ledgers = ledgers)
                val previousSelection = _moreUiState.value.selectedLedgerId
                val selected = previousSelection?.takeIf { id -> ledgers.any { it.id == id } }
                    ?: ledgers.firstOrNull()?.id
                _moreUiState.value = _moreUiState.value.copy(ledgers = ledgers, selectedLedgerId = selected)
                if (selected != previousSelection) observeMoreLedger(selected)
            }
        }
        viewModelScope.launch {
            sharedApp.management.observeDefaultLedgerId().collect { result ->
                defaultLedgerId = result.getOrNull()
                _moreUiState.value = _moreUiState.value.copy(defaultLedgerId = defaultLedgerId)
            }
        }
        viewModelScope.launch {
            sharedApp.management.observeAccounts().collect { result ->
                val accounts = result.getOrDefault(emptyList())
                searchController.onAccountsUpdated(accounts)
                _transactionUiState.value = _transactionUiState.value.copy(accounts = accounts)
                _moreUiState.value = _moreUiState.value.copy(accounts = accounts)
            }
        }
        viewModelScope.launch {
            sharedApp.management.observeAccountRoles().collect { result ->
                val roles = result.getOrDefault(emptyList())
                searchController.onAccountRolesUpdated(roles)
                _transactionUiState.value = _transactionUiState.value.copy(accountRoles = roles)
                _moreUiState.value = _moreUiState.value.copy(accountRoles = roles)
            }
        }
        viewModelScope.launch {
            sharedApp.reminders.observe().collect { result ->
                _moreUiState.value = _moreUiState.value.copy(
                    reminders = result.getOrDefault(emptyList()),
                    remindersLoaded = true,
                )
            }
        }
        viewModelScope.launch {
            sharedApp.management.observeEarliestTransactionOccurredAt().collect { instant ->
                _moreUiState.value = _moreUiState.value.copy(earliestTransactionOccurredAt = instant)
            }
        }
    }

    private fun collectPreferences() {
        viewModelScope.launch {
            sharedApp.preferences.observe().collect { result ->
                result.onSuccess { saved ->
                    val previousQuery = homeQuery
                    preferences = saved
                    homeQuery = previousQuery.withPreferences(saved, Clock.System.now().toLocalDateTime(AppTimeZone).date)
                    _homeUiState.value = _homeUiState.value.copy(
                        displayMode = saved.transactionDetailDisplayMode,
                        appearanceMode = saved.appearanceMode,
                    )
                    _moreUiState.value = _moreUiState.value.copy(preferences = saved)
                    if (homeJob == null || previousQuery != homeQuery) observeHome()
                }
            }
        }
    }

    private fun collectSync() {
        viewModelScope.launch {
            sharedApp.sync.observeSyncState().collect { state ->
                _moreUiState.value = _moreUiState.value.copy(syncState = state)
            }
        }
    }

    fun previousMonth() = updateHomeMonth(-1)
    fun nextMonth() = updateHomeMonth(1)
    fun selectHomeMonth(date: LocalDate) {
        homeQuery = homeQuery.copy(month = DateRange.ofBillingMonth(date, preferences.monthStartDay, AppTimeZone))
        observeHome()
    }
    fun selectLedger(scope: LedgerScope) {
        homeQuery = homeQuery.copy(scope = scope)
        observeHome()
        savePreferences(preferences.copy(homeLedgerScope = scope))
    }
    fun toggleDisplayMode() {
        val mode = when (_homeUiState.value.displayMode) {
            TransactionDetailDisplayMode.LIST -> TransactionDetailDisplayMode.CARD
            TransactionDetailDisplayMode.CARD -> TransactionDetailDisplayMode.LIST
        }
        _homeUiState.value = _homeUiState.value.copy(displayMode = mode)
        savePreferences(preferences.copy(transactionDetailDisplayMode = mode))
    }

    private fun observeHome() {
        homeJob?.cancel()
        _homeUiState.value = _homeUiState.value.copy(isLoading = true, error = null)
        homeJob = viewModelScope.launch {
            sharedApp.home.observeHome(homeQuery).collect { result ->
                _homeUiState.value = _homeUiState.value.copy(
                    home = result.getOrNull(),
                    isLoading = false,
                    error = result.exceptionOrNull()?.message,
                )
            }
        }
    }

    private fun updateHomeMonth(delta: Long) {
        val start = homeQuery.month.startInclusive.toLocalDateTime(AppTimeZone).date
        val shifted = JavaLocalDate.of(start.year, start.monthNumber, preferences.monthStartDay).plusMonths(delta)
        homeQuery = homeQuery.copy(
            month = DateRange.ofBillingMonth(
                LocalDate(shifted.year, shifted.monthValue, shifted.dayOfMonth),
                preferences.monthStartDay,
                AppTimeZone,
            ),
        )
        observeHome()
    }

    // 搜索条件只改草稿，不触发查询：真正的查询交给 runSearch()。
    fun setSearchKeyword(keyword: String) = searchController.setSearchKeyword(keyword)
    fun setSearchScope(scope: LedgerScope) = searchController.setSearchScope(scope)
    fun setSearchType(type: TransactionType?) = searchController.setSearchType(type)
    fun setSearchCategory(primary: Category?, secondary: Category?) = searchController.setSearchCategory(primary, secondary)
    fun toggleSearchTag(tagName: String) = searchController.toggleSearchTag(tagName)
    fun setSearchNoteText(value: String) = searchController.setSearchNoteText(value)
    fun setSearchAmount(minimumText: String, maximumText: String) = searchController.setSearchAmount(minimumText, maximumText)
    fun setSearchDateRange(range: DateRange?) = searchController.setSearchDateRange(range)
    fun setSearchAccount(accountId: String?) = searchController.setSearchAccount(accountId)
    fun clearSearch() = searchController.clearSearch()
    fun runSearch() = searchController.runSearch()

    internal fun batchCallbacks(onMessage: (String) -> Unit): BatchCallbacks {
        val batch = sharedApp.batchTransactions
        fun execute(action: String, operation: suspend () -> Result<BatchOperationResult>) {
            viewModelScope.launch {
                operation().onSuccess { result ->
                    val skipped = if (result.skippedCount > 0) "（跳过 ${result.skippedCount} 笔）" else ""
                    onMessage("已成功$action ${result.processedCount} 笔$skipped")
                    val search = searchUiState.value
                    if (search.result != null || search.isLoading) searchController.runSearch()
                }.onFailure { error ->
                    onMessage(error.message ?: "批量${action}失败")
                }
            }
        }
        return BatchCallbacks(
            categories = sharedApp.management::observeCategories,
            delete = { ids -> execute("删除") { batch.delete(ids) } },
            changeCategory = { ids, category -> execute("修改分类") { batch.updateCategory(ids, category) } },
            changeAccount = { ids, account -> execute("修改账户") { batch.updateAccount(ids, account) } },
            changeLedger = { ids, ledger -> execute("修改账本") { batch.updateLedger(ids, ledger) } },
        )
    }

    fun showCategoryDetail(id: String, selectedChild: String?) {
        categoryDetailJob?.cancel()
        _categoryDetailUiState.value = CategoryDetailUiState()
        categoryDetailJob = viewModelScope.launch {
            val categories = sharedApp.management.observeCategories(null).first().getOrElse { error ->
                _categoryDetailUiState.value = CategoryDetailUiState(isLoading = false, error = error.message)
                return@launch
            }
            val category = categories.firstOrNull { it.id == id }
            val children = categories.filter { it.parentId == id }
            val selected = children.firstOrNull { it.id == selectedChild } ?: category
            val query = selected?.let { categories.searchForCategory(it) }
            val detail = CategoryDetailUiState(
                category = category, children = children, searchQuery = query, isLoading = false,
            )
            sharedApp.management.categoryActivity(selected?.id ?: id, limit = 10).fold(
                onSuccess = { result ->
                    _categoryDetailUiState.value = detail.copy(
                        summary = result.summary, count = result.count, items = result.recent,
                    )
                },
                onFailure = { error -> _categoryDetailUiState.value = detail.copy(error = error.message) },
            )
        }
    }

    fun openSearchFor(query: TransactionSearchQuery) = searchController.openSearchFor(query)

    fun showTransactionRecordDetail(transactionId: String) {
        _transactionRecordDetailUiState.value = TransactionRecordDetailUiState(isLoading = true)
        viewModelScope.launch {
            val result = sharedApp.getTransactionRecordDetail(transactionId)
            val detail = result.getOrNull()
            if (detail == null) {
                _transactionRecordDetailUiState.value = TransactionRecordDetailUiState(
                    error = result.exceptionOrNull()?.message ?: "交易不存在或已删除",
                )
                return@launch
            }
            _transactionRecordDetailUiState.value = TransactionRecordDetailUiState(
                transaction = detail.transaction,
                ledgerName = detail.ledgerName,
                accountName = detail.accountName,
                primaryCategoryName = detail.primaryCategoryName,
                secondaryCategoryName = detail.secondaryCategoryName,
                categoryIconKey = detail.categoryIconKey,
                tagNames = detail.tagNames,
            )
        }
    }

    fun dismissTransactionRecordDetail() {
        _transactionRecordDetailUiState.value = TransactionRecordDetailUiState()
    }

    private fun refreshSearchIfActive() {
        val search = searchController.searchUiState.value
        if (search.result != null || search.isLoading) searchController.runSearch()
    }

    fun deleteTransactionRecordDetail(onDeleted: () -> Unit = {}) {
        val transaction = _transactionRecordDetailUiState.value.transaction ?: return
        _transactionRecordDetailUiState.value = _transactionRecordDetailUiState.value.copy(isDeleting = true, error = null)
        viewModelScope.launch {
            withContext(Dispatchers.IO) { sharedApp.deleteTransaction(transaction.id) }.onSuccess {
                dismissTransactionRecordDetail()
                refreshSearchIfActive()
                onDeleted()
            }.onFailure { error ->
                _transactionRecordDetailUiState.value = _transactionRecordDetailUiState.value.copy(
                    isDeleting = false,
                    error = error.message,
                )
            }
        }
    }

    fun startNewTransaction(date: LocalDate? = null, ledgerId: String? = null) {
        editTransactionJob?.cancel()
        editingTransaction = null
        val current = _transactionUiState.value
        val accounts = current.accounts
        val selectedLedger = ledgerId ?: defaultLedgerId
        val now = Clock.System.now().toLocalDateTime(AppTimeZone)
        val defaultAccount = preferences.defaultAccountId
            ?.takeIf { id -> accounts.any { it.id == id } }
            ?: accounts.firstOrNull { it.type == AccountType.CASH }?.id
            ?: accounts.firstOrNull()?.id
        _transactionUiState.value = TransactionEditorUiState(
            ledgers = current.ledgers,
            accounts = accounts,
            accountRoles = current.accountRoles,
            ledgerId = selectedLedger,
            accountId = defaultAccount,
            occurredAt = LocalDateTime(
                date ?: now.date,
                LocalTime(now.hour, now.minute),
            ).toInstant(AppTimeZone),
        )
        observeEditorLedger(selectedLedger)
    }
    private var editTransactionJob: Job? = null

    fun editTransaction(transactionId: String) {
        editTransactionJob?.cancel()
        editingTransaction = null
        val current = _transactionUiState.value
        _transactionUiState.value = TransactionEditorUiState(
            editingId = transactionId,
            ledgers = current.ledgers,
            accounts = current.accounts,
            accountRoles = current.accountRoles,
            isLoading = true,
        )
        editTransactionJob = viewModelScope.launch {
            withContext(Dispatchers.IO) { sharedApp.getTransaction(transactionId) }.onSuccess { transaction ->
                val latest = _transactionUiState.value
                if (transaction == null) {
                    _transactionUiState.value = latest.copy(
                        editingId = null,
                        isLoading = false,
                        error = "交易不存在或已删除",
                    )
                    return@onSuccess
                }
                editingTransaction = transaction
                _transactionUiState.value = TransactionEditorUiState(
                    editingId = transaction.id,
                    ledgers = latest.ledgers,
                    accounts = latest.accounts,
                    accountRoles = latest.accountRoles,
                    ledgerId = transaction.ledgerId,
                    accountId = transaction.accountId,
                    categoryId = transaction.categoryId,
                    selectedTagIds = transaction.tagIds,
                    type = transaction.type,
                    occurredAt = transaction.occurredAt,
                    amountInput = transaction.amount.toInputString(),
                    note = transaction.note.orEmpty(),
                    isExcluded = transaction.isExcluded,
                    isLoading = false,
                )
                observeEditorLedger(transaction.ledgerId)
            }.onFailure { error ->
                _transactionUiState.value = _transactionUiState.value.copy(
                    editingId = null,
                    isLoading = false,
                    error = error.message,
                )
            }
        }
    }
    fun setTransactionType(type: TransactionType) {
        val current = _transactionUiState.value
        val category = current.categories.firstOrNull { it.id == current.categoryId }
        val resolvedCategoryId = category?.takeIf { it.type == type }?.id
            ?: current.categories.firstOrNull { it.parentId == null && it.type == type }?.id
        _transactionUiState.value = current.copy(
            type = type,
            categoryId = resolvedCategoryId,
        )
    }
    fun setTransactionLedger(ledgerId: String?) {
        _transactionUiState.value = _transactionUiState.value.copy(ledgerId = ledgerId, categoryId = null, selectedTagIds = emptySet())
        observeEditorLedger(ledgerId)
    }
    fun setTransactionAccount(accountId: String?) {
        _transactionUiState.value = _transactionUiState.value.copy(accountId = accountId)
    }
    fun setTransactionCategory(categoryId: String?) {
        _transactionUiState.value = _transactionUiState.value.copy(categoryId = categoryId)
    }
    fun reorderTransactionPrimaryCategories(categoryIds: List<String>) {
        val state = _transactionUiState.value
        val ledgerId = state.ledgerId ?: return
        viewModelScope.launch {
            sharedApp.reorderPrimaryCategories(ledgerId, state.type, categoryIds)
                .onFailure { error -> _transactionUiState.value = state.copy(error = error.message) }
        }
    }
    suspend fun createTransactionSecondaryCategory(parent: Category, name: String): Result<Unit> {
        val child = Category(UUID.randomUUID().toString(), parent.ledgerId, parent.id, name, null, parent.type)
        return sharedApp.createCategory(child).onSuccess {
            val current = _transactionUiState.value
            val selected = current.categories.firstOrNull { it.id == current.categoryId }
            if (current.ledgerId == parent.ledgerId && (selected?.parentId ?: selected?.id) == parent.id) {
                _transactionUiState.value = current.copy(
                    categoryId = child.id,
                    categories = if (current.categories.any { it.id == child.id }) current.categories else current.categories + child,
                )
            }
        }
    }
    fun toggleTransactionTag(tagId: String) {
        val tags = _transactionUiState.value.selectedTagIds.toMutableSet()
        if (!tags.add(tagId)) tags.remove(tagId)
        _transactionUiState.value = _transactionUiState.value.copy(selectedTagIds = tags)
    }
    fun setTransactionNote(note: String) {
        _transactionUiState.value = _transactionUiState.value.copy(note = note)
    }
    fun setTransactionDate(instant: Instant) {
        _transactionUiState.value = _transactionUiState.value.copy(occurredAt = instant)
    }
    fun setTransactionExcluded(excluded: Boolean) {
        _transactionUiState.value = _transactionUiState.value.copy(isExcluded = excluded)
    }
    fun pressAmountKey(key: String) {
        val current = _transactionUiState.value.amountInput
        if (key == "=") {
            sharedApp.evaluateAmount.evaluateToInput(current).fold(
                onSuccess = { evaluated ->
                    _transactionUiState.value = _transactionUiState.value.copy(amountInput = evaluated, error = null)
                },
                onFailure = { err ->
                    _transactionUiState.value = _transactionUiState.value.copy(error = err.message ?: "算式错误")
                },
            )
            return
        }
        if (key == "C") {
            _transactionUiState.value = _transactionUiState.value.copy(amountInput = "", error = null)
            return
        }
        val updated = when (key) {
            "退格" -> current.dropLast(1)
            "+", "-", "*", "/" -> if (current.isNotEmpty() && current.last() !in "+-*/") current + key else current
            "." -> {
                val lastPart = current.split('+', '-', '*', '/').lastOrNull().orEmpty()
                if (lastPart.contains('.')) current else current + key
            }
            else -> current + key
        }
        _transactionUiState.value = _transactionUiState.value.copy(amountInput = updated, error = null)
    }
    fun saveTransaction(saveAgain: Boolean) {
        val state = _transactionUiState.value
        if (state.isSaving || state.isLoading) return
        val evalResult = sharedApp.evaluateAmount(state.amountInput)
        val amount = evalResult.getOrNull()
        if (amount == null) {
            _transactionUiState.value = state.copy(error = evalResult.exceptionOrNull()?.message ?: "请输入有效金额")
            return
        }
        _transactionUiState.value = state.copy(isSaving = true, error = null)
        viewModelScope.launch {
            val existing = editingTransaction
            val result = withContext(Dispatchers.IO) {
                if (existing == null) {
                    sharedApp.createTransaction(
                        CreateTransactionCommand(
                            id = UUID.randomUUID().toString(),
                            ledgerId = state.ledgerId,
                            accountId = state.accountId,
                            categoryId = state.categoryId,
                            amount = amount,
                            type = state.type,
                            occurredAt = state.occurredAt,
                            note = state.note,
                            isExcluded = state.isExcluded,
                            tagIds = state.selectedTagIds,
                        ),
                    )
                } else {
                    sharedApp.updateTransaction(
                        existing.copy(
                            ledgerId = state.ledgerId ?: existing.ledgerId,
                            accountId = state.accountId ?: existing.accountId,
                            categoryId = state.categoryId ?: existing.categoryId,
                            amount = amount,
                            type = state.type,
                            occurredAt = state.occurredAt,
                            note = state.note,
                            isExcluded = state.isExcluded,
                            tagIds = state.selectedTagIds,
                        ),
                    )
                }
            }
            result.onSuccess {
                refreshSearchIfActive()
                val latest = _transactionUiState.value
                if (saveAgain) {
                    editingTransaction = null
                    val defaultCategoryId = latest.categories.firstOrNull { it.parentId == null && it.type == latest.type }?.id
                    _transactionUiState.value = latest.copy(
                        editingId = null,
                        amountInput = "",
                        categoryId = defaultCategoryId,
                        selectedTagIds = emptySet(),
                        note = "",
                        isExcluded = false,
                        isSaving = false,
                    )
                } else {
                    _transactionUiState.value = latest.copy(isSaving = false, completed = true)
                }
            }.onFailure { error ->
                _transactionUiState.value = state.copy(isSaving = false, error = error.message)
            }
        }
    }
    fun consumeTransactionCompletion() {
        _transactionUiState.value = _transactionUiState.value.copy(completed = false)
    }

    private fun observeEditorLedger(ledgerId: String?) {
        editorCategoriesJob?.cancel()
        editorTagsJob?.cancel()
        if (ledgerId == null) {
            _transactionUiState.value = _transactionUiState.value.copy(categories = emptyList(), tags = emptyList())
            return
        }
        editorCategoriesJob = viewModelScope.launch {
            sharedApp.management.observeCategories(ledgerId).collect { result ->
                val categories = result.getOrDefault(emptyList())
                val current = _transactionUiState.value
                val validSelected = current.categoryId?.takeIf { id ->
                    categories.any { it.id == id && it.type == current.type }
                }
                val resolvedCategoryId = validSelected
                    ?: categories.firstOrNull { it.parentId == null && it.type == current.type }?.id
                _transactionUiState.value = current.copy(
                    categories = categories,
                    categoryId = resolvedCategoryId,
                )
            }
        }
        editorTagsJob = viewModelScope.launch {
            sharedApp.management.observeTags(ledgerId).collect { result ->
                _transactionUiState.value = _transactionUiState.value.copy(tags = result.getOrDefault(emptyList()))
            }
        }
    }

    fun setAppearanceMode(mode: AppearanceMode) = savePreferences(preferences.copy(appearanceMode = mode))
    fun setThemeColor(color: ThemeColor) = savePreferences(preferences.copy(themeColor = color))
    fun setUserName(name: String) = savePreferences(preferences.copy(userName = name))
    fun setDefaultAccountId(accountId: String?) = savePreferences(preferences.copy(defaultAccountId = accountId))
    fun setHapticFeedbackEnabled(enabled: Boolean) = savePreferences(preferences.copy(hapticFeedbackEnabled = enabled))
    fun setDefaultAnalyticsRange(range: AnalyticsDefaultRange) = savePreferences(preferences.copy(defaultAnalyticsRange = range))
    fun setWeekStartDay(day: WeekStartDay) = savePreferences(preferences.copy(weekStartDay = day))
    fun setMonthStartDay(day: Int) = savePreferences(preferences.copy(monthStartDay = day.coerceIn(1, 28)))

    fun configureSync(retention: Int, saveConnection: () -> Unit, onSaved: () -> Unit) = refreshBackups {
        sharedApp.sync.configure(SyncConfig(retention), saveConnection).onSuccess { onSaved() }
    }

    fun loadBackups() = refreshBackups { sharedApp.sync.refreshBackups() }

    private fun refreshBackups(request: suspend () -> Result<Unit>) {
        if (loadBackupsJob?.isActive == true) return
        _moreUiState.value = _moreUiState.value.copy(isLoadingBackups = true, error = null)
        loadBackupsJob = viewModelScope.launch {
            val result = request()
            _moreUiState.value = _moreUiState.value.copy(
                isLoadingBackups = false, error = result.exceptionOrNull()?.message,
            )
        }
    }

    fun syncNow(useLocalData: Boolean = false) {
        _moreUiState.value = _moreUiState.value.copy(error = null)
        viewModelScope.launch { sharedApp.sync.syncNow(useLocalData) }
    }

    fun consumeReminderPermissionCheck() {
        _moreUiState.value = _moreUiState.value.copy(checkReminderPermission = false)
    }

    fun restoreBackup(meta: RemoteBackupMeta) {
        viewModelScope.launch {
            sharedApp.sync.restore(meta).onSuccess {
                cancelImport()
                clearExportPreview()
                searchController.clearSearch()
                val active = sharedApp.reminders.observe().first().getOrNull().orEmpty().any { !it.paused }
                _moreUiState.value = _moreUiState.value.copy(checkReminderPermission = active)
            }
        }
    }

    fun selectMoreLedger(ledgerId: String) {
        _moreUiState.value = _moreUiState.value.copy(selectedLedgerId = ledgerId)
        observeMoreLedger(ledgerId)
    }

    private fun observeMoreLedger(ledgerId: String?) {
        moreBudgetsJob?.cancel()
        moreTagsJob?.cancel()
        moreRulesJob?.cancel()
        _moreUiState.value = _moreUiState.value.copy(
            categories = emptyList(), tags = emptyList(), rules = emptyList(), budgets = emptyList(),
        )
        if (ledgerId == null) return
        moreBudgetsJob = viewModelScope.launch {
            val currentMonth = DateRange.ofMonth(Clock.System.now().toLocalDateTime(AppTimeZone).date, AppTimeZone)
            kotlinx.coroutines.flow.combine(
                sharedApp.budgets.observeProgress(ledgerId, currentMonth),
                sharedApp.management.observeCategories(ledgerId),
            ) { budgets, categories -> budgets to categories.getOrDefault(emptyList()) }
                .collect { (budgets, categories) ->
                    _moreUiState.value = _moreUiState.value.copy(categories = categories, budgets = budgets)
                }
        }
        moreTagsJob = viewModelScope.launch {
            sharedApp.management.observeTags(ledgerId).collect { result ->
                _moreUiState.value = _moreUiState.value.copy(tags = result.getOrDefault(emptyList()))
            }
        }
        moreRulesJob = viewModelScope.launch {
            sharedApp.management.observeRules(ledgerId).collect { result ->
                _moreUiState.value = _moreUiState.value.copy(rules = result.getOrDefault(emptyList()))
            }
        }
    }

    fun saveCategory(
        id: String?,
        ledgerId: String,
        parentId: String?,
        name: String,
        iconKey: String?,
        type: TransactionType,
    ) = mutate {
        val category = Category(id ?: UUID.randomUUID().toString(), ledgerId, parentId, name, iconKey, type)
        if (id == null) sharedApp.createCategory(category) else sharedApp.updateCategory(category)
    }

    fun deleteCategory(id: String) = mutate { sharedApp.deleteCategory(id) }

    fun saveTag(id: String?, ledgerId: String, name: String) = mutate {
        val tag = Tag(id ?: UUID.randomUUID().toString(), ledgerId, name)
        if (id == null) sharedApp.createTag(tag) else sharedApp.updateTag(tag)
    }

    fun deleteTag(id: String) = mutate { sharedApp.deleteTag(id) }

    fun saveRule(
        id: String?,
        ledgerId: String,
        name: String,
        conditionType: RuleConditionType,
        conditionValue: String,
        actionType: RuleActionType,
        actionValue: String,
        priority: Int,
    ) = mutate {
        val rule = Rule(
            id = id ?: UUID.randomUUID().toString(),
            ledgerId = ledgerId,
            name = name,
            conditionType = conditionType,
            conditionValue = conditionValue,
            actionType = actionType,
            actionValue = actionValue,
            priority = priority,
        )
        if (id == null) sharedApp.createRule(rule) else sharedApp.updateRule(rule)
    }

    /** 在导入预览中新建自动规则并立即重算当前预览明细。 */
    fun saveRuleFromImportPreview(
        ledgerId: String,
        name: String,
        conditionType: RuleConditionType,
        conditionValue: String,
        actionType: RuleActionType,
        actionValue: String,
        priority: Int,
    ) {
        val preview = _moreUiState.value.importPreview
        val newId = UUID.randomUUID().toString()
        val rule = Rule(
            id = newId,
            ledgerId = ledgerId,
            name = name,
            conditionType = conditionType,
            conditionValue = conditionValue,
            actionType = actionType,
            actionValue = actionValue,
            priority = priority,
        )
        _moreUiState.value = _moreUiState.value.copy(error = null)
        viewModelScope.launch {
            val created = withContext(Dispatchers.IO) {
                sharedApp.createRule(rule).also { result ->
                    if (result.isSuccess &&
                        actionType == RuleActionType.EXCLUDE &&
                        _moreUiState.value.selectedLedgerId == ledgerId
                    ) {
                        val existingIds = _moreUiState.value.rules
                            .filter { it.ledgerId == ledgerId && it.id != newId }
                            .sortedBy(Rule::priority)
                            .map(Rule::id)
                        // 排除规则置顶，确保优先于宽泛分类规则生效；列表若并发变化则忽略排序错误
                        sharedApp.reorderRules(ledgerId, listOf(newId) + existingIds)
                    }
                }
            }
            created.onSuccess {
                if (preview != null) {
                    sharedApp.imports.reapplyRules(preview.sessionId, forceRuleId = newId)
                        .onSuccess { updated ->
                            _moreUiState.value = _moreUiState.value.copy(importPreview = updated)
                        }
                        .onFailure { error ->
                            _moreUiState.value = _moreUiState.value.copy(error = error.message)
                        }
                }
            }.onFailure { error ->
                _moreUiState.value = _moreUiState.value.copy(error = error.message)
            }
        }
    }

    fun deleteRule(id: String) = mutate { sharedApp.deleteRule(id) }

    /** 规则页长按拖拽后一次性落库。 */
    fun reorderRules(ruleIds: List<String>) = mutate {
        val ledgerId = _moreUiState.value.selectedLedgerId
            ?: return@mutate Result.failure(IllegalStateException("请先选择账本"))
        sharedApp.reorderRules(ledgerId, ruleIds)
    }

    fun saveReminder(
        id: String?,
        type: ReminderType,
        name: String,
        amount: Money?,
        schedule: ReminderSchedule,
        paused: Boolean,
    ) = mutate {
        val reminder = Reminder(id ?: UUID.randomUUID().toString(), type, name, amount, schedule, paused)
        if (id == null) sharedApp.createReminder(reminder) else sharedApp.updateReminder(reminder)
    }

    fun setReminderPaused(reminder: Reminder, paused: Boolean) = mutate {
        sharedApp.setReminderPaused(reminder, paused)
    }

    fun deleteReminder(id: String) = mutate { sharedApp.deleteReminder(id) }

    fun saveBudget(id: String?, categoryId: String?, amount: Money) = mutate {
        val ledgerId = _moreUiState.value.selectedLedgerId
            ?: return@mutate Result.failure(IllegalStateException("请先选择账本"))
        sharedApp.budgets.save(id, ledgerId, categoryId, amount)
    }

    fun deleteBudget(id: String) = mutate { sharedApp.budgets.delete(id) }

    fun importFiles(files: List<PendingImportFile>) {
        if (files.isEmpty()) return
        cancelImport()
        pendingImportQueue.addAll(files)
        batchImportedTotal = 0
        batchExcludedTotal = 0
        batchTotalFiles = files.size
        batchCurrentIndex = 0
        startNextQueuedImport()
    }

    fun skipCurrentQueuedImport() {
        importJob?.cancel()
        val preview = _moreUiState.value.importPreview
        if (preview != null) {
            viewModelScope.launch { sharedApp.imports.cancel(preview.sessionId) }
        }
        if (pendingImportQueue.isNotEmpty()) {
            startNextQueuedImport()
        } else {
            finishImportBatchOrReset()
        }
    }

    private fun startNextQueuedImport() {
        val next = pendingImportQueue.removeFirstOrNull()
        if (next == null) {
            finishImportBatchOrReset()
            return
        }
        batchCurrentIndex++
        importJob?.cancel()
        _moreUiState.value = _moreUiState.value.copy(
            importPreview = null,
            importDateFilter = null,
            importFileName = next.fileName,
            importFormat = next.selectedFormat,
            importBatchTotal = batchTotalFiles,
            importBatchIndex = batchCurrentIndex,
            importQueueRemaining = pendingImportQueue.size,
            importMessage = null,
            isImporting = true,
            error = null,
        )
        importJob = viewModelScope.launch {
            val bytes = try {
                withContext(Dispatchers.IO) { next.readBytes() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _moreUiState.value = _moreUiState.value.copy(isImporting = false, error = "读取失败：${error.message}")
                return@launch
            }
            sharedApp.imports.preview(
                ImportRequest(
                    ledgerId = next.ledgerId,
                    fileName = next.fileName,
                    bytes = bytes,
                    selectedFormat = next.selectedFormat,
                    ownerRoleId = next.ownerRoleId,
                ),
            ).collect { result ->
                result.onSuccess { preview ->
                    _moreUiState.value = _moreUiState.value.copy(
                        importPreview = preview,
                        importFormat = preview.format,
                        isImporting = preview.phase != com.omniflow.core.domain.model.ImportPreviewPhase.READY,
                    )
                    // 解析完成时用明细的最早/最晚日期预填筛选，默认全区间展示。
                    if (preview.phase == com.omniflow.core.domain.model.ImportPreviewPhase.READY &&
                        _moreUiState.value.importDateFilter == null
                    ) {
                        preview.occurredDateBounds()?.let { (start, end) ->
                            _moreUiState.value = _moreUiState.value.copy(
                                importDateFilter = ImportDateFilterState(enabled = true, start = start, end = end),
                            )
                        }
                    }
                }.onFailure { error ->
                    _moreUiState.value = _moreUiState.value.copy(
                        isImporting = false,
                        error = "「${next.fileName}」解析失败：${error.message}",
                    )
                }
            }
        }
    }

    private fun finishImportBatchOrReset() {
        val summaryMsg = if (batchImportedTotal > 0 || batchExcludedTotal > 0) {
            if (batchTotalFiles > 1) {
                "批量导入完成（共 $batchTotalFiles 个文件）：已导入 $batchImportedTotal 条，跳过 $batchExcludedTotal 条"
            } else {
                "已导入 $batchImportedTotal 条，跳过 $batchExcludedTotal 条"
            }
        } else null
        batchTotalFiles = 0
        batchCurrentIndex = 0
        batchImportedTotal = 0
        batchExcludedTotal = 0
        _moreUiState.value = _moreUiState.value.copy(
            importPreview = null,
            importDateFilter = null,
            importBatchTotal = 0,
            importBatchIndex = 0,
            importQueueRemaining = 0,
            isImporting = false,
            importMessage = summaryMsg,
        )
    }

    fun editImportItem(
        itemId: String,
        type: TransactionType?,
        categoryId: String?,
        accountId: String?,
        isSkipped: Boolean,
        note: String? = null,
        tags: List<String>? = null,
        isExcluded: Boolean? = null,
    ) {
        val preview = _moreUiState.value.importPreview ?: return
        val item = preview.items.firstOrNull { it.id == itemId } ?: return
        viewModelScope.launch {
            sharedApp.imports.editItem(
                ImportPreviewEdit(
                    sessionId = preview.sessionId,
                    itemId = item.id,
                    type = type,
                    categoryId = categoryId,
                    accountId = accountId,
                    note = note ?: item.note,
                    tags = tags ?: item.tags,
                    isExcluded = isExcluded ?: item.isExcluded,
                    isSkipped = isSkipped,
                ),
            ).onSuccess { state -> _moreUiState.value = _moreUiState.value.copy(importPreview = state) }
                .onFailure { error -> _moreUiState.value = _moreUiState.value.copy(error = error.message) }
        }
    }

    /** 整组或单条改分类；导入时唯一需要用户决策的字段就是分类。 */
    fun setImportCategory(itemIds: Set<String>, categoryId: String?, type: TransactionType? = null) {
        val preview = _moreUiState.value.importPreview ?: return
        if (itemIds.isEmpty()) return
        viewModelScope.launch {
            sharedApp.imports.editCategories(
                preview.sessionId,
                ImportCategoryBatchEdit(itemIds, categoryId, type),
            ).onSuccess { updated -> _moreUiState.value = _moreUiState.value.copy(importPreview = updated) }
                .onFailure { error -> _moreUiState.value = _moreUiState.value.copy(error = error.message) }
        }
    }

    /** 整批或整组批量切换导入账户。 */
    fun setImportAccount(itemIds: Set<String>, accountId: String) {
        val preview = _moreUiState.value.importPreview ?: return
        if (itemIds.isEmpty()) return
        viewModelScope.launch {
            sharedApp.imports.editAccounts(
                preview.sessionId,
                ImportAccountBatchEdit(itemIds, accountId),
            ).onSuccess { updated -> _moreUiState.value = _moreUiState.value.copy(importPreview = updated) }
                .onFailure { error -> _moreUiState.value = _moreUiState.value.copy(error = error.message) }
        }
    }

    /** 整组或单条切换是否入账。 */
    fun setImportSkipped(itemIds: Set<String>, skipped: Boolean) {
        val preview = _moreUiState.value.importPreview ?: return
        if (itemIds.isEmpty()) return
        viewModelScope.launch {
            sharedApp.imports.editSkipped(
                preview.sessionId,
                ImportExcludeBatchEdit(itemIds, skipped),
            ).onSuccess { updated -> _moreUiState.value = _moreUiState.value.copy(importPreview = updated) }
                .onFailure { error -> _moreUiState.value = _moreUiState.value.copy(error = error.message) }
        }
    }

    fun resuggestImport() {
        val state = _moreUiState.value
        val preview = state.importPreview ?: return
        if (state.isImporting || state.isResuggestingAi) return
        _moreUiState.value = state.copy(isResuggestingAi = true, error = null)
        importJob = viewModelScope.launch {
            sharedApp.imports.resuggest(preview.sessionId).onSuccess { updated ->
                _moreUiState.value = _moreUiState.value.copy(
                    importPreview = updated,
                    isResuggestingAi = false,
                )
            }.onFailure { error ->
                _moreUiState.value = _moreUiState.value.copy(
                    isResuggestingAi = false,
                    error = error.message,
                )
            }
        }
    }

    fun setImportGroupMode(mode: ImportGroupMode) {
        _moreUiState.value = _moreUiState.value.copy(importGroupMode = mode)
    }

    fun setImportFilter(filter: ImportFilter) {
        _moreUiState.value = _moreUiState.value.copy(importFilter = filter)
    }

    /** 更新预览页日期筛选；起止日自动归一化。 */
    fun setImportDateFilter(filter: ImportDateFilterState) {
        _moreUiState.value = _moreUiState.value.copy(
            importDateFilter = filter.copy(
                start = minOf(filter.start, filter.end),
                end = maxOf(filter.start, filter.end),
            ),
        )
    }

    fun setImportUpdateAccountBalances(enabled: Boolean) {
        _moreUiState.value = _moreUiState.value.copy(importUpdateAccountBalances = enabled)
    }

    fun cancelImport() {
        importJob?.cancel()
        pendingImportQueue.clear()
        batchTotalFiles = 0
        batchCurrentIndex = 0
        batchImportedTotal = 0
        batchExcludedTotal = 0
        val preview = _moreUiState.value.importPreview
        _moreUiState.value = _moreUiState.value.copy(
            importPreview = null,
            importDateFilter = null,
            importBatchTotal = 0,
            importBatchIndex = 0,
            importQueueRemaining = 0,
            importMessage = null,
            isImporting = false,
            isResuggestingAi = false,
            error = null,
        )
        if (preview != null) {
            viewModelScope.launch { sharedApp.imports.cancel(preview.sessionId) }
        }
    }

    fun commitImport() {
        val state = _moreUiState.value
        val preview = state.importPreview ?: return
        if (state.isImporting) return
        val dateRange = state.importDateFilter?.takeIf { it.enabled }?.let { exportRange(it.start, it.end) }
        _moreUiState.value = state.copy(isImporting = true, error = null)
        viewModelScope.launch {
            sharedApp.imports.commit(
                sessionId = preview.sessionId,
                dateRange = dateRange,
                updateAccountBalances = state.importUpdateAccountBalances,
            ).onSuccess { result ->
                batchImportedTotal += result.importedCount
                batchExcludedTotal += result.excludedCount
                if (pendingImportQueue.isNotEmpty()) {
                    startNextQueuedImport()
                } else {
                    finishImportBatchOrReset()
                }
            }.onFailure { error ->
                _moreUiState.value = _moreUiState.value.copy(isImporting = false, error = error.message)
            }
        }
    }

    fun prepareExportPreview(scope: LedgerScope, dateRange: DateRange?, type: TransactionType?) {
        _moreUiState.value = _moreUiState.value.copy(isExporting = true, error = null)
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            val ledgerIds = when (scope) {
                LedgerScope.All -> emptySet()
                is LedgerScope.Single -> setOf(scope.ledgerId)
            }
            sharedApp.csvExport.export(
                CsvExportRequest(ledgerIds = ledgerIds, dateRange = dateRange, type = type),
            ).onSuccess { result ->
                _moreUiState.value = _moreUiState.value.copy(
                    exportPreview = result,
                    isExporting = false,
                )
            }.onFailure { error ->
                _moreUiState.value = _moreUiState.value.copy(isExporting = false, error = error.message)
            }
        }
    }

    fun clearExportPreview() {
        exportJob?.cancel()
        _moreUiState.value = _moreUiState.value.copy(exportPreview = null, isExporting = false, error = null)
    }

    fun clearMoreMessage() {
        _moreUiState.value = _moreUiState.value.copy(error = null, importMessage = null)
    }

    private fun mutate(block: suspend () -> Result<Unit>) {
        _moreUiState.value = _moreUiState.value.copy(error = null)
        viewModelScope.launch {
            withContext(Dispatchers.IO) { block() }.onFailure { error -> _moreUiState.value = _moreUiState.value.copy(error = error.message) }
        }
    }

    private fun savePreferences(updated: AppPreferences) {
        preferences = updated
        _moreUiState.value = _moreUiState.value.copy(preferences = updated)
        viewModelScope.launch { sharedApp.preferences.save(updated) }
    }
}

data class PendingImportFile(
    val ledgerId: String,
    val fileName: String,
    val readBytes: () -> ByteArray,
    val selectedFormat: ImportFormat? = null,
    val ownerRoleId: com.omniflow.core.domain.model.RoleId? = null,
)

class OmniFlowViewModelFactory(
    private val sharedApp: SharedApp,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = OmniFlowViewModel(sharedApp) as T
}

private fun javaDate(date: LocalDate) = JavaLocalDate.of(date.year, date.monthNumber, date.dayOfMonth)
private fun JavaLocalDate.toKotlinDate() = LocalDate(year, monthValue, dayOfMonth)

private fun Money.toInputString(): String = "${minor / 100}.${kotlin.math.abs(minor % 100).toString().padStart(2, '0')}"
