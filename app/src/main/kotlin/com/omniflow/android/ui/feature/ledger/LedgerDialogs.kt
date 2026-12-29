package com.omniflow.android.ui.feature.ledger

import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.OmniTextField
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.core.domain.model.Ledger
import com.omniflow.core.domain.model.LedgerCoverSpec

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LedgerSheet(
    ledger: Ledger?,
    onDismiss: () -> Unit,
    onSave: (name: String, cover: String, draft: Bitmap?) -> Unit,
    modifier: Modifier = Modifier,
    isDefault: Boolean = false,
    onSetDefault: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    var name by remember(ledger) { mutableStateOf(ledger?.name.orEmpty()) }
    var coverKey by remember(ledger) {
        mutableStateOf(ledger?.coverKey ?: LedgerCoverSpec.fallback(ledger?.id.orEmpty()).encode())
    }
    var draft by remember(ledger) { mutableStateOf<Bitmap?>(null) }
    var showCoverStudio by remember { mutableStateOf(false) }

    OmniSheetScaffold(
        title = if (ledger == null) "新建账本" else "编辑账本",
        onDismiss = onDismiss,
        onSave = { onSave(name.trim(), coverKey, draft) },
        saveEnabled = name.isNotBlank(),
        saveText = "保存",
        cancelText = "取消",
        onCancel = onDismiss,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(modifier = Modifier.width(110.dp).clip(OmniShapeTokens.medium).clickable { showCoverStudio = true }) {
                LedgerCoverPreview(
                    name = name.ifBlank { "新账本" },
                    coverKey = coverKey,
                    draft = draft,
                    ledgerId = ledger?.id.orEmpty(),
                )
            }

            Spacer(Modifier.height(OmniSpacingTokens.medium))

            OutlinedButton(
                onClick = { showCoverStudio = true },
                shape = OmniShapeTokens.button,
            ) {
                Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("自定义封面")
            }

            Spacer(Modifier.height(OmniSpacingTokens.large))

            OmniTextField(
                value = name,
                onValueChange = { name = it.take(20) },
                label = "账本名称",
            )

            if (ledger != null && ((!isDefault && onSetDefault != null) || onDelete != null)) {
                Spacer(Modifier.height(OmniSpacingTokens.large))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(OmniSpacingTokens.small),
                ) {
                    if (!isDefault && onSetDefault != null) {
                        OutlinedButton(
                            onClick = onSetDefault,
                            modifier = Modifier.fillMaxWidth(),
                            shape = OmniShapeTokens.button,
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("设为默认账本")
                        }
                    }
                    if (onDelete != null) {
                        Button(
                            onClick = onDelete,
                            modifier = Modifier.fillMaxWidth(),
                            shape = OmniShapeTokens.button,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ),
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("删除账本")
                        }
                    }
                }
            }
        }
    }

    if (showCoverStudio) {
        LedgerCoverStudioSheet(
            initialCoverKey = coverKey,
            ledgerName = name,
            onDismiss = { showCoverStudio = false },
            initialBitmap = draft,
            onSaveCover = { key, bitmap ->
                coverKey = key
                draft = bitmap
            },
            ledgerId = ledger?.id.orEmpty(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConfirmDeleteLedgerDialog(
    ledger: Ledger,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    OmniSheetScaffold(
        title = "删除账本",
        onDismiss = onDismiss,
        onSave = onConfirm,
        saveText = "确认删除",
        saveIsDestructive = true,
        cancelText = "取消",
        onCancel = onDismiss,
    ) {
        Text(
            text = "确认删除账本“${ledger.name}”？\n\n将冲回该账本流水对账户余额的影响，并删除流水、分类、标签、规则、预算、分类记忆和本地封面图片。此操作无法撤销。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
