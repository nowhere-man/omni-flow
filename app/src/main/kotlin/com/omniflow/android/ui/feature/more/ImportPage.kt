package com.omniflow.android.ui.feature.more

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.ImportPreviewSection
import com.omniflow.android.ui.LedgerPickerBar
import com.omniflow.android.ui.MoreUiState
import com.omniflow.android.ui.OmniFlowViewModel
import com.omniflow.android.ui.OmniText
import com.omniflow.android.ui.PendingImportFile
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.designsystem.tokens.SemanticBadgeType
import com.omniflow.android.ui.designsystem.tokens.semanticBadgeColors
import com.omniflow.android.ui.mutedContent
import com.omniflow.core.domain.model.ImportPreviewPhase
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

    val multiFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        val targetLedgerId = ledgerId ?: return@rememberLauncherForActivityResult
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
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

    OmniSubPageScaffold(
        title = if (currentStep == ImportStep.PREVIEW) "预览确认" else "导入账单",
        onBack = onBack,
        bottomPadding = if (currentStep == ImportStep.PREVIEW) 0.dp else OmniSpacingTokens.pageVertical,
        modifier = modifier,
        actions = {
            if (currentStep == ImportStep.PREVIEW) {
                val badgeColors = semanticBadgeColors(SemanticBadgeType.IMPORT_EXPORT)
                Surface(
                    shape = OmniShapeTokens.button,
                    color = badgeColors.container,
                ) {
                    Text(
                        text = "第 2 / 3 步",
                        style = MaterialTheme.typography.labelMedium,
                        color = badgeColors.content,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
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
                        LazyColumn(
                            modifier = Modifier.weight(1f),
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

                            if (state.accounts.isEmpty()) {
                                item {
                                    OmniEmptyState(
                                        message = "暂无可用账户",
                                        subtitle = "导入的交易需要落到具体账户，请先在账户管理中创建账户",
                                        actionLabel = "管理账户",
                                        onAction = onNavigateToAccounts,
                                    )
                                }
                            }

                            val sourceEnabled = ledgerId != null && state.accounts.isNotEmpty() && !state.isImporting

                            // 1. 多文件批量导入（自动识别格式）
                            item {
                                Text(
                                    "批量导入",
                                    style = OmniText.caption,
                                    color = mutedContent(),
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
                                    style = OmniText.caption,
                                    color = mutedContent(),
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
                                    style = OmniText.caption,
                                    color = mutedContent(),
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

                            if (state.isImporting) {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        Text(
                                            when (state.importPreview?.phase) {
                                                ImportPreviewPhase.DETECTING -> "正在识别账单格式…"
                                                ImportPreviewPhase.PARSING -> "正在解析交易明细…"
                                                ImportPreviewPhase.ENRICHING -> "正在匹配规则、记忆与去重…"
                                                ImportPreviewPhase.SUGGESTING -> "正在请求 AI 分类建议…"
                                                else -> "正在处理账单文件…"
                                            },
                                            style = OmniText.caption,
                                            color = mutedContent(),
                                        )
                                    }
                                }
                            }

                            state.error?.let { err ->
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            err,
                                            color = MaterialTheme.colorScheme.error,
                                            style = OmniText.caption,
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

                            item { Spacer(Modifier.height(16.dp)) }
                        }
                    }
                }
            }
        }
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
