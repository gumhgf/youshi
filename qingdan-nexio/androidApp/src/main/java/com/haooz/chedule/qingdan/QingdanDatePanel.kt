package com.haooz.chedule.qingdan

import android.icu.util.ChineseCalendar
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.text.material.Text
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Calendar
import kotlinx.coroutines.delay

/**
 * 日期面板（0.1.6 细化，替代 material3 DatePickerDialog）：
 * 自绘底部面板，顶栏 ✕/✓ +「日期」「时间段」两页签；月历带农历/节日/节气小字；
 * 下方一张卡三行（时间/提醒/重复）；底部红色「清除」一次清日期+时间+提醒。
 *
 * 「时间段」页签（0.5.1 做实）：开始日期+时间 → 结束（=「日期」页签的
 * date/time，即 due），落 qd_task.start_date / start_time；开始晚于结束在
 * 确认时拦截。提醒与重复仍以结束（due）为准。
 * 提醒偏移落 qd_task.reminder_offset 列（schema 5）；通知触发本身属后续步骤。
 */

data class QdDateSelection(
    val date: LocalDate?,
    val timeMinutes: Int?,
    val reminderOffsetMinutes: Int?,
    val repeatRule: String,
    /**
     * 多提醒全集（0.4.0）：null = 本次不改提醒集（旧调用点口径）；
     * 非 null（含空列表）= 以此为准整表替换，reminderOffsetMinutes 恒为第一条镜像。
     */
    val reminders: List<Int>? = null,
    /** 时间段起点（0.5.1）：startDate 为 null = 无时间段（单点任务）。 */
    val startDate: LocalDate? = null,
    val startTimeMinutes: Int? = null,
    /**
     * 持续提醒（0.5.7 修订，从编辑正文并入本面板提醒展开区）：
     * null = 本次不改（与 reminders 同款 touched 纪律——批量改日期
     * 没碰提醒区时不得误改各任务的持续开关）；非 null = 以此为准。
     */
    val persistentReminder: Boolean? = null,
)

/**
 * 时间段校验（0.5.1）：返回错误文案，null = 合法。缺时刻的一侧按全天
 * 口径取边界（开始缺时刻 = 当天 00:00，结束缺时刻 = 当天 23:59），
 * 要求开始严格早于结束。
 */
private fun qdRangeError(
    startDate: LocalDate?,
    endDate: LocalDate?,
    startTime: Int?,
    endTime: Int?,
): String? {
    if (startDate == null) return "请先选择开始日期"
    if (endDate == null) return "请先选择结束日期"
    val startDt = startDate.atTime(
        startTime?.let { java.time.LocalTime.of(it / 60, it % 60) } ?: java.time.LocalTime.MIDNIGHT,
    )
    val endDt = endDate.atTime(
        endTime?.let { java.time.LocalTime.of(it / 60, it % 60) } ?: java.time.LocalTime.of(23, 59),
    )
    return if (!startDt.isBefore(endDt)) "开始时间需早于结束时间，请调整后再确认" else null
}

fun reminderLabel(offsetMinutes: Int?): String = when (offsetMinutes) {
    null -> "无"
    0 -> "准时"
    5 -> "提前5分钟"
    15 -> "提前15分钟"
    30 -> "提前30分钟"
    60 -> "提前1小时"
    1440 -> "提前1天"
    else -> when {
        offsetMinutes % 1440 == 0 -> "提前${offsetMinutes / 1440}天"
        offsetMinutes % 60 == 0 -> "提前${offsetMinutes / 60}小时"
        else -> "提前${offsetMinutes}分钟"
    }
}

/** 多提醒摘要（编辑页日期行 / 面板行）：无 / 单条全称 / 多条报数。 */
fun remindersSummary(offsets: List<Int>): String = when {
    offsets.isEmpty() -> "无"
    offsets.size == 1 -> reminderLabel(offsets.first())
    else -> "${offsets.size} 条提醒"
}

private val REMINDER_OPTIONS: List<Int> = listOf(0, 5, 15, 30, 60, 1440)

private val REPEAT_OPTIONS: List<Pair<String, String>> = listOf(
    "" to "不重复",
    "daily" to "每天",
    "weekly" to "每周",
    "monthly" to "每月",
    "yearly" to "每年",
)

/** 重复摘要统一走 QdRepeat.label（0.4.4：含农历/艾宾浩斯/自定义回显）。 */
private fun repeatLabel(rule: String): String = QdRepeat.label(rule)

