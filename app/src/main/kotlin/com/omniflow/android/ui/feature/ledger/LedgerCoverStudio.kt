package com.omniflow.android.ui.feature.ledger

import androidx.compose.foundation.layout.FlowRow
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.designsystem.tokens.getCategoryIcon
import com.omniflow.android.ui.designsystem.tokens.ledgerCoverGradient
import com.omniflow.core.domain.model.LedgerCoverSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerCoverStudioSheet(
    initialCoverKey: String?,
    ledgerName: String,
    onDismiss: () -> Unit,
    initialBitmap: Bitmap?,
    onSaveCover: (String, Bitmap?) -> Unit,
    modifier: Modifier = Modifier,
    ledgerId: String = "",
) {
    val context = LocalContext.current
    var currentKey by remember(initialCoverKey) {
        mutableStateOf(initialCoverKey ?: LedgerCoverSpec.fallback(ledgerId).encode())
    }

    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf(initialBitmap) }
    var decoding by remember { mutableStateOf(false) }
    val parsed = if (draft == null) LedgerCoverSpec.parse(currentKey, ledgerId) else null

    var selectedColor by remember(currentKey) {
        mutableStateOf(
            if (parsed is LedgerCoverSpec.Preset) parsed.colorKey else LedgerCoverSpec.PresetColors.first(),
        )
    }
    var selectedPattern by remember(currentKey) {
        mutableStateOf(
            if (parsed is LedgerCoverSpec.Preset) parsed.patternKey else LedgerCoverSpec.PresetPatterns.first(),
        )
    }
    var selectedIcon by remember(currentKey) {
        mutableStateOf(
            if (parsed is LedgerCoverSpec.Preset) parsed.iconKey else LedgerCoverSpec.PresetIcons.first(),
        )
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                decoding = true
                val bitmap = withContext(Dispatchers.IO) { decodeLedgerCover(context, uri) }
                if (bitmap != null) draft = bitmap
                decoding = false
            }
        }
    }

    OmniSheetScaffold(
        title = "封面工坊",
        onDismiss = onDismiss,
        onSave = {
            onSaveCover(currentKey, draft)
            onDismiss()
        },
        saveText = "确定",
        saveEnabled = !decoding,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 扁平 MD3 封面预览
            Box(modifier = Modifier.width(130.dp)) {
                LedgerCoverPreview(
                    name = ledgerName.ifBlank { "账本名" },
                    coverKey = currentKey,
                    draft = draft,
                    ledgerId = ledgerId,
                )
            }

            Spacer(Modifier.height(OmniSpacingTokens.medium))

            // 自定义相册图片入口
            OutlinedButton(
                onClick = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                shape = OmniShapeTokens.button,
            ) {
                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("从相册选取")
            }

            Spacer(Modifier.height(OmniSpacingTokens.medium))

            // 预置调色板
            Text(
                text = "封面配色",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.align(Alignment.Start),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(OmniSpacingTokens.small))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(LedgerCoverSpec.PresetColors) { colorKey ->
                    val gradient = ledgerCoverGradient(colorKey)
                    val isSelected = parsed is LedgerCoverSpec.Preset && selectedColor == colorKey

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(gradient.first)
                            .border(
                                width = if (isSelected) 3.dp else 0.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = CircleShape,
                            )
                            .clickable {
                                selectedColor = colorKey
                                draft = null
                                currentKey = LedgerCoverSpec.Preset(selectedColor, selectedPattern, selectedIcon).encode()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(OmniSpacingTokens.medium))

            // 纹样选择 (5 种 Canvas 几何纹样)
            Text(
                text = "封面纹样",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.align(Alignment.Start),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(OmniSpacingTokens.small))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val patternLabels = mapOf(
                    "grid" to "方眼",
                    "dots" to "波点",
                    "diagonal" to "斜纹",
                    "waves" to "同心波",
                    "clean" to "素面",
                )
                LedgerCoverSpec.PresetPatterns.forEach { pKey ->
                    FilterChip(
                        selected = parsed is LedgerCoverSpec.Preset && selectedPattern == pKey,
                        onClick = {
                            selectedPattern = pKey
                            draft = null
                            currentKey = LedgerCoverSpec.Preset(selectedColor, selectedPattern, selectedIcon).encode()
                        },
                        label = { Text(patternLabels[pKey] ?: pKey) },
                    )
                }
            }

            Spacer(Modifier.height(OmniSpacingTokens.medium))

            // 图标选择网格 (56dp 格子)
            Text(
                text = "封面图标",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.align(Alignment.Start),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(OmniSpacingTokens.small))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LedgerCoverSpec.PresetIcons.chunked(5).forEach { rowIcons ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowIcons.forEach { iKey ->
                            val isSelected = parsed is LedgerCoverSpec.Preset && selectedIcon == iKey
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.size(48.dp),
                                    onClick = {
                                            selectedIcon = iKey
                                            draft = null
                                            currentKey = LedgerCoverSpec.Preset(selectedColor, selectedPattern, selectedIcon).encode()
                                        },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = getCategoryIcon(iKey),
                                            contentDescription = null,
                                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            }
                        }
                        repeat(5 - rowIcons.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
