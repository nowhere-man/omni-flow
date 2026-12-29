package com.omniflow.android.ui.feature.account

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.ReorderableColumn
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.RoleId

private data class RoleAccountSection(
    val role: AccountRole,
    val accounts: List<Account>,
    val totalCreditLimit: Money,
)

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
    var collapsedRoles by remember { mutableStateOf(emptySet<RoleId>()) }

    val activeAccounts = state.filteredAccounts
    val includedAccounts = remember(activeAccounts) { activeAccounts.filter { it.includeInTotalAssets } }
    val excludedAccounts = remember(activeAccounts) { activeAccounts.filterNot { it.includeInTotalAssets } }
    val isAllRolesView = state.selectedRoleId == null

    // 「全部」视图严格按角色顺序聚合；单角色视图仅展示当前角色块，顺序完全一致。
    val roleSections = remember(includedAccounts, state.roles, state.selectedRoleId) {
        if (state.selectedRoleId != null) {
            if (includedAccounts.isEmpty()) {
                emptyList()
            } else {
                val role = state.roles.firstOrNull { it.id == state.selectedRoleId }
                    ?: AccountRole(state.selectedRoleId!!, state.roleNameFor(state.selectedRoleId!!))
                val creditSum = Money(includedAccounts.filter { it.hasCredit }.sumOf { it.creditLimit.minor })
                listOf(RoleAccountSection(role, includedAccounts, creditSum))
            }
        } else {
            val effectiveRoles = AccountAggregator.resolveEffectiveRoles(
                roles = state.roles,
                referencedRoleIds = includedAccounts.mapTo(mutableSetOf()) { it.ownerRole },
            )
            effectiveRoles.mapNotNull { role ->
                val matching = includedAccounts.filter { it.ownerRole == role.id }
                if (matching.isEmpty()) {
                    null
                } else {
                    val creditSum = Money(matching.filter { it.hasCredit }.sumOf { it.creditLimit.minor })
                    RoleAccountSection(role, matching, creditSum)
                }
            }
        }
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                item(key = "error_banner") {
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            if (activeAccounts.isEmpty()) {
                item(key = "empty_accounts") {
                    OmniEmptyState(
                        status = "暂无相关账户",
                        value = "",
                        actionLabel = "新建账户",
                        onAction = { showNewAccountSheet = true },
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            } else {
                if (includedAccounts.size > 1) {
                    item(key = "drag_hint") {
                        Text(
                            text = "长按账户卡片可拖动调整排序",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }

                roleSections.forEachIndexed { sectionIndex, section ->
                    val isCollapsed = isAllRolesView && section.role.id in collapsedRoles
                    item(key = "role_section_${section.role.id}") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (sectionIndex > 0) {
                                Spacer(Modifier.height(4.dp))
                            }
                            RoleSectionHeader(
                                roleId = section.role.id,
                                roleName = section.role.name,
                                accountCount = section.accounts.size,
                                totalCreditLimit = section.totalCreditLimit,
                                collapsed = isCollapsed,
                                collapsible = isAllRolesView && roleSections.size > 1,
                                onToggleCollapse = {
                                    collapsedRoles = if (isCollapsed) {
                                        collapsedRoles - section.role.id
                                    } else {
                                        collapsedRoles + section.role.id
                                    }
                                },
                            )

                            AnimatedVisibility(
                                visible = !isCollapsed,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut(),
                            ) {
                                ReorderableColumn(
                                    items = section.accounts,
                                    key = Account::id,
                                    rowHeight = ACCOUNT_CARD_HEIGHT,
                                    spacing = 10.dp,
                                    resetSignal = state.error,
                                    onReordered = { reordered ->
                                        viewModel.reorderAccounts(reordered.map(Account::id))
                                    },
                                ) { account, dragging ->
                                    OmniBankCard(
                                        account = account,
                                        roleName = section.role.name,
                                        showRoleBadge = false,
                                        showDragHandle = section.accounts.size > 1,
                                        dragging = dragging,
                                        onClick = { onOpenAccount(account.id) },
                                    )
                                }
                            }
                        }
                    }
                }

                if (excludedAccounts.isNotEmpty()) {
                    item(key = "excluded_zone") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { excludedExpanded = !excludedExpanded }
                                        .padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "不计入总资产 (${excludedAccounts.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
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
                                                showRoleBadge = isAllRolesView,
                                                showDragHandle = false,
                                                onClick = { onOpenAccount(account.id) },
                                                alpha = 0.85f,
                                            )
                                        }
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
            defaultRoleId = state.selectedRoleId,
            onDismiss = { showNewAccountSheet = false },
            onSave = { name, type, icon, note, balance, included, roleId, creditLimit, availableLimit ->
                viewModel.createAccount(
                    name = name,
                    type = type,
                    iconKey = icon,
                    note = note,
                    balance = balance,
                    includeInTotalAssets = included,
                    roleId = roleId,
                    creditLimit = creditLimit,
                    availableLimit = availableLimit,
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
