package com.omniflow.android.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.omniflow.android.ui.feature.editor.TransactionEditorContent
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals

class EditorFocusTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 720, screenHeight = 1560, density = Density.XHIGH),
        theme = "android:style/Theme.Material.Light.NoActionBar",
        showSystemUi = false,
    )

    @Test
    fun imeChangesAvailableHeight() {
        val focused = mutableListOf<Boolean>()
        val view = ComposeView(paparazzi.context)
        view.setContent {
            var height by remember { mutableStateOf(710) }
            val owner = (LocalView.current as RootForTest).semanticsOwner
            LaunchedEffect(Unit) {
                fun note() = owner.getAllSemanticsNodes(false).first { it.config.contains(SemanticsActions.SetText) }
                repeat(2) { withFrameNanos {} }
                note().config[SemanticsActions.RequestFocus].action?.invoke()
                for (available in listOf(710, 430, 710)) {
                    height = available
                    repeat(4) { withFrameNanos {} }
                    focused.add(note().config[SemanticsProperties.Focused])
                }
            }
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    TransactionEditorContent(
                        TransactionEditorUiState(note = "示例", amountInput = "3.00"),
                        {}, {}, {}, {}, {}, {}, {}, { _, _ -> Result.success(Unit) },
                        {}, {}, {}, {}, {}, {}, modifier = Modifier.requiredHeight(height.dp),
                    )
                }
            }
        }
        paparazzi.gif(view, "focus", start = 0L, end = 1800L, fps = 12)
        assertEquals(listOf(true, true, true), focused)
    }
}
