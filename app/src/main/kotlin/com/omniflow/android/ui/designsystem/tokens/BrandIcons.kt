package com.omniflow.android.ui.designsystem.tokens

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.omniflow.android.R

data class BrandIconOption(
    val key: String,
    val label: String,
    @DrawableRes val drawableRes: Int,
    val brandColor: Color,
    val keywords: List<String>,
)

object BrandIcons {
    val AccountBrandOptions: List<BrandIconOption> = listOf(
        // 支付与电商
        BrandIconOption("brand_alipay", "支付宝", R.drawable.brand_alipay, Color(0xFF1677FF), listOf("支付宝", "花呗", "余额宝")),
        BrandIconOption("brand_wechat", "微信", R.drawable.brand_wechat, Color(0xFF07C160), listOf("微信", "零钱")),
        BrandIconOption("brand_jd", "京东", R.drawable.brand_jd, Color(0xFFE1251B), listOf("京东", "白条")),
        BrandIconOption("brand_meituan", "美团", R.drawable.brand_meituan, Color(0xFFFFB300), listOf("美团")),
        // 国有与主流银行
        BrandIconOption("brand_cmb", "招商", R.drawable.brand_cmb, Color(0xFFC8161D), listOf("招商", "招行")),
        BrandIconOption("brand_icbc", "工行", R.drawable.brand_icbc, Color(0xFFC8161D), listOf("工商", "工行")),
        BrandIconOption("brand_ccb", "建行", R.drawable.brand_ccb, Color(0xFF0052A5), listOf("建设", "建行")),
        BrandIconOption("brand_abc", "农行", R.drawable.brand_abc, Color(0xFF009874), listOf("农业", "农行")),
        BrandIconOption("brand_boc", "中行", R.drawable.brand_boc, Color(0xFFB71C1C), listOf("中国银行", "中行")),
        BrandIconOption("brand_bocom", "交行", R.drawable.brand_bocom, Color(0xFF003B8F), listOf("交通", "交行")),
        BrandIconOption("brand_psbc", "邮储", R.drawable.brand_psbc, Color(0xFF007A4D), listOf("邮政", "邮储")),
        // 股份与城商银行
        BrandIconOption("brand_citic", "中信", R.drawable.brand_citic, Color(0xFFD71920), listOf("中信")),
        BrandIconOption("brand_cgb", "广发", R.drawable.brand_cgb, Color(0xFFC8161D), listOf("广发")),
        BrandIconOption("brand_spdb", "浦发", R.drawable.brand_spdb, Color(0xFF004B97), listOf("浦发", "浦东")),
        BrandIconOption("brand_czb", "浙商", R.drawable.brand_czb, Color(0xFFD48806), listOf("浙商")),
        BrandIconOption("brand_hfbank", "恒丰", R.drawable.brand_hfbank, Color(0xFF1B4D89), listOf("恒丰")),
        BrandIconOption("brand_bocd", "成都", R.drawable.brand_bocd, Color(0xFFF57C00), listOf("成都")),
        BrandIconOption("brand_xab", "西安", R.drawable.brand_xab, Color(0xFFD32F2F), listOf("西安")),
        BrandIconOption("brand_qnbank", "秦农", R.drawable.brand_qnbank, Color(0xFFD92B2B), listOf("秦农")),
        BrandIconOption("brand_webank", "微众", R.drawable.brand_webank, Color(0xFF455A64), listOf("微众")),
        // 投资理财
        BrandIconOption("brand_ths", "同花顺", R.drawable.brand_ths, Color(0xFFE53935), listOf("同花顺", "证券", "股票")),
        // 通用兜底
        BrandIconOption("brand_wallet", "通用", R.drawable.brand_wallet, Color(0xFF455A64), emptyList()),
    )

    private val optionByKey: Map<String, BrandIconOption> = AccountBrandOptions.associateBy { it.key }

    fun findBrandOption(iconKey: String?, name: String? = null): BrandIconOption? {
        val key = iconKey?.lowercase()?.trim().orEmpty()
        if (key.isNotEmpty()) {
            optionByKey[key]?.let { return it }
        }
        val n = name?.lowercase().orEmpty()
        if (n.isEmpty()) return null
        return AccountBrandOptions.firstOrNull { option ->
            option.keywords.any { kw -> n.contains(kw) }
        }
    }

    @DrawableRes
    fun findBrandDrawable(iconKey: String?, name: String? = null): Int? =
        findBrandOption(iconKey, name)?.drawableRes
}
