package com.omniflow.core.data.ai

import com.omniflow.core.domain.ai.CategoryOption
import com.omniflow.core.domain.ai.CategorySuggestionEntry
import com.omniflow.core.domain.model.CategoryId
import com.omniflow.core.domain.model.TransactionType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * OpenAI `/chat/completions` 的请求拼装和响应解析。
 *
 * 放在 core 而不是 app：这里是唯一需要防模型乱来的地方（编分类、加解释、套代码块），
 * 必须能在 JVM 单测里覆盖。app 那边只剩「把 body POST 出去」这一件事。
 * 用 kotlinx.serialization 而不是 `org.json`——后者在单测里是空壳桩，测不了。
 */
object OpenAiChatProtocol {
    /** 单批条目数。适中批次能显著减少模型漏编号和惯性重复同一分类的问题。 */
    const val BATCH_SIZE = 25

    private val json = Json { ignoreUnknownKeys = true }

    /** 属于支付通道/泛称、无真实消费分类语义的来源分类，传给模型只会制造噪音。 */
    private val GENERIC_SOURCE_CATEGORIES = setOf(
        "商户消费", "扫二维码付款", "二维码收款", "转账", "微信转账",
        "其他", "其它", "其他消费", "日常消费", "消费",
        "快捷支付", "网上支付", "银联消费", "银联入账", "财付通", "支付宝", "微信支付",
    )

    fun endpoint(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        require(trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            "服务地址需要以 http:// 或 https:// 开头"
        }
        return if (trimmed.endsWith(PATH)) trimmed else trimmed + PATH
    }

    fun requestBody(
        model: String,
        entries: List<CategorySuggestionEntry>,
        options: List<CategoryOption>,
    ): String = JsonObject(
        mapOf(
            "model" to JsonPrimitive(model),
            // 分类判断要的是稳定而不是发挥，同一份账单重导两次结果应该一致
            "temperature" to JsonPrimitive(0),
            "messages" to JsonArray(
                listOf(
                    message("system", SYSTEM_PROMPT),
                    message("user", userPrompt(entries, options)),
                ),
            ),
        ),
    ).toString()

    /** 「测试连接」用的最小请求：一次就能验证地址、密钥和模型名三件事。 */
    fun pingBody(model: String): String = JsonObject(
        mapOf(
            "model" to JsonPrimitive(model),
            "temperature" to JsonPrimitive(0),
            "max_tokens" to JsonPrimitive(8),
            "messages" to JsonArray(listOf(message("user", "回复两个字：可用"))),
        ),
    ).toString()

    /** 取出模型回复的正文；服务端返回错误对象时把错误信息抛出来。 */
    fun parseContent(responseBody: String): String {
        val root = runCatching { json.parseToJsonElement(responseBody).jsonObject }
            .getOrElse { error("无法解析响应：${responseBody.take(160)}") }
        root["error"]?.let { failure ->
            val message = runCatching { failure.jsonObject["message"]?.jsonPrimitive?.contentOrNull }.getOrNull()
            error(message ?: failure.toString().take(160))
        }
        return runCatching {
            root.getValue("choices").jsonArray.first().jsonObject
                .getValue("message").jsonObject
                .getValue("content").jsonPrimitive.content
        }.getOrElse { error("响应里没有 choices[0].message.content：${responseBody.take(160)}") }
    }

