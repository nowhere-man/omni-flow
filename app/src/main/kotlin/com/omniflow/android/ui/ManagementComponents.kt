package com.omniflow.android.ui

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.omniflow.android.ui.designsystem.tokens.CategoryIconOption
import com.omniflow.android.ui.designsystem.tokens.categoryBadgeColors
import androidx.compose.ui.unit.dp

/** 分类和封面共用的图标选择网格。 */
@Composable
internal fun IconPickerGrid(
    options: List<CategoryIconOption>,
    selectedKey: String,
    modifier: Modifier = Modifier,
    onSelected: (String) -> Unit,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { option ->
            val selected = option.key == selectedKey
            val colors = categoryBadgeColors(option.key)
            Surface(
                onClick = { onSelected(option.key) },
                modifier = Modifier.size(56.dp),
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else colors.container,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = option.label,
                        modifier = Modifier.size(26.dp),
                        tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else colors.content,
                    )
                }
            }
        }
    }
}
