package com.haooz.chedule.qingdan

import android.content.Context
import androidx.compose.runtime.Immutable
import com.haooz.chedule.data.db.NexioDatabase
import com.haooz.chedule.data.storage.SqliteStorage
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 清单（新版）数据层：走工程现成的 SQLDelight 单库（nexio.db 里的 qd_* 表）。 */

@Immutable
data class QdList(
    val id: String,
    val name: String,
    val color: Int,
    val sortOrder: Int,
    /** 所属文件夹（0.3.6）：null = 未归类。组织层级只做「文件夹 → 清单」两级。 */
    val folderId: String? = null,
    /** 清单图标（emoji 字符串，0.4.4）：null = 无图标，行首回落为颜色点。 */
    val icon: String? = null,
    /** 清单背景色（0.4.4）：清单页顶部区域淡色衬底；null = 无背景。 */
    val bgColor: Int? = null,
)

/** 文件夹（0.3.6）：清单的上一级分组；删文件夹不删清单（清单回未归类）。 */
@Immutable
data class QdFolder(
    val id: String,
    val name: String,
    val sortOrder: Int,
)

@Immutable
data class QdTag(
    val id: String,
    val name: String,
    val color: Int,
)

@Immutable
data class QdSubtask(
    val id: String,
    val taskId: String,
    val title: String,
    val done: Boolean,
)

/**
 * 课节级关联（0.3.4）：任务关联到某门课的某一节课实例。
 * 课节以 课程 + 周次 定位；dayOfWeek / startSection / endSection 是关联时刻
 * 从课程抄下的快照（之后改课不漂移已关联任务的显示）。
 */
@Immutable
data class QdTaskSession(
    val taskId: String,
    val courseId: String,
    val week: Int,
    val dayOfWeek: Int,
    val startSection: Int,
    val endSection: Int,
)

/** 附件（0.4.0）：文件存应用私有目录，relPath 相对 filesDir（如 attachments/<taskId>/<file>）。 */
@Immutable
data class QdAttachment(
    val id: String,
    val taskId: String,
    /** image / audio / file */
    val kind: String,
    val relPath: String,
    val displayName: String,
    val mime: String?,
    val sizeBytes: Long,
    val durationMs: Long?,
    val createdAt: Long,
)

/** 习惯（0.4.0）：targetPerWeek = 每周目标次数，7 = 每天。 */
@Immutable
data class QdHabit(
    val id: String,
    val name: String,
    val color: Int,
    val targetPerWeek: Int,
    val sortOrder: Int,
)

/** 倒数纪念日（0.4.0）：yearly = 每年重复（按下一次周年算天数）。 */
@Immutable
data class QdCountdown(
    val id: String,
    val name: String,
    val targetDate: LocalDate,
    val yearly: Boolean,
    val sortOrder: Int,
)

/** 任务模板（0.4.0）：结构快照，从模板新建时展开成一条新任务。 */
@Immutable
data class QdTemplate(
    val id: String,
    val name: String,
    val title: String,
    val note: String,
    val priority: Int,
    val tagIds: List<String>,
    val subtaskTitles: List<String>,
    val createdAt: Long,
)

/** 考试来源（0.8.x 派活清单 §四）：教务同步 / 手动添加 / AI 添加，条目上要标来源。 */
object QdExamSource {
    const val EDU = "edu"
    const val MANUAL = "manual"
    const val AI = "ai"

    val all: List<Pair<String, String>> = listOf(
        EDU to "教务同步",
        MANUAL to "手动添加",
        AI to "AI 添加",
    )

    fun label(value: String): String = all.firstOrNull { it.first == value }?.second ?: "手动添加"
}

/**
 * 考试（0.8.x 派活清单 §四）：**独立实体**，不挂在任务表上。
 *
 * 三类来源见 [QdExamSource]；[importSchedule] 是「课表占格」开关（每门考试各自开/关，
 * 默认关）；[date] 用 epoch day 便于按天排序与倒计时计算。
 */
@Immutable
data class QdExam(
    val id: String,
    val course: String,
    val date: LocalDate,
    /** "HH:mm"；空串 = 时间未定。 */
    val startTime: String = "",
    val endTime: String = "",
    val location: String = "",
    val seat: String = "",
    val note: String = "",
    val source: String = QdExamSource.MANUAL,
    /** 课表占格开关（默认关）。 */
    val importSchedule: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    /** 距今天数（负 = 已过）。 */
    fun daysLeft(today: LocalDate): Int = date.toEpochDay().toInt() - today.toEpochDay().toInt()
}

/** 导出备份用：领域模型回落到表行形状。 */
fun QdExam.toRow(): com.haooz.chedule.data.db.Qd_exam =
    com.haooz.chedule.data.db.Qd_exam(
        id = id,
        course = course,
        exam_date = date.toEpochDay(),
        start_time = startTime,
        end_time = endTime,
        location = location,
        seat = seat,
        note = note,
        source = source,
        import_schedule = if (importSchedule) 1L else 0L,
        created_at = createdAt,
        updated_at = updatedAt,
    )

/** 提醒档位（0.8.x 规格 §四）：提前 7 天 / 3 天 / 1 天 / 当天早上，每档可关。 */
object QdExamReminder {
    const val SLOT_7D = 7
    const val SLOT_3D = 3
    const val SLOT_1D = 1
    const val SLOT_0D = 0

    val all: List<Triple<Int, String, String>> = listOf(
        Triple(SLOT_7D, "提前 7 天", "7 天前提醒"),
        Triple(SLOT_3D, "提前 3 天", "3 天前提醒"),
        Triple(SLOT_1D, "提前 1 天", "1 天前提醒"),
        Triple(SLOT_0D, "当天早上", "考试当天早上提醒"),
    )
}

/** 专注记录（0.4.0）：计时完整走完一轮落一条。 */
@Immutable
data class QdFocusSession(
    val id: String,
    val taskId: String?,
    val startedAt: Long,
    val durationSeconds: Int,
)

@Immutable
data class QdTask(
    val id: String,
    val title: String,
    val note: String,
    val listId: String,
    val dueDate: LocalDate?,
    val dueTimeMinutes: Int?,
    /** 时间段起点（0.5.1）：startDate 为空 = 单点任务；非空时与 due 组成一段。 */
    val startDate: LocalDate? = null,
    val startTimeMinutes: Int? = null,
    val priority: Int,
    val repeatRule: String,
    val done: Boolean,
    val createdAt: Long,
    val pinned: Boolean = false,
    val sortOrder: Int = 0,
    /** 提醒偏移（分钟）：null 未设 / 0 准时 / 5·15·30·60·1440。0.1.6 日期面板写入，先存数据。 */
    val reminderOffsetMinutes: Int? = null,
    /** 全部提醒偏移（0.4.0 多提醒）：升序；reminderOffsetMinutes 恒为其第一条的镜像。 */
    val reminderOffsets: List<Int> = emptyList(),
    /** 附件（0.4.0）：按创建时间序。 */
    val attachments: List<QdAttachment> = emptyList(),
    /** 垃圾桶软删时间戳（0.4.0）：null = 未删。非空的任务只在垃圾桶页出现。 */
    val deletedAt: Long? = null,
    /** 已放弃（0.4.0）：默认视图不显示，只在「已放弃」智能视图里出现。 */
    val abandoned: Boolean = false,
    /** 持续提醒（0.4.0）：开后提醒触发未处理则每 10 分钟重复，直到完成/忽略（上限 24 小时）。 */
    val persistentReminder: Boolean = false,
    /** 关联课程 id（CourseRepository 的 Course.id）；null 未关联。0.2.0 联动。 */
    val courseId: String? = null,
    /** 关联类型（QdLinkType 的稳定字符串）；null 未分类。0.3.1，只在 courseId 非空时有意义。 */
    val linkType: String? = null,
    /** 课节级关联（0.3.4）：空 = 整课关联；非空 = 只关联这几节课（courseId 恒同）。 */
    val sessions: List<QdTaskSession> = emptyList(),
    /**
     * 父任务 id（0.3.6 子任务做全）：null = 顶级任务；非空 = 该任务是父任务的
     * 子任务。子任务本身是完整任务（自有日期/优先级/标签/备注/检查事项），
     * 可无限嵌套；完成父任务不连带子任务，反之亦然（子任务不影响主任务
     * 完成状态，用户 2026-11-29 定稿口径）。
     */
    val parentTaskId: String? = null,
    val tagIds: Set<String> = emptySet(),
    val subtasks: List<QdSubtask> = emptyList(),
)

