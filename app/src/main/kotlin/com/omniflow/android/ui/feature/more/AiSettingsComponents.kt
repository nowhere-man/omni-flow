package com.omniflow.android.ui.feature.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.omniflow.android.AiCategoryAdapter
import com.omniflow.android.AiProviderProfile
import com.omniflow.android.ui.rememberSheetSaveState
import com.omniflow.android.ui.OmniTextField
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.designsystem.tokens.SemanticBadgeType
import com.omniflow.android.ui.designsystem.tokens.semanticBadgeColors
import kotlinx.coroutines.launch

@Composable
internal fun AiProviderCard(
    provider: AiProviderProfile,
    selected: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val content = if (selected) colors.onPrimaryContainer else colors.onSurface

    Surface(
        onClick = onSelect,
        modifier = modifier.fillMaxWidth(),
        color = if (selected) colors.primaryContainer else Color.Transparent,
        contentColor = content,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                contentDescription = if (selected) "当前使用" else "选择",
                tint = content,
                modifier = Modifier.size(22.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(provider.name, style = MaterialTheme.typography.titleSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(provider.model, provider.baseUrl.toUri().host).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "编辑",
                    tint = content,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "移除",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AiProviderEditSheet(
    initial: AiProviderProfile?,
    onDismiss: () -> Unit,
    onSave: suspend (AiProviderProfile) -> Result<Unit>,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val aiColors = semanticBadgeColors(SemanticBadgeType.AI)

    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var baseUrl by remember(initial) { mutableStateOf(initial?.baseUrl.orEmpty()) }
    var apiKey by remember(initial) { mutableStateOf(initial?.apiKey.orEmpty()) }
    var model by remember(initial) { mutableStateOf(initial?.model.orEmpty()) }
    var testing by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf<String?>(null) }

    val draft = AiProviderProfile(
        id = remember(initial) { initial?.id ?: java.util.UUID.randomUUID().toString() },
        name = name.trim(),
        baseUrl = baseUrl.trim(),
        apiKey = apiKey,
        model = model.trim(),
    )
    val save = rememberSheetSaveState(draft.id)
    val canSave = draft.name.isNotBlank() && draft.baseUrl.isNotBlank() && draft.model.isNotBlank()

    OmniSheetScaffold(
        title = if (initial == null) "新增模型配置" else "编辑模型配置",
        onDismiss = { if (!save.saving) onDismiss() },
        onSave = { save.submit({ onSave(draft) }, onDismiss) },
        saveEnabled = canSave && !save.saving,
    ) {
        save.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OmniTextField(
                value = name,
                onValueChange = { name = it; testMessage = null },
                label = "供应商名称",
                placeholder = "例如 DeepSeek / OpenAI",
                leadingIcon = Icons.Default.Storefront,
            )

            OmniTextField(
                value = baseUrl,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                onValueChange = { baseUrl = it; testMessage = null },
                label = "Base URL",
                placeholder = "https://api.example.com/v1",
                leadingIcon = Icons.Default.CloudSync,
            )

            OmniTextField(
                value = apiKey,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                onValueChange = { apiKey = it; testMessage = null },
                label = "API Key",
                placeholder = "sk-...",
                isPassword = true,
                leadingIcon = Icons.Default.Lock,
            )

            OmniTextField(
                value = model,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                onValueChange = { model = it; testMessage = null },
                label = "Model",
                placeholder = "输入模型名称",
                leadingIcon = Icons.Default.AutoAwesome,
            )

            testMessage?.let { msg ->
                val isError = msg.contains("失败")
                Surface(
                    shape = OmniShapeTokens.small,
                    color = if (isError) MaterialTheme.colorScheme.errorContainer else aiColors.container,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = msg,
                        style = OmniTypographyTokens.caption,
                        color = if (isError) MaterialTheme.colorScheme.onErrorContainer else aiColors.content,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        testing = true
                        testMessage = null
                        scope.launch {
                            val result = AiCategoryAdapter(context).testConnection(draft)
                            testing = false
                            testMessage = result.getOrElse { "连接失败：${it.message ?: "未知错误"}" }
                        }
                    },
                    enabled = !testing && draft.baseUrl.isNotBlank() && draft.model.isNotBlank(),
                    shape = OmniShapeTokens.button,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text(if (testing) "测试中…" else "测试连接")
                }
            }
        }
    }
}
