package com.omniflow.android.ui.feature.account

import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omniflow.android.R
import com.omniflow.android.ui.asRmb
import com.omniflow.android.ui.designsystem.tokens.BrandIcons
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.designsystem.tokens.accountCardGradient
import com.omniflow.android.ui.label
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.RoleId

internal val ACCOUNT_CARD_HEIGHT = 80.dp

/**
 * 公共账户图标徽章：展示匹配的品牌图标，未匹配时回退至通用钱包图标。
 */
@Composable
internal fun AccountIconBadge(
    account: Account,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier,
) {
    val drawableRes = BrandIcons.findBrandDrawable(account.iconKey, account.name) ?: R.drawable.brand_wallet
    Image(
        painter = painterResource(id = drawableRes),
        contentDescription = account.name,
        modifier = modifier
            .size(size)
            .clip(OmniShapeTokens.mediumSmall),
    )
}

/**
 * 账户能力简述：清晰区分银行账户（储蓄 / 信用卡 / 储蓄+信用）与其它类型。
 */
internal fun accountCapabilitySubtitle(account: Account): String = when (account.type) {
    AccountType.BANK -> when {
        account.hasCredit && account.balance.minor > 0L -> "银行 · 储蓄+信用"
        account.hasCredit -> "银行 · 信用卡"
        else -> "银行账户"
    }
    else -> account.type.label
}

/**
 * Material 3 Expressive 角色分组头：
 * 无笨重灰色横条底色，直接透出干净页面背景，以角色色点 + 标题排版 + 紧凑计数/额度微胶囊 + 弹簧旋转折叠指示构成清晰层级。
 */
@Composable
internal fun RoleSectionHeader(
    roleId: RoleId,
    roleName: String,
    accountCount: Int,
    totalCreditLimit: Money,
    collapsed: Boolean,
    collapsible: Boolean,
    onToggleCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = roleAccentColor(roleId)
    val chevronRotation by animateFloatAsState(
        targetValue = if (collapsed) -90f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "role-section-chevron",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .then(if (collapsible) Modifier.clickable(onClick = onToggleCollapse) else Modifier)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(accent),
        )
        Text(
            text = roleName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Text(
                text = "$accountCount 个",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
                ),
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }

        Spacer(Modifier.weight(1f))

        if (totalCreditLimit.minor > 0L) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Text(
                    text = "授信 ${totalCreditLimit.asRmb()}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
                    ),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }

        if (collapsible) {
            Icon(
                imageVector = Icons.Default.ExpandMore,
                contentDescription = if (collapsed) "展开" else "收起",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer { rotationZ = chevronRotation },
            )
        }
    }
}

@Composable
internal fun RoleBadge(
    roleId: RoleId,
    roleName: String = AccountRole.displayNameFor(roleId, AccountRole.DefaultRoles),
    modifier: Modifier = Modifier,
) {
    val accent = roleAccentColor(roleId)
    Surface(
        shape = CircleShape,
        color = accent.copy(alpha = 0.12f),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Text(
                text = roleName,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                fontWeight = FontWeight.Medium,
                color = accent,
                maxLines = 1,
            )
        }
    }
}

/**
 * 紧凑账户卡片（固定 80dp 高度以匹配 ReorderableColumn 长按拖拽排序）：
 * 聚焦账户身份（品牌图标、名称、银行储蓄/信用能力标签、备注；含授信额度时在右侧清晰展示）。
 */
@Composable
internal fun OmniBankCard(
    account: Account,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    roleName: String = AccountRole.displayNameFor(account.ownerRole, AccountRole.DefaultRoles),
    showRoleBadge: Boolean = false,
    showDragHandle: Boolean = false,
    dragging: Boolean = false,
    alpha: Float = 1.0f,
) {
    val hasCreditLimit = account.hasCredit
    val cardGradient = accountCardGradient(account)

    val subtitleText = listOfNotNull(
        accountCapabilitySubtitle(account),
        account.note?.takeIf(String::isNotBlank),
    ).joinToString(" · ")

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(ACCOUNT_CARD_HEIGHT)
            .clip(OmniShapeTokens.medium)
            .background(cardGradient)
            .border(
                width = if (dragging) 1.5.dp else 1.dp,
                color = if (dragging) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f * alpha)
                },
                shape = OmniShapeTokens.medium,
            )
            .clickable(onClick = onClick)
            .padding(
                start = if (showDragHandle) 10.dp else 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 12.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                if (showDragHandle) {
                    Icon(
                        imageVector = Icons.Default.DragIndicator,
                        contentDescription = "长按拖动排序",
                        tint = if (dragging) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        },
                        modifier = Modifier.size(18.dp),
                    )
                }

                AccountIconBadge(account = account, size = 40.dp)

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = account.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (showRoleBadge) {
                            RoleBadge(roleId = account.ownerRole, roleName = roleName)
                        }
                    }

                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (hasCreditLimit) {
                Spacer(Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "授信额度",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = account.creditLimit.asRmb(),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun DashedNewAccountCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strokeColor = MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(OmniShapeTokens.medium)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRoundRect(
                color = strokeColor,
                style = Stroke(
                    width = 1.8.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f),
                ),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(18.dp.toPx()),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "新建账户",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
