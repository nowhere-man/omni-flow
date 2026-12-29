package com.omniflow.android.ui.feature.account

import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.RoleId
import kotlin.math.abs

/**
 * 为任意动态角色 ID 返回一致的语义强调色。
 */
@Composable
internal fun roleAccentColor(roleId: RoleId): Color {
    val cs = MaterialTheme.colorScheme
    return when (roleId) {
        AccountRole.DEFAULT_HUSBAND_ID -> cs.primary
        AccountRole.DEFAULT_WIFE_ID -> cs.tertiary
        AccountRole.DEFAULT_FAMILY_ID -> cs.secondary
        else -> {
            val palette = listOf(cs.primary, cs.tertiary, cs.secondary, cs.error)
            palette[abs(roleId.hashCode()) % palette.size]
        }
    }
}

/**
 * 为任意动态角色 ID 返回一致的徽章容器色与前景色。
 */
@Composable
internal fun roleContainerColors(roleId: RoleId): Pair<Color, Color> {
    val cs = MaterialTheme.colorScheme
    return when (roleId) {
        AccountRole.DEFAULT_HUSBAND_ID -> cs.primaryContainer.copy(alpha = 0.6f) to cs.onPrimaryContainer
        AccountRole.DEFAULT_WIFE_ID -> cs.tertiaryContainer.copy(alpha = 0.6f) to cs.onTertiaryContainer
        AccountRole.DEFAULT_FAMILY_ID -> cs.secondaryContainer.copy(alpha = 0.6f) to cs.onSecondaryContainer
        else -> {
            val palette = listOf(
                cs.primaryContainer.copy(alpha = 0.6f) to cs.onPrimaryContainer,
                cs.tertiaryContainer.copy(alpha = 0.6f) to cs.onTertiaryContainer,
                cs.secondaryContainer.copy(alpha = 0.6f) to cs.onSecondaryContainer,
                cs.surfaceVariant to cs.onSurfaceVariant,
            )
            palette[abs(roleId.hashCode()) % palette.size]
        }
    }
}

/**
 * 公共角色筛选条（Material 3 Expressive 全圆角胶囊样式）：账户管理、家庭资产、对账中心三页复用。
 * 仅当传入 [onManageRoles] 时才展示末尾的「管理角色」入口（全 App 统一收口在账户管理）。
 */
@Composable
internal fun RoleFilterRow(
    roles: List<AccountRole>,
    selectedRoleId: RoleId?,
    onSelectRole: (RoleId?) -> Unit,
    modifier: Modifier = Modifier,
    allLabel: String = "全部",
    onManageRoles: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RolePill(
            label = allLabel,
            selected = selectedRoleId == null,
            dotColor = null,
            onClick = { onSelectRole(null) },
        )
        roles.forEach { role ->
            RolePill(
                label = role.name,
                selected = selectedRoleId == role.id,
                dotColor = roleAccentColor(role.id),
                onClick = { onSelectRole(role.id) },
            )
        }
        if (onManageRoles != null) {
            Surface(
                onClick = onManageRoles,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "管理角色",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun RolePill(
    label: String,
    selected: Boolean,
    dotColor: Color?,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

/**
 * 归属角色管理弹层：支持新增、重命名、删除（删除时自动迁移该角色下的账户至其他角色）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RoleManageSheet(
    roles: List<AccountRole>,
    onAddRole: (String) -> Unit,
    onRenameRole: (RoleId, String) -> Unit,
    onDeleteRole: (RoleId, RoleId) -> Unit,
    onDismiss: () -> Unit,
    errorMessage: String? = null,
) {
    var newRoleName by remember { mutableStateOf("") }
    var renamingRole by remember { mutableStateOf<AccountRole?>(null) }
    var deletingRole by remember { mutableStateOf<AccountRole?>(null) }

    OmniSheetScaffold(
        title = "管理角色",
        onDismiss = onDismiss,
        cancelText = "完成",
        onCancel = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            errorMessage?.let { err ->
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            roles.forEach { role ->
                Surface(
                    shape = OmniShapeTokens.mediumSmall,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RoleBadge(roleId = role.id, roleName = role.name)
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { renamingRole = role }) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "重命名",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (roles.size > 1) {
                            IconButton(onClick = { deletingRole = role }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "删除",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = newRoleName,
                    onValueChange = { newRoleName = it },
                    label = { Text("新增角色名称") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(
                    onClick = {
                        val trimmed = newRoleName.trim()
                        if (trimmed.isNotEmpty()) {
                            onAddRole(trimmed)
                            newRoleName = ""
                        }
                    },
                    enabled = newRoleName.isNotBlank(),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("添加")
                }
            }
        }
    }

    renamingRole?.let { target ->
        var editText by remember(target) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renamingRole = null },
            title = { Text("重命名角色") },
            text = {
                OutlinedTextField(
                    value = editText,
                    onValueChange = { editText = it },
                    label = { Text("角色名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameRole(target.id, editText.trim())
                        renamingRole = null
                    },
                    enabled = editText.isNotBlank() && editText.trim() != target.name,
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingRole = null }) { Text("取消") }
            },
        )
    }

    deletingRole?.let { target ->
        val fallback = roles.firstOrNull { it.id != target.id }
        if (fallback != null) {
            AlertDialog(
                onDismissRequest = { deletingRole = null },
                title = { Text("删除角色「${target.name}」") },
                text = {
                    Text(
                        text = "删除后，该角色下的账户和对账记录将自动归入「${fallback.name}」。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteRole(target.id, fallback.id)
                            deletingRole = null
                        },
                    ) {
                        Text("确认删除")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deletingRole = null }) { Text("取消") }
                },
            )
        }
    }
}
