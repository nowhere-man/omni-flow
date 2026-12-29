@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.omniflow.android.ui.feature.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.RecentTransactions
import com.omniflow.android.ui.designsystem.components.AutoSizeNumber
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniMetric
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.accountCardGradient
import com.omniflow.android.ui.designsystem.tokens.expenseColor
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.android.ui.readableContentWidth
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.Money

@Composable
internal fun AccountDetailScreen(
    accountId: AccountId,
    viewModel: AccountViewModel,
    hideAmount: Boolean,
    onToggleAmount: () -> Unit,
    onBack: () -> Unit,
    onOpenTransaction: (String) -> Unit,
    onSeeAll: (AccountId) -> Unit,
    modifier: Modifier = Modifier,
) {
    androidx.compose.runtime.DisposableEffect(accountId) {
        viewModel.loadAccountDetail(accountId)
        onDispose { viewModel.closeAccountDetail() }
    }

    val state by viewModel.detailState.collectAsState()
    var showCalibration by remember { mutableStateOf(false) }
    var showEditSheet by remember { mutableStateOf(false) }

    val account = state.account

    OmniSubPageScaffold(
        title = account?.name ?: "账户详情",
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
        when {
            state.isLoading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LoadingIndicator()
                }
            }
            account == null -> {
                OmniEmptyState(
                    message = state.error ?: "未找到账户信息",
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .readableContentWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    state.error?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error) } }
                    item {
                        AccountOverviewCard(
                            account = account,
                            hideAmount = hideAmount,
                            onCalibrateClick = { showCalibration = true },
                            onEditClick = { showEditSheet = true },
                        )
                    }

                    item {
                        AccountTransactionSummaryRow(
                            expenseTotal = state.summary.expenseTotal,
                            incomeTotal = state.summary.incomeTotal,
                            netIncome = state.summary.netIncome,
                            hideAmount = hideAmount,
                        )
                    }

                    item {
                        Text(
                            text = "账户明细",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    if (state.transactions.isEmpty()) {
                        item {
                            OmniEmptyState(
                                message = "暂无交易记录",
                            )
                        }
                    } else {
                        val recent = state.transactions
                        item {
                            RecentTransactions(recent, onOpenTransaction, masked = hideAmount)
                        }

                        if (state.totalCount > recent.size) {
                            item {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                    TextButton(onClick = { onSeeAll(accountId) }) {
                                        Text("查看全部明细")
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(Modifier.height(88.dp)) }
                }
            }
        }
    }

    if (showCalibration && account != null) {
        BalanceAdjustmentSheet(
            account = account,
            onDismiss = { showCalibration = false },
            onConfirm = { newBalance, newAvailableLimit ->
                viewModel.calibrateAccountFinance(
                    accountId = accountId,
                    balance = newBalance,
                    availableLimit = newAvailableLimit,
                    profitLoss = account.profitLoss,
                )
                showCalibration = false
            },
        )
    }

    if (showEditSheet && account != null) {
        AccountSheet(
            account = account,
            roles = state.roles,
            onDismiss = { showEditSheet = false },
            onDelete = { id ->
                showEditSheet = false
                viewModel.deleteAccount(id) {
                    onBack()
                }
            },
            onSave = { name, type, icon, note, balance, included, roleId, creditLimit, availableLimit ->
                viewModel.updateAccount(
                    id = account.id,
                    name = name,
                    type = type,
                    iconKey = icon,
                    note = note,
                    balance = balance,
                    includeInTotalAssets = included,
                    roleId = roleId,
                    creditLimit = creditLimit,
                    availableLimit = availableLimit,
                    sortOrder = account.sortOrder,
                )
                showEditSheet = false
            },
        )
    }
}

@Composable
private fun AccountOverviewCard(
    account: Account,
    hideAmount: Boolean,
    onCalibrateClick: () -> Unit,
    onEditClick: () -> Unit,
) {
    val hasCredit = account.hasCredit
    val isCreditOnly = account.isCreditOnly
    val isDualBank = hasCredit && !isCreditOnly
    val cardGradient = accountCardGradient(account)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(OmniShapeTokens.card)
            .background(cardGradient)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                OmniShapeTokens.card,
            )
            .padding(20.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AccountIconBadge(account = account, size = 48.dp)
                Spacer(Modifier.size(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    val info = listOfNotNull(
                        accountCapabilitySubtitle(account),
                        if (!account.includeInTotalAssets) "不计入总资产" else null,
                    ).joinToString(" · ")
                    Text(
                        text = info,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isCreditOnly) {
                    Text(
                        text = "当前待还",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AutoSizeNumber(
                        text = AccountAggregator.formatAmount(account.debt, hideAmount),
                        style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (account.debt.minor > 0L) expenseColor() else MaterialTheme.colorScheme.onSurface,
                    )
                } else {
                    Text(
                        text = if (isDualBank) "当前储蓄余额" else "当前余额",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AutoSizeNumber(
                        text = AccountAggregator.formatAmount(account.balance, hideAmount),
                        style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (account.balance.minor < 0L) expenseColor() else MaterialTheme.colorScheme.onSurface,
                    )
                }

                if (hasCredit) {
                    val availableMinor = (account.availableLimit?.minor ?: account.creditLimit.minor).coerceAtLeast(0L)
                    Surface(
                        shape = OmniShapeTokens.medium,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (isDualBank) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "信用卡待还",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = AccountAggregator.formatAmount(account.debt, hideAmount),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (account.debt.minor > 0L) expenseColor() else incomeColor(),
                                    )
                                }
                            }
                            Text(
                                text = "授信额度 ${AccountAggregator.formatAmount(account.creditLimit, hideAmount)} · 可用 ${AccountAggregator.formatAmount(Money(availableMinor), hideAmount)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                account.note?.takeIf(String::isNotBlank)?.let { note ->
                    Text(
                        text = "备注：$note",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val actionPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp)
                Button(
                    onClick = onCalibrateClick,
                    shape = OmniShapeTokens.button,
                    contentPadding = actionPadding,
                    modifier = Modifier.weight(if (isDualBank) 1.35f else 1f).heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(
                        when {
                            isCreditOnly -> "调整待还"
                            isDualBank -> "调整余额/额度"
                            else -> "调整余额"
                        },
                    )
                }
                OutlinedButton(
                    onClick = onEditClick,
                    shape = OmniShapeTokens.button,
                    contentPadding = actionPadding,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("编辑账户")
                }
            }
        }
    }
}

@Composable
private fun AccountTransactionSummaryRow(
    expenseTotal: Money,
    incomeTotal: Money,
    netIncome: Money,
    hideAmount: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OmniMetric("支出", AccountAggregator.formatAmount(expenseTotal, hideAmount), Modifier.weight(1f), expenseColor())
        OmniMetric("收入", AccountAggregator.formatAmount(incomeTotal, hideAmount), Modifier.weight(1f), incomeColor())
        OmniMetric("结余", AccountAggregator.formatAmount(netIncome, hideAmount), Modifier.weight(1f), if (netIncome.minor >= 0) incomeColor() else expenseColor())
    }
}
