package com.omniflow.android.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.categoryBadgeColors
import com.omniflow.android.ui.designsystem.tokens.getCategoryIcon
import com.omniflow.core.domain.model.TransactionSource
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.transactionDateTimeText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionRecordDetailSheet(
    state: TransactionRecordDetailUiState,
    onDismiss: () -> Unit,
    onEdit: (String) -> Unit,
    onDelete: () -> Unit,
) {
    var confirmDelete by remember(state.transaction?.id) { mutableStateOf(false) }
    OmniSheetScaffold(
        title = "明细详情",
        onDismiss = onDismiss,
        trailingAction = if (state.transaction != null) {
            {
                IconButton(onClick = { confirmDelete = true }, enabled = !state.isDeleting) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "删除明细", tint = MaterialTheme.colorScheme.error)
                }
            }
        } else null,
    ) {
        when {
            state.isLoading -> Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            state.transaction != null -> {
                val transaction = state.transaction
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = OmniShapeTokens.card,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val catColors = categoryBadgeColors(state.categoryIconKey)
                            Surface(
                                modifier = Modifier.size(64.dp),
                                shape = CircleShape,
                                color = catColors.container,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = getCategoryIcon(state.categoryIconKey),
                                        contentDescription = null,
                                        modifier = Modifier.size(34.dp),
                                        tint = catColors.content,
                                    )
                                }
                            }
                            Text(state.categoryDisplayName, style = OmniText.titleRow)
                            Text(
                                when (transaction.type) {
                                    TransactionType.EXPENSE -> "-${transaction.amount.asPlainAmount()}"
                                    TransactionType.INCOME -> "+${transaction.amount.asPlainAmount()}"
                                    TransactionType.TRANSFER -> transaction.amount.asPlainAmount()
                                },
                                style = OmniText.amountHero,
                                color = amountColor(transaction.type),
                            )
                        }
                    }

                    DetailSection {
                        DetailRow(Icons.Default.Payments, "金额", transaction.amount.asRmb())
                        DetailRow(
                            Icons.Default.SwapHoriz,
                            "类型",
                            when (transaction.type) {
                                TransactionType.EXPENSE -> "支出"
                                TransactionType.INCOME -> "收入"
                                TransactionType.TRANSFER -> "转账"
                            },
                        )
                        if (transaction.type == TransactionType.TRANSFER) {
                            DetailRow(Icons.Default.AccountBalanceWallet, "转出账户", state.accountName)
                            DetailRow(Icons.Default.AccountBalanceWallet, "转入账户", state.targetAccountName ?: "未设置")
                        } else {
                            DetailRow(Icons.AutoMirrored.Filled.Label, "一级分类", state.primaryCategoryName)
                            DetailRow(Icons.AutoMirrored.Filled.Label, "二级分类", state.secondaryCategoryName ?: "未设置")
                            DetailRow(Icons.Default.AccountBalanceWallet, "账户", state.accountName)
                        }
                        DetailRow(
                            Icons.Default.CalendarMonth,
                            "日期",
                            transaction.occurredAt.transactionDateTimeText(),
                            maxLines = 1,
                        )
                        DetailRow(Icons.AutoMirrored.Filled.MenuBook, "账本", state.ledgerName)
                        DetailRow(Icons.AutoMirrored.Filled.Label, "标签", state.tagNames.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: "未设置")
                        DetailRow(Icons.AutoMirrored.Filled.Notes, "备注", transaction.note?.takeIf(String::isNotBlank) ?: "未设置")
                        transaction.source?.let { DetailRow(Icons.Default.SyncAlt, "来源", it.displayName()) }
                        DetailRow(Icons.Default.Block, "统计", if (transaction.isExcluded) "不计入统计" else "计入统计")
                    }

                    state.error?.let { error -> Text(error, color = MaterialTheme.colorScheme.error) }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { confirmDelete = true },
                            modifier = Modifier.weight(1f).height(52.dp),
                            enabled = !state.isDeleting,
                            shape = OmniShapeTokens.button,
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isDeleting) "删除中" else "删除", color = MaterialTheme.colorScheme.error)
                        }
                        Button(
                            onClick = { onEdit(transaction.id) },
                            modifier = Modifier.weight(2f).height(52.dp),
                            enabled = !state.isDeleting,
                            shape = OmniShapeTokens.button,
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("编辑")
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
            else -> {
                OmniEmptyState(message = state.error ?: "无法读取这条明细")
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除这条明细？") },
            text = { Text("删除后将无法恢复。") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun DetailSection(content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) { content() }
    }
}

@Composable
private fun DetailRow(icon: ImageVector, label: String, value: String, maxLines: Int = 2) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Text(label, modifier = Modifier.width(72.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
            fontWeight = FontWeight.Medium,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun TransactionSource.displayName(): String = when (this) {
    TransactionSource.MANUAL -> "手动记账"
    TransactionSource.ALIPAY -> "支付宝"
    TransactionSource.WECHAT -> "微信"
    TransactionSource.JD -> "京东"
    TransactionSource.MEITUAN -> "美团"
    TransactionSource.CCB -> "建设银行"
    TransactionSource.BOC -> "中国银行"
    TransactionSource.CMB -> "招商银行"
}
