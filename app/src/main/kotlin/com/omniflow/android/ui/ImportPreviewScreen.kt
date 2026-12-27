package com.omniflow.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.feature.account.AccountPickerSheet
import com.omniflow.android.ui.feature.rule.RuleDraft
import com.omniflow.android.ui.feature.rule.RuleEditSheet
import com.omniflow.core.domain.model.ImportDuplicateStatus
import com.omniflow.core.domain.model.ImportGroupMode
import com.omniflow.core.domain.model.ImportItemBucket
import com.omniflow.core.domain.model.ImportPreviewItem
import com.omniflow.core.domain.model.ImportPreviewState
import com.omniflow.core.domain.model.RuleActionType
import com.omniflow.core.domain.model.RuleConditionType
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.bucket
import com.omniflow.core.domain.model.groupsMatching
import com.omniflow.core.domain.model.itemsIn
import com.omniflow.core.domain.model.occurredDateBounds
import com.omniflow.core.domain.model.supportsSourceGrouping
import kotlinx.datetime.LocalDate

/** 顶部筛选分桶；「待导入」与底部「入账 N 笔」口径完全一致。 */
enum class ImportFilter(val label: String) {
    IMPORTABLE("待导入"),
    PENDING("待分类"),
    SKIPPED("已跳过"),
    SUSPECTED("疑似重复"),
    NEUTRAL("不计收支"),
    EXISTING("已存在"),
    ;

    fun matches(item: ImportPreviewItem): Boolean = when (this) {
        IMPORTABLE -> !item.isSkipped
        PENDING -> item.requiresTypeSelection || item.requiresCategorySelection
        SKIPPED -> item.bucket() == ImportItemBucket.SKIPPED
        SUSPECTED -> item.bucket() == ImportItemBucket.SUSPECTED_DUPLICATE
        NEUTRAL -> item.bucket() == ImportItemBucket.NEUTRAL
        EXISTING -> item.bucket() == ImportItemBucket.EXISTING
    }
}

/** 预览明细的日期范围筛选；开启后列表只展示区间内明细，确认入账也只入账区间内。 */
data class ImportDateFilterState(
    val enabled: Boolean,
    val start: LocalDate,
    val end: LocalDate,
)

private data class PickerTarget(
    val itemIds: Set<String>,
    val title: String,
    val type: TransactionType,
    val expenseItemIds: Set<String>? = null,
    val incomeItemIds: Set<String>? = null,
) {
    val isMixedDirection: Boolean
        get() = !expenseItemIds.isNullOrEmpty() && !incomeItemIds.isNullOrEmpty()
}

private data class AccountPickerTarget(
    val itemIds: Set<String>,
    val title: String,
    val currentAccountId: String?,
)

