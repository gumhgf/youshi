package com.haooz.chedule.qingdan

import android.icu.util.ChineseCalendar
import com.haooz.chedule.data.db.QingdanQueries
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Calendar
import java.util.UUID

/**
 * 重复规则引擎（0.4.4 补完批）：解析 qd_task.repeat_rule、算下一期日期、
 * 完成时生成下一期任务。此前（≤0.4.3）规则只存不用——setTaskDone 只翻
 * done、从不生成下一期，本版把整条链补齐，新旧规则共用。
 *
 * 编码（全部塞在 repeat_rule 字符串里，不动 schema）：
 * - "" 不重复；daily / weekly / monthly / yearly 公历固定周期；
 * - lunar-monthly / lunar-yearly 农历每月 / 每年（ChineseCalendar 换算，
 *   与日期面板的农历显示同源）；
 * - ebbinghaus:<阶段序> 艾宾浩斯：间隔序列 [EBBINGHAUS_INTERVALS]，
 *   完成一次阶段 +1（到末段封顶、保持 30 天间隔），下一期 = 完成当天 + 当前间隔；
 * - custom:<N>:<d|w|m>:<星期集> 自定义：每 N 天 / 每 N 周（可限定星期几，
 *   逗号分隔 1=周一…7=周日，可空 = 同星期）/ 每 N 月。
 *
 * 固定周期（含农历、自定义 d/m）的下一期口径：从本期 due 起按周期步进，
 * 直到严格晚于完成当天——过期补完不会生成一个已经过期的新期（错过的期
 * 直接跳过，与滴答「完成即推进」口径一致）；提前完成则就是 due 的下一周期。
 * 生成下一期时把规则从已完成实例上摘掉（新实例 carrying 规则，艾宾浩斯
 * 带推进后的阶段），防把已完成实例取消完成再完成时重复生成。
 */
object QdRepeat {

    val EBBINGHAUS_INTERVALS: List<Int> = listOf(1, 2, 4, 7, 15, 30)

    const val LUNAR_MONTHLY = "lunar-monthly"
    const val LUNAR_YEARLY = "lunar-yearly"

    data class CustomRule(val n: Int, val unit: Char, val weekdays: List<Int>)

    fun isEbbinghaus(rule: String): Boolean = rule == "ebbinghaus" || rule.startsWith("ebbinghaus:")

    /** 艾宾浩斯当前阶段序（0 起）；裸 "ebbinghaus"（无阶段）按 0 段处理。 */
    fun ebbinghausStage(rule: String): Int =
        rule.removePrefix("ebbinghaus").removePrefix(":").toIntOrNull() ?: 0

    fun ebbinghausRule(stage: Int): String =
        "ebbinghaus:${stage.coerceIn(0, EBBINGHAUS_INTERVALS.lastIndex)}"

    fun parseCustom(rule: String): CustomRule? {
        if (!rule.startsWith("custom:")) return null
        val parts = rule.split(":")
        if (parts.size < 3) return null
        val n = parts[1].toIntOrNull()?.coerceIn(1, 365) ?: return null
        val unit = parts[2].firstOrNull() ?: return null
        if (unit !in charArrayOf('d', 'w', 'm')) return null
        val weekdays = parts.getOrNull(3)
            ?.split(",")?.mapNotNull { it.trim().toIntOrNull() }
            ?.filter { it in 1..7 }?.distinct()?.sorted()
            ?: emptyList()
        return CustomRule(n, unit, weekdays)
    }

    fun customRule(n: Int, unit: Char, weekdays: List<Int>): String =
        "custom:${n.coerceIn(1, 365)}:$unit:${weekdays.distinct().sorted().joinToString(",")}"

    fun isCustom(rule: String): Boolean = parseCustom(rule) != null

    /** 完成一次后规则的演进：只有艾宾浩斯推进阶段，其余原样传给下一期。 */
    fun ruleAfterCompletion(rule: String): String = when {
        isEbbinghaus(rule) -> ebbinghausRule(ebbinghausStage(rule) + 1)
        else -> rule
    }

    // ── 文案 ────────────────────────────────────────────────

    /** 完整摘要（日期面板重复行、编辑页回显）。 */
    fun label(rule: String): String = when {
        rule.isEmpty() -> "不重复"
        rule == "daily" -> "每天"
        rule == "weekly" -> "每周"
        rule == "monthly" -> "每月"
        rule == "yearly" -> "每年"
        rule == LUNAR_MONTHLY -> "农历每月"
        rule == LUNAR_YEARLY -> "农历每年"
        isEbbinghaus(rule) -> {
            val stage = ebbinghausStage(rule)
            "艾宾浩斯 · 第${stage + 1}段（${EBBINGHAUS_INTERVALS[stage.coerceIn(0, EBBINGHAUS_INTERVALS.lastIndex)]} 天）"
        }
        else -> parseCustom(rule)?.let { c ->
            when (c.unit) {
                'd' -> if (c.n == 1) "每天" else "每 ${c.n} 天"
                'm' -> if (c.n == 1) "每月" else "每 ${c.n} 个月"
                else -> {
                    val base = if (c.n == 1) "每周" else "每 ${c.n} 周"
                    if (c.weekdays.isEmpty()) base
                    else base + "（" + c.weekdays.joinToString("、") { "周${qdWeekdayLabel(it)}" } + "）"
                }
            }
        } ?: rule
    }

