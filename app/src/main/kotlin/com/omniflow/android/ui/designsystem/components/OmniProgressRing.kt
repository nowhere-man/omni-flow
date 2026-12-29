package com.omniflow.android.ui.designsystem.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Material 3 Expressive 环形进度组件 (预算仪表等核心视觉)。
 *
 * 规格契约：
 * - 纯 Canvas 绘制
 * - 顺畅弧度渲染 (StrokeCap.Round)
 * - 环心居中插槽 (内容由上层业务决定：剩余可用大字、日均胶囊等)
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OmniProgressRing(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    strokeWidth: Dp = 14.dp,
    size: Dp = 180.dp,
    wavy: Boolean = false,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val animatedProgress = remember { Animatable(0f) }

    LaunchedEffect(progress) {
        animatedProgress.animateTo(
            targetValue = progress.coerceIn(0f, 1f),
            animationSpec = spring(stiffness = Spring.StiffnessLow),
        )
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        if (wavy) {
            val stroke = Stroke(width = with(LocalDensity.current) { strokeWidth.toPx() }, cap = StrokeCap.Round)
            CircularWavyProgressIndicator(
                progress = { animatedProgress.value.coerceIn(0f, 1f) },
                modifier = Modifier.matchParentSize(),
                color = color,
                trackColor = trackColor,
                stroke = stroke,
                trackStroke = stroke,
            )
        } else Canvas(modifier = Modifier.matchParentSize()) {
            val strokePx = strokeWidth.toPx()
            val diameter = this.size.minDimension
            val arcSize = Size(diameter - strokePx, diameter - strokePx)
            val topLeft = Offset(
                (this.size.width - arcSize.width) / 2f,
                (this.size.height - arcSize.height) / 2f,
            )

            // 底轨
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            // 进度轨 (柔光外晕 + 渐变弧)
            if (animatedProgress.value > 0f) {
                val sweep = animatedProgress.value.coerceAtMost(1f) * 360f
                drawArc(
                    color = color.copy(alpha = 0.16f),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx + 6.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    brush = Brush.sweepGradient(
                        0f to color.copy(alpha = 0.72f),
                        0.5f to color,
                        1f to color.copy(alpha = 0.9f),
                    ),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }

        content()
    }
}
