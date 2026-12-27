package com.omniflow.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniProgressRing
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.android.ui.designsystem.tokens.SemanticBadgeType
import com.omniflow.android.ui.designsystem.tokens.categoryBadgeColors
import com.omniflow.android.ui.designsystem.tokens.getCategoryIcon
import com.omniflow.android.ui.designsystem.tokens.semanticBadgeColors
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.BudgetProgress
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.calculateDailyAllowance
import kotlinx.datetime.Clock
import kotlinx.datetime.toLocalDateTime

@Composable
internal fun BudgetPage(
    state: MoreUiState,
    viewModel: OmniFlowViewModel,
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var editing by remember { mutableStateOf<BudgetProgress?>(null) }
    var creating by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<BudgetProgress?>(null) }

    val overall = state.budgets.firstOrNull { it.budget.isOverall }
    val perCategory = state.budgets.filterNot { it.budget.isOverall }

    OmniSubPageScaffold(
        title = "预算管理",
        onBack = onBack,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            LedgerPickerBar(state.ledgers, state.selectedLedgerId) {
                viewModel.selectMoreLedger(it)
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                state.error?.let { err ->
                    item {
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                item(key = "budget_hero") {
                    if (overall == null) {
                        OmniEmptyState(
                            status = "未设置总预算",
                            value = "",
                            actionLabel = "设置总预算",
                            onAction = { creating = true },
                            modifier = Modifier.padding(top = 16.dp),
                        )
                    } else {
                        BudgetHeroRingCard(
                            progress = overall,
                            onClick = { editing = overall },
                        )
                    }
                }

                if (perCategory.isNotEmpty()) {
                    item(key = "category_budget_header") {
                        Text(
                            text = "分类预算",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                        )
                    }

                    items(perCategory, key = { it.budget.id }) { progress ->
                        CategoryBudgetBarCard(
                            progress = progress,
                            onClick = { editing = progress },
                        )
                    }
                }

                if (overall != null) {
                    item(key = "dashed_add_category_budget") {
                        DashedNewBudgetCard(onClick = { creating = true })
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        BudgetEditSheet(
            editing = editing,
            categories = state.categories.filter { it.parentId == null && it.type == TransactionType.EXPENSE },
            usedCategoryIds = state.budgets.mapNotNullTo(mutableSetOf()) { it.budget.categoryId },
            hasOverall = overall != null,
            onDismiss = { creating = false; editing = null },
            onDelete = editing?.let { target ->
                {
                    editing = null
                    confirmDelete = target
                }
            },
        ) { categoryId, amount ->
            viewModel.saveBudget(editing?.budget?.id, categoryId, amount)
            creating = false
            editing = null
        }
    }

    confirmDelete?.let { progress ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("删除「${progress.name}」预算？") },
            text = { Text("只删除预算设置，已记录的交易不受影响。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    viewModel.deleteBudget(progress.budget.id)
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun BudgetHeroRingCard(
    progress: BudgetProgress,
    onClick: () -> Unit,
) {
    val today = remember { Clock.System.now().toLocalDateTime(AppTimeZone).date }
    val dailyAllowance = remember(progress.remaining, today) {
        calculateDailyAllowance(progress.remaining, today)
    }

    val warnColor = com.omniflow.android.ui.designsystem.tokens.warningColor()

    // Health color: pastel green (< 0.8) -> warning amber (0.8..1.0) -> desaturated red (> 1.0)
    val ringColor = when {
        progress.isOverspent -> expenseColor()
        progress.ratio >= 0.8f -> warnColor
        else -> incomeColor()
    }

    val cardBase = MaterialTheme.colorScheme.surfaceContainerLow
    val ambientBrush = Brush.verticalGradient(
        0f to ringColor.copy(alpha = 0.14f),
        0.55f to cardBase,
        1f to cardBase,
    )

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, ringColor.copy(alpha = 0.22f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ambientBrush)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "本月总预算",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    shape = CircleShape,
                    color = ringColor.copy(alpha = 0.15f),
                ) {
                    Text(
                        text = when {
                            progress.isOverspent -> "已超支"
                            progress.ratio >= 0.8f -> "接近上限"
                            else -> "健康"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ringColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            // OmniProgressRing total-budget ring
            OmniProgressRing(
                progress = progress.ratio.coerceIn(0f, 1f),
                size = 168.dp,
                strokeWidth = 14.dp,
                color = ringColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = if (progress.isOverspent) "已超支" else "剩余可用",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = progress.remaining.asRmb(),
                        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = if (progress.isOverspent) expenseColor() else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // 「今日可花」 daily-allowance capsule
            Surface(
                shape = CircleShape,
                color = ringColor.copy(alpha = 0.14f),
            ) {
                Text(
                    text = if (progress.isOverspent) {
                        "本月已超支，暂无每日建议额度"
                    } else {
                        "今日可花 ${dailyAllowance.dailyAllowance.asRmb()}"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = ringColor,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                )
            }

            // 三列轻分割指标：已用 / 预算 / 本月剩余天数
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.65f))
                    .padding(vertical = 10.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BudgetMetricCell(
                    label = "本月已用",
                    value = progress.spent.asRmb(),
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(24.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                )
                BudgetMetricCell(
                    label = "月度预算",
                    value = progress.budget.amount.asRmb(),
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(24.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                )
                BudgetMetricCell(
                    label = "剩余天数",
                    value = "${dailyAllowance.remainingDays} 天",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BudgetMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
