package com.omniflow.android.ui.feature.account

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.OmniTextField
import com.omniflow.android.ui.asRmb
import com.omniflow.android.ui.designsystem.components.OmniConfirmSheet
import com.omniflow.android.ui.designsystem.components.OmniExpressiveSwitch
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.android.ui.designsystem.tokens.BrandIcons
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.expenseColor
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.android.ui.designsystem.tokens.listItemContainerColor
import com.omniflow.android.ui.label
import com.omniflow.android.ui.toDecimal
import com.omniflow.android.ui.toMoneyOrNull
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.RoleId

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun AccountSheet(
    account: Account?,
    roles: List<AccountRole> = AccountRole.DefaultRoles,
    defaultRoleId: RoleId? = null,
    onDismiss: () -> Unit,
    onDelete: ((AccountId) -> Unit)? = null,
    onSave: (
        name: String,
        type: AccountType,
        icon: String,
        note: String?,
        balance: Money,
        included: Boolean,
        roleId: RoleId,
        creditLimit: Money,
        availableLimit: Money?,
    ) -> Unit,
) {
    var name by remember(account) { mutableStateOf(account?.name.orEmpty()) }
    var type by remember(account) { mutableStateOf(account?.type ?: AccountType.BANK) }
    var roleId by remember(account, roles, defaultRoleId) {
        mutableStateOf(
            account?.ownerRole
                ?: defaultRoleId?.takeIf { id -> roles.any { it.id == id } }
                ?: roles.firstOrNull()?.id
                ?: AccountRole.DEFAULT_HUSBAND_ID,
        )
    }
    var iconChosen by remember(account) { mutableStateOf(account != null) }
    var icon by remember(account) {
        val matchedBrand = account?.let { BrandIcons.findBrandOption(it.iconKey, it.name)?.key }
        mutableStateOf(matchedBrand ?: "brand_wallet")
    }
    var note by remember(account) { mutableStateOf(account?.note.orEmpty()) }
    var balance by remember(account) {
        mutableStateOf(
            account?.balance?.takeIf { it.minor != 0L }?.toDecimal().orEmpty(),
        )
    }
    var creditEnabled by remember(account) { mutableStateOf(account?.hasCredit == true) }
    var creditLimitStr by remember(account) {
        mutableStateOf(if ((account?.creditLimit?.minor ?: 0L) > 0L) account?.creditLimit?.toDecimal().orEmpty() else "")
    }
    var availableLimitStr by remember(account) {
        mutableStateOf(account?.availableLimit?.toDecimal().orEmpty())
    }
    var included by remember(account) { mutableStateOf(account?.includeInTotalAssets ?: true) }
    var balanceError by remember(account) { mutableStateOf<String?>(null) }
    var creditLimitError by remember(account) { mutableStateOf<String?>(null) }
    var availableLimitError by remember(account) { mutableStateOf<String?>(null) }
    var confirmDelete by remember(account) { mutableStateOf(false) }

    OmniSheetScaffold(
        title = if (account == null) "新建账户" else "编辑账户",
        onDismiss = onDismiss,
        onSave = {
            // 余额改为非必填：留空默认为 0；填了非空值才校验格式
            val trimmedBalance = balance.trim()
            val parsedBalance = if (trimmedBalance.isEmpty()) Money.Zero else trimmedBalance.toMoneyOrNull()

            val useCredit = type == AccountType.BANK && creditEnabled
            val trimmedLimit = creditLimitStr.trim()
            val trimmedAvail = availableLimitStr.trim()
            val parsedLimit = if (!useCredit) {
                Money.Zero
            } else {
                trimmedLimit.toMoneyOrNull()
            }
            val parsedAvail = if (!useCredit) {
                null
            } else if (trimmedAvail.isEmpty()) {
                parsedLimit
            } else {
                trimmedAvail.toMoneyOrNull()
            }

            var hasError = false
            if (parsedBalance == null) {
                balanceError = "请输入有效余额，最多两位小数"
                hasError = true
            } else {
                balanceError = null
            }
            if (useCredit && (parsedLimit == null || parsedLimit.minor <= 0L)) {
                creditLimitError = "开启信用卡后请填写大于 0 的授信总额度"
                hasError = true
            } else {
                creditLimitError = null
            }
            if (useCredit && parsedAvail != null && parsedLimit != null && parsedLimit > Money.Zero && Account.creditDebtOrNull(parsedLimit, parsedAvail) == null) {
                availableLimitError = "可用额度不能超过总额度"
                hasError = true
            } else if (useCredit && trimmedAvail.isNotEmpty() && parsedAvail == null) {
                availableLimitError = "请输入有效可用额度，最多两位小数"
                hasError = true
            } else {
                availableLimitError = null
            }

            if (!hasError && parsedBalance != null && parsedLimit != null) {
                onSave(
                    name.trim(),
                    type,
                    icon,
                    note.trim().ifBlank { null },
                    parsedBalance,
                    included,
                    roleId,
                    parsedLimit,
                    parsedAvail,
                )
            }
        },
        saveEnabled = name.isNotBlank(),
    ) {
        OmniTextField(name, {
            name = it
            if (!iconChosen) icon = BrandIcons.findBrandOption(null, it)?.key ?: "brand_wallet"
        }, label = "账户名称", placeholder = "如 招商银行、支付宝")

        Text("所属角色", style = MaterialTheme.typography.labelLarge)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            roles.forEach { entry ->
                FilterChip(
                    selected = roleId == entry.id,
                    onClick = { roleId = entry.id },
                    label = { Text(entry.name) },
                )
            }
        }

        Text("类型", style = MaterialTheme.typography.labelLarge)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AccountType.entries.forEach { entry ->
                FilterChip(
                    selected = type == entry,
                    onClick = {
                        type = entry
                        if (entry != AccountType.BANK) {
                            creditEnabled = false
                            creditLimitError = null
                            availableLimitError = null
                        }
                    },
                    label = { Text(entry.label) },
                )
            }
        }

        OmniTextField(
            value = balance,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            onValueChange = { balance = it; balanceError = null },
            label = when (type) {
                AccountType.BANK -> "储蓄余额（选填）"
                AccountType.INVESTMENT -> "证券持仓市值（选填）"
                else -> "当前余额（选填）"
            },
            placeholder = "0.00，可先不填",
            supportingText = balanceError,
            isError = balanceError != null,
        )

        // 仅银行账户开放「包含信用卡 / 授信额度」开关，同一银行同时支持储蓄与信用
        if (type == AccountType.BANK) {
            Surface(
                shape = OmniShapeTokens.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "包含信用卡 / 授信额度",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "同一家银行既有储蓄卡又有信用卡时开启，无需建两个账户",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OmniExpressiveSwitch(
                        checked = creditEnabled,
                        onCheckedChange = {
                            creditEnabled = it
                            if (!it) {
                                creditLimitError = null
                                availableLimitError = null
                            }
                        },
                    )
                }
            }

            AnimatedVisibility(
                visible = creditEnabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OmniTextField(
                        value = creditLimitStr,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        onValueChange = { creditLimitStr = it; creditLimitError = null; availableLimitError = null },
                        label = "信用卡总授信额度",
                        placeholder = "如 100000.00",
                        supportingText = creditLimitError,
                        isError = creditLimitError != null,
                    )
                    OmniTextField(
                        value = availableLimitStr,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        onValueChange = { availableLimitStr = it; availableLimitError = null },
                        label = "当前可用额度（选填）",
                        placeholder = "留空默认满额可用（0 欠款）",
                        supportingText = availableLimitError,
                        isError = availableLimitError != null,
                    )
                    val lim = creditLimitStr.trim().toMoneyOrNull()
                    val avail = availableLimitStr.trim().toMoneyOrNull()
                    Account.creditDebtOrNull(lim, avail)?.let { computedDebt ->
                        Text(
                            text = "当前待还 = 总额度 - 可用额度：${computedDebt.asRmb()}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = if (computedDebt.minor > 0L) expenseColor() else incomeColor(),
                        )
                    }
                }
            }
        }

        Text("图标", style = MaterialTheme.typography.labelLarge)
        BrandIconPickerGrid(selectedKey = icon, onSelect = { icon = it; iconChosen = true })

        OmniTextField(note, { note = it }, label = "备注（可选）")

        Surface(
            shape = OmniShapeTokens.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "计入总资产",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "关闭后该账户不参与净资产统计",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OmniExpressiveSwitch(checked = included, onCheckedChange = { included = it })
            }
        }

        if (account != null && onDelete != null) {
            TextButton(onClick = { confirmDelete = true }) {
                Text("删除账户", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (confirmDelete && account != null && onDelete != null) {
        OmniConfirmSheet(
            title = "删除账户“${account.name}”？",
            message = "有流水时请先迁移。删除账户会同时删除该账户的对账记录，保留月度收入和备注。此操作无法撤销。",
            onDismiss = { confirmDelete = false },
            onConfirm = { confirmDelete = false; onDelete(account.id) },
        )
    }
}

@Composable
private fun BrandIconPickerGrid(
    selectedKey: String,
    onSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BrandIcons.AccountBrandOptions.chunked(4).forEach { rowBrands ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowBrands.forEach { brand ->
                    val isSelected = selectedKey == brand.key
                    Surface(
                        shape = OmniShapeTokens.mediumSmall,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = if (isSelected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .clip(OmniShapeTokens.mediumSmall)
                            .clickable { onSelect(brand.key) },
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Image(
                                painter = painterResource(id = brand.drawableRes),
                                contentDescription = brand.label,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(OmniShapeTokens.small),
                            )
                            Text(
                                text = brand.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                repeat(4 - rowBrands.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun BalanceAdjustmentSheet(
    account: Account,
    onDismiss: () -> Unit,
    onConfirm: (balance: Money, availableLimit: Money?) -> Unit,
) {
    val hasCredit = account.hasCredit
    val showBalanceField = !account.isCreditOnly
    var balanceText by remember(account) {
        mutableStateOf(account.balance.toDecimal())
    }
    var availableText by remember(account) {
        mutableStateOf((account.availableLimit ?: account.creditLimit).toDecimal())
    }
    var balanceError by remember { mutableStateOf<String?>(null) }
    var availError by remember { mutableStateOf<String?>(null) }

    OmniSheetScaffold(
        title = when {
            account.isCreditOnly -> "调整「${account.name}」可用额度"
            hasCredit -> "调整「${account.name}」余额与额度"
            else -> "调整「${account.name}」余额"
        },
        onDismiss = onDismiss,
        saveText = "确认",
        onSave = {
            val parsedBal = if (showBalanceField) {
                val t = balanceText.trim()
                if (t.isEmpty()) Money.Zero else t.toMoneyOrNull()
            } else {
                Money.Zero
            }
            val parsedAvail = if (hasCredit) {
                val t = availableText.trim()
                if (t.isEmpty()) account.creditLimit else t.toMoneyOrNull()
            } else {
                null
            }
            if (showBalanceField && parsedBal == null) {
                balanceError = "请输入有效余额"
            } else if (hasCredit && parsedAvail == null) {
                availError = "请输入有效可用额度"
            } else if (parsedAvail != null && Account.creditDebtOrNull(account.creditLimit, parsedAvail) == null) {
                availError = "可用额度不能超过总额度"
            } else if (parsedBal != null) {
                onConfirm(parsedBal, parsedAvail)
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = when {
                    hasCredit -> "直接输入最新的实际金额，系统将同步更新账户余额与信用卡待还。"
                    else -> "输入当前实际余额，系统将直接同步账户余额。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (showBalanceField) {
                OmniTextField(
                    value = balanceText,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    onValueChange = { balanceText = it; balanceError = null },
                    label = if (hasCredit) "当前储蓄余额" else "实际余额",
                    placeholder = "0.00",
                    supportingText = balanceError,
                    isError = balanceError != null,
                )
            }
            if (hasCredit) {
                OmniTextField(
                    value = availableText,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    onValueChange = { availableText = it; availError = null },
                    label = "信用卡当前可用额度",
                    placeholder = account.creditLimit.toDecimal(),
                    supportingText = availError,
                    isError = availError != null,
                )
                val parsedAvail = availableText.trim().toMoneyOrNull()
                Account.creditDebtOrNull(account.creditLimit, parsedAvail)?.let { debt ->
                    Text(
                        text = "授信总额 ${account.creditLimit.asRmb()} · 当前待还 ${debt.asRmb()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (debt.minor > 0L) expenseColor() else incomeColor(),
                    )
                }
            }
        }
    }
}
