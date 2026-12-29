@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.omniflow.android.ui

import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import androidx.compose.material3.LoadingIndicator
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.feature.batch.BatchActionBar
import com.omniflow.android.ui.feature.batch.BatchCallbacks
import com.omniflow.android.ui.feature.batch.rememberBatchSelectionState
import com.omniflow.android.ui.feature.search.SearchFilterPanel
import com.omniflow.android.ui.feature.search.SearchUiState
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.hourMinuteText

private val FieldHeight = 44.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SearchScreen(
    state: SearchUiState,
    onKeyword: (String) -> Unit,
    onScope: (LedgerScope) -> Unit,
    onType: (TransactionType?) -> Unit,
    onCategorySelected: (Category?, Category?) -> Unit,
    onTagToggle: (String) -> Unit,
    onNoteText: (String) -> Unit,
    onAccount: (String?) -> Unit,
    onAmount: (String, String) -> Unit,
    onDateRange: (DateRange?) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    onEditTransaction: (String) -> Unit,
    batchCallbacks: BatchCallbacks,
    modifier: Modifier = Modifier,
) {
    var filtersExpanded by rememberSaveable { mutableStateOf(true) }
    val focusManager = LocalFocusManager.current
    val hasInput = state.query.hasFilters ||
        state.minimumAmountText.isNotBlank() ||
        state.maximumAmountText.isNotBlank()

    val selectionState = key(state.query) {
        rememberBatchSelectionState(state.result.takeUnless { state.isLoading }) { result ->
            result.items.mapTo(mutableSetOf()) { it.transaction.id }
        }
    }

    Box(modifier.readableContentWidth().fillMaxHeight()) {
        Column(Modifier.fillMaxHeight()) {
            Column(
                Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Spacer(Modifier.height(8.dp))
                KeywordField(state.query.keyword, onKeyword, onSearch = {
                    focusManager.clearFocus()
                    onSearch()
                })
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { filtersExpanded = !filtersExpanded },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (filtersExpanded) "收起筛选" else "展开筛选",
                        style = OmniTypographyTokens.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(
                        if (filtersExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (filtersExpanded) {
                    SearchFilterPanel(
                        state = state,
                        onScope = onScope,
                        onType = onType,
                        onCategorySelected = onCategorySelected,
                        onTagToggle = onTagToggle,
                        onNoteText = onNoteText,
                        onAccount = onAccount,
                        onAmount = onAmount,
                        onDateRange = onDateRange,
                    )
                }
                // 两个动作永远露在外面：收起筛选之后也要能改关键词再搜一次
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onClear,
                        enabled = hasInput || state.result != null,
                        modifier = Modifier.weight(1f).height(FieldHeight),
                        shape = OmniShapeTokens.outlinedButton,
                    ) { Text("清除") }
                    Button(
                        onClick = { focusManager.clearFocus(); onSearch() },
                        enabled = hasInput,
                        modifier = Modifier.weight(1f).height(FieldHeight),
                        shape = OmniShapeTokens.filledButton,
                    ) { Text("搜索") }
                }
            }
            LazyColumn(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { Spacer(Modifier.height(2.dp)) }
                state.error?.let { error ->
                    item { Text(error, color = MaterialTheme.colorScheme.error, style = OmniTypographyTokens.caption) }
                }
                if (state.isLoading) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            LoadingIndicator()
                        }
                    }
                }
                if (!state.isLoading && state.error == null && state.result == null) {
                    item {
                        OmniEmptyState(
                            message = "开始搜索",
                            icon = Icons.Default.Search,
                        )
                    }
                }
                state.result?.let { result ->
                    item { SearchSummary(result.items.size, result.summary.incomeTotal, result.summary.expenseTotal) }
                    if (result.items.isEmpty()) {
                        item {
                            OmniEmptyState(
                                message = "没有符合条件的交易",
                            )
                        }
                    }
                    items(result.items, key = { it.transaction.id }) { item ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        if (selectionState.isActive) {
                                            selectionState.toggle(item.transaction.id)
                                        } else {
                                            onEditTransaction(item.transaction.id)
                                        }
                                    },
                                    onLongClick = {
                                        selectionState.startSelection(item.transaction.id)
                                    },
                                ),
                            shape = OmniShapeTokens.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (selectionState.isActive) {
                                    Checkbox(
                                        checked = selectionState.isSelected(item.transaction.id),
                                        onCheckedChange = { selectionState.toggle(item.transaction.id) },
                                        modifier = Modifier.padding(start = 12.dp),
                                    )
                                }
                                Box(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    TransactionRow(
                                        iconKey = item.transaction.categoryIconKey,
                                        title = item.transaction.categoryDisplayName,
                                        subtitle = listOfNotNull(
                                            item.transaction.note?.takeIf(String::isNotBlank),
                                            item.tags.takeIf { it.isNotEmpty() }?.joinToString(" ") { "#${it.name}" },
                                            item.transaction.accountName,
                                        ).joinToString(" · "),
                                        amount = item.transaction.amount,
                                        type = item.transaction.type,
                                        timeText = item.transaction.occurredAt.hourMinuteText(),
                                        dimmed = item.transaction.isExcluded,
                                    )
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(88.dp)) }
            }
        }

        BatchActionBar(
            selection = selectionState,
            accounts = state.accounts,
            categories = state.categories,
            ledgers = state.ledgers,
            callbacks = batchCallbacks,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun KeywordField(value: String, onValue: (String) -> Unit, onSearch: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = OmniShapeTokens.searchBar,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Search, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.size(10.dp))
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text("关键词、分类、账户或标签", style = OmniTypographyTokens.bodyRow, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValue,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = OmniTypographyTokens.bodyRow.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onSearch() }),
                )
            }
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = { onValue("") },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "清除关键词",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchSummary(count: Int, income: Money, expense: Money) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = OmniShapeTokens.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${count.grouped()} 笔", Modifier.weight(1f), style = OmniTypographyTokens.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("收 ${income.asPlainAmount()}", style = OmniTypographyTokens.caption, color = incomeColor())
            Spacer(Modifier.size(12.dp))
            Text("支 ${expense.asPlainAmount()}", style = OmniTypographyTokens.caption, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
