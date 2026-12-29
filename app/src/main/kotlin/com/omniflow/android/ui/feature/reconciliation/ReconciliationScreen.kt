@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.omniflow.android.ui.feature.reconciliation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniChoice
import com.omniflow.android.ui.designsystem.components.OmniChoiceRow
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniSettingsGroup
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.android.ui.designsystem.components.segmentedItemShape
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.expenseColor
import com.omniflow.android.ui.feature.account.RoleFilterRow
import com.omniflow.android.ui.feature.asset.AssetAccountSectionHeader
import com.omniflow.android.ui.incomeColor
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.AccountSnapshotItem
import com.omniflow.core.domain.model.Money

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReconciliationScreen(
    viewModel: ReconciliationViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAccounts: () -> Unit = {},
) {
    val state by viewModel.state.collectAsState()

    var showIncomeSheet by remember { mutableStateOf(false) }
    var showPeriodPicker by remember { mutableStateOf(false) }
    var auditTargetAccounts by remember { mutableStateOf<List<Account>?>(null) }
    var auditInitialIndex by remember { mutableIntStateOf(0) }
    val itemsByAccount = remember(state.periodSnapshot?.accountItems) {
        state.periodSnapshot?.accountItems?.associateBy { it.accountId }.orEmpty()
    }
    val auditAccount: (Account) -> Unit = { account ->
        auditTargetAccounts = listOf(account)
        auditInitialIndex = 0
    }

    OmniSubPageScaffold(
        title = "对账中心",
        onBack = onBack,
        actions = {
            IconButton(onClick = viewModel::toggleHideAmount) {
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
                .padding(horizontal = OmniSpacingTokens.pageHorizontal),
            contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(if (state.viewMode == ReconciliationViewMode.MONTHLY) 12.dp else OmniSpacingTokens.intraGroupSpacing),
        ) {
            item(key = "view_mode_tabs") {
                val modes = ReconciliationViewMode.entries
                OmniChoiceRow(Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { index, mode ->
                        OmniChoice(
                            selected = state.viewMode == mode,
                            onClick = { viewModel.setViewMode(mode) },
                            index = index, count = modes.size,
                        ) {
                            Text(
                                text = mode.label,
                                fontWeight = if (state.viewMode == mode) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }

            item(key = "period_and_role_controls") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = OmniShapeTokens.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    if (state.viewMode == ReconciliationViewMode.MONTHLY) {
                                        viewModel.shiftMonth(-1)
                                    } else {
                                        viewModel.selectYear(state.selectedYear - 1)
                                    }
                                },
                            ) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = "上一期")
                            }

                            Row(
                                modifier = Modifier
                                    .then(
                                        if (state.viewMode == ReconciliationViewMode.MONTHLY) {
                                            Modifier.clickable { showPeriodPicker = true }
                                        } else Modifier,
                                    )
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = if (state.viewMode == ReconciliationViewMode.MONTHLY) {
                                        state.selectedPeriod
                                    } else {
                                        "${state.selectedYear}年"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (state.viewMode == ReconciliationViewMode.MONTHLY && !state.isCurrentPeriod) {
                                    Surface(
                                        shape = OmniShapeTokens.extraSmall,
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                    ) {
                                        Text(
                                            text = "历史账期",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = {
                                    if (state.viewMode == ReconciliationViewMode.MONTHLY) {
                                        viewModel.shiftMonth(1)
                                    } else {
                                        viewModel.selectYear(state.selectedYear + 1)
                                    }
                                },
                            ) {
                                Icon(Icons.Default.ChevronRight, contentDescription = "下一期")
                            }
                        }
                    }

                    RoleFilterRow(
                        roles = state.roles,
                        selectedRoleId = state.selectedRoleId,
                        onSelectRole = viewModel::selectRole,
                        allLabel = "全部",
                    )
                }
            }

            state.error?.let { error ->
                item("error") { Text(error, color = MaterialTheme.colorScheme.error) }
            }
            if (state.viewMode == ReconciliationViewMode.MONTHLY) {
                val snapshot = state.periodSnapshot
                val assetAccounts = state.scopedAccounts
                    .filter { !it.isCreditOnly }
                    .sortedByDescending { acc -> itemsByAccount[acc.id]?.netValue?.minor ?: acc.balance.minor }
                val liabilityAccounts = state.scopedAccounts
                    .filter { it.isCreditOnly }
                    .sortedByDescending { acc -> itemsByAccount[acc.id]?.entry?.debt?.minor ?: acc.debt.minor }
                val orderedAccounts = assetAccounts + liabilityAccounts

                item(key = "monthly_reconciliation_card") {
                    MonthlyReconciliationCard(
                        snapshot = snapshot,
                        totalAccountCount = orderedAccounts.size,
                        hideAmount = state.hideAmount,
                        onEditIncome = {
                            viewModel.loadLedgerIncomeReference()
                            showIncomeSheet = true
                        },
                        onStartSequentialAudit = {
                            if (orderedAccounts.isNotEmpty()) {
                                val firstUnconfirmedIdx = orderedAccounts.indexOfFirst { acc ->
                                    val existing = itemsByAccount[acc.id]
                                    existing == null || existing.isCarriedForward
                                }.let { if (it >= 0) it else 0 }
                                auditTargetAccounts = orderedAccounts
                                auditInitialIndex = firstUnconfirmedIdx
                            }
                        },
                    )
                }

                if (snapshot != null && snapshot.isRecorded) {
                    item(key = "period_asset_composition") {
                        PeriodAssetCompositionCard(
                            snapshot = snapshot,
                            hideAmount = state.hideAmount,
                        )
                    }
                }

                if (orderedAccounts.isNotEmpty()) {
                    if (assetAccounts.isNotEmpty()) {
                        val assetTotal = Money(
                            assetAccounts.sumOf { acc ->
                                (itemsByAccount[acc.id]?.netValue?.minor ?: acc.balance.minor).coerceAtLeast(0L)
                            },
                        )
                        item(key = "accounts_asset_header") {
                            AssetAccountSectionHeader(
                                title = "资产",
                                subtotalText = AccountAggregator.formatAmount(assetTotal, state.hideAmount),
                                subtotalColor = incomeColor(),
                            )
                        }
                        item(key = "accounts_asset_group") {
                            AccountSnapshotGroup(assetAccounts, itemsByAccount, state, auditAccount)
                        }
                    }

                    if (liabilityAccounts.isNotEmpty()) {
                        val liabilityTotal = Money(
                            liabilityAccounts.sumOf { acc ->
                                itemsByAccount[acc.id]?.entry?.debt?.minor ?: acc.debt.minor
                            },
                        )
                        item(key = "accounts_liability_header") {
                            AssetAccountSectionHeader(
                                title = "负债",
                                subtotalText = if (liabilityTotal.minor > 0L) {
                                    "欠款 ${AccountAggregator.formatAmount(liabilityTotal, state.hideAmount)}"
                                } else {
                                    "无欠款"
                                },
                                subtotalColor = if (liabilityTotal.minor > 0L) expenseColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        item(key = "accounts_liability_group") {
                            AccountSnapshotGroup(liabilityAccounts, itemsByAccount, state, auditAccount)
                        }
                    }
                } else {
                    item(key = "no_accounts_empty") {
                        OmniEmptyState(
                            status = "暂无可对账账户",
                            value = "",
                            actionLabel = "去管理账户",
                            onAction = onOpenAccounts,
                        )
                    }
                }
            } else {
                if (state.annualReport == null && state.error == null) {
                    item("annual_loading") {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            LoadingIndicator()
                        }
                    }
                }
                state.annualReport?.let { report ->
                    item(key = "annual_summary") {
                        AnnualSummaryCard(
                            modifier = Modifier.padding(vertical = 10.dp),
                            report = report,
                            roles = state.roles,
                            selectedRoleId = state.selectedRoleId,
                            hideAmount = state.hideAmount,
                        )
                    }

                    item(key = "ladder_chart") {
                        NetWorthLadderChart(
                            monthlySnapshots = report.monthlySnapshots,
                            hideAmount = state.hideAmount,
                        )
                    }

                    val displayedMonths = if (state.showUnrecordedMonthsInAnnual) {
                        report.monthlySnapshots.reversed()
                    } else {
                        report.monthlySnapshots.filter { it.isRecorded }.reversed()
                    }

                    item(key = "ledger_cards_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${state.selectedYear}年 概览",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            TextButton(
                                onClick = viewModel::toggleShowUnrecordedMonths,
                                shape = OmniShapeTokens.button,
                            ) {
                                Text(
                                    text = if (state.showUnrecordedMonthsInAnnual) "仅看已对账" else "显示全部月份",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }

                    if (displayedMonths.isEmpty()) {
                        item(key = "annual_empty") {
                            OmniEmptyState(
                                status = "${state.selectedYear}年暂无对账记录",
                                value = "",
                                actionLabel = "去本月对账",
                                onAction = {
                                    viewModel.selectPeriod(state.currentPeriod)
                                    viewModel.setViewMode(ReconciliationViewMode.MONTHLY)
                                },
                            )
                        }
                    } else {
                        itemsIndexed(displayedMonths, key = { _, month -> month.period }) { index, snap ->
                            ExpandableMonthLedgerCard(
                                shape = segmentedItemShape(index, displayedMonths.lastIndex),
                                snapshot = snap,
                                hideAmount = state.hideAmount,
                                onSelect = {
                                    viewModel.selectPeriod(snap.period)
                                    viewModel.setViewMode(ReconciliationViewMode.MONTHLY)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    auditTargetAccounts?.let { targets ->
        AccountAuditSheet(
            period = state.selectedPeriod,
            isCurrentPeriod = state.isCurrentPeriod,
            accounts = targets,
            roles = state.roles,
            initialIndex = auditInitialIndex,
            existingItemsByAccountId = itemsByAccount,
            onDismiss = { auditTargetAccounts = null },
            onSaveAccount = { accountId, balance, availableLimit, profitLoss ->
                viewModel.recordAccountAudit(
                    accountId = accountId,
                    balance = balance,
                    availableLimit = availableLimit,
                    profitLoss = profitLoss,
                )
            },
        )
    }

    if (showIncomeSheet) {
        val snap = state.periodSnapshot
        MonthlyIncomeSheet(
            period = state.selectedPeriod,
            roles = state.roles,
            initialRoleIncomes = snap?.meta?.roleIncomes.orEmpty(),
            ledgerRef = state.ledgerIncomeRef,
            onDismiss = { showIncomeSheet = false },
            onSave = viewModel::updateMonthlyIncome,
        )
    }

    if (showPeriodPicker) {
        PeriodPickerSheet(
            selectedYear = state.selectedYear,
            selectedPeriod = state.selectedPeriod,
            currentPeriod = state.currentPeriod,
            recordedPeriods = state.recordedPeriods,
            onDismiss = { showPeriodPicker = false },
            onSelectPeriod = viewModel::selectPeriod,
        )
    }
}

@Composable
private fun AccountSnapshotGroup(
    accounts: List<Account>,
    itemsByAccount: Map<AccountId, AccountSnapshotItem>,
    state: ReconciliationUiState,
    onAudit: (Account) -> Unit,
) {
    OmniSettingsGroup {
        accounts.forEach { account ->
            item {
                AccountSnapshotRow(
                    account = account,
                    roleName = state.roleNameFor(account.ownerRole),
                    item = itemsByAccount[account.id],
                    hideAmount = state.hideAmount,
                    onClick = { onAudit(account) },
                )
            }
        }
    }
}
