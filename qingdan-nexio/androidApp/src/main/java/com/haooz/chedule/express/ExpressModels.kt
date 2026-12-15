// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

/**
 * 快递模块的纯数据模型（无 Android 依赖，解析器与仓库共用）。
 *
 * 平台枚举只有四个：顺丰 / 淘宝菜鸟 / 京东 / 拼多多。
 * **如意邻里不存在**——临沂大学没有这套驿站系统，代码里不留枚举、开关与残留路径。
 */
enum class ExpressSource {
    /** 本机短信识别。 */
    SMS,

    /** 手动添加。 */
    MANUAL,

    /** 粘贴解析（与手动添加同表，来源区分用于 UI 文案）。 */
    PASTE,
}

enum class ExpressPlatform(val label: String) {
    SF("顺丰"),
    TAOBAO("淘宝菜鸟"),
    JD("京东"),
    PDD("拼多多"),
    ;

    companion object {
        fun of(name: String): ExpressPlatform? = entries.firstOrNull { it.name == name }
    }
}

/** 平台包裹状态。 */
enum class ExpressParcelStatus {
    /** 待取件（英雄卡与瓷砖的待取数只算这个）。 */
    WAIT_PICKUP,

    /** 运输中。 */
    IN_TRANSIT,

    /** 已签收 / 已取。 */
    PICKED,

    /** 超期退回（驿站自动移出）。 */
    TIMEOUT,

    /** 未知（平台新增状态或解析失败）。 */
    UNKNOWN,
}

/** 一条本地取件码记录（短信识别或手动添加）。 */
data class ExpressPickup(
    val id: String,
    val code: String,
    val carrier: String,
    val station: String,
    val source: ExpressSource,
    val smsExcerpt: String?,
    val note: String?,
    val receivedAt: Long,
    val picked: Boolean,
    val pickedAt: Long?,
)

/** 一条平台包裹缓存。 */
data class ExpressParcel(
    val dedupeKey: String,
    val platform: String,
    val trackingNo: String?,
    val pickupCode: String?,
    val station: String,
    val status: ExpressParcelStatus,
    val carrier: String,
    val goodsName: String?,
    val arrivedAt: Long?,
    val rawUpdatedAt: Long,
)

/**
 * 去重键（与码上取的差异：**无运单号也要稳定**）。
 *
 * 码上取按运单号去重，顺丰校园待取列表不回运单号 → 那批件会被丢。
 * 这里：
 * - 有运单号 → `平台|运单号`
 * - 无运单号 → `平台|取件码|驿站`（两者都空时退化为平台+时间片，保证不撞车）
 */
fun dedupeKeyOf(platform: String, trackingNo: String?, pickupCode: String?, station: String): String {
    val tn = trackingNo?.trim().orEmpty()
    if (tn.isNotEmpty()) return "$platform|$tn"
    val code = pickupCode?.trim().orEmpty()
    val st = station.trim()
    if (code.isNotEmpty() || st.isNotEmpty()) return "$platform|$code|$st"
    return "$platform|unknown"
}

/**
 * 短信扫描的去重键：`code|station|天数序号`（同一天同一码同一驿站只留一条）。
 * 与调研报告 §3.3.3 口径一致。
 */
fun smsDedupeKeyOf(code: String, station: String, receivedAt: Long): String {
    val day = receivedAt / 86_400_000L
    return "${code.trim()}|${station.trim()}|$day"
}