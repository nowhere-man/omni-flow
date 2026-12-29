package com.omniflow.android.ui.feature.rule

import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.tokens.CategoryBadgeColors
import com.omniflow.android.ui.designsystem.tokens.SemanticBadgeType
import com.omniflow.android.ui.designsystem.tokens.categoryBadgeColors
import com.omniflow.android.ui.designsystem.tokens.getCategoryIcon
import com.omniflow.android.ui.designsystem.tokens.semanticBadgeColors
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.Rule
import com.omniflow.core.domain.model.RuleActionType
import com.omniflow.core.domain.model.RuleConditionType
import com.omniflow.core.domain.model.TransactionSource
import com.omniflow.core.domain.model.TransactionType

/**
 * 规则展示卡片：固定高度内完整展示图标、规则名、条件 → 动作摘要与拖拽把手，不发生文字截断遮挡。
 */
@Composable
internal fun RuleSentenceCard(
    rule: Rule,
    rank: Int,
    categories: List<Category>,
    dragging: Boolean,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val targetCategory = if (rule.actionType == RuleActionType.SET_CATEGORY) {
        categories.firstOrNull { it.id == rule.actionValue }
    } else null

    val planningColors = semanticBadgeColors(SemanticBadgeType.PLANNING)
    val badgeColors = when (rule.actionType) {
        RuleActionType.SET_CATEGORY -> categoryBadgeColors(targetCategory?.iconKey)
        RuleActionType.SET_EXCLUDED, RuleActionType.EXCLUDE -> CategoryBadgeColors(
            container = planningColors.container,
            content = planningColors.content,
        )
    }

    val actionIcon = when (rule.actionType) {
        RuleActionType.SET_CATEGORY -> getCategoryIcon(targetCategory?.iconKey)
        RuleActionType.SET_EXCLUDED -> Icons.Default.RemoveCircleOutline
        RuleActionType.EXCLUDE -> Icons.Default.Block
    }

    ElevatedCard(
        onClick = onEdit,
        modifier = modifier.fillMaxSize(),
        shape = OmniShapeTokens.medium,
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (dragging) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (dragging) 6.dp else 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(badgeColors.container),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = actionIcon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = badgeColors.content,
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = "#$rank  ${rule.name}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RuleChip(
                        text = conditionText(rule.conditionType, rule.conditionValue),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f, fill = false),
                    )

                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    RuleChip(
                        text = actionText(rule.actionType, targetCategory?.name ?: rule.actionValue),
                        containerColor = badgeColors.container,
                        contentColor = badgeColors.content,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            Icon(
                Icons.Default.DragHandle,
                contentDescription = "拖拽排序",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun RuleChip(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = OmniShapeTokens.small,
        color = containerColor,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun conditionText(type: RuleConditionType, value: String): String = when (type) {
    RuleConditionType.COUNTERPARTY_CONTAINS -> "商户含「$value」"
    RuleConditionType.NOTE_CONTAINS -> "备注含「$value」"
    RuleConditionType.TRANSACTION_TYPE -> when (value) {
        TransactionType.INCOME.name -> "收入"
        TransactionType.EXPENSE.name -> "支出"
        else -> value
    }
    RuleConditionType.TRANSACTION_SOURCE -> ruleSourceLabel(value)
}

private fun actionText(type: RuleActionType, targetCategoryName: String): String = when (type) {
    RuleActionType.SET_CATEGORY -> targetCategoryName
    RuleActionType.SET_EXCLUDED -> "不计入收支"
    RuleActionType.EXCLUDE -> "排除不入账"
}

internal val RuleSourceOptions: List<Pair<String, String>> = listOf(
    TransactionSource.WECHAT.name to "微信支付",
    TransactionSource.ALIPAY.name to "支付宝",
    TransactionSource.JD.name to "京东",
    TransactionSource.MEITUAN.name to "美团",
    TransactionSource.CMB.name to "招商银行",
    TransactionSource.BOC.name to "中国银行",
    TransactionSource.CCB.name to "建设银行",
)

internal fun ruleSourceLabel(raw: String): String =
    RuleSourceOptions.firstOrNull { it.first == raw }?.second ?: raw
