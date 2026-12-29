package com.omniflow.android.ui.feature.analytics

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniChoice
import com.omniflow.android.ui.designsystem.components.OmniChoiceRow
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.core.domain.model.TransactionType

@Composable
internal fun AnalyticsCard(
    modifier: Modifier,
    spacing: Dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = OmniShapeTokens.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

@Composable
internal fun AnalyticsTypeHeader(
    title: String,
    selectedType: TransactionType,
    onTypeChange: (TransactionType) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        OmniChoiceRow(modifier = Modifier.width(144.dp)) {
            TransactionType.entries.forEachIndexed { index, type ->
                OmniChoice(
                    index = index, count = TransactionType.entries.size,
                    onClick = { onTypeChange(type) },
                    selected = selectedType == type,
                    label = {
                        Text(
                            text = if (type == TransactionType.EXPENSE) "支出" else "收入",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                )
            }
        }
    }
}

@Composable
internal fun ExpandListButton(expanded: Boolean, label: String, onClick: () -> Unit) {
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, animationSpec = spring(), label = "expand")
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(if (expanded) "收起" else label, style = MaterialTheme.typography.labelMedium)
        Icon(Icons.Default.ExpandMore, null, Modifier.rotate(rotation))
    }
}
