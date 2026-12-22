package com.haooz.chedule.qingdan

import android.content.Context
import com.haooz.chedule.data.backup.BackupPayload
import com.haooz.chedule.data.backup.encodeBackupJson
import com.haooz.chedule.data.backup.encodeExamsJson
import com.haooz.chedule.data.backup.parseBackupPayload
import com.haooz.chedule.data.repo.CourseRepository
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.chedule.data.storage.SqliteStorage
import com.haooz.chedule.reminder.CourseReminderHelper
import com.haooz.chedule.ui.activities.BackupCenterPrefs
import com.haooz.chedule.ui.utils.AndroidBackupFileController
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject

/**
 * 统一全量备份 v2（0.5.8，规格见 research_notes/qingdan-backend-backup-
 * v058-spec.md）：一个 zip 装下「有事」的全部数据——清单 qd_* + 课表
 * （原版全量序列化）+ 设置白名单 + 附件原文件。
 *
 * 包结构：
 * - `manifest.json`：元信息 + 各表计数（pretty）。导入预览只读它。
 * - `backup.json`：恢复数据（2 空格缩进；每个 epoch 时间字段旁双写
 *   `*Text` 人读字段，恢复只认数字、忽略 Text）。顶层信封
 *   `{format, formatVersion, app, appVersion, exportedAt(+Text),
 *   qingdan, schedule, settings}`；`qingdan` 段与 v1 顶层同形状（导入
 *   与 v1 共用 [QingdanBackup.applyQingdanSection]），v2 另补 v1 丢
 *   的 createdAt（folder/list/tag/habit/countdown）与 task.doneAt。
 * - `备份说明.md`：人读总览（任务按清单分组带勾选/日期/备注全文、
 *   习惯、倒数日、课表按星期铺开），脱离 App 也能看。
 * - `attachments/<taskId>/<文件>`：附件原文件（路径规则与 v1 一致）。
 *
 * ⚠️ 设置白名单（正表，不是黑名单）：导出代码只遍历
 * [settingsNamespaces] 拼出的命名空间清单——`app_preferences`、
 * `app_theme_prefs`、`holiday_settings` 与按课表名派生的
 * `holiday_settings_<hex>` 分区。**`webdav_config`（含 WebDAV 密码）
 * 与 `edu_import_prefs`（教务账号类信息）不在清单里、代码从不打开
 * 这两个命名空间，凭据在结构上进不了包**；运行时/缓存类命名空间
 * （countdown_state/stats_prefs/course_reminder_prefs/weather_prefs/
 * course_schedule_prefs/backup_center/update_settings/ios_smoke_test）
 * 同样不在清单内。
 */
object QingdanBackupV2 {

    const val FORMAT = "youshi-backup"
    const val FORMAT_VERSION = 2
    const val APP_VERSION = "0.5.8"
    const val MANUAL_PREFIX = "youshi-backup-"
    const val AUTO_PREFIX = "youshi-autobackup-"
    const val SNAPSHOT_PREFIX = "youshi-snapshot-"
    private const val README_NAME = "备份说明.md"

    private val dateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val dateTimeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val dateTimeSecFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val fileStampFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")

    /** 备份文件名：`<前缀>yyyyMMdd-HHmm.zip`（含时分，同日多次不撞名）。 */
    fun stampFileName(prefix: String, now: LocalDateTime = LocalDateTime.now()): String =
        prefix + now.format(fileStampFmt) + ".zip"

    private fun epochDayText(day: Long): String = LocalDate.ofEpochDay(day).format(dateFmt)

