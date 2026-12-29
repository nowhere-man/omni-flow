package com.omniflow.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.feature.account.AccountPickerSheet
import com.omniflow.android.ui.feature.rule.RuleDraft
import com.omniflow.android.ui.feature.rule.RuleEditSheet
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.ImportCategoryOrigin
import com.omniflow.core.domain.model.ImportGroupMode
import com.omniflow.core.domain.model.ImportItemBucket
import com.omniflow.core.domain.model.ImportItemGroup
import com.omniflow.core.domain.model.ImportPreviewItem
import com.omniflow.core.domain.model.ImportPreviewState
import com.omniflow.core.domain.model.RuleActionType
import com.omniflow.core.domain.model.RuleConditionType
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.bucket
import com.omniflow.core.domain.model.dateOrNull
import com.omniflow.core.domain.model.groupsMatching
import com.omniflow.core.domain.model.itemsIn
import com.omniflow.core.domain.model.occurredDateBounds
import com.omniflow.core.domain.model.supportsSourceGrouping
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** 顶部筛选分桶；「待导入」与底部「确认入账 N 笔」口径完全一致。 */
enum class ImportFilter(val label: String) {
    IMPORTABLE("待导入"),
    PENDING("待分类"),
    AI_SUGGESTED("AI 建议"),
    SUSPECTED("疑似重复"),
    SKIPPED("已跳过"),
    NEUTRAL("不计收支"),
    EXISTING("已存在"),
    ;