// ── 农历 / 节气 / 节日 ───────────────────────────────────

private val LUNAR_MONTH_NAMES = arrayOf(
    "正月", "二月", "三月", "四月", "五月", "六月",
    "七月", "八月", "九月", "十月", "冬月", "腊月",
)

private val LUNAR_DAY_NAMES = arrayOf(
    "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
    "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
    "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十",
)

private data class LunarInfo(val month: Int, val day: Int, val isLeap: Boolean)

private fun lunarInfo(date: LocalDate): LunarInfo {
    val gregorian = Calendar.getInstance()
    gregorian.clear()
    // 取正午避开夏令时/时区边界把日期顶偏一天
    gregorian.set(date.year, date.monthValue - 1, date.dayOfMonth, 12, 0, 0)
    val chinese = ChineseCalendar()
    chinese.timeInMillis = gregorian.timeInMillis
    return LunarInfo(
        month = chinese.get(Calendar.MONTH) + 1,
        day = chinese.get(Calendar.DAY_OF_MONTH),
        isLeap = chinese.get(ChineseCalendar.IS_LEAP_MONTH) == 1,
    )
}

private fun lunarFestival(date: LocalDate, info: LunarInfo): String? {
    if (info.isLeap) return null
    when (info.month to info.day) {
        1 to 1 -> return "春节"
        1 to 15 -> return "元宵"
        5 to 5 -> return "端午"
        7 to 7 -> return "七夕"
        8 to 15 -> return "中秋"
        9 to 9 -> return "重阳"
    }
    // 除夕 = 腊月最后一天（次日为正月初一），腊月 29/30 天不定长，逐日判
    if (info.month == 12) {
        val next = lunarInfo(date.plusDays(1))
        if (next.month == 1 && next.day == 1) return "除夕"
    }
    return null
}

/** 节气：21 世纪公式 day = floor(Y×0.2422 + C) − floor(Y/4)，Y 为年份后两位（个别年份可能差一天）。 */
private data class SolarTerm(val month: Int, val c: Double, val name: String)

private val SOLAR_TERMS = listOf(
    SolarTerm(1, 5.4055, "小寒"), SolarTerm(1, 20.12, "大寒"),
    SolarTerm(2, 3.87, "立春"), SolarTerm(2, 18.73, "雨水"),
    SolarTerm(3, 5.63, "惊蛰"), SolarTerm(3, 20.646, "春分"),
    SolarTerm(4, 4.81, "清明"), SolarTerm(4, 20.1, "谷雨"),
    SolarTerm(5, 5.52, "立夏"), SolarTerm(5, 21.04, "小满"),
    SolarTerm(6, 5.678, "芒种"), SolarTerm(6, 21.37, "夏至"),
    SolarTerm(7, 7.108, "小暑"), SolarTerm(7, 22.83, "大暑"),
    SolarTerm(8, 7.5, "立秋"), SolarTerm(8, 23.13, "处暑"),
    SolarTerm(9, 7.646, "白露"), SolarTerm(9, 23.042, "秋分"),
    SolarTerm(10, 8.318, "寒露"), SolarTerm(10, 23.438, "霜降"),
    SolarTerm(11, 7.438, "立冬"), SolarTerm(11, 22.36, "小雪"),
    SolarTerm(12, 7.18, "大雪"), SolarTerm(12, 21.94, "冬至"),
)

private fun solarTermName(date: LocalDate): String? {
    val y = date.year % 100
    return SOLAR_TERMS.firstOrNull {
        it.month == date.monthValue && date.dayOfMonth == ((y * 0.2422 + it.c).toInt() - y / 4)
    }?.name
}

private val GREGORIAN_FESTIVALS: Map<Pair<Int, Int>, String> = mapOf(
    (1 to 1) to "元旦",
    (2 to 14) to "情人节",
    (3 to 8) to "妇女节",
    (5 to 1) to "劳动节",
    (6 to 1) to "儿童节",
    (9 to 10) to "教师节",
    (10 to 1) to "国庆节",
    (12 to 24) to "平安夜",
    (12 to 25) to "圣诞节",
)

