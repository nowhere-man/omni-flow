package com.omniflow.android.ui.feature.asset

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.MorePage
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniSettingsGroup
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.android.ui.expenseColor
import com.omniflow.android.ui.feature.account.RoleManageSheet
import com.omniflow.android.ui.incomeColor
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.RoleId

@Composable
internal fun AssetScreen(
    viewModel: AssetViewModel,
    onBack: () -> Unit,
    onPage: (MorePage) -> Unit,
    onOpenAccount: (AccountId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    var showRoleManageSheet by remember { mutableStateOf(false) }

    AssetScreenContent(
        state = state,
        onSelectRole = viewModel::selectRole,
        onOpenRoleManage = { showRoleManageSheet = true },
        onToggleBreakdown = viewModel::toggleBreakdownSelection,
        onToggleHideAmount = viewModel::toggleHideAmount,
        onToggleExcluded = viewModel::toggleExcludedExpanded,
        onOpenReconciliation = { onPage(MorePage.RECONCILIATION) },
        onOpenAccounts = { onPage(MorePage.ACCOUNTS) },
        onOpenAccount = onOpenAccount,
        onBack = onBack,
        modifier = modifier,
    )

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

@Composable
internal fun AssetScreenContent(
    state: AssetUiState,
    onSelectRole: (RoleId?) -> Unit,
    onOpenRoleManage: () -> Unit = {},
    onToggleBreakdown: (String) -> Unit,
    onToggleHideAmount: () -> Unit,
    onToggleExcluded: () -> Unit,
    onOpenReconciliation: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenAccount: (AccountId) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val overview = state.overview

    OmniSubPageScaffold(
        title = "家庭资产",
        onBack = onBack,
        actions = {
            IconButton(onClick = onToggleHideAmount) {
                Icon(
                    imageVector = if (state.hideAmount) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (state.hideAmount) "显示金额" else "隐藏金额",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        modifier = modifier,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Role Filter Chips
            item(key = "role_switcher") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = state.selectedRoleId == null,
                        onClick = { onSelectRole(null) },
                        label = { Text("家庭合并") },
                    )
                    state.roles.forEach { role ->
                        FilterChip(
                            selected = state.selectedRoleId == role.id,
                            onClick = { onSelectRole(role.id) },
                            label = { Text(role.name) },
                        )
                    }
                    AssistChip(
                        onClick = onOpenRoleManage,
                        label = { Text("管理角色") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
            }

            if (!overview.hasActiveAccounts) {
                item(key = "empty_state") {
                    OmniEmptyState(
                        status = "暂无资产数据",
                        value = "",
                        actionLabel = "去管理账户",
                        onAction = onOpenAccounts,
                        modifier = Modifier.padding(top = 40.dp),
                    )
                }
            } else {
                // 2. Net Worth Cockpit Hero + Direct Reconciliation CTA
                item(key = "asset_hero") {
                    AssetHeroCard(
                        overview = overview,
                        selectedRoleName = state.selectedRoleId?.let(state::roleNameFor),
                        hideAmount = state.hideAmount,
                        deltaLabel = state.latestSnapshotPeriod,
                        netWorthDelta = state.netWorthDeltaFromLastSnapshot,
                        currentPeriod = state.currentPeriod,
                        confirmedCount = state.currentPeriodConfirmedCount,
                        totalAccountCount = state.totalIncludedAccountCount,
                        onOpenReconciliation = onOpenReconciliation,
                    )
                }

                // 3. Multi-color Interactive Asset Structure & Legend Card
                if (overview.breakdown.isNotEmpty()) {
                    item(key = "asset_structure") {
                        AssetStructureCard(
                            breakdown = overview.breakdown,
                            selectedKey = state.selectedBreakdownKey,
                            hideAmount = state.hideAmount,
                            onSelectKey = onToggleBreakdown,
                        )
                    }
                }

                // 4. Family Member Comparison Card (shown in combined household view)
                if (state.selectedRoleId == null && overview.roleBreakdowns.size > 1) {
                    item(key = "member_comparison") {
                        FamilyMemberComparisonCard(
                            roleBreakdowns = overview.roleBreakdowns,
                            hideAmount = state.hideAmount,
                            onSelectRole = onSelectRole,
                        )
                    }
                }

                // 5. Liquid Assets Section with Subtotal
                if (overview.liquidAccounts.isNotEmpty()) {
                    item(key = "liquid_header") {
                        AssetSectionHeader(
                            title = "流动资金",
                            subtitle = "${overview.liquidAccounts.size} 个账户",
                            subtotalText = AccountAggregator.formatAmount(overview.liquidTotal, state.hideAmount),
                            subtotalColor = incomeColor(),
                        )
                    }
                    item(key = "liquid_group") {
                        OmniSettingsGroup {
                            overview.liquidAccounts.forEach { acc ->
                                item {
                                    AssetAccountRow(
                                        account = acc,
                                        roleName = state.roleNameFor(acc.ownerRole),
                                        hideAmount = state.hideAmount,
                                        onClick = { onOpenAccount(acc.id) },
                                    )
                                }
                            }
                        }
                    }
                }

                // 6. Investments Section with Market Value & Total P&L
                if (overview.investmentAccounts.isNotEmpty()) {
                    item(key = "invest_header") {
                        val pl = overview.investmentProfitLoss
                        val plSuffix = if (pl.minor != 0L && !state.hideAmount) {
                            val sign = if (pl.minor > 0) "+" else ""
                            " · 盈亏 $sign${AccountAggregator.formatAmount(pl, false)}"
                        } else ""
                        AssetSectionHeader(
                            title = "理财与投资",
                            subtitle = "${overview.investmentAccounts.size} 个账户$plSuffix",
                            subtotalText = AccountAggregator.formatAmount(overview.investmentTotal, state.hideAmount),
                            subtotalColor = MaterialTheme.colorScheme.primary,
                        )
                    }
                    item(key = "invest_group") {
                        OmniSettingsGroup {
                            overview.investmentAccounts.forEach { inv ->
                                item {
                                    AssetAccountRow(
                                        account = inv,
                                        roleName = state.roleNameFor(inv.ownerRole),
                                        hideAmount = state.hideAmount,
                                        onClick = { onOpenAccount(inv.id) },
                                    )
                                }
                            }
                        }
                    }
                }

                // 7. Credit Cards & Liabilities Section with Debt Subtotal & Credit Bar
                if (overview.creditCards.isNotEmpty()) {
                    item(key = "credit_header") {
                        AssetSectionHeader(
                            title = "信用卡与负债",
                            subtitle = "${overview.creditCards.size} 张卡 · 授信 ${AccountAggregator.formatAmount(overview.totalCreditLimit, state.hideAmount)}",
                            subtotalText = if (overview.creditCardDebt.minor > 0) {
                                "欠款 ${AccountAggregator.formatAmount(overview.creditCardDebt, state.hideAmount)}"
                            } else {
                                "无欠款"
                            },
                            subtotalColor = if (overview.creditCardDebt.minor > 0) expenseColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    item(key = "credit_group") {
                        OmniSettingsGroup {
                            overview.creditCards.forEach { card ->
                                item {
                                    AssetAccountRow(
                                        account = card,
                                        roleName = state.roleNameFor(card.ownerRole),
                                        hideAmount = state.hideAmount,
                                        onClick = { onOpenAccount(card.id) },
                                    )
                                }
                            }
                        }
                    }
                }

                // 8. Excluded Accounts Collapsible Section (no longer silently dropped)
                if (overview.excludedAccounts.isNotEmpty()) {
                    item(key = "excluded_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onToggleExcluded)
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "未计入总资产的账户 (${overview.excludedAccounts.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Icon(
                                    imageVector = if (state.excludedExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            AnimatedVisibility(visible = state.excludedExpanded) {
                                OmniSettingsGroup {
                                    overview.excludedAccounts.forEach { acc ->
                                        item {
                                            AssetAccountRow(
                                                account = acc,
                                                hideAmount = state.hideAmount,
                                                onClick = { onOpenAccount(acc.id) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