    fun matches(item: ImportPreviewItem): Boolean = when (this) {
        IMPORTABLE -> !item.isSkipped
        PENDING -> item.requiresTypeSelection || item.requiresCategorySelection
        AI_SUGGESTED -> !item.isSkipped && item.categoryOrigin == ImportCategoryOrigin.AI
        SUSPECTED -> item.bucket() == ImportItemBucket.SUSPECTED_DUPLICATE
        SKIPPED -> item.bucket() == ImportItemBucket.SKIPPED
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
    val exitSelectionAfter: Boolean = false,
) {
    val isMixedDirection: Boolean
        get() = !expenseItemIds.isNullOrEmpty() && !incomeItemIds.isNullOrEmpty()
}

private data class AccountPickerTarget(
    val itemIds: Set<String>,
    val title: String,
    val currentAccountId: String?,
    val exitSelectionAfter: Boolean = false,
)

private data class GroupActionTarget(
    val group: ImportItemGroup,
    val counterparty: String?,
    val canCreateRule: Boolean,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ImportPreviewSection(
    preview: ImportPreviewState,
    state: MoreUiState,
    viewModel: OmniFlowViewModel,
    modifier: Modifier = Modifier,
    selectionMode: Boolean = false,
    onSelectionModeChange: (Boolean) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    // 日期筛选只影响展示与入账口径：会话里始终存全量，改区间即时生效、无需重新解析。
    val dateFilter = state.importDateFilter
    val dateBounds = remember(preview) { preview.occurredDateBounds() }
    val scoped = remember(preview, dateFilter) {
        preview.copy(items = preview.itemsIn(dateFilter?.takeIf { it.enabled }?.let { exportRange(it.start, it.end) }))
    }
    val sourceGrouping = scoped.supportsSourceGrouping
    val mode = if (sourceGrouping) state.importGroupMode else ImportGroupMode.DATE
    val collapsed = rememberSaveable(preview.sessionId, saver = collapsedKeysSaver) { mutableStateOf(emptySet<String>()) }

    // 编辑/跳过当前筛选下的条目时临时固定在原地（置灰或就地更新），避免列表跳动引发误触；切换筛选 Tab 后自动清空。
    var pinnedIds by remember(preview.sessionId, state.importFilter) { mutableStateOf(emptySet<String>()) }
    var selectedIds by remember(preview.sessionId, state.importFilter) { mutableStateOf(emptySet<String>()) }
    var picker by remember { mutableStateOf<PickerTarget?>(null) }
    var accountPicker by remember { mutableStateOf<AccountPickerTarget?>(null) }
    var groupActionTarget by remember { mutableStateOf<GroupActionTarget?>(null) }
    var detailItemId by remember { mutableStateOf<String?>(null) }
    var showDateSheet by remember { mutableStateOf(false) }
    var ruleDraft by remember { mutableStateOf<RuleDraft?>(null) }

    LaunchedEffect(selectionMode) {
        if (!selectionMode) {
            selectedIds = emptySet()
        }
    }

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
            .filterNot(ImportPreviewItem::isImportLocked)
            .mapTo(mutableSetOf()) { it.id }
    }
    val missingAccountIds = remember(scoped.items) {
        scoped.items
            .filter { it.requiresAccountSelection && !it.isImportLocked }
            .mapTo(mutableSetOf()) { it.id }
    }
    val visibleEditableIds = remember(groups) {
        groups.asSequence()
            .flatMap { it.items.asSequence() }
            .filterNot(ImportPreviewItem::isImportLocked)
            .mapTo(mutableSetOf()) { it.id }
    }
    val effectiveRoles = remember(state.accountRoles, state.accounts) {
        AccountAggregator.resolveEffectiveRoles(
            roles = state.accountRoles.ifEmpty { AccountRole.DefaultRoles },
            referencedRoleIds = state.accounts.mapTo(mutableSetOf()) { it.ownerRole },
        )
    }
    val scopedAccounts = remember(state.accounts, preview.ownerRoleId) {
        preview.ownerRoleId?.let { roleId -> state.accounts.filter { it.ownerRole == roleId } } ?: state.accounts
    }
    val ownerRoleName = remember(preview.ownerRoleId, effectiveRoles) {
        preview.ownerRoleId?.let { AccountRole.displayNameFor(it, effectiveRoles) }
    }
    val accountSummary = remember(scoped.items, state.accounts, scopedAccounts) {
        val activeItems = scoped.items.filterNot { it.isSkipped }.ifEmpty { scoped.items }
        val accountIds = activeItems.mapNotNull { it.accountId }.distinct()
        when {
            scopedAccounts.isEmpty() -> Triple("未创建账户", true, null)
            accountIds.isEmpty() -> Triple("选择账户", true, null)
            scoped.missingAccountCount > 0 -> Triple("含 ${scoped.missingAccountCount} 笔未设", true, null)
            accountIds.size == 1 -> {
                val acc = state.accounts.firstOrNull { it.id == accountIds.single() }
                Triple(acc?.name ?: "选择账户", acc == null, acc?.id)
            }
            else -> Triple("多个账户 (${accountIds.size})", false, null)
        }
    }
    val canPickAccount = scopedAccounts.isNotEmpty() && editableScopedIds.isNotEmpty()
    val readOnly = state.importFilter == ImportFilter.EXISTING
    val effectiveSelectionMode = selectionMode && !readOnly
    val allCollapsed = groups.isNotEmpty() && groups.all { it.key in collapsed.value }

    fun pinIfVolatileFilter(itemIds: Set<String>) {
        if (state.importFilter in setOf(
                ImportFilter.IMPORTABLE,
                ImportFilter.PENDING,
                ImportFilter.AI_SUGGESTED,
                ImportFilter.SKIPPED,
                ImportFilter.NEUTRAL,
            )
        ) {
            pinnedIds = pinnedIds + itemIds
        }
    }

    fun toggleSkipped(itemIds: Set<String>, skipped: Boolean) {
        pinIfVolatileFilter(itemIds)
        viewModel.setImportSkipped(itemIds, skipped)
    }

    fun openBatchCategoryPicker(
        items: List<ImportPreviewItem>,
        title: String,
        exitSelectionAfter: Boolean = false,
    ) {
        val editableItems = items.filterNot(ImportPreviewItem::isImportLocked)
        if (editableItems.isEmpty()) return
        val itemIds = editableItems.mapTo(mutableSetOf()) { it.id }
        val expenseIds = editableItems
            .filter { it.type == TransactionType.EXPENSE || it.type == null }
            .mapTo(mutableSetOf()) { it.id }
        val incomeIds = editableItems
            .filter { it.type == TransactionType.INCOME }
            .mapTo(mutableSetOf()) { it.id }
        val mixed = expenseIds.isNotEmpty() && incomeIds.isNotEmpty()
        val defaultType = if (mixed) {
            val hasPendingExpense = editableItems.any { !it.isSkipped && it.id in expenseIds && it.categoryId == null }
            val hasPendingIncome = editableItems.any { !it.isSkipped && it.id in incomeIds && it.categoryId == null }
            when {
                hasPendingExpense -> TransactionType.EXPENSE
                hasPendingIncome -> TransactionType.INCOME
                else -> TransactionType.EXPENSE
            }
        } else {
            editableItems.firstOrNull { !it.isSkipped }?.type
                ?: editableItems.firstOrNull()?.type
                ?: TransactionType.EXPENSE
        }
        picker = PickerTarget(
            itemIds = itemIds,
            title = title,
            type = defaultType,
            expenseItemIds = expenseIds.takeIf { mixed },
            incomeItemIds = incomeIds.takeIf { mixed },
            exitSelectionAfter = exitSelectionAfter,
        )
    }

    fun openRuleDraftForGroup(group: ImportItemGroup, counterparty: String?) {
        val keyword = counterparty ?: group.label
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
            conditionType = if (counterparty != null) {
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
    }

    fun jumpToFilter(targetFilter: ImportFilter) {
        if (selectionMode) onSelectionModeChange(false)
        collapsed.value = emptySet()
        viewModel.setImportFilter(targetFilter)
        scope.launch {
            listState.animateScrollToItem(index = 1)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 预览页内重新运行 AI 分类时，顶部置顶实时进度条，绝不被滚出屏幕
            AnimatedVisibility(
                visible = state.isResuggestingAi,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                ImportAiResuggestBanner(
                    modifier = Modifier.padding(
                        horizontal = OmniSpacingTokens.pageHorizontal,
                        vertical = 6.dp,
                    ),
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 120.dp),
            ) {
                item(key = "summary") {
                    ImportSummaryCard(
                        preview = scoped,
                        accountLabel = accountSummary.first,
                        accountMissing = accountSummary.second,
                        canPickAccount = canPickAccount,
                        ownerRoleName = ownerRoleName,
                        dateFilter = dateFilter,
                        updateAccountBalances = state.importUpdateAccountBalances,
                        isBusy = state.isImporting || state.isResuggestingAi,
                        onPickAccount = {
                            accountPicker = AccountPickerTarget(
                                itemIds = editableScopedIds,
                                title = "批量设置入账账户（${editableScopedIds.size} 笔）",
                                currentAccountId = accountSummary.third,
                            )
                        },
                        onOpenDateFilter = { showDateSheet = true },
                        onToggleUpdateAccountBalances = viewModel::setImportUpdateAccountBalances,
                        onReviewAi = { jumpToFilter(ImportFilter.AI_SUGGESTED) },
                        onResuggest = viewModel::resuggestImport,
                    )
                }

                stickyHeader(key = "sticky-controls") {
                    ImportStickyControlBar(
                        selected = state.importFilter,
                        counts = filterCounts,
                        mode = mode,
                        sourceGroupingAvailable = sourceGrouping,
                        allCollapsed = allCollapsed,
                        hasGroups = groups.isNotEmpty(),
                        groupCount = groups.size,
                        onSelectFilter = { filter ->
                            if (selectionMode && filter == ImportFilter.EXISTING) {
                                onSelectionModeChange(false)
                            }
                            viewModel.setImportFilter(filter)
                        },
                        onMode = viewModel::setImportGroupMode,
                        onToggleCollapseAll = {
                            collapsed.value = if (allCollapsed) {
                                emptySet()
                            } else {
                                groups.mapTo(mutableSetOf()) { it.key }
                            }
                        },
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
                    val groupEditableIds = group.items
                        .filterNot(ImportPreviewItem::isImportLocked)
                        .mapTo(mutableSetOf()) { it.id }
                    val groupCounterparty = group.items
                        .mapNotNull { it.raw.counterparty?.trim()?.takeIf(String::isNotEmpty) }
                        .distinct()
                        .singleOrNull()
                    val canCreateRule = !readOnly && (groupCounterparty != null || mode == ImportGroupMode.SOURCE)

                    item(key = "spacer-${group.key}") {
                        Spacer(Modifier.height(12.dp))
                    }

                    item(key = "header-${group.key}") {
                        val selectedInGroup = if (effectiveSelectionMode) {
                            groupEditableIds.count { it in selectedIds }
                        } else {
                            0
                        }
                        ImportGroupHeader(
                            group = group,
                            mode = mode,
                            categories = state.categories,
                            collapsed = isCollapsed,
                            readOnly = readOnly,
                            selectionMode = effectiveSelectionMode,
                            selectedCountInGroup = selectedInGroup,
                            selectableCountInGroup = groupEditableIds.size,
                            onToggleCollapse = {
                                collapsed.value = if (isCollapsed) {
                                    collapsed.value - group.key
                                } else {
                                    collapsed.value + group.key
                                }
                            },
                            onToggleGroupSelect = {
                                selectedIds = if (selectedInGroup == groupEditableIds.size) {
                                    selectedIds - groupEditableIds
                                } else {
                                    selectedIds + groupEditableIds
                                }
                            },
                            onPickCategory = {
                                openBatchCategoryPicker(
                                    items = group.items,
                                    title = "整组「${group.label}」",
                                )
                            },
                            onOpenGroupActions = {
                                groupActionTarget = GroupActionTarget(
                                    group = group,
                                    counterparty = groupCounterparty,
                                    canCreateRule = canCreateRule,
                                )
                            },
                        )
                    }

                    if (!isCollapsed) {
                        itemsIndexed(group.items, key = { _, item -> item.id }) { index, item ->
                            val isItemEditable = !readOnly && !item.isImportLocked
                            ImportPreviewItemRow(
                                item = item,
                                categories = state.categories,
                                isLastInGroup = index == group.items.lastIndex,
                                readOnly = !isItemEditable,
                                selectionMode = effectiveSelectionMode,
                                isSelected = item.id in selectedIds,
                                onToggleSelect = {
                                    if (isItemEditable) {
                                        selectedIds = if (item.id in selectedIds) {
                                            selectedIds - item.id
                                        } else {
                                            selectedIds + item.id
                                        }
                                    }
                                },
                                onStartSelection = {
                                    if (isItemEditable) {
                                        onSelectionModeChange(true)
                                        selectedIds = selectedIds + item.id
                                    }
                                },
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
        }

        // 底部 M3 Expressive 悬浮操作底座（普通状态感知 CTA / 多选批量工具条）
        val selectedItems = remember(scoped.items, selectedIds) {
            if (selectedIds.isEmpty()) emptyList() else scoped.items.filter { it.id in selectedIds }
        }
        ImportFloatingDock(
            preview = scoped,
            state = state,
            selectionMode = effectiveSelectionMode,
            selectedCount = selectedIds.size,
            allVisibleSelected = visibleEditableIds.isNotEmpty() && visibleEditableIds.all { it in selectedIds },
            allSelectedSkipped = selectedItems.isNotEmpty() && selectedItems.all(ImportPreviewItem::isSkipped),
            canPickAccount = canPickAccount,
            onToggleSelectAllVisible = {
                selectedIds = if (visibleEditableIds.all { it in selectedIds }) {
                    emptySet()
                } else {
                    visibleEditableIds
                }
            },
            onExitSelection = { onSelectionModeChange(false) },
            onBatchCategory = {
                openBatchCategoryPicker(
                    items = selectedItems,
                    title = "批量设置分类（${selectedItems.size} 笔）",
                    exitSelectionAfter = true,
                )
            },
            onBatchAccount = {
                if (selectedIds.isNotEmpty()) {
                    val currentAccId = selectedItems.mapNotNull { it.accountId }.distinct().singleOrNull()
                    accountPicker = AccountPickerTarget(
                        itemIds = selectedIds,
                        title = "批量改账户（${selectedIds.size} 笔）",
                        currentAccountId = currentAccId,
                        exitSelectionAfter = true,
                    )
                }
            },
            onBatchToggleSkip = {
                if (selectedIds.isNotEmpty()) {
                    val shouldRestore = selectedItems.all(ImportPreviewItem::isSkipped)
                    toggleSkipped(selectedIds, skipped = !shouldRestore)
                    onSelectionModeChange(false)
                }
            },
            onFixMissingAccount = {
                val targetIds = missingAccountIds.ifEmpty { editableScopedIds }
                if (targetIds.isNotEmpty()) {
                    accountPicker = AccountPickerTarget(
                        itemIds = targetIds,
                        title = "为 ${targetIds.size} 笔明细选择入账账户",
                        currentAccountId = null,
                    )
                }
            },
            onJumpToPending = { jumpToFilter(ImportFilter.PENDING) },
            onJumpToSkipped = { jumpToFilter(ImportFilter.SKIPPED) },
            onCommit = viewModel::commitImport,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    groupActionTarget?.let { target ->
        val groupItemIds = target.group.items
            .filterNot(ImportPreviewItem::isImportLocked)
            .mapTo(mutableSetOf()) { it.id }
        val groupLabel = if (mode == ImportGroupMode.DATE) {
            target.group.dateOrNull()?.displayName() ?: target.group.label
        } else {
            target.group.label
        }
        ImportGroupActionSheet(
            group = target.group,
            displayLabel = groupLabel,
            categories = state.categories,
            canPickAccount = scopedAccounts.isNotEmpty() && groupItemIds.isNotEmpty(),
            canCreateRule = target.canCreateRule,
            ruleKeywordPreview = target.counterparty ?: target.group.label,
            onDismiss = { groupActionTarget = null },
            onPickCategory = {
                groupActionTarget = null
                openBatchCategoryPicker(
                    items = target.group.items,
                    title = "整组「$groupLabel」",
                )
            },
            onPickAccount = {
                groupActionTarget = null
                val currentAccId = target.group.items.mapNotNull { it.accountId }.distinct().singleOrNull()
                accountPicker = AccountPickerTarget(
                    itemIds = groupItemIds,
                    title = "整组「$groupLabel」改账户",
                    currentAccountId = currentAccId,
                )
            },
            onToggleGroupInclude = { include ->
                groupActionTarget = null
                toggleSkipped(groupItemIds, skipped = !include)
            },
            onCreateRule = {
                groupActionTarget = null
                openRuleDraftForGroup(target.group, target.counterparty)
            },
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
            header = {
                if (target.isMixedDirection) {
                    androidx.compose.material3.Surface(
                        shape = com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens.medium,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        androidx.compose.material3.Text(
                            text = "本组同时包含支出与收入，当前仅归类所选收支方向的明细，不会改写另一方向",
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            },
            onDismiss = { picker = null },
            onSelected = { categoryId, type ->
                val targetIds = if (target.isMixedDirection) {
                    if (type == TransactionType.EXPENSE) target.expenseItemIds.orEmpty() else target.incomeItemIds.orEmpty()
                } else {
                    target.itemIds
                }
                if (targetIds.isNotEmpty()) {
                    pinIfVolatileFilter(targetIds)
                    viewModel.setImportCategory(targetIds, categoryId, type)
                }
                if (target.exitSelectionAfter) {
                    onSelectionModeChange(false)
                }
                picker = null
            },
        )
    }

    accountPicker?.let { target ->
        AccountPickerSheet(
            title = target.title,
            accounts = scopedAccounts,
            selectedAccountId = target.currentAccountId,
            roles = effectiveRoles,
            onDismiss = { accountPicker = null },
            onSelectAccount = { account ->
                viewModel.setImportAccount(target.itemIds, account.id)
                if (target.exitSelectionAfter) {
                    onSelectionModeChange(false)
                }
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
                accounts = scopedAccounts,
                roles = effectiveRoles,
                onDismiss = { detailItemId = null },
                onSave = { type, categoryId, accountId, note, isExcluded, isSkipped ->
                    if (isSkipped != currentItem.isSkipped || categoryId != currentItem.categoryId) {
                        pinIfVolatileFilter(setOf(currentItem.id))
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