/** 日格小字：节日/节气（高亮）> 初一显示农历月名 > 农历日名。 */
private fun daySubLabel(date: LocalDate): Pair<String, Boolean> {
    val info = lunarInfo(date)
    lunarFestival(date, info)?.let { return it to true }
    solarTermName(date)?.let { return it to true }
    GREGORIAN_FESTIVALS[date.monthValue to date.dayOfMonth]?.let { return it to true }
    if (info.day == 1 && info.month in 1..12) {
        return (if (info.isLeap) "闰" else "") + LUNAR_MONTH_NAMES[info.month - 1] to false
    }
    if (info.day in 1..30) return LUNAR_DAY_NAMES[info.day - 1] to false
    return "" to false
}

// ── 面板 ─────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QingdanDateSheet(
    show: Boolean,
    initial: QdDateSelection,
    onDismiss: () -> Unit,
    onConfirm: (QdDateSelection) -> Unit,
) {
    // 0.1.7：与编辑弹窗同款保活——show 变 false 先不卸载，等 BlurBottomSheet 的
    // 320ms 退出动画播完再移除（此前 if (!show) return 是直接消失的根因）。
    // 状态改用 session（每次打开 +1）做 key：退出期间 initial 变空也不重置画面。
    var mounted by remember { mutableStateOf(show) }
    var session by remember { mutableIntStateOf(0) }
    LaunchedEffect(show) {
        if (show) {
            session++
            mounted = true
        } else if (mounted) {
            delay(360)
            mounted = false
        }
    }
    if (!mounted) return
    val scheme = NexioTheme.colorScheme

    var tab by remember(session) { mutableIntStateOf(0) }
    var selDate by remember(session) { mutableStateOf(initial.date) }
    var selTime by remember(session) { mutableStateOf(initial.timeMinutes) }
    // 多提醒（0.4.0）：一组偏移可多选 + 自定义；旧单值 initial 折算成单条列表
    var selReminders by remember(session) {
        mutableStateOf(
            (initial.reminders ?: initial.reminderOffsetMinutes?.let { listOf(it) } ?: emptyList())
                .distinct().sorted(),
        )
    }
    var customReminderText by remember(session) { mutableStateOf("") }
    // 提醒集是否被用户动过：没动过时 onConfirm 原样回传 initial.reminders
    //（单任务=它自己的提醒集；批量=null 表示整集不碰）——否则批量改日期
    // 会把没碰过的任务提醒误清（0.4.0 自查修正）
    var remindersTouched by remember(session) { mutableStateOf(false) }
    // 持续提醒（0.5.7 修订）：同款 touched 纪律——没碰过开关时
    // onConfirm 原样回传 initial.persistentReminder（单任务 = 它自己的
    // 开关；批量 = null 表示整项不碰）
    var selPersistent by remember(session) {
        mutableStateOf(initial.persistentReminder ?: false)
    }
    var persistentTouched by remember(session) { mutableStateOf(false) }
    var selRepeat by remember(session) { mutableStateOf(initial.repeatRule) }
    // 时间段（0.5.1）：起点两值 + 启用开关；结束点复用 selDate / selTime。
    var selStartDate by remember(session) { mutableStateOf(initial.startDate) }
    var selStartTime by remember(session) { mutableStateOf(initial.startTimeMinutes) }
    var rangeOn by remember(session) { mutableStateOf(initial.startDate != null) }
    var rangeError by remember(session) { mutableStateOf<String?>(null) }
    // 时间段页签内的日历当前在编哪一端（"start" / "end"）与它自己的月份。
    var rangeCalTarget by remember(session) { mutableStateOf("end") }
    var rangeMonth by remember(session) {
        mutableStateOf(YearMonth.from(initial.startDate ?: initial.date ?: LocalDate.now()))
    }
    // 时间选择器当前在编哪一端（"due" = 结束/单点时间，"start" = 段开始）。
    var timePickerTarget by remember(session) { mutableStateOf("due") }
    var month by remember(session) { mutableStateOf(YearMonth.from(initial.date ?: LocalDate.now())) }
    var expandedRow by remember(session) { mutableStateOf<String?>(null) }
    var showTimePicker by remember(session) { mutableStateOf(false) }
    var showCustomRepeat by remember(session) { mutableStateOf(false) }

    QingdanAdaptiveSheet(
        show = show,
        title = "设置日期",
        dimBackground = true,
        // 与编辑弹窗一致：返回不跟手，走常规收起动画平滑退出（0.1.7）
        predictiveBackEnabled = false,
        onDismissRequest = onDismiss,
        startAction = {
            Box(
                Modifier
                    .padding(start = 18.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Text("✕", fontSize = 15.sp, color = scheme.onSurface)
            }
        },
        endAction = {
            Box(
                Modifier
                    .padding(end = 18.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(scheme.primary)
                    .clickable {
                        // 时间段校验（0.5.1）：开始晚于/等于结束则拦截，
                        // 不确认，跳回时间段页签并亮出错误文案。
                        val err = if (rangeOn) {
                            qdRangeError(selStartDate, selDate, selStartTime, selTime)
                        } else {
                            null
                        }
                        if (err != null) {
                            rangeError = err
                            tab = 1
                        } else {
                            onConfirm(
                                QdDateSelection(
                                    selDate, selTime,
                                    selReminders.firstOrNull(), selRepeat,
                                    reminders = if (remindersTouched) selReminders else initial.reminders,
                                    startDate = if (rangeOn) selStartDate else null,
                                    startTimeMinutes = if (rangeOn) selStartTime else null,
                                    persistentReminder = if (persistentTouched) selPersistent else initial.persistentReminder,
                                ),
                            )
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("✓", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = scheme.onPrimary)
            }
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                // 0.3.4 高度修：原先自然高度裸 Column、无滚动无下移补偿——内容
                // （月历 + 三行卡 + 清除行）约 700dp 级，小屏或展开提醒/重复
                // chips 时底部行直接被裁且够不着。改与内容型面板同口径：
                // 可用高度 85% 封顶 + 内部滚动 + 底部补 overflow，默认打开
                // 能完整显示到清除行（高度够时仍是自然高度、行为不变）。
                .heightIn(max = (sheetAvailableHeight() * 0.85f).coerceAtLeast(0.dp))
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 72.dp, bottom = 14.dp + sheetBottomOverflow()),
        ) {
            // ── 页签 ──
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.surfaceContainerHigh)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf("日期", "时间段").forEachIndexed { index, label ->
                    val selected = tab == index
                    Box(
                        Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) scheme.surface else Color.Transparent)
                            .clickable { tab = index },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            fontSize = 13.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) scheme.onSurface else scheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            // 0.1.7：页签切换加过渡（淡入淡出 + 轻微横向滑动，方向随页签序），
            // 且两页等高——「日期」页内容实测高度记下来，「时间段」页强制同高，
            // 切换时面板不再忽高忽低（此前是硬切 + 时间段骤矮）。
            val density = LocalDensity.current
            var dateContentHeightPx by remember { mutableIntStateOf(0) }
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 6 * dir }) togetherWith
                        (fadeOut(tween(160)) + slideOutHorizontally(tween(160)) { -it / 6 * dir })
                },
                label = "datePanelTab",
            ) { currentTab ->
            if (currentTab == 1) {
                // ── 时间段（0.5.1 做实）：开始日期+时间 → 结束（selDate/selTime，
                // 与「日期」页签共用同一对结束值）。高度至少与「日期」页齐平
                // （heightIn min，内容更高时可长高，外层 Column 可滚动）。
                Column(
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (dateContentHeightPx > 0) {
                                Modifier.heightIn(min = with(density) { dateContentHeightPx.toDp() })
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
                    ) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                            PanelRow(
                                label = "时间段",
                                value = if (rangeOn) "已开启" else "未开启",
                                clearable = false,
                                onClear = {},
                                onClick = {
                                    rangeOn = !rangeOn
                                    rangeError = null
                                    if (rangeOn && selStartDate == null) {
                                        selStartDate = selDate
                                    }
                                },
                            )
                            if (rangeOn) {
                                PanelRow(
                                    label = "开始日期",
                                    value = selStartDate?.let { dateLabel(it) } ?: "未选",
                                    clearable = selStartDate != null,
                                    onClear = { selStartDate = null },
                                    onClick = {
                                        rangeCalTarget = "start"
                                        rangeMonth = YearMonth.from(selStartDate ?: selDate ?: LocalDate.now())
                                    },
                                )
                                PanelRow(
                                    label = "开始时间",
                                    value = selStartTime?.let { "%02d:%02d".format(it / 60, it % 60) } ?: "无",
                                    clearable = selStartTime != null,
                                    onClear = { selStartTime = null },
                                    onClick = {
                                        timePickerTarget = "start"
                                        showTimePicker = true
                                    },
                                )
                                PanelRow(
                                    label = "结束日期",
                                    value = selDate?.let { dateLabel(it) } ?: "未选",
                                    clearable = false,
                                    onClear = {},
                                    onClick = {
                                        rangeCalTarget = "end"
                                        rangeMonth = YearMonth.from(selDate ?: selStartDate ?: LocalDate.now())
                                    },
                                )
                                PanelRow(
                                    label = "结束时间",
                                    value = selTime?.let { "%02d:%02d".format(it / 60, it % 60) } ?: "无",
                                    clearable = selTime != null,
                                    onClear = { selTime = null },
                                    onClick = {
                                        timePickerTarget = "due"
                                        showTimePicker = true
                                    },
                                )
                            }
                        }
                    }
                    if (rangeOn) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            if (rangeCalTarget == "start") "在日历里选择开始日期" else "在日历里选择结束日期",
                            fontSize = 12.5.sp,
                            color = scheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.height(4.dp))
                        MonthCalendar(
                            month = rangeMonth,
                            selected = if (rangeCalTarget == "start") selStartDate else selDate,
                            onMonthChange = { rangeMonth = it },
                            onSelect = { picked ->
                                if (rangeCalTarget == "start") selStartDate = picked else selDate = picked
                                rangeError = null
                            },
                        )
                        if (rangeError != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                rangeError!!,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = scheme.error,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        // 清除时间段只清起点两值（0.5.1 口径）：
                                        // 结束（due）原样保留，任务退回单点。
                                        selStartDate = null
                                        selStartTime = null
                                        rangeOn = false
                                        rangeError = null
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text("清除时间段", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = scheme.error)
                            }
                        }
                    } else {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "开启后任务拥有一段时间：开始 → 结束。结束就是「日期」页签里设的日期与时间，提醒和重复都以结束为准；关闭或清除时间段只清开始，结束保留。",
                            fontSize = 12.5.sp,
                            color = scheme.onSurfaceVariantSummary,
                        )
                    }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .onSizeChanged {
                            if (it.height > 0) dateContentHeightPx = it.height
                        },
                ) {
                // ── 月历 ──
                MonthCalendar(
                    month = month,
                    selected = selDate,
                    onMonthChange = { month = it },
                    onSelect = { selDate = it },
                )
                Spacer(Modifier.height(10.dp))

                // ── 三行卡：时间 / 提醒 / 重复 ──
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        PanelRow(
                            label = "时间",
                            value = selTime?.let { "%02d:%02d".format(it / 60, it % 60) } ?: "无",
                            clearable = selTime != null,
                            onClear = { selTime = null },
                            onClick = {
                                timePickerTarget = "due"
                                showTimePicker = true
                            },
                        )
                        PanelRow(
                            label = "提醒",
                            value = remindersSummary(selReminders),
                            clearable = selReminders.isNotEmpty(),
                            onClear = {
                                selReminders = emptyList()
                                remindersTouched = true
                            },
                            onClick = { expandedRow = if (expandedRow == "reminder") null else "reminder" },
                        )
                        if (expandedRow == "reminder") {
                            // 多提醒（0.4.0）：预设偏移多选切换；已选的在下方
                            // 逐条列出可删；自定义输入分钟数添加（1 分钟起）
                            FlowRow(
                                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                REMINDER_OPTIONS.forEach { option ->
                                    PanelChip(reminderLabel(option), option in selReminders) {
                                        remindersTouched = true
                                        selReminders = if (option in selReminders) {
                                            selReminders - option
                                        } else {
                                            (selReminders + option).sorted()
                                        }
                                    }
                                }
                            }
                            if (selReminders.isNotEmpty()) {
                                FlowRow(
                                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    selReminders.forEach { offset ->
                                        Box(
                                            Modifier
                                                .height(28.dp)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(scheme.primary.copy(alpha = 0.14f))
                                                .clickable {
                                                    remindersTouched = true
                                                    selReminders = selReminders - offset
                                                }
                                                .padding(horizontal = 11.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                "${reminderLabel(offset)} ✕",
                                                fontSize = 12.5.sp,
                                                color = scheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(scheme.surface)
                                        .padding(horizontal = 11.dp, vertical = 7.dp),
                                ) {
                                    androidx.compose.foundation.text.BasicTextField(
                                        value = customReminderText,
                                        onValueChange = { v ->
                                            customReminderText = v.filter { it.isDigit() }.take(5)
                                        },
                                        singleLine = true,
                                        textStyle = androidx.compose.ui.text.TextStyle(
                                            fontSize = 13.sp, color = scheme.onSurface,
                                        ),
                                        cursorBrush = androidx.compose.ui.graphics.SolidColor(scheme.primary),
                                        decorationBox = { inner ->
                                            if (customReminderText.isEmpty()) {
                                                Text(
                                                    "自定义提前分钟数（如 45、120、2880）",
                                                    fontSize = 13.sp,
                                                    color = scheme.onSurfaceVariantSummary,
                                                )
                                            }
                                            inner()
                                        },
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                val customValue = customReminderText.toIntOrNull()
                                Box(
                                    Modifier
                                        .height(32.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(
                                            if (customValue != null && customValue >= 1) {
                                                scheme.primary
                                            } else {
                                                scheme.surface
                                            },
                                        )
                                        .clickable(enabled = customValue != null && customValue >= 1) {
                                            if (customValue != null) {
                                                remindersTouched = true
                                                selReminders = (selReminders + customValue).distinct().sorted()
                                                customReminderText = ""
                                            }
                                        }
                                        .padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "添加",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (customValue != null && customValue >= 1) {
                                            scheme.onPrimary
                                        } else {
                                            scheme.onSurfaceVariantSummary
                                        },
                                    )
                                }
                            }
                            // 持续提醒（0.5.7 修订：从编辑正文并入此处，
                            // 提醒展开区最底部）：发丝线与上方分隔；未选日期
                            // 置灰 + 提示「先选择日期后可用」、整行不可点。
                            // 开关胶囊与编辑页原行同款（开 = primary「已开」），
                            // 整行可点切换（胶囊只是状态回显，不单独接管点击）。
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                                    .height(0.5.dp)
                                    .background(scheme.outline.copy(alpha = 0.25f)),
                            )
                            val persistentEnabled = selDate != null
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                                    .then(
                                        if (persistentEnabled) {
                                            Modifier.clickable {
                                                persistentTouched = true
                                                selPersistent = !selPersistent
                                            }
                                        } else {
                                            Modifier
                                        },
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "持续提醒",
                                        fontSize = 13.5.sp,
                                        color = if (persistentEnabled) {
                                            scheme.onSurface
                                        } else {
                                            scheme.onSurfaceVariantSummary
                                        },
                                    )
                                    Text(
                                        if (persistentEnabled) {
                                            "到期后每 10 分钟重复，直到完成或忽略（最长 24 小时）"
                                        } else {
                                            "先选择日期后可用"
                                        },
                                        fontSize = 11.5.sp,
                                        color = scheme.onSurfaceVariantSummary,
                                    )
                                }
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            if (persistentEnabled && selPersistent) {
                                                scheme.primary
                                            } else {
                                                scheme.surface
                                            },
                                        )
                                        .padding(horizontal = 12.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        if (persistentEnabled && selPersistent) "已开" else "开启",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = when {
                                            !persistentEnabled -> scheme.onSurfaceVariantSummary
                                            selPersistent -> scheme.onPrimary
                                            else -> scheme.onSurface
                                        },
                                    )
                                }
                            }
                        }
                        PanelRow(
                            label = "重复",
                            value = repeatLabel(selRepeat),
                            clearable = false,
                            onClear = {},
                            onClick = { expandedRow = if (expandedRow == "repeat") null else "repeat" },
                        )
                        if (expandedRow == "repeat") {
                            FlowRow(
                                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                REPEAT_OPTIONS.forEach { (value, label) ->
                                    PanelChip(label, selRepeat == value) {
                                        selRepeat = value
                                        expandedRow = null
                                    }
                                }
                                // 0.4.4 补完批：农历 / 艾宾浩斯 / 自定义
                                PanelChip("农历每月", selRepeat == QdRepeat.LUNAR_MONTHLY) {
                                    selRepeat = QdRepeat.LUNAR_MONTHLY
                                    expandedRow = null
                                }
                                PanelChip("农历每年", selRepeat == QdRepeat.LUNAR_YEARLY) {
                                    selRepeat = QdRepeat.LUNAR_YEARLY
                                    expandedRow = null
                                }
                                PanelChip(
                                    "艾宾浩斯",
                                    QdRepeat.isEbbinghaus(selRepeat) && selRepeat.isNotEmpty(),
                                ) {
                                    // 已是艾宾浩斯时保留当前阶段，不重置
                                    if (!QdRepeat.isEbbinghaus(selRepeat)) {
                                        selRepeat = QdRepeat.ebbinghausRule(0)
                                    }
                                    expandedRow = null
                                }
                                PanelChip(
                                    if (QdRepeat.isCustom(selRepeat)) {
                                        "自定义 · ${QdRepeat.label(selRepeat)}"
                                    } else {
                                        "自定义…"
                                    },
                                    QdRepeat.isCustom(selRepeat),
                                ) {
                                    showCustomRepeat = true
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))

                // ── 清除：日期+时间+提醒一次清掉（重复保留）──
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                selDate = null
                                selTime = null
                                selReminders = emptyList()
                                remindersTouched = true
                                // 持续提醒随清除同步关（0.5.7 修订）：日期
                                // 没了持续提醒不成立，touched 置真让确认写回关
                                selPersistent = false
                                persistentTouched = true
                                // 结束都没了，时间段一并清（起点单独清走时间段页签）
                                selStartDate = null
                                selStartTime = null
                                rangeOn = false
                                rangeError = null
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text("清除", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = scheme.error)
                    }
                    Spacer(Modifier.weight(1f))
                    selDate?.let {
                        Text(dateLabel(it), fontSize = 12.5.sp, color = scheme.onSurfaceVariantSummary)
                    }
                }
                } // 日期页内容 Column
            } // if/else（页签分支）
            } // AnimatedContent
        } // 面板内容 Column
    } // BlurBottomSheet

    QingdanCustomRepeatSheet(
        show = showCustomRepeat,
        initial = QdRepeat.parseCustom(selRepeat),
        onDismiss = { showCustomRepeat = false },
        onConfirm = { rule ->
            selRepeat = rule
            expandedRow = null
            showCustomRepeat = false
        },
    )

    if (showTimePicker) {
        // 0.5.1：同一个选择器按 timePickerTarget 写回结束时间或段开始时间
        val targetIsStart = timePickerTarget == "start"
        val currentForPicker = if (targetIsStart) selStartTime else selTime
        val timeState = rememberTimePickerState(
            initialHour = (currentForPicker ?: 9 * 60) / 60,
            initialMinute = (currentForPicker ?: 9 * 60) % 60,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val picked = timeState.hour * 60 + timeState.minute
                    if (targetIsStart) selStartTime = picked else selTime = picked
                    rangeError = null
                    showTimePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("取消") }
            },
            text = { TimePicker(state = timeState) },
        )
    }
}

