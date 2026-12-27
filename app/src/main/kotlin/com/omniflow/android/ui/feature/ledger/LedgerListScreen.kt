package com.omniflow.android.ui.feature.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.core.domain.model.Ledger
import com.omniflow.core.domain.model.LedgerId

/**
 * 账本管理页：2 列 3:4 账本封面卡片网格。
 * 点击封面进入该账本明细；点击右下角编辑按钮修改账本信息与封面。
 */
@Composable
internal fun LedgerListScreen(
    viewModel: LedgerViewModel,
    onOpenLedger: (LedgerId) -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val state by viewModel.listState.collectAsState()

    var showNewSheet by remember { mutableStateOf(false) }
    var editingLedger by remember { mutableStateOf<Ledger?>(null) }
    var deletingLedger by remember { mutableStateOf<Ledger?>(null) }

    val activeLedgers = remember(state.ledgers) { state.ledgers.filter { it.deletedAt == null } }
    val archivedLedgers = remember(state.ledgers) { state.ledgers.filter { it.deletedAt != null } }

    OmniSubPageScaffold(
        title = "账本管理",
        onBack = onBack,
        modifier = modifier,
    ) {
        if (state.ledgers.isEmpty()) {
            OmniEmptyState(
                status = "暂无账本",
                value = "",
                actionLabel = "新建账本",
                onAction = { showNewSheet = true },
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = OmniSpacingTokens.pageHorizontal),
            ) {
                Spacer(Modifier.height(OmniSpacingTokens.mediumSmall))

                val gridItems: List<Ledger?> = activeLedgers + listOf<Ledger?>(null)
                gridItems.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val left = rowItems[0]
                        Box(modifier = Modifier.weight(1f)) {
                            if (left != null) {
                                LedgerCard(
                                    ledger = left,
                                    isDefault = state.defaultLedgerId == left.id,
                                    onClick = { onOpenLedger(left.id) },
                                    onEditClick = { editingLedger = left },
                                )
                            } else {
                                NewLedgerCard(onClick = { showNewSheet = true })
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            if (rowItems.size > 1) {
                                val right = rowItems[1]
                                if (right != null) {
                                    LedgerCard(
                                        ledger = right,
                                        isDefault = state.defaultLedgerId == right.id,
                                        onClick = { onOpenLedger(right.id) },
                                        onEditClick = { editingLedger = right },
                                    )
                                } else {
                                    NewLedgerCard(onClick = { showNewSheet = true })
                                }
                            } else {
                                Spacer(Modifier.fillMaxWidth())
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                }

                if (archivedLedgers.isNotEmpty()) {
                    Spacer(Modifier.height(OmniSpacingTokens.medium))
                    Text(
                        text = "已归档账本",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    Spacer(Modifier.height(OmniSpacingTokens.small))

                    archivedLedgers.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val left = rowItems[0]
                            Box(modifier = Modifier.weight(1f)) {
                                LedgerCard(
                                    ledger = left,
                                    isDefault = false,
                                    isArchived = true,
                                    onClick = { onOpenLedger(left.id) },
                                    onEditClick = { editingLedger = left },
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                if (rowItems.size > 1) {
                                    val right = rowItems[1]
                                    LedgerCard(
                                        ledger = right,
                                        isDefault = false,
                                        isArchived = true,
                                        onClick = { onOpenLedger(right.id) },
                                        onEditClick = { editingLedger = right },
                                    )
                                } else {
                                    Spacer(Modifier.fillMaxWidth())
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }

                Spacer(Modifier.height(OmniSpacingTokens.xxl))
            }
        }
    }

    if (showNewSheet) {
        LedgerSheet(
            ledger = null,
            onDismiss = { showNewSheet = false },
            onSave = { name, cover ->
                viewModel.createLedger(name, cover)
                showNewSheet = false
            },
        )
    }

    editingLedger?.let { ledger ->
        LedgerSheet(
            ledger = ledger,
            isDefault = state.defaultLedgerId == ledger.id,
            onDismiss = { editingLedger = null },
            onSave = { name, cover ->
                viewModel.updateLedger(ledger.id, name, cover)
                editingLedger = null
            },
            onSetDefault = {
                viewModel.setDefaultLedger(ledger.id)
                editingLedger = null
            },
            onDelete = {
                deletingLedger = ledger
                editingLedger = null
            },
        )
    }

    deletingLedger?.let { ledger ->
        ConfirmDeleteLedgerDialog(
            ledger = ledger,
            onDismiss = { deletingLedger = null },
            onConfirm = {
                deleteLedgerCoverFile(context, ledger.coverKey)
                viewModel.deleteLedger(ledger.id)
                deletingLedger = null
            },
        )
    }
}
