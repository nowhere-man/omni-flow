package com.omniflow.android.ui.feature.asset

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.android.ui.designsystem.tokens.expenseColor
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.android.ui.feature.account.RoleFilterRow
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountId

@Composable
internal fun AssetScreen(
    viewModel: AssetViewModel,
    hideAmount: Boolean,
    onToggleAmount: () -> Unit,
    onBack: () -> Unit,
    onPage: (MorePage) -> Unit,
    onOpenAccount: (AccountId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    val overview = remember(state.overview, state.selectedBreakdownKey) {
        state.overview.filterAccounts(state.selectedBreakdownKey)
    }
    var excludedExpanded by remember { mutableStateOf(false) }

    OmniSubPageScaffold(
        title = "家庭资产",
        onBack = onBack,
        actions = {
            IconButton(onClick = onToggleAmount) {
                Icon(
                    imageVector = if (hideAmount) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (hideAmount) "显示金额" else "隐藏金额",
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
            item(key = "role_switcher") {
                RoleFilterRow(
                    roles = state.roles,
                    selectedRoleId = state.selectedRoleId,
                    onSelectRole = viewModel::selectRole,
                    allLabel = "全部",
                )
            }

            state.error?.let { message ->
                item("error") { Text(message, color = MaterialTheme.colorScheme.error) }
            }
            if (!overview.hasActiveAccounts && overview.excludedAccounts.isEmpty()) {
                item(key = "empty_state") {
                    OmniEmptyState(
                        message = "暂无资产数据",
                        actionLabel = "去管理账户",
                        onAction = { onPage(MorePage.ACCOUNTS) },
                        modifier = Modifier.padding(top = 40.dp),
                    )
                }
            } else {
                item(key = "asset_hero") {
                    AssetHeroCard(
                        overview = state.overview,
                        selectedRoleName = state.selectedRoleId?.let(state::roleNameFor),
                        hideAmount = hideAmount,
                        deltaLabel = state.latestSnapshotPeriod,
                        netWorthDelta = state.netWorthDeltaFromLastSnapshot,
                    )
                }

                if (overview.breakdown.isNotEmpty()) {
                    item(key = "asset_distribution") {
                        AssetDistributionCard(
                            breakdown = overview.breakdown,
                            roleBreakdowns = overview.roleBreakdowns,
                            showMemberTab = state.selectedRoleId == null && overview.roleBreakdowns.size > 1,
                            selectedBreakdownKey = state.selectedBreakdownKey,
                            hideAmount = hideAmount,
                            onSelectBreakdownKey = viewModel::toggleBreakdownSelection,
                            onSelectRole = viewModel::selectRole,
                        )
                    }
                }

                if (overview.liquidAccounts.isNotEmpty()) {
                    item(key = "liquid_header") {
                        AssetAccountSectionHeader(
                            title = "资产",
                            subtitle = "${overview.liquidAccounts.size} 个账户",
                            subtotalText = AccountAggregator.formatAmount(overview.liquidTotal, hideAmount),
                            subtotalColor = incomeColor(),
                        )
                    }
                    item(key = "liquid_group") {
                        AssetAccountBalanceGroup(
                            accounts = overview.liquidAccounts,
                            roleNameFor = state::roleNameFor,
                            hideAmount = hideAmount,
                            onOpenAccount = onOpenAccount,
                        )
                    }
                }

                if (overview.investmentAccounts.isNotEmpty()) {
                    item(key = "invest_header") {
                        val pl = overview.investmentProfitLoss
                        val plSuffix = if (pl.minor != 0L && !hideAmount) {
                            val sign = if (pl.minor > 0) "+" else ""
                            " · 盈亏 $sign${AccountAggregator.formatAmount(pl, false)}"
                        } else ""
                        AssetAccountSectionHeader(
                            title = "理财与投资",
                            subtitle = "${overview.investmentAccounts.size} 个账户$plSuffix",
                            subtotalText = AccountAggregator.formatAmount(overview.investmentTotal, hideAmount),
                            subtotalColor = MaterialTheme.colorScheme.primary,
                        )
                    }
                    item(key = "invest_group") {
                        AssetAccountBalanceGroup(
                            accounts = overview.investmentAccounts,
                            roleNameFor = state::roleNameFor,
                            hideAmount = hideAmount,
                            onOpenAccount = onOpenAccount,
                        )
                    }
                }

                if (overview.creditCards.isNotEmpty()) {
                    item(key = "credit_header") {
                        AssetAccountSectionHeader(
                            title = "负债",
                            subtotalText = if (overview.creditCardDebt.minor > 0) {
                                "欠款 ${AccountAggregator.formatAmount(overview.creditCardDebt, hideAmount)}"
                            } else {
                                "无欠款"
                            },
                            subtotalColor = if (overview.creditCardDebt.minor > 0) expenseColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    item(key = "credit_group") {
                        AssetAccountBalanceGroup(
                            accounts = overview.creditCards,
                            roleNameFor = state::roleNameFor,
                            hideAmount = hideAmount,
                            onOpenAccount = onOpenAccount,
                            creditView = true,
                        )
                    }
                }

                if (overview.excludedAccounts.isNotEmpty()) {
                    item(key = "excluded_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            .clickable { excludedExpanded = !excludedExpanded }
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "未计入总资产 (${overview.excludedAccounts.size})",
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
                                AssetAccountBalanceGroup(
                                    accounts = overview.excludedAccounts,
                                    roleNameFor = state::roleNameFor,
                                    hideAmount = hideAmount,
                                    onOpenAccount = onOpenAccount,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
