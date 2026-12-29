package com.omniflow.android.ui.designsystem.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import kotlin.math.max

data class SideBySideBarPoint(
    val id: String,
    val label: String,
    val primaryValue: Long, // e.g. income minor
    val secondaryValue: Long, // e.g. expense minor
    val primaryFormatted: String,
    val secondaryFormatted: String,
    val balanceFormatted: String,
    val contentDescription: String,
)

@Composable
fun SideBySideBarChart(
    points: List<SideBySideBarPoint>,
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 160.dp,
    showIncome: Boolean = true,
    showExpense: Boolean = true,
    selectedPointId: String? = null,
    onPointSelect: ((SideBySideBarPoint?) -> Unit)? = null,
    onTooltipClick: ((SideBySideBarPoint) -> Unit)? = null,
) {
    val selectedPoint = points.find { it.id == selectedPointId }
    val maxVal = max(
        1L,
        points.maxOfOrNull { max(if (showIncome) it.primaryValue else 0L, if (showExpense) it.secondaryValue else 0L) } ?: 1L,
    )

    Column(modifier = modifier.fillMaxWidth()) {
        // Tooltip Floating Capsule
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (showIncome) Text("收入", color = primaryColor, style = MaterialTheme.typography.labelMedium)
            if (showExpense) Text("支出", color = secondaryColor, style = MaterialTheme.typography.labelMedium)
        }
        AnimatedVisibility(
            visible = selectedPoint != null,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
        ) {
            if (selectedPoint != null) {
                Surface(
                    shape = OmniShapeTokens.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .clip(OmniShapeTokens.medium)
                        .clickable(enabled = onTooltipClick != null) {
                            onTooltipClick?.invoke(selectedPoint)
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = selectedPoint.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "收 ${selectedPoint.primaryFormatted}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = primaryColor,
                                )
                                Text(
                                    text = "支 ${selectedPoint.secondaryFormatted}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = secondaryColor,
                                )
                                Text(
                                    text = "余 ${selectedPoint.balanceFormatted}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        if (onTooltipClick != null) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                                contentDescription = "查看流水",
                                modifier = Modifier.padding(start = 8.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Chart Area
        if (points.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(chartHeight),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "当前周期暂无收支趋势数据",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columnWidth = chartColumnWidth(maxWidth, points.size)
                val scrollState = rememberScrollState()
                LaunchedEffect(points, scrollState.maxValue) {
                    if (selectedPointId == null) scrollState.scrollTo(scrollState.maxValue)
                }
                Row(
                    modifier = Modifier.horizontalScroll(scrollState).height(chartHeight)
                        .padding(top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    points.forEach { point ->
                        val isSelected = point.id == selectedPointId
                        val colModifier = Modifier.fillMaxHeight().width(columnWidth)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                            modifier = colModifier
                                .semantics { contentDescription = point.contentDescription }
                                .clickable {
                                    onPointSelect?.invoke(if (isSelected) null else point)
                                },
                        ) {
                            // Bars container
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.Bottom,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(
                                        if (isSelected) {
                                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                                        } else {
                                            Color.Transparent
                                        },
                                    )
                                    .padding(horizontal = 2.dp),
                            ) {
                                // Primary Bar (Income)
                                if (showIncome) AmountBar(point.primaryValue, maxVal, primaryColor)
                                if (showExpense) AmountBar(point.secondaryValue, maxVal, secondaryColor)
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            // Label
                            Text(
                                text = point.label,
                                style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Visible,
                                textAlign = TextAlign.Center,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AmountBar(value: Long, maximum: Long, color: Color) {
    val ratio by animateFloatAsState(
        targetValue = (value.toFloat() / maximum).coerceIn(0f, 1f),
        animationSpec = spring(),
        label = "amountBar",
    )
    Box(
        Modifier.width(10.dp)
            .fillMaxHeight(if (value == 0L) 0f else ratio.coerceIn(0f, 1f))
            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
            .background(color),
    )
}

internal fun chartColumnWidth(available: Dp, count: Int): Dp {
    val visible = (available / 48.dp).toInt().coerceIn(1, count)
    return maxOf(48.dp, available / visible)
}
