package com.omniflow.android.ui.feature.editor.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.TransactionEditorUiState
import com.omniflow.android.ui.designsystem.tokens.getCategoryIcon
import com.omniflow.android.ui.surfaceCard
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.TransactionType

@Composable
fun EditorAttributeRow(
    state: TransactionEditorUiState,
    onAccount: (Account) -> Unit,
    onTag: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedAccount = state.accounts.firstOrNull { it.id == state.accountId }
    var accountExpanded by remember { mutableStateOf(false) }
    var tagExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box {
            val defaultLabel = if (state.type == TransactionType.INCOME) "收入账户" else "支出账户"
            EditorChip(
                label = selectedAccount?.name ?: defaultLabel,
                onClick = { accountExpanded = true },
                leading = {
                    Icon(
                        imageVector = selectedAccount?.let { getCategoryIcon(it.iconKey) }
                            ?: Icons.Default.AccountBalanceWallet,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                },
            )
            DropdownMenu(expanded = accountExpanded, onDismissRequest = { accountExpanded = false }) {
                state.accounts.forEach { account ->
                    DropdownMenuItem(
                        text = { Text(account.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = {
                            Icon(
                                imageVector = getCategoryIcon(account.iconKey),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        onClick = {
                            accountExpanded = false
                            onAccount(account)
                        },
                    )
                }
            }
        }

        if (state.tags.isNotEmpty()) {
            Box {
                EditorChip(
                    label = if (state.selectedTagIds.isEmpty()) "标签" else "标签 ${state.selectedTagIds.size}",
                    onClick = { tagExpanded = true },
                    selected = state.selectedTagIds.isNotEmpty(),
                    leading = {
                        Icon(
                            imageVector = Icons.Default.LocalOffer,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                    },
                )
                DropdownMenu(expanded = tagExpanded, onDismissRequest = { tagExpanded = false }) {
                    state.tags.forEach { tag ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    tag.name,
                                    fontWeight = if (tag.id in state.selectedTagIds) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = { onTag(tag.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorChip(
    label: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else surfaceCard(),
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.height(32.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            leading?.invoke()
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
