package com.omniflow.android.ui.feature.category

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.LedgerScopePill
import com.omniflow.android.ui.MoreUiState
import com.omniflow.android.ui.OmniFlowViewModel
import com.omniflow.android.ui.designsystem.components.OmniChoice
import com.omniflow.android.ui.designsystem.components.OmniChoiceRow
import com.omniflow.android.ui.designsystem.components.OmniDashedAddCard
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.android.ui.designsystem.tokens.expenseColor
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.android.ui.label
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.TransactionType

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryScreen(
    state: MoreUiState,
    viewModel: OmniFlowViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenCategory: (String) -> Unit = {},
) {
    var editing by remember { mutableStateOf<Category?>(null) }
    var newParentId by remember { mutableStateOf<String?>(null) }
    var showNew by remember { mutableStateOf(false) }
    var type by remember { mutableStateOf(TransactionType.EXPENSE) }
    var expandedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val primaries = remember(state.categories, type) {
        state.categories.filter { it.parentId == null && it.type == type }
    }

    OmniSubPageScaffold(
        title = "分类管理",
        actions = {
            IconButton(
                onClick = { newParentId = null; showNew = true },
                enabled = state.selectedLedgerId != null,
            ) { Icon(Icons.Default.Add, "新建分类") }
        },
        onBack = onBack,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            LedgerScopePill(state.ledgers, state.selectedLedgerId) {
                viewModel.selectMoreLedger(it)
            }

            // Segmented switch for Expense / Income with semantic tint
            OmniChoiceRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                OmniChoice(
                    selected = type == TransactionType.EXPENSE,
                    onClick = { type = TransactionType.EXPENSE },
                    index = 0, count = 2,
                    accent = expenseColor(),
                ) {
                    Text("支出分类")
                }
                OmniChoice(
                    selected = type == TransactionType.INCOME,
                    onClick = { type = TransactionType.INCOME },
                    index = 1, count = 2,
                    accent = incomeColor(),
                ) {
                    Text("收入分类")
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                state.error?.let { err ->
                    item {
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                if (primaries.isEmpty()) {
                    item {
                        OmniEmptyState(
                            message = "暂无${type.label}分类",
                            subtitle = "点击下方按钮创建第一个一级分类",
                            actionLabel = "新建${type.label}分类",
                            onAction = {
                                newParentId = null
                                showNew = true
                            },
                            modifier = Modifier.padding(top = 32.dp),
                        )
                    }
                } else {
                    items(primaries, key = { it.id }) { primary ->
                        val children = state.categories.filter { it.parentId == primary.id }
                        val isExpanded = primary.id in expandedIds

                        PrimaryCategoryTreeCard(
                            primary = primary,
                            children = children,
                            expanded = isExpanded,
                            onToggle = {
                                expandedIds = if (isExpanded) expandedIds - primary.id else expandedIds + primary.id
                            },
                            onOpen = { onOpenCategory(primary.id) },
                            onEdit = { editing = primary },
                            onEditChild = { editing = it },
                            onAddChild = {
                                newParentId = primary.id
                                showNew = true
                            },
                        )
                    }

                    item(key = "dashed_add_primary") {
                        OmniDashedAddCard(
                            label = "新建${type.label}分类",
                            onClick = {
                                newParentId = null
                                showNew = true
                            },
                        )
                    }
                }
            }
        }
    }

    val ledgerId = state.selectedLedgerId
    if ((showNew || editing != null) && ledgerId != null) {
        CategoryEditSheet(
            category = editing,
            presetParentId = newParentId,
            presetType = type,
            onDismiss = {
                showNew = false
                editing = null
                newParentId = null
            },
            onDelete = { id ->
                viewModel.deleteCategory(id)
                editing = null
            },
            onSave = { parent, name, icon, catType ->
                viewModel.saveCategory(editing?.id, ledgerId, parent, name, icon, catType)
                showNew = false
                editing = null
                newParentId = null
            },
        )
    }
}
