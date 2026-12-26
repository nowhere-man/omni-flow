package com.omniflow.android.ui.feature.reconciliation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.expenseColor
import com.omniflow.android.ui.incomeColor
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.NetWorthPoint
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 可交互净资产趋势曲线卡：
 * - 统一贝塞尔路径绘制描边与渐变填充（无错位）
 * - 支持负净资产与 Y 轴参考刻度
 * - 支持点击/拖动查看任意月份的净资产、资产、负债与环比变化
 */
@Composable
internal fun NetWorthLadderChart(
    points: List<NetWorthPoint>,
    hideAmount: Boolean,
    modifier: Modifier = Modifier,
) {
    val recordedPoints = remember(points) { points.filter { it.isRecorded } }
    var selectedIndex by remember(recordedPoints) {
        mutableStateOf(if (recordedPoints.isNotEmpty()) recordedPoints.lastIndex else -1)
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    Surface(
        shape = OmniShapeTokens.card,
        color = surfaceColor,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(OmniShapeTokens.small)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = "净资产趋势",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }

                if (recordedPoints.size >= 2) {
                    val maxVal = recordedPoints.maxOf { it.netAssets.minor }
                    Surface(
                        shape = OmniShapeTokens.small,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    ) {
                        Text(
                            text = "峰值 ${AccountAggregator.formatAmount(Money(maxVal), hideAmount)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            if (recordedPoints.size < 2) {
                Surface(
                    shape = OmniShapeTokens.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "完成至少 2 个月的对账快照后，此处将自动绘制家庭净资产趋势曲线。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
                return@Column
            }

            // Active point readout bar
            val activeIdx = selectedIndex.coerceIn(0, recordedPoints.lastIndex)
            val activePoint = recordedPoints[activeIdx]
            val prevPoint = recordedPoints.getOrNull(activeIdx - 1)
            val delta = prevPoint?.let { activePoint.netAssets - it.netAssets }

            Surface(
                shape = OmniShapeTokens.mediumSmall,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${activePoint.period} 净资产",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = AccountAggregator.formatAmount(activePoint.netAssets, hideAmount),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = primaryColor,
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (delta != null && !hideAmount) {
                            val isUp = delta.minor >= 0L
                            Text(
                                text = "环比 ${if (isUp) "+" else ""}${AccountAggregator.formatAmount(delta, false)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isUp) incomeColor() else expenseColor(),
                            )
                        }
                        Text(
                            text = "资产 ${AccountAggregator.formatAmount(activePoint.totalAssets, hideAmount)} · 负债 ${AccountAggregator.formatAmount(activePoint.totalLiabilities, hideAmount)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Chart + Y-axis labels
            val rawMin = recordedPoints.minOf { it.netAssets.minor }
            val rawMax = recordedPoints.maxOf { it.netAssets.minor }
            val pad = ((rawMax - rawMin).coerceAtLeast(100_00L) * 0.12).toLong()
            val minVal = rawMin - pad
            val maxVal = rawMax + pad
            val midVal = (minVal + maxVal) / 2L
            val range = (maxVal - minVal).coerceAtLeast(1L).toFloat()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Y-axis compact scale labels
                Column(
                    modifier = Modifier.height(170.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (hideAmount) "••" else formatCompactRmb(maxVal),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (hideAmount) "••" else formatCompactRmb(midVal),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (hideAmount) "••" else formatCompactRmb(minVal),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(170.dp),
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .pointerInput(recordedPoints) {
                                detectTapGestures { offset ->
                                    selectedIndex = nearestPointIndex(offset.x, size.width.toFloat(), recordedPoints.size)
                                }
                            }
                            .pointerInput(recordedPoints) {
                                detectHorizontalDragGestures { change, _ ->
                                    change.consume()
                                    selectedIndex = nearestPointIndex(change.position.x, size.width.toFloat(), recordedPoints.size)
                                }
                            },
                    ) {
                        val w = size.width
                        val h = size.height
                        val padX = 12.dp.toPx()
                        val padTop = 10.dp.toPx()
                        val padBottom = 10.dp.toPx()
                        val chartH = (h - padTop - padBottom).coerceAtLeast(1f)
                        val stepX = (w - padX * 2) / (recordedPoints.size - 1).coerceAtLeast(1)

                        // Horizontal dashed reference lines (top, mid, bottom)
                        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                        listOf(padTop, padTop + chartH / 2f, h - padBottom).forEach { yLine ->
                            drawLine(
                                color = gridColor,
                                start = Offset(padX, yLine),
                                end = Offset(w - padX, yLine),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dashEffect,
                            )
                        }

                        val coords = recordedPoints.mapIndexed { index, p ->
                            val x = padX + index * stepX
                            val normalized = (p.netAssets.minor - minVal).toFloat() / range
                            val y = h - padBottom - (normalized * chartH)
                            Offset(x, y)
                        }

                        // Build unified smooth bezier stroke path
                        val strokePath = Path().apply {
                            coords.forEachIndexed { i, pt ->
                                if (i == 0) moveTo(pt.x, pt.y)
                                else {
                                    val prev = coords[i - 1]
                                    val cx = (prev.x + pt.x) / 2f
                                    cubicTo(cx, prev.y, cx, pt.y, pt.x, pt.y)
                                }
                            }
                        }

                        // Matching smooth fill path (uses identical cubicTo!)
                        val fillPath = Path().apply {
                            moveTo(coords.first().x, h - padBottom)
                            lineTo(coords.first().x, coords.first().y)
                            for (i in 1 until coords.size) {
                                val prev = coords[i - 1]
                                val pt = coords[i]
                                val cx = (prev.x + pt.x) / 2f
                                cubicTo(cx, prev.y, cx, pt.y, pt.x, pt.y)
                            }
                            lineTo(coords.last().x, h - padBottom)
                            close()
                        }

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    primaryColor.copy(alpha = 0.24f),
                                    primaryColor.copy(alpha = 0.02f),
                                ),
                                startY = padTop,
                                endY = h - padBottom,
                            ),
                        )

                        drawPath(
                            path = strokePath,
                            color = primaryColor,
                            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round),
                        )

                        // Selected vertical guide line
                        val activeCoord = coords[activeIdx]
                        drawLine(
                            color = primaryColor.copy(alpha = 0.35f),
                            start = Offset(activeCoord.x, padTop),
                            end = Offset(activeCoord.x, h - padBottom),
                            strokeWidth = 1.5.dp.toPx(),
                        )

                        // Data point dots
                        coords.forEachIndexed { i, pt ->
                            val isSelected = i == activeIdx
                            drawCircle(
                                color = surfaceColor,
                                radius = if (isSelected) 7.dp.toPx() else 4.dp.toPx(),
                                center = pt,
                            )
                            drawCircle(
                                color = primaryColor,
                                radius = if (isSelected) 4.8.dp.toPx() else 2.6.dp.toPx(),
                                center = pt,
                            )
                        }
                    }
                }
            }

            // X-axis month labels
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 42.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = recordedPoints.first().label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (recordedPoints.size >= 3) {
                    Text(
                        text = recordedPoints[recordedPoints.size / 2].label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = recordedPoints.last().label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun nearestPointIndex(x: Float, width: Float, count: Int): Int {
    if (count <= 1 || width <= 0f) return 0
    val ratio = (x / width).coerceIn(0f, 1f)
    return (ratio * (count - 1)).roundToInt().coerceIn(0, count - 1)
}

private fun formatCompactRmb(minor: Long): String {
    val yuan = minor / 100.0
    val absYuan = abs(yuan)
    val sign = if (yuan < 0) "-" else ""
    return when {
        absYuan >= 10_000.0 -> "${sign}${String.format("%.1f万", absYuan / 10_000.0)}"
        absYuan >= 1_000.0 -> "${sign}${String.format("%.1fk", absYuan / 1_000.0)}"
        else -> "${sign}${absYuan.roundToInt()}"
    }
}
