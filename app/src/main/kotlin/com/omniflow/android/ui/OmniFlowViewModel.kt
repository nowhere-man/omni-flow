package com.omniflow.android.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.omniflow.android.ui.feature.search.SearchController
import com.omniflow.android.ui.feature.search.SearchUiState
import com.omniflow.core.SharedApp
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountSummary
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.AnalyticsDashboardState
import com.omniflow.core.domain.model.AnalyticsQuery
import com.omniflow.core.domain.model.AppPreferences
import com.omniflow.core.domain.model.AppearanceMode
import com.omniflow.core.domain.model.BatchOperationResult
import com.omniflow.core.domain.model.BudgetProgress
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.buildBudgetProgress
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.HomeQuery
import com.omniflow.core.domain.model.HomeState
import com.omniflow.core.domain.model.Ledger
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.ImportCategoryBatchEdit
import com.omniflow.core.domain.model.ImportExcludeBatchEdit
import com.omniflow.core.domain.model.ImportGroupMode
import com.omniflow.core.domain.model.ImportPreviewEdit
import com.omniflow.core.domain.model.ImportPreviewState
import com.omniflow.core.domain.model.ImportRequest
import com.omniflow.core.domain.model.QingziExportRequest
import com.omniflow.core.domain.model.RemoteBackupMeta
import com.omniflow.core.domain.model.Reminder
import com.omniflow.core.domain.model.ReminderSchedule
import com.omniflow.core.domain.model.ReminderScheduleKind
import com.omniflow.core.domain.model.ReminderType
import com.omniflow.core.domain.model.Rule
import com.omniflow.core.domain.model.RuleActionType
import com.omniflow.core.domain.model.RuleConditionType
import com.omniflow.core.domain.model.SearchResult
import com.omniflow.core.domain.model.StatementTable
import com.omniflow.core.domain.model.SyncConfig
import com.omniflow.core.domain.model.SyncState
import com.omniflow.core.domain.model.SyncTarget
import com.omniflow.core.domain.model.ThemeColor
import com.omniflow.core.domain.model.TimeGranularity
import com.omniflow.core.domain.model.Tag
import com.omniflow.core.domain.model.Transaction
import com.omniflow.core.domain.model.TransactionDetailDisplayMode
import com.omniflow.core.domain.model.TransactionDetailQuery
import com.omniflow.core.domain.model.TransactionDetailState
import com.omniflow.core.domain.model.TransactionListItem
import com.omniflow.core.domain.model.TransactionSearchQuery
import com.omniflow.core.domain.model.TransactionSummary
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.occurredDateBounds
import com.omniflow.core.domain.usecase.CreateTransactionCommand
import com.omniflow.core.parser.ImportFormat
import java.time.LocalDate as JavaLocalDate
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.coroutines.cancellation.CancellationException

data class HomeUiState(
    val home: HomeState? = null,
    val ledgers: List<Ledger> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val displayMode: TransactionDetailDisplayMode = TransactionDetailDisplayMode.CARD,
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
)

data class RangeDetailUiState(
    val detail: TransactionDetailState? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
)

data class TransactionRecordDetailUiState(
    val transaction: Transaction? = null,
    val ledgerName: String = "",
    val accountName: String = "",
    val targetAccountName: String? = null,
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
    val categories: List<Category> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val ledgerId: String? = null,
    val accountId: String? = null,
    val targetAccountId: String? = null,
    val categoryId: String? = null,
    val selectedTagIds: Set<String> = emptySet(),
    val type: TransactionType = TransactionType.EXPENSE,
    val occurredAt: Instant = Clock.System.now(),
    val amountInput: String = "",
    val note: String = "",
    val isExcluded: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null,
    val completed: Boolean = false,
)

/** 账本卡上的「N 条账目 / 支出 / 收入 / 结余」。 */
data class LedgerStat(val count: Int, val expense: Money, val income: Money) {
    val net: Money get() = income - expense
}

enum class EntityDetailKind { LEDGER, ACCOUNT, CATEGORY }

