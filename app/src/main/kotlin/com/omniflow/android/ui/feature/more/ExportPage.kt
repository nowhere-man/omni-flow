package com.omniflow.android.ui.feature.more

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.ExportDateButton
import com.omniflow.android.ui.MoreUiState
import com.omniflow.android.ui.OmniFlowViewModel
import com.omniflow.android.ui.OmniText
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniSettingsControlRow
import com.omniflow.android.ui.designsystem.components.OmniSettingsGroup
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.SemanticBadgeType
import com.omniflow.android.ui.exportRange
import com.omniflow.android.ui.feature.ledger.LedgerCoverPickerSheet
import com.omniflow.android.ui.mutedContent
import com.omniflow.android.ui.surfaceInset
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime

/**
 * 导出账单（CSV，默认带 UTF-8 BOM）：
 * 第一步：选择筛选条件后点击「导出」生成预览；
 * 第二步：在预览页核对明细后点击「导出账单」保存 CSV 文件。
 */
@Composable
fun ExportPage(
    state: MoreUiState,
    viewModel: OmniFlowViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val today = remember { Clock.System.now().toLocalDateTime(AppTimeZone).date }

    var timeSpan by remember { mutableStateOf(ExportTimeSpan.ALL) }
    var startDate by remember { mutableStateOf(LocalDate(today.year, today.monthNumber, 1)) }
    var endDate by remember { mutableStateOf(today) }

    var ledgerScope by remember { mutableStateOf<LedgerScope>(LedgerScope.All) }
    var exportType by remember { mutableStateOf<TransactionType?>(null) }

    val exportDateRange: DateRange? = when (timeSpan) {
        ExportTimeSpan.ALL -> null
        ExportTimeSpan.THIS_MONTH -> exportRange(LocalDate(today.year, today.monthNumber, 1), today)
        ExportTimeSpan.THIS_YEAR -> exportRange(LocalDate(today.year, 1, 1), today)
        ExportTimeSpan.CUSTOM -> exportRange(startDate, endDate)
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.clearExportPreview() }
    }

    val preview = state.exportPreview
    val handleBack = {
        if (preview != null) {
            viewModel.clearExportPreview()
        } else {
            onBack()
        }
    }
    BackHandler(enabled = preview != null, onBack = handleBack)

    val coroutineScope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val csvContent = preview?.csvContent ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch(Dispatchers.IO) {
            val result = runCatching {
                val contentBytes = csvContent.toByteArray(Charsets.UTF_8)
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(contentBytes)
                } ?: error("无法打开导出目标文件")
            }
            withContext(Dispatchers.Main) {
                val msg = result.fold(
                    onSuccess = { "导出成功" },
                    onFailure = { "导出失败：${it.message ?: "写入出错"}" },
                )
                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    OmniSubPageScaffold(
        title = if (preview != null) "导出预览" else "导出账单",
        onBack = handleBack,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        ) {
            if (preview == null) {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item {
                        OmniSettingsGroup {
                            item {
                                OmniSettingsControlRow(
                                    title = "日期范围",
                                    icon = Icons.Default.DateRange,
                                    badgeType = SemanticBadgeType.IMPORT_EXPORT,
                                ) {
                                    Column {
                                        val spans = ExportTimeSpan.entries
                                        SingleChoiceSegmentedButtonRow(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(40.dp),
                                        ) {
                                            spans.forEachIndexed { index, span ->
                                                SegmentedButton(
                                                    selected = timeSpan == span,
                                                    onClick = { timeSpan = span },
                                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = spans.size),
                                                    label = {
                                                        Text(
                                                            text = span.label,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    },
                                                )
                                            }
                                        }

                                        AnimatedVisibility(visible = timeSpan == ExportTimeSpan.CUSTOM) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 8.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                ExportDateButton("开始日期", startDate, Modifier.weight(1f)) { startDate = it }
                                                ExportDateButton("结束日期", endDate, Modifier.weight(1f)) { endDate = it }
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                OmniSettingsControlRow(
                                    title = "账本范围",
                                    icon = Icons.AutoMirrored.Filled.MenuBook,
                                    badgeType = SemanticBadgeType.IMPORT_EXPORT,
                                ) {
                                    if (state.ledgers.size <= 3) {
                                        val ledgerOptions: List<Pair<LedgerScope, String>> =
                                            listOf(LedgerScope.All to "全部") +
                                                state.ledgers.map { LedgerScope.Single(it.id) to it.name }
                                        SingleChoiceSegmentedButtonRow(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(40.dp),
                                        ) {
                                            ledgerOptions.forEachIndexed { index, (scope, label) ->
                                                SegmentedButton(
                                                    selected = ledgerScope == scope,
                                                    onClick = { ledgerScope = scope },
                                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = ledgerOptions.size),
                                                    label = {
                                                        Text(
                                                            text = label,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    },
                                                )
                                            }
                                        }
                                    } else {
                                        var showLedgerPicker by remember { mutableStateOf(false) }
                                        val currentLabel = when (val scope = ledgerScope) {
                                            LedgerScope.All -> "全部账本"
                                            is LedgerScope.Single -> state.ledgers.firstOrNull { it.id == scope.ledgerId }?.name ?: "账本"
                                        }
                                        Surface(
                                            onClick = { showLedgerPicker = true },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(42.dp),
                                            shape = OmniShapeTokens.mediumSmall,
                                            color = surfaceInset(),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = currentLabel,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Icon(
                                                    imageVector = Icons.Default.ExpandMore,
                                                    contentDescription = null,
                                                    tint = mutedContent(),
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                        if (showLedgerPicker) {
                                            LedgerCoverPickerSheet(
                                                ledgers = state.ledgers,
                                                selectedLedgerId = (ledgerScope as? LedgerScope.Single)?.ledgerId,
                                                isAllSelected = ledgerScope is LedgerScope.All,
                                                onSelectAll = { ledgerScope = LedgerScope.All },
                                                onSelectLedger = { ledgerScope = LedgerScope.Single(it.id) },
                                                onDismiss = { showLedgerPicker = false },
                                            )
                                        }
                                    }
                                }
                            }
                            item {
                                OmniSettingsControlRow(
                                    title = "交易类型",
                                    icon = Icons.Default.FilterList,
                                    badgeType = SemanticBadgeType.IMPORT_EXPORT,
                                ) {
                                    val typeOptions = listOf(
                                        null to "全部",
                                        TransactionType.EXPENSE to "支出",
                                        TransactionType.INCOME to "收入",
                                    )
                                    SingleChoiceSegmentedButtonRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(40.dp),
                                    ) {
                                        typeOptions.forEachIndexed { index, (type, label) ->
                                            SegmentedButton(
                                                selected = exportType == type,
                                                onClick = { exportType = type },
                                                shape = SegmentedButtonDefaults.itemShape(index = index, count = typeOptions.size),
                                                label = {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        maxLines = 1,
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    state.error?.let {
                        item {
                            Text(it, color = MaterialTheme.colorScheme.error, style = OmniText.caption)
                        }
                    }

                    item { Spacer(Modifier.height(16.dp)) }
                }

                Button(
                    onClick = { viewModel.prepareExportPreview(ledgerScope, exportDateRange, exportType) },
                    enabled = !state.isExporting,
                    shape = OmniShapeTokens.button,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                        .height(52.dp),
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (state.isExporting) "正在生成预览…" else "导出",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        ExportPreviewSummaryCard(result = preview)
                    }

                    if (preview.previewRows.isEmpty()) {
                        item {
                            OmniEmptyState(
                                message = "当前筛选无明细可导出",
                                actionLabel = "重新筛选",
                                onAction = viewModel::clearExportPreview,
                            )
                        }
                    } else {
                        items(preview.previewRows, key = { it.id }) { row ->
                            ExportPreviewRowItem(row = row)
                        }
                    }

                    item { Spacer(Modifier.height(12.dp)) }
                }

                Button(
                    onClick = { launcher.launch("OmniFlow-Export-$today.csv") },
                    enabled = preview.exportedCount > 0,
                    shape = OmniShapeTokens.button,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                        .height(52.dp),
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (preview.exportedCount == 0) "无明细可导出" else "导出账单",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
