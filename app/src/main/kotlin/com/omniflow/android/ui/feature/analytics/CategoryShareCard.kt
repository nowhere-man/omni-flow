package com.omniflow.android.ui.feature.analytics

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material3.IconToggleButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.CategoryIcon
import com.omniflow.android.ui.asRmb
import com.omniflow.android.ui.designsystem.components.AutoSizeNumber
import com.omniflow.android.ui.designsystem.components.DonutChart
import com.omniflow.android.ui.designsystem.components.DonutSliceData
import com.omniflow.android.ui.designsystem.components.segmentedItemShape
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.chartColors
import com.omniflow.android.ui.formatPercent
import com.omniflow.core.domain.model.CategoryBreakdownItem
import com.omniflow.core.domain.model.CategoryShareItem
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.categoryShares

internal fun List<CategoryShareItem>.donutSlices(palette: List<Color>): List<DonutSliceData> {
    val visible = if (size <= 8) size else 7
    return buildList {
        this@donutSlices.take(visible).forEachIndexed { index, row ->
            add(DonutSliceData(row.categoryId, row.amount.minor.toDouble(), palette[index % palette.size], row.categoryName))
        }
        if (visible < this@donutSlices.size) {
            val remaining = this@donutSlices.drop(visible).sumOf { it.amount.minor }
            add(DonutSliceData("other", remaining.toDouble(), palette[visible % palette.size], "其他"))
        }
    }
}

internal fun List<CategoryShareItem>.selectedShare(id: String?, slices: List<DonutSliceData>): DonutSliceData? {
    if (id == null) return null
    slices.firstOrNull { it.id == id }?.let { return it }
    val row = firstOrNull { it.categoryId == id } ?: return null
    return DonutSliceData(row.categoryId, row.amount.minor.toDouble(), slices.last().color, row.categoryName)
}

@Composable
fun CategoryShareCard(
    categoryBreakdowns: List<CategoryBreakdownItem>,
    selectedType: TransactionType,
    onTypeChange: (TransactionType) -> Unit,
    modifier: Modifier = Modifier,
    onCategoryClick: ((CategoryShareItem) -> Unit)? = null,
) {
    var includeSecondary by remember { mutableStateOf(false) }
    var selectedId by remember(categoryBreakdowns, includeSecondary, selectedType) { mutableStateOf<String?>(null) }
    val palette = chartColors()

    val totalAmount = remember(categoryBreakdowns) {
        categoryBreakdowns.fold(Money.Zero) { acc, item -> acc + item.amount }
    }

    val displayRows = remember(categoryBreakdowns, includeSecondary) {
        categoryBreakdowns.categoryShares(includeSecondary)
    }
    val donutSlices = remember(displayRows, palette) { displayRows.donutSlices(palette) }
    val selected = displayRows.selectedShare(selectedId, donutSlices)

    AnalyticsCard(modifier, spacing = 16.dp) {
        AnalyticsTypeHeader(
            title = "分类占比",
            selectedType = selectedType,
            onTypeChange = onTypeChange,
        )

        if (categoryBreakdowns.isEmpty() || totalAmount.minor == 0L) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "当前周期无记账分类",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            // Donut Chart Centered
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                DonutChart(
                    slices = donutSlices,
                    chartSize = 180.dp,
                    strokeWidth = 26.dp,
                    gapDegrees = 2f,
                    selectedId = selected?.let { share ->
                        donutSlices.firstOrNull { it.id == share.id }?.id ?: donutSlices.last().id
                    },
                    onSliceClick = { slice ->
                        selectedId = if (selectedId == slice.id) null else slice.id
                    },
                    centerContent = {
                        Column(Modifier.width(112.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            AutoSizeNumber(
                                text = (selected?.let { Money(it.value.toLong()) } ?: totalAmount).asRmb(),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = selected?.let { "${it.label} ${formatPercent(it.value / totalAmount.minor * 100)}" }
                                    ?: "共 ${displayRows.size} 个分类",
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )
            }

            // Secondary toggle row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = includeSecondary,
                    onClick = { includeSecondary = !includeSecondary },
                    label = {
                        Text(
                            text = if (includeSecondary) "含二级分类" else "仅一级分类",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(),
                )
            }

            // List Items
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                displayRows.forEachIndexed { index, item ->
                    val slice = donutSlices.getOrElse(index) { donutSlices.last() }
                    val isSelected = item.categoryId == selectedId
                    ListItem(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(segmentedItemShape(index, displayRows.lastIndex))
                            .clickable {
                                onCategoryClick?.invoke(item)
                            },
                        colors = ListItemDefaults.colors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        ),
                        leadingContent = {
                            IconToggleButton(
                                checked = isSelected,
                                onCheckedChange = { selectedId = if (it) item.categoryId else null },
                                modifier = Modifier.semantics { contentDescription = "选中${item.categoryName}占比" },
                            ) {
                                CategoryIcon(iconKey = item.iconKey, size = 32)
                            }
                        },
                        headlineContent = {
                            Text(
                                text = item.categoryName,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                maxLines = 1,
                            )
                        },
                        supportingContent = {
                            LinearProgressIndicator(
                                progress = { item.shareRatio.toFloat().coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(OmniShapeTokens.full),
                                color = slice.color,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                strokeCap = StrokeCap.Round,
                            )
                        },
                        trailingContent = {
                            Column(horizontalAlignment = Alignment.End) {
                                AutoSizeNumber(
                                    modifier = Modifier.widthIn(max = 124.dp),
                                    text = item.amount.asRmb(),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Text(
                                    text = formatPercent(item.shareRatio * 100),
                                    style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}
