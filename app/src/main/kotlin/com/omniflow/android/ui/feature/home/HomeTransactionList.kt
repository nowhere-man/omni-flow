package com.omniflow.android.ui.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.TransactionItem
import com.omniflow.android.ui.asCompactRmb
import com.omniflow.android.ui.designsystem.components.segmentedItemShape
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.designsystem.tokens.expenseColor
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.android.ui.displayName
import com.omniflow.android.ui.feature.batch.BatchSelectionState
import com.omniflow.core.domain.model.DayTransactionGroup
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.TransactionDetailDisplayMode
import com.omniflow.core.domain.model.TransactionListItem
import kotlinx.coroutines.launch

@Composable
fun TransactionDayGroupItem(
    group: DayTransactionGroup,
    displayMode: TransactionDetailDisplayMode,
    selectionState: BatchSelectionState?,
    onEdit: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSwipeEdit: ((String) -> Unit)? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(group.date.displayName(), style = OmniTypographyTokens.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                Modifier.weight(1f).padding(start = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                if (group.incomeTotal != Money.Zero) {
                    Text("收 ${group.incomeTotal.asCompactRmb()}", color = incomeColor(), style = OmniTypographyTokens.caption)
                }
                if (group.expenseTotal != Money.Zero) {
                    Text("支 ${group.expenseTotal.asCompactRmb()}", color = expenseColor(), style = OmniTypographyTokens.caption)
                }
            }
        }
        TransactionItems(group.items, displayMode, onEdit, selectionState = selectionState, onSwipeEdit = onSwipeEdit)
    }
}

@Composable
fun TransactionItems(
    items: List<TransactionListItem>,
    displayMode: TransactionDetailDisplayMode,
    onEdit: (String) -> Unit,
    modifier: Modifier = Modifier,
    selectionState: BatchSelectionState? = null,
    onSwipeEdit: ((String) -> Unit)? = null,
) {
    val tiles = displayMode == TransactionDetailDisplayMode.CARD
    val columns = if (tiles) 2 else 1
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (tiles) 8.dp else OmniSpacingTokens.intraGroupSpacing)) {
        items.chunked(columns).forEachIndexed { index, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { item ->
                    key(item.id) {
                        val shape = if (tiles) OmniShapeTokens.medium else segmentedItemShape(index, items.lastIndex)
                        if (onSwipeEdit != null && !tiles) {
                            val swipe = rememberSwipeToDismissBoxState()
                            val scope = rememberCoroutineScope()
                            SwipeToDismissBox(
                                state = swipe,
                                modifier = Modifier.weight(1f),
                                enableDismissFromStartToEnd = false,
                                gesturesEnabled = selectionState?.isActive != true,
                                onDismiss = {
                                    scope.launch { swipe.reset() }
                                    onSwipeEdit(item.id)
                                },
                                backgroundContent = {
                                    Box(
                                        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer, shape)
                                            .padding(end = 16.dp),
                                        contentAlignment = Alignment.CenterEnd,
                                    ) {
                                        Icon(Icons.Default.Edit, "编辑", tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                    }
                                },
                            ) {
                                TransactionItem(item, onEdit, selection = selectionState, tile = tiles, shape = shape)
                            }
                        } else {
                            TransactionItem(item, onEdit, Modifier.weight(1f), selectionState, tiles, shape = shape)
                        }
                    }
                }
                if (row.size < columns) Spacer(Modifier.weight(1f))
            }
        }
    }
}