data class EntityDetailUiState(
    val kind: EntityDetailKind = EntityDetailKind.LEDGER,
    val entityId: String = "",
    val summary: TransactionSummary = TransactionSummary(Money.Zero, Money.Zero),
    val count: Int = 0,
    val items: List<TransactionListItem> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
)

data class MoreUiState(
    val accountSummary: AccountSummary = AccountSummary(Money.Zero, Money.Zero),
    val ledgers: List<Ledger> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val defaultLedgerId: String? = null,
    val selectedLedgerId: String? = null,
    val categories: List<Category> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val rules: List<Rule> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
    val remindersLoaded: Boolean = false,
    val budgets: List<BudgetProgress> = emptyList(),
    val ledgerStats: Map<String, LedgerStat> = emptyMap(),
    val preferences: AppPreferences = AppPreferences(),
    val earliestTransactionOccurredAt: kotlinx.datetime.Instant? = null,
    val syncState: SyncState = SyncState(),
    val backups: List<RemoteBackupMeta> = emptyList(),
    val importPreview: ImportPreviewState? = null,
    val importGroupMode: ImportGroupMode = ImportGroupMode.SOURCE,
    val importFilter: ImportFilter = ImportFilter.IMPORTABLE,
    val importDateFilter: ImportDateFilterState? = null,
    val importFileName: String? = null,
    val importFormat: ImportFormat? = null,
    val importBatchTotal: Int = 0,
    val importBatchIndex: Int = 0,
    val importQueueRemaining: Int = 0,
    val importMessage: String? = null,
    val exportPayload: String? = null,
    val exportWarnings: List<String> = emptyList(),
    val exportPreviewCount: Int? = null,
    val isLoadingExportPreview: Boolean = false,
    val isImporting: Boolean = false,
    val isExporting: Boolean = false,
    val isLoadingBackups: Boolean = false,
    val error: String? = null,
)

