package com.omniflow.android.ui.feature.more

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.omniflow.android.AiProviderProfile
import com.omniflow.android.ui.rememberSheetSaveState
import com.omniflow.android.ui.designsystem.components.OmniConfirmSheet
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniExpressiveSwitch
import com.omniflow.android.ui.designsystem.components.OmniSettingsGroup
import com.omniflow.android.ui.designsystem.components.OmniSettingsRow
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.designsystem.tokens.SemanticBadgeType

/**
 * 智能分类设置：仅保留分类建议开关与多模型供应商配置（新增、切换、编辑、移除）。
 */
@Composable
internal fun AiSettingsPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AiSettingsViewModel = viewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val save = rememberSheetSaveState(settings)
    fun setEnabled(enabled: Boolean) {
        save.submit({ viewModel.setEnabled(enabled, settings) }) {}
    }
    var deleting by remember(settings) { mutableStateOf<AiProviderProfile?>(null) }
    var showAddSheet by remember(settings) { mutableStateOf(false) }
    var editingProvider by remember(settings) { mutableStateOf<AiProviderProfile?>(null) }

    OmniSubPageScaffold(
        title = "智能分类",
        onBack = onBack,
        modifier = modifier,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. 分类建议开关
            item {
                OmniSettingsGroup {
                    item {
                        OmniSettingsRow(
                            title = "分类建议",
                            icon = Icons.Default.AutoAwesome,
                            badgeType = SemanticBadgeType.AI,
                            onClick = { setEnabled(!settings.enabled) },
                            trailing = {
                                OmniExpressiveSwitch(
                                    checked = settings.enabled,
                                    onCheckedChange = ::setEnabled,
                                )
                            },
                        )
                    }
                }
            }

            save.error?.let { message ->
                item { Text(message, color = MaterialTheme.colorScheme.error) }
            }

            // 2. 模型配置标题与新增入口
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "模型配置",
                        style = OmniTypographyTokens.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (settings.providers.isNotEmpty()) {
                        TextButton(
                            onClick = { showAddSheet = true },
                            shape = OmniShapeTokens.button,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("新增")
                        }
                    }
                }
            }

            item {
                if (settings.providers.isEmpty()) {
                    OmniEmptyState(
                        message = "暂未配置模型",
                        icon = Icons.Default.AutoAwesome,
                        actionLabel = "新增模型配置",
                        onAction = { showAddSheet = true },
                    )
                } else {
                    OmniSettingsGroup(Modifier.alpha(if (settings.enabled) 1f else 0.8f)) {
                        settings.providers.forEach { provider ->
                            item {
                                AiProviderCard(
                                    provider = provider,
                                    selected = settings.activeProvider?.id == provider.id,
                                    onSelect = { save.submit({ viewModel.select(provider.id, settings) }) {} },
                                    onEdit = { editingProvider = provider },
                                    onDelete = { deleting = provider },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet || editingProvider != null) {
        fun close() {
            showAddSheet = false
            editingProvider = null
        }
        AiProviderEditSheet(
            initial = editingProvider,
            onDismiss = ::close,
            onSave = { viewModel.save(it, settings) },
        )
    }

    deleting?.let { target ->
        val remove = rememberSheetSaveState(target.id)
        OmniConfirmSheet(
            title = "移除「${target.name}」？",
            confirmText = "移除",
            message = remove.error,
            onDismiss = { if (!remove.saving) deleting = null },
            onConfirm = { remove.submit({ viewModel.remove(target.id, settings) }) { deleting = null } },
        )
    }
}
