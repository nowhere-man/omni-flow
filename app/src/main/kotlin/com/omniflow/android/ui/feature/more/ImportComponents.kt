package com.omniflow.android.ui.feature.more

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.ImportSourceIcon
import com.omniflow.android.ui.OmniText
import com.omniflow.android.ui.designsystem.components.OmniBadgeIcon
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.designsystem.tokens.SemanticBadgeType
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.android.ui.designsystem.tokens.semanticBadgeColors
import com.omniflow.android.ui.mutedContent
import com.omniflow.core.domain.model.ImportPreviewPhase
import com.omniflow.core.parser.ImportFormat
import kotlinx.coroutines.delay

enum class ImportStep(val title: String, val index: Int) {
    SOURCE("选来源", 1),
    PREVIEW("预览确认", 2),
    DONE("完成", 3),
}

@Composable
internal fun ImportStepperHeader(
    currentStep: ImportStep,
    modifier: Modifier = Modifier,
) {
    val importBadgeColors = semanticBadgeColors(SemanticBadgeType.IMPORT_EXPORT)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ImportStep.entries.forEachIndexed { index, step ->
                val isActive = step == currentStep
                val isCompleted = step.index < currentStep.index

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isActive -> MaterialTheme.colorScheme.primary
                                    isCompleted -> importBadgeColors.container
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isCompleted) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = importBadgeColors.content,
                            )
                        } else {
                            Text(
                                text = "${step.index}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = step.title,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = if (isActive) MaterialTheme.colorScheme.onSurface else mutedContent(),
                    )
                }

                if (index < ImportStep.entries.size - 1) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
    }
}

/**
 * 批量导入主卡片：全宽通栏，简洁展示入口与图标。
 */