@Composable
private fun MonthCalendar(
    month: YearMonth,
    selected: LocalDate?,
    onMonthChange: (YearMonth) -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val today = LocalDate.now()
    val firstDay = month.atDay(1)
    val startOffset = firstDay.dayOfWeek.value - 1 // 周一起始
    val cells: List<LocalDate?> = remember(month) {
        (0 until startOffset).map { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    }
    // 整月小字一次算好，避免逐格重组时反复跑农历换算
    val subLabels = remember(month) {
        cells.filterNotNull().associateWith { daySubLabel(it) }
    }

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                month.format(DateTimeFormatter.ofPattern("yyyy 年 M 月")),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh)
                    .clickable { onMonthChange(month.minusMonths(1)) },
                contentAlignment = Alignment.Center,
            ) { Text("‹", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = scheme.onSurface) }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh)
                    .clickable { onMonthChange(month.plusMonths(1)) },
                contentAlignment = Alignment.Center,
            ) { Text("›", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = scheme.onSurface) }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            listOf("一", "二", "三", "四", "五", "六", "日").forEach {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(it, fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    Box(
                        Modifier.weight(1f).height(50.dp),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        if (date != null) {
                            val isSelected = date == selected
                            val isToday = date == today
                            val (label, highlight) = subLabels[date] ?: ("" to false)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier
                                        .size(33.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isSelected -> scheme.primary
                                                isToday -> scheme.primary.copy(alpha = 0.15f)
                                                else -> Color.Transparent
                                            },
                                        )
                                        .clickable { onSelect(date) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        date.dayOfMonth.toString(),
                                        fontSize = 14.5.sp,
                                        fontWeight = if (isToday || isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) scheme.onPrimary else scheme.onSurface,
                                    )
                                }
                                Text(
                                    label,
                                    fontSize = 9.sp,
                                    color = if (highlight) scheme.primary else scheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                }
                if (week.size < 7) {
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun PanelRow(
    label: String,
    value: String,
    clearable: Boolean,
    onClear: () -> Unit,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
        Spacer(Modifier.weight(1f))
        Text(value, fontSize = 14.sp, color = scheme.onSurfaceVariantSummary)
        if (clearable) {
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(scheme.surface)
                    .clickable(onClick = onClear),
                contentAlignment = Alignment.Center,
            ) {
                Text("✕", fontSize = 10.sp, color = scheme.onSurfaceVariantSummary)
            }
        }
    }
}

@Composable
private fun PanelChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Box(
        Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) scheme.primary else scheme.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) scheme.onPrimary else scheme.onSurface,
        )
    }
}

