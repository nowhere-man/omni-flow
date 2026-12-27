package com.omniflow.android.ui.feature.account

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.asRmb
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.Money

@Composable
internal fun AccountListScreen(
    viewModel: AccountViewModel,
    onOpenAccount: (AccountId) -> Unit,
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.listState.collectAsState()
    var showNewAccountSheet by remember { mutableStateOf(false) }
    var showRoleManageSheet by remember { mutableStateOf(false) }
    var excludedExpanded by remember { mutableStateOf(false) }

    val activeAccounts = state.filteredAccounts
    val includedAccounts = activeAccounts.filter { it.includeInTotalAssets }
    val excludedAccounts = activeAccounts.filterNot { it.includeInTotalAssets }

    val includedGroups = AccountType.entries.mapNotNull { type ->
        val matching = includedAccounts.filter { it.type == type }
        if (matching.isEmpty()) null else type to matching
    }

    OmniSubPageScaffold(
        title = "账户管理",
        onBack = onBack,
        modifier = modifier,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "role_filter_row") {
                RoleFilterRow(
                    roles = state.roles,
                    selectedRoleId = state.selectedRoleId,
                    onSelectRole = viewModel::selectRole,
                    onManageRoles = { showRoleManageSheet = true },
                )
            }

            state.error?.let { error ->
                item {
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            if (activeAccounts.isEmpty()) {
                item {
                    OmniEmptyState(
                        status = "暂无相关账户",
                        value = "",
                        actionLabel = "新建账户",
                        onAction = { showNewAccountSheet = true },
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            } else {
                includedGroups.forEach { (type, accounts) ->
                    item(key = "header_${type.name}") {
                        ThinSubtotalStrip(
                            type = type,
                            summaryText = formatGroupSummary(type, accounts),
                        )
                    }
                    items(accounts, key = { it.id }) { account ->
                        OmniBankCard(
                            account = account,
                            roleName = state.roleNameFor(account.ownerRole),
                            onClick = { onOpenAccount(account.id) },
                        )
                    }
                }

                if (excludedAccounts.isNotEmpty()) {
                    item(key = "excluded_zone") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { excludedExpanded = !excludedExpanded }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "不计入总资产 (${excludedAccounts.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Icon(
                                    imageVector = if (excludedExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            AnimatedVisibility(visible = excludedExpanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    excludedAccounts.forEach { account ->
                                        OmniBankCard(
                                            account = account,
                                            roleName = state.roleNameFor(account.ownerRole),
                                            onClick = { onOpenAccount(account.id) },
                                            modifier = Modifier.fillMaxWidth(),
                                            alpha = 0.85f,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "dashed_add") {
                    DashedNewAccountCard(onClick = { showNewAccountSheet = true })
                }
            }
        }
    }

    if (showNewAccountSheet) {
        AccountSheet(
            account = null,
            roles = state.roles,
            onDismiss = { showNewAccountSheet = false },
            onSave = { name, type, icon, card, note, balance, included, roleId, creditLimit, availableLimit, sortOrder ->
                viewModel.createAccount(
                    name = name,
                    type = type,
                    iconKey = icon,
                    cardNumber = card,
                    note = note,
                    balance = balance,
                    includeInTotalAssets = included,
                    roleId = roleId,
                    creditLimit = creditLimit,
                    availableLimit = availableLimit,
                    sortOrder = sortOrder,
                )
                showNewAccountSheet = false
            },
        )
    }

    if (showRoleManageSheet) {
        RoleManageSheet(
            roles = state.roles,
            onAddRole = viewModel::addRole,
            onRenameRole = viewModel::renameRole,
            onDeleteRole = viewModel::deleteRole,
            onDismiss = { showRoleManageSheet = false },
            errorMessage = state.error,
        )
    }
}

private fun formatGroupSummary(
    type: AccountType,
    accounts: List<Account>,
): String {
    if (type == AccountType.CREDIT_CARD) {
        val totalLimit = accounts.fold(Money.Zero) { acc, a -> acc + a.creditLimit }
        return if (totalLimit.minor > 0L) {
            "${accounts.size} 张 · 总额度 ${totalLimit.asRmb()}"
        } else {
            "${accounts.size} 张"
        }
    }
    return "${accounts.size} 个"
}
