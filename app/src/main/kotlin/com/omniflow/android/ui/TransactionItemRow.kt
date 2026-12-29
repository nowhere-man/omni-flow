package com.omniflow.android.ui

import com.omniflow.core.domain.model.transactionDateTimeText
import com.omniflow.core.domain.model.hourMinuteText
import com.omniflow.core.domain.model.TransactionListItem
import com.omniflow.android.ui.feature.batch.BatchSelectionState
import com.omniflow.android.ui.designsystem.components.segmentedItemShape
import com.omniflow.android.ui.designsystem.tokens.listItemContainerColor
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.designsystem.tokens.LocalOmniHapticEnabled
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Shape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omniflow.android.ui.designsystem.tokens.categoryBadgeColors
import com.omniflow.android.ui.designsystem.tokens.expenseColor as tokenExpenseColor
import com.omniflow.android.ui.designsystem.tokens.getCategoryIcon
import com.omniflow.android.ui.designsystem.tokens.incomeColor as tokenIncomeColor
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.TransactionType

@Composable
internal fun TransactionItem(
    item: TransactionListItem,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    selection: BatchSelectionState? = null,
    tile: Boolean = false,
    time: String = item.occurredAt.hourMinuteText(),
    subtitle: String? = item.note,
    shape: Shape = OmniShapeTokens.medium,
    masked: Boolean = false,
) {
    val selecting = selection?.isActive == true
    val selected = selection?.isSelected(item.id) == true
    val feedback = LocalHapticFeedback.current
    val haptics = LocalOmniHapticEnabled.current
    val colors = MaterialTheme.colorScheme
    val muted = colors.onSurfaceVariant
    val titleColor = if (item.isExcluded) muted else colors.onSurface
    val amount = @Composable {
        if (masked) Text("••••", style = OmniTypographyTokens.amountSecondary)
        else AmountText(item.amount, item.type, dimmed = item.isExcluded,
            style = if (tile) OmniTypographyTokens.amountSecondary else OmniTypographyTokens.amountPrimary)
    }
    val check = @Composable {
        AnimatedVisibility(visible = selecting) {
            Checkbox(checked = selected, onCheckedChange = null, modifier = Modifier.padding(end = 6.dp))
        }
    }
    Surface(
        shape = shape,
        color = if (selected) colors.primaryContainer else listItemContainerColor(),
        modifier = modifier.fillMaxWidth(),
    ) {
        val content = Modifier
            .combinedClickable(
                onClick = {
                    if (selecting) selection?.toggle(item.id) else onOpen(item.id)
                },
                onLongClick = if (selection == null || selecting) null else ({
                    if (haptics) feedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    selection.startSelection(item.id)
                }),
                onLongClickLabel = "多选",
            )
            .semantics { if (selecting) this.selected = selected }
            .padding(if (tile) 10.dp else 12.dp)
        if (tile) {
            Column(content, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryIcon(item.categoryIconKey, item.isExcluded, size = 28)
                    Spacer(Modifier.width(4.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { amount() }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    check()
                    Text(item.categoryDisplayName, color = titleColor, style = OmniTypographyTokens.bodyRow,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (item.isExcluded) "不计收支" else subtitle.orEmpty(), Modifier.weight(1f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, color = muted, style = OmniTypographyTokens.caption)
                    Text(time, color = muted, style = OmniTypographyTokens.caption)
                }
            }
        } else {
            Row(content, verticalAlignment = Alignment.CenterVertically) {
                check()
                CategoryIcon(item.categoryIconKey, item.isExcluded)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.categoryDisplayName, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = OmniTypographyTokens.bodyRow, color = titleColor)
                    if (item.isExcluded) Text("不计收支", color = muted, style = OmniTypographyTokens.caption)
                    if (!subtitle.isNullOrBlank()) {
                        Text(subtitle, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            color = muted, style = OmniTypographyTokens.caption)
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.fillMaxWidth(0.48f), horizontalAlignment = Alignment.End) {
                    amount()
                    Text(time, color = muted, style = OmniTypographyTokens.caption, textAlign = TextAlign.End)
                }
            }
        }
    }
}

@Composable
internal fun RecentTransactions(items: List<TransactionListItem>, onOpen: (String) -> Unit, masked: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(OmniSpacingTokens.intraGroupSpacing)) {
        items.forEachIndexed { index, item ->
            TransactionItem(
                item, onOpen, time = item.occurredAt.transactionDateTimeText(),
                shape = segmentedItemShape(index, items.lastIndex), masked = masked,
            )
        }
    }
}

/**
 * [type] 为 null 时不带正负号，用于「不计收支」这类没有收支方向的明细。
 * 金额不带货币符号：符号在一屏几十行里只是噪音，去掉后同宽度能多放两位数字。
 */
@Composable
internal fun AmountText(
    amount: Money,
    type: TransactionType?,
    dimmed: Boolean = false,
    style: TextStyle? = null,
    modifier: Modifier = Modifier,
) {
    val sign = when (type) {
        TransactionType.EXPENSE -> "-"
        TransactionType.INCOME -> "+"
        null -> ""
    }
    BasicText(
        "$sign${amount.asPlainAmount()}",
        modifier = modifier,
        style = (style ?: OmniTypographyTokens.amountPrimary).copy(
            color = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant else amountColor(type),
            textAlign = TextAlign.End,
        ),
        autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = (style ?: OmniTypographyTokens.amountPrimary).fontSize),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** 支出与收入统一使用专有语义色。 */
@Composable
internal fun amountColor(type: TransactionType?): Color = when (type) {
    TransactionType.EXPENSE -> expenseColor()
    TransactionType.INCOME -> incomeColor()
    null -> MaterialTheme.colorScheme.onSurfaceVariant
}

// 收支语义色固定，不跟随主题色，也不用 error/tertiary——那两个会随主题色漂移，
// 结果日历、首页汇总和明细列表的收支颜色对不上。避开纯红纯绿，深浅模式各一套。
@Composable
internal fun incomeColor(): Color = tokenIncomeColor()

@Composable
internal fun expenseColor(): Color = tokenExpenseColor()

@Composable
internal fun CategoryIcon(iconKey: String?, dimmed: Boolean = false, size: Int = 36) {
    val colors = categoryBadgeColors(iconKey)
    Surface(
        modifier = Modifier.size(size.dp),
        shape = CircleShape,
        color = if (dimmed) MaterialTheme.colorScheme.surfaceContainerHighest else colors.container,
    ) {
        Icon(
            imageVector = getCategoryIcon(iconKey),
            contentDescription = null,
            modifier = Modifier.padding((size * 0.22).toInt().dp),
            tint = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant else colors.content,
        )
    }
}
