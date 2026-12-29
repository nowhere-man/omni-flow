package com.omniflow.android.ui.feature.ledger

import androidx.compose.foundation.layout.BoxWithConstraints
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.core.domain.model.Ledger

/**
 * 账本封面选择弹层：全 App 选账本时统一以封面卡片网格展示，替代纯文字列表。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerCoverPickerSheet(
    ledgers: List<Ledger>,
    selectedLedgerId: String?,
    onDismiss: () -> Unit,
    onSelectLedger: (Ledger) -> Unit,
    title: String = "选择账本",
    isAllSelected: Boolean = false,
    onSelectAll: (() -> Unit)? = null,
) {
    OmniSheetScaffold(
        title = title,
        onDismiss = onDismiss,
        cancelText = "取消",
        onCancel = onDismiss,
    ) {
        val entries: List<Ledger?> = buildList {
            if (onSelectAll != null) add(null)
            addAll(ledgers)
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth < 388.dp) 2 else 3
            val rows = entries.chunked(columns)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        rowItems.forEach { ledger ->
                            Box(modifier = Modifier.weight(1f)) {
                                if (ledger == null && onSelectAll != null) {
                                    AllLedgersCoverCard(
                                        selected = isAllSelected,
                                        onClick = {
                                            onSelectAll()
                                            onDismiss()
                                        },
                                    )
                                } else if (ledger != null) {
                                    val selected = !isAllSelected && ledger.id == selectedLedgerId
                                    SelectableLedgerCoverCard(
                                        ledger = ledger,
                                        selected = selected,
                                        onClick = {
                                            onSelectLedger(ledger)
                                            onDismiss()
                                        },
                                    )
                                }
                            }
                        }
                        repeat(columns - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectableLedgerCoverCard(
    ledger: Ledger,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = OmniShapeTokens.medium
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (selected) {
                    Modifier
                        .clip(shape)
                        .border(2.5.dp, MaterialTheme.colorScheme.primary, shape)
                } else {
                    Modifier
                },
            ),
    ) {
        LedgerCoverPreview(
            name = ledger.name,
            coverKey = ledger.coverKey,
            ledgerId = ledger.id,
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
        )
        if (selected) {
            SelectedCheckBadge(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
            )
        }
    }
}

@Composable
private fun AllLedgersCoverCard(
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = OmniShapeTokens.medium
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(3f / 4f),
        shape = shape,
        color = MaterialTheme.colorScheme.primaryContainer,
        border = if (selected) {
            BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (selected) {
                SelectedCheckBadge(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "所有账本",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun SelectedCheckBadge(modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.size(22.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "已选中",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}
