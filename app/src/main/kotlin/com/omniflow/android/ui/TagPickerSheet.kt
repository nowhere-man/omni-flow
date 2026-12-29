package com.omniflow.android.ui

import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.core.domain.model.Tag

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TagPickerSheet(
    tags: List<Tag>,
    isSelected: (Tag) -> Boolean,
    onToggleTag: (Tag) -> Unit,
    onDismiss: () -> Unit,
) {
    OmniSheetScaffold(
        title = "选择标签",
        onDismiss = onDismiss,
        cancelText = "完成",
        onCancel = onDismiss,
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tags.forEach { tag ->
                FilterChip(
                    selected = isSelected(tag),
                    onClick = { onToggleTag(tag) },
                    leadingIcon = if (isSelected(tag)) ({ Icon(Icons.Default.Check, null) }) else null,
                    label = { Text("#${tag.name}", maxLines = 1) },
                )
            }
        }
    }
}
