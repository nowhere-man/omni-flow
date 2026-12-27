package com.omniflow.android.ui.feature.reconciliation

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniSettingsGroup
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.feature.account.RoleManageSheet
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountRole
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReconciliationScreen(
    viewModel: ReconciliationViewModel,
    onBack: () -> Unit,
    onOpenAccounts: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()

    var showIncomeSheet by remember { mutableStateOf(false) }
    var showNotesSheet by remember { mutableStateOf(false) }
    var showPeriodPicker by remember { mutableStateOf(false) }
    var showRoleManageSheet by remember { mutableStateOf(false) }
    var auditTargetAccounts by remember { mutableStateOf<List<Account>?>(null) }
    var auditInitialIndex by remember { mutableStateOf(0) }

    LaunchedEffect(state.statusMessage) {
        if (state.statusMessage != null) {
            delay(3000)
            viewModel.clearStatusMessage()
        }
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Primary Mode Tabs: 月度对账 | 年度总览
            item(key = "view_mode_tabs") {
                PrimaryTabRow(
                    selectedTabIndex = state.viewMode.ordinal,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ReconciliationViewMode.entries.forEach { mode ->
                        Tab(
                            selected = state.viewMode == mode,
                            onClick = { viewModel.setViewMode(mode) },
                            text = {
                                Text(
                                    text = mode.label,
                                    fontWeight = if (state.viewMode == mode) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                        )
                    }
                }
            }

            // 2. Compact Period/Year Stepper + Role Filter Row
            item(key = "period_and_role_controls") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Period / Year Stepper Bar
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
                                    .clickable {
                                        if (state.viewMode == ReconciliationViewMode.MONTHLY) {
                                            showPeriodPicker = true
                                        }
                                    }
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

                    // Role filter chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            selected = state.selectedRoleId == null,
                            onClick = { viewModel.selectRole(null) },
                            label = { Text("家庭合并") },
                        )
                        state.roles.forEach { role ->
                            FilterChip(
                                selected = state.selectedRoleId == role.id,
                                onClick = { viewModel.selectRole(role.id) },
                                label = { Text(role.name) },
                            )
                        }
                        AssistChip(
                            onClick = { showRoleManageSheet = true },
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
            }

            // Brief status banner (e.g. after one-tap snapshot)
            state.statusMessage?.let { msg ->
                item(key = "status_banner") {
                    Surface(
                        shape = OmniShapeTokens.mediumSmall,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            if (state.viewMode == ReconciliationViewMode.MONTHLY) {
                val snapshot = state.periodSnapshot
                val itemsByAccount = snapshot?.accountItems?.associateBy { it.accountId }.orEmpty()

                // 3. Monthly Audit Progress & Quick Action Workbench Card
                item(key = "audit_progress") {
                    ReconciliationProgressCard(
                        period = state.selectedPeriod,
                        isCurrentPeriod = state.isCurrentPeriod,
                        confirmedCount = snapshot?.confirmedAccountCount ?: 0,
                        carriedForwardCount = snapshot?.carriedForwardAccountCount ?: 0,
                        totalAccountCount = state.scopedAccounts.size,
                        onSnapshotAll = viewModel::snapshotAllAccounts,
                        onStartSequentialAudit = {
                            if (state.scopedAccounts.isNotEmpty()) {
                                // Start at first unconfirmed account if any
                                val firstUnconfirmedIdx = state.scopedAccounts.indexOfFirst { acc ->
                                    val existing = itemsByAccount[acc.id]
                                    existing == null || existing.isCarriedForward
                                }.let { if (it >= 0) it else 0 }
                                auditTargetAccounts = state.scopedAccounts
                                auditInitialIndex = firstUnconfirmedIdx
                            }
                        },
                    )
                }

                if (snapshot != null) {
                    // 4. Monthly Scorecard Hero
                    item(key = "monthly_hero") {
                        MonthlyScorecardHero(
                            snapshot = snapshot,
                            selectedRoleName = state.selectedRoleId?.let(state::roleNameFor),
                            hideAmount = state.hideAmount,
                            onEditIncome = {
                                viewModel.loadLedgerIncomeReference()
                                showIncomeSheet = true
                            },
                        )
                    }

                    // 5. Account Snapshot Breakdown List (no longer a black box!)
                    if (state.scopedAccounts.isNotEmpty()) {
                        item(key = "accounts_snapshot_header") {
                            Text(
                                text = "本期账户快照明细",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }

                        item(key = "accounts_snapshot_group") {
                            OmniSettingsGroup {
                                state.scopedAccounts.forEach { acc ->
                                    item {
                                        AccountSnapshotRow(
                                            account = acc,
                                            roleName = state.roleNameFor(acc.ownerRole),
                                            item = itemsByAccount[acc.id],
                                            hideAmount = state.hideAmount,
                                            onClick = {
                                                auditTargetAccounts = listOf(acc)
                                                auditInitialIndex = 0
                                            },
                                        )
                                    }
                                }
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

                    // 6. Role Breakdown Card
                    item(key = "role_breakdown") {
                        RoleBreakdownCard(
                            snapshot = snapshot,
                            selectedRoleId = state.selectedRoleId,
                            selectedRoleName = state.selectedRoleId?.let(state::roleNameFor),
                            hideAmount = state.hideAmount,
                        )
                    }

                    // 7. Monthly Notes Card
                    item(key = "monthly_notes") {
                        ReconciliationNotesCard(
                            notes = snapshot.meta.notes,
                            onEditNotes = { showNotesSheet = true },
                        )
                    }
                }
            } else {
                // ANNUAL VIEW MODE
                state.annualReport?.let { report ->
                    // 1. Annual Summary Card
                    item(key = "annual_summary") {
                        AnnualSummaryCard(
                            report = report,
                            roles = state.roles,
                            selectedRoleId = state.selectedRoleId,
                            selectedRoleName = state.selectedRoleId?.let(state::roleNameFor),
                            hideAmount = state.hideAmount,
                        )
                    }

                    // 2. Interactive Net Worth Trend Chart
                    item(key = "ladder_chart") {
                        NetWorthLadderChart(
                            points = report.netWorthPoints,
                            hideAmount = state.hideAmount,
                        )
                    }

                    // 3. Recorded Monthly Ledger Cards (reverse chronological, hide empty months by default)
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
                                text = "${state.selectedYear}年 月度台账",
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
                        items(displayedMonths, key = { it.period }) { snap ->
                            ExpandableMonthLedgerCard(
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

    // Account Audit Sheet (Single or Sequential Batch)
    auditTargetAccounts?.let { targets ->
        val itemsByAccount = state.periodSnapshot?.accountItems?.associateBy { it.accountId }.orEmpty()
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

    // Monthly Income Sheet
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

    // Monthly Notes Sheet
    if (showNotesSheet) {
        MonthlyNotesSheet(
            period = state.selectedPeriod,
            initialNotes = state.periodSnapshot?.meta?.notes.orEmpty(),
            onDismiss = { showNotesSheet = false },
            onSave = viewModel::updateMonthlyNotes,
        )
    }

    // Period Picker Sheet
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