/**
 * 时间智能视图（0.3.2）：与「全部任务」并列的三个按截止日期归类的视图。
 * 过滤状态仍写 QingdanMenuBridge.currentFilter（String?），视图用保留前缀
 * `qdview:` 与真实清单 id（UUID）区分，永不落库、不会与清单 id 撞。
 *
 * 口径（按 dueDate 归类，无日期任务不进任何时间视图）：
 * - 今日：截止今天；外加已过期且未完成的（在视图内排最前、沿用现行过期样式）；
 * - 明日：截止明天；
 * - 最近七天：今天起 7 天内到期（含今日，即 [today, today+7)），不含已过期。
 * 除「今日」收过期未完成外，其余口径不分完成状态（与清单视图一致，已完成照常显示）。
 */
object QdTimeView {
    const val TODAY = "qdview:today"
    const val TOMORROW = "qdview:tomorrow"
    const val NEXT7 = "qdview:next7"

    val all: List<Pair<String, String>> = listOf(
        TODAY to "今日",
        TOMORROW to "明日",
        NEXT7 to "最近七天",
    )

    fun isView(filter: String?): Boolean = filter != null && all.any { it.first == filter }

    fun label(filter: String?): String? = all.firstOrNull { it.first == filter }?.second

    fun contains(task: QdTask, view: String, today: LocalDate): Boolean {
        // 已放弃任务不进任何时间视图（0.4.0）：只在「已放弃」视图里出现
        if (task.abandoned) return false
        val due = task.dueDate ?: return false
        return when (view) {
            TODAY -> due == today || (due.isBefore(today) && !task.done)
            TOMORROW -> due == today.plusDays(1)
            NEXT7 -> !due.isBefore(today) && due.isBefore(today.plusDays(7))
            else -> false
        }
    }
}

/**
 * 「已放弃」智能视图（0.4.0）：与时间视图同用 `qdview:` 保留前缀，永不落库。
 * 作用域语义与时间视图不同（不看日期、只看 abandoned 标记），TasksPage 单独分支处理。
 */
object QdAbandonedView {
    const val FILTER = "qdview:abandoned"
    const val LABEL = "已放弃"
}

/** 关联课程的用途分类（0.3.1）：value 是落库的稳定字符串，label 是界面文案。 */
object QdLinkType {
    const val NOTE = "note"
    const val HOMEWORK = "homework"
    const val MEMO = "memo"
    const val REMINDER = "reminder"

    val all: List<Pair<String, String>> = listOf(
        NOTE to "笔记",
        HOMEWORK to "作业",
        MEMO to "备忘录",
        REMINDER to "提醒",
    )

    fun label(value: String?): String? = all.firstOrNull { it.first == value }?.second
}

/** 任务卡片上的课程小标签文案：已分类显示「课程名 · 类型」，未分类只显示课程名。 */
fun qdCourseChipLabel(courseName: String, linkType: String?): String =
    QdLinkType.label(linkType)?.let { "$courseName · $it" } ?: courseName

/** 星期文案（1=周一 … 7=周日），课节摘要与关联面板共用。 */
fun qdWeekdayLabel(dayOfWeek: Int): String =
    listOf("一", "二", "三", "四", "五", "六", "日").getOrElse(dayOfWeek - 1) { "?" }

/** 单节课实例的人话定位：「第14周周三3-4节」（单节次时作「第3节」）。 */
fun qdSessionLabel(session: QdTaskSession): String {
    val sections = if (session.startSection == session.endSection) {
        "第${session.startSection}节"
    } else {
        "${session.startSection}-${session.endSection}节"
    }
    return "第${session.week}周周${qdWeekdayLabel(session.dayOfWeek)}$sections"
}

/**
 * 课节关联摘要（0.3.4）：一节显示具体定位，多节只报数（卡片放不下逐节列举）。
 * 入参应已按任务的 courseId 过滤；空列表返回 null（整课关联，不加摘要）。
 */
fun qdSessionSummary(sessions: List<QdTaskSession>): String? = when {
    sessions.isEmpty() -> null
    sessions.size == 1 -> qdSessionLabel(sessions.first())
    else -> "${sessions.size} 节课"
}

/**
 * 卡片上的课程标签（0.8.x 改版）：**只留短名一行**。
 *
 * 规则：去掉课程名后面的括号类别（`大学外语Ⅲ（英语，普通类）` → `大学外语Ⅲ`），
 * 不带类型与课节摘要（那些在详情页看全名）。
 *
 * 之前的「课程名 · 类型 · 课节摘要」会把标签撑到两行以上，卡片高度不齐。
 */
fun qdCourseShortLabel(courseName: String): String {
    // 全角/半角括号都剥（课程名常见「（英语，普通类）」这类后缀）
    val short = courseName.substringBefore('（').substringBefore('(').trim()
    return short.ifBlank { courseName }
}

/** 带课节摘要的卡片标签：「课程名 · 类型 · 课节摘要」，缺哪段省哪段。 */
@Deprecated("0.8.x 卡片标签改短名，用 qdCourseShortLabel；详情页再显示全名")
fun qdCourseChipLabel(
    courseName: String,
    linkType: String?,
    sessions: List<QdTaskSession>,
): String {
    val base = qdCourseChipLabel(courseName, linkType)
    val summary = qdSessionSummary(sessions)
    return if (summary != null) "$base · $summary" else base
}

// ── 时间段展示（0.5.1）────────────────────────────────────

