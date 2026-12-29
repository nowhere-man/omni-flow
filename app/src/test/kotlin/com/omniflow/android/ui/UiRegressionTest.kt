package com.omniflow.android.ui

import androidx.compose.ui.graphics.Color
import com.omniflow.android.ui.feature.analytics.donutSlices
import com.omniflow.android.ui.feature.analytics.selectedShare
import com.omniflow.android.ui.feature.search.findSelection
import com.omniflow.android.ui.feature.search.searchAmountFilter
import com.omniflow.android.ui.feature.search.searchForCategory
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.CategoryBreakdownItem
import com.omniflow.core.domain.model.CategoryShareItem
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.categoryShares
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UiRegressionTest {
    @Test
    fun donutPreservesDirectAndSecondaryAmountsAndAggregatesOnlyOverflow() {
        val categories = (1..8).map { index ->
            CategoryBreakdownItem("p$index", "分类$index", null, Money(100), emptyList())
        }
        val palette = listOf(Color.Red, Color.Green)
        assertEquals(8, categories.categoryShares(false).donutSlices(palette).size)
        val mixed = categories + CategoryBreakdownItem(
            "p9", "分类9", null, Money(150),
            listOf(CategoryShareItem("s", "子分类", null, Money(60))),
        )
        val rows = mixed.categoryShares(true)
        assertEquals(90, rows.single { it.categoryId == "p9" }.amount.minor)
        assertEquals(1.0, rows.sumOf { it.shareRatio }, 0.00001)
        val slices = rows.donutSlices(palette)
        assertEquals(8, slices.size)
        assertEquals("其他", slices.last().label)
        assertEquals(250.0, slices.last().value)
        assertEquals(950.0, slices.sumOf { it.value })
        for (row in rows.drop(7)) {
            val selected = rows.selectedShare(row.categoryId, slices)!!
            assertEquals(row.categoryId, selected.id)
            assertEquals(row.categoryName, selected.label)
            assertEquals(row.amount.minor.toDouble(), selected.value)
        }
        assertEquals(slices.last(), rows.selectedShare(slices.last().id, slices))
        assertEquals(emptyList(), emptyList<CategoryShareItem>().donutSlices(palette))
    }

    @Test
    fun searchRestoresChildOnlyUnderItsOwnParentAndDirection() {
        val expense = Category("e", "l", null, "支出分类", null, TransactionType.EXPENSE)
        val income = Category("i", "l", null, "收入分类", null, TransactionType.INCOME)
        val child = income.copy(id = "i2", parentId = income.id, name = "其他")
        val categories = listOf(expense, expense.copy(id = "e2", parentId = expense.id, name = "其他"), income, child)
        assertEquals(child, categories.findSelection(null, income.name, child.name, null, null))
        assertEquals(child, categories.findSelection(null, "", "", income.id, child.id))
        assertNull(categories.findSelection(TransactionType.EXPENSE, income.name, child.name, null, null))
    }

    @Test
    fun decimalInputsRejectExtraPrecisionAndOverflow() {
        assertEquals(Money(123), "1.23".toMoneyOrNull())
        assertNull("1.234".toMoneyOrNull())
        assertNull("9999999999999999999".toMoneyOrNull())
        assertNull(".".toMoneyOrNull())
    }

    @Test
    fun amountRangeReportsInvalidDraftsBeforeConstructingAQuery() {
        assertTrue(searchAmountFilter("20", "10").isFailure)
        assertTrue(searchAmountFilter("0.123", "").isFailure)
        assertEquals(Money(2000), searchAmountFilter("20", "").getOrThrow().minimum)
        assertNull(searchAmountFilter("", "10").getOrThrow().minimum)
    }

    @Test
    fun categoryDetailKeepsLedgerAndBothLevelsWhenOpeningSearch() {
        val parent = Category("p", "book", null, "主分类", null, TransactionType.EXPENSE)
        val child = parent.copy(id = "c", name = "子分类", parentId = parent.id)
        val categories = listOf(parent.copy(id = "other", ledgerId = "other"), parent, child)
        val query = categories.searchForCategory(child)
        assertEquals(LedgerScope.Single("book"), query.scope)
        assertEquals("p", query.primaryCategoryId)
        assertEquals("主分类", query.primaryCategoryText)
        assertEquals("c", query.secondaryCategoryId)
        assertEquals("子分类", query.secondaryCategoryText)
        assertNull(categories.searchForCategory(parent).secondaryCategoryId)
    }
}
