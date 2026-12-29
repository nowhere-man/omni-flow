package com.omniflow.android.ui.feature.editor.components

import com.omniflow.android.ui.designsystem.components.OmniTimePickerDialog
import com.omniflow.core.domain.model.AppTimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.Instant
import com.omniflow.core.domain.model.hourMinuteText
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import com.omniflow.android.ui.TagPickerSheet
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.LocalOffer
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.TransactionEditorUiState
import com.omniflow.android.ui.feature.account.AccountIconBadge
import com.omniflow.android.ui.feature.account.AccountPickerSheet
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.TransactionType

@Composable
fun EditorAttributeRow(
    state: TransactionEditorUiState,
    onAccount: (Account) -> Unit,
    onDate: (Instant) -> Unit,
    onExcluded: (Boolean) -> Unit,
    onTag: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedAccount = state.accounts.firstOrNull { it.id == state.accountId }
    var showAccountPicker by remember { mutableStateOf(false) }
    var tagExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val defaultLabel = if (state.type == TransactionType.INCOME) "收入账户" else "支出账户"
        EditorChip(
            label = selectedAccount?.name ?: defaultLabel,
            onClick = { showAccountPicker = true },
            leading = {
                if (selectedAccount != null) {
                    AccountIconBadge(account = selectedAccount, size = 18.dp)
                } else {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                }
            },
        )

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
            }
        }
        val dateTime = state.occurredAt.toLocalDateTime(AppTimeZone)
        var pickingTime by remember { mutableStateOf(false) }
        EditorChip(label = state.occurredAt.hourMinuteText(), onClick = { pickingTime = true })
        if (pickingTime) {
            OmniTimePickerDialog(
                initialTime = dateTime.time,
                onTimeSelected = { onDate(LocalDateTime(dateTime.date, it).toInstant(AppTimeZone)) },
                onDismissRequest = { pickingTime = false },
            )
        }
        EditorChip(label = "不计收支", selected = state.isExcluded, onClick = { onExcluded(!state.isExcluded) })
    }

    if (tagExpanded) {
        TagPickerSheet(
            tags = state.tags,
            isSelected = { it.id in state.selectedTagIds },
            onToggleTag = { onTag(it.id) },
            onDismiss = { tagExpanded = false },
        )
    }
    if (showAccountPicker) {
        AccountPickerSheet(
            accounts = state.accounts,
            selectedAccountId = state.accountId,
            title = if (state.type == TransactionType.INCOME) "选择收入账户" else "选择支出账户",
            roles = state.accountRoles,
            onSelectAccount = onAccount,
            onDismiss = { showAccountPicker = false },
        )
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
        shape = OmniShapeTokens.full,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.height(48.dp).widthIn(max = 164.dp),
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
