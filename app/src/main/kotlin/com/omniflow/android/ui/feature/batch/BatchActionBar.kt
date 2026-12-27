package com.omniflow.android.ui.feature.batch

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.CategoryPickerSheet
import com.omniflow.android.ui.OmniRadius
import com.omniflow.android.ui.OmniText
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.Ledger
import com.omniflow.core.domain.model.TransactionType

internal class BatchCallbacks(
    val delete: (List<String>) -> Unit,
    val changeCategory: (List<String>, String) -> Unit,
    val changeAccount: (List<String>, String) -> Unit,
    val changeLedger: (List<String>, String) -> Unit,
)

@Composable
internal fun BatchActionBar(
    selection: BatchSelectionState,
    accounts: List<Account>,
    categories: List<Category>,
    ledgers: List<Ledger>,
    callbacks: BatchCallbacks,
    modifier: Modifier = Modifier,
) {
    if (!selection.isActive) return
    val dismiss = { selection.dialog = null }
    val selectedCount = selection.count

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(OmniRadius.medium),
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
                    style = OmniText.bodyRow,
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
                IconButton(onClick = selection::clear, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "退出多选",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { selection.dialog = BatchDialog.CATEGORY },
                    enabled = selectedCount > 0,
                    modifier = Modifier.height(36.dp),
                    shape = OmniShapeTokens.outlinedButton,
                ) {
                    Text("改分类", style = OmniText.caption)
                }

                OutlinedButton(
                    onClick = { selection.dialog = BatchDialog.ACCOUNT },
                    enabled = selectedCount > 0,
                    modifier = Modifier.height(36.dp),
                    shape = OmniShapeTokens.outlinedButton,
                ) {
                    Text("改账户", style = OmniText.caption)
                }

                OutlinedButton(
                    onClick = { selection.dialog = BatchDialog.LEDGER },
                    enabled = selectedCount > 0,
                    modifier = Modifier.height(36.dp),
                    shape = OmniShapeTokens.outlinedButton,
                ) {
                    Text("改账本", style = OmniText.caption)
                }

                Button(
                    onClick = { selection.dialog = BatchDialog.DELETE },
                    enabled = selectedCount > 0,
                    modifier = Modifier.height(36.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = OmniShapeTokens.filledButton,
                ) {
                    Text("批量删除", style = OmniText.caption)
                }
            }
        }
    }

    when (selection.dialog) {
        BatchDialog.DELETE -> BatchDeleteConfirmDialog(
            count = selectedCount,
            onConfirm = { callbacks.delete(selection.takeSelected()) },
            onDismiss = dismiss,
        )
        BatchDialog.ACCOUNT -> BatchAccountPickerDialog(
            accounts = accounts,
            onSelect = { callbacks.changeAccount(selection.takeSelected(), it) },
            onDismiss = dismiss,
        )
        BatchDialog.LEDGER -> BatchLedgerPickerDialog(
            ledgers = ledgers,
            onSelect = { callbacks.changeLedger(selection.takeSelected(), it) },
            onDismiss = dismiss,
        )
        BatchDialog.CATEGORY -> CategoryPickerSheet(
            title = "批量修改分类",
            categories = categories,
            selectedCategoryId = null,
            initialType = TransactionType.EXPENSE,
            onSelected = { id, _ -> callbacks.changeCategory(selection.takeSelected(), id) },
            onDismiss = dismiss,
        )
        null -> Unit
    }
}
