package com.omniflow.android.ui.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens

@Composable
internal fun OmniChoiceRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(OmniSpacingTokens.intraGroupSpacing),
        content = content,
    )
}

@Composable
internal fun RowScope.OmniChoice(
    index: Int,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    accent: Color? = null,
    label: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val background by animateColorAsState(
        if (selected) accent?.copy(alpha = 0.14f) ?: colors.primaryContainer else colors.surfaceContainerHighest,
        animationSpec = spring(),
        label = "choice",
    )
    val edge = OmniShapeTokens.listItemInnerRadius
    val start = if (index == 0) OmniShapeTokens.choiceEndRadius else edge
    val end = if (index == count - 1) OmniShapeTokens.choiceEndRadius else edge
    Surface(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { role = Role.RadioButton },
        shape = RoundedCornerShape(start, end, end, start),
        color = background,
        contentColor = if (selected) accent ?: colors.onPrimaryContainer else colors.onSurfaceVariant,
    ) {
        Box(Modifier.padding(horizontal = 4.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
            label()
        }
    }
}
