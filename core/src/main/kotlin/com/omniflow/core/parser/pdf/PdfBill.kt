package com.omniflow.core.parser.pdf

import com.omniflow.core.parser.ImportFormat
import kotlin.math.abs

internal fun detectPdfFormat(pages: List<List<PdfTextRun>>): ImportFormat {
    val text = pages.asSequence().flatten().joinToString("") { it.text }
    return when {
        BocPdfBillParser.matches(text) -> ImportFormat.BOC
        CmbPdfBillParser.matches(text) -> ImportFormat.CMB
        else -> error("暂不支持这个 PDF 账单，目前只识别中国银行和招商银行交易流水")
    }
}

private const val LINE_TOLERANCE = 2f

/** 同一行的文字段 y 完全相同，容差只用来抵消浮点误差；续行在下方 8pt，不能被并进来。 */
internal fun groupIntoLines(runs: List<PdfTextRun>): List<List<PdfTextRun>> {
    val sorted = runs.filter { it.text.isNotBlank() }.sortedByDescending { it.y }
    val lines = mutableListOf<MutableList<PdfTextRun>>()
    sorted.forEach { run ->
        val current = lines.lastOrNull()
        if (current != null && abs(current.first().y - run.y) <= LINE_TOLERANCE) {
            current += run
        } else {
            lines += mutableListOf(run)
        }
    }
    lines.forEach { it.sortBy(PdfTextRun::x) }
    return lines
}
