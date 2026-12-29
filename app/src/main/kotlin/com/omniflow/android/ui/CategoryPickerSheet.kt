package com.omniflow.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniChoice
import com.omniflow.android.ui.designsystem.components.OmniChoiceRow
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.feature.editor.components.CategoryTile
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.TransactionType

/**
 * 统一分类选择抽屉（承载导入/批量修改与搜索筛选双重语义）。
 * 基于 OmniSheetScaffold 标准抽屉构建。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CategoryPickerSheet(
    title: String,
    categories: List<Category>?,
    selectedCategoryId: String?,
    initialType: TransactionType,
    onDismiss: () -> Unit,
    onSelected: (categoryId: String, type: TransactionType) -> Unit,
    directions: List<TransactionType> = TransactionType.entries,
    expenseLabel: String = "支出",
    incomeLabel: String = "收入",
    onClear: (() -> Unit)? = null,
    loadFailed: Boolean = false,
    header: @Composable () -> Unit = {},
) {
    val initial = categories?.find { it.id == selectedCategoryId && it.type in directions }
    var type by remember(initial, initialType, directions) { mutableStateOf(initial?.type ?: initialType) }
    var selected by remember(categories, initial) { mutableStateOf(initial) }
    val primaryId = selected?.let { it.parentId ?: it.id }
    val primary = categories.orEmpty().filter { it.parentId == null && it.type == type }
    val children = categories.orEmpty().filter { primaryId != null && it.parentId == primaryId && it.type == type }

    fun choose(category: Category) {
        onSelected(category.id, category.type)
        onDismiss()
    }

    OmniSheetScaffold(
        title = title,
        onDismiss = onDismiss,
        onSave = { selected?.let(::choose) },
        saveEnabled = selected != null,
        saveText = "完成",
        trailingAction = {
            if (onClear != null) {
                TextButton(onClick = { onClear(); onDismiss() }) { Text("清除分类") }
            }
        },
    ) {
        header()
        if (directions.isEmpty()) return@OmniSheetScaffold
        if (categories == null) {
            if (loadFailed) Text("分类加载失败", color = MaterialTheme.colorScheme.error)
            else LoadingIndicator()
            return@OmniSheetScaffold
        }
        if (directions.size == 1) {
            Text(if (type == TransactionType.EXPENSE) expenseLabel else incomeLabel, color = amountColor(type))
        } else {
            OmniChoiceRow(Modifier.fillMaxWidth()) {
                directions.forEachIndexed { index, option ->
                    OmniChoice(
                        index = index, count = directions.size,
                        selected = type == option,
                        onClick = {
                            if (type != option) {
                                type = option
                                selected = null
                            }
                        },
                        accent = amountColor(option),
                    ) { Text(if (option == TransactionType.EXPENSE) expenseLabel else incomeLabel) }
                }
            }
        }
        if (primary.isEmpty()) {
            Text("暂无可用分类", style = MaterialTheme.typography.bodyMedium)
        }
        primary.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { category ->
                    CategoryTile(
                        category = category,
                        selected = primaryId == category.id,
                        onClick = {
                            if (primaryId == category.id || categories.none { it.parentId == category.id }) {
                                choose(category)
                            } else {
                                selected = category
                            }
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 76.dp),
                    )
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        AnimatedVisibility(visible = children.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                children.forEach { child ->
                    FilterChip(
                        selected = child.id == selected?.id,
                        onClick = { choose(child) },
                        label = { Text(child.name) },
                        shape = OmniShapeTokens.full,
                    )
                }
            }
        }
    }
}