    /** 卡片 meta 短文案。 */
    fun shortLabel(rule: String): String = when {
        isEbbinghaus(rule) -> "艾宾浩斯"
        else -> parseCustom(rule)?.let { c ->
            when (c.unit) {
                'd' -> if (c.n == 1) "每天" else "每${c.n}天"
                'm' -> if (c.n == 1) "每月" else "每${c.n}月"
                else -> if (c.n == 1) "每周" else "每${c.n}周"
            }
        } ?: label(rule)
    }

    // ── 下一期日期 ──────────────────────────────────────────

    /** 下一期日期；不重复 / 无法解析返回 null。due 为空时以完成当天为基准。 */
    fun nextOccurrence(rule: String, due: LocalDate?, today: LocalDate): LocalDate? {
        if (rule.isEmpty()) return null
        val base = due ?: today
        return when {
            rule == "daily" -> stepUntilAfter(base, today) { it.plusDays(1) }
            rule == "weekly" -> stepUntilAfter(base, today) { it.plusWeeks(1) }
            rule == "monthly" -> stepUntilAfter(base, today) { it.plusMonths(1) }
            rule == "yearly" -> stepUntilAfter(base, today) { it.plusYears(1) }
            rule == LUNAR_MONTHLY -> stepUntilAfter(base, today) { lunarAdd(it, months = 1) }
            rule == LUNAR_YEARLY -> stepUntilAfter(base, today) { lunarAdd(it, years = 1) }
            isEbbinghaus(rule) -> {
                val stage = ebbinghausStage(rule).coerceIn(0, EBBINGHAUS_INTERVALS.lastIndex)
                today.plusDays(EBBINGHAUS_INTERVALS[stage].toLong())
            }
            else -> parseCustom(rule)?.let { c ->
                when (c.unit) {
                    'd' -> stepUntilAfter(base, today) { it.plusDays(c.n.toLong()) }
                    'm' -> stepUntilAfter(base, today) { it.plusMonths(c.n.toLong()) }
                    else -> nextCustomWeekly(base, c, today)
                }
            }
        }
    }

    /** 从 base 起反复步进，直到严格晚于 today（提前完成时第一步即满足）。 */
    private fun stepUntilAfter(
        base: LocalDate,
        today: LocalDate,
        step: (LocalDate) -> LocalDate,
    ): LocalDate {
        var candidate = step(base)
        var guard = 0
        while (!candidate.isAfter(today) && guard < 5000) {
            candidate = step(candidate)
            guard++
        }
        return candidate
    }

    /**
     * 自定义每周：以 base 所在周（周一起）为第 0 周，候选日须落在第 k·N 周
     * （k ≥ 0）、星期命中、日期晚于 base 且晚于 today。星期集为空 = 每 N 周
     * 的同一星期（+N 周步进）。
     */
    private fun nextCustomWeekly(base: LocalDate, rule: CustomRule, today: LocalDate): LocalDate? {
        if (rule.weekdays.isEmpty()) {
            return stepUntilAfter(base, today) { it.plusWeeks(rule.n.toLong()) }
        }
        val week0 = base.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        var day = base.plusDays(1)
        // 上限约 3 年的日扫描，防坏数据死循环
        repeat(7 * rule.n * 160) {
            val dayWeek = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val weekIndex = ChronoUnit.WEEKS.between(week0, dayWeek)
            if (day.dayOfWeek.value in rule.weekdays && weekIndex % rule.n == 0L && day.isAfter(today)) {
                return day
            }
            day = day.plusDays(1)
        }
        return null
    }

    // ── 农历换算（与 QingdanDatePanel.lunarInfo 同口径：正午取时避时区边界）──

    private fun noonMillis(date: LocalDate): Long =
        date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** 在农历历法上加月 / 加年（闰月、月长短由 ChineseCalendar 处理）。 */
    private fun lunarAdd(date: LocalDate, months: Int = 0, years: Int = 0): LocalDate {
        val cal = ChineseCalendar()
        cal.timeInMillis = noonMillis(date)
        if (years != 0) cal.add(Calendar.YEAR, years)
        if (months != 0) cal.add(Calendar.MONTH, months)
        return Instant.ofEpochMilli(cal.timeInMillis)
            .atZone(ZoneId.systemDefault()).toLocalDate()
    }

