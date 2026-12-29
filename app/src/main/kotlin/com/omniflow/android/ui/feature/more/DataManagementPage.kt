package com.omniflow.android.ui.feature.more

import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omniflow.android.WebDavCredentials
import com.omniflow.android.WebDavSyncAdapter
import com.omniflow.android.ui.MoreUiState
import com.omniflow.android.ui.OmniFlowViewModel
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.core.domain.model.DEFAULT_BACKUP_RETENTION
import com.omniflow.core.domain.model.RemoteBackupMeta
import com.omniflow.core.domain.model.SyncPhase
import kotlinx.coroutines.launch

@Composable
fun DataManagementPage(
    state: MoreUiState,
    viewModel: OmniFlowViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var endpoint by remember { mutableStateOf(WebDavCredentials.endpoint(context)) }
    var username by remember { mutableStateOf(WebDavCredentials.username(context)) }
    var password by remember { mutableStateOf(WebDavCredentials.password(context)) }
    val sync = state.syncState
    val busy = state.isLoadingBackups || sync.phase == SyncPhase.RUNNING
    val initialRetention = sync.config?.backupRetention ?: DEFAULT_BACKUP_RETENTION
    var confirmLocal by remember { mutableStateOf(false) }
    var retention by remember(initialRetention) { mutableIntStateOf(initialRetention) }
    var pendingRestore by remember { mutableStateOf<RemoteBackupMeta?>(null) }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }
    var configExpanded by remember { mutableStateOf(endpoint.isBlank()) }

    LaunchedEffect(sync.config != null) {
        if (sync.config != null && sync.backups.isEmpty() && !busy) viewModel.loadBackups()
    }

    OmniSubPageScaffold(
        title = "数据与同步",
        onBack = onBack,
        modifier = modifier,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. SyncStatusHubCard 状态中枢
            item {
                SyncStatusHubCard(
                    state = state,
                    onSyncNow = {
                        if (sync.awaitingChoice) confirmLocal = true else viewModel.syncNow()
                    },
                )
            }

            // 2. WebDAV 渐进折叠配置卡
            item {
                WebDavConfigCard(
                    endpoint = endpoint,
                    username = username,
                    password = password,
                    retention = retention,
                    expanded = configExpanded,
                    isTesting = isTesting,
                    testStatus = testStatus,
                    onToggleExpand = { configExpanded = !configExpanded },
                    onEndpointChange = { endpoint = it; testStatus = null },
                    onUsernameChange = { username = it; testStatus = null },
                    onPasswordChange = { password = it; testStatus = null },
                    onRetentionChange = { retention = it },
                    canSave = !busy && endpoint.isNotBlank(),
                    onSave = {
                        val address = endpoint
                        val user = username
                        val secret = password
                        testStatus = null
                        viewModel.configureSync(
                            retention,
                            saveConnection = { WebDavCredentials.save(context.applicationContext, address, user, secret) },
                            onSaved = { testStatus = "配置已保存" },
                        )
                    },
                    onTest = {
                        scope.launch {
                            isTesting = true
                            testStatus = "正在测试连接…"
                            val res = WebDavSyncAdapter.testConnection(endpoint, username, password)
                            testStatus = if (res.isSuccess) "连接成功！服务正常" else "连接失败: ${res.exceptionOrNull()?.message ?: "未知错误"}"
                            isTesting = false
                        }
                    },
                )
            }

            // 3. 云端历史快照时间轴
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "云端历史",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = viewModel::loadBackups,
                        enabled = !busy && sync.config != null,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "刷新快照",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (sync.backups.isEmpty()) {
                item {
                    OmniEmptyState(
                        icon = Icons.Default.CloudQueue,
                        message = if (state.isLoadingBackups) "正在读取云端历史…" else "暂无云端快照",
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            } else {
                items(sync.backups, key = { "${it.deviceId}-${it.backupId}" }) { backup ->
                    CloudSnapshotRow(
                        backup = backup,
                        enabled = !busy,
                        onRestore = { pendingRestore = backup },
                    )
                }
            }

            state.error?.let {
                item {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = OmniTypographyTokens.caption,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (confirmLocal) {
        AlertDialog(
            onDismissRequest = { confirmLocal = false },
            title = { Text("使用本机数据开始备份？") },
            text = { Text("将上传本机当前数据作为最新备份，超出保留份数的旧快照会被清理。若要找回旧数据，请取消并在云端历史中选择恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLocal = false
                    viewModel.syncNow(useLocalData = true)
                }) { Text("使用本机数据") }
            },
            dismissButton = { TextButton(onClick = { confirmLocal = false }) { Text("取消") } },
        )
    }

    pendingRestore?.let { backup ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("完整恢复备份？") },
            text = {
                Text("将用这份快照替换本机账务数据、账本封面、偏好和 AI 配置（含 API Key）。头像和 WebDAV 设置保持不变。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.restoreBackup(backup)
                        pendingRestore = null
                    },
                ) {
                    Text("确认恢复", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) {
                    Text("取消")
                }
            },
        )
    }
}
