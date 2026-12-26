package com.omniflow.android.ui.feature.more

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import com.omniflow.android.ui.designsystem.components.OmniSettingsGroup
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.mutedContent
import com.omniflow.core.domain.model.ImportPreviewPhase
import com.omniflow.core.parser.ImportFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 导入账单：三步向导 Stepper 工作台。
 * 全面开放 core 已实现的全部解析器（支付平台 / 银行 PDF & Excel / 青子迁移），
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
                uris.mapNotNull { uri ->
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: return@mapNotNull null
                    PendingImportFile(
                        ledgerId = targetLedgerId,
                        fileName = context.fileName(uri),
                        bytes = bytes,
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
        title = "导入账单",
        onBack = onBack,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 顶部常驻 Stepper 步进指示器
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
                ImportStep.PREVIEW -> {
                    state.importPreview?.let { preview ->
                        ImportPreviewSection(
                            preview = preview,
                            state = state,
                            viewModel = viewModel,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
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
                ImportStep.SOURCE -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        item {
                            LedgerPickerBar(state.ledgers, ledgerId) {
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
                            OmniSettingsGroup {
                                item {
                                    ImportSourceRow(
                                        format = null,
                                        title = "多文件批量导入（自动识别）",
                                        hint = "一次可选多份账单（微信/支付宝/京东/美团/招行/中行/建行/青子），按顺序逐个预览入账",
                                        enabled = sourceEnabled,
                                        onClick = {
                                            selectedFormat = null
                                            multiFileLauncher.launch(arrayOf("*/*"))
                                        },
                                    )
                                }
                            }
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
                            OmniSettingsGroup {
                                item {
                                    ImportSourceRow(
                                        format = ImportFormat.WECHAT,
                                        title = "微信支付",
                                        hint = "支持微信导出的 .xlsx 账单（支持多选）",
                                        enabled = sourceEnabled,
                                        onClick = {
                                            selectedFormat = ImportFormat.WECHAT
                                            multiFileLauncher.launch(arrayOf("*/*"))
                                        },
                                    )
                                }
                                item {
                                    ImportSourceRow(
                                        format = ImportFormat.ALIPAY,
                                        title = "支付宝",
                                        hint = "支持支付宝交易流水证明 .csv（支持多选）",
                                        enabled = sourceEnabled,
                                        onClick = {
                                            selectedFormat = ImportFormat.ALIPAY
                                            multiFileLauncher.launch(arrayOf("*/*"))
                                        },
                                    )
                                }
                                item {
                                    ImportSourceRow(
                                        format = ImportFormat.JD,
                                        title = "京东金融",
                                        hint = "支持京东账单导出 .csv（支持多选）",
                                        enabled = sourceEnabled,
                                        onClick = {
                                            selectedFormat = ImportFormat.JD
                                            multiFileLauncher.launch(arrayOf("*/*"))
                                        },
                                    )
                                }
                                item {
                                    ImportSourceRow(
                                        format = ImportFormat.MEITUAN,
                                        title = "美团",
                                        hint = "支持美团账单导出 .csv（支持多选）",
                                        enabled = sourceEnabled,
                                        onClick = {
                                            selectedFormat = ImportFormat.MEITUAN
                                            multiFileLauncher.launch(arrayOf("*/*"))
                                        },
                                    )
                                }
                            }
                        }

                        // 3. 银行交易流水（PDF / Excel）
                        item {
                            Text(
                                "银行流水（PDF / Excel）",
                                style = OmniText.caption,
                                color = mutedContent(),
                                modifier = Modifier.padding(start = 4.dp),
                            )
                        }
                        item {
                            OmniSettingsGroup {
                                item {
                                    ImportSourceRow(
                                        format = ImportFormat.CMB,
                                        title = "招商银行",
                                        hint = "支持招行 App 导出的交易流水 .pdf（支持多选）",
                                        enabled = sourceEnabled,
                                        onClick = {
                                            selectedFormat = ImportFormat.CMB
                                            multiFileLauncher.launch(arrayOf("application/pdf", "*/*"))
                                        },
                                    )
                                }
                                item {
                                    ImportSourceRow(
                                        format = ImportFormat.BOC,
                                        title = "中国银行",
                                        hint = "支持中行 App 导出的交易流水 .pdf（支持多选）",
                                        enabled = sourceEnabled,
                                        onClick = {
                                            selectedFormat = ImportFormat.BOC
                                            multiFileLauncher.launch(arrayOf("application/pdf", "*/*"))
                                        },
                                    )
                                }
                                item {
                                    ImportSourceRow(
                                        format = ImportFormat.CCB,
                                        title = "建设银行",
                                        hint = "支持建行网银/App 导出的明细 .xls（支持多选）",
                                        enabled = sourceEnabled,
                                        onClick = {
                                            selectedFormat = ImportFormat.CCB
                                            multiFileLauncher.launch(arrayOf("*/*"))
                                        },
                                    )
                                }
                            }
                        }

                        // 4. 外部记账迁移
                        item {
                            Text(
                                "其他账本迁移",
                                style = OmniText.caption,
                                color = mutedContent(),
                                modifier = Modifier.padding(start = 4.dp),
                            )
                        }
                        item {
                            OmniSettingsGroup {
                                item {
                                    ImportSourceRow(
                                        format = ImportFormat.QINGZI,
                                        title = "青子记账",
                                        hint = "支持青子记账导出的 .json 备份文件",
                                        enabled = sourceEnabled,
                                        onClick = {
                                            selectedFormat = ImportFormat.QINGZI
                                            multiFileLauncher.launch(arrayOf("application/json", "*/*"))
                                        },
                                    )
                                }
                            }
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

internal fun Context.fileName(uri: Uri): String {
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) return cursor.getString(0)
    }
    return uri.lastPathSegment ?: "import"
}