private fun qdHhMm(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

private fun qdMonthDay(date: LocalDate): String = "${date.monthValue}月${date.dayOfMonth}日"

/**
 * 同日时间段的时刻区间文案（如「14:00–16:00」）：任务有时间段且起止同日
 * 时返回，卡片用它替代单独的 due 时刻条目（日期条目照旧显示今天/明天/日期）。
 * 单边缺时刻时降级为「14:00 起」/「至 16:00」；两边都没时刻返回 null
 * （全天段与单点无区别，卡片不加条目）。非时间段 / 跨天返回 null。
 */
fun qdRangeTimeLabel(task: QdTask): String? {
    val start = task.startDate ?: return null
    val due = task.dueDate ?: return null
    if (start != due) return null
    val s = task.startTimeMinutes
    val e = task.dueTimeMinutes
    return when {
        s != null && e != null -> "${qdHhMm(s)}–${qdHhMm(e)}"
        s != null -> "${qdHhMm(s)} 起"
        e != null -> "至 ${qdHhMm(e)}"
        else -> null
    }
}

/**
 * 跨天时间段的完整文案（如「11月30日 14:00 – 12月2日 16:00」）：卡片用它
 * 一次替代日期 + 时刻两个条目。缺时刻的一侧只显示日期。非时间段 / 同日
 * 返回 null。
 */
fun qdRangeFullLabel(task: QdTask): String? {
    val start = task.startDate ?: return null
    val due = task.dueDate ?: return null
    if (start == due) return null
    val s = qdMonthDay(start) + (task.startTimeMinutes?.let { " ${qdHhMm(it)}" } ?: "")
    val e = qdMonthDay(due) + (task.dueTimeMinutes?.let { " ${qdHhMm(it)}" } ?: "")
    return "$s – $e"
}

/**
 * 子任务树工具（0.3.6）：父子关系只存 qd_task.parent_task_id 一处，树形结构
 * 全部在内存里按这份关系现算。所有遍历都带 visited 集合防环兜底——嵌套
 * 写入侧已防环（不许拖到自己/子孙上），这里是数据万一被外部写坏时的保险，
 * 宁可少显示一支也不能无限递归卡死列表。
 */

/** 父 id → 直接子任务列表（保持入参顺序，排序由调用方按显示口径再排）。 */
fun qdChildrenMap(tasks: List<QdTask>): Map<String, List<QdTask>> =
    tasks.filter { it.parentTaskId != null }.groupBy { it.parentTaskId!! }

/** [rootId] 的全部子孙 id（不含自身）。 */
fun qdDescendantIds(childrenMap: Map<String, List<QdTask>>, rootId: String): Set<String> {
    val result = mutableSetOf<String>()
    val queue = ArrayDeque<String>()
    queue.add(rootId)
    while (queue.isNotEmpty()) {
        val current = queue.removeFirst()
        for (child in childrenMap[current].orEmpty()) {
            if (result.add(child.id)) queue.add(child.id)
        }
    }
    return result
}

/**
 * 以 [root] 为根的子树任务列表（含 root 自身），按「父先于子」排列
 * （BFS 层序）——删除撤销整棵恢复时外键要求父行先落库，顺序就按这个来。
 */
fun qdSubtreeParentFirst(
    childrenMap: Map<String, List<QdTask>>,
    root: QdTask,
): List<QdTask> {
    val result = mutableListOf(root)
    val seen = mutableSetOf(root.id)
    val queue = ArrayDeque<QdTask>()
    queue.add(root)
    while (queue.isNotEmpty()) {
        val current = queue.removeFirst()
        for (child in childrenMap[current.id].orEmpty()) {
            if (seen.add(child.id)) {
                result.add(child)
                queue.add(child)
            }
        }
    }
    return result
}

/** 粉彩色板：与 Nexio 课卡同一口径的低饱和色，卡片底色取 16% 透明度、文字用同色系深色。 */
object QdPalette {
    val colors: List<Int> = listOf(
        0xFFF28B82.toInt(), // 红
        0xFFF9AB78.toInt(), // 橙
        0xFFF6C453.toInt(), // 黄
        0xFFA8C686.toInt(), // 绿
        0xFF6FBFB5.toInt(), // 青
        0xFF7FA8D9.toInt(), // 蓝
        0xFF9B8BD4.toInt(), // 紫
        0xFFE58BB1.toInt(), // 粉
        0xFFB08968.toInt(), // 棕
        0xFF9AA5B1.toInt(), // 灰
    )
    val defaultListColor: Int = colors[5]
}

/** 清单图标候选（0.4.4）：清单编辑面板的一排常用 emoji；存的是字符串本身。 */
val QD_LIST_ICON_CHOICES: List<String> = listOf(
    "📚", "📝", "💼", "🏠", "🛒", "🎓", "💪", "❤️", "⭐", "📌", "🎯", "🌱",
    "💡", "🎵", "✈️", "💰", "🐱", "🌸",
)

class QingdanRepo(context: Context) {

    private val appContext: Context = context.applicationContext
    private val db: NexioDatabase = SqliteStorage.qingdanDatabase(context.applicationContext)
    private val q get() = db.qingdanQueries
    private val scope = CoroutineScope(Dispatchers.Main)

    private val _lists = MutableStateFlow<List<QdList>>(emptyList())
    val lists: StateFlow<List<QdList>> = _lists
    private val _folders = MutableStateFlow<List<QdFolder>>(emptyList())
    val folders: StateFlow<List<QdFolder>> = _folders
    private val _tags = MutableStateFlow<List<QdTag>>(emptyList())
    val tags: StateFlow<List<QdTag>> = _tags
    private val _tasks = MutableStateFlow<List<QdTask>>(emptyList())
    val tasks: StateFlow<List<QdTask>> = _tasks
    /** 垃圾桶里的任务（0.4.0）：deleted_at 非空者，与 [tasks] 互斥分流。 */
    private val _trashedTasks = MutableStateFlow<List<QdTask>>(emptyList())
    val trashedTasks: StateFlow<List<QdTask>> = _trashedTasks
    private val _habits = MutableStateFlow<List<QdHabit>>(emptyList())
    val habits: StateFlow<List<QdHabit>> = _habits
    /** 习惯打卡全量集合（0.4.0）：(habitId, epochDay)。 */
    private val _habitCheckins = MutableStateFlow<Set<Pair<String, Long>>>(emptySet())
    val habitCheckins: StateFlow<Set<Pair<String, Long>>> = _habitCheckins
    private val _countdowns = MutableStateFlow<List<QdCountdown>>(emptyList())
    val countdowns: StateFlow<List<QdCountdown>> = _countdowns
    private val _templates = MutableStateFlow<List<QdTemplate>>(emptyList())
    val templates: StateFlow<List<QdTemplate>> = _templates
    private val _focusSessions = MutableStateFlow<List<QdFocusSession>>(emptyList())
    val focusSessions: StateFlow<List<QdFocusSession>> = _focusSessions
    /** 考试（0.8.x）：独立实体，按日期升序。 */
    private val _exams = MutableStateFlow<List<QdExam>>(emptyList())
    val exams: StateFlow<List<QdExam>> = _exams

    init {
        scope.launch {
            withContext(Dispatchers.IO) {
                if (q.countLists().executeAsOne() == 0L) seed()
                // 附件孤儿清理（0.4.0）：编辑页里加了附件又取消保存时，文件
                // 已拷进私有目录但库里无行——启动时扫一遍，没被任何行引用
                // 的文件删掉，私有目录不无界膨胀。
                cleanupOrphanAttachmentFiles()
            }
            refresh()
        }
    }

    fun refresh() {
        scope.launch {
            val snapshot = withContext(Dispatchers.IO) { loadAll() }
            applySnapshot(snapshot)
        }
    }

    private fun applySnapshot(snapshot: Snapshot) {
        _lists.value = snapshot.lists
        _folders.value = snapshot.folders
        _tags.value = snapshot.tags
        _tasks.value = snapshot.tasks
        _trashedTasks.value = snapshot.trashedTasks
        _habits.value = snapshot.habits
        _habitCheckins.value = snapshot.habitCheckins
        _countdowns.value = snapshot.countdowns
        _templates.value = snapshot.templates
        _focusSessions.value = snapshot.focusSessions
        _exams.value = snapshot.exams
    }

    private data class Snapshot(
        val lists: List<QdList>,
        val folders: List<QdFolder>,
        val tags: List<QdTag>,
        val tasks: List<QdTask>,
        val trashedTasks: List<QdTask>,
        val habits: List<QdHabit>,
        val habitCheckins: Set<Pair<String, Long>>,
        val countdowns: List<QdCountdown>,
        val templates: List<QdTemplate>,
        val focusSessions: List<QdFocusSession>,
        val exams: List<QdExam>,
    )

    private fun loadAll(): Snapshot {
        val lists = q.selectAllLists().executeAsList().map {
            QdList(it.id, it.name, it.color.toInt(), it.sort_order.toInt(), it.folder_id, it.icon, it.bg_color?.toInt())
        }
        val folders = q.selectAllFolders().executeAsList().map {
            QdFolder(it.id, it.name, it.sort_order.toInt())
        }
        val tags = q.selectAllTags().executeAsList().map {
            QdTag(it.id, it.name, it.color.toInt())
        }
        val tagLinks = q.selectTaskTags().executeAsList()
            .groupBy({ it.task_id }, { it.tag_id })
        val subtasks = q.selectAllSubtasks().executeAsList()
            .groupBy { it.task_id }
        val sessionsByTask = q.selectAllTaskSessions().executeAsList()
            .groupBy { it.task_id }
        val remindersByTask = q.selectAllTaskReminders().executeAsList()
            .groupBy({ it.task_id }, { it.offset_minutes.toInt() })
        val attachmentsByTask = q.selectAllAttachments().executeAsList()
            .groupBy { it.task_id }
        val allTasks = q.selectAllTasks().executeAsList().map { row ->
            QdTask(
                id = row.id,
                title = row.title,
                note = row.note,
                listId = row.list_id,
                dueDate = row.due_date?.let { LocalDate.ofEpochDay(it) },
                dueTimeMinutes = row.due_time?.toInt(),
                startDate = row.start_date?.let { LocalDate.ofEpochDay(it) },
                startTimeMinutes = row.start_time?.toInt(),
                priority = row.priority.toInt(),
                repeatRule = row.repeat_rule,
                done = row.done != 0L,
                createdAt = row.created_at,
                pinned = row.pinned != 0L,
                sortOrder = row.sort_order.toInt(),
                reminderOffsetMinutes = row.reminder_offset?.toInt(),
                reminderOffsets = remindersByTask[row.id]?.sorted() ?: emptyList(),
                attachments = (attachmentsByTask[row.id] ?: emptyList()).map {
                    QdAttachment(
                        id = it.id,
                        taskId = it.task_id,
                        kind = it.kind,
                        relPath = it.rel_path,
                        displayName = it.display_name,
                        mime = it.mime,
                        sizeBytes = it.size_bytes,
                        durationMs = it.duration_ms,
                        createdAt = it.created_at,
                    )
                },
                deletedAt = row.deleted_at,
                abandoned = row.abandoned != 0L,
                persistentReminder = row.persistent_reminder != 0L,
                courseId = row.course_id,
                linkType = row.link_type,
                parentTaskId = row.parent_task_id,
                sessions = (sessionsByTask[row.id] ?: emptyList()).map {
                    QdTaskSession(
                        taskId = it.task_id,
                        courseId = it.course_id,
                        week = it.week.toInt(),
                        dayOfWeek = it.day_of_week.toInt(),
                        startSection = it.start_section.toInt(),
                        endSection = it.end_section.toInt(),
                    )
                },
                tagIds = tagLinks[row.id]?.toSet() ?: emptySet(),
                subtasks = (subtasks[row.id] ?: emptyList()).map {
                    QdSubtask(it.id, it.task_id, it.title, it.done != 0L)
                },
            )
        }
        val habits = q.selectAllHabits().executeAsList().map {
            QdHabit(it.id, it.name, it.color.toInt(), it.target_per_week.toInt(), it.sort_order.toInt())
        }
        val checkins = q.selectAllHabitCheckins().executeAsList()
            .map { it.habit_id to it.epoch_day }.toSet()
        val countdowns = q.selectAllCountdowns().executeAsList().map {
            QdCountdown(
                it.id, it.name, LocalDate.ofEpochDay(it.target_date),
                it.yearly != 0L, it.sort_order.toInt(),
            )
        }
        val templates = q.selectAllTemplates().executeAsList().map {
            QdTemplate(
                id = it.id,
                name = it.name,
                title = it.title,
                note = it.note,
                priority = it.priority.toInt(),
                tagIds = it.tag_ids.split(',').filter { s -> s.isNotBlank() },
                subtaskTitles = it.subtask_titles.split('\n').filter { s -> s.isNotBlank() },
                createdAt = it.created_at,
            )
        }
        val focusSessions = q.selectAllFocusSessions().executeAsList().map {
            QdFocusSession(it.id, it.task_id, it.started_at, it.duration_seconds.toInt())
        }
        val exams = q.selectAllExams().executeAsList().map {
            QdExam(
                id = it.id,
                course = it.course,
                date = LocalDate.ofEpochDay(it.exam_date),
                startTime = it.start_time,
                endTime = it.end_time,
                location = it.location,
                seat = it.seat,
                note = it.note,
                source = it.source,
                importSchedule = it.import_schedule != 0L,
                createdAt = it.created_at,
                updatedAt = it.updated_at,
            )
        }
        return Snapshot(
            lists = lists,
            folders = folders,
            tags = tags,
            tasks = allTasks.filter { it.deletedAt == null },
            trashedTasks = allTasks.filter { it.deletedAt != null }
                .sortedByDescending { it.deletedAt },
            habits = habits,
            habitCheckins = checkins,
            countdowns = countdowns,
            templates = templates,
            focusSessions = focusSessions,
            exams = exams,
        )
    }

    private fun io(block: () -> Unit) {
        scope.launch {
            // 写 + 读回在同一 IO 段里完成，快照必新（refresh() 的异步版在
            // 这里会让下面的提醒重排拿到旧任务集）
            val snapshot = withContext(Dispatchers.IO) {
                block()
                loadAll()
            }
            applySnapshot(snapshot)
            // 桌面小部件刷新汇合点（0.3.5）：全部写路径都经 io{}，在此一处
            // 通知两个清单插件重查数据，不在各写方法里散埋。无实例时内部跳过。
            com.haooz.chedule.qingdan.widget.QingdanWidgets.refreshAll(appContext)
            // 任务提醒重排汇合点（0.4.0）：与小部件同理——全部写路径经 io{}，
            // 写完按最新任务快照整体重排闹钟（取消旧的、注册未来的），
            // 改期/完成/删除/放弃的同步取消都由「快照里不再满足条件」自然成立。
            QdReminderScheduler.rescheduleAll(appContext, snapshot.tasks)
            // 考试占格汇合点（0.8.x 派活清单 §四）：与上面同理——全部写路径经 io{}，
            // 写完按最新考试集把「应占格的考试」推给课表桥（总开关 + 每门自己的开关都在
            // QdExamImportSettings.push 里过滤），课表随快照刷新。
            QdExamImportSettings.push(appContext)
        }
    }

    // ── 任务 ────────────────────────────────────────────────

    fun saveTask(task: QdTask, subtaskTitles: List<String>) {
        io {
            db.transaction {
                val exists = q.selectAllTasks().executeAsList().any { it.id == task.id }
                if (exists) {
                    q.updateTask(
                        title = task.title,
                        note = task.note,
                        list_id = task.listId,
                        due_date = task.dueDate?.toEpochDay(),
                        due_time = task.dueTimeMinutes?.toLong(),
                        priority = task.priority.toLong(),
                        repeat_rule = task.repeatRule,
                        reminder_offset = task.reminderOffsetMinutes?.toLong(),
                        course_id = task.courseId,
                        link_type = task.linkType,
                        parent_task_id = task.parentTaskId,
                        abandoned = if (task.abandoned) 1L else 0L,
                        persistent_reminder = if (task.persistentReminder) 1L else 0L,
                        start_date = task.startDate?.toEpochDay(),
                        start_time = task.startTimeMinutes?.toLong(),
                        id = task.id,
                    )
                    q.deleteTaskTags(task.id)
                    q.deleteTaskSubtasks(task.id)
                } else {
                    q.insertTask(
                        id = task.id,
                        title = task.title,
                        note = task.note,
                        list_id = task.listId,
                        due_date = task.dueDate?.toEpochDay(),
                        due_time = task.dueTimeMinutes?.toLong(),
                        priority = task.priority.toLong(),
                        repeat_rule = task.repeatRule,
                        done = 0L,
                        done_at = null,
                        created_at = task.createdAt,
                        sort_order = task.sortOrder.toLong(),
                        pinned = if (task.pinned) 1L else 0L,
                        reminder_offset = task.reminderOffsetMinutes?.toLong(),
                        course_id = task.courseId,
                        link_type = task.linkType,
                        parent_task_id = task.parentTaskId,
                        deleted_at = null,
                        abandoned = if (task.abandoned) 1L else 0L,
                        persistent_reminder = if (task.persistentReminder) 1L else 0L,
                        start_date = task.startDate?.toEpochDay(),
                        start_time = task.startTimeMinutes?.toLong(),
                    )
                }
                // 多提醒整表重写（0.4.0）：qd_task_reminder 为准，
                // reminder_offset 列已在上面同步写成第一条的镜像。
                q.deleteTaskReminders(task.id)
                task.reminderOffsets.distinct().sorted().forEach { offset ->
                    q.insertTaskReminder(newId(), task.id, offset.toLong())
                }
                task.tagIds.forEach { q.insertTaskTag(task.id, it) }
                subtaskTitles.forEachIndexed { index, title ->
                    q.insertSubtask(newId(), task.id, title, 0L, index.toLong())
                }
                // 课节关联整表重写（0.3.4）：只落与 course_id 一致的行；
                // course_id 为空（未关联/解绑）时只清不写，整课关联即空表。
                q.deleteTaskSessions(task.id)
                if (task.courseId != null) {
                    task.sessions.filter { it.courseId == task.courseId }.forEach { s ->
                        q.insertTaskSession(
                            task_id = task.id,
                            course_id = s.courseId,
                            week = s.week.toLong(),
                            day_of_week = s.dayOfWeek.toLong(),
                            start_section = s.startSection.toLong(),
                            end_section = s.endSection.toLong(),
                        )
                    }
                }
            }
        }
    }

    fun setTaskDone(task: QdTask, done: Boolean) {
        io {
            db.transaction {
                q.setTaskDone(
                    done = if (done) 1L else 0L,
                    done_at = if (done) System.currentTimeMillis() else null,
                    id = task.id,
                )
                // 重复任务完成 → 生成下一期（0.4.4 补完：此前规则只存不用）
                if (done) QdRepeat.spawnNextOccurrence(q, task.id)
            }
        }
    }

    /**
     * 删除 = 进垃圾桶（0.4.0 软删）：给整棵子树盖 deleted_at 时间戳，行与
     * 附件文件都保留，4 秒撤销与垃圾桶恢复都是清戳。彻底删除只在垃圾桶页
     * 走 [purgeTask]。方法名沿用旧签名（壳代码等旧调用点零改动）。
     */
    fun deleteTask(task: QdTask) {
        trashSubtree(listOf(task.id))
    }

    /** 把若干根任务连同其全部子孙一起软删（子树按当前全量快照现算）。 */
    fun trashSubtree(rootIds: Collection<String>) {
        if (rootIds.isEmpty()) return
        val all = _tasks.value + _trashedTasks.value
        val childrenMap = qdChildrenMap(all)
        val now = System.currentTimeMillis()
        val ids = rootIds.flatMap { rootId ->
            all.firstOrNull { it.id == rootId }
                ?.let { qdSubtreeParentFirst(childrenMap, it).map { t -> t.id } }
                ?: listOf(rootId)
        }.distinct()
        io {
            db.transaction { ids.forEach { q.setTaskDeletedAt(now, it) } }
        }
    }

    /** 左右滑「置顶」：只改 pinned 一列，不动其它字段。 */
    fun setTaskPinned(task: QdTask, pinned: Boolean) {
        io { q.setTaskPinned(if (pinned) 1L else 0L, task.id) }
    }

    /** 左右滑「移动到清单」。 */
    fun moveTaskToList(task: QdTask, listId: String) {
        io { q.setTaskList(listId, task.id) }
    }

    /** 左右滑「设置日期」：只改日期，保留时间。 */
    fun setTaskDueDate(task: QdTask, date: LocalDate?) {
        io { q.setTaskDueDate(date?.toEpochDay(), task.id) }
    }

    /**
     * 日期面板确认（0.4.0）：日期/时间/重复 + 多提醒整集一次写回。
     * selection.reminders 为 null 时只写单值镜像列、不动提醒集（旧口径兜底）。
     */
    fun applyDateSelection(task: QdTask, selection: QdDateSelection) {
        io {
            db.transaction {
                q.setTaskSchedule(
                    selection.date?.toEpochDay(),
                    selection.timeMinutes?.toLong(),
                    selection.reminderOffsetMinutes?.toLong(),
                    selection.repeatRule,
                    task.id,
                )
                // 时间段起点（0.5.1）：面板确认即以 selection 为准（无段 = 两列空）
                q.setTaskStart(
                    selection.startDate?.toEpochDay(),
                    selection.startTimeMinutes?.toLong(),
                    task.id,
                )
                if (selection.reminders != null) {
                    q.deleteTaskReminders(task.id)
                    selection.reminders.distinct().sorted().forEach { offset ->
                        q.insertTaskReminder(newId(), task.id, offset.toLong())
                    }
                }
                // 持续提醒（0.5.7 修订）：null = 本次不改（touched 纪律），
                // 不得因一次日期确认误翻任务的持续开关
                if (selection.persistentReminder != null) {
                    q.setTaskPersistentReminder(
                        if (selection.persistentReminder) 1L else 0L,
                        task.id,
                    )
                }
            }
        }
    }

    /** 日期面板确认：日期/时间/提醒偏移/重复一次写回（0.1.6）。 */
    fun setTaskSchedule(
        task: QdTask,
        date: LocalDate?,
        timeMinutes: Int?,
        reminderOffsetMinutes: Int?,
        repeatRule: String,
    ) {
        io {
            q.setTaskSchedule(
                date?.toEpochDay(),
                timeMinutes?.toLong(),
                reminderOffsetMinutes?.toLong(),
                repeatRule,
                task.id,
            )
        }
    }

    /** 把一个任务连同标签/检查事项/课节关联整行插回（id 不变）。须在事务内调用。 */
    private fun insertFullTask(task: QdTask) {
        q.insertTask(
            id = task.id,
            title = task.title,
            note = task.note,
            list_id = task.listId,
            due_date = task.dueDate?.toEpochDay(),
            due_time = task.dueTimeMinutes?.toLong(),
            priority = task.priority.toLong(),
            repeat_rule = task.repeatRule,
            done = if (task.done) 1L else 0L,
            done_at = if (task.done) System.currentTimeMillis() else null,
            created_at = task.createdAt,
            sort_order = task.sortOrder.toLong(),
            pinned = if (task.pinned) 1L else 0L,
            reminder_offset = task.reminderOffsetMinutes?.toLong(),
            course_id = task.courseId,
            link_type = task.linkType,
            parent_task_id = task.parentTaskId,
            deleted_at = task.deletedAt,
            abandoned = if (task.abandoned) 1L else 0L,
            persistent_reminder = if (task.persistentReminder) 1L else 0L,
            start_date = task.startDate?.toEpochDay(),
            start_time = task.startTimeMinutes?.toLong(),
        )
        task.reminderOffsets.distinct().sorted().forEach { offset ->
            q.insertTaskReminder(newId(), task.id, offset.toLong())
        }
        task.attachments.forEach { att ->
            q.insertAttachment(
                att.id, att.taskId, att.kind, att.relPath, att.displayName,
                att.mime, att.sizeBytes, att.durationMs, att.createdAt,
            )
        }
        task.tagIds.forEach { q.insertTaskTag(task.id, it) }
        task.subtasks.forEachIndexed { index, sub ->
            q.insertSubtask(sub.id, task.id, sub.title, if (sub.done) 1L else 0L, index.toLong())
        }
        if (task.courseId != null) {
            task.sessions.filter { it.courseId == task.courseId }.forEach { s ->
                q.insertTaskSession(
                    task_id = task.id,
                    course_id = s.courseId,
                    week = s.week.toLong(),
                    day_of_week = s.dayOfWeek.toLong(),
                    start_section = s.startSection.toLong(),
                    end_section = s.endSection.toLong(),
                )
            }
        }
    }

    /** 删除撤销：把删掉的任务连同标签/检查事项按原样插回（id 不变）。 */
    fun restoreTask(task: QdTask) {
        restoreTasks(listOf(task))
    }

    /**
     * 子树撤销 / 垃圾桶恢复（0.4.0 改语义）：删除已改软删，行还在库里，
     * 恢复 = 清 deleted_at 时间戳（整棵子树一起清）；万一行已不在
     * （极端情况，如恢复跨越了彻底删除），退回整行插回的老路兜底。
     * 入参仍按「父先于子」传入，插回分支的外键顺序靠它成立。
     */
    fun restoreTasks(tasksParentFirst: List<QdTask>) {
        if (tasksParentFirst.isEmpty()) return
        io {
            db.transaction {
                val existing = q.selectAllTasks().executeAsList().map { it.id }.toSet()
                tasksParentFirst.forEach { task ->
                    if (task.id in existing) {
                        q.setTaskDeletedAt(null, task.id)
                    } else {
                        insertFullTask(task.copy(deletedAt = null))
                    }
                }
            }
        }
    }

    /**
     * 彻底删除（0.4.0，仅垃圾桶页）：硬删整棵子树——根行 DELETE 后子孙与
     * 标签/检查事项/课节/提醒/附件行全走外键 CASCADE；附件文件在同一动作
     * 里按快照路径删掉（先收集路径再删行，避免行没了找不到文件）。
     */
    fun purgeTask(root: QdTask) {
        val all = _tasks.value + _trashedTasks.value
        val childrenMap = qdChildrenMap(all)
        val subtree = all.firstOrNull { it.id == root.id }
            ?.let { qdSubtreeParentFirst(childrenMap, it) }
            ?: listOf(root)
        val files = subtree.flatMap { it.attachments }.map { it.relPath }
        io {
            db.transaction { q.deleteTask(root.id) }
            files.forEach { rel -> runCatching { java.io.File(appContext.filesDir, rel).delete() } }
            // 子树根目录若已空顺手清掉（目录里可能还有编辑取消留下的孤儿文件，不强删非空目录）
            runCatching { java.io.File(appContext.filesDir, "attachments/${root.id}").delete() }
        }
    }

    /** 清空垃圾桶（0.4.0）：当前全部软删任务逐棵彻底删除。 */
    fun purgeAllTrashed() {
        _trashedTasks.value
            .filter { it.parentTaskId == null || _trashedTasks.value.none { t -> t.id == it.parentTaskId } }
            .forEach { purgeTask(it) }
    }

    /** 垃圾桶自动清理（0.4.0）：软删超过 30 天的整棵彻底删除，打开垃圾桶时顺带跑。 */
    fun purgeExpiredTrash() {
        val threshold = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        _trashedTasks.value
            .filter { (it.deletedAt ?: Long.MAX_VALUE) < threshold }
            .filter { it.parentTaskId == null || _trashedTasks.value.none { t -> t.id == it.parentTaskId } }
            .forEach { purgeTask(it) }
    }

    /** 已放弃 / 恢复（0.4.0）：只改 abandoned 一列。 */
    fun setTaskAbandoned(task: QdTask, abandoned: Boolean) {
        io { q.setTaskAbandoned(if (abandoned) 1L else 0L, task.id) }
    }

    /**
     * 拖动落位提交（0.3.6）：一次拖动最多改三件事——被拖任务的父级
     * （parent_task_id，拖成子任务/拖回顶级/同级排序时父级不变也照写同值）、
     * 归属清单（拖成子任务时跟随父任务清单）、新兄弟组的组内序（sort_order
     * 按 [orderedSiblingIds] 重写）。与 reorderTasks 同款乐观更新：先同步改
     * _tasks（父级/清单/组内序），再异步落库同批生效，松手帧不重播动画。
     * 快照之外的任务（旧兄弟组）不改 sort_order：显示按 sort_order 排序，
     * 缺号自动收拢，不必整组重写。
     */
    fun moveTaskInHierarchy(
        taskId: String,
        newParentId: String?,
        newListId: String?,
        orderedSiblingIds: List<String>,
    ) {
        val indexById = orderedSiblingIds.withIndex().associate { (index, id) -> id to index }
        _tasks.value = _tasks.value.map { task ->
            var result = task
            val newOrder = indexById[task.id]
            if (newOrder != null && newOrder != task.sortOrder) {
                result = result.copy(sortOrder = newOrder)
            }
            if (task.id == taskId) {
                result = result.copy(
                    parentTaskId = newParentId,
                    listId = newListId ?: task.listId,
                )
            }
            result
        }
        io {
            db.transaction {
                q.setTaskParent(newParentId, taskId)
                if (newListId != null) q.setTaskList(newListId, taskId)
                orderedSiblingIds.forEachIndexed { index, id ->
                    q.setTaskSortOrder(index.toLong(), id)
                }
            }
        }
    }

    // ── 批量编辑（0.3.6）：事务内逐条写，任一失败整批回滚 ──────

    /** 批量改日期：日期/时间/提醒/重复一次写回（与单任务日期面板同口径）。 */
    fun batchSetSchedule(ids: Collection<String>, selection: QdDateSelection) {
        if (ids.isEmpty()) return
        io {
            // 提醒集没被面板碰过（reminders == null）时镜像列也要保留各任务
            // 原值——从当前快照取，不能用 selection 的单值（那是面板初值）
            val mirrorById = if (selection.reminders == null) {
                (_tasks.value + _trashedTasks.value).associate { it.id to it.reminderOffsetMinutes }
            } else {
                emptyMap()
            }
            db.transaction {
                ids.forEach { id ->
                    q.setTaskSchedule(
                        selection.date?.toEpochDay(),
                        selection.timeMinutes?.toLong(),
                        if (selection.reminders != null) {
                            selection.reminders.firstOrNull()?.toLong()
                        } else {
                            mirrorById[id]?.toLong()
                        },
                        selection.repeatRule,
                        id,
                    )
                    // 多提醒（0.4.0）：面板给了提醒列表就整表替换
                    if (selection.reminders != null) {
                        q.deleteTaskReminders(id)
                        selection.reminders.distinct().sorted().forEach { offset ->
                            q.insertTaskReminder(newId(), id, offset.toLong())
                        }
                    }
                    // 持续提醒（0.5.7 修订）：面板没碰过开关（null）就
                    // 不动各任务原值，碰过则整批以面板值为准
                    if (selection.persistentReminder != null) {
                        q.setTaskPersistentReminder(
                            if (selection.persistentReminder) 1L else 0L,
                            id,
                        )
                    }
                }
            }
        }
    }

    fun batchMoveToList(ids: Collection<String>, listId: String) {
        if (ids.isEmpty()) return
        io {
            db.transaction { ids.forEach { q.setTaskList(listId, it) } }
        }
    }

    fun batchSetPriority(ids: Collection<String>, priority: Int) {
        if (ids.isEmpty()) return
        io {
            db.transaction { ids.forEach { q.setTaskPriority(priority.toLong(), it) } }
        }
    }

    fun batchSetDone(ids: Collection<String>, done: Boolean) {
        if (ids.isEmpty()) return
        io {
            db.transaction {
                ids.forEach { id ->
                    q.setTaskDone(
                        done = if (done) 1L else 0L,
                        done_at = if (done) System.currentTimeMillis() else null,
                        id = id,
                    )
                }
                // 批量完成同样推进重复任务（0.4.4，与单个完成同口径）
                if (done) ids.forEach { id -> QdRepeat.spawnNextOccurrence(q, id) }
            }
        }
    }

    /** 批量删除（0.4.0 改软删）：给定 id 连同各自子树一起进垃圾桶，撤销靠 UI 侧子树快照清戳恢复。 */
    fun batchDelete(ids: Collection<String>) {
        trashSubtree(ids)
    }

    /**
     * 长按拖动排序落位：把组内新顺序写回 sort_order（组内序号，跨组互不干扰）。
     * 0.1.10：先同步乐观更新内存里的 _tasks（sortOrder 按新序重写），再异步落库。
     * 原先只有 io{} 异步一条路：新顺序要等 IO 写库 + refresh 回主线程才进组合，
     * 比手势侧 session.reset() 晚好几帧——松手瞬间列表还是旧序（兄弟行先动画
     * 归位、被拖行回到原位），数据到达后 animateItem 又把交换重放一遍。乐观更新
     * 让新顺序与 reset 落进同一快照批次、同一帧生效，提交才无缝；refresh 回来
     * 的数据与乐观值一致，不再有二次变化。
     */
    fun reorderTasks(orderedIds: List<String>) {
        val indexById = orderedIds.withIndex().associate { (index, id) -> id to index }
        _tasks.value = _tasks.value.map { task ->
            val newOrder = indexById[task.id]
            if (newOrder != null && newOrder != task.sortOrder) task.copy(sortOrder = newOrder) else task
        }
        io {
            db.transaction {
                orderedIds.forEachIndexed { index, id ->
                    q.setTaskSortOrder(index.toLong(), id)
                }
            }
        }
    }

    fun setSubtaskDone(subtask: QdSubtask, done: Boolean) {
        io { q.setSubtaskDone(if (done) 1L else 0L, subtask.id) }
    }

    /**
     * 删课解绑：把引用该课程的任务 course_id 置空，任务本身保留（0.2.0）；
     * 0.3.4 起同事务一并清掉该课的课节关联行，只解绑不删任务的口径不变。
     */
    fun unlinkCourse(courseId: String) {
        io {
            db.transaction {
                q.clearTaskCourse(courseId)
                q.deleteTaskSessionsByCourse(courseId)
            }
        }
    }

    // ── 清单 / 标签 ─────────────────────────────────────────

    fun addList(name: String, color: Int) {
        io {
            q.insertList(newId(), name, color.toLong(), _lists.value.size.toLong(), System.currentTimeMillis())
        }
    }

    fun deleteList(list: QdList) {
        io { q.deleteList(list.id) }
    }

    /** 清单管理页改名/改颜色/改所属文件夹（0.3.2；0.3.6 加 folder_id）。 */
    fun updateList(list: QdList) {
        io {
            q.updateList(
                name = list.name,
                color = list.color.toLong(),
                sort_order = list.sortOrder.toLong(),
                folder_id = list.folderId,
                icon = list.icon,
                bg_color = list.bgColor?.toLong(),
                id = list.id,
            )
        }
    }

    // ── 文件夹（0.3.6）：只做「文件夹 → 清单」两级 ────────────

    fun addFolder(name: String) {
        io {
            q.insertFolder(newId(), name, _folders.value.size.toLong(), System.currentTimeMillis())
        }
    }

    fun renameFolder(folder: QdFolder, newName: String) {
        io { q.updateFolder(newName, folder.id) }
    }

    /**
     * 删除文件夹：其下清单全部回未归类（folder_id 置空），清单与任务一条
     * 不删（用户定稿口径）；外键 ON DELETE SET NULL 只作兜底，显式清理在
     * 同一事务内先行。
     */
    fun deleteFolder(folder: QdFolder) {
        io {
            db.transaction {
                q.clearListFolder(folder.id)
                q.deleteFolder(folder.id)
            }
        }
        // 内存里的清单 folderId 同步清掉，避免 refresh 回来前分组还挂着旧文件夹
        _lists.value = _lists.value.map {
            if (it.folderId == folder.id) it.copy(folderId = null) else it
        }
    }

    /** 文件夹排序（管理页编辑面板上移/下移）：乐观更新 + 落库，与 reorderLists 同款。 */
    fun reorderFolders(orderedIds: List<String>) {
        val indexById = orderedIds.withIndex().associate { (index, id) -> id to index }
        _folders.value = _folders.value.map { folder ->
            val newOrder = indexById[folder.id]
            if (newOrder != null && newOrder != folder.sortOrder) folder.copy(sortOrder = newOrder) else folder
        }.sortedBy { it.sortOrder }
        io {
            db.transaction {
                orderedIds.forEachIndexed { index, id ->
                    q.setFolderSortOrder(index.toLong(), id)
                }
            }
        }
    }

    /**
     * 清单管理页拖动排序落位（0.3.2）：与 reorderTasks 同款——先同步乐观更新
     * 内存里的 _lists（sortOrder 按新序重写），再异步落库，避免松手后列表
     * 等 IO 回来才变序、出现二次跳动。
     */
    fun reorderLists(orderedIds: List<String>) {
        val indexById = orderedIds.withIndex().associate { (index, id) -> id to index }
        _lists.value = _lists.value.map { list ->
            val newOrder = indexById[list.id]
            if (newOrder != null && newOrder != list.sortOrder) list.copy(sortOrder = newOrder) else list
        }.sortedBy { it.sortOrder }
        io {
            db.transaction {
                orderedIds.forEachIndexed { index, id ->
                    q.setListSortOrder(index.toLong(), id)
                }
            }
        }
    }

    fun addTag(name: String, color: Int) {
        io { q.insertTag(newId(), name, color.toLong(), System.currentTimeMillis()) }
    }

    /**
     * 编辑页就地新建标签（0.3.2）：id 与颜色在调用瞬间就定下来并同步返回，
     * 调用方可以立刻把它渲染出来并选中；落库走既有 io 通道，refresh 回来后
     * 与 _tags 里的正式记录合流（同 id，不会重复）。颜色按现有标签数在
     * 粉彩色板里轮转，省去让用户在编辑页里再挑一遍颜色。
     */
    fun createTag(name: String): QdTag {
        val tag = QdTag(
            id = newId(),
            name = name,
            color = QdPalette.colors[_tags.value.size % QdPalette.colors.size],
        )
        io { q.insertTag(tag.id, tag.name, tag.color.toLong(), System.currentTimeMillis()) }
        return tag
    }

    /** 标签改名（0.3.2.2）：只改 qd_tag 本行，任务关联按 id 不受影响。 */
    fun renameTag(tag: QdTag, newName: String) {
        io { q.updateTag(newName, tag.id) }
    }

    /**
     * 删除标签（0.3.2.2）：只删标签本身与它在 qd_task_tag 里的关联行，
     * 任务一条不动。关联清理显式先行（deleteTaskTagsByTag），不单靠外键
     * CASCADE——同事务里再删标签行，清得干净。
     */
    fun deleteTag(tag: QdTag) {
        io {
            db.transaction {
                q.deleteTaskTagsByTag(tag.id)
                q.deleteTag(tag.id)
            }
        }
    }

    // ── 附件（0.4.0）────────────────────────────────────────

    /**
     * 保存时同步某任务的附件集：编辑页在本地列表里增删（文件在增时已拷进
     * 私有目录），保存才落库——库里有、[desired] 里没有的行删掉并删文件；
     * [desired] 里有、库里没有的行插入。取消保存则一行不落，文件留作孤儿
     * 由下次启动的 [cleanupOrphanAttachmentFiles] 清理。
     */
    fun syncAttachments(taskId: String, desired: List<QdAttachment>) {
        io {
            val existing = q.selectAllAttachments().executeAsList()
                .filter { it.task_id == taskId }
            val desiredIds = desired.map { it.id }.toSet()
            val removedFiles = existing.filter { it.id !in desiredIds }.map { it.rel_path }
            db.transaction {
                existing.filter { it.id !in desiredIds }.forEach { q.deleteAttachment(it.id) }
                val existingIds = existing.map { it.id }.toSet()
                desired.filter { it.id !in existingIds }.forEach { att ->
                    q.insertAttachment(
                        att.id, taskId, att.kind, att.relPath, att.displayName,
                        att.mime, att.sizeBytes, att.durationMs, att.createdAt,
                    )
                }
            }
            removedFiles.forEach { rel ->
                runCatching { java.io.File(appContext.filesDir, rel).delete() }
            }
        }
    }

    /**
     * 孤儿附件文件清理：files/attachments/ 下未被任何 qd_attachment 行引用的
     * 文件删除。须在 IO 线程调用。返回（删掉的文件数，回收字节数）——0.5.8 起
     * 数据管理页手动触发后要向用户报数；启动时的自动清理不关心返回值。
     */
    private fun cleanupOrphanAttachmentFiles(): Pair<Int, Long> {
        var count = 0
        var bytes = 0L
        runCatching {
            val referenced = q.selectAllAttachments().executeAsList()
                .map { it.rel_path }.toSet()
            val root = java.io.File(appContext.filesDir, "attachments")
            root.listFiles()?.forEach { taskDir ->
                if (taskDir.isDirectory) {
                    taskDir.listFiles()?.forEach { file ->
                        val rel = "attachments/${taskDir.name}/${file.name}"
                        if (rel !in referenced) {
                            val size = file.length()
                            if (file.delete()) {
                                count++
                                bytes += size
                            }
                        }
                    }
                    if (taskDir.listFiles()?.isEmpty() == true) taskDir.delete()
                }
            }
        }
        return count to bytes
    }

    /** 数据管理页手动清理孤儿附件（0.5.8）：IO 线程执行，结果回主线程回调。 */
    fun cleanupOrphanAttachmentsNow(onDone: (count: Int, bytes: Long) -> Unit) {
        scope.launch {
            val result = withContext(Dispatchers.IO) { cleanupOrphanAttachmentFiles() }
            onDone(result.first, result.second)
        }
    }

    /** 附件聚合（个数，总字节）：数据管理页概览用。须在 IO 线程调用。 */
    fun attachmentTotalsBlocking(): Pair<Long, Long> {
        val row = q.attachmentTotals().executeAsOne()
        return row.cnt to row.total_bytes
    }

    // ── 习惯（0.4.0）────────────────────────────────────────

    fun addHabit(name: String, color: Int, targetPerWeek: Int) {
        io {
            q.insertHabit(newId(), name, color.toLong(), targetPerWeek.toLong(), _habits.value.size.toLong(), System.currentTimeMillis())
        }
    }

    fun updateHabit(habit: QdHabit) {
        io { q.updateHabit(habit.name, habit.color.toLong(), habit.targetPerWeek.toLong(), habit.id) }
    }

    fun deleteHabit(habit: QdHabit) {
        io { q.deleteHabit(habit.id) }
    }

    fun setHabitCheckin(habitId: String, epochDay: Long, checked: Boolean) {
        io {
            if (checked) q.insertHabitCheckin(habitId, epochDay)
            else q.deleteHabitCheckin(habitId, epochDay)
        }
    }

    // ── 倒数纪念日（0.4.0）──────────────────────────────────

    fun addCountdown(name: String, date: LocalDate, yearly: Boolean) {
        io {
            q.insertCountdown(newId(), name, date.toEpochDay(), if (yearly) 1L else 0L, _countdowns.value.size.toLong(), System.currentTimeMillis())
        }
    }

    fun updateCountdown(countdown: QdCountdown) {
        io {
            q.updateCountdown(countdown.name, countdown.targetDate.toEpochDay(), if (countdown.yearly) 1L else 0L, countdown.id)
        }
    }

    fun deleteCountdown(countdown: QdCountdown) {
        io { q.deleteCountdown(countdown.id) }
    }

    /**
     * 为一门考试生成复习任务（0.8.x 派活清单 §四 第 9 条）。
     *
     * - **默认提前 7 天开始**：`dueDate = 考试日期 - 7 天`；
     * - **标题带课程名**：`复习 <课程名>`；
     * - 落到收集箱（清单首项），**不关联课程**（避免与课表联动误占格）；
     * - 复习任务和考试条目互不影响：完成复习任务不动考试，删考试不删任务。
     *
     * @return 新建的任务 id
     */
    fun addExamReviewTask(exam: QdExam, daysBefore: Long = 7): String {
        val id = newId()
        val listId = _lists.value.firstOrNull()?.id ?: return id
        val due = exam.date.minusDays(daysBefore)
        val task = QdTask(
            id = id,
            title = "复习 ${exam.course}",
            note = buildString {
                append("考试：${exam.date}")
                if (exam.startTime.isNotBlank()) {
                    append(" ")
                    append(exam.startTime)
                    if (exam.endTime.isNotBlank()) append("-").append(exam.endTime)
                }
                if (exam.location.isNotBlank()) append("\n地点：").append(exam.location)
                if (exam.seat.isNotBlank()) append("  座位：").append(exam.seat)
            },
            listId = listId,
            dueDate = due,
            dueTimeMinutes = 9 * 60,
            priority = 2,
            repeatRule = "",
            done = false,
            createdAt = System.currentTimeMillis(),
            sortOrder = 0,
        )
        saveTask(task, emptyList())
        return id
    }

    // ── 考试（0.8.x 派活清单 §四）────────────────────────────

    /**
     * 新增考试。
     *
     * @param source [QdExamSource] 之一；教务同步传入时按「课程+日期」查重（见 [findExam]）
     */
    fun addExam(
        course: String,
        date: LocalDate,
        startTime: String = "",
        endTime: String = "",
        location: String = "",
        seat: String = "",
        note: String = "",
        source: String = QdExamSource.MANUAL,
        importSchedule: Boolean = false,
    ): String {
        val id = newId()
        val now = System.currentTimeMillis()
        io {
            q.insertExam(
                id, course, date.toEpochDay(), startTime, endTime, location, seat, note,
                source, if (importSchedule) 1L else 0L, now, now,
            )
        }
        return id
    }

    /** 同课程同日期是否已有考试（教务同步去重 / AI 导入防重复用）。 */
    fun findExam(course: String, date: LocalDate): QdExam? =
        _exams.value.firstOrNull { it.course == course.trim() && it.date == date }

    fun updateExam(exam: QdExam) {
        io {
            q.updateExam(
                exam.course, exam.date.toEpochDay(), exam.startTime, exam.endTime,
                exam.location, exam.seat, exam.note, System.currentTimeMillis(), exam.id,
            )
            _exams.value = loadAll().exams
        }
    }

    fun deleteExam(exam: QdExam) {
        io { q.deleteExam(exam.id) }
    }

    /** 课表占格开关（每门考试一个）。 */
    fun setExamImportSchedule(exam: QdExam, on: Boolean) {
        io {
            q.setExamImportSchedule(if (on) 1L else 0L, System.currentTimeMillis(), exam.id)
        }
    }

    // ── 任务模板（0.4.0）────────────────────────────────────

    /** 存为模板：把任务的结构（标题/备注/优先级/标签/检查事项）快照成模板。 */
    fun addTemplate(name: String, source: QdTask, subtaskTitles: List<String>) {
        io {
            q.insertTemplate(
                newId(), name, source.title, source.note, source.priority.toLong(),
                source.tagIds.joinToString(","),
                subtaskTitles.joinToString("\n"),
                System.currentTimeMillis(),
            )
        }
    }

    fun deleteTemplate(template: QdTemplate) {
        io { q.deleteTemplate(template.id) }
    }

    /**
     * 从模板新建任务：落到 [listId] 清单、无日期、未完成；标签只保留仍存在的。
     * 返回新任务（调用方拿去打开编辑器继续补日期等）。
     */
    fun createTaskFromTemplate(template: QdTemplate, listId: String): QdTask {
        val validTagIds = template.tagIds.filter { id -> _tags.value.any { it.id == id } }
        val task = QdTask(
            id = newId(),
            title = template.title,
            note = template.note,
            listId = listId,
            dueDate = null,
            dueTimeMinutes = null,
            priority = template.priority,
            repeatRule = "",
            done = false,
            createdAt = System.currentTimeMillis(),
            tagIds = validTagIds.toSet(),
        )
        saveTask(task, template.subtaskTitles)
        return task
    }

    // ── 专注记录（0.4.0）────────────────────────────────────

    fun recordFocusSession(taskId: String?, startedAt: Long, durationSeconds: Int) {
        io { q.insertFocusSession(newId(), taskId, startedAt, durationSeconds.toLong()) }
    }

    // ── 示例数据（仅空库首启） ──────────────────────────────

    private fun seed() {
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        val inboxId = newId()
        val workId = newId()
        val lifeId = newId()
        db.transaction {
            q.insertList(inboxId, "收集箱", QdPalette.colors[8].toLong(), 0L, now)
            q.insertList(workId, "工作", QdPalette.colors[5].toLong(), 1L, now)
            q.insertList(lifeId, "生活", QdPalette.colors[3].toLong(), 2L, now)

            val daigou = newId()
            val kuaidi = newId()
            val jd = newId()
            q.insertTag(daigou, "代购", QdPalette.colors[7].toLong(), now)
            q.insertTag(kuaidi, "快递", QdPalette.colors[1].toLong(), now)
            q.insertTag(jd, "京东", QdPalette.colors[0].toLong(), now)

            fun task(
                title: String,
                listId: String,
                date: LocalDate?,
                time: Int?,
                priority: Int,
                note: String = "",
                repeat: String = "",
                done: Boolean = false,
                tags: List<String> = emptyList(),
                subs: List<String> = emptyList(),
            ) {
                val id = newId()
                q.insertTask(
                    id = id, title = title, note = note, list_id = listId,
                    due_date = date?.toEpochDay(), due_time = time?.toLong(),
                    priority = priority.toLong(), repeat_rule = repeat,
                    done = if (done) 1L else 0L,
                    done_at = if (done) now else null,
                    created_at = now, sort_order = 0L, pinned = 0L,
                    reminder_offset = null, course_id = null, link_type = null,
                    parent_task_id = null, deleted_at = null, abandoned = 0L,
                    persistent_reminder = 0L, start_date = null, start_time = null,
                )
                tags.forEach { q.insertTaskTag(id, it) }
                subs.forEachIndexed { i, s -> q.insertSubtask(newId(), id, s, 0L, i.toLong()) }
            }

            task("回复客户邮件，确认下周演示时间", workId, today, 10 * 60, 3, note = "演示材料在共享盘里")
            task("取快递：京东的耳机到了", lifeId, today, 18 * 60 + 30, 1, tags = listOf(kuaidi, jd))
            task("整理本周会议纪要", workId, today, null, 2, done = true)
            task("帮朋友代购的护手霜下单", lifeId, today.plusDays(1), null, 1, tags = listOf(daigou),
                subs = listOf("确认规格和数量", "下单并截图小票", "约取件时间"))
            task("提交季度总结初稿", workId, today.plusDays(1), 17 * 60, 3)
            task("健身房练腿 + 拉伸", lifeId, today.plusDays(2), 19 * 60, 0, repeat = "weekly")
            task("给花浇水", lifeId, null, null, 0, repeat = "daily")
            task("想想要不要换手机壳", inboxId, null, null, 0)
        }
    }

    companion object {
        fun newId(): String = UUID.randomUUID().toString()
    }
}
