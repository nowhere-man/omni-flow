package com.omniflow.android.ui.designsystem.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.tokens.LocalOmniHapticEnabled
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens

data class OmniBarSegment(
    val key: String,
    val weight: Float,
    val color: Color,
    val label: String = "",
)

/** 分段宽度始终保持真实占比。选中时仅增加高度。 */
@Composable
fun OmniSegmentBar(
    segments: List<OmniBarSegment>,
    modifier: Modifier = Modifier,
    selectedKey: String? = null,
    onSegmentClick: ((OmniBarSegment) -> Unit)? = null,
    height: Dp = 14.dp,
    gap: Dp = 2.dp,
) {
    val feedback = LocalHapticFeedback.current
    val haptic = LocalOmniHapticEnabled.current
    val visible = segments.filter { it.weight > 0f }
    if (visible.isEmpty()) {
        Box(modifier.fillMaxWidth().height(height).background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape))
        return
    }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val available = maxWidth - gap * visible.lastIndex
        val total = visible.sumOf { it.weight.toDouble() }.toFloat()
        Row(
            modifier = Modifier.fillMaxWidth().height(if (onSegmentClick == null) height else maxOf(height, 48.dp)),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            visible.forEachIndexed { index, segment ->
                val selected = selectedKey != null && segment.key == selectedKey
                val alpha by animateFloatAsState(
                    targetValue = if (selectedKey == null || selected) 1f else 0.45f,
                    label = "segmentAlpha",
                )
                val thickness by animateDpAsState(
                    targetValue = if (selected) height + 4.dp else height,
                    animationSpec = spring(),
                    label = "segmentHeight",
                )
                val start = if (index == 0) thickness / 2 else OmniShapeTokens.segmentRadius
                val end = if (index == visible.lastIndex) thickness / 2 else OmniShapeTokens.segmentRadius
                Box(
                    modifier = Modifier.weight(segment.weight).fillMaxHeight().then(
                        if (onSegmentClick == null || available * (segment.weight / total) < 48.dp) Modifier else Modifier
                            .semantics { contentDescription = segment.label }
                            .clickable {
                                if (haptic) feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onSegmentClick(segment)
                            },
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(thickness)
                            .background(segment.color.copy(alpha = alpha), RoundedCornerShape(start, end, end, start)),
                    )
                }
            }
        }
    }
}
