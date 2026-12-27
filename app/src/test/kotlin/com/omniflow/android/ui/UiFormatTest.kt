package com.omniflow.android.ui

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class UiFormatTest {
    @Test
    fun percentagesKeepDecimalPointAndGrowthSignsAcrossLocales() {
        val previous = Locale.getDefault(Locale.Category.FORMAT)
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.GERMANY)
            assertEquals("12.5%", formatPercent(12.46))
            assertEquals("+12.5%", formatPercent(12.46, signed = true))
            assertEquals("-12.5%", formatPercent(-12.46, signed = true))
            assertEquals("+0.0%", formatPercent(0.0, signed = true))
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, previous)
        }
    }
}
