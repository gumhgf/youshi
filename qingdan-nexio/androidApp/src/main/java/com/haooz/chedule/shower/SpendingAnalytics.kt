// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.shower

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
     * `consumeDate` 常见格式（上游遇到过两种，这里都兼容）：
     * - `2026-12-15 08:30:00`
     * - `2026-12-15 08:30:00.000`
     * - `2026-12-15`
     * 解析失败返回 0（调用方按无效丢弃，不抛异常）。
     */
    private fun parseDate(raw: String, zoneId: ZoneId): Long {
        val s = raw.trim()
        if (s.isEmpty()) return 0L
        val norm = s.substringBefore('.').replace('T', ' ')
        return try {
            val parts = norm.split(' ')
            val d = LocalDate.parse(parts[0])
            val time = if (parts.size > 1) {
                val t = parts[1].split(':').map { it.toIntOrNull() ?: 0 }
                java.time.LocalTime.of(t[0].coerceIn(0, 23), t.getOrElse(1) { 0 }.coerceIn(0, 59), t.getOrElse(2) { 0 }.coerceIn(0, 59))
            } else java.time.LocalTime.MIDNIGHT
            d.atTime(time).atZone(zoneId).toInstant().toEpochMilli()
        } catch (_: Throwable) {
            0L
        }
    }
}