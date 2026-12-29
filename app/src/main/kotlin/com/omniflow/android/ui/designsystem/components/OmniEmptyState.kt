package com.omniflow.android.ui.designsystem.components

import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens

/**
 * Material 3 Expressive 全页统一空态占位。
 */
@Composable
fun OmniEmptyState(
    status: String,
    value: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = Icons.Outlined.Inbox,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val primary = MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = OmniSpacingTokens.pageHorizontal, vertical = OmniSpacingTokens.large),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.height(OmniSpacingTokens.medium))
        }

        Text(
            text = status,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )

        if (value.isNotBlank()) {
            Spacer(Modifier.height(OmniSpacingTokens.extraSmall))

            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(OmniSpacingTokens.extraLarge))
            Button(
                onClick = onAction,
                shape = OmniShapeTokens.button,
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun OmniEmptyState(
    icon: ImageVector,
    message: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) = OmniEmptyState(
    status = message,
    value = subtitle,
    modifier = modifier,
    icon = icon,
    actionLabel = actionLabel,
    onAction = onAction,
)

@Composable
fun OmniEmptyState(
    message: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = Icons.Outlined.Inbox,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) = OmniEmptyState(
    status = message,
    value = subtitle.orEmpty(),
    modifier = modifier,
    icon = icon,
    actionLabel = actionLabel,
    onAction = onAction,
)
