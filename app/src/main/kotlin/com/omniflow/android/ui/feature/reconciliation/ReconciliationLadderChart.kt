package com.omniflow.android.ui.feature.reconciliation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.expenseColor
import com.omniflow.android.ui.incomeColor
import com.omniflow.core.domain.model.PeriodReconciliationSnapshot
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 年度多系列趋势图：固定横轴 1月–12月，同时展示净资产、收入、支出三条趋势线。
 */
@Composable
internal fun NetWorthLadderChart(
    monthlySnapshots: List<PeriodReconciliationSnapshot>,
    hideAmount: Boolean,
    modifier: Modifier = Modifier,
) {
    val netColor = MaterialTheme.colorScheme.primary
    val incColor = incomeColor()
    val expColor = expenseColor()
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    // 固定 1..12 月槽位
    val slots: List<PeriodReconciliationSnapshot?> = (1..12).map { month ->
        val suffix = "-${month.toString().padStart(2, '0')}"
        monthlySnapshots.firstOrNull { it.period.endsWith(suffix) && it.isRecorded }
    }

    val recordedValues = slots.filterNotNull().flatMap { snap ->
        listOf(snap.netAssets.minor, snap.effectiveIncome.minor, snap.derivedExpense.minor)
    }

    val rawMin = recordedValues.minOrNull()?.coerceAtMost(0L) ?: 0L
    val rawMax = recordedValues.maxOrNull()?.coerceAtLeast(100_00L) ?: 100_00L
    val pad = ((rawMax - rawMin).coerceAtLeast(100_00L) * 0.12).toLong()
    val minVal = if (rawMin == 0L) 0L else rawMin - pad
    val maxVal = rawMax + pad
    val midVal = (minVal + maxVal) / 2L
    val range = (maxVal - minVal).coerceAtLeast(1L).toFloat()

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
                Text(
                    text = "趋势",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LegendDot("净资产", netColor)
                    LegendDot("收入", incColor)
                    LegendDot("支出", expColor)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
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
                            .height(170.dp),
                    ) {
                        val w = size.width
                        val h = size.height
                        val padX = 8.dp.toPx()
                        val padTop = 10.dp.toPx()
                        val padBottom = 10.dp.toPx()
                        val chartH = (h - padTop - padBottom).coerceAtLeast(1f)
                        val stepX = (w - padX * 2) / 11f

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

                        fun pointFor(monthIdx: Int, minor: Long): Offset {
                            val x = padX + monthIdx * stepX
                            val normalized = (minor - minVal).toFloat() / range
                            val y = h - padBottom - (normalized * chartH)
                            return Offset(x, y)
                        }

                        val netCoords = slots.mapIndexedNotNull { idx, snap ->
                            snap?.let { pointFor(idx, it.netAssets.minor) }
                        }
                        val incCoords = slots.mapIndexedNotNull { idx, snap ->
                            snap?.let { pointFor(idx, it.effectiveIncome.minor) }
                        }
                        val expCoords = slots.mapIndexedNotNull { idx, snap ->
                            snap?.let { pointFor(idx, it.derivedExpense.minor) }
                        }

                        drawTrendSeries(expCoords, expColor, surfaceColor)
                        drawTrendSeries(incCoords, incColor, surfaceColor)
                        drawTrendSeries(netCoords, netColor, surfaceColor)
                    }
                }
            }

            // 固定 1月 - 12月 横轴
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 36.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                (1..12).forEach { m ->
                    Text(
                        text = "${m}月",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun DrawScope.drawTrendSeries(
    coords: List<Offset>,
    color: Color,
    surfaceColor: Color,
) {
    if (coords.isEmpty()) return
    if (coords.size >= 2) {
        val path = Path().apply {
            coords.forEachIndexed { i, pt ->
                if (i == 0) moveTo(pt.x, pt.y)
                else {
                    val prev = coords[i - 1]
                    val cx = (prev.x + pt.x) / 2f
                    cubicTo(cx, prev.y, cx, pt.y, pt.x, pt.y)
                }
            }
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
        )
    }
    coords.forEach { pt ->
        drawCircle(
            color = surfaceColor,
            radius = 3.8.dp.toPx(),
            center = pt,
        )
        drawCircle(
            color = color,
            radius = 2.5.dp.toPx(),
            center = pt,
        )
    }
}

private fun formatCompactRmb(minor: Long): String {
    val yuan = minor / 100.0
    val absYuan = abs(yuan)
    val sign = if (yuan < 0) "-" else ""
    return sign + when {
        absYuan >= 10_000.0 -> String.format(Locale.US, "%.1f万", absYuan / 10_000.0)
        absYuan >= 1_000.0 -> String.format(Locale.US, "%.1fk", absYuan / 1_000.0)
        else -> absYuan.roundToInt().toString()
    }
}