    private fun epochMsText(ms: Long): String =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault()).format(dateTimeFmt)

    private fun epochMsSecText(ms: Long): String =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault()).format(dateTimeSecFmt)

    private fun minutesText(minutes: Long): String =
        "%02d:%02d".format(minutes / 60, minutes % 60)

    // ── 计数与预览模型 ─────────────────────────────────────

    data class Counts(
        val tasks: Int = 0,
        val tasksDone: Int = 0,
        val tasksTrashed: Int = 0,
        val lists: Int = 0,
        val tags: Int = 0,
        val habits: Int = 0,
        val checkins: Int = 0,
        val countdowns: Int = 0,
        val templates: Int = 0,
        val exams: Int = 0,
        val focusSessions: Int = 0,
        val attachments: Int = 0,
        val attachmentBytes: Long = 0,
        val schedules: Int = 0,
        val courses: Int = 0,
    )

    data class PreviewData(
        val isV2: Boolean,
        val exportedAt: Long,
        val exportedAtText: String,
        val appVersion: String?,
        val counts: Counts,
        val includesSchedule: Boolean,
        val includesSettings: Boolean,
        val snapshotSource: String?,
    )

    sealed class InspectResult {
        data class Ok(val preview: PreviewData) : InspectResult()
        data class Invalid(val reason: String) : InspectResult()
    }

    sealed class ImportOutcome {
        data object Success : ImportOutcome()
        data class Failure(val stage: String, val message: String) : ImportOutcome()
    }

    /** 组装产物：zip 字节 + manifest 原文（「最近备份」摘要复用）。 */
    class BuiltPackage(val bytes: ByteArray, val manifestJson: String)

    // ── 设置白名单 ─────────────────────────────────────────

    private const val HEX_DIGITS = "0123456789abcdef"

    /** 与 HolidayManager.hexOf 逐字同算法（UTF-8 字节 → 小写十六进制）。 */
    private fun hexOf(value: String): String = buildString(value.length * 2) {
        for (byte in value.toByteArray(Charsets.UTF_8)) {
            val v = byte.toInt() and 0xFF
            append(HEX_DIGITS[v ushr 4])
            append(HEX_DIGITS[v and 0x0F])
        }
    }

    /**
     * 进包的设置命名空间（正表）：3 个基础命名空间 + 按当前课表名派生
     * 的节假日分区。凭据类命名空间（webdav_config / edu_import_prefs）
     * 永不出现在表里——导出与恢复都只按这张表行事。
     */
    private fun settingsNamespaces(): List<String> {
        val names = mutableListOf("app_preferences", "app_theme_prefs", "holiday_settings")
        runCatching { CourseRepository().getScheduleNames() }.getOrDefault(emptyList())
            .forEach { names += "holiday_settings_" + hexOf(it) }
        return names
    }

    /** 设置段导出：`{ns: {key: {"t": 类型标, "v": 值}}}`，类型标沿 pref 表口径（s/i/l/f/b/ss）。 */
    private fun buildSettingsSection(): JSONObject {
        val section = JSONObject()
        for (ns in settingsNamespaces()) {
            val all = runCatching { AppStorage.store(ns).all() }.getOrNull() ?: continue
            if (all.isEmpty()) continue
            val nsObj = JSONObject()
            for ((key, value) in all) {
                val entry = JSONObject()
                when (value) {
                    is String -> {
                        entry.put("t", "s"); entry.put("v", value)
                    }
                    is Int -> {
                        entry.put("t", "i"); entry.put("v", value)
                    }
                    is Long -> {
                        entry.put("t", "l"); entry.put("v", value)
                    }
                    is Float -> {
                        entry.put("t", "f"); entry.put("v", value.toDouble())
                    }
                    is Boolean -> {
                        entry.put("t", "b"); entry.put("v", value)
                    }
                    is Set<*> -> {
                        entry.put("t", "ss")
                        entry.put("v", JSONArray(value.map { it.toString() }))
                    }
                    else -> continue
                }
                nsObj.put(key, entry)
            }
            if (nsObj.length() > 0) section.put(ns, nsObj)
        }
        return section
    }

    /** 设置段恢复：按白名单交集逐命名空间整替（包里没有的命名空间不动）。 */
    private fun applySettingsSection(section: JSONObject): Boolean = runCatching {
        val allowed = settingsNamespaces().toSet()
        val keys = section.keys()
        while (keys.hasNext()) {
            val ns = keys.next()
            // 双保险：恢复也只认白名单——被篡改的包塞了 webdav_config
            // 段也写不进来（白名单在导出/恢复两侧都成立）
            if (ns !in allowed) continue
            val nsObj = section.getJSONObject(ns)
            AppStorage.store(ns).edit {
                clear()
                val inner = nsObj.keys()
                while (inner.hasNext()) {
                    val key = inner.next()
                    val entry = nsObj.getJSONObject(key)
                    when (entry.optString("t")) {
                        "s" -> putString(key, entry.optString("v"))
                        "i" -> putInt(key, entry.optInt("v"))
                        "l" -> putLong(key, entry.optLong("v"))
                        "f" -> putFloat(key, entry.optDouble("v").toFloat())
                        "b" -> putBoolean(key, entry.optBoolean("v"))
                        "ss" -> {
                            val arr = entry.optJSONArray("v")
                            val set = mutableSetOf<String>()
                            if (arr != null) {
                                for (i in 0 until arr.length()) set += arr.getString(i)
                            }
                            putStringSet(key, set)
                        }
                    }
                }
            }
        }
        true
    }.getOrDefault(false)

    // ── qingdan 段组装（原始行，带 createdAt/doneAt 与时间双写）──

    private data class AttModel(val displayName: String, val kind: String, val durationMs: Long?)

    private data class TaskModel(
        val title: String,
        val note: String,
        val listId: String,
        val done: Boolean,
        val pinned: Boolean,
        val priority: Long,
        val dueDate: Long?,
        val dueTime: Long?,
        val deletedAt: Long?,
        val sortOrder: Long,
        val createdAt: Long,
        val tagNames: List<String>,
        val subtasks: List<Pair<String, Boolean>>,
        val attachments: List<AttModel>,
    )

    private data class HabitModel(
        val name: String,
        val targetPerWeek: Long,
        val checkinCount: Int,
        val lastCheckin: Long?,
    )

    private data class CountdownModel(val name: String, val targetDate: Long, val yearly: Boolean)

    private data class ExamModel(
        val course: String,
        val examDate: Long,
        val startTime: String,
        val endTime: String,
        val location: String,
    )

    private class QdExport(
        val section: JSONObject,
        val counts: Counts,
        val listNamesInOrder: List<Pair<String, String>>,
        val tasks: List<TaskModel>,
        val habits: List<HabitModel>,
        val countdowns: List<CountdownModel>,
        val exams: List<ExamModel>,
        val focusCount: Int,
        val focusSeconds: Long,
        val attachmentRelPaths: List<String>,
    )

    private fun loadQdExport(context: Context): QdExport {
        val db = SqliteStorage.qingdanDatabase(context)
        val q = db.qingdanQueries
        val folders = q.selectAllFolders().executeAsList()
        val lists = q.selectAllLists().executeAsList()
        val tags = q.selectAllTags().executeAsList()
        val taskRows = q.selectAllTasks().executeAsList()
        val tagLinks = q.selectTaskTags().executeAsList().groupBy({ it.task_id }, { it.tag_id })
        val tagNames = tags.associate { it.id to it.name }
        val subtasks = q.selectAllSubtasks().executeAsList().groupBy { it.task_id }
        val sessions = q.selectAllTaskSessions().executeAsList().groupBy { it.task_id }
        val reminders = q.selectAllTaskReminders().executeAsList()
            .groupBy({ it.task_id }, { it.offset_minutes })
        val attachments = q.selectAllAttachments().executeAsList().groupBy { it.task_id }
        val habitRows = q.selectAllHabits().executeAsList()
        val checkinRows = q.selectAllHabitCheckins().executeAsList()
        val countdownRows = q.selectAllCountdowns().executeAsList()
        val templateRows = q.selectAllTemplates().executeAsList()
        val focusRows = q.selectAllFocusSessions().executeAsList()
        val examRows = q.selectAllExams().executeAsList()

        val section = JSONObject()
        section.put("folders", JSONArray().apply {
            folders.forEach { f ->
                put(JSONObject().apply {
                    put("id", f.id); put("name", f.name)
                    put("sortOrder", f.sort_order); put("createdAt", f.created_at)
                })
            }
        })
        section.put("lists", JSONArray().apply {
            lists.forEach { l ->
                put(JSONObject().apply {
                    put("id", l.id); put("name", l.name); put("color", l.color)
                    put("sortOrder", l.sort_order)
                    put("folderId", l.folder_id ?: JSONObject.NULL)
                    put("icon", l.icon ?: JSONObject.NULL)
                    put("bgColor", l.bg_color ?: JSONObject.NULL)
                    put("createdAt", l.created_at)
                })
            }
        })
        section.put("tags", JSONArray().apply {
            tags.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id); put("name", t.name); put("color", t.color)
                    put("createdAt", t.created_at)
                })
            }
        })
        section.put("tasks", JSONArray().apply {
            taskRows.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id); put("title", t.title); put("note", t.note)
                    put("listId", t.list_id)
                    put("dueDate", t.due_date ?: JSONObject.NULL)
                    t.due_date?.let { put("dueDateText", epochDayText(it)) }
                    put("dueTime", t.due_time ?: JSONObject.NULL)
                    t.due_time?.let { put("dueTimeText", minutesText(it)) }
                    put("startDate", t.start_date ?: JSONObject.NULL)
                    t.start_date?.let { put("startDateText", epochDayText(it)) }
                    put("startTime", t.start_time ?: JSONObject.NULL)
                    t.start_time?.let { put("startTimeText", minutesText(it)) }
                    put("priority", t.priority); put("repeatRule", t.repeat_rule)
                    put("reminderOffset", t.reminder_offset ?: JSONObject.NULL)
                    put("done", t.done != 0L); put("pinned", t.pinned != 0L)
                    put("sortOrder", t.sort_order)
                    put("createdAt", t.created_at)
                    put("createdAtText", epochMsText(t.created_at))
                    put("doneAt", t.done_at ?: JSONObject.NULL)
                    t.done_at?.let { put("doneAtText", epochMsText(it)) }
                    put("courseId", t.course_id ?: JSONObject.NULL)
                    put("linkType", t.link_type ?: JSONObject.NULL)
                    put("parentTaskId", t.parent_task_id ?: JSONObject.NULL)
                    put("deletedAt", t.deleted_at ?: JSONObject.NULL)
                    t.deleted_at?.let { put("deletedAtText", epochMsText(it)) }
                    put("abandoned", t.abandoned != 0L)
                    put("persistent", t.persistent_reminder != 0L)
                    put("tagIds", JSONArray(tagLinks[t.id] ?: emptyList<String>()))
                    put("subtasks", JSONArray().apply {
                        (subtasks[t.id] ?: emptyList()).forEach { s ->
                            put(JSONObject().apply {
                                put("id", s.id); put("title", s.title)
                                put("done", s.done != 0L)
                            })
                        }
                    })
                    put("sessions", JSONArray().apply {
                        (sessions[t.id] ?: emptyList()).forEach { s ->
                            put(JSONObject().apply {
                                put("courseId", s.course_id); put("week", s.week)
                                put("dayOfWeek", s.day_of_week)
                                put("startSection", s.start_section)
                                put("endSection", s.end_section)
                            })
                        }
                    })
                    put("reminders", JSONArray((reminders[t.id] ?: emptyList()).sorted()))
                    put("attachments", JSONArray().apply {
                        (attachments[t.id] ?: emptyList()).forEach { a ->
                            put(JSONObject().apply {
                                put("id", a.id); put("kind", a.kind)
                                put("relPath", a.rel_path)
                                put("displayName", a.display_name)
                                put("mime", a.mime ?: JSONObject.NULL)
                                put("sizeBytes", a.size_bytes)
                                put("durationMs", a.duration_ms ?: JSONObject.NULL)
                                put("createdAt", a.created_at)
                                put("createdAtText", epochMsText(a.created_at))
                            })
                        }
                    })
                })
            }
        })
        section.put("habits", JSONArray().apply {
            habitRows.forEach { h ->
                put(JSONObject().apply {
                    put("id", h.id); put("name", h.name); put("color", h.color)
                    put("targetPerWeek", h.target_per_week)
                    put("sortOrder", h.sort_order); put("createdAt", h.created_at)
                })
            }
        })
        section.put("habitCheckins", JSONArray().apply {
            checkinRows.forEach { c ->
                put(JSONObject().apply {
                    put("habitId", c.habit_id); put("epochDay", c.epoch_day)
                    put("epochDayText", epochDayText(c.epoch_day))
                })
            }
        })
        section.put("countdowns", JSONArray().apply {
            countdownRows.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id); put("name", c.name)
                    put("targetDate", c.target_date)
                    put("targetDateText", epochDayText(c.target_date))
                    put("yearly", c.yearly != 0L); put("sortOrder", c.sort_order)
                    put("createdAt", c.created_at)
                })
            }
        })
        section.put("templates", JSONArray().apply {
            templateRows.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id); put("name", t.name); put("title", t.title)
                    put("note", t.note); put("priority", t.priority)
                    put(
                        "tagIds",
                        JSONArray(t.tag_ids.split(',').filter { it.isNotBlank() }),
                    )
                    put(
                        "subtaskTitles",
                        JSONArray(t.subtask_titles.split('\n').filter { it.isNotBlank() }),
                    )
                    put("createdAt", t.created_at)
                    put("createdAtText", epochMsText(t.created_at))
                })
            }
        })
        section.put("focusSessions", JSONArray().apply {
            focusRows.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id); put("taskId", s.task_id ?: JSONObject.NULL)
                    put("startedAt", s.started_at)
                    put("startedAtText", epochMsText(s.started_at))
                    put("durationSeconds", s.duration_seconds)
                })
            }
        })
        section.put("exams", JSONArray(encodeExamsJson(examRows)))

        val allAttachments = attachments.values.flatten()
        val counts = Counts(
            tasks = taskRows.size,
            tasksDone = taskRows.count { it.done != 0L && it.deleted_at == null },
            tasksTrashed = taskRows.count { it.deleted_at != null },
            lists = lists.size,
            tags = tags.size,
            habits = habitRows.size,
            checkins = checkinRows.size,
            countdowns = countdownRows.size,
            templates = templateRows.size,
            exams = examRows.size,
            focusSessions = focusRows.size,
            attachments = allAttachments.size,
            attachmentBytes = allAttachments.sumOf { it.size_bytes },
        )
        val taskModels = taskRows.map { t ->
            TaskModel(
                title = t.title,
                note = t.note,
                listId = t.list_id,
                done = t.done != 0L,
                pinned = t.pinned != 0L,
                priority = t.priority,
                dueDate = t.due_date,
                dueTime = t.due_time,
                deletedAt = t.deleted_at,
                sortOrder = t.sort_order,
                createdAt = t.created_at,
                tagNames = (tagLinks[t.id] ?: emptyList()).mapNotNull { tagNames[it] },
                subtasks = (subtasks[t.id] ?: emptyList()).map { it.title to (it.done != 0L) },
                attachments = (attachments[t.id] ?: emptyList()).map {
                    AttModel(it.display_name, it.kind, it.duration_ms)
                },
            )
        }
        val checkinsByHabit = checkinRows.groupBy { it.habit_id }
        val habitModels = habitRows.map { h ->
            val rows = checkinsByHabit[h.id] ?: emptyList()
            HabitModel(
                name = h.name,
                targetPerWeek = h.target_per_week,
                checkinCount = rows.size,
                lastCheckin = rows.maxOfOrNull { it.epoch_day },
            )
        }
        return QdExport(
            section = section,
            counts = counts,
            listNamesInOrder = lists.map { it.id to it.name },
            tasks = taskModels,
            habits = habitModels,
            countdowns = countdownRows.map {
                CountdownModel(it.name, it.target_date, it.yearly != 0L)
            },
            exams = examRows.map {
                ExamModel(it.course, it.exam_date, it.start_time, it.end_time, it.location)
            },
            focusCount = focusRows.size,
            focusSeconds = focusRows.sumOf { it.duration_seconds },
            attachmentRelPaths = allAttachments.map { it.rel_path },
        )
    }

    private fun countsJson(c: Counts): JSONObject = JSONObject().apply {
        put("tasks", c.tasks); put("tasksDone", c.tasksDone)
        put("tasksTrashed", c.tasksTrashed); put("lists", c.lists)
        put("tags", c.tags); put("habits", c.habits); put("checkins", c.checkins)
        put("countdowns", c.countdowns); put("templates", c.templates)
        put("exams", c.exams)
        put("focusSessions", c.focusSessions); put("attachments", c.attachments)
        put("attachmentBytes", c.attachmentBytes)
        put("schedules", c.schedules); put("courses", c.courses)
    }

    private fun countsFromJson(o: JSONObject): Counts = Counts(
        tasks = o.optInt("tasks"), tasksDone = o.optInt("tasksDone"),
        tasksTrashed = o.optInt("tasksTrashed"), lists = o.optInt("lists"),
        tags = o.optInt("tags"), habits = o.optInt("habits"),
        checkins = o.optInt("checkins"), countdowns = o.optInt("countdowns"),
        templates = o.optInt("templates"), focusSessions = o.optInt("focusSessions"),
        exams = o.optInt("exams"),
        attachments = o.optInt("attachments"),
        attachmentBytes = o.optLong("attachmentBytes"),
        schedules = o.optInt("schedules"), courses = o.optInt("courses"),
    )

    // ── 备份说明.md（人读总览，规格 §6.3）──────────────────

    private fun buildReadme(
        exportedAt: Long,
        qd: QdExport,
        scheduleNames: List<String>,
        repo: CourseRepository,
    ): String {
        val sb = StringBuilder()
        val active = qd.tasks.filter { it.deletedAt == null }
        val trashed = qd.tasks.filter { it.deletedAt != null }
        sb.appendLine("# 有事 · 数据备份")
        sb.appendLine()
        sb.appendLine("- 导出时间：${epochMsSecText(exportedAt)}")
        sb.appendLine("- 应用版本：v$APP_VERSION")
        sb.appendLine(
            "- 内容概览：任务 ${active.size} 条（已完成 ${active.count { it.done }}）" +
                " · 清单 ${qd.listNamesInOrder.size} 个 · 习惯 ${qd.habits.size} 个" +
                " · 倒数日 ${qd.countdowns.size} 个 · 考试 ${qd.exams.size} 场" +
                " · 课表 ${scheduleNames.size} 张",
        )
        sb.appendLine()
        sb.appendLine(
            "本文件由「有事」自动生成，用于人工查看；恢复数据请使用同包内的 " +
                "backup.json，请勿修改包内文件。",
        )
        sb.appendLine()
        sb.appendLine("## 任务")
        val monthDay = DateTimeFormatter.ofPattern("M月d日")
        for ((listId, listName) in qd.listNamesInOrder) {
            val inList = active.filter { it.listId == listId }.sortedWith(
                compareByDescending<TaskModel> { it.pinned }
                    .thenBy { it.done }
                    .thenBy { it.sortOrder }
                    .thenBy { it.createdAt },
            )
            if (inList.isEmpty()) continue
            sb.appendLine()
            sb.appendLine("### $listName")
            for (t in inList) {
                val parts = mutableListOf<String>()
                t.dueDate?.let { day ->
                    val d = LocalDate.ofEpochDay(day).format(monthDay)
                    parts += if (t.dueTime != null) "$d ${minutesText(t.dueTime)}" else d
                }
                when (t.priority) {
                    3L -> parts += "高优先级"
                    2L -> parts += "中优先级"
                    1L -> parts += "低优先级"
                }
                t.tagNames.forEach { parts += "#$it" }
                sb.appendLine(
                    "- [${if (t.done) "x" else " "}] ${t.title}" +
                        if (parts.isEmpty()) "" else "（${parts.joinToString(" · ")}）",
                )
                if (t.note.isNotBlank()) {
                    val noteLines = t.note.lines()
                    sb.appendLine("  - 备注：${noteLines.first()}")
                    noteLines.drop(1).forEach { sb.appendLine("    $it") }
                }
                if (t.subtasks.isNotEmpty()) {
                    sb.appendLine(
                        "  - 检查事项：" + t.subtasks.joinToString(" / ") { (title, done) ->
                            "[${if (done) "x" else " "}] $title"
                        },
                    )
                }
                if (t.attachments.isNotEmpty()) {
                    sb.appendLine(
                        "  - 附件：" + t.attachments.joinToString("、") { a ->
                            when (a.kind) {
                                "image" -> "${a.displayName}（图片）"
                                "audio" -> {
                                    val sec = (a.durationMs ?: 0) / 1000
                                    "${a.displayName}（音频 ${sec / 60}:${"%02d".format(sec % 60)}）"
                                }
                                else -> "${a.displayName}（文件）"
                            }
                        },
                    )
                }
            }
        }
        if (trashed.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("### 垃圾桶")
            trashed.sortedByDescending { it.deletedAt }.forEach { t ->
                sb.appendLine("- [${if (t.done) "x" else " "}] ${t.title}")
            }
        }
        if (qd.habits.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("## 习惯")
            for (h in qd.habits) {
                val last = h.lastCheckin?.let { epochDayText(it) } ?: "暂无"
                sb.appendLine(
                    "- ${h.name}：每周目标 ${h.targetPerWeek} 次 · 累计打卡 " +
                        "${h.checkinCount} 天 · 最近打卡 $last",
                )
            }
        }
        if (qd.countdowns.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("## 倒数日")
            val today = LocalDate.now().toEpochDay()
            for (c in qd.countdowns) {
                var target = c.targetDate
                if (c.yearly) {
                    val thisYear = LocalDate.ofEpochDay(c.targetDate).withYear(
                        LocalDate.now().year,
                    ).toEpochDay()
                    target = if (thisYear >= today) {
                        thisYear
                    } else {
                        LocalDate.ofEpochDay(c.targetDate).withYear(
                            LocalDate.now().year + 1,
                        ).toEpochDay()
                    }
                }
                val days = target - today
                val label = when {
                    days > 0 -> "还有 $days 天"
                    days == 0L -> "就是今天"
                    else -> "已过 ${-days} 天"
                }
                sb.appendLine("- ${c.name}：${epochDayText(c.targetDate)}（$label）")
            }
        }
        if (qd.exams.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("## 考试")
            for (e in qd.exams.sortedBy { it.examDate }) {
                val time = when {
                    e.startTime.isNotBlank() && e.endTime.isNotBlank() -> "${e.startTime}-${e.endTime}"
                    e.startTime.isNotBlank() -> e.startTime
                    else -> ""
                }
                val meta = listOf(time, e.location)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                sb.appendLine(
                    "- ${epochDayText(e.examDate)} ${e.course}" +
                        (if (meta.isEmpty()) "" else "（$meta）"),
                )
            }
        }
        if (scheduleNames.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("## 课表")
            val weekdayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
            for (name in scheduleNames) {
                val courses = runCatching { repo.getCoursesForSchedule(name) }
                    .getOrDefault(emptyList())
                val weeks = runCatching { repo.getTotalWeeks(name) }.getOrDefault(0)
                sb.appendLine()
                sb.appendLine("### $name（共 $weeks 周 · ${courses.size} 门课）")
                val times = runCatching { repo.getSectionTimes(name) }.getOrNull()
                for (day in 1..7) {
                    val dayCourses = courses.filter { it.dayOfWeek == day }
                        .sortedBy { it.startSection }
                    if (dayCourses.isEmpty()) continue
                    sb.appendLine()
                    sb.appendLine("**${weekdayNames[day - 1]}**")
                    for (course in dayCourses) {
                        val start = times?.get(course.startSection)?.trim()
                        val timeSuffix = if (
                            start != null &&
                            start.matches(Regex("""^\d{1,2}:\d{2}$"""))
                        ) {
                            "（$start 开始）"
                        } else {
                            ""
                        }
                        val meta = listOf(course.classroom, course.teacher)
                            .filter { it.isNotBlank() }
                            .joinToString(" · ")
                        sb.appendLine(
                            "- ${course.startSection}-${course.endSection} 节 " +
                                "${course.name}" +
                                (if (meta.isEmpty()) "" else " · $meta") + timeSuffix,
                        )
                    }
                }
            }
        }
        if (qd.focusCount > 0) {
            sb.appendLine()
            sb.appendLine("## 专注")
            sb.appendLine(
                "- 累计 ${qd.focusCount} 次 · 共 " +
                    "%.1f".format(qd.focusSeconds / 3600.0) + " 小时",
            )
        }
        sb.appendLine()
        sb.appendLine("## 设置")
        sb.appendLine(
            "- 本包含应用设置（外观、节假日、清单偏好等）；不含 WebDAV 与" +
                "教务凭据，恢复后如需使用请重新配置。",
        )
        sb.appendLine("- 教务成绩与「学业分析」（学分树、课程明细）随包恢复。")
        sb.appendLine()
        sb.appendLine("---")
        sb.appendLine("此备份需「有事」v$APP_VERSION 及以上版本恢复。")
        return sb.toString()
    }

    // ── 组装 ───────────────────────────────────────────────

    /**
     * 组装一份 v2 全量包（手动导出/自动备份/导入前快照共用同一组装线）。
     * [snapshotSource] 非空时写进 manifest（快照来源标注，预览可见）。
     * IO 线程调用；组装失败抛异常由调用方转「备份过大」类文案。
     */
    fun buildPackage(context: Context, snapshotSource: String? = null): BuiltPackage {
        val exportedAt = System.currentTimeMillis()
        val qd = loadQdExport(context)
        val repo = CourseRepository()
        val scheduleNames = runCatching { repo.getScheduleNames() }
            .getOrDefault(emptyList())
        val courseCount = scheduleNames.sumOf {
            runCatching { repo.getCoursesForSchedule(it).size }.getOrDefault(0)
        }
        val counts = qd.counts.copy(
            schedules = scheduleNames.size,
            courses = courseCount,
        )
        val scheduleSection = JSONObject(
            encodeBackupJson(repo.exportAllPreferences()),
        )
        val settingsSection = buildSettingsSection()
        val hasSettings = settingsSection.length() > 0

        // 成绩随清单段走（用户要求：换手机成绩单不能丢；个人字段本就不入库）
        val eduSection = EduGradeRepo.exportJson(context)
        // 学业分析（0.6.9 起）：学分树 + 课程明细一起走，换机后不登录也能看
        EduAcademic.exportBackup(context)?.let { acad ->
            acad.optJSONObject("academic")?.let { eduSection.put("academic", it) }
            acad.optJSONArray("courses")?.let { eduSection.put("courses", it) }
        }

        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("formatVersion", FORMAT_VERSION)
        root.put("app", "有事")
        root.put("appVersion", APP_VERSION)
        root.put("exportedAt", exportedAt)
        root.put("exportedAtText", epochMsSecText(exportedAt))
        if ((eduSection.optJSONArray("grades")?.length() ?: 0) > 0 || eduSection.has("academic")) {
            qd.section.put("edu", eduSection)
        }
        root.put("qingdan", qd.section)
        root.put("schedule", scheduleSection)
        root.put("settings", settingsSection)

        val manifest = JSONObject()
        manifest.put("format", FORMAT)
        manifest.put("formatVersion", FORMAT_VERSION)
        manifest.put("app", "有事")
        manifest.put("appVersion", APP_VERSION)
        manifest.put("exportedAt", exportedAt)
        manifest.put("exportedAtText", epochMsSecText(exportedAt))
        manifest.put("includesSchedule", true)
        manifest.put("includesSettings", hasSettings)
        manifest.put("counts", countsJson(counts))
        if (snapshotSource != null) manifest.put("snapshotSource", snapshotSource)

        val readme = buildReadme(exportedAt, qd, scheduleNames, repo)
        val manifestText = manifest.toString(2)
        val bytes = ByteArrayOutputStream().also { baos ->
            ZipOutputStream(baos).use { zip ->
                fun entry(name: String, data: ByteArray) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(data)
                    zip.closeEntry()
                }
                entry("manifest.json", manifestText.toByteArray(Charsets.UTF_8))
                entry("backup.json", root.toString(2).toByteArray(Charsets.UTF_8))
                entry(README_NAME, readme.toByteArray(Charsets.UTF_8))
                val filesDir = context.filesDir
                for (rel in qd.attachmentRelPaths.distinct()) {
                    val file = File(filesDir, rel)
                    if (!file.isFile) continue
                    zip.putNextEntry(ZipEntry(rel))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }.toByteArray()
        return BuiltPackage(bytes, manifestText)
    }

    // ── 预览（导入前只读 manifest，规格 §7.1）──────────────

    /** 从 zip 里取一个文本条目（其余条目跳过不读），不存在返回 null。 */
    private fun readZipTextEntry(bytes: ByteArray, name: String): String? {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == name) {
                    return zip.readBytes().toString(Charsets.UTF_8)
                }
                zip.closeEntry()
            }
        }
        return null
    }

    /**
     * 识别一个备份包并生成导入预览。v2 只读 manifest.json（不解包
     * backup.json）；无 manifest 时按 v1 识别（读 backup.json 顶层
     * 数组现算计数）；其余一律 Invalid（损坏/异物/版本过新）。
     */
    fun inspectZip(bytes: ByteArray): InspectResult {
        val manifestText = runCatching { readZipTextEntry(bytes, "manifest.json") }
            .getOrNull()
        if (manifestText != null) {
            val manifest = runCatching { JSONObject(manifestText) }.getOrNull()
                ?: return InspectResult.Invalid("manifest.json 不是合法 JSON")
            if (manifest.optString("format") != FORMAT) {
                return InspectResult.Invalid("备份格式不匹配")
            }
            val version = manifest.optInt("formatVersion", -1)
            if (version > FORMAT_VERSION) {
                return InspectResult.Invalid("备份版本过新（v$version），请先升级应用")
            }
            if (version != FORMAT_VERSION) {
                return InspectResult.Invalid("备份格式版本不受支持（v$version）")
            }
            return InspectResult.Ok(
                PreviewData(
                    isV2 = true,
                    exportedAt = manifest.optLong("exportedAt"),
                    exportedAtText = manifest.optString("exportedAtText"),
                    appVersion = manifest.optString("appVersion").ifEmpty { null },
                    counts = countsFromJson(manifest.optJSONObject("counts") ?: JSONObject()),
                    includesSchedule = manifest.optBoolean("includesSchedule"),
                    includesSettings = manifest.optBoolean("includesSettings"),
                    snapshotSource = manifest.optString("snapshotSource").ifEmpty { null },
                ),
            )
        }
        // v1 旧包：无 manifest、backup.json 顶层是 v1 形状（version=1）
        val backupText = runCatching { readZipTextEntry(bytes, "backup.json") }
            .getOrNull()
            ?: return InspectResult.Invalid("不是有事的备份包（缺 manifest 与 backup.json）")
        val root = runCatching { JSONObject(backupText) }.getOrNull()
            ?: return InspectResult.Invalid("backup.json 不是合法 JSON")
        if (root.optInt("version", -1) != 1 || !root.has("tasks")) {
            return InspectResult.Invalid("无法识别的备份格式")
        }
        val tasks = root.optJSONArray("tasks") ?: JSONArray()
        var attachmentCount = 0
        var attachmentBytes = 0L
        for (i in 0 until tasks.length()) {
            val atts = tasks.getJSONObject(i).optJSONArray("attachments") ?: continue
            for (j in 0 until atts.length()) {
                attachmentCount++
                attachmentBytes += atts.getJSONObject(j).optLong("sizeBytes")
            }
        }
        fun arr(name: String) = root.optJSONArray(name)?.length() ?: 0
        return InspectResult.Ok(
            PreviewData(
                isV2 = false,
                exportedAt = root.optLong("exportedAt"),
                exportedAtText = root.optLong("exportedAt")
                    .takeIf { it > 0 }?.let { epochMsSecText(it) } ?: "",
                appVersion = null,
                counts = Counts(
                    tasks = tasks.length(),
                    tasksDone = (0 until tasks.length()).count {
                        tasks.getJSONObject(it).optBoolean("done")
                    },
                    lists = arr("lists"),
                    tags = arr("tags"),
                    habits = arr("habits"),
                    checkins = arr("habitCheckins"),
                    countdowns = arr("countdowns"),
                    templates = arr("templates"),
                    exams = arr("exams"),
                    focusSessions = arr("focusSessions"),
                    attachments = attachmentCount,
                    attachmentBytes = attachmentBytes,
                ),
                includesSchedule = false,
                includesSettings = false,
                snapshotSource = null,
            ),
        )
    }

    // ── 快照（导入前强制，规格 §7.3）───────────────────────

    private fun snapshotsDir(context: Context): File =
        File(context.filesDir, "snapshots").apply { mkdirs() }

    /** 现有快照（文件名含时间戳，倒序 = 新→旧）。 */
    fun listSnapshots(context: Context): List<File> =
        snapshotsDir(context).listFiles { f ->
            f.name.startsWith(SNAPSHOT_PREFIX) && f.name.endsWith(".zip")
        }?.sortedByDescending { it.name } ?: emptyList()

    /**
     * 给当前数据拍一份 v2 快照存应用内，保留最近 3 份。导入流程在
     * 任何覆盖写入之前调它；返回 false 时导入必须中止（先保护现场）。
     */
    fun createSnapshot(context: Context, sourceLabel: String): Boolean = runCatching {
        val pkg = buildPackage(context, snapshotSource = sourceLabel)
        val file = File(snapshotsDir(context), stampFileName(SNAPSHOT_PREFIX))
        file.writeBytes(pkg.bytes)
        listSnapshots(context).drop(3).forEach { it.delete() }
        true
    }.getOrDefault(false)

    // ── 导入（全量校验 → 快照 → 分段落库，规格 §7.2）──────

    /** zip-slip 防护：条目目标必须落在 base 之内，否则返回 null。 */
    private fun safeTarget(base: File, entryName: String): File? {
        val target = File(base, entryName).canonicalFile
        val basePath = base.canonicalFile.path
        return target.takeIf { it.path.startsWith(basePath + File.separator) }
    }

    /**
     * 导入一个 v2 包。[isSnapshotRestore] = true 时跳过拍快照（恢复
     * 快照本身不该再触发一次快照，否则回滚链自噬）。全程 IO 线程。
     */
    fun importPackage(
        context: Context,
        bytes: ByteArray,
        isSnapshotRestore: Boolean,
        sourceLabel: String,
    ): ImportOutcome {
        // ① 全量校验（任何写入之前）：信封 + 三段齐备 + 课表段过原版门禁
        val backupText = runCatching { readZipTextEntry(bytes, "backup.json") }
            .getOrNull()
            ?: return ImportOutcome.Failure("校验", "包内缺 backup.json")
        val root = runCatching { JSONObject(backupText) }.getOrNull()
            ?: return ImportOutcome.Failure("校验", "backup.json 不是合法 JSON")
        if (root.optString("format") != FORMAT ||
            root.optInt("formatVersion", -1) != FORMAT_VERSION
        ) {
            return ImportOutcome.Failure("校验", "备份信封不匹配（非 v2 全量包）")
        }
        val qingdanSection = root.optJSONObject("qingdan")
            ?: return ImportOutcome.Failure("校验", "包内缺清单段")
        val scheduleSection = root.optJSONObject("schedule")
            ?: return ImportOutcome.Failure("校验", "包内缺课表段")
        val schedulePayload = parseBackupPayload(scheduleSection.toString())
        if (schedulePayload !is BackupPayload.Full) {
            return ImportOutcome.Failure("校验", "课表段未通过原版备份校验")
        }
        val settingsSection = root.optJSONObject("settings")

        // ② 附件先解到临时目录并校验完整性（仍未动线上数据）
        val filesDir = context.filesDir
        val tmpDir = File(filesDir, "attachments.tmp")
        tmpDir.deleteRecursively()
        tmpDir.mkdirs()
        val referenced = mutableSetOf<String>()
        val taskArray = qingdanSection.optJSONArray("tasks") ?: JSONArray()
        for (i in 0 until taskArray.length()) {
            val atts = taskArray.getJSONObject(i).optJSONArray("attachments") ?: continue
            for (j in 0 until atts.length()) {
                referenced += atts.getJSONObject(j).optString("relPath")
            }
        }
        val extractOk = runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.name.startsWith("attachments/") && !entry.isDirectory) {
                        val target = safeTarget(
                            tmpDir,
                            entry.name.removePrefix("attachments/"),
                        ) ?: throw IllegalStateException("附件路径越界：${entry.name}")
                        target.parentFile?.mkdirs()
                        target.outputStream().use { out -> zip.copyTo(out) }
                    }
                    zip.closeEntry()
                }
            }
            // 清单段引用到的附件文件必须都在包里，缺一个整包拒绝
            for (rel in referenced) {
                val sub = rel.removePrefix("attachments/")
                if (!File(tmpDir, sub).isFile) {
                    throw IllegalStateException("附件缺失：$rel")
                }
            }
            true
        }.getOrDefault(false)
        if (!extractOk) {
            tmpDir.deleteRecursively()
            return ImportOutcome.Failure("附件", "附件解包或完整性校验失败，已中止导入")
        }

        // ③ 强制快照（恢复快照时跳过）：拍不下来就中止，先保护现场
        if (!isSnapshotRestore && !createSnapshot(context, sourceLabel)) {
            tmpDir.deleteRecursively()
            return ImportOutcome.Failure("快照", "导入前快照失败，已中止导入（当前数据未动）")
        }

        // ④ 课表（原版整体覆盖语义）→ 清单（整表替换）→ 附件换名 → 设置
        val scheduleOk = runCatching {
            CourseRepository().importAllPreferences(schedulePayload.data)
            true
        }.getOrDefault(false)
        if (!scheduleOk) {
            tmpDir.deleteRecursively()
            return ImportOutcome.Failure("课表", "课表恢复失败，可用快照回滚")
        }
        if (!QingdanBackup.applyQingdanSection(context, qingdanSection)) {
            tmpDir.deleteRecursively()
            return ImportOutcome.Failure("清单", "清单恢复失败，可用快照回滚")
        }
        // 成绩与学业分析（0.6.3 / 0.6.9 起随包）：清单段还在才恢复；老包没有 edu 段就跳过
        qingdanSection.optJSONObject("edu")?.let { edu ->
            runCatching { EduGradeRepo.importJson(context, edu) }
            runCatching { EduAcademic.importBackup(context, edu) }
        }
        val swapOk = runCatching {
            val liveDir = File(filesDir, "attachments")
            val oldDir = File(filesDir, "attachments.old")
            oldDir.deleteRecursively()
            if (liveDir.exists()) liveDir.renameTo(oldDir)
            tmpDir.renameTo(liveDir)
            oldDir.deleteRecursively()
            true
        }.getOrDefault(false)
        if (!swapOk) {
            return ImportOutcome.Failure("附件", "附件目录切换失败，可用快照回滚")
        }
        if (settingsSection != null && !applySettingsSection(settingsSection)) {
            return ImportOutcome.Failure("设置", "设置恢复失败，可用快照回滚")
        }

        // ⑤ 恢复后副作用统一收口
        reloadAfterRestore(context)
        return ImportOutcome.Success
    }

    /**
     * 恢复后副作用（规格 §7.2）：设置类单例重载（与 NexioApplication
     * 启动序列同一批、同一顺序）+ 提醒全量重排 + 节假日副作用 +
     * 通知栏快捷添加同步。漏一个就会出现「数据恢复了但开关/提醒
     * 还是旧的」。
     */
    fun reloadAfterRestore(context: Context) {
        runCatching {
            com.haooz.chedule.ui.utils.PredictiveBackSettings.enabled =
                AppStorage.store("app_preferences").getBoolean(
                    com.haooz.chedule.ui.utils.PredictiveBackSettings
                        .KEY_PREDICTIVE_BACK_ANIMATION,
                    true,
                )
        }
        runCatching { com.haooz.chedule.ui.utils.AppMaterialSettings.load() }
        runCatching { com.haooz.chedule.ui.utils.AppStyleSettings.load() }
        runCatching { QingdanSwipeSettings.load() }
        runCatching { QdReminderSettings.load() }
        runCatching { QdQuickAddSettings.load() }
        runCatching { QingdanMenuSettings.load() }
        runCatching { QingdanBarGestureSettings.load() }
        runCatching { QingdanViewSettings.load() }
        runCatching { QdFocusNoiseSettings.load() }
        runCatching { QdSessionDueSettings.load() }
        runCatching { QdReminderScheduler.rescheduleAllFromDb(context) }
        runCatching { QdExamReminderSettings.load() }
        runCatching { QdExamReminderScheduler.rescheduleAllFromDb(context) }
        runCatching { QdExamImportSettings.load() }
        runCatching { QdExamImportSettings.push(context) }
        runCatching { CourseReminderHelper.onHolidayDataChanged(context) }
        runCatching { QdQuickAdd.sync(context) }
    }

    // ── 最近备份记录 ───────────────────────────────────────

    /** 手动导出/自动备份成功后回写：原版备份中心时间戳 + 本页摘要。 */
    fun recordLastBackup(fileName: String, manifestJson: String) {
        BackupCenterPrefs.noteBackupNow()
        AppStorage.store("app_preferences").edit {
            putString("qingdan_last_backup_name", fileName)
            putString("qingdan_last_backup_manifest", manifestJson)
        }
    }

    fun lastBackupName(): String? =
        AppStorage.store("app_preferences")
            .getString("qingdan_last_backup_name", "")
            .ifEmpty { null }

    fun lastBackupManifest(): String? =
        AppStorage.store("app_preferences")
            .getString("qingdan_last_backup_manifest", "")
            .ifEmpty { null }

    // ── 自动备份（规格 §8）─────────────────────────────────

    /**
     * App 启动时调（IO 线程）：开关开 + 距上次 ≥24h 才跑。目录授权
     * 失效 → 关开关并记失败（不静默重试，让用户在数据页重新选目录）；
     * 其他失败只记 failed（数据页「最近备份」行红字提示）。轮转只删
     * autobackup 前缀，手动导出永不参与。
     */
    fun checkAutoBackupOnStartup(context: Context) {
        if (!QdAutoBackupSettings.enabled) return
        val now = System.currentTimeMillis()
        if (now - QdAutoBackupSettings.lastAt < 24L * 3600L * 1000L) return
        val controller = AndroidBackupFileController(context)
        if (!controller.isTreeAuthorized()) {
            QdAutoBackupSettings.enabled = false
            QdAutoBackupSettings.failed = true
            return
        }
        val fileName = stampFileName(AUTO_PREFIX)
        val ok = runCatching {
            val pkg = buildPackage(context)
            if (!controller.saveBackupZip(fileName, pkg.bytes)) return@runCatching false
            controller.listBackupZips(AUTO_PREFIX)
                .drop(QdAutoBackupSettings.keep)
                .forEach { controller.deleteBackupZip(it.id) }
            QdAutoBackupSettings.lastAt = now
            QdAutoBackupSettings.failed = false
            recordLastBackup(fileName, pkg.manifestJson)
            true
        }.getOrDefault(false)
        if (!ok) QdAutoBackupSettings.failed = true
    }
}

