package com.omniflow.core.parser.csv

import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.parser.ImportFormat
import java.io.File
import java.nio.charset.Charset
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CsvBillParserTest {
    private val parser = CsvBillParser()

    @Test
    fun parsesAlipayFixtureAndCombinesMerchantFieldsIntoNote() {
        val rows = parser.parse(
            ImportFormat.ALIPAY,
            fixture("支付宝.csv").readText(Charset.forName("GB18030")),
        ).getOrThrow()

        assertEquals(107, rows.size)
        assertEquals(Money(25_964), rows.first().amount)
        assertEquals(TransactionType.EXPENSE, rows.first().type)
        assertTrue(rows.first().note!!.contains("马克**店"))
        assertTrue(rows.first().note!!.contains("马克华菲"))
        assertNull(rows[3].type)
        assertTrue(rows[3].isExcluded)
    }

    @Test
    fun parsesJdAndMeituanFixtures() {
        val jdRows = parser.parse(ImportFormat.JD, fixture("京东.csv").readText()).getOrThrow()
        val meituanRows = parser.parse(ImportFormat.MEITUAN, fixture("美团.csv").readText()).getOrThrow()

        assertEquals(16, jdRows.size)
        assertEquals(18, meituanRows.size)
        assertEquals(Money(1_400), meituanRows.first().amount)
        assertEquals(TransactionType.EXPENSE, meituanRows.first().type)
        assertTrue(jdRows.first().note!!.contains("京东平台商户"))
    }

    @Test
    fun parsesJdAmountWithRefundSuffix() {
        val csv = """
            交易时间,商户名称,交易说明,金额,收/付款方式,交易状态,收/支,交易分类,交易订单号,商家订单号,备注
            2026-04-01 10:00:00,京东自营,日用品,70.32(已全额退款),白条,退款成功,不计收支,日用百货,ORDER1,M1,
            2026-04-02 12:30:00,京东超市,零食,120.50（已退款20.00）,银行卡,交易成功,支出,食品酒饮,ORDER2,M2,
        """.trimIndent()

        val rows = parser.parse(ImportFormat.JD, csv).getOrThrow()

        assertEquals(2, rows.size)
        assertEquals(Money(7_032), rows[0].amount)
        assertNull(rows[0].type)
        assertTrue(rows[0].isExcluded)
        assertEquals("退款成功", rows[0].tradeStatus)
        assertEquals(Money(12_050), rows[1].amount)
        assertEquals(TransactionType.EXPENSE, rows[1].type)
        assertEquals("交易成功", rows[1].tradeStatus)
        assertEquals(Money(2_000), rows[1].refundedAmount)
        assertNull(rows[0].refundedAmount)
    }

    @Test
    fun parsesMeituanMerchantOrderAndTradeType() {
        val csv = """
            交易创建时间,交易成功时间,交易类型,订单标题,收/支,支付方式,订单金额,实付金额,交易单号,商家单号,备注
            2026-04-01 10:00:00,2026-04-01 10:00:02,支付,示例午餐,支出,微信支付,35.00,30.00,MT-1,MO-123456,
            2026-04-02 12:00:00,2026-04-02 12:00:05,退款,示例午餐退款,收入,微信支付,10.00,10.00,MT-2,MO-123457,部分退
        """.trimIndent()

        val rows = parser.parse(ImportFormat.MEITUAN, csv).getOrThrow()

        assertEquals(2, rows.size)
        assertEquals("MO-123456", rows[0].merchantOrder)
        assertEquals("支付", rows[0].sourceCategory)
        assertNull(rows[0].tradeStatus)
        assertEquals(Money(3_000), rows[0].amount)
        assertEquals("MO-123457", rows[1].merchantOrder)
        assertEquals("退款", rows[1].sourceCategory)
        assertEquals("退款", rows[1].tradeStatus)
    }

    @Test
    fun parsesAlipayFamilyCardExpensesButKeepsNonExpenseNeutralRows() {
        val csv = """
            交易时间,交易分类,交易对方,对方账号,商品说明,收/支,金额,收/付款方式,交易状态,交易订单号,商家订单号,备注
            2026-04-01 10:00:00,餐饮美食,示例餐厅,a,午餐,不计收支,35.00,亲情卡,交易成功,FC1,O1,
            2026-04-01 11:00:00,日用百货,示例网店,a,纸巾,不计收支,20.00,亲情卡(家人),等待确认收货,FC2,O2,
            2026-04-01 12:00:00,退款,示例餐厅,a,退款,不计收支,10.00,亲情卡,退款成功,FC3,O1,
            2026-04-01 13:00:00,餐饮美食,示例餐厅,a,已取消订单,不计收支,15.00,亲情卡,交易关闭,FC4,O4,
            2026-04-01 14:00:00,信用借还,示例免押,a,信用免押,不计收支,5.00,亲情卡,交易成功,FC5,O5,
            2026-04-01 15:00:00,投资理财,示例基金,a,申购,不计收支,100.00,余额宝,交易成功,FC6,O6,
        """.trimIndent()

        val rows = parser.parse(ImportFormat.ALIPAY, csv).getOrThrow()

        assertEquals(TransactionType.EXPENSE, rows[0].type)
        assertEquals(false, rows[0].isExcluded)
        assertEquals(TransactionType.EXPENSE, rows[1].type)
        assertEquals(false, rows[1].isExcluded)
        for (index in 2..5) {
            assertNull(rows[index].type)
            assertTrue(rows[index].isExcluded)
        }
    }

    private fun fixture(name: String): File {
        val file = File("../examples/$name").takeIf(File::exists) ?: File("examples/$name")
        assumeTrue("本地真实账单样例不存在：$name", file.exists())
        return file
    }
}
