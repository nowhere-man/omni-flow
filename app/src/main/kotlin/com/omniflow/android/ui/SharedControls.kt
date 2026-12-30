package com.omniflow.android.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.R
import com.omniflow.android.ui.designsystem.components.AutoSizeNumber
import com.omniflow.android.ui.designsystem.components.OmniBarSegment
import com.omniflow.android.ui.designsystem.components.OmniMetric
import com.omniflow.android.ui.designsystem.components.OmniSegmentBar
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.designsystem.tokens.expenseColor
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.android.ui.feature.ledger.LedgerCoverPickerSheet
import com.omniflow.core.domain.model.Ledger
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.Money
import com.omniflow.core.parser.ImportFormat

/**
 * 账本选择药丸。首页、统计、记账页都是「账本单独占一行」，
 * 三个页面共用同一个控件，样式和点击区域才不会各写一套。
 */
@Composable
internal fun LedgerScopePill(
    ledgers: List<Ledger>,
    selectedId: String?,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    onSelected: (String) -> Unit,
) {
    LedgerScopePill(
        label = ledgers.find { it.id == selectedId }?.name ?: "选择账本",
        ledgers = ledgers,
        onAll = null,
        onSelected = { onSelected(it.id) },
        modifier = Modifier.padding(contentPadding),
        selectedLedgerId = selectedId,
    )
}