/**
 * 自动备份设置（存 app_preferences——它本身进备份白名单，换机恢复
 * 后开关与保留份数跟着走；目录授权是设备本地的，不进包）。
 */
object QdAutoBackupSettings {
    private const val KEY_ENABLED = "qingdan_auto_backup_enabled"
    private const val KEY_KEEP = "qingdan_auto_backup_keep"
    private const val KEY_LAST_AT = "qingdan_auto_backup_last_at"
    private const val KEY_FAILED = "qingdan_auto_backup_failed"

    private val store get() = AppStorage.store("app_preferences")

    var enabled: Boolean
        get() = store.getBoolean(KEY_ENABLED, false)
        set(value) = store.edit { putBoolean(KEY_ENABLED, value) }

    /** 保留份数（3/5/7/10，默认 7）。 */
    var keep: Int
        get() = store.getInt(KEY_KEEP, 7)
        set(value) = store.edit { putInt(KEY_KEEP, value) }

    var lastAt: Long
        get() = store.getLong(KEY_LAST_AT, 0L)
        set(value) = store.edit { putLong(KEY_LAST_AT, value) }

    var failed: Boolean
        get() = store.getBoolean(KEY_FAILED, false)
        set(value) = store.edit { putBoolean(KEY_FAILED, value) }
}
