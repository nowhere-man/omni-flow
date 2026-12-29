package com.omniflow.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.omniflow.android.ui.designsystem.tokens.omniColorScheme
import com.omniflow.android.ui.designsystem.tokens.omniTypography
import com.omniflow.android.ui.feature.batch.BatchActionBar
import com.omniflow.android.ui.feature.batch.BatchCallbacks
import com.omniflow.android.ui.feature.batch.BatchSelectionState
import com.omniflow.android.ui.feature.editor.components.EditorKeypad
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.ThemeColor
import com.omniflow.core.domain.model.TransactionListItem
import com.omniflow.core.domain.model.TransactionType
import kotlinx.datetime.Instant
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class CompactUiTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 1080, screenHeight = 2340, density = Density.XXHIGH, fontScale = 1.3f,
        ),
        theme = "android:style/Theme.Material.Light.NoActionBar",
        showSystemUi = false,
    )

    @Test
    fun compactSelection() {
        val item = TransactionListItem(
            "t", "l", "示例", "a", "示例", "c", "子分类", "分类", null,
            Money(123456789), TransactionType.EXPENSE, Instant.fromEpochSeconds(0), "示例", true, null,
        )
        val selection = BatchSelectionState { setOf(item.id) }.apply { startSelection(item.id) }
        for (dark in listOf(false, true)) {
            paparazzi.snapshot(name = if (dark) "dark" else "light") {
                MaterialExpressiveTheme(colorScheme = omniColorScheme(ThemeColor.MIST_BLUE, dark), typography = omniTypography) {
                    Surface(Modifier.fillMaxWidth()) {
                        Column {
                            SummaryCardRow(Money(123456789), Money(45678900))
                            TransactionItem(item, {}, selection = selection)
                            TransactionItem(item, {}, Modifier.fillMaxWidth(0.45f), selection, tile = true)
                            BatchActionBar(selection, { listOf(item) }, emptyList(), emptyList(), emptyList(),
                                BatchCallbacks({}, { _, _ -> }, { _, _ -> }, { _, _ -> }))
                            EditorKeypad(false, false, {}, {}, {})
                        }
                    }
                }
            }
        }
    }
}
