package com.omniflow.android.ui.feature.reconciliation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.asRmb
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.expenseColor
import com.omniflow.android.ui.feature.account.RoleBadge
import com.omniflow.android.ui.incomeColor
import com.omniflow.android.ui.toDecimal
import com.omniflow.android.ui.toMoneyOrNull
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountSnapshotItem
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.MonthlyLedgerIncomeReference
import com.omniflow.core.domain.model.RoleId

/**
 * 单账户核对 / 连续批量盘点 BottomSheet（使用统一 OmniSheetScaffold）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountAuditSheet(
    period: String,
    isCurrentPeriod: Boolean,
    accounts: List<Account>,
    initialIndex: Int,
    existingItemsByAccountId: Map<AccountId, AccountSnapshotItem>,
    onDismiss: () -> Unit,
    onSaveAccount: (accountId: AccountId, balance: Money, availableLimit: Money?, profitLoss: Money) -> Unit,
    roles: List<AccountRole> = AccountRole.DefaultRoles,
) {
    if (accounts.isEmpty()) return

    val isBatchMode = accounts.size > 1
    var currentIndex by remember(accounts, initialIndex) {
        mutableIntStateOf(initialIndex.coerceIn(0, accounts.lastIndex))
    }
    val account = accounts[currentIndex]
    val existing = existingItemsByAccountId[account.id]
    val hasCredit = account.hasCredit
    val isInvest = account.type == AccountType.INVESTMENT
    val isBank = account.type == AccountType.BANK

    // Pre-fill from existing snapshot entry if present, otherwise from live account
    val initialAvail = existing?.entry?.availableLimit ?: account.availableLimit ?: account.creditLimit
    val initialBal = when {
        existing == null -> account.balance
        isInvest -> existing.entry.investment
        else -> existing.entry.deposit
    }
    val initialPl = existing?.entry?.profitLoss ?: account.profitLoss

    var availText by remember(account.id, currentIndex) { mutableStateOf(initialAvail.toDecimal()) }
    var balanceText by remember(account.id, currentIndex) { mutableStateOf(initialBal.toDecimal()) }
    var plText by remember(account.id, currentIndex) { mutableStateOf(initialPl.toDecimal()) }

    val isLast = currentIndex >= accounts.lastIndex

    OmniSheetScaffold(
        title = if (isBatchMode) "逐项核对 ($period)" else "核对账户 ($period)",
        onDismiss = onDismiss,
        trailingAction = {
            if (isBatchMode) {
                Surface(
                    shape = OmniShapeTokens.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "${currentIndex + 1} / ${accounts.size}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        },
    ) {
        if (isBatchMode) {
            LinearProgressIndicator(
                progress = { (currentIndex + 1).toFloat() / accounts.size.toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(OmniShapeTokens.extraSmall),
                strokeCap = StrokeCap.Round,
            )
        }

        // Account info header
        Surface(
            shape = OmniShapeTokens.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    RoleBadge(
                        roleId = account.ownerRole,
                        roleName = AccountRole.displayNameFor(account.ownerRole, roles),
                    )
                }
                Text(
                    text = if (isCurrentPeriod) {
                        "保存后同步更新当前账户余额并写入 $period 快照"
                    } else {
                        "补录历史账期：仅更新 $period 快照，不影响当前实时余额"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                existing?.previousNetValue?.let { prev ->
                    Text(
                        text = "上期快照净值：${prev.asRmb()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        if (isInvest) {
            OutlinedTextField(
                value = balanceText,
                onValueChange = { balanceText = it },
                label = { Text("当前持仓总市值（元）") },
                placeholder = { Text("0.00") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = OmniShapeTokens.textField,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = plText,
                onValueChange = { plText = it },
                label = { Text("累计盈亏（元，可选）") },
                placeholder = { Text("0.00") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = OmniShapeTokens.textField,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            OutlinedTextField(
                value = balanceText,
                onValueChange = { balanceText = it },
                label = { Text(if (hasCredit) "储蓄期末余额（元，无储蓄留空）" else "期末余额（元）") },
                placeholder = { Text("0.00") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = OmniShapeTokens.textField,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (isBank && hasCredit) {
            Text(
                text = "信用卡授信总额度：${account.creditLimit.asRmb()}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
            )
            OutlinedTextField(
                value = availText,
                onValueChange = { availText = it },
                label = { Text("信用卡当前可用额度（元）") },
                placeholder = { Text("如 10000.00") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = OmniShapeTokens.textField,
                modifier = Modifier.fillMaxWidth(),
            )
            val avail = availText.toMoneyOrNull()
            if (avail != null) {
                val debtMinor = (account.creditLimit.minor - avail.minor).coerceAtLeast(0L)
                Text(
                    text = "自动计算本期欠款：${Money(debtMinor).asRmb()}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (debtMinor > 0) expenseColor() else incomeColor(),
                )
            }
        }

        // Real-time delta preview against previous period
        val previewDeposit = if (balanceText.trim().isEmpty()) Money.Zero else balanceText.toMoneyOrNull()
        val previewDebtMinor = if (isBank && hasCredit) {
            val a = availText.toMoneyOrNull()
            if (a != null) (account.creditLimit.minor - a.minor).coerceAtLeast(0L) else null
        } else {
            0L
        }
        val previewNet: Money? = if (previewDeposit != null && previewDebtMinor != null) {
            Money(previewDeposit.minor - previewDebtMinor)
        } else {
            null
        }
        val prevNet = existing?.previousNetValue
        if (previewNet != null && prevNet != null) {
            val delta = previewNet - prevNet
            val isPos = delta.minor >= 0L
            Text(
                text = "较上期变动：${if (isPos) "+" else ""}${delta.asRmb()}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isPos) incomeColor() else expenseColor(),
            )
        }

        // Custom footer action bar supporting sequential "保存并下一项"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isBatchMode && !isLast) {
                TextButton(
                    onClick = { currentIndex++ },
                    shape = OmniShapeTokens.button,
                ) {
                    Text("跳过")
                }
                Spacer(Modifier.width(8.dp))
            } else {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = OmniShapeTokens.button,
                ) {
                    Text("取消")
                }
                Spacer(Modifier.width(8.dp))
            }

            Button(
                onClick = {
                    val bal = balanceText.toMoneyOrNull() ?: Money.Zero
                    val avail = if (isBank && hasCredit) {
                        availText.toMoneyOrNull() ?: account.creditLimit
                    } else {
                        null
                    }
                    val pl = if (isInvest) plText.toMoneyOrNull() ?: Money.Zero else Money.Zero
                    onSaveAccount(account.id, bal, avail, pl)
                    if (isBatchMode && !isLast) {
                        currentIndex++
                    } else {
                        onDismiss()
                    }
                },
                shape = OmniShapeTokens.button,
            ) {
                Text(
                    when {
                        isBatchMode && !isLast -> "保存并下一项"
                        isBatchMode -> "保存并完成"
                        else -> "确认保存"
                    },
                )
            }
        }
    }
}

/**
 * 月度收入录入 BottomSheet（按动态角色录入，支持多笔追加累加 + 记账流水参考一键填入）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MonthlyIncomeSheet(
    period: String,
    roles: List<AccountRole>,
    initialRoleIncomes: Map<RoleId, Money>,
    ledgerRef: MonthlyLedgerIncomeReference?,
    onDismiss: () -> Unit,
    onSave: (Map<RoleId, Money>) -> Unit,
) {
    val incomeInputs = remember(period, roles, initialRoleIncomes) {
        androidx.compose.runtime.mutableStateMapOf<RoleId, String>().apply {
            roles.forEach { role ->
                val amount = initialRoleIncomes[role.id] ?: Money.Zero
                put(role.id, if (amount.minor != 0L) amount.toDecimal() else "")
            }
        }
    }
    var quickRoleId by remember(roles) { mutableStateOf(roles.firstOrNull()?.id.orEmpty()) }
    var quickAddText by remember { mutableStateOf("") }

    OmniSheetScaffold(
        title = "$period 收入",
        onDismiss = onDismiss,
        onSave = {
            val result = buildMap {
                roles.forEach { role ->
                    val parsed = incomeInputs[role.id]?.toMoneyOrNull() ?: Money.Zero
                    if (parsed.minor != 0L) put(role.id, parsed)
                }
            }
            onSave(result)
            onDismiss()
        },
        saveText = "保存",
    ) {
        // 快捷追加一笔收入（支持工资/奖金/副业等多笔多次累加）
        if (roles.isNotEmpty()) {
            Surface(
                shape = OmniShapeTokens.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "追加一笔收入",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (roles.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            roles.forEach { role ->
                                val selected = quickRoleId == role.id
                                Surface(
                                    onClick = { quickRoleId = role.id },
                                    shape = CircleShape,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                ) {
                                    Text(
                                        text = role.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = quickAddText,
                            onValueChange = { quickAddText = it },
                            placeholder = { Text("输入单笔金额，可多次累加") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = OmniShapeTokens.textField,
                            modifier = Modifier.weight(1f),
                        )
                        val delta = quickAddText.toMoneyOrNull()
                        FilledTonalButton(
                            onClick = {
                                if (delta != null && delta.minor > 0L && quickRoleId.isNotEmpty()) {
                                    val current = incomeInputs[quickRoleId]?.toMoneyOrNull() ?: Money.Zero
                                    incomeInputs[quickRoleId] = (current + delta).toDecimal()
                                    quickAddText = ""
                                }
                            },
                            enabled = delta != null && delta.minor > 0L,
                            shape = OmniShapeTokens.button,
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("累加")
                        }
                    }
                }
            }
        }

        if (ledgerRef != null && ledgerRef.totalIncome.minor > 0L) {
            val refDetails = roles.mapNotNull { role ->
                val amount = ledgerRef.incomeFor(role.id)
                if (amount.minor > 0L) "${role.name} ${amount.asRmb()}" else null
            }.joinToString(" · ")
            Surface(
                shape = OmniShapeTokens.medium,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Column {
                            Text(
                                text = "记账流水参考：${ledgerRef.totalIncome.asRmb()}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            if (refDetails.isNotEmpty()) {
                                Text(
                                    text = refDetails,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            roles.forEach { role ->
                                val amount = ledgerRef.incomeFor(role.id)
                                incomeInputs[role.id] = if (amount.minor != 0L) amount.toDecimal() else ""
                            }
                        },
                        shape = OmniShapeTokens.button,
                    ) {
                        Text("填入")
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

        roles.forEach { role ->
            OutlinedTextField(
                value = incomeInputs[role.id].orEmpty(),
                onValueChange = { incomeInputs[role.id] = it },
                label = { Text("${role.name} 本月总收入（元）") },
                placeholder = { Text("0.00") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = OmniShapeTokens.textField,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * 月份/年份选择器 BottomSheet（3×4 网格，直观标示已对账月份绿点）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PeriodPickerSheet(
    selectedYear: Int,
    selectedPeriod: String,
    currentPeriod: String,
    recordedPeriods: Set<String>,
    onDismiss: () -> Unit,
    onSelectPeriod: (String) -> Unit,
) {
    var displayYear by remember(selectedYear) { mutableIntStateOf(selectedYear) }

    OmniSheetScaffold(
        title = "选择对账月份",
        onDismiss = onDismiss,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { displayYear-- }) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "上一年")
            }
            Text(
                text = "${displayYear}年",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            IconButton(onClick = { displayYear++ }) {
                Icon(Icons.Default.ChevronRight, contentDescription = "下一年")
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (0..2).forEach { rowIdx ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    (1..4).forEach { colIdx ->
                        val month = rowIdx * 4 + colIdx
                        val period = "$displayYear-${month.toString().padStart(2, '0')}"
                        val isSelected = period == selectedPeriod
                        val isRecorded = period in recordedPeriods
                        val isCurrent = period == currentPeriod

                        val bgColor = when {
                            isSelected -> MaterialTheme.colorScheme.primary
                            isCurrent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                        val textColor = when {
                            isSelected -> MaterialTheme.colorScheme.onPrimary
                            isCurrent -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSurface
                        }

                        Surface(
                            shape = OmniShapeTokens.mediumSmall,
                            color = bgColor,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable {
                                    onSelectPeriod(period)
                                    onDismiss()
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = "${month}月",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSelected || isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        color = textColor,
                                    )
                                    if (isRecorded) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isSelected) MaterialTheme.colorScheme.onPrimary else incomeColor(),
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(incomeColor()),
            )
            Text(
                text = "圆点表示已有对账记录，可任意选择历史月份进行补录或复盘",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
