package com.omniflow.android.ui.feature.more

import android.provider.OpenableColumns
import android.net.Uri
import android.content.Context
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.ImportPreviewSection
import com.omniflow.android.ui.LedgerPickerBar
import com.omniflow.android.ui.MoreUiState
import com.omniflow.android.ui.OmniFlowViewModel
import com.omniflow.android.ui.PendingImportFile
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.feature.account.RoleFilterRow
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.ImportPreviewPhase
import com.omniflow.core.domain.model.RoleId
import com.omniflow.core.parser.ImportFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 导入账单：三步向导 Stepper 工作台。
 * 全面开放 core 已实现的全部解析器（支付平台 / 银行 PDF & Excel），
 * 并支持 OpenMultipleDocuments 多文件批量队列导入。
 */
@Composable
fun ImportPage(
    state: MoreUiState,
    viewModel: OmniFlowViewModel,
    onBack: () -> Unit,
    onNavigateToAccounts: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ledgerId by remember(state.selectedLedgerId) { mutableStateOf(state.selectedLedgerId) }
    var selectedFormat by remember { mutableStateOf<ImportFormat?>(null) }
    var selectionMode by remember(state.importPreview?.sessionId) { mutableStateOf(false) }
    var showPreviewMenu by remember { mutableStateOf(false) }
    var showAbandonDialog by remember { mutableStateOf(false) }

    val effectiveRoles = remember(state.accountRoles, state.accounts) {
        AccountAggregator.resolveEffectiveRoles(
            roles = state.accountRoles.ifEmpty { AccountRole.DefaultRoles },
            referencedRoleIds = state.accounts.mapTo(mutableSetOf()) { it.ownerRole },
        )
    }
    var selectedRoleId by rememberSaveable { mutableStateOf<RoleId?>(null) }
    var roleInitialized by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(effectiveRoles, state.accounts) {
        if (!roleInitialized && state.accounts.isNotEmpty()) {
            selectedRoleId = effectiveRoles.firstOrNull { role ->
                state.accounts.any { it.ownerRole == role.id }
            }?.id ?: effectiveRoles.firstOrNull()?.id
            roleInitialized = true
        }
    }

    val multiFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        val targetLedgerId = ledgerId ?: return@rememberLauncherForActivityResult
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val targetRoleId = selectedRoleId
        scope.launch {
            val files = withContext(Dispatchers.IO) {
                val resolver = context.applicationContext.contentResolver
                uris.map { uri ->
                    PendingImportFile(
                        ledgerId = targetLedgerId,
                        fileName = context.fileName(uri),
                        readBytes = {
                            resolver.openInputStream(uri)?.use { it.readBytes() } ?: error("无法读取账单")
                        },
                        selectedFormat = selectedFormat,
                        ownerRoleId = targetRoleId,
                    )
                }
            }
            if (files.isNotEmpty()) {
                viewModel.importFiles(files)
            }
        }
    }

    val currentStep = when {
        state.importPreview?.phase == ImportPreviewPhase.READY -> ImportStep.PREVIEW
        state.importMessage != null && state.importPreview == null -> ImportStep.DONE
        else -> ImportStep.SOURCE
    }

    BackHandler(enabled = currentStep == ImportStep.PREVIEW && selectionMode) {
        selectionMode = false
    }

    OmniSubPageScaffold(
        title = when {
            currentStep == ImportStep.PREVIEW && selectionMode -> "批量选择"
            currentStep == ImportStep.PREVIEW -> "预览确认"
            else -> "导入账单"
        },
        onBack = {
            if (currentStep == ImportStep.PREVIEW && selectionMode) {
                selectionMode = false
            } else {
                onBack()
            }
        },
        bottomPadding = if (currentStep == ImportStep.PREVIEW) 0.dp else OmniSpacingTokens.pageVertical,
        modifier = modifier,
        actions = {
            if (currentStep == ImportStep.PREVIEW) {
                if (selectionMode) {
                    FilledTonalButton(
                        onClick = { selectionMode = false },
                        shape = OmniShapeTokens.button,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp),
                    ) {
                        Text("完成", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    IconButton(
                        onClick = { selectionMode = true },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Checklist,
                                    contentDescription = "批量选择",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showPreviewMenu = true },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "更多操作",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                        DropdownMenu(
                            expanded = showPreviewMenu,
                            onDismissRequest = { showPreviewMenu = false },
                            shape = OmniShapeTokens.medium,
                        ) {
                            DropdownMenuItem(
                                text = { Text("重新 AI 分类") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                enabled = !state.isImporting && !state.isResuggestingAi,
                                onClick = {
                                    showPreviewMenu = false
                                    viewModel.resuggestImport()
                                },
                            )
                            if (state.importBatchTotal > 1) {
                                DropdownMenuItem(
                                    text = { Text("跳过当前文件") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.SkipNext,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    enabled = !state.isImporting && !state.isResuggestingAi,
                                    onClick = {
                                        showPreviewMenu = false
                                        viewModel.skipCurrentQueuedImport()
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "放弃本次导入",
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    showPreviewMenu = false
                                    showAbandonDialog = true
                                },
                            )
                        }
                    }
                }
            }
        },
    ) {
        if (currentStep == ImportStep.PREVIEW) {
            // 预览态占满完整宽度与底部安全区，避免双重横向边距挤压列表内容
            Column(modifier = Modifier.fillMaxSize()) {
                if (state.importBatchTotal > 1) {
                    ImportBatchQueueBanner(
                        currentIndex = state.importBatchIndex,
                        totalFiles = state.importBatchTotal,
                        fileName = state.importFileName,
                        onSkipCurrent = viewModel::skipCurrentQueuedImport,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                state.importPreview?.let { preview ->
                    ImportPreviewSection(
                        preview = preview,
                        state = state,
                        viewModel = viewModel,
                        selectionMode = selectionMode,
                        onSelectionModeChange = { selectionMode = it },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ImportStepperHeader(currentStep = currentStep)

                if (state.importBatchTotal > 1 && currentStep != ImportStep.DONE) {
                    ImportBatchQueueBanner(
                        currentIndex = state.importBatchIndex,
                        totalFiles = state.importBatchTotal,
                        fileName = state.importFileName,
                        onSkipCurrent = viewModel::skipCurrentQueuedImport,
                    )
                }

                when (currentStep) {
                    ImportStep.DONE -> {
                        state.importMessage?.let { msg ->
                            Column(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                RecentImportReceiptCard(
                                    message = msg,
                                    onContinue = viewModel::cancelImport,
                                )
                            }
                        }
                    }

                    ImportStep.SOURCE, ImportStep.PREVIEW -> {
                        AnimatedContent(
                            targetState = state.isImporting,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            modifier = Modifier.weight(1f),
                            label = "import-source-or-processing",
                        ) { processing ->
                            if (processing) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    ImportProcessingStage(
                                        phase = state.importPreview?.phase,
                                        fileName = state.importFileName,
                                        parsedItemCount = state.importPreview?.items?.size ?: 0,
                                        onCancel = viewModel::cancelImport,
                                    )
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    item {
                                        LedgerPickerBar(
                                            ledgers = state.ledgers,
                                            selectedId = ledgerId,
                                            contentPadding = PaddingValues(0.dp),
                                        ) {
                                            ledgerId = it
                                            viewModel.selectMoreLedger(it)
                                        }
                                    }

                                    state.error?.let { err ->
                                        item {
                                            Surface(
                                                shape = OmniShapeTokens.medium,
                                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.ErrorOutline,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                    Text(
                                                        text = err,
                                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    if (state.importQueueRemaining > 0) {
                                                        TextButton(
                                                            onClick = viewModel::skipCurrentQueuedImport,
                                                            shape = OmniShapeTokens.button,
                                                        ) {
                                                            Text("继续下一个")
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    val roleScopedAccounts = selectedRoleId?.let { roleId ->
                                        state.accounts.filter { it.ownerRole == roleId }
                                    } ?: state.accounts
                                    val selectedRoleName = selectedRoleId?.let {
                                        AccountRole.displayNameFor(it, effectiveRoles)
                                    }

                                    if (state.accounts.isNotEmpty()) {
                                        item {
                                            Column(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 4.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = "账单归属角色",
                                                        style = OmniTypographyTokens.caption,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                    Text(
                                                        text = if (selectedRoleName != null) {
                                                            "仅筛选「$selectedRoleName」的 ${roleScopedAccounts.size} 个账户"
                                                        } else {
                                                            "不限角色 · 共 ${state.accounts.size} 个账户"
                                                        },
                                                        style = OmniTypographyTokens.caption,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                RoleFilterRow(
                                                    roles = effectiveRoles,
                                                    selectedRoleId = selectedRoleId,
                                                    onSelectRole = { selectedRoleId = it },
                                                    allLabel = "不限角色",
                                                )
                                            }
                                        }
                                    }

                                    if (state.accounts.isEmpty()) {
                                        item {
                                            OmniEmptyState(
                                                message = "暂无可用账户",
                                                subtitle = "导入的交易需要落到具体账户，请先在账户管理中创建账户",
                                                actionLabel = "管理账户",
                                                onAction = onNavigateToAccounts,
                                            )
                                        }
                                    } else if (roleScopedAccounts.isEmpty()) {
                                        item {
                                            OmniEmptyState(
                                                message = "「${selectedRoleName.orEmpty()}」下暂无账户",
                                                subtitle = "请先为该角色创建账户，或切换其他归属角色",
                                                actionLabel = "管理账户",
                                                onAction = onNavigateToAccounts,
                                            )
                                        }
                                    }

                                    val sourceEnabled = ledgerId != null && roleScopedAccounts.isNotEmpty()

                                    // 1. 多文件批量导入（自动识别格式）
                                    item {
                                        Text(
                                            "批量导入",
                                            style = OmniTypographyTokens.caption,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 4.dp),
                                        )
                                    }
                                    item {
                                        ImportBatchCard(
                                            title = "自动识别",
                                            enabled = sourceEnabled,
                                            onClick = {
                                                selectedFormat = null
                                                multiFileLauncher.launch(arrayOf("*/*"))
                                            },
                                        )
                                    }

                                    // 2. 常用支付与电商平台
                                    item {
                                        Text(
                                            "支付与电商平台",
                                            style = OmniTypographyTokens.caption,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 4.dp),
                                        )
                                    }
                                    item {
                                        ImportSourceCardGrid(
                                            sources = PaymentImportSources,
                                            enabled = sourceEnabled,
                                            onSelect = { option ->
                                                selectedFormat = option.format
                                                multiFileLauncher.launch(option.mimeTypes)
                                            },
                                        )
                                    }

                                    // 3. 银行交易流水（PDF / Excel）
                                    item {
                                        Text(
                                            "银行账单",
                                            style = OmniTypographyTokens.caption,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 4.dp),
                                        )
                                    }
                                    item {
                                        ImportSourceCardGrid(
                                            sources = BankImportSources,
                                            enabled = sourceEnabled,
                                            onSelect = { option ->
                                                selectedFormat = option.format
                                                multiFileLauncher.launch(option.mimeTypes)
                                            },
                                        )
                                    }

                                    item { Spacer(Modifier.height(16.dp)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAbandonDialog) {
        AlertDialog(
            onDismissRequest = { showAbandonDialog = false },
            shape = OmniShapeTokens.dialog,
            title = { Text("放弃本次导入？") },
            text = { Text("当前预览中已修改的分类、账户和跳过记录不会被保存。") },
            dismissButton = {
                OutlinedButton(
                    onClick = { showAbandonDialog = false },
                    shape = OmniShapeTokens.button,
                ) {
                    Text("继续核对")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAbandonDialog = false
                        selectionMode = false
                        viewModel.cancelImport()
                    },
                    shape = OmniShapeTokens.button,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("放弃导入")
                }
            },
        )
    }
}

internal fun Context.fileName(uri: Uri): String {
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) return cursor.getString(0)
    }
    return uri.lastPathSegment ?: "import"
}

private data class ImportSourceOption(
    val format: ImportFormat,
    val title: String,
    val mimeTypes: Array<String> = arrayOf("*/*"),
)

private val PaymentImportSources = listOf(
    ImportSourceOption(ImportFormat.WECHAT, "微信"),
    ImportSourceOption(ImportFormat.ALIPAY, "支付宝"),
    ImportSourceOption(ImportFormat.JD, "京东"),
    ImportSourceOption(ImportFormat.MEITUAN, "美团"),
)

private val BankImportSources = listOf(
    ImportSourceOption(ImportFormat.CMB, "招商银行", arrayOf("application/pdf", "*/*")),
    ImportSourceOption(ImportFormat.BOC, "中国银行", arrayOf("application/pdf", "*/*")),
    ImportSourceOption(ImportFormat.CCB, "建设银行"),
)

@Composable
private fun ImportSourceCardGrid(
    sources: List<ImportSourceOption>,
    enabled: Boolean,
    onSelect: (ImportSourceOption) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        sources.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowItems.forEach { option ->
                    Box(modifier = Modifier.weight(1f)) {
                        ImportSourceCard(
                            format = option.format,
                            title = option.title,
                            enabled = enabled,
                            onClick = { onSelect(option) },
                        )
                    }
                }
                repeat(2 - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}