@Composable
internal fun LedgerScopePill(
    label: String,
    ledgers: List<Ledger>,
    onAll: (() -> Unit)?,
    onSelected: (Ledger) -> Unit,
    modifier: Modifier = Modifier,
    selectedLedgerId: String? = null,
    isAllSelected: Boolean = false,
) {
    var showPicker by remember { mutableStateOf(false) }
    Box(modifier) {
        Surface(
            onClick = { showPicker = true },
            modifier = Modifier.heightIn(min = 48.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                Modifier.padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.MenuBook, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Default.ExpandMore, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (showPicker) {
        LedgerCoverPickerSheet(
            ledgers = ledgers,
            selectedLedgerId = selectedLedgerId,
            isAllSelected = isAllSelected,
            onSelectAll = onAll,
            onSelectLedger = onSelected,
            onDismiss = { showPicker = false },
        )
    }
}

@Composable
internal fun LedgerScopePill(
    scope: LedgerScope,
    ledgers: List<Ledger>,
    onScope: (LedgerScope) -> Unit,
    modifier: Modifier = Modifier,
) = LedgerScopePill(
    label = when (scope) {
        LedgerScope.All -> "所有账本"
        is LedgerScope.Single -> ledgers.firstOrNull { it.id == scope.ledgerId }?.name ?: "账本"
    },
    ledgers = ledgers,
    onAll = { onScope(LedgerScope.All) },
    onSelected = { onScope(LedgerScope.Single(it.id)) },
    modifier = modifier,
    selectedLedgerId = (scope as? LedgerScope.Single)?.ledgerId,
    isAllSelected = scope is LedgerScope.All,
)

/** 周期切换：两个箭头顶在两端，标签居中，首页和统计页同一套。 */
@Composable
internal fun RangeStepper(
    label: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    onLabel: (() -> Unit)? = null,
    onReset: (() -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrevious) {
            Icon(Icons.Default.ArrowBackIosNew, "上一个周期", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val text = @Composable {
            AutoSizeNumber(
                label,
                textAlign = TextAlign.Center,
                style = OmniTypographyTokens.titleRow,
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                if (onLabel == null) {
                    Box(Modifier.weight(1f, fill = false)) { text() }
                } else {
                    Surface(
                        onClick = onLabel,
                        shape = CircleShape,
                        color = Color.Transparent,
                        modifier = Modifier.weight(1f, fill = false),
                    ) {
                        Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) { text() }
                    }
                }
                if (onReset != null) {
                    IconButton(onClick = onReset) {
                        Icon(
                            imageVector = Icons.Default.Today,
                            contentDescription = "回到当前",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
        IconButton(onClick = onNext) {
            Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, "下一个周期", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun SummaryCardRow(
    expense: Money,
    income: Money,
    modifier: Modifier = Modifier,
    onExpense: (() -> Unit)? = null,
    onIncome: (() -> Unit)? = null,
    onNet: (() -> Unit)? = null,
) {
    val net = income - expense
    val texts = listOf(expense, income, net).map(Money::asWholeAmount)
    // 按最长金额统一字号。
    val style = OmniTypographyTokens.amountCard(texts.maxOf(String::length))
    Surface(modifier.fillMaxWidth(), shape = OmniShapeTokens.card, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OmniMetric("总支出", texts[0], Modifier.weight(1f), expenseColor(), onExpense, style)
                OmniMetric("总收入", texts[1], Modifier.weight(1f), incomeColor(), onIncome, style)
                OmniMetric(
                    "总结余", texts[2], Modifier.weight(1f),
                    if (net.minor >= 0) incomeColor() else expenseColor(), onNet, style,
                )
            }
            IncomeExpenseBar(expense, income)
        }
    }
}

@Composable
internal fun IncomeExpenseBar(expense: Money, income: Money) {
    OmniSegmentBar(
        segments = listOf(
            OmniBarSegment("expense", expense.minor.toFloat(), expenseColor()),
            OmniBarSegment("income", income.minor.toFloat(), incomeColor()),
        ),
        height = 8.dp,
    )
}

/** 账单来源品牌图标。 */
@Composable
internal fun ImportSourceIcon(format: ImportFormat, modifier: Modifier = Modifier) {
    val drawable = when (format) {
        ImportFormat.ALIPAY -> R.drawable.brand_alipay
        ImportFormat.WECHAT -> R.drawable.brand_wechat
        ImportFormat.JD -> R.drawable.brand_jd
        ImportFormat.CCB -> R.drawable.brand_ccb
        ImportFormat.MEITUAN -> R.drawable.brand_meituan
        ImportFormat.BOC -> R.drawable.brand_boc
        ImportFormat.CMB -> R.drawable.brand_cmb
    }
    Image(
        painter = painterResource(drawable),
        contentDescription = null,
        modifier = modifier.clip(OmniShapeTokens.small),
    )
}

internal val ImportFormat.label: String
    get() = when (this) {
        ImportFormat.ALIPAY -> "支付宝"
        ImportFormat.WECHAT -> "微信"
        ImportFormat.JD -> "京东"
        ImportFormat.MEITUAN -> "美团"
        ImportFormat.CCB -> "建设银行"
        ImportFormat.BOC -> "中国银行"
        ImportFormat.CMB -> "招商银行"
    }

/**
 * M3 现代设计风格输入框：16dp 柔和中圆角、微透明 Tonal 底色与细致边框，支持前置图标与密码显隐。
 */
@Composable
internal fun OmniTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    placeholder: String? = null,
    supportingText: String? = null,
    isPassword: Boolean = false,
    singleLine: Boolean = true,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    enabled: Boolean = true,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    var passwordVisible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)) } },
        supportingText = supportingText?.let { { Text(it, style = OmniTypographyTokens.caption) } },
        isError = isError,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        enabled = enabled,
        leadingIcon = leadingIcon?.let {
            { Icon(it, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) }
        },
        trailingIcon = when {
            isPassword -> {
                {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            trailingIcon != null -> trailingIcon
            else -> null
        },
        visualTransformation = if (isPassword && !passwordVisible) PasswordVisualTransformation() else VisualTransformation.None,
        singleLine = singleLine,
        shape = OmniShapeTokens.textField,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f),
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

internal fun exportRange(first: kotlinx.datetime.LocalDate, second: kotlinx.datetime.LocalDate): com.omniflow.core.domain.model.DateRange =
    com.omniflow.core.domain.model.DateRange.ofClosedDates(first, second, com.omniflow.core.domain.model.AppTimeZone)