    /** 农历文案（如「农历八月十五」，闰月带「闰」），日期面板摘要与排障用。 */
    fun lunarLabel(date: LocalDate): String {
        val cal = ChineseCalendar()
        cal.timeInMillis = noonMillis(date)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val leap = cal.get(ChineseCalendar.IS_LEAP_MONTH) == 1
        val monthNames = arrayOf(
            "正月", "二月", "三月", "四月", "五月", "六月",
            "七月", "八月", "九月", "十月", "冬月", "腊月",
        )
        val dayNames = arrayOf(
            "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
            "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
            "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十",
        )
        val m = monthNames.getOrNull(month - 1) ?: "${month}月"
        val d = dayNames.getOrNull(day - 1) ?: "${day}日"
        return "农历${if (leap) "闰" else ""}$m$d"
    }

    // ── 完成 → 生成下一期 ───────────────────────────────────

    /**
     * 把一条已完成（done 已由调用方写为 1）的重复任务推进出下一期。
     * 全部走原始查询按 id 现读现写，Repo 与通知 / 小部件的直查库完成路径
     * 共用这一份实现。调用方须在写事务内调用（Repo 的 io 段 / 接收器的
     * 后台线程直写均可）。新期继承：标题/备注/清单/时间/优先级/提醒集/
     * 标签/课节关联/置顶/持续提醒/父级；检查事项按标题复制并全部重置为
     * 未完成；附件不复制（文件与原任务绑定，复制会共享路径、删一伤二）。
     * 已完成实例的规则随即摘掉，防止取消完成再完成时重复生成。
     */
    fun spawnNextOccurrence(q: QingdanQueries, completedTaskId: String) {
        val row = q.selectAllTasks().executeAsList()
            .firstOrNull { it.id == completedTaskId } ?: return
        if (row.repeat_rule.isEmpty() || row.done == 0L) return
        if (row.deleted_at != null || row.abandoned != 0L) return
        val today = LocalDate.now()
        val due = row.due_date?.let { LocalDate.ofEpochDay(it) }
        val next = nextOccurrence(row.repeat_rule, due, today) ?: return
        // 时间段（0.5.1）：起点按 due 的平移量整体平移，段长与时刻不变；
        // due 为空（无从算平移量）时不带段，下一期退回单点。
        val shiftedStart = row.start_date?.let { LocalDate.ofEpochDay(it) }
            ?.let { start -> if (due != null) start.plusDays(ChronoUnit.DAYS.between(due, next)) else null }
        val newId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        q.insertTask(
            id = newId,
            title = row.title,
            note = row.note,
            list_id = row.list_id,
            due_date = next.toEpochDay(),
            due_time = row.due_time,
            priority = row.priority,
            repeat_rule = ruleAfterCompletion(row.repeat_rule),
            done = 0L,
            done_at = null,
            created_at = now,
            sort_order = row.sort_order,
            pinned = row.pinned,
            reminder_offset = row.reminder_offset,
            course_id = row.course_id,
            link_type = row.link_type,
            parent_task_id = row.parent_task_id,
            deleted_at = null,
            abandoned = 0L,
            persistent_reminder = row.persistent_reminder,
            start_date = shiftedStart?.toEpochDay(),
            start_time = if (shiftedStart != null) row.start_time else null,
        )
        q.selectAllTaskReminders().executeAsList()
            .filter { it.task_id == completedTaskId }
            .forEach { q.insertTaskReminder(UUID.randomUUID().toString(), newId, it.offset_minutes) }
        q.selectTaskTags().executeAsList()
            .filter { it.task_id == completedTaskId }
            .forEach { q.insertTaskTag(newId, it.tag_id) }
        q.selectAllSubtasks().executeAsList()
            .filter { it.task_id == completedTaskId }
            .sortedBy { it.sort_order }
            .forEachIndexed { index, sub ->
                q.insertSubtask(UUID.randomUUID().toString(), newId, sub.title, 0L, index.toLong())
            }
        if (row.course_id != null) {
            q.selectAllTaskSessions().executeAsList()
                .filter { it.task_id == completedTaskId }
                .forEach { s ->
                    q.insertTaskSession(
                        task_id = newId,
                        course_id = s.course_id,
                        week = s.week,
                        day_of_week = s.day_of_week,
                        start_section = s.start_section,
                        end_section = s.end_section,
                    )
                }
        }
        // 摘掉已完成实例的规则（其余字段原样回写，setTaskSchedule 是唯一
        // 写 repeat_rule 的现成查询）
        q.setTaskSchedule(row.due_date, row.due_time, row.reminder_offset, "", completedTaskId)
    }
}
