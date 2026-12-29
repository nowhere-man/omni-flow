package com.omniflow.android.ui.feature.batch

import com.omniflow.android.ui.designsystem.components.OmniConfirmSheet
import androidx.compose.runtime.Composable
import com.omniflow.android.ui.feature.ledger.LedgerCoverPickerSheet
import com.omniflow.core.domain.model.Ledger

@Composable
fun BatchDeleteConfirmDialog(
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    OmniConfirmSheet(
        title = "批量删除账目",
        message = "确定要删除选中的 $count 笔账目吗？\n删除后所涉及的账户余额将自动回退，转账账目将同时回退转出与转入账户余额。",
        confirmText = "删除 ($count)",
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}

@Composable
fun BatchLedgerPickerDialog(
    ledgers: List<Ledger>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    LedgerCoverPickerSheet(
        ledgers = ledgers,
        selectedLedgerId = null,
        title = "批量修改账本",
        onSelectLedger = { onSelect(it.id) },
        onDismiss = onDismiss,
    )
}