    /**
     * 把 `{"1":"餐饮","3":"交通"}` 换成 key -> categoryId。
     * 编号越界、分类名不在候选表里的一律丢弃——模型编出来的分类不能落进用户的账本。
     */
    fun parseSuggestions(
        content: String,
        entries: List<CategorySuggestionEntry>,
        options: List<CategoryOption>,
    ): Map<String, CategoryId> {
        val body = jsonObjectOrNull(content) ?: return emptyMap()
        val byName = options.associateBy { it.name.trim().lowercase() }
        val bySubcategory = buildMap<String, CategoryOption> {
            options.forEach { option ->
                option.subcategories.forEach { sub ->
                    val normalized = sub.trim().lowercase()
                    if (normalized.isNotEmpty()) putIfAbsent(normalized, option)
                }
            }
        }
        return buildMap {
            body.forEach { (index, value) ->
                val entry = index.trim().toIntOrNull()?.let { entries.getOrNull(it - 1) } ?: return@forEach
                val rawName = (value as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (rawName.isEmpty()) return@forEach
                // 兼容模型偶尔带回括号说明（如「餐饮（外卖）」）或二级写法（如「餐饮 - 外卖」/「餐饮/外卖」）
                val primaryCandidate = rawName
                    .substringBefore('（')
                    .substringBefore('(')
                    .substringBefore(" - ")
                    .substringBefore('/')
                    .trim()
                    .lowercase()
                val option = byName[rawName.lowercase()]
                    ?: byName[primaryCandidate]
                    ?: bySubcategory[rawName.lowercase()]
                    ?: return@forEach
                put(entry.key, option.id)
            }
        }
    }

    /** 模型爱套 ```json 围栏，也爱在前后加一句解释；截取最外层的一对花括号。 */
    private fun jsonObjectOrNull(content: String): JsonObject? {
        val start = content.indexOf('{').takeIf { it >= 0 } ?: return null
        val end = content.lastIndexOf('}').takeIf { it > start } ?: return null
        return runCatching { json.parseToJsonElement(content.substring(start, end + 1)).jsonObject }.getOrNull()
    }

    private fun message(role: String, content: String) = JsonObject(
        mapOf("role" to JsonPrimitive(role), "content" to JsonPrimitive(content)),
    )

    private fun userPrompt(entries: List<CategorySuggestionEntry>, options: List<CategoryOption>): String {
        val direction = if (entries.firstOrNull()?.type == TransactionType.INCOME) "收入" else "支出"
        val optionLines = options.map { option ->
            val subs = option.subcategories.map(String::trim).filter(String::isNotEmpty)
            if (subs.isEmpty()) "- ${option.name}" else "- ${option.name}（包含：${subs.joinToString("、")}）"
        }
        val list = entries.mapIndexed { index, entry ->
            val party = entry.counterparty?.trim()?.takeIf(String::isNotEmpty)
            val cleanedDesc = cleanDescription(entry.description, party)
            val meaningfulSource = entry.sourceCategory?.trim()
                ?.takeIf { it.isNotEmpty() && it !in GENERIC_SOURCE_CATEGORIES }
            val fields = listOfNotNull(
                party?.let { "商户：$it" },
                cleanedDesc?.let { "商品/说明：$it" },
                meaningfulSource?.let { "账单原分类：$it" },
                "金额：${yuan(entry.amount.minor)}元",
            )
            "${index + 1}. ${fields.joinToString("｜")}"
        }
        return buildString {
            appendLine("候选$direction 分类（括号内为该分类常见细项，输出时只填括号前的一级分类名）：")
            optionLines.forEach(::appendLine)
            appendLine()
            appendLine("以下是 ${entries.size} 笔$direction 明细，请逐笔独立判断并归类：")
            list.forEach(::appendLine)
        }
    }

    /** 去掉说明里和商户名完全重复的段（解析器拼出的 note 往往是「商户 | 商品 | 备注」）。 */
    private fun cleanDescription(description: String?, counterparty: String?): String? {
        val raw = description?.trim()?.takeIf(String::isNotEmpty) ?: return null
        if (counterparty == null) return raw
        val parts = raw.split(" | ")
            .map(String::trim)
            .filter { it.isNotEmpty() && !it.equals(counterparty, ignoreCase = true) }
        return parts.joinToString(" | ").takeIf(String::isNotEmpty)
    }

    private fun yuan(minor: Long): String {
        val absolute = kotlin.math.abs(minor)
        return "${absolute / 100}.${(absolute % 100).toString().padStart(2, '0')}"
    }

    private const val PATH = "/chat/completions"

    private val SYSTEM_PROMPT = """
        你是中文个人记账应用的智能分类助手。用户会提供候选分类列表和若干笔交易明细，请为每笔能明确判断用途的交易选出最贴切的一级分类。

        分类原则：
        1. 逐笔独立判断：重点依据「商户」和「商品/说明」识别消费场景，「金额」与「账单原分类」仅作辅助参考。
        2. 严格白名单：输出值必须是候选分类中括号前的一级分类名称，禁止自造分类、禁止改写名称、禁止附带括号说明。
        3. 宁缺毋滥：遇到个人姓名转账、无明确行业线索的陌生商户、信息过少无法判断用途的条目，必须跳过不要输出该编号；绝不要把拿不准的条目随意归入「娱乐」「日用」或任意兜底分类。
        4. 纯 JSON 输出：只输出一个 JSON 对象，键为交易编号字符串，值为一级分类名称；不要输出任何解释、注释或 Markdown 代码块。

        示例输出：{"1":"餐饮","3":"交通"}
    """.trimIndent()
}
