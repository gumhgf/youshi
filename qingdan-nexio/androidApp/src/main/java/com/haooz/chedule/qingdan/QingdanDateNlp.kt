package com.haooz.chedule.qingdan

import java.time.LocalDate

/**
 * 智能识别日期（0.4.0）：从任务标题里认中文时间表达，给编辑页一条
 * 「识别到日期 ×××，点此设置」的建议条——点了才生效，不自动改标题、
 * 不自动落库（滴答口径的弱化版：只做建议，不做静默解析）。
 *
 * 支持的常见式：
 * - 相对日：今天 / 明天 / 后天 / 大后天 / N天后（N 为阿拉伯或中文数字）
 * - 星期：周X / 下周X（周X 取最近的将来那天，今天就是周X 时取今天；
 *   下周X 取下周的那天）
 * - 具体日期：M月D日 / M月D号（已过则顺延明年）
 * - 时段词：今晚 / 明晚（当天/明天 + 20:00）/ 上午 / 下午 / 晚上（只给
 *   时段时配合已识别的日期；单独出现时日期取今天，下午/晚上已过点则明天）
 * - 时刻：N点 / N点半 / N点M分，可带上午/下午/晚上前缀修正（下午3点=15:00）
 *
 * 只返回第一个能确定的日期（时刻可叠加在日期上）；认不出返回 null。
 */
object QingdanDateNlp {

    data class Suggestion(
        val date: LocalDate,
        val timeMinutes: Int?,
        /** 展示文案，如「明天 15:00」「12月5日」。 */
        val label: String,
    )

    private val WEEKDAY_CHARS = mapOf(
        '一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6,
        '日' to 7, '天' to 7,
    )

    private val CN_NUMBERS = mapOf(
        '一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5,
        '六' to 6, '七' to 7, '八' to 8, '九' to 9, '十' to 10,
    )

    private fun parseSmallNumber(text: String): Int? {
        if (text.isEmpty()) return null
        if (text.all { it.isDigit() }) return text.toIntOrNull()
        if (text.length == 1) return CN_NUMBERS[text[0]]
        // 十一 ~ 二十九 之类的两字中文数（建议条场景够用）
        if (text.length == 2 && text[0] == '十') return 10 + (CN_NUMBERS[text[1]] ?: return null)
        if (text.length == 2 && text[1] == '十') return (CN_NUMBERS[text[0]] ?: return null) * 10
        return null
    }

    fun parse(title: String, today: LocalDate = LocalDate.now()): Suggestion? {
        if (title.isBlank()) return null
        var date: LocalDate? = null
        var time: Int? = null
        var period: String? = null // 上午 / 下午 / 晚上

        // ── 时段词 ──
        when {
            "今晚" in title -> {
                date = today
                time = 20 * 60
            }
            "明晚" in title -> {
                date = today.plusDays(1)
                time = 20 * 60
            }
            "晚上" in title -> period = "晚上"
            "下午" in title -> period = "下午"
            "上午" in title || "早上" in title -> period = "上午"
        }

        // ── 相对日 ──
        val daysLaterMatch = Regex("""(\d{1,3}|[一二三四五六七八九十]{1,2})天后""").find(title)
        when {
            "大后天" in title -> date = today.plusDays(3)
            "后天" in title -> date = today.plusDays(2)
            "明天" in title && date == null -> date = today.plusDays(1)
            "今天" in title && date == null -> date = today
            daysLaterMatch != null && date == null -> {
                parseSmallNumber(daysLaterMatch.groupValues[1])?.let { date = today.plusDays(it.toLong()) }
            }
        }

        // ── 具体日期 M月D日 ──
        if (date == null) {
            val md = Regex("""(\d{1,2})月(\d{1,2})[日号]""").find(title)
            if (md != null) {
                val month = md.groupValues[1].toInt()
                val day = md.groupValues[2].toInt()
                val candidate = runCatching { LocalDate.of(today.year, month, day) }.getOrNull()
                if (candidate != null) {
                    date = if (candidate.isBefore(today)) candidate.plusYears(1) else candidate
                }
            }
        }

        // ── 星期 ──
        if (date == null) {
            val weekMatch = Regex("""(下周|下星期|周|星期|礼拜)([一二三四五六日天])""").find(title)
            if (weekMatch != null) {
                val targetDow = WEEKDAY_CHARS[weekMatch.groupValues[2][0]]
                if (targetDow != null) {
                    val nextWeek = weekMatch.groupValues[1].startsWith("下")
                    val delta = (targetDow - today.dayOfWeek.value + 7) % 7
                    date = today.plusDays((if (nextWeek) delta + 7 else delta).toLong())
                }
            }
        }

        // ── 时刻 N点 / N点半 / N点M分 ──
        val timeMatch = Regex("""(\d{1,2}|[一二三四五六七八九十]{1,2})点(半|(\d{1,2})分?)?""").find(title)
        if (timeMatch != null) {
            val hourRaw = parseSmallNumber(timeMatch.groupValues[1])
            if (hourRaw != null && hourRaw in 0..23) {
                var hour = hourRaw
                val tail = timeMatch.groupValues[2]
                val minute = when {
                    tail == "半" -> 30
                    tail.isNotEmpty() -> timeMatch.groupValues[3].toIntOrNull() ?: 0
                    else -> 0
                }
                when (period) {
                    "下午", "晚上" -> if (hour < 12) hour += 12
                    "上午" -> if (hour == 12) hour = 0
                }
                time = hour * 60 + minute
            }
        }
        // 只有时段没有时刻：给该时段的默认整点（上午 9 点 / 下午 14 点 / 晚上 20 点）
        if (time == null && period != null) {
            time = when (period) {
                "上午" -> 9 * 60
                "下午" -> 14 * 60
                else -> 20 * 60
            }
        }

        // 只有时刻没有日期：取今天；该时刻已过则顺延明天（「3点开会」在
        // 下午四点输入时，多半指的是明天三点或今晚——取明天更少误报）
        if (date == null && time != null) {
            val nowMinutes = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
            date = if (time > nowMinutes) today else today.plusDays(1)
        }

        val finalDate = date ?: return null
        val label = buildString {
            append(
                when (finalDate) {
                    today -> "今天"
                    today.plusDays(1) -> "明天"
                    today.plusDays(2) -> "后天"
                    else -> "${finalDate.monthValue}月${finalDate.dayOfMonth}日"
                },
            )
            time?.let { append(" %02d:%02d".format(it / 60, it % 60)) }
        }
        return Suggestion(finalDate, time, label)
    }
}
