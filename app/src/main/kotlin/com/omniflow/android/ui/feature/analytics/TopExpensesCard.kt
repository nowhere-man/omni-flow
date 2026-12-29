package com.omniflow.android.ui.feature.analytics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.CategoryIcon
import com.omniflow.android.ui.asRmb
import com.omniflow.android.ui.designsystem.components.AutoSizeNumber
import com.omniflow.android.ui.designsystem.components.segmentedItemShape
import com.omniflow.android.ui.designsystem.tokens.OmniColorTokens
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.designsystem.tokens.expenseColor
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.TransactionRankingItem
import com.omniflow.core.domain.model.TransactionType
import kotlinx.datetime.toLocalDateTime

@Composable
fun TopExpensesCard(
    rankingItems: List<TransactionRankingItem>,
    selectedType: TransactionType,
    onTypeChange: (TransactionType) -> Unit,
    modifier: Modifier = Modifier,
    onTransactionClick: ((String) -> Unit)? = null,
) {
    var expanded by remember(rankingItems) { mutableStateOf(false) }

    AnalyticsCard(modifier, spacing = 8.dp) {
        AnalyticsTypeHeader(
            title = if (selectedType == TransactionType.EXPENSE) "支出排行" else "收入排行",
            selectedType = selectedType,
            onTypeChange = onTypeChange,
        )

        if (rankingItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (selectedType == TransactionType.EXPENSE) "当前周期无大额支出" else "当前周期无大额收入",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val lastVisible = if (expanded) rankingItems.lastIndex else minOf(2, rankingItems.lastIndex)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(OmniSpacingTokens.intraGroupSpacing),
            ) {
                rankingItems.forEachIndexed { index, item ->
                    AnimatedVisibility(visible = index < 3 || expanded) {
                        val rank = index + 1
                        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                        val (badgeBg, badgeColor) = when (rank) {
                            1 -> (if (isDark) OmniColorTokens.RankGoldContainerDark else OmniColorTokens.RankGoldContainerLight) to
                                (if (isDark) OmniColorTokens.RankGoldContentDark else OmniColorTokens.RankGoldContentLight)
                            2 -> (if (isDark) OmniColorTokens.RankSilverContainerDark else OmniColorTokens.RankSilverContainerLight) to
                                (if (isDark) OmniColorTokens.RankSilverContentDark else OmniColorTokens.RankSilverContentLight)
                            3 -> (if (isDark) OmniColorTokens.RankBronzeContainerDark else OmniColorTokens.RankBronzeContainerLight) to
                                (if (isDark) OmniColorTokens.RankBronzeContentDark else OmniColorTokens.RankBronzeContentLight)
                            else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                        }

                        val dt = item.occurredAt.toLocalDateTime(AppTimeZone)
                        val dateStr = "${dt.monthNumber}月${dt.dayOfMonth}日"
                        val noteStr = if (!item.note.isNullOrBlank()) " · ${item.note}" else ""
                        val subText = "$dateStr · ${item.accountName}$noteStr"

                        ListItem(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(segmentedItemShape(index, lastVisible))
                                .clickable {
                                    onTransactionClick?.invoke(item.transactionId)
                                },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                            leadingContent = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    // Rank Badge
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(badgeBg),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "$rank",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = badgeColor,
                                        )
                                    }
                                    CategoryIcon(iconKey = item.iconKey, size = 32)
                                }
                            },
                            headlineContent = {
                                Text(
                                    text = item.categoryDisplayName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            supportingContent = {
                                Text(
                                    text = subText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingContent = {
                                AutoSizeNumber(
                                    modifier = Modifier.widthIn(max = 124.dp),
                                    text = item.amount.asRmb(),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (item.type == TransactionType.EXPENSE) {
                                        expenseColor()
                                    } else {
                                        incomeColor()
                                    },
                                )
                            },
                        )
                    }
                }
            }

            // Expand / Collapse action
            if (rankingItems.size > 3) {
                ExpandListButton(expanded, "查看全部 (${rankingItems.size}笔)") { expanded = !expanded }
            }
        }
    }
}