class OmniFlowViewModel(
    internal val sharedApp: SharedApp,
) : ViewModel() {
    private val _homeUiState = MutableStateFlow(HomeUiState())
    val homeUiState: StateFlow<HomeUiState> = _homeUiState.asStateFlow()
    private val _rangeDetailUiState = MutableStateFlow(RangeDetailUiState())
    val rangeDetailUiState: StateFlow<RangeDetailUiState> = _rangeDetailUiState.asStateFlow()
    private val searchController = SearchController(viewModelScope, sharedApp)
    val searchUiState: StateFlow<SearchUiState> = searchController.searchUiState
    private val _transactionRecordDetailUiState = MutableStateFlow(TransactionRecordDetailUiState())
    val transactionRecordDetailUiState: StateFlow<TransactionRecordDetailUiState> =
        _transactionRecordDetailUiState.asStateFlow()
    private val _transactionUiState = MutableStateFlow(TransactionEditorUiState())
    val transactionUiState: StateFlow<TransactionEditorUiState> = _transactionUiState.asStateFlow()
    private val _entityDetailUiState = MutableStateFlow(EntityDetailUiState())
    val entityDetailUiState: StateFlow<EntityDetailUiState> = _entityDetailUiState.asStateFlow()
    private val _moreUiState = MutableStateFlow(MoreUiState())
    val moreUiState: StateFlow<MoreUiState> = _moreUiState.asStateFlow()

    private var homeQuery = HomeQuery(LedgerScope.All, monthRange(Clock.System.now()))
    private var preferences = AppPreferences()
    private var defaultLedgerId: String? = null
    private var editingTransaction: Transaction? = null
    private var homeJob: Job? = null
    private var detailJob: Job? = null
    private var editorCategoriesJob: Job? = null
    private var editorTagsJob: Job? = null
    private var moreCategoriesJob: Job? = null
    private var moreTagsJob: Job? = null
    private var moreRulesJob: Job? = null
    private var moreBudgetsJob: Job? = null
    private var importJob: Job? = null
    private val pendingImportQueue = ArrayDeque<PendingImportFile>()
    private var batchImportedTotal: Int = 0
    private var batchExcludedTotal: Int = 0
    private var batchTotalFiles: Int = 0
    private var batchCurrentIndex: Int = 0
    private var exportPreviewJob: Job? = null
    private var loadBackupsJob: Job? = null
    private var entityDetailJob: Job? = null
    private var ledgerStatsJob: Job? = null

    init {
        viewModelScope.launch { sharedApp.initialize() }
        collectManagement()
        collectPreferences()
        collectSync()
        observeHome()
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
                loadLedgerStats(ledgers.map(Ledger::id))
                if (selected != null && selected != previousSelection) observeMoreLedger(selected)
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
            sharedApp.management.observeAccountSummary().collect { result ->
                result.onSuccess { summary ->
                    _moreUiState.value = _moreUiState.value.copy(accountSummary = summary)
                }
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

    private fun loadLedgerStats(ledgerIds: List<String>) {
        ledgerStatsJob?.cancel()
        ledgerStatsJob = viewModelScope.launch {
            val stats = ledgerIds.associateWith { id ->
                val result = sharedApp.search(TransactionSearchQuery(scope = LedgerScope.Single(id))).getOrNull()
                LedgerStat(
                    count = result?.items?.size ?: 0,
                    expense = result?.summary?.expenseTotal ?: Money.Zero,
                    income = result?.summary?.incomeTotal ?: Money.Zero,
                )
            }
            _moreUiState.value = _moreUiState.value.copy(ledgerStats = stats)
        }
    }

    private fun collectPreferences() {
        viewModelScope.launch {
            sharedApp.preferences.observe().collect { result ->
                result.onSuccess { saved ->
                    val homeScopeChanged = homeQuery.scope != saved.homeLedgerScope
                    preferences = saved
                    homeQuery = homeQuery.copy(scope = saved.homeLedgerScope)
                    _homeUiState.value = _homeUiState.value.copy(
                        displayMode = saved.transactionDetailDisplayMode,
                        appearanceMode = saved.appearanceMode,
                    )
                    _moreUiState.value = _moreUiState.value.copy(preferences = saved)
                    if (homeScopeChanged) observeHome()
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
        homeQuery = homeQuery.copy(month = monthRange(date))
        observeHome()
    }
    fun selectLedger(scope: LedgerScope) {
        homeQuery = homeQuery.copy(scope = scope)
        observeHome()
        savePreferences(preferences.copy(homeLedgerScope = scope))
    }
    fun showDate(date: LocalDate) {
        showTransactionDetails(dateRange(date), homeQuery.scope, null)
    }
    fun dismissDate() {
        detailJob?.cancel()
        _rangeDetailUiState.value = RangeDetailUiState()
    }
    fun showHomeSummary(type: TransactionType?) = showTransactionDetails(homeQuery.month, homeQuery.scope, type)
    fun showSummaryForRange(range: DateRange, scope: LedgerScope, type: TransactionType?) =
        showTransactionDetails(range, scope, type)
    fun toggleDisplayMode() {
        val mode = when (_homeUiState.value.displayMode) {
            TransactionDetailDisplayMode.LIST -> TransactionDetailDisplayMode.CARD
            TransactionDetailDisplayMode.CARD -> TransactionDetailDisplayMode.LIST
        }
        _homeUiState.value = _homeUiState.value.copy(displayMode = mode)
        savePreferences(preferences.copy(transactionDetailDisplayMode = mode))
    }

    private fun showTransactionDetails(range: DateRange, scope: LedgerScope, type: TransactionType?) {
        detailJob?.cancel()
        _rangeDetailUiState.value = RangeDetailUiState(isLoading = true)
        detailJob = viewModelScope.launch {
            sharedApp.home.observeTransactionDetails(TransactionDetailQuery(scope, range, type)).collect { result ->
                _rangeDetailUiState.value = RangeDetailUiState(
                    detail = result.getOrNull(),
                    isLoading = false,
                    error = result.exceptionOrNull()?.message,
                )
            }
        }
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
        val month = JavaLocalDate.of(start.year, start.monthNumber, 1).plusMonths(delta)
        homeQuery = homeQuery.copy(month = monthRange(LocalDate(month.year, month.monthValue, 1)))
        observeHome()
    }

    // 搜索条件只改草稿，不触发查询：真正的查询交给 runSearch()。
    fun setSearchKeyword(keyword: String) = searchController.setSearchKeyword(keyword)
    fun setSearchScope(scope: LedgerScope) = searchController.setSearchScope(scope)
    fun setSearchType(type: TransactionType?) = searchController.setSearchType(type)
    fun setSearchCategory(primary: Category?, secondary: Category?) = searchController.setSearchCategory(primary, secondary)
    fun toggleSearchTag(tagName: String) = searchController.toggleSearchTag(tagName)
    fun setSearchPrimaryCategoryText(value: String) = searchController.setSearchPrimaryCategoryText(value)
    fun setSearchSecondaryCategoryText(value: String) = searchController.setSearchSecondaryCategoryText(value)
    fun setSearchTagText(value: String) = searchController.setSearchTagText(value)
    fun setSearchNoteText(value: String) = searchController.setSearchNoteText(value)
    fun setSearchAmount(minimumText: String, maximumText: String) = searchController.setSearchAmount(minimumText, maximumText)
    fun setSearchDateRange(range: DateRange?) = searchController.setSearchDateRange(range)
    fun setSearchAccount(accountId: String?) = searchController.setSearchAccount(accountId)
    fun clearSearch() = searchController.clearSearch()
    fun runSearch() = searchController.runSearch()

    fun batchDeleteTransactions(ids: List<String>, onComplete: (BatchOperationResult) -> Unit = {}) {
        viewModelScope.launch {
            sharedApp.batchTransactions.delete(ids).onSuccess {
                onComplete(it)
                searchController.runSearch()
            }
        }
    }

    fun batchUpdateTransactionAccount(ids: List<String>, targetAccountId: String, onComplete: (BatchOperationResult) -> Unit = {}) {
        viewModelScope.launch {
            sharedApp.batchTransactions.updateAccount(ids, targetAccountId).onSuccess {
                onComplete(it)
                searchController.runSearch()
            }
        }
    }

    fun batchUpdateTransactionCategory(ids: List<String>, targetCategoryId: String, onComplete: (BatchOperationResult) -> Unit = {}) {
        viewModelScope.launch {
            sharedApp.batchTransactions.updateCategory(ids, targetCategoryId).onSuccess {
                onComplete(it)
                searchController.runSearch()
            }
        }
    }

    fun batchUpdateTransactionLedger(ids: List<String>, targetLedgerId: String, onComplete: (BatchOperationResult) -> Unit = {}) {
        viewModelScope.launch {
            sharedApp.batchTransactions.updateLedger(ids, targetLedgerId).onSuccess {
                onComplete(it)
                searchController.runSearch()
            }
        }
    }

    /**
     * 账本 / 账户 / 分类详情。全部走已有的 search 用例，core 不需要新增查询能力。
     */
    fun showEntityDetail(kind: EntityDetailKind, id: String) {
        entityDetailJob?.cancel()
        val query = when (kind) {
            EntityDetailKind.LEDGER -> TransactionSearchQuery(scope = LedgerScope.Single(id))
            EntityDetailKind.ACCOUNT -> TransactionSearchQuery(accountId = id)
            EntityDetailKind.CATEGORY -> TransactionSearchQuery(primaryCategoryId = id)
        }
        _entityDetailUiState.value = EntityDetailUiState(kind = kind, entityId = id, isLoading = true)
        entityDetailJob = viewModelScope.launch {
            sharedApp.search(query).onSuccess { result ->
                _entityDetailUiState.value = _entityDetailUiState.value.copy(
                    summary = result.summary,
                    count = result.items.size,
                    items = result.items.map { it.transaction },
                    isLoading = false,
                )
            }.onFailure { error ->
                _entityDetailUiState.value = _entityDetailUiState.value.copy(isLoading = false, error = error.message)
            }
        }
    }

    /** 详情页「查看全部」：把筛选条件推到搜索页再跳过去，这条路径要直接出结果。 */
    fun openSearchFor(kind: EntityDetailKind, id: String) {
        val query = when (kind) {
            EntityDetailKind.LEDGER -> TransactionSearchQuery(scope = LedgerScope.Single(id))
            EntityDetailKind.ACCOUNT -> TransactionSearchQuery(accountId = id)
            EntityDetailKind.CATEGORY -> TransactionSearchQuery(primaryCategoryId = id)
        }
        searchController.openSearchFor(query)
    }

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
                targetAccountName = detail.targetAccountName,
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

    fun deleteTransactionRecordDetail(onDeleted: () -> Unit = {}) {
        val transaction = _transactionRecordDetailUiState.value.transaction ?: return
        _transactionRecordDetailUiState.value = _transactionRecordDetailUiState.value.copy(isDeleting = true, error = null)
        viewModelScope.launch {
            sharedApp.deleteTransaction(transaction.id).onSuccess {
                dismissTransactionRecordDetail()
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
        editingTransaction = null
        val accounts = _transactionUiState.value.accounts
        val selectedLedger = ledgerId ?: defaultLedgerId
        val now = Clock.System.now().toLocalDateTime(AppTimeZone)
        val defaultAccount = accounts.firstOrNull { it.type == AccountType.CASH }?.id ?: accounts.firstOrNull()?.id
        _transactionUiState.value = TransactionEditorUiState(
            ledgers = _transactionUiState.value.ledgers,
            accounts = accounts,
            ledgerId = selectedLedger,
            accountId = defaultAccount,
            targetAccountId = accounts.firstOrNull { it.id != defaultAccount }?.id,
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
        editTransactionJob = viewModelScope.launch {
            sharedApp.getTransaction(transactionId).onSuccess { transaction ->
                if (transaction == null) {
                    _transactionUiState.value = _transactionUiState.value.copy(error = "交易不存在或已删除")
                    return@onSuccess
                }
                editingTransaction = transaction
                _transactionUiState.value = TransactionEditorUiState(
                    editingId = transaction.id,
                    ledgers = _transactionUiState.value.ledgers,
                    accounts = _transactionUiState.value.accounts,
                    ledgerId = transaction.ledgerId,
                    accountId = transaction.accountId,
                    targetAccountId = transaction.targetAccountId,
                    categoryId = transaction.categoryId,
                    selectedTagIds = transaction.tagIds,
                    type = transaction.type,
                    occurredAt = transaction.occurredAt,
                    amountInput = transaction.amount.toInputString(),
                    note = transaction.note.orEmpty(),
                    isExcluded = transaction.isExcluded,
                )
                observeEditorLedger(transaction.ledgerId)
            }.onFailure { error ->
                _transactionUiState.value = _transactionUiState.value.copy(error = error.message)
            }
        }
    }
    fun setTransactionType(type: TransactionType) {
        val current = _transactionUiState.value
        val category = current.categories.firstOrNull { it.id == current.categoryId }
        val wasTransfer = current.type == TransactionType.TRANSFER
        val isTransfer = type == TransactionType.TRANSFER
        val targetAcc = if (isTransfer) {
            current.targetAccountId
                ?: current.accounts.firstOrNull { it.id != current.accountId }?.id
        } else null
        _transactionUiState.value = current.copy(
            type = type,
            targetAccountId = targetAcc,
            isExcluded = when {
                isTransfer -> true
                wasTransfer -> false
                else -> current.isExcluded
            },
            categoryId = if (isTransfer) null else category?.takeIf { it.type == type }?.id,
        )
    }
    fun setTransactionLedger(ledgerId: String?) {
        _transactionUiState.value = _transactionUiState.value.copy(ledgerId = ledgerId, categoryId = null, selectedTagIds = emptySet())
        observeEditorLedger(ledgerId)
    }
    fun setTransactionAccount(accountId: String?) {
        val currentTarget = _transactionUiState.value.targetAccountId
        val newTarget = if (currentTarget == accountId) {
            _transactionUiState.value.accounts.firstOrNull { it.id != accountId }?.id
        } else currentTarget
        _transactionUiState.value = _transactionUiState.value.copy(accountId = accountId, targetAccountId = newTarget)
    }
    fun setTransactionTargetAccount(accountId: String?) {
        _transactionUiState.value = _transactionUiState.value.copy(targetAccountId = accountId)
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
    fun createTransactionSecondaryCategory(name: String) {
        val state = _transactionUiState.value
        val ledgerId = state.ledgerId ?: return
        val selected = state.categories.firstOrNull { it.id == state.categoryId } ?: return
        val parentId = selected.parentId ?: selected.id
        val id = UUID.randomUUID().toString()
        viewModelScope.launch {
            sharedApp.createCategory(Category(id, ledgerId, parentId, name, null, state.type))
                .onSuccess { _transactionUiState.value = _transactionUiState.value.copy(categoryId = id) }
                .onFailure { error -> _transactionUiState.value = state.copy(error = error.message) }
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
        if (state.isSaving) return
        val evalResult = sharedApp.evaluateAmount(state.amountInput)
        val amount = evalResult.getOrNull()
        if (amount == null) {
            _transactionUiState.value = state.copy(error = evalResult.exceptionOrNull()?.message ?: "请输入有效金额")
            return
        }
        _transactionUiState.value = state.copy(isSaving = true, error = null)
        viewModelScope.launch {
            val existing = editingTransaction
            val isTransfer = state.type == TransactionType.TRANSFER
            val result = if (existing == null) {
                sharedApp.createTransaction(
                    CreateTransactionCommand(
                        id = UUID.randomUUID().toString(),
                        ledgerId = state.ledgerId,
                        accountId = state.accountId,
                        targetAccountId = if (isTransfer) state.targetAccountId else null,
                        categoryId = if (isTransfer) null else state.categoryId,
                        amount = amount,
                        type = state.type,
                        occurredAt = state.occurredAt,
                        note = state.note,
                        isExcluded = if (isTransfer) true else state.isExcluded,
                        tagIds = state.selectedTagIds,
                    ),
                )
            } else {
                sharedApp.updateTransaction(
                    existing.copy(
                        ledgerId = state.ledgerId ?: existing.ledgerId,
                        accountId = state.accountId ?: existing.accountId,
                        targetAccountId = if (isTransfer) (state.targetAccountId ?: existing.targetAccountId) else null,
                        categoryId = if (isTransfer) "" else (state.categoryId ?: existing.categoryId),
                        amount = amount,
                        type = state.type,
                        occurredAt = state.occurredAt,
                        note = state.note,
                        isExcluded = if (isTransfer) true else state.isExcluded,
                        tagIds = state.selectedTagIds,
                    ),
                )
            }
            result.onSuccess {
                val latest = _transactionUiState.value
                if (saveAgain) {
                    editingTransaction = null
                    _transactionUiState.value = latest.copy(
                        editingId = null,
                        amountInput = "",
                        categoryId = null,
                        selectedTagIds = emptySet(),
                        note = "",
                        isExcluded = latest.type == TransactionType.TRANSFER,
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
                _transactionUiState.value = _transactionUiState.value.copy(categories = result.getOrDefault(emptyList()))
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
    fun configureSync(target: SyncTarget, retention: Int) {
        viewModelScope.launch {
            sharedApp.sync.configure(SyncConfig(target, retention)).onFailure { error ->
                _moreUiState.value = _moreUiState.value.copy(error = error.message)
            }
        }
    }
    fun syncNow() {
        viewModelScope.launch {
            sharedApp.sync.syncNow().onFailure { error ->
                _moreUiState.value = _moreUiState.value.copy(error = error.message)
            }
        }
    }
    fun loadBackups() {
        loadBackupsJob?.cancel()
        _moreUiState.value = _moreUiState.value.copy(isLoadingBackups = true, error = null)
        loadBackupsJob = viewModelScope.launch {
            sharedApp.sync.listBackups().onSuccess { backups ->
                _moreUiState.value = _moreUiState.value.copy(
                    backups = backups,
                    isLoadingBackups = false,
                    error = null,
                )
            }.onFailure { error ->
                if (error is CancellationException) return@onFailure
                _moreUiState.value = _moreUiState.value.copy(isLoadingBackups = false, error = error.message)
            }
        }
    }
    fun restoreBackup(meta: RemoteBackupMeta) {
        viewModelScope.launch {
            sharedApp.sync.restore(meta).onFailure { error ->
                _moreUiState.value = _moreUiState.value.copy(error = error.message)
            }
        }
    }

    fun selectMoreLedger(ledgerId: String) {
        _moreUiState.value = _moreUiState.value.copy(selectedLedgerId = ledgerId)
        observeMoreLedger(ledgerId)
    }

    private fun observeMoreLedger(ledgerId: String) {
        moreBudgetsJob?.cancel()
        moreBudgetsJob = viewModelScope.launch {
            val currentMonth = DateRange.ofMonth(Clock.System.now().toLocalDateTime(AppTimeZone).date, AppTimeZone)
            kotlinx.coroutines.flow.combine(
                sharedApp.budgets.observe(ledgerId),
                sharedApp.management.observeCategories(ledgerId),
                sharedApp.home.observeHome(HomeQuery(LedgerScope.Single(ledgerId), currentMonth)),
            ) { budgetsResult, categoriesResult, homeResult ->
                Triple(
                    budgetsResult.getOrDefault(emptyList()),
                    categoriesResult.getOrDefault(emptyList()),
                    homeResult.getOrNull()?.groups.orEmpty().flatMap { it.items },
                )
            }.collect { (budgets, categories, monthTransactions) ->
                _moreUiState.value = _moreUiState.value.copy(
                    budgets = buildBudgetProgress(
                        budgets = budgets,
                        categories = categories,
                        monthTransactions = monthTransactions,
                    ),
                )
            }
        }
        moreCategoriesJob?.cancel()
        moreTagsJob?.cancel()
        moreRulesJob?.cancel()
        moreCategoriesJob = viewModelScope.launch {
            sharedApp.management.observeCategories(ledgerId).collect { result ->
                _moreUiState.value = _moreUiState.value.copy(categories = result.getOrDefault(emptyList()))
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

    fun saveLedger(id: String?, name: String, coverKey: String?) = mutate {
        val ledger = Ledger(id ?: UUID.randomUUID().toString(), name, coverKey)
        if (id == null) sharedApp.createLedger(ledger) else sharedApp.updateLedger(ledger)
    }

    fun deleteLedger(id: String) = mutate { sharedApp.deleteLedger(id) }

    fun setDefaultLedger(id: String?) = mutate { sharedApp.setDefaultLedger(id) }

    fun saveAccount(
        id: String?,
        name: String,
        type: AccountType,
        iconKey: String,
        cardNumber: String?,
        note: String?,
        balance: Money,
        includeInTotalAssets: Boolean,
    ) = mutate {
        val account = Account(
            id = id ?: UUID.randomUUID().toString(),
            name = name,
            type = type,
            iconKey = iconKey,
            cardNumber = cardNumber,
            note = note,
            balance = balance,
            includeInTotalAssets = includeInTotalAssets,
        )
        if (id == null) sharedApp.createAccount(account) else sharedApp.updateAccount(account)
    }

    fun calibrateAccount(id: String, balance: Money) = mutate { sharedApp.calibrateAccount(id, balance) }

    fun deleteAccount(id: String) = mutate { sharedApp.deleteAccount(id) }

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
        importJob?.cancel()
        pendingImportQueue.clear()
        pendingImportQueue.addAll(files)
        batchImportedTotal = 0
        batchExcludedTotal = 0
        batchTotalFiles = files.size
        batchCurrentIndex = 0
        startNextQueuedImport()
    }

    fun importFile(
        ledgerId: String,
        fileName: String,
        bytes: ByteArray,
        selectedFormat: ImportFormat? = null,
    ) {
        importFiles(listOf(PendingImportFile(ledgerId, fileName, bytes, selectedFormat)))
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
            sharedApp.imports.preview(
                ImportRequest(
                    ledgerId = next.ledgerId,
                    fileName = next.fileName,
                    bytes = next.bytes,
                    selectedFormat = next.selectedFormat,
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

    /** AI 建议失败后重试；结果直接替换当前预览。 */
    fun resuggestImport() {
        val preview = _moreUiState.value.importPreview ?: return
        _moreUiState.value = _moreUiState.value.copy(isImporting = true)
        viewModelScope.launch {
            sharedApp.imports.resuggest(preview.sessionId).onSuccess { updated ->
                _moreUiState.value = _moreUiState.value.copy(importPreview = updated, isImporting = false)
            }.onFailure { error ->
                _moreUiState.value = _moreUiState.value.copy(isImporting = false, error = error.message)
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
            error = null,
        )
        if (preview != null) {
            viewModelScope.launch { sharedApp.imports.cancel(preview.sessionId) }
        }
    }

    fun commitImport() {
        val state = _moreUiState.value
        val preview = state.importPreview ?: return
        val dateRange = state.importDateFilter?.takeIf { it.enabled }?.let { exportRange(it.start, it.end) }
        _moreUiState.value = state.copy(isImporting = true, error = null)
        viewModelScope.launch {
            sharedApp.imports.commit(preview.sessionId, dateRange).onSuccess { result ->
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

    fun observeExportPreview(scope: LedgerScope, dateRange: DateRange?, type: TransactionType?) {
        exportPreviewJob?.cancel()
        _moreUiState.value = _moreUiState.value.copy(
            exportPreviewCount = null,
            isLoadingExportPreview = true,
            error = null,
        )
        exportPreviewJob = viewModelScope.launch {
            sharedApp.home.observeTransactionDetails(
                TransactionDetailQuery(scope, dateRange ?: allExportDateRange, type),
            ).collect { result ->
                result.onSuccess { detail ->
                    _moreUiState.value = _moreUiState.value.copy(
                        exportPreviewCount = detail.items.size,
                        isLoadingExportPreview = false,
                        error = null,
                    )
                }.onFailure { error ->
                    _moreUiState.value = _moreUiState.value.copy(
                        isLoadingExportPreview = false,
                        error = error.message,
                    )
                }
            }
        }
    }

    fun prepareExport(scope: LedgerScope, dateRange: DateRange?, type: TransactionType?) {
        _moreUiState.value = _moreUiState.value.copy(isExporting = true, error = null)
        viewModelScope.launch {
            val ledgerIds = when (scope) {
                LedgerScope.All -> emptySet()
                is LedgerScope.Single -> setOf(scope.ledgerId)
            }
            sharedApp.qingzi.export(
                QingziExportRequest(ledgerIds = ledgerIds, dateRange = dateRange, type = type),
            ).onSuccess { result ->
                _moreUiState.value = _moreUiState.value.copy(
                    exportPayload = result.payload,
                    exportWarnings = result.warnings,
                    isExporting = false,
                )
            }.onFailure { error ->
                _moreUiState.value = _moreUiState.value.copy(isExporting = false, error = error.message)
            }
        }
    }

    fun consumeExportPayload() {
        _moreUiState.value = _moreUiState.value.copy(exportPayload = null)
    }

    fun clearMoreMessage() {
        _moreUiState.value = _moreUiState.value.copy(error = null, importMessage = null)
    }

    private fun mutate(block: suspend () -> Result<Unit>) {
        _moreUiState.value = _moreUiState.value.copy(error = null)
        viewModelScope.launch {
            block().onFailure { error -> _moreUiState.value = _moreUiState.value.copy(error = error.message) }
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
    val bytes: ByteArray,
    val selectedFormat: ImportFormat? = null,
)

class OmniFlowViewModelFactory(
    private val sharedApp: SharedApp,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = OmniFlowViewModel(sharedApp) as T
}

internal fun monthRange(now: Instant): DateRange = DateRange.ofMonth(now.toLocalDateTime(AppTimeZone).date, AppTimeZone)
internal fun monthRange(date: LocalDate): DateRange = DateRange.ofMonth(date, AppTimeZone)
internal fun dateRange(date: LocalDate): DateRange = DateRange.ofDay(date, AppTimeZone)
private fun javaDate(date: LocalDate) = JavaLocalDate.of(date.year, date.monthNumber, date.dayOfMonth)
private fun JavaLocalDate.toKotlinDate() = LocalDate(year, monthValue, dayOfMonth)
private val allExportDateRange = DateRange(Instant.fromEpochMilliseconds(0), Instant.fromEpochMilliseconds(Long.MAX_VALUE))

private fun Money.toInputString(): String = "${minor / 100}.${kotlin.math.abs(minor % 100).toString().padStart(2, '0')}"
