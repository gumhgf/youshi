// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.shower

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 消费趋势的时间范围（0.8.0，口径同 LinYu）。 */
enum class TrendRange { LAST_7_DAYS, THIS_MONTH }

/** 一天的消费。 */
data class DailySpend(
    val date: LocalDate,
    val amount: Double,
    val count: Int,
)

/** 趋势汇总。 */
data class SpendingSummary(
    val points: List<DailySpend>,
    val total: Double,
    val count: Int,
    val average: Double,
)

/**
 * 消费趋势计算（0.8.0）。
 *
 * 参考 [LinYu](https://github.com/yehu-imei/linyu) 的 `SpendingAnalytics`（MIT）。
 * **关键点：用 `generateSequence` 逐日补齐没有消费的日子**——
 * 不补的话折线图会出现假空隙（相邻消费日被连成一段）。
 */
object SpendingAnalytics {

    private const val DAY_MS = 86_400_000L

    fun summarize(
        bills: List<ShowerBill>,
        range: TrendRange,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): SpendingSummary {
        val start = when (range) {
            TrendRange.LAST_7_DAYS -> today.minusDays(6)
            TrendRange.THIS_MONTH -> today.withDayOfMonth(1)
        }
        // 按日聚合：只收窗口内、金额合法的账单
        val byDate = bills.mapNotNull { bill ->
            val ms = parseDate(bill.consumeDate, zoneId)
            if (ms <= 0L) return@mapNotNull null
            val date = Instant.ofEpochMilli(ms).atZone(zoneId).toLocalDate()
            val amount = bill.consumeMoney.toDoubleOrNull()
                ?.takeIf { it.isFinite() && it >= 0.0 }
                ?: return@mapNotNull null
            if (date < start || date > today) return@mapNotNull null
            date to amount
        }.groupBy({ it.first }, { it.second })

        // 补齐空洞日期：这是折线连续的前提
        val points = generateSequence(start) { date ->
            date.plusDays(1).takeIf { it <= today }
        }.map { date ->
            val amounts = byDate[date].orEmpty()
            DailySpend(date, amounts.sum(), amounts.size)
        }.toList()

        val total = points.sumOf { it.amount }
        val count = points.sumOf { it.count }
        return SpendingSummary(
            points = points,
            total = total,
            count = count,
            average = if (count == 0) 0.0 else total / count,
        )
    }

    /**
     * 解析 `consumeDate`（口径对齐 LinYu 的 `BillDateParser`）。
     *
     * 服务端已知会出现的格式（上游有单测覆盖）：
     * - `2026-09-22 13:14:15`
     * - `2026-09-22T13:14:15`
     * - `2026-09-22 13:14:15.123`
     *
     * 用 `uuuu` + `ResolverStyle.STRICT`：**非法日期（如 02-30）必须解析失败**——
     * 宽松模式下会被静默"修正"成 03-02，金额就落到错误的日期上了。
     *
     * 另兼容纯日期 `2026-09-22`（我们自己的兜底，LinYu 的样本里没有）。
     * 解析失败返回 0，调用方按无效丢弃，不抛异常。
     */
    private fun parseDate(raw: String, zoneId: ZoneId): Long {
        val s = raw.trim()
        if (s.isEmpty()) return 0L
        val dt = DateTimeFormatterHolder.formatters.firstNotNullOfOrNull { fmt ->
            runCatching { LocalDateTime.parse(s, fmt) }.getOrNull()
        } ?: return runCatching {
            LocalDate.parse(s, DateTimeFormatterHolder.dateOnly)
                .atStartOfDay().atZone(zoneId).toInstant().toEpochMilli()
        }.getOrDefault(0L)
        return dt.atZone(zoneId).toInstant().toEpochMilli()
    }
}

/** 账单日期格式表（严格模式：非法日期必须解析失败，不能静默修正）。 */
private object DateTimeFormatterHolder {
    private fun strict(pattern: String) = DateTimeFormatter.ofPattern(pattern)
        .withResolverStyle(ResolverStyle.STRICT)

    val formatters = listOf(
        strict("uuuu-MM-dd HH:mm:ss"),
        strict("uuuu-MM-dd'T'HH:mm:ss"),
        strict("uuuu-MM-dd HH:mm:ss.SSS"),
    )
    val dateOnly = strict("uuuu-MM-dd")
}
