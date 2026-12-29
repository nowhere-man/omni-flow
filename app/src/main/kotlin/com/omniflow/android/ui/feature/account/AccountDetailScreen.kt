@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.omniflow.android.ui.feature.account

import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import androidx.compose.material3.LoadingIndicator
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.TransactionRow
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.android.ui.designsystem.tokens.accountCardGradient
import com.omniflow.android.ui.expenseColor
import com.omniflow.android.ui.incomeColor
import com.omniflow.android.ui.label
import com.omniflow.android.ui.readableContentWidth
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.hourMinuteText

@Composable
internal fun AccountDetailScreen(
    accountId: AccountId,
    viewModel: AccountViewModel,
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
    var hideAmount by remember { mutableStateOf(false) }
    var showCalibrateDialog by remember { mutableStateOf(false) }
    var showEditSheet by remember { mutableStateOf(false) }

    val account = state.account

    OmniSubPageScaffold(
        title = account?.name ?: "账户详情",
        onBack = onBack,
        actions = {
            IconButton(onClick = { hideAmount = !hideAmount }) {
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
                    onCalibrateClick = { showCalibrateDialog = true },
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
                    Surface(
                        shape = OmniShapeTokens.card,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp)) {
                            recent.forEachIndexed { index, tx ->
                                TransactionRow(
                                    iconKey = tx.categoryIconKey,
                                    title = tx.primaryCategoryName,
                                    subtitle = tx.note,
                                    amount = tx.amount,
                                    type = tx.type,
                                    timeText = tx.occurredAt.hourMinuteText(),
                                    onClick = { onOpenTransaction(tx.id) },
                                )
                                if (index < recent.lastIndex) {
                                    HorizontalDivider()
                                }
                            }
                        }
                    }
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

    if (showCalibrateDialog && account != null) {
        CalibrateBalanceDialog(
            account = account,
            onDismiss = { showCalibrateDialog = false },
            onConfirm = { newBalance, newAvailableLimit ->
                viewModel.calibrateAccountFinance(
                    accountId = accountId,
                    balance = newBalance,
                    availableLimit = newAvailableLimit,
                    profitLoss = account.profitLoss,
                )
                showCalibrateDialog = false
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
                    Text(
                        text = AccountAggregator.formatAmount(account.debt, hideAmount),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (account.debt.minor > 0L) expenseColor() else MaterialTheme.colorScheme.onSurface,
                    )
                } else {
                    Text(
                        text = if (isDualBank) "当前储蓄余额" else "当前余额",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = AccountAggregator.formatAmount(account.balance, hideAmount),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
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
                Button(
                    onClick = onCalibrateClick,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null)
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
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null)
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
        SummaryTile("支出", expenseTotal, expenseColor(), hideAmount, Modifier.weight(1f))
        SummaryTile("收入", incomeTotal, incomeColor(), hideAmount, Modifier.weight(1f))
        SummaryTile(
            "结余",
            netIncome,
            if (netIncome.minor >= 0) incomeColor() else expenseColor(),
            hideAmount,
            Modifier.weight(1f),
        )
    }
}

@Composable
private fun SummaryTile(
    label: String,
    amount: Money,
    color: androidx.compose.ui.graphics.Color,
    hideAmount: Boolean,
    modifier: Modifier,
) {
    Surface(modifier = modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                AccountAggregator.formatAmount(amount, hideAmount),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