@Composable
internal fun ImportPreviewSection(
    preview: ImportPreviewState,
    state: MoreUiState,
    viewModel: OmniFlowViewModel,
    modifier: Modifier = Modifier,
) {
    // 日期筛选只影响展示与入账口径：会话里始终存全量，改区间即时生效、无需重新解析。
    val dateFilter = state.importDateFilter
    val dateBounds = remember(preview) { preview.occurredDateBounds() }
    val scoped = remember(preview, dateFilter) {
        preview.copy(items = preview.itemsIn(dateFilter?.takeIf { it.enabled }?.let { exportRange(it.start, it.end) }))
    }
    val sourceGrouping = scoped.supportsSourceGrouping
    val mode = if (sourceGrouping) state.importGroupMode else ImportGroupMode.DATE
    val collapsed = rememberSaveable(preview.sessionId, saver = collapsedKeysSaver) { mutableStateOf(emptySet<String>()) }

    // 勾选/取消勾选当前筛选下的条目时临时固定在原地（置灰/恢复），避免条目突然消失导致误触；切换筛选 Tab 后自动清空。
    var pinnedIds by remember(preview.sessionId, state.importFilter) { mutableStateOf(emptySet<String>()) }
    var picker by remember { mutableStateOf<PickerTarget?>(null) }
    var accountPicker by remember { mutableStateOf<AccountPickerTarget?>(null) }
    var detailItemId by remember { mutableStateOf<String?>(null) }
    var showDateSheet by remember { mutableStateOf(false) }
    var ruleDraft by remember { mutableStateOf<RuleDraft?>(null) }

    val filterCounts = remember(scoped) {
        ImportFilter.entries.associateWith { filter -> scoped.items.count { filter.matches(it) } }
    }
    val groups = remember(scoped, mode, state.importFilter, pinnedIds) {
        scoped.groupsMatching(mode) { item ->
            state.importFilter.matches(item) || item.id in pinnedIds
        }
    }
    val editableScopedIds = remember(scoped.items) {
        scoped.items
            .filterNot { it.duplicateStatus == ImportDuplicateStatus.CONFIRMED }
            .mapTo(mutableSetOf()) { it.id }
    }
    val accountSummary = remember(scoped.items, state.accounts) {
        val activeItems = scoped.items.filterNot { it.isSkipped }.ifEmpty { scoped.items }
        val accountIds = activeItems.mapNotNull { it.accountId }.distinct()
        when {
            state.accounts.isEmpty() -> Triple("未创建账户", true, null)
            accountIds.isEmpty() -> Triple("选择账户", true, null)
            accountIds.size == 1 -> {
                val acc = state.accounts.firstOrNull { it.id == accountIds.single() }
                Triple(acc?.name ?: "选择账户", acc == null, acc?.id)
            }
            else -> Triple("多个账户 (${accountIds.size})", false, null)
        }
    }
    val canPickAccount = state.accounts.isNotEmpty() && editableScopedIds.isNotEmpty()
    val readOnly = state.importFilter == ImportFilter.EXISTING
    val allCollapsed = groups.isNotEmpty() && groups.all { it.key in collapsed.value }

    fun toggleSkipped(itemIds: Set<String>, skipped: Boolean) {
        if (state.importFilter in setOf(ImportFilter.IMPORTABLE, ImportFilter.PENDING, ImportFilter.SKIPPED)) {
            pinnedIds = pinnedIds + itemIds
        }
        viewModel.setImportSkipped(itemIds, skipped)
    }

    Column(modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
        ) {
            item(key = "summary") {
                ImportSummaryCard(
                    preview = scoped,
                    accountLabel = accountSummary.first,
                    accountMissing = accountSummary.second,
                    canPickAccount = canPickAccount,
                    dateFilter = dateFilter,
                    isImporting = state.isImporting,
                    onPickAccount = {
                        accountPicker = AccountPickerTarget(
                            itemIds = editableScopedIds,
                            title = "批量设置导入账户（${editableScopedIds.size} 笔）",
                            currentAccountId = accountSummary.third,
                        )
                    },
                    onOpenDateFilter = { showDateSheet = true },
                    onResuggest = viewModel::resuggestImport,
                )
            }

            item(key = "filters") {
                ImportFilterBar(
                    selected = state.importFilter,
                    counts = filterCounts,
                    onSelect = viewModel::setImportFilter,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            item(key = "toolbar") {
                ImportGroupToolbar(
                    mode = mode,
                    sourceGroupingAvailable = sourceGrouping,
                    allCollapsed = allCollapsed,
                    hasGroups = groups.isNotEmpty(),
                    onMode = viewModel::setImportGroupMode,
                    onToggleCollapseAll = {
                        collapsed.value = if (allCollapsed) {
                            emptySet()
                        } else {
                            groups.mapTo(mutableSetOf()) { it.key }
                        }
                    },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            if (groups.isEmpty()) {
                item(key = "empty") {
                    OmniEmptyState(
                        message = emptyMessage(state.importFilter),
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            }

            groups.forEach { group ->
                val isCollapsed = group.key in collapsed.value
                val groupItemIds = group.items.mapTo(mutableSetOf()) { it.id }
                val groupCounterparty = group.items
                    .mapNotNull { it.raw.counterparty?.trim()?.takeIf(String::isNotEmpty) }
                    .distinct()
                    .singleOrNull()
                val canCreateRule = !readOnly && (groupCounterparty != null || mode == ImportGroupMode.SOURCE)

                item(key = "spacer-${group.key}") {
                    Spacer(Modifier.height(12.dp))
                }

                item(key = "header-${group.key}") {
                    ImportGroupHeader(
                        group = group,
                        mode = mode,
                        categories = state.categories,
                        collapsed = isCollapsed,
                        readOnly = readOnly,
                        canCreateRule = canCreateRule,
                        canPickAccount = state.accounts.isNotEmpty(),
                        onToggleCollapse = {
                            collapsed.value = if (isCollapsed) {
                                collapsed.value - group.key
                            } else {
                                collapsed.value + group.key
                            }
                        },
                        onToggleGroupInclude = { include ->
                            toggleSkipped(groupItemIds, skipped = !include)
                        },
                        onPickCategory = {
                            val expenseIds = group.items
                                .filter { it.type == TransactionType.EXPENSE || it.type == null }
                                .mapTo(mutableSetOf()) { it.id }
                            val incomeIds = group.items
                                .filter { it.type == TransactionType.INCOME }
                                .mapTo(mutableSetOf()) { it.id }
                            val mixed = expenseIds.isNotEmpty() && incomeIds.isNotEmpty()
                            val defaultType = if (mixed) {
                                val hasPendingExpense = group.items.any {
                                    !it.isSkipped && it.id in expenseIds && it.categoryId == null
                                }
                                val hasPendingIncome = group.items.any {
                                    !it.isSkipped && it.id in incomeIds && it.categoryId == null
                                }
                                when {
                                    hasPendingExpense -> TransactionType.EXPENSE
                                    hasPendingIncome -> TransactionType.INCOME
                                    else -> TransactionType.EXPENSE
                                }
                            } else {
                                group.items.firstOrNull { !it.isSkipped }?.type
                                    ?: group.items.firstOrNull()?.type
                                    ?: TransactionType.EXPENSE
                            }
                            picker = PickerTarget(
                                itemIds = groupItemIds,
                                title = "整组「${group.label}」",
                                type = defaultType,
                                expenseItemIds = expenseIds.takeIf { mixed },
                                incomeItemIds = incomeIds.takeIf { mixed },
                            )
                        },
                        onPickAccount = {
                            val currentAccId = group.items.mapNotNull { it.accountId }.distinct().singleOrNull()
                            accountPicker = AccountPickerTarget(
                                itemIds = groupItemIds,
                                title = "整组「${group.label}」改账户",
                                currentAccountId = currentAccId,
                            )
                        },
                        onCreateRule = {
                            val keyword = groupCounterparty ?: group.label
                            val allSkipped = group.items.all(ImportPreviewItem::isSkipped)
                            val singleCategory = group.items
                                .filterNot(ImportPreviewItem::isSkipped)
                                .mapNotNull(ImportPreviewItem::categoryId)
                                .distinct()
                                .singleOrNull()
                            val actionType = if (allSkipped) {
                                RuleActionType.EXCLUDE
                            } else {
                                RuleActionType.SET_CATEGORY
                            }
                            ruleDraft = RuleDraft(
                                name = (if (allSkipped) "排除 $keyword" else "$keyword 自动归类").take(24),
                                conditionType = if (groupCounterparty != null) {
                                    RuleConditionType.COUNTERPARTY_CONTAINS
                                } else {
                                    RuleConditionType.NOTE_CONTAINS
                                },
                                conditionValue = keyword,
                                actionType = actionType,
                                actionValue = if (actionType == RuleActionType.SET_CATEGORY) {
                                    singleCategory.orEmpty()
                                } else {
                                    ""
                                },
                            )
                        },
                    )
                }

                if (!isCollapsed) {
                    itemsIndexed(group.items, key = { _, item -> item.id }) { index, item ->
                        ImportPreviewItemRow(
                            item = item,
                            categories = state.categories,
                            isLastInGroup = index == group.items.lastIndex,
                            readOnly = readOnly,
                            onPickCategory = {
                                picker = PickerTarget(
                                    itemIds = setOf(item.id),
                                    title = item.raw.counterparty ?: item.note ?: "这一笔",
                                    type = item.type ?: TransactionType.EXPENSE,
                                )
                            },
                            onOpenDetail = { detailItemId = item.id },
                            onToggleInclude = { include ->
                                toggleSkipped(setOf(item.id), skipped = !include)
                            },
                            modifier = Modifier.padding(top = OmniSpacingTokens.intraGroupSpacing),
                        )
                    }
                }
            }
        }

        ImportActionBar(
            preview = scoped,
            state = state,
            onJumpToPending = { viewModel.setImportFilter(ImportFilter.PENDING) },
            onCancel = viewModel::cancelImport,
            onCommit = viewModel::commitImport,
        )
    }

    picker?.let { target ->
        val selectedForInitialType = if (target.isMixedDirection) {
            val ids = if (target.type == TransactionType.EXPENSE) target.expenseItemIds else target.incomeItemIds
            scoped.items.firstOrNull { it.id in ids.orEmpty() }?.categoryId
        } else {
            scoped.items.firstOrNull { it.id in target.itemIds }?.categoryId
        }
        CategoryPickerSheet(
            title = target.title,
            categories = state.categories,
            selectedCategoryId = selectedForInitialType,
            initialType = target.type,
            expenseLabel = target.expenseItemIds?.let { "支出 (${it.size}笔)" } ?: "支出",
            incomeLabel = target.incomeItemIds?.let { "收入 (${it.size}笔)" } ?: "收入",
            helperNote = if (target.isMixedDirection) {
                "本组同时包含支出与收入，当前仅归类所选收支方向的明细，不会改写另一方向"
            } else {
                null
            },
            onDismiss = { picker = null },
            onSelected = { categoryId, type ->
                val targetIds = if (target.isMixedDirection) {
                    if (type == TransactionType.EXPENSE) target.expenseItemIds.orEmpty() else target.incomeItemIds.orEmpty()
                } else {
                    target.itemIds
                }
                if (targetIds.isNotEmpty()) {
                    viewModel.setImportCategory(targetIds, categoryId, type)
                }
                picker = null
            },
        )
    }

    accountPicker?.let { target ->
        AccountPickerSheet(
            title = target.title,
            accounts = state.accounts,
            selectedAccountId = target.currentAccountId,
            onDismiss = { accountPicker = null },
            onSelectAccount = { account ->
                viewModel.setImportAccount(target.itemIds, account.id)
                accountPicker = null
            },
        )
    }

    detailItemId?.let { id ->
        val currentItem = scoped.items.firstOrNull { it.id == id }
        if (currentItem != null) {
            ImportItemDetailSheet(
                item = currentItem,
                categories = state.categories,
                accounts = state.accounts,
                onDismiss = { detailItemId = null },
                onSave = { type, categoryId, accountId, note, isExcluded, isSkipped ->
                    if (isSkipped != currentItem.isSkipped &&
                        state.importFilter in setOf(ImportFilter.IMPORTABLE, ImportFilter.PENDING, ImportFilter.SKIPPED)
                    ) {
                        pinnedIds = pinnedIds + currentItem.id
                    }
                    viewModel.editImportItem(
                        itemId = currentItem.id,
                        type = type,
                        categoryId = categoryId,
                        accountId = accountId,
                        isSkipped = isSkipped,
                        note = note,
                        isExcluded = isExcluded,
                    )
                },
                onCreateRule = { draft -> ruleDraft = draft },
            )
        } else {
            detailItemId = null
        }
    }

    if (showDateSheet && dateFilter != null) {
        ImportDateFilterSheet(
            filter = dateFilter,
            bounds = dateBounds,
            onDismiss = { showDateSheet = false },
            onApply = viewModel::setImportDateFilter,
        )
    }

    ruleDraft?.let { draft ->
        RuleEditSheet(
            rule = null,
            initialDraft = draft,
            state = state,
            onDismiss = { ruleDraft = null },
            onDelete = null,
            onSave = { name, condition, conditionValue, action, actionValue, priority ->
                pinnedIds = emptySet()
                viewModel.saveRuleFromImportPreview(
                    ledgerId = preview.ledgerId,
                    name = name,
                    conditionType = condition,
                    conditionValue = conditionValue,
                    actionType = action,
                    actionValue = actionValue,
                    priority = priority,
                )
            },
        )
    }
}

private val collapsedKeysSaver = androidx.compose.runtime.saveable.Saver<
    androidx.compose.runtime.MutableState<Set<String>>,
    List<String>,
    >(
    save = { it.value.toList() },
    restore = { mutableStateOf(it.toSet()) },
)
