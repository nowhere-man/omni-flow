package com.omniflow.android.ui.feature.editor.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.tokens.LocalOmniHapticEnabled
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.categoryBadgeColors
import com.omniflow.android.ui.designsystem.tokens.getCategoryIcon
import com.omniflow.core.domain.model.Category
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private val MaxCategoryCell = 42.dp
private val MinCategoryCell = 36.dp

@Composable
fun PagedCategoryGrid(
    categories: List<Category>,
    selectedId: String?,
    onSelected: (String?) -> Unit,
    onReordered: (List<String>) -> Unit,
    resetSignal: Any?,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = 4
        val naturalRows = ((categories.size + columns - 1) / columns).coerceIn(1, 3)
        val rowsPerPage = when {
            maxHeight >= MinCategoryCell * 3 + 16.dp -> minOf(3, naturalRows)
            maxHeight >= MinCategoryCell * 2 + 16.dp -> minOf(2, naturalRows)
            else -> 1
        }
        val perPage = columns * rowsPerPage
        val density = LocalDensity.current
        val haptics = LocalHapticFeedback.current
        val hapticEnabled = LocalOmniHapticEnabled.current
        var ordered by remember(categories, resetSignal) { mutableStateOf(categories) }
        val currentOnReordered by rememberUpdatedState(onReordered)
        var dragged by remember(categories, resetSignal) { mutableStateOf<Category?>(null) }
        var pointer by remember { mutableStateOf(Offset.Zero) }
        val pageCount = ((categories.size + perPage - 1) / perPage).coerceAtLeast(1)
        val selectedPage = categories.indexOfFirst { it.id == selectedId }.coerceAtLeast(0) / perPage
        val pagerState = rememberPagerState(initialPage = selectedPage, pageCount = { pageCount })
        LaunchedEffect(selectedId, perPage) {
            if (dragged == null) pagerState.scrollToPage(selectedPage)
        }

        val width = constraints.maxWidth
        val dotsHeight = if (pageCount > 1) 16.dp else 0.dp
        val cellHeight = ((maxHeight - dotsHeight) / rowsPerPage).coerceIn(MinCategoryCell, MaxCategoryCell)
        val cellHeightPx = with(density) { cellHeight.toPx() }
        val cellWidthPx = width.toFloat() / columns
        val cellWidth = with(density) { cellWidthPx.toDp() }
        val cellModifier = Modifier.width(cellWidth).height(cellHeight).padding(horizontal = 3.dp, vertical = 3.dp)

        fun cellAt(position: Offset, page: Int): Int {
            val col = (position.x / cellWidthPx).toInt().coerceIn(0, columns - 1)
            val row = (position.y / cellHeightPx).toInt().coerceIn(0, rowsPerPage - 1)
            return page * perPage + row * columns + col
        }

        fun moveTo(page: Int) {
            val item = dragged ?: return
            val from = ordered.indexOf(item)
            val to = cellAt(pointer, page).coerceAtMost(ordered.lastIndex)
            if (from == to) return
            ordered = ordered.toMutableList().apply { add(to, removeAt(from)) }
            if (hapticEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }

        val edge = with(density) { 20.dp.toPx() }
        val direction = when {
            dragged == null -> 0
            pointer.x < edge -> -1
            pointer.x > width - edge -> 1
            else -> 0
        }
        LaunchedEffect(dragged, direction, pagerState.currentPage) {
            val target = pagerState.currentPage + direction
            if (direction != 0 && target in 0 until pageCount) {
                delay(500)
                moveTo(target)
                pagerState.scrollToPage(target)
            }
        }

        Column(Modifier.fillMaxWidth()) {
            // 手势和拖动项都由翻页容器持有，换页时不会随原单元格销毁。
            Box(
                Modifier.fillMaxWidth().height(cellHeight * rowsPerPage)
                    .pointerInput(categories, resetSignal, width, cellHeightPx, rowsPerPage, hapticEnabled) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { start ->
                                pointer = start
                                dragged = ordered.getOrNull(cellAt(start, pagerState.currentPage))
                                if (dragged != null && hapticEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            },
                            onDrag = { change, _ ->
                                if (dragged != null) {
                                    change.consume()
                                    pointer = change.position
                                    moveTo(pagerState.currentPage)
                                }
                            },
                            onDragCancel = {
                                ordered = categories
                                dragged = null
                            },
                            onDragEnd = {
                                if (ordered != categories) currentOnReordered(ordered.map(Category::id))
                                dragged = null
                            },
                        )
                    },
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    userScrollEnabled = dragged == null,
                    verticalAlignment = Alignment.Top,
                ) { page ->
                    Box(Modifier.fillMaxSize()) {
                        ordered.drop(page * perPage).take(perPage).forEachIndexed { index, category ->
                            if (category != dragged) {
                                key(category.id) {
                                    val target by animateIntOffsetAsState(
                                        IntOffset(
                                            ((index % columns) * cellWidthPx).roundToInt(),
                                            ((index / columns) * cellHeightPx).roundToInt(),
                                        ),
                                        spring(),
                                        label = "categoryPosition",
                                    )
                                    CategoryCapsule(
                                        category = category,
                                        selected = selectedId == category.id,
                                        onClick = { onSelected(category.id) },
                                        modifier = Modifier.offset { target }.then(cellModifier),
                                    )
                                }
                            }
                        }
                    }
                }
                dragged?.let { item ->
                    CategoryCapsule(
                        category = item,
                        selected = true,
                        dragging = true,
                        onClick = {},
                        modifier = Modifier.offset {
                            IntOffset(
                                (pointer.x - cellWidthPx / 2).roundToInt().coerceIn(0, (width - cellWidthPx).roundToInt()),
                                (pointer.y - cellHeightPx / 2).roundToInt().coerceIn(0, ((rowsPerPage - 1) * cellHeightPx).roundToInt()),
                            )
                        }.then(cellModifier).graphicsLayer {
                            scaleX = 1.06f
                            scaleY = 1.06f
                            shape = CircleShape
                            shadowElevation = 4.dp.toPx()
                        },
                    )
                }
            }
            if (pageCount > 1) {
                Row(
                    Modifier.fillMaxWidth().height(16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(pageCount) { page ->
                        val active = pagerState.currentPage == page
                        val dotWidth by animateDpAsState(if (active) 18.dp else 6.dp, spring(), label = "page")
                        Box(
                            Modifier
                                .padding(horizontal = 3.dp)
                                .width(dotWidth).height(6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryTile(
    category: Category,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dragging: Boolean = false,
) {
    Surface(
        modifier = modifier,
        shape = OmniShapeTokens.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        tonalElevation = if (dragging) 8.dp else 0.dp,
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                val badgeColors = categoryBadgeColors(category.iconKey)
                Surface(
                    modifier = Modifier.size(36.dp),
                    shape = CircleShape,
                    color = badgeColors.container,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = getCategoryIcon(category.iconKey),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = badgeColors.content,
                        )
                    }
                }
                Text(
                    category.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun CategoryCapsule(
    category: Category,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dragging: Boolean = false,
) {
    val badgeColors = categoryBadgeColors(category.iconKey)
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        tonalElevation = if (dragging) 6.dp else 0.dp,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                imageVector = getCategoryIcon(category.iconKey),
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = if (selected) MaterialTheme.colorScheme.primary else badgeColors.content,
            )
            Text(
                category.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
        }
    }
}
