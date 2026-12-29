package com.omniflow.android.ui.feature.editor.components

import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.tokens.LocalOmniHapticEnabled

/**
 * 记账专属 4x4 紧凑数字键盘（与「保存再记」「完成」整合，省去底部独立按钮行）。
 */
@Composable
fun EditorKeypad(
    isSaving: Boolean,
    onKey: (String) -> Unit,
    onSaveAgain: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val hapticEnabled = LocalOmniHapticEnabled.current
    val rows = listOf(
        listOf("1", "2", "3", "+"),
        listOf("4", "5", "6", "-"),
        listOf("7", "8", "9", "保存再记"),
        listOf(".", "0", "退格", "完成"),
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.forEach { key ->
                    val isDone = key == "完成"
                    val isSecondaryAction = key == "保存再记" || key == "+" || key == "-" || key == "退格"
                    val containerColor = when {
                        isDone -> MaterialTheme.colorScheme.primary
                        key == "保存再记" -> MaterialTheme.colorScheme.secondaryContainer
                        isSecondaryAction -> MaterialTheme.colorScheme.surfaceContainerHighest
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                    val contentColor = when {
                        isDone -> MaterialTheme.colorScheme.onPrimary
                        key == "保存再记" -> MaterialTheme.colorScheme.onSecondaryContainer
                        else -> MaterialTheme.colorScheme.onSurface
                    }

                    val keyDescription = when (key) {
                        "+" -> "加"
                        "-" -> "减"
                        "退格" -> "退格删除"
                        "." -> "小数点"
                        else -> key
                    }

                    Surface(
                        onClick = {
                            if (hapticEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            when (key) {
                                "保存再记" -> onSaveAgain()
                                "完成" -> onDone()
                                else -> onKey(key)
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .semantics { contentDescription = keyDescription },
                        shape = OmniShapeTokens.mediumSmall,
                        color = containerColor,
                        contentColor = contentColor,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (isDone && isSaving) "保存中" else key,
                                style = when (key) {
                                    "保存再记", "退格" -> MaterialTheme.typography.titleSmall
                                    "完成" -> MaterialTheme.typography.titleMedium
                                    else -> MaterialTheme.typography.titleLarge
                                },
                                fontWeight = if (isDone) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}
