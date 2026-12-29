package com.omniflow.android.ui.feature.more

import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.omniflow.android.OmniFlowApplication
import com.omniflow.android.AiProviderProfile
import com.omniflow.android.AiSettings
import com.omniflow.android.ui.designsystem.components.OmniExpressiveSwitch
import com.omniflow.android.ui.designsystem.components.OmniSettingsGroup
import com.omniflow.android.ui.designsystem.components.OmniSettingsRow
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.SemanticBadgeType

/**
 * 智能分类设置：仅保留分类建议开关与多模型供应商配置（新增、切换、编辑、移除）。
 */
@Composable
fun AiSettingsPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val credentials = (LocalContext.current.applicationContext as OmniFlowApplication).aiCredentials
    var settings by remember { mutableStateOf(credentials.load()) }
    var showAddSheet by remember { mutableStateOf(false) }
    var editingProvider by remember { mutableStateOf<AiProviderProfile?>(null) }

    fun updateSettings(updated: AiSettings) {
        settings = updated
        credentials.save(updated)
    }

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
                            onClick = { updateSettings(settings.copy(enabled = !settings.enabled)) },
                            trailing = {
                                OmniExpressiveSwitch(
                                    checked = settings.enabled,
                                    onCheckedChange = { updateSettings(settings.copy(enabled = it)) },
                                )
                            },
                        )
                    }
                }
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

            if (settings.providers.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text(
                                text = "暂未配置模型",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = { showAddSheet = true },
                                shape = OmniShapeTokens.button,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("新增模型配置")
                            }
                        }
                    }
                }
            } else {
                items(settings.providers, key = { it.id }) { provider ->
                    val isSelected = settings.activeProvider?.id == provider.id
                    AiProviderCard(
                        provider = provider,
                        selected = isSelected,
                        onSelect = {
                            updateSettings(settings.copy(activeProviderId = provider.id))
                        },
                        onEdit = { editingProvider = provider },
                        onDelete = {
                            val remaining = settings.providers.filterNot { it.id == provider.id }
                            val nextActive = if (settings.activeProviderId == provider.id) {
                                remaining.firstOrNull()?.id
                            } else {
                                settings.activeProviderId
                            }
                            updateSettings(
                                settings.copy(
                                    providers = remaining,
                                    activeProviderId = nextActive,
                                ),
                            )
                        },
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showAddSheet) {
        AiProviderEditSheet(
            initial = null,
            onDismiss = { showAddSheet = false },
            onSave = { created ->
                val updatedProviders = settings.providers + created
                val activeId = settings.activeProviderId ?: created.id
                updateSettings(
                    settings.copy(
                        providers = updatedProviders,
                        activeProviderId = activeId,
                    ),
                )
                showAddSheet = false
            },
        )
    }

    editingProvider?.let { target ->
        AiProviderEditSheet(
            initial = target,
            onDismiss = { editingProvider = null },
            onSave = { updated ->
                val updatedProviders = settings.providers.map { if (it.id == target.id) updated else it }
                updateSettings(settings.copy(providers = updatedProviders))
                editingProvider = null
            },
        )
    }
}
