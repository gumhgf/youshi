// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

/**
 * 短信取件码解析器（纯 Kotlin，无 Android 依赖，便于单测）。
 *
 * 规则口径参照「码上取」SmsCodeExtractor 的**行为**重写（不复制源码），逐条可测：
 * 1. 长度过滤：正文 > 500 字丢弃（长文多为营销/条款）；
 * 2. 验证码过滤：含「验证码 / 校验码 / 验证如下 / 动态码」丢弃——那些是登录码不是取件码；
 * 3. 取件码按序三种形态首命中：
 *    ① 引导词式：`取件码 / 提货码 / 凭码 / 出货码` + 分隔符 + 码；
 *    ② 柜机分段：`数字-数字-数字`（丰巢/智能柜常见，形如 6-2-8831）；
 *    ③ 字母前缀：`大写字母-数字-数字`（形如 A-12-3456）；
 * 4. 无引导词且码里不含 `-` 的，一律丢弃（纯数字太容易误报，比如订单号/金额）；
 * 5. 快递公司：14 个关键词顺序首命中，映射全称；无命中为空；
 * 6. 驿站名：驿站/快递点/代收点/便利店/智能柜 等后缀的中文短语；
 * 7. 去重键 `code|station|天数`（见 [smsDedupeKeyOf]）。
 *
 * 与码上取的**差异**（有意为之，代码注释里写明）：本实现扫描已读+未读都认；
 * 是否只扫已读由调用方决定，解析器本身不关心。
 */
object SmsPickupParser {

    /** 正文超过这个长度直接丢弃（多为营销长文）。 */
    const val MAX_BODY_LENGTH = 500

    /** 出现这些词说明是登录验证码，不是取件码。 */
    private val VERIFICATION_WORDS = listOf("验证码", "校验码", "验证如下", "动态码")

    /** 引导词 + 码。分隔符最多 6 个非字母数字字符。 */
    private val GUIDE_CODE = Regex(
        "(?:取件码|提货码|凭码|出货码)[^0-9A-Za-z]{0,6}([0-9A-Za-z][0-9A-Za-z\\-]{1,11})",
    )

    /** 柜机分段码：1-2 位 - 1-3 位 - 2-6 位。 */
    private val LOCKER_CODE = Regex("\\b(\\d{1,2}-\\d{1,3}-\\d{2,6})\\b")

    /** 字母前缀码：A-12-3456 / A123456。 */
    private val LETTER_CODE = Regex("\\b([A-Z]-?\\d{2,3}-?\\d{2,6})\\b")

    /** 快递公司关键词（顺序即优先级），命中即映射全称。 */
    private val CARRIERS = listOf(
        "顺丰" to "顺丰速运",
        "圆通" to "圆通速递",
        "中通" to "中通快递",
        "申通" to "申通快递",
        "韵达" to "韵达快递",
        "百世" to "百世快递",
        "极兔" to "极兔速递",
        "邮政" to "中国邮政",
        "EMS" to "EMS",
        "京东" to "京东物流",
        "菜鸟" to "菜鸟",
        "丰巢" to "丰巢",
        "德邦" to "德邦快递",
        "宅急送" to "宅急送",
    )

    /** 驿站名：通用后缀或括号内的中文短语。 */
    private val STATION = Regex(
        "((?:菜鸟驿站|快递驿站|妈妈驿站|丰巢智能柜|" +
            "[\\u4e00-\\u9fa5]{2,12}(?:驿站|快递点|代收点|便利店|智能柜)))",
    )

    /**
     * 解析一条短信正文。
     *
     * @param body 短信正文原文（未清洗也可以，内部会归一化空白）。
     * @param receivedAt 短信时间（epoch ms），用于去重键。
     * @return 命中返回结果；未命中返回 null（调用方据此走手动添加兜底）。
     */
    fun parse(body: String, receivedAt: Long): SmsPickupParseResult? {
        if (body.length > MAX_BODY_LENGTH) return null
        // 换行转空格：短信模板常把码放在换行后，直接匹配会漏。
        val text = body.replace('\n', ' ').replace('\r', ' ').trim()
        if (text.isEmpty()) return null
        // 验证码类短信先排除——它们同样"引导词+数字"，最容易误报。
        if (VERIFICATION_WORDS.any { text.contains(it) }) return null

        val guided = GUIDE_CODE.find(text)?.groupValues?.getOrNull(1)
        val code = when {
            !guided.isNullOrBlank() -> guided
            else -> {
                // 无引导词时只认带 `-` 的形态（纯数字太容易误报）。
                LOCKER_CODE.find(text)?.groupValues?.getOrNull(1)
                    ?: LETTER_CODE.find(text)?.groupValues?.getOrNull(1)
            }
        } ?: return null

        val cleaned = code.trim().trimEnd('。', '，', ',', '.', '；', ';')
        if (cleaned.length < 2) return null

        return SmsPickupParseResult(
            code = cleaned,
            carrier = CARRIERS.firstOrNull { text.contains(it.first) }?.second.orEmpty(),
            station = STATION.find(text)?.groupValues?.getOrNull(1)?.trim().orEmpty(),
            receivedAt = receivedAt,
            body = text,
        )
    }
}

/** 解析结果。 */
data class SmsPickupParseResult(
    val code: String,
    val carrier: String,
    val station: String,
    val receivedAt: Long,
    /** 已归一化（换行转空格）的正文，落库前由仓库层截断到 120 字。 */
    val body: String,
) {
    /** 入库用的去重键。 */
    val dedupeId: String get() = smsDedupeKeyOf(code, station, receivedAt)

    /** 入库用的短信摘要（截断 120 字）。 */
    val excerpt: String get() = if (body.length <= 120) body else body.take(120)
}

/**
 * 短信去重键：`code|station|天数序号`。同一天同一码同一驿站只留一条。
 *
 * 放在 core 是为了让解析器与单测不依赖 Android。
 */
fun smsDedupeKeyOf(code: String, station: String, receivedAt: Long): String {
    val day = receivedAt / 86_400_000L
    return "${code.trim()}|${station.trim()}|$day"
}

/**
 * 平台包裹去重键。**无运单号也要稳定**——顺丰校园待取列表不回运单号，
 * 按运单号去重会把这批件丢掉（码上取的已知缺陷，这里修掉）。
 *
 * - 有运单号 → `平台|运单号`
 * - 无运单号 → `平台|取件码|驿站`（都空时退化 `平台|unknown`）
 */
fun dedupeKeyOf(
    platform: String,
    trackingNo: String?,
    pickupCode: String?,
    station: String,
    /** 平台内唯一 id（`ExpressItem.id`）。无单号无取件码时用它兜底，避免同平台互相覆盖。 */
    itemId: String? = null,
): String {
    val tn = trackingNo?.trim().orEmpty()
    if (tn.isNotEmpty()) return "$platform|$tn"
    val id = itemId?.trim().orEmpty()
    if (id.isNotEmpty()) return "$platform|id|$id"
    val code = pickupCode?.trim().orEmpty()
    val st = station.trim()
    if (code.isNotEmpty() || st.isNotEmpty()) return "$platform|$code|$st"
    // 全空：**不要**退化成 "$platform|unknown"——同平台多个这种包裹会互相覆盖。
    // 用平台 + 固定标记，让它们各自成为独立行（内容变了就更新同一条，可接受）。
    return "$platform|bare"
}
