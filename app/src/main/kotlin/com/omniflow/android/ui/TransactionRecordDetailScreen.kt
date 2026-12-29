@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.omniflow.android.ui

import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniConfirmSheet
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.core.domain.model.TransactionSource
import com.omniflow.core.domain.model.transactionDateTimeText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionRecordDetailSheet(
    state: TransactionRecordDetailUiState,
    onDismiss: () -> Unit,
    onEdit: ((String) -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onOpenLinked: ((String) -> Unit)? = null,
) {
    var confirmDelete by remember(state.transaction?.id) { mutableStateOf(false) }
    OmniSheetScaffold(
        title = "明细详情",
        onDismiss = onDismiss,
        onSave = state.transaction?.let { transaction -> onEdit?.let { edit -> { edit(transaction.id) } } },
        saveText = "编辑",
        saveEnabled = !state.isDeleting,
        cancelText = "关闭",
        trailingAction = if (state.transaction != null && onDelete != null) {
            {
                IconButton(onClick = { confirmDelete = true }, enabled = !state.isDeleting) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "删除明细", tint = MaterialTheme.colorScheme.error)
                }
            }
        } else null,
    ) {
        when {
            state.isLoading -> Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                LoadingIndicator()
            }
            state.transaction != null -> {
                val transaction = state.transaction
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = OmniShapeTokens.card,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CategoryIcon(state.categoryIconKey, size = 64)
                            if (transaction.isExcluded) {
                                val reason = transaction.importInfo?.exclusion
                                val label = when {
                                    reason?.ruleName != null -> "规则 · ${reason.ruleName}"
                                    reason != null -> reason.label()
                                    transaction.importInfo != null || transaction.source == null ||
                                        transaction.source == TransactionSource.MANUAL -> "手动"
                                    else -> null
                                }
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                                    Text(listOfNotNull("不计入统计", label).joinToString(" · "), Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            Text(state.categoryDisplayName, style = OmniTypographyTokens.titleRow)
                            AmountText(
                                amount = transaction.amount,
                                type = transaction.type,
                                style = OmniTypographyTokens.amountHero,
                            )
                        }
                    }

                    DetailSection {
                        DetailRow(Icons.Default.AccountBalanceWallet, "账户", state.accountName)
                        DetailRow(
                            Icons.Default.CalendarMonth,
                            "日期",
                            transaction.occurredAt.transactionDateTimeText(),
                            maxLines = 1,
                        )
                        DetailRow(Icons.AutoMirrored.Filled.MenuBook, "账本", state.ledgerName)
                        if (state.tagNames.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                state.tagNames.forEach { tag ->
                                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                                        Text(tag, Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                                    }
                                }
                            }
                        }
                        transaction.note?.takeIf(String::isNotBlank)?.let {
                            DetailRow(Icons.AutoMirrored.Filled.Notes, "备注", it, maxLines = Int.MAX_VALUE)
                        }
                        val linked = transaction.importInfo?.exclusion?.linkedId
                        if (linked != null && onOpenLinked != null) {
                            TextButton(onClick = { onOpenLinked(linked) }) { Text("查看关联交易") }
                        }
                        transaction.source?.let { DetailRow(Icons.Default.SyncAlt, "来源", it.displayName()) }
                    }

                    state.error?.let { error -> Text(error, color = MaterialTheme.colorScheme.error) }

                }
            }
            else -> {
                OmniEmptyState(message = state.error ?: "无法读取这条明细")
            }
        }
    }

    if (confirmDelete && onDelete != null) {
        OmniConfirmSheet(
            title = "删除这条明细？",
            message = "删除后将无法恢复。",
            onDismiss = { confirmDelete = false },
            onConfirm = { confirmDelete = false; onDelete() },
        )
    }
}

@Composable
private fun DetailSection(content: @Composable () -> Unit) {
    Surface(shape = OmniShapeTokens.card, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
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

internal fun TransactionSource.displayName(): String = when (this) {
    TransactionSource.MANUAL -> "手动记账"
    TransactionSource.ALIPAY -> "支付宝"
    TransactionSource.WECHAT -> "微信"
    TransactionSource.JD -> "京东"
    TransactionSource.MEITUAN -> "美团"
    TransactionSource.CCB -> "建设银行"
    TransactionSource.BOC -> "中国银行"
    TransactionSource.CMB -> "招商银行"
}

/** 每个详情页只持有自身的请求和删除目标，离开页面后由组合协程取消。 */
internal class TransactionDetailState(private val id: String) {
    var state by mutableStateOf(TransactionRecordDetailUiState(isLoading = true))
        private set

    suspend fun load(fetch: suspend (String) -> TransactionRecordDetailUiState) {
        val result = fetch(id)
        currentCoroutineContext().ensureActive()
        state = if (result.transaction == null || result.transaction.id == id) result
            else TransactionRecordDetailUiState(error = "交易已变更")
    }

    suspend fun delete(remove: suspend (String) -> Result<Unit>, onDeleted: () -> Unit) {
        if (state.isDeleting || state.transaction?.id != id) return
        state = state.copy(isDeleting = true, error = null)
        val result = remove(id)
        currentCoroutineContext().ensureActive()
        result.onSuccess { onDeleted() }.onFailure {
            state = state.copy(isDeleting = false, error = it.message ?: "删除失败")
        }
    }
}

@Composable
internal fun LinkedTransactionSheet(id: String, viewModel: OmniFlowViewModel, onDismiss: () -> Unit) {
    val detail = remember(id) { TransactionDetailState(id) }
    LaunchedEffect(detail) { detail.load(viewModel::loadTransactionDetail) }
    TransactionRecordDetailSheet(state = detail.state, onDismiss = onDismiss)
}
