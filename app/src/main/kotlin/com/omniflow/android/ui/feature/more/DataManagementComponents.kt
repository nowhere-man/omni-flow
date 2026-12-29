@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.omniflow.android.ui.feature.more

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.MoreUiState
import com.omniflow.android.ui.OmniTextField
import com.omniflow.android.ui.backupTimeText
import com.omniflow.android.ui.designsystem.components.OmniBadgeIcon
import com.omniflow.android.ui.designsystem.components.OmniChoice
import com.omniflow.android.ui.designsystem.components.OmniChoiceRow
import com.omniflow.android.ui.designsystem.components.OmniProgressRing
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.designsystem.tokens.SemanticBadgeType
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.android.ui.designsystem.tokens.semanticBadgeColors
import com.omniflow.core.domain.model.RemoteBackupMeta
import com.omniflow.core.domain.model.SyncOperation
import com.omniflow.core.domain.model.SyncPhase
import com.omniflow.core.domain.model.SyncState

internal fun SyncState.label(): String {
    val action = if (operation == SyncOperation.RESTORE) "恢复" else "备份"
    return when (phase) {
        SyncPhase.IDLE -> when {
            config == null -> "未配置同步"
            awaitingChoice -> "等待选择数据来源"
            else -> "云端备份就绪"
        }
        SyncPhase.RUNNING -> "正在$action · ${((progress ?: 0f) * 100).toInt()}%"
        SyncPhase.SUCCESS -> "${action}成功"
        SyncPhase.ERROR -> "${action}失败"
    }
}

@Composable
internal fun SyncStatusHubCard(
    state: MoreUiState,
    onSyncNow: () -> Unit,
) {
    val sync = state.syncState
    val ready = !state.isLoadingBackups && sync.phase != SyncPhase.RUNNING && sync.config != null

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = OmniShapeTokens.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OmniBadgeIcon(
                    icon = Icons.Default.CloudSync,
                    badgeType = SemanticBadgeType.SYSTEM,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        sync.label(),
                        style = OmniTypographyTokens.titleRow,
                    )
                    Text(
                        "本机上次备份：${sync.lastBackupAt?.backupTimeText() ?: "暂无记录"}",
                        style = OmniTypographyTokens.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (sync.phase == SyncPhase.RUNNING) {
                    val progress = sync.progress
                    if (progress == null) {
                        LoadingIndicator(Modifier.size(32.dp))
                    } else {
                        OmniProgressRing(
                            progress = progress, color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 4.dp, size = 40.dp, wavy = true,
                        )
                    }
                }
            }

            if (sync.awaitingChoice) {
                Text(
                    if (sync.backups.isEmpty()) "请先读取云端历史，再决定恢复云端备份或上传本机数据。"
                    else "检测到云端已有备份，请选择下方快照恢复，或手动备份本机数据。",
                    style = OmniTypographyTokens.caption,
                )
            }
            sync.errorMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = OmniTypographyTokens.caption)
            }

            Button(
                onClick = onSyncNow,
                enabled = ready && (!sync.awaitingChoice || sync.backups.isNotEmpty()),
                shape = OmniShapeTokens.button,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (sync.awaitingChoice) "使用本机数据开始备份" else "立即备份")
            }
        }
    }
}

internal data class ConnectionStatus(val message: String, val failed: Boolean = false)

@Composable
internal fun WebDavConfigCard(
    endpoint: String,
    username: String,
    password: String,
    retention: Int,
    expanded: Boolean,
    isTesting: Boolean,
    testStatus: ConnectionStatus?,
    onToggleExpand: () -> Unit,
    onEndpointChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onRetentionChange: (Int) -> Unit,
    canSave: Boolean,
    onSave: () -> Unit,
    onTest: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = OmniShapeTokens.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(OmniShapeTokens.medium)
                    .clickable(onClick = onToggleExpand).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OmniBadgeIcon(
                    icon = Icons.Default.Storage,
                    badgeType = SemanticBadgeType.SYSTEM,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("WebDAV 服务配置", style = OmniTypographyTokens.titleRow)
                    if (endpoint.isNotBlank()) {
                        Text(
                            "云端最多保留 $retention 份快照",
                            style = OmniTypographyTokens.caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "折叠" else "展开",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                "备份包含账务数据、自定义封面和 AI API Key。文件仅压缩，未加密，请使用私有目录。头像和 WebDAV 配置不上传。",
                style = OmniTypographyTokens.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OmniTextField(
                        value = endpoint,
                        onValueChange = onEndpointChange,
                        label = "服务器地址",
                        placeholder = "https://dav.jianguoyun.com/dav/",
                        leadingIcon = Icons.Default.CloudSync,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            autoCorrectEnabled = false,
                            capitalization = KeyboardCapitalization.None,
                        ),
                    )
                    OmniTextField(
                        value = username,
                        onValueChange = onUsernameChange,
                        label = "账户用户名",
                        placeholder = "your-account@example.com",
                        leadingIcon = Icons.Default.Tune,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            autoCorrectEnabled = false,
                            capitalization = KeyboardCapitalization.None,
                        ),
                    )
                    OmniTextField(
                        value = password,
                        onValueChange = onPasswordChange,
                        label = "应用授权密码",
                        placeholder = "WebDAV 专用密码或 Token",
                        isPassword = true,
                        leadingIcon = Icons.Default.Lock,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false,
                            capitalization = KeyboardCapitalization.None,
                        ),
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("云端最多保留份数", style = OmniTypographyTokens.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val retentionOptions = listOf(1, 3, 5, 10)
                        OmniChoiceRow(Modifier.fillMaxWidth()) {
                            retentionOptions.forEachIndexed { index, count ->
                                OmniChoice(
                                    selected = retention == count,
                                    onClick = { onRetentionChange(count) },
                                    index = index, count = retentionOptions.size,
                                    label = { Text("${count}份") },
                                )
                            }
                        }
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onSave,
                            enabled = canSave,
                            shape = OmniShapeTokens.button,
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Text("保存配置")
                        }
                        OutlinedButton(
                            onClick = onTest,
                            enabled = !isTesting && endpoint.isNotBlank(),
                            shape = OmniShapeTokens.button,
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Text(if (isTesting) "测试中…" else "测试连接")
                        }
                    }

                    testStatus?.let { status ->
                        Surface(
                            shape = OmniShapeTokens.small,
                            color = when {
                                isTesting -> MaterialTheme.colorScheme.surfaceContainerHigh
                                status.failed -> MaterialTheme.colorScheme.errorContainer
                                else -> incomeColor().copy(alpha = 0.12f)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                status.message,
                                style = OmniTypographyTokens.caption,
                                modifier = Modifier.padding(10.dp),
                                color = when {
                                    isTesting -> MaterialTheme.colorScheme.onSurfaceVariant
                                    status.failed -> MaterialTheme.colorScheme.onErrorContainer
                                    else -> incomeColor()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CloudSnapshotRow(
    backup: RemoteBackupMeta,
    shape: Shape,
    enabled: Boolean,
    onRestore: () -> Unit,
) {
    val systemColors = semanticBadgeColors(SemanticBadgeType.SYSTEM)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(systemColors.container, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.CloudDone,
                    contentDescription = null,
                    tint = systemColors.content,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(backup.createdAt.backupTimeText(), style = OmniTypographyTokens.titleRow)
                Text(
                    "设备：${backup.deviceId}",
                    style = OmniTypographyTokens.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            OutlinedButton(
                onClick = onRestore,
                enabled = enabled,
                shape = OmniShapeTokens.button,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(48.dp),
            ) {
                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("恢复", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
