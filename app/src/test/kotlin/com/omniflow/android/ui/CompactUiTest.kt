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
import com.omniflow.android.ui.designsystem.components.SideBySideBarChart
import com.omniflow.android.ui.designsystem.components.SideBySideBarPoint
import com.omniflow.android.ui.designsystem.tokens.expenseColor
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.android.ui.designsystem.tokens.omniColorScheme
import com.omniflow.android.ui.designsystem.tokens.omniTypography
import com.omniflow.android.ui.feature.analytics.HealthSummaryCard
import com.omniflow.android.ui.feature.batch.BatchActionBar
import com.omniflow.android.ui.feature.batch.BatchCallbacks
import com.omniflow.android.ui.feature.batch.BatchSelectionState
import com.omniflow.android.ui.feature.editor.components.EditorKeypad
import com.omniflow.android.ui.feature.editor.components.TransactionEntryPanel
import com.omniflow.android.ui.feature.reconciliation.NetWorthLadderChart
import com.omniflow.core.domain.model.FinancialHealthSummary
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.MonthlyReconciliationMeta
import com.omniflow.core.domain.model.PeriodReconciliationSnapshot
import com.omniflow.core.domain.model.ThemeColor
import com.omniflow.core.domain.model.TransactionListItem
import com.omniflow.core.domain.model.TransactionType
import kotlinx.datetime.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@RunWith(Parameterized::class)
class CompactUiTest(private val fontScale: Float) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "fontScale={0}")
        fun sizes() = listOf(1f, 1.3f)
    }

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 1080, screenHeight = 2340, density = Density.XXHIGH, fontScale = fontScale,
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

    @Test
    fun compactFinance() {
        val zero = Money.Zero
        val large = Money(123456789)
        val now = Instant.fromEpochSeconds(0)
        val months = (1..12).map { month ->
            val period = "2026-${month.toString().padStart(2, '0')}"
            PeriodReconciliationSnapshot(
                period = period, depositAssets = large, investmentValue = zero,
                totalAssets = large, totalLiabilities = zero, netAssets = large + Money(month * 1000000L),
                previousNetAssets = large, effectiveIncome = Money(125000), totalCreditLimit = zero,
                meta = MonthlyReconciliationMeta(period, notes = "", updatedAt = now),
                derivedExpense = Money(month * 14000L), netSavings = zero, savingsRatePercent = 0.0,
                isRecorded = true,
            )
        }
        val points = months.mapIndexed { index, month ->
            SideBySideBarPoint(
                index.toString(), "${index + 1}月", if (index == 10) 0 else month.effectiveIncome.minor,
                month.derivedExpense.minor, month.effectiveIncome.asRmb(), month.derivedExpense.asRmb(),
                month.netSavings.asRmb(), month.period,
            )
        }
        for (dark in listOf(false, true)) {
            paparazzi.snapshot(name = if (dark) "finance-dark" else "finance-light") {
                MaterialExpressiveTheme(colorScheme = omniColorScheme(ThemeColor.MIST_BLUE, dark), typography = omniTypography) {
                    Surface(Modifier.fillMaxWidth()) {
                        Column {
                            HealthSummaryCard(FinancialHealthSummary(Money(98765432), large, 31), onSummaryClick = {})
                            SideBySideBarChart(points, incomeColor(), expenseColor())
                            NetWorthLadderChart(months, hideAmount = dark)
                            TransactionEntryPanel(
                                TransactionEditorUiState(amountInput = "1234567.89", occurredAt = now, note = "示例备注"),
                                null, null, emptyList(), {}, {}, {}, {}, {},
                            )
                        }
                    }
                }
            }
        }
    }
}
