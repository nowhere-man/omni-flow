package com.omniflow.android.ui.feature.reconciliation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniChoice
import com.omniflow.android.ui.designsystem.components.OmniChoiceRow
import com.omniflow.android.ui.designsystem.components.OmniMetric
import com.omniflow.android.ui.designsystem.components.chartColumnWidth
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.expenseColor
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.PeriodReconciliationSnapshot
import java.util.Locale
import kotlin.math.abs

/**
 * 年度趋势按月对齐。净资产和收支使用独立刻度。
 */
@Composable
internal fun NetWorthLadderChart(
    monthlySnapshots: List<PeriodReconciliationSnapshot>,
    hideAmount: Boolean,
    modifier: Modifier = Modifier,
) {
    val slots = remember(monthlySnapshots) {
        (1..12).map { month ->
            monthlySnapshots.firstOrNull { it.isRecorded && it.period.substringAfterLast('-').toIntOrNull() == month }
        }
    }
    if (slots.none { it != null }) return
    var showNet by remember { mutableStateOf(true) }
    var selected by remember(slots) { mutableStateOf<Int?>(null) }
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    val grid = MaterialTheme.colorScheme.outlineVariant
    val series = if (showNet) {
        listOf(MaterialTheme.colorScheme.primary to slots.map { it?.netAssets })
    } else {
        listOf(incomeColor() to slots.map { it?.effectiveIncome }, expenseColor() to slots.map { it?.derivedExpense })
    }
    val values = series.flatMap { it.second.filterNotNull() }
    val min = minOf(0L, values.minOf { it.minor })
    val max = maxOf(0L, values.maxOf { it.minor })
    val range = (max.toDouble() - min).coerceAtLeast(1.0)
    Surface(shape = OmniShapeTokens.card, color = surface, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("趋势", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OmniChoiceRow(Modifier.width(164.dp)) {
                    OmniChoice(0, 2, showNet, { showNet = true }) { Text("净资产") }
                    OmniChoice(1, 2, !showNet, { showNet = false }) { Text("收支") }
                }
            }
            if (!showNet) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LegendDot("收入", incomeColor())
                    LegendDot("支出", expenseColor())
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Column(Modifier.height(152.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    val ticks = listOf(max, max / 2 + min / 2, min).distinct()
                    if (ticks.size == 1) Spacer(Modifier.weight(1f))
                    ticks.forEach { tick ->
                        Text(if (hideAmount) "••" else formatCompactRmb(tick), style = MaterialTheme.typography.labelSmall)
                    }
                }
                BoxWithConstraints(Modifier.weight(1f)) {
                    val columnWidth = chartColumnWidth(maxWidth, slots.size)
                    Box(Modifier.horizontalScroll(rememberScrollState())) {
                        val width = columnWidth * slots.size
                        Canvas(Modifier.width(width).height(152.dp)) {
                            val step = size.width / slots.size
                            val padding = 10.dp.toPx()
                            val height = size.height - padding * 2
                            fun x(index: Int) = step * (index + 0.5f)
                            listOf(0f, 0.5f, 1f).forEach { fraction ->
                                val y = padding + height * fraction
                                drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                            }
                            selected?.let { index ->
                                drawLine(grid, Offset(x(index), 0f), Offset(x(index), size.height), 2.dp.toPx())
                            }
                            series.forEach { (color, amounts) ->
                                val points = amounts.mapIndexedNotNull { index, amount ->
                                    amount?.let {
                                        val ratio = ((it.minor.toDouble() - min) / range).toFloat()
                                        Offset(x(index), padding + height * (1f - ratio))
                                    }
                                }
                                drawTrendSeries(points, color, surface)
                            }
                        }
                        Row {
                            slots.forEachIndexed { index, snapshot ->
                                Box(
                                    modifier = Modifier.width(columnWidth).height(184.dp)
                                        .clickable(enabled = snapshot != null) {
                                            selected = index.takeUnless { it == selected }
                                        },
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    Text(
                                        "${index + 1}月",
                                        softWrap = false,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            selected?.let { index ->
                val snapshot = slots[index] ?: return@let
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (showNet) {
                        OmniMetric("${index + 1}月净资产", AccountAggregator.formatAmount(snapshot.netAssets, hideAmount), Modifier.weight(1f))
                    } else {
                        OmniMetric("${index + 1}月收入", AccountAggregator.formatAmount(snapshot.effectiveIncome, hideAmount), Modifier.weight(1f), incomeColor())
                        OmniMetric("${index + 1}月支出", AccountAggregator.formatAmount(snapshot.derivedExpense, hideAmount), Modifier.weight(1f), expenseColor())
                    }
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
        else -> java.math.BigDecimal.valueOf(minor, 2).abs().stripTrailingZeros().toPlainString()
    }
}
