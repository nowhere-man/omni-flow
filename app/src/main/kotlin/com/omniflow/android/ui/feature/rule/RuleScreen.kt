package com.omniflow.android.ui.feature.rule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.LedgerPickerBar
import com.omniflow.android.ui.MoreUiState
import com.omniflow.android.ui.OmniFlowViewModel
import com.omniflow.android.ui.ReorderableColumn
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.core.domain.model.Rule

/**
 * 规则管理页：账本切换 + 可拖拽排序的规则卡片列表 + 直观选择器新建/编辑。
 */
@Composable
fun RuleScreen(
    state: MoreUiState,
    viewModel: OmniFlowViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var editing by remember { mutableStateOf<Rule?>(null) }
    var showEditSheet by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Rule?>(null) }

    val ledgerId = state.selectedLedgerId ?: state.ledgers.firstOrNull()?.id
    val orderedRules = state.rules.sortedBy(Rule::priority)

    OmniSubPageScaffold(
        title = "规则管理",
        onBack = onBack,
        modifier = modifier,
        actions = {
            if (orderedRules.isNotEmpty() && ledgerId != null) {
                Surface(
                    onClick = {
                        editing = null
                        showEditSheet = true
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "新建规则",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LedgerPickerBar(
                ledgers = state.ledgers,
                selectedId = ledgerId,
                contentPadding = PaddingValues(0.dp),
            ) {
                viewModel.selectMoreLedger(it)
            }

            if (orderedRules.isEmpty()) {
                OmniEmptyState(
                    status = "暂无自动规则",
                    value = "",
                    actionLabel = "新建规则",
                    onAction = {
                        editing = null
                        showEditSheet = true
                    },
                    modifier = Modifier.weight(1f),
                )
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    ReorderableColumn(
                        items = orderedRules,
                        key = Rule::id,
                        rowHeight = 76.dp,
                        spacing = 10.dp,
                        onReordered = { reordered -> viewModel.reorderRules(reordered.map(Rule::id)) },
                    ) { rule, dragging ->
                        RuleSentenceCard(
                            rule = rule,
                            categories = state.categories,
                            dragging = dragging,
                            onEdit = {
                                editing = rule
                                showEditSheet = true
                            },
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }

    if (showEditSheet && ledgerId != null) {
        RuleEditSheet(
            rule = editing,
            state = state,
            onDismiss = {
                showEditSheet = false
                editing = null
            },
            onDelete = editing?.let { rule ->
                { confirmDelete = rule }
            },
            onSave = { name, condition, conditionValue, action, actionValue, priority ->
                viewModel.saveRule(
                    editing?.id,
                    ledgerId,
                    name,
                    condition,
                    conditionValue,
                    action,
                    actionValue,
                    priority,
                )
            },
        )
    }

    confirmDelete?.let { rule ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("删除规则") },
            text = { Text("确定要删除规则「${rule.name}」吗？已完成的交易记录不会受到影响。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteRule(rule.id)
                        confirmDelete = null
                        if (editing?.id == rule.id) {
                            showEditSheet = false
                            editing = null
                        }
                    },
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) {
                    Text("取消")
                }
            },
        )
    }
}