private fun dateLabel(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("yyyy年M月d日"))

/**
 * 自定义重复小面板（0.4.4）：每 N 天 / 周 / 月；单位为周时可多选星期几
 * （不选 = 每 N 周的同一星期）。确定后回传 QdRepeat.customRule 编码串。
 * 套 QingdanAdaptiveSheet（手机底表 / 平板居中卡），高度口径与其它
 * 自研面板一致（85% 上限 + 滚动 + overflow 补偿）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QingdanCustomRepeatSheet(
    show: Boolean,
    initial: QdRepeat.CustomRule?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    // 与其它小面板同款保活：show 变 false 先不卸载，等容器退出动画播完；
    // 字段状态以 session（每次打开 +1）做 key 全新初始化（initial 在打开
    // 瞬间快照，退出期间父级 selRepeat 变化不回灌）
    var mounted by remember { mutableStateOf(show) }
    var session by remember { mutableIntStateOf(0) }
    var snapshotInitial by remember { mutableStateOf(initial) }
    LaunchedEffect(show) {
        if (show) {
            snapshotInitial = initial
            session++
            mounted = true
        } else if (mounted) {
            delay(360)
            mounted = false
        }
    }
    if (!mounted) return
    val scheme = NexioTheme.colorScheme
    var nText by remember(session) { mutableStateOf((snapshotInitial?.n ?: 2).toString()) }
    var unit by remember(session) { mutableStateOf(snapshotInitial?.unit ?: 'w') }
    var weekdays by remember(session) { mutableStateOf(snapshotInitial?.weekdays?.toSet() ?: emptySet()) }
    QingdanAdaptiveSheet(
        show = show,
        title = "自定义重复",
        dimBackground = true,
        predictiveBackEnabled = false,
        onDismissRequest = onDismiss,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = sheetAvailableHeight() * 0.85f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 72.dp)
                .padding(bottom = 18.dp + sheetBottomOverflow()),
        ) {
            Text(
                "完成当前一期后，按这个间隔生成下一期。",
                fontSize = 12.5.sp,
                color = scheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(bottom = 14.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("每", fontSize = 15.sp, color = scheme.onSurface)
                Box(
                    Modifier
                        .padding(horizontal = 10.dp)
                        .width(64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(scheme.surfaceContainerHigh)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    androidx.compose.foundation.text.BasicTextField(
                        value = nText,
                        onValueChange = { v -> nText = v.filter { it.isDigit() }.take(3) },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            fontSize = 15.sp,
                            color = scheme.onSurface,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        ),
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PanelChip("天", unit == 'd') { unit = 'd' }
                    PanelChip("周", unit == 'w') { unit = 'w' }
                    PanelChip("月", unit == 'm') { unit = 'm' }
                }
            }
            if (unit == 'w') {
                Text(
                    "限定星期（可多选，不选 = 同星期）",
                    fontSize = 13.sp,
                    color = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (1..7).forEach { day ->
                        PanelChip("周${qdWeekdayLabel(day)}", day in weekdays) {
                            weekdays = if (day in weekdays) weekdays - day else weekdays + day
                        }
                    }
                }
            }
            val n = nText.toIntOrNull()?.coerceIn(1, 365) ?: 1
            val previewRule = QdRepeat.customRule(n, unit, weekdays.toList())
            Text(
                "预览：${QdRepeat.label(previewRule)}",
                fontSize = 13.sp,
                color = scheme.primary,
                modifier = Modifier.padding(top = 18.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                ) {
                    Text("取消", fontSize = 14.5.sp, color = scheme.onSurfaceVariantSummary)
                }
                Box(
                    Modifier
                        .padding(start = 8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(scheme.primary)
                        .clickable { onConfirm(previewRule) }
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                ) {
                    Text("确定", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = scheme.onPrimary)
                }
            }
        }
    }
}
