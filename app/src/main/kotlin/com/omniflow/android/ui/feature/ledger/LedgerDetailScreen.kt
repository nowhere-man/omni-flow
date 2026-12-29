@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.omniflow.android.ui.feature.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.SummaryCardRow
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.android.ui.feature.home.TransactionDayGroupItem
import com.omniflow.android.ui.readableContentWidth
import com.omniflow.core.domain.model.LedgerId
import com.omniflow.core.domain.model.TransactionDetailDisplayMode

@Composable
internal fun LedgerDetailScreen(
    ledgerId: LedgerId,
    viewModel: LedgerViewModel,
    onBack: () -> Unit,
    onFilter: () -> Unit,
    onOpenTransaction: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    DisposableEffect(ledgerId) {
        viewModel.loadLedgerDetail(ledgerId)
        onDispose { viewModel.closeLedgerDetail() }
    }

    val state by viewModel.detailState.collectAsState()
    val ledger = state.ledger
    var editing by remember(ledgerId) { mutableStateOf(false) }
    if (editing && ledger != null) {
        LedgerSheet(
            ledger = ledger,
            isDefault = state.isDefault,
            onDismiss = { editing = false },
            onSave = { name, cover, draft ->
                viewModel.saveLedger(ledger, name, cover, draft)
                editing = false
            },
            onSetDefault = {
                viewModel.setDefaultLedger(ledgerId)
                editing = false
            },
        )
    }

    OmniSubPageScaffold(
        title = ledger?.name ?: "账本明细",
        onBack = onBack,
        actions = {
            if (ledger != null) {
                OmniLedgerBadge(ledger.coverKey, ledgerId = ledger.id)
                IconButton(onClick = { editing = true }) { Icon(Icons.Default.Edit, "编辑账本") }
                IconButton(onClick = onFilter) { Icon(Icons.Default.Search, "搜索账本流水") }
            }
        },
        modifier = modifier,
    ) {
        when {
            state.isLoading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LoadingIndicator()
                }
            }
            ledger == null -> {
                OmniEmptyState(
                    message = state.error ?: "未找到账本信息",
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .readableContentWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item { Spacer(Modifier.height(4.dp)) }

                    item {
                        SummaryCardRow(
                            expense = state.overview.totalExpense,
                            income = state.overview.totalIncome,
                        )
                    }

                    if (state.groups.isEmpty()) {
                        item {
                            OmniEmptyState(
                                message = "该账本暂无交易记录",
                            )
                        }
                    } else {
                        items(state.groups, key = { it.date.toString() }) { group ->
                            TransactionDayGroupItem(
                                group = group,
                                displayMode = TransactionDetailDisplayMode.LIST,
                                selectionState = null,
                                onEdit = onOpenTransaction,
                            )
                        }
                    }

                    item { Spacer(Modifier.height(32.dp)) }
                }
            }
        }
    }
}
