package com.omniflow.android.ui.feature.account

import androidx.compose.foundation.layout.heightIn
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.android.ui.designsystem.tokens.accountCardGradient
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountRole

/**
 * 账户选择弹层：以品牌图标 + 匹配底色的 2 列卡片网格展示账户，按角色分组展示。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountPickerSheet(
    accounts: List<Account>,
    selectedAccountId: String?,
    onDismiss: () -> Unit,
    onSelectAccount: (Account) -> Unit,
    title: String = "选择账户",
    roles: List<AccountRole> = emptyList(),
    isAllSelected: Boolean = false,
    onSelectAll: (() -> Unit)? = null,
) {
    OmniSheetScaffold(
        title = title,
        onDismiss = onDismiss,
        cancelText = "取消",
        onCancel = onDismiss,
    ) {
        if (accounts.isEmpty() && onSelectAll == null) {
            OmniEmptyState(message = "暂无账户")
            return@OmniSheetScaffold
        }
        val effectiveRoles = AccountAggregator.resolveEffectiveRoles(
            roles = roles.ifEmpty { AccountRole.DefaultRoles },
            referencedRoleIds = accounts.mapTo(mutableSetOf()) { it.ownerRole },
        )
        val roleSections = effectiveRoles.mapNotNull { role ->
            val matching = accounts.filter { it.ownerRole == role.id }
            if (matching.isEmpty()) null else role to matching
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (roleSections.size > 1) {
                if (onSelectAll != null) {
                    AllAccountsPickerCard(
                        selected = isAllSelected,
                        onClick = {
                            onSelectAll()
                            onDismiss()
                        },
                    )
                }
                roleSections.forEach { (role, sectionAccounts) ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            RoleBadge(roleId = role.id, roleName = role.name)
                            Text(
                                text = "${sectionAccounts.size} 个",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        AccountGridRows(
                            entries = sectionAccounts,
                            selectedAccountId = selectedAccountId,
                            isAllSelected = isAllSelected,
                            onSelectAccount = { account ->
                                onSelectAccount(account)
                                onDismiss()
                            },
                        )
                    }
                }
            } else {
                roleSections.singleOrNull()?.let { (role, _) ->
                    RoleBadge(roleId = role.id, roleName = role.name)
                }
                val entries: List<Account?> = buildList {
                    if (onSelectAll != null) add(null)
                    addAll(accounts)
                }
                AccountGridRows(
                    entries = entries,
                    selectedAccountId = selectedAccountId,
                    isAllSelected = isAllSelected,
                    onSelectAll = onSelectAll?.let {
                        {
                            it()
                            onDismiss()
                        }
                    },
                    onSelectAccount = { account ->
                        onSelectAccount(account)
                        onDismiss()
                    },
                )
            }
        }
    }
}

@Composable
private fun AccountGridRows(
    entries: List<Account?>,
    selectedAccountId: String?,
    isAllSelected: Boolean,
    onSelectAccount: (Account) -> Unit,
    onSelectAll: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        entries.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowItems.forEach { account ->
                    Box(modifier = Modifier.weight(1f)) {
                        if (account == null && onSelectAll != null) {
                            AllAccountsPickerCard(
                                selected = isAllSelected,
                                onClick = onSelectAll,
                            )
                        } else if (account != null) {
                            val selected = !isAllSelected && account.id == selectedAccountId
                            SelectableAccountCard(
                                account = account,
                                selected = selected,
                                onClick = { onSelectAccount(account) },
                            )
                        }
                    }
                }
                repeat(2 - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SelectableAccountCard(
    account: Account,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = OmniShapeTokens.medium
    val gradient = accountCardGradient(account)
    val subtitle = listOfNotNull(
        accountCapabilitySubtitle(account),
        account.note?.takeIf(String::isNotBlank),
    ).joinToString(" · ")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clip(shape)
            .background(gradient)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().align(Alignment.CenterStart).padding(end = if (selected) 18.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AccountIconBadge(account = account, size = 34.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            AccountSelectedCheckBadge(
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
    }
}

@Composable
private fun AllAccountsPickerCard(
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = OmniShapeTokens.medium
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp),
        shape = shape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
        border = if (selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().align(Alignment.CenterStart).padding(end = if (selected) 18.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Text(
                    text = "所有账户",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                )
            }
            if (selected) {
                AccountSelectedCheckBadge(
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }
        }
    }
}

@Composable
private fun AccountSelectedCheckBadge(modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.size(18.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "已选中",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}
