package com.omniflow.android.ui.feature.more

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            ExportTimeSpan.entries.forEach { span ->
                                                FilterChip(
                                                    selected = timeSpan == span,
                                                    onClick = { timeSpan = span },
                                                    label = { Text(span.label) },
                                                    shape = RoundedCornerShape(12.dp),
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
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        FilterChip(
                                            selected = ledgerScope is LedgerScope.All,
                                            onClick = { ledgerScope = LedgerScope.All },
                                            label = { Text("全部账本") },
                                            shape = RoundedCornerShape(12.dp),
                                        )

                                        state.ledgers.forEach { ledger ->
                                            FilterChip(
                                                selected = ledgerScope is LedgerScope.Single && (ledgerScope as LedgerScope.Single).ledgerId == ledger.id,
                                                onClick = { ledgerScope = LedgerScope.Single(ledger.id) },
                                                label = { Text(ledger.name) },
                                                shape = RoundedCornerShape(12.dp),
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
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        listOf(
                                            null to "全部类型",
                                            TransactionType.EXPENSE to "支出",
                                            TransactionType.INCOME to "收入",
                                        ).forEach { (type, label) ->
                                            FilterChip(
                                                selected = exportType == type,
                                                onClick = { exportType = type },
                                                label = { Text(label) },
                                                shape = RoundedCornerShape(12.dp),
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
