package com.omniflow.android.ui

import com.omniflow.android.ui.feature.ledger.LedgerCoverPickerSheet
import com.omniflow.android.ui.feature.ledger.OmniLedgerBadge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.omniflow.android.ui.designsystem.tokens.CategoryIconOption
import com.omniflow.android.ui.designsystem.tokens.categoryBadgeColors
import com.omniflow.android.ui.designsystem.tokens.getCategoryIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.core.domain.model.Ledger

/** 图标选择网格，账户和分类共用；以前账户是把 `wallet-cards` 这种 key 字符串直接列给用户看。 */
@Composable
internal fun IconPickerGrid(
    options: List<CategoryIconOption>,
    selectedKey: String,
    modifier: Modifier = Modifier,
    onSelected: (String) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(56.dp),
        modifier = modifier.heightIn(max = 200.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(options, key = { it.key }) { option ->
            val selected = option.key == selectedKey
            val colors = categoryBadgeColors(option.key)
            Surface(
                onClick = { onSelected(option.key) },
                modifier = Modifier.size(56.dp),
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else colors.container,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = option.label,
                        modifier = Modifier.size(26.dp),
                        tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else colors.content,
                    )
                }
            }
        }
    }
}

/** 分类/标签/规则页顶部的账本选择条，点击弹出账本封面选择器。 */
@Composable
internal fun LedgerPickerBar(
    ledgers: List<Ledger>,
    selectedId: String?,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    onSelected: (String) -> Unit,
) {
    var showPicker by remember { mutableStateOf(false) }
    val selected = ledgers.firstOrNull { it.id == selectedId }
    Box(Modifier.fillMaxWidth().padding(contentPadding)) {
        Surface(
            onClick = { showPicker = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(OmniRadius.medium),
            color = surfaceCard(),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selected != null) {
                    OmniLedgerBadge(selected.coverKey, Modifier.size(32.dp), ledgerId = selected.id, iconSize = 18.dp)
                } else {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(24.dp), tint = mutedContent())
                }
                Spacer(Modifier.size(10.dp))
                Text(
                    selected?.name ?: "选择账本",
                    style = OmniText.titleRow,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Default.ExpandMore, contentDescription = null, modifier = Modifier.size(20.dp), tint = mutedContent())
            }
        }
    }
    if (showPicker) {
        LedgerCoverPickerSheet(
            ledgers = ledgers,
            selectedLedgerId = selectedId,
            onSelectLedger = { onSelected(it.id) },
            onDismiss = { showPicker = false },
        )
    }
}

/** 圆形图标底，账户行和分类行共用。 */
@Composable
internal fun RoundIcon(iconKey: String?, modifier: Modifier = Modifier, size: Int = 40) {
    val colors = categoryBadgeColors(iconKey)
    Surface(
        modifier = modifier.size(size.dp),
        shape = CircleShape,
        color = colors.container,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = getCategoryIcon(iconKey),
                contentDescription = null,
                modifier = Modifier.size((size * 0.55).toInt().dp),
                tint = colors.content,
            )
        }
    }
}
