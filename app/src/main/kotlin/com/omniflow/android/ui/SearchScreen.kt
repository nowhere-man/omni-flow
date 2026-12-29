@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.omniflow.android.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniMetric
import com.omniflow.android.ui.designsystem.components.segmentedItemShape
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.designsystem.tokens.expenseColor
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.android.ui.feature.batch.BatchActionBar
import com.omniflow.android.ui.feature.batch.BatchCallbacks
import com.omniflow.android.ui.feature.batch.rememberBatchSelectionState
import com.omniflow.android.ui.feature.search.SearchFilterPanel
import com.omniflow.android.ui.feature.search.SearchUiState
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.TransactionType
import kotlinx.coroutines.launch
import kotlinx.datetime.toLocalDateTime

private val FieldHeight = 48.dp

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

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    fun search() {
        focusManager.clearFocus()
        filtersExpanded = false
        onSearch()
        scope.launch { listState.scrollToItem(0) }
    }
    LaunchedEffect(state.error) {
        if (state.error != null) filtersExpanded = true
    }
    LaunchedEffect(state.result) {
        if (state.result != null) filtersExpanded = false
    }
    val query = state.query
    val filters = buildList<Pair<String, () -> Unit>> {
        (query.scope as? LedgerScope.Single)?.let { ledger ->
            state.ledgers.find { it.id == ledger.ledgerId }?.let { add(it.name to { onScope(LedgerScope.All) }) }
        }
        if (query.keyword.isNotBlank()) add(query.keyword to { onKeyword("") })
        query.type?.let { add(it.label to { onType(null) }) }
        state.accounts.find { it.id == query.accountId }?.let { add(it.name to { onAccount(null) }) }
        if (query.primaryCategoryText.isNotBlank()) {
            add(query.secondaryCategoryText.ifBlank { query.primaryCategoryText } to { onCategorySelected(null, null) })
        }
        query.tagNames.forEach { tag -> add("#$tag" to { onTagToggle(tag) }) }
        if (query.noteText.isNotBlank()) add(query.noteText to { onNoteText("") })
        if (state.minimumAmountText.isNotBlank() || state.maximumAmountText.isNotBlank()) {
            add("¥${state.minimumAmountText} – ${state.maximumAmountText}" to { onAmount("", "") })
        }
        query.dateRange?.let { add(it.detailLabel() to { onDateRange(null) }) }
    }
    Column(modifier.readableContentWidth().fillMaxHeight().imePadding()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item { KeywordField(query.keyword, onKeyword, ::search) }
            stickyHeader {
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalButton(onClick = { filtersExpanded = !filtersExpanded }) {
                        Text(if (filtersExpanded) "收起筛选" else "筛选 (${filters.size})")
                        Icon(if (filtersExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                    }
                    if (!filtersExpanded) {
                        filters.forEach { (label, clear) ->
                            InputChip(
                                selected = true,
                                onClick = {
                                    clear()
                                    if (filters.size > 1) {
                                        search()
                                    } else {
                                        filtersExpanded = true
                                    }
                                },
                                label = { Text(label, Modifier.widthIn(max = 200.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                trailingIcon = { Icon(Icons.Default.Close, "清除", Modifier.size(16.dp)) },
                            )
                        }
                    }
                }
            }
            if (filtersExpanded) {
                item {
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
            }
            item {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { onClear(); filtersExpanded = true },
                        enabled = hasInput || state.result != null,
                        modifier = Modifier.weight(1f).height(FieldHeight),
                    ) { Text("清除") }
                    Button(onClick = ::search, enabled = hasInput, modifier = Modifier.weight(1f).height(FieldHeight)) {
                        Text("搜索")
                    }
                }
            }
            state.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
            if (state.isLoading) {
                item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { LoadingIndicator() } }
            } else if (state.error == null && state.result == null) {
                item { OmniEmptyState(message = "开始搜索", icon = Icons.Default.Search) }
            }
            state.result?.let { result ->
                item { SearchSummary(result.items.size, result.summary.incomeTotal, result.summary.expenseTotal) }
                if (result.items.isEmpty()) item { OmniEmptyState(message = "没有符合条件的交易") }
                val groups = result.items.groupBy { it.transaction.occurredAt.toLocalDateTime(AppTimeZone).date }
                groups.forEach { (date, entries) ->
                    item { Text(date.toString(), Modifier.padding(vertical = 8.dp), style = OmniTypographyTokens.caption) }
                    itemsIndexed(entries, key = { _, entry -> entry.transaction.id }) { index, entry ->
                        val transaction = entry.transaction
                        TransactionItem(
                            transaction, onEditTransaction,
                            selection = selectionState,
                            modifier = Modifier.padding(bottom = OmniSpacingTokens.intraGroupSpacing),
                            shape = segmentedItemShape(index, entries.lastIndex),
                            subtitle = listOfNotNull(
                                transaction.note?.takeIf(String::isNotBlank),
                                entry.tags.takeIf { it.isNotEmpty() }?.joinToString(" ") { "#${it.name}" },
                                transaction.accountName,
                            ).joinToString(" · "),
                        )
                    }
                }
            }
        }
        BatchActionBar(
            selection = selectionState,
            transactions = { state.result?.items.orEmpty().map { it.transaction } },
            accounts = state.accounts,
            ledgers = state.ledgers,
            callbacks = batchCallbacks,
            roles = state.accountRoles,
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
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text("关键词、分类、账户或标签", style = OmniTypographyTokens.bodyRow, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValue,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) { inner() } },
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
                    modifier = Modifier.size(48.dp),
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
internal fun SearchSummary(count: Int, income: Money, expense: Money) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = OmniShapeTokens.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OmniMetric("笔数", count.grouped(), Modifier.weight(1f))
                OmniMetric("收入", income.asPlainAmount(), Modifier.weight(1f), incomeColor())
                OmniMetric("支出", expense.asPlainAmount(), Modifier.weight(1f), expenseColor())
            }
            IncomeExpenseBar(expense, income)
        }
    }
}
