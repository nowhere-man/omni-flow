package com.omniflow.android.ui.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.CategoryIcon
import com.omniflow.android.ui.CategoryPickerSheet
import com.omniflow.android.ui.TagPickerSheet
import com.omniflow.android.ui.designsystem.components.OmniChoice
import com.omniflow.android.ui.designsystem.components.OmniChoiceRow
import com.omniflow.android.ui.designsystem.components.OmniDateRangeDialog
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.detailLabel
import com.omniflow.android.ui.feature.account.AccountIconBadge
import com.omniflow.android.ui.feature.account.AccountPickerSheet
import com.omniflow.android.ui.feature.ledger.LedgerCoverPickerSheet
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.TransactionType

private val FieldHeight = 48.dp
private val SearchTypeOptions = listOf(null, TransactionType.EXPENSE, TransactionType.INCOME)

@Composable
fun SearchFilterPanel(
    state: SearchUiState,
    onScope: (LedgerScope) -> Unit,
    onType: (TransactionType?) -> Unit,
    onCategorySelected: (primary: Category?, secondary: Category?) -> Unit,
    onTagToggle: (String) -> Unit,
    onNoteText: (String) -> Unit,
    onAccount: (String?) -> Unit,
    onAmount: (String, String) -> Unit,
    onDateRange: (DateRange?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedCategory = remember(state.categories, state.query) {
        state.categories.findSelection(
            state.query.categoryType ?: state.query.type, state.query.primaryCategoryText, state.query.secondaryCategoryText,
            state.query.primaryCategoryId, state.query.secondaryCategoryId,
        )
    }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showTagPicker by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = OmniShapeTokens.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OmniChoiceRow(Modifier.fillMaxWidth()) {
                SearchTypeOptions.forEachIndexed { index, opt ->
                    OmniChoice(
                        selected = state.query.type == opt,
                        onClick = { onType(opt) },
                        index = index, count = SearchTypeOptions.size,
                        label = {
                            Text(
                                when (opt) {
                                    null -> "全部"
                                    TransactionType.EXPENSE -> "支出"
                                    TransactionType.INCOME -> "收入"
                                },
                                maxLines = 1,
                            )
                        },
                    )
                }
            }

            // 账本与账户
            var showLedgerPicker by remember { mutableStateOf(false) }
            var showAccountPicker by remember { mutableStateOf(false) }
            val ledgerLabel = when (val scope = state.query.scope) {
                LedgerScope.All -> "所有账本"
                is LedgerScope.Single -> state.ledgers.firstOrNull { it.id == scope.ledgerId }?.name ?: "账本"
            }
            val selectedAccount = state.accounts.firstOrNull { it.id == state.query.accountId }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = { showLedgerPicker = true },
                    modifier = Modifier.weight(1f).height(FieldHeight),
                    shape = OmniShapeTokens.textField,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            ledgerLabel,
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(Icons.Default.ExpandMore, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Surface(
                    onClick = { showAccountPicker = true },
                    modifier = Modifier.weight(1f).height(FieldHeight),
                    shape = OmniShapeTokens.textField,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (selectedAccount != null) {
                            AccountIconBadge(account = selectedAccount, size = 18.dp)
                        }
                        Text(
                            selectedAccount?.name ?: "所有账户",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(Icons.Default.ExpandMore, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (showLedgerPicker) {
                LedgerCoverPickerSheet(
                    ledgers = state.ledgers,
                    selectedLedgerId = (state.query.scope as? LedgerScope.Single)?.ledgerId,
                    isAllSelected = state.query.scope is LedgerScope.All,
                    onSelectAll = { onScope(LedgerScope.All) },
                    onSelectLedger = { onScope(LedgerScope.Single(it.id)) },
                    onDismiss = { showLedgerPicker = false },
                )
            }
            if (showAccountPicker) {
                AccountPickerSheet(
                    accounts = state.accounts,
                    selectedAccountId = state.query.accountId,
                    roles = state.accountRoles,
                    isAllSelected = state.query.accountId == null,
                    onSelectAll = { onAccount(null) },
                    onSelectAccount = { onAccount(it.id) },
                    onDismiss = { showAccountPicker = false },
                )
            }

            // 级联分类选择器
            val categoryLabel = when {
                state.query.primaryCategoryText.isBlank() -> "所有分类"
                state.query.secondaryCategoryText.isBlank() -> state.query.primaryCategoryText
                else -> "${state.query.primaryCategoryText} - ${state.query.secondaryCategoryText}"
            }
            val hasSelectedCategory = state.query.primaryCategoryText.isNotBlank()
            val categoryIconKey = selectedCategory?.iconKey

            Surface(
                onClick = { showCategoryPicker = true },
                modifier = Modifier.fillMaxWidth().height(FieldHeight),
                shape = OmniShapeTokens.textField,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (categoryIconKey != null) {
                        CategoryIcon(categoryIconKey, size = 32)
                        Spacer(Modifier.width(8.dp))
                    } else {
                        Icon(
                            imageVector = Icons.Default.Category,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = categoryLabel,
                        modifier = Modifier.weight(1f),
                        style = OmniTypographyTokens.bodyRow,
                        color = if (hasSelectedCategory) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (hasSelectedCategory) {
                        IconButton(
                            onClick = { onCategorySelected(null, null) },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "清除分类",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 标签选择器
            if (state.tags.isNotEmpty()) {
                val selectedTags = state.tags
                    .map { it.name }
                    .filter { name ->
                        name in state.query.tagNames ||
                            (state.query.tagText.isNotBlank() && name == state.query.tagText)
                    }
                val hasSelectedTags = selectedTags.isNotEmpty()
                val tagLabel = if (hasSelectedTags) {
                    selectedTags.joinToString("、") { "#$it" }
                } else {
                    "所有标签"
                }

                Surface(
                    onClick = { showTagPicker = true },
                    modifier = Modifier.fillMaxWidth().height(FieldHeight),
                    shape = OmniShapeTokens.textField,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Label,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (hasSelectedTags) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tagLabel,
                            modifier = Modifier.weight(1f),
                            style = OmniTypographyTokens.bodyRow,
                            color = if (hasSelectedTags) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (hasSelectedTags) {
                            IconButton(
                                onClick = { selectedTags.forEach(onTagToggle) },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "清除标签",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Default.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 备注
            FilterField("备注", state.query.noteText, onNoteText, Modifier.fillMaxWidth())

            // 最低与最高金额
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterField("最低金额", state.minimumAmountText, { onAmount(it, state.maximumAmountText) }, Modifier.weight(1f), KeyboardType.Decimal)
                FilterField("最高金额", state.maximumAmountText, { onAmount(state.minimumAmountText, it) }, Modifier.weight(1f), KeyboardType.Decimal)
            }

            // 日期范围
            DateFilterRow(state.query.dateRange, onDateRange)
        }
    }

    if (showCategoryPicker) {
        CategoryPickerSheet(
            title = "选择分类",
            categories = state.categories,
            initialType = state.query.type ?: state.query.categoryType ?: selectedCategory?.type ?: TransactionType.EXPENSE,
            directions = state.query.type?.let { listOf(it) } ?: TransactionType.entries,
            selectedCategoryId = selectedCategory?.id,
            onDismiss = { showCategoryPicker = false },
            onClear = { onCategorySelected(null, null) },
            onSelected = { id, _ ->
                val category = state.categories.first { it.id == id }
                val parent = state.categories.find { it.id == category.parentId }
                onCategorySelected(parent ?: category, category.takeIf { parent != null })
            },
        )
    }

    if (showTagPicker) {
        TagPickerSheet(
            tags = state.tags,
            isSelected = { it.name in state.query.tagNames || it.name == state.query.tagText },
            onToggleTag = { onTagToggle(it.name) },
            onDismiss = { showTagPicker = false },
        )
    }
}

@Composable
fun FilterField(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    Surface(
        modifier = modifier.height(FieldHeight),
        shape = OmniShapeTokens.textField,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(label, style = OmniTypographyTokens.bodyRow, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValue,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = OmniTypographyTokens.bodyRow.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                )
            }
        }
    }
}

@Composable
private fun DateFilterRow(range: DateRange?, onRange: (DateRange?) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FilledTonalButton(onClick = { picking = true }, modifier = Modifier.weight(1f)) {
            Text(range?.detailLabel() ?: "日期范围")
        }
        if (range != null) {
            IconButton(onClick = { onRange(null) }) { Icon(Icons.Default.Clear, "清除日期") }
        }
    }
    if (picking) OmniDateRangeDialog(range, onRange, { picking = false })
}

internal fun List<Category>.findSelection(
    type: TransactionType?,
    primary: String,
    secondary: String,
    primaryId: String?,
    secondaryId: String?,
): Category? {
    val parents = filter { it.parentId == null && (type == null || it.type == type) &&
        if (primaryId != null) it.id == primaryId else it.name == primary }
    if (secondary.isBlank() && secondaryId == null) return parents.firstOrNull()
    return firstOrNull { child ->
        parents.any { it.id == child.parentId } &&
            if (secondaryId != null) child.id == secondaryId else child.name == secondary
    } ?: parents.firstOrNull()
}