@Composable
internal fun ImportBatchCard(
    title: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.38f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OmniBadgeIcon(
                icon = Icons.Default.FileUpload,
                badgeType = SemanticBadgeType.IMPORT_EXPORT,
                contentDescription = title,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * 单个导入来源卡片：2 列网格内展示品牌图标与名称，不附带冗余描述。
 */
@Composable
internal fun ImportSourceCard(
    format: ImportFormat,
    title: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .alpha(if (enabled) 1f else 0.38f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ImportSourceIcon(
                format = format,
                modifier = Modifier.size(36.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun ImportBatchQueueBanner(
    currentIndex: Int,
    totalFiles: Int,
    fileName: String?,
    onSkipCurrent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = OmniShapeTokens.mediumSmall,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "批量进度 $currentIndex / $totalFiles · ${fileName.orEmpty()}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onSkipCurrent,
                shape = OmniShapeTokens.button,
            ) {
                Text("跳过此文件", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
internal fun RecentImportReceiptCard(
    message: String,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val importBadgeColors = semanticBadgeColors(SemanticBadgeType.IMPORT_EXPORT)

    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(importBadgeColors.container, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = importBadgeColors.content,
                    modifier = Modifier.size(28.dp),
                )
            }

            Text(
                "导入完成",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )

            Text(
                message,
                style = OmniText.caption,
                color = mutedContent(),
            )

            Surface(
                onClick = onContinue,
                shape = OmniShapeTokens.button,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(
                    "继续导入",
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

private data class ImportPipelineStage(
    val phase: ImportPreviewPhase,
    val title: String,
)

private val ImportPipelineStages = listOf(
    ImportPipelineStage(ImportPreviewPhase.DETECTING, "识别账单格式"),
    ImportPipelineStage(ImportPreviewPhase.PARSING, "解析交易明细"),
    ImportPipelineStage(ImportPreviewPhase.ENRICHING, "匹配规则、历史记忆与去重"),
    ImportPipelineStage(ImportPreviewPhase.SUGGESTING, "AI 智能分类建议"),
)

/**
 * M3 Expressive 导入解析与 AI 分类实时处理面板：
 * 取代原来藏在列表底部的细进度条，居中清晰呈现 4 阶段管线、AI 呼吸动画、实时耗时与取消入口，彻底消除“卡死感”。
 */
@Composable
internal fun ImportProcessingStage(
    phase: ImportPreviewPhase?,
    fileName: String?,
    parsedItemCount: Int,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activePhase = phase ?: ImportPreviewPhase.DETECTING
    val activeIndex = ImportPipelineStages.indexOfFirst { it.phase == activePhase }.coerceAtLeast(0)
    val isAiPhase = activePhase == ImportPreviewPhase.SUGGESTING

    var elapsedSeconds by remember(fileName) { mutableIntStateOf(0) }
    LaunchedEffect(fileName) {
        while (true) {
            delay(1000L)
            elapsedSeconds++
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "import-processing-pulse")
    val haloScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "halo-scale",
    )
    val haloAlpha by pulseTransition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.48f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "halo-alpha",
    )

    val badgeColors = semanticBadgeColors(
        if (isAiPhase) SemanticBadgeType.AI else SemanticBadgeType.IMPORT_EXPORT,
    )
    val ringColor by animateColorAsState(
        targetValue = if (isAiPhase) badgeColors.content else MaterialTheme.colorScheme.primary,
        label = "processing-ring-color",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = OmniShapeTokens.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 呼吸光晕 + 圆形进度环 + 中心语义徽标
            Box(
                modifier = Modifier.size(84.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .scale(haloScale)
                        .clip(CircleShape)
                        .background(badgeColors.container.copy(alpha = haloAlpha)),
                )
                CircularProgressIndicator(
                    modifier = Modifier.size(72.dp),
                    color = ringColor,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeWidth = 4.dp,
                    strokeCap = StrokeCap.Round,
                )
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(badgeColors.container),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isAiPhase) Icons.Default.AutoAwesome else Icons.Default.Description,
                        contentDescription = null,
                        tint = badgeColors.content,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = when (activePhase) {
                        ImportPreviewPhase.DETECTING -> "正在识别账单格式"
                        ImportPreviewPhase.PARSING -> "正在解析交易明细"
                        ImportPreviewPhase.ENRICHING -> "正在匹配规则与去重"
                        ImportPreviewPhase.SUGGESTING -> "AI 正在智能分类"
                        ImportPreviewPhase.READY -> "准备完成"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                val subtitle = when {
                    isAiPhase && elapsedSeconds > 0 -> "AI 正在分析商户并推荐分类，已耗时 ${elapsedSeconds}s"
                    isAiPhase -> "AI 正在分析商户并推荐分类，请稍候…"
                    elapsedSeconds >= 2 -> "正在处理账单数据，已耗时 ${elapsedSeconds}s"
                    else -> "马上进入预览确认，请稍候…"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
                    ),
                    color = mutedContent(),
                    textAlign = TextAlign.Center,
                )
            }

            // 文件名 + 已解析笔数胶囊
            if (!fileName.isNullOrBlank() || parsedItemCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = buildString {
                            if (!fileName.isNullOrBlank()) append(fileName)
                            if (parsedItemCount > 0) {
                                if (isNotEmpty()) append(" · ")
                                append("已解析 $parsedItemCount 笔")
                            }
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }

            // 四阶段实时管线状态卡片
            Surface(
                shape = OmniShapeTokens.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ImportPipelineStages.forEachIndexed { index, stage ->
                        val isDone = index < activeIndex
                        val isCurrent = index == activeIndex
                        val stageAi = stage.phase == ImportPreviewPhase.SUGGESTING
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier.size(22.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                when {
                                    isDone -> {
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(incomeColor().copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = incomeColor(),
                                                modifier = Modifier.size(13.dp),
                                            )
                                        }
                                    }

                                    isCurrent -> {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.2.dp,
                                            color = if (stageAi) badgeColors.content else MaterialTheme.colorScheme.primary,
                                            strokeCap = StrokeCap.Round,
                                        )
                                    }

                                    else -> {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.outlineVariant),
                                        )
                                    }
                                }
                            }

                            Text(
                                text = stage.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                color = when {
                                    isCurrent -> MaterialTheme.colorScheme.onSurface
                                    isDone -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                                    else -> mutedContent().copy(alpha = 0.65f)
                                },
                                modifier = Modifier.weight(1f),
                            )

                            if (isCurrent) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (stageAi) {
                                        badgeColors.container
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    },
                                ) {
                                    Text(
                                        text = "进行中",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (stageAi) {
                                            badgeColors.content
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onCancel,
                shape = OmniShapeTokens.button,
                modifier = Modifier.height(42.dp),
            ) {
                Text("取消处理", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
