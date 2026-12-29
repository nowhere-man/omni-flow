package com.omniflow.android.ui.feature.batch

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.CategoryPickerSheet
import com.omniflow.android.ui.designsystem.components.OmniConfirmSheet
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.feature.account.AccountPickerSheet
import com.omniflow.android.ui.feature.ledger.LedgerCoverPickerSheet
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.Ledger
import com.omniflow.core.domain.model.TransactionListItem
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.categoryTargets
import kotlinx.coroutines.flow.Flow

internal class BatchCallbacks(
    val categories: (String) -> Flow<Result<List<Category>>>,
    val delete: (List<String>) -> Unit,
    val changeCategory: (List<String>, String) -> Unit,
    val changeAccount: (List<String>, String) -> Unit,
    val changeLedger: (List<String>, String) -> Unit,
)

@Composable
internal fun BatchActionBar(
    selection: BatchSelectionState,
    transactions: () -> List<TransactionListItem>,
    accounts: List<Account>,
    ledgers: List<Ledger>,
    callbacks: BatchCallbacks,
    modifier: Modifier = Modifier,
    roles: List<com.omniflow.core.domain.model.AccountRole> = emptyList(),
) {
    BackHandler(enabled = selection.isActive) { selection.clear() }
    val dismiss = { selection.dialog = null }
    val selectedCount = selection.count

    AnimatedVisibility(
        visible = selection.isActive,
        modifier = modifier.fillMaxWidth().background(
            Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background)),
        ),
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            shape = OmniShapeTokens.extraLarge,
            shadowElevation = 8.dp,
            tonalElevation = 3.dp,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "已选 $selectedCount 笔",
                        style = OmniTypographyTokens.bodyRow,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = selection::toggleAll,
                        shape = OmniShapeTokens.textButton,
                    ) {
                        Text(if (selection.isAllSelected) "取消全选" else "全选")
                    }
                    IconButton(onClick = selection::clear, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "退出多选",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    BatchDialog.entries.forEach { action ->
                        val (icon, label) = when (action) {
                            BatchDialog.CATEGORY -> Icons.Default.Category to "改分类"
                            BatchDialog.ACCOUNT -> Icons.Default.AccountBalanceWallet to "改账户"
                            BatchDialog.LEDGER -> Icons.AutoMirrored.Filled.MenuBook to "改账本"
                            BatchDialog.DELETE -> Icons.Default.DeleteOutline to "删除"
                        }
                        val colors = MaterialTheme.colorScheme
                        FilledTonalButton(
                            onClick = { selection.dialog = action },
                            enabled = selectedCount > 0,
                            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                            contentPadding = PaddingValues(vertical = 6.dp),
                            colors = if (action == BatchDialog.DELETE) ButtonDefaults.filledTonalButtonColors(
                                containerColor = colors.errorContainer,
                                contentColor = colors.onErrorContainer,
                            ) else ButtonDefaults.filledTonalButtonColors(),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(icon, null, Modifier.size(20.dp))
                                Text(label, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    when (selection.dialog) {
        BatchDialog.DELETE -> OmniConfirmSheet(
            title = "批量删除账目",
            message = "确定要删除选中的 $selectedCount 笔账目吗？\n删除后所涉及的账户余额将自动回退，转账账目将同时回退转出与转入账户余额。",
            confirmText = "删除 ($selectedCount)",
            onConfirm = { callbacks.delete(selection.takeSelected()) },
            onDismiss = dismiss,
        )
        BatchDialog.ACCOUNT -> AccountPickerSheet(
            title = "批量修改账户",
            selectedAccountId = null,
            accounts = accounts,
            roles = roles,
            onSelectAccount = { callbacks.changeAccount(selection.takeSelected(), it.id) },
            onDismiss = dismiss,
        )
        BatchDialog.LEDGER -> LedgerCoverPickerSheet(
            title = "批量修改账本",
            ledgers = ledgers,
            selectedLedgerId = null,
            onSelectLedger = { callbacks.changeLedger(selection.takeSelected(), it.id) },
            onDismiss = dismiss,
        )
        BatchDialog.CATEGORY -> BatchCategoryPicker(
            transactions().filter { selection.isSelected(it.id) },
            ledgers, callbacks, selection,
        )
        null -> Unit
    }
}

@Composable
private fun BatchCategoryPicker(
    selected: List<TransactionListItem>,
    ledgers: List<Ledger>,
    callbacks: BatchCallbacks,
    selection: BatchSelectionState,
) {
    val targets = remember(selected) { selected.categoryTargets() }
    var ledgerId by remember(targets) { mutableStateOf(targets.keys.singleOrNull()) }
    val groups = targets[ledgerId].orEmpty()
    val directions = TransactionType.entries.filter { it in groups }
    val result = ledgerId?.let { id ->
        key(id) {
            remember(id) { callbacks.categories(id) }.collectAsState(initial = null).value
        }
    }
    CategoryPickerSheet(
        title = "批量修改分类",
        categories = result?.getOrNull(),
        loadFailed = result?.isFailure == true,
        selectedCategoryId = null,
        initialType = directions.firstOrNull() ?: TransactionType.EXPENSE,
        directions = directions,
        expenseLabel = "支出 (${groups[TransactionType.EXPENSE].orEmpty().size})",
        incomeLabel = "收入 (${groups[TransactionType.INCOME].orEmpty().size})",
        onSelected = { id, type ->
            selection.clear()
            callbacks.changeCategory(groups.getValue(type), id)
        },
        onDismiss = { selection.dialog = null },
        header = {
            if (targets.size > 1) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ledgers.filter { it.id in targets }.forEach { ledger ->
                        FilterChip(
                            selected = ledger.id == ledgerId,
                            onClick = { ledgerId = ledger.id },
                            label = { Text(ledger.name) },
                            shape = OmniShapeTokens.full,
                        )
                    }
                }
            }
        },
    )
}
