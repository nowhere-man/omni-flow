package com.omniflow.android.ui.feature.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.LedgerScopePill
import com.omniflow.android.ui.TransactionEditorUiState
import com.omniflow.android.ui.amountColor
import com.omniflow.android.ui.designsystem.components.OmniChoice
import com.omniflow.android.ui.designsystem.components.OmniChoiceRow
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.feature.editor.components.EditorAttributeRow
import com.omniflow.android.ui.feature.editor.components.EditorKeypad
import com.omniflow.android.ui.feature.editor.components.PagedCategoryGrid
import com.omniflow.android.ui.feature.editor.components.TransactionEntryPanel
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.TransactionType
import kotlinx.datetime.Instant

@Composable
fun TransactionEditorContent(
    state: TransactionEditorUiState,
    onDismiss: () -> Unit,
    onExcluded: (Boolean) -> Unit,
    onType: (TransactionType) -> Unit,
    onLedger: (String?) -> Unit,
    onAccount: (Account) -> Unit,
    onCategory: (String?) -> Unit,
    onReorderPrimary: (List<String>) -> Unit,
    onCreateSecondary: suspend (Category, String) -> Result<Unit>,
    onTag: (String) -> Unit,
    onNote: (String) -> Unit,
    onDate: (Instant) -> Unit,
    onAmountKey: (String) -> Unit,
    onSaveAgain: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedCategory = state.categories.firstOrNull { it.id == state.categoryId }
    val primaryId = selectedCategory?.parentId ?: selectedCategory?.id
    val primaryCategories = state.categories.filter { it.parentId == null && it.type == state.type }
    val secondaryCategories = state.categories.filter { it.parentId == primaryId && it.type == state.type }
    val selectedPrimary = state.categories.firstOrNull { it.id == primaryId }
    val selectedSecondary = selectedCategory?.takeIf { it.parentId != null }
    var noteFocused by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        val compactHeight = maxHeight < 520.dp
        val topContent: @Composable (Modifier, androidx.compose.ui.unit.Dp) -> Unit = { topMod, availableHeight ->
            val gridHeight = if (compactHeight) 144.dp else (availableHeight - 48.dp * 3 - 8.dp * 3).coerceAtLeast(96.dp)
            Column(
                modifier = topMod.padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    LedgerScopePill(
                        modifier = Modifier.weight(1f),
                        label = state.ledgers.firstOrNull { it.id == state.ledgerId }?.name ?: "选择账本",
                        ledgers = state.ledgers,
                        onAll = null,
                        onSelected = { onLedger(it.id) },
                        selectedLedgerId = state.ledgerId,
                    )
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "关闭") }
                }

                OmniChoiceRow(Modifier.fillMaxWidth()) {
                    val options = listOf(TransactionType.EXPENSE, TransactionType.INCOME)
                    options.forEachIndexed { index, type ->
                        OmniChoice(
                            accent = amountColor(type),
                            selected = state.type == type,
                            onClick = { onType(type) },
                            index = index, count = options.size,
                            label = {
                                Text(
                                    when (type) {
                                        TransactionType.EXPENSE -> "支出"
                                        TransactionType.INCOME -> "收入"
                                    }
                                )
                            },
                        )
                    }
                }

                if (primaryCategories.isEmpty()) {
                    Text("选择账本后加载分类", style = OmniTypographyTokens.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    PagedCategoryGrid(
                        categories = primaryCategories,
                        selectedId = primaryId,
                        onSelected = onCategory,
                        onReordered = onReorderPrimary,
                        resetSignal = state.error,
                        modifier = Modifier.fillMaxWidth().heightIn(max = gridHeight),
                    )
                }

                EditorAttributeRow(
                    state = state,
                    onAccount = onAccount,
                    onTag = onTag,
                    onDate = onDate,
                    onExcluded = onExcluded,
                )
            }
        }

        val bottomContent: @Composable () -> Unit = {
            TransactionEntryPanel(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                state = state,
                primary = selectedPrimary,
                selectedSecondary = selectedSecondary,
                secondaryCategories = secondaryCategories,
                onSecondary = onCategory,
                onCreateSecondary = onCreateSecondary,
                onNote = onNote,
                onDate = onDate,
                onNoteFocusChanged = { noteFocused = it },
            )

            AnimatedContent(targetState = noteFocused, label = "editorInput") { typing ->
                if (typing) {
                    Button(
                        onClick = onDone,
                        enabled = !state.isSaving && !state.isLoading,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    ) { Text("完成") }
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 1.dp,
                    ) {
                        EditorKeypad(
                            isSaving = state.isSaving || state.isLoading,
                            expression = state.amountInput.any { it in "+-*/" },
                            onKey = onAmountKey,
                            onSaveAgain = onSaveAgain,
                            onDone = onDone,
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        val outerHeight = maxHeight
        if (compactHeight) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                topContent(Modifier.fillMaxWidth(), outerHeight)
                bottomContent()
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    topContent(Modifier.verticalScroll(rememberScrollState()), maxHeight)
                }
                bottomContent()
            }
        }
    }
}
