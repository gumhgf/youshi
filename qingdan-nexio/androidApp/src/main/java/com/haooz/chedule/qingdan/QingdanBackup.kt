package com.haooz.chedule.qingdan

import android.content.Context
import com.haooz.chedule.data.backup.encodeExamsJson
import com.haooz.chedule.data.backup.replaceExams
import com.haooz.chedule.data.storage.SqliteStorage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject

/**
 * 数据备份 v1（0.4.0）：全部 qd_* 清单数据 + 附件文件打包成一个 zip。
 *
 * 导出：backup.json（结构化数据）+ attachments/<任务id>/<文件> 原文件。
 * 导入：先弹确认（宿主负责），确认后单事务整体覆盖——先清 qd_* 全部表
 * 再按依赖序写回（文件夹→清单→标签→任务[父先于子]→关联行→其余），
 * 附件文件同步整目录替换。**课表数据不在备份范围、导入绝不触碰。**
 * 任何一步失败：事务回滚 + 返回 false，现有数据保持原样。
 *
 * 0.5.8 起统一全量备份（课表+清单+设置）走 [QingdanBackupV2]；本文件的
 * v1 导入保留不删（新版要能导入 v1 旧包），其写库事务抽成
 * [applyQingdanSection] 与 v2 共用——v2 的 `qingdan` 段与 v1 顶层同形状。
 */
object QingdanBackup {

    private const val FORMAT_VERSION = 1

    /** 导出：从 Repo 快照组装（tasks + trashedTasks 合起来是全部任务行）。 */
    fun exportZip(
        context: Context,
        tasks: List<QdTask>,
        lists: List<QdList>,
        folders: List<QdFolder>,
        tags: List<QdTag>,
        habits: List<QdHabit>,
        checkins: Set<Pair<String, Long>>,
        countdowns: List<QdCountdown>,
        templates: List<QdTemplate>,
        focusSessions: List<QdFocusSession>,
        exams: List<QdExam>,
    ): ByteArray {
        val root = JSONObject()
        root.put("version", FORMAT_VERSION)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("folders", JSONArray().apply {
            folders.forEach { f ->
                put(JSONObject().apply {
                    put("id", f.id); put("name", f.name)
                    put("sortOrder", f.sortOrder)
                })
            }
        })
        root.put("lists", JSONArray().apply {
            lists.forEach { l ->
                put(JSONObject().apply {
                    put("id", l.id); put("name", l.name); put("color", l.color)
                    put("sortOrder", l.sortOrder)
                    put("folderId", l.folderId ?: JSONObject.NULL)
                    // 0.4.4：清单图标与背景色；旧备份无此字段，导入按空处理
                    put("icon", l.icon ?: JSONObject.NULL)
                    put("bgColor", l.bgColor ?: JSONObject.NULL)
                })
            }
        })
        root.put("tags", JSONArray().apply {
            tags.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id); put("name", t.name); put("color", t.color)
                })
            }
        })
        root.put("tasks", JSONArray().apply {
            tasks.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id); put("title", t.title); put("note", t.note)
                    put("listId", t.listId)
                    put("dueDate", t.dueDate?.toEpochDay() ?: JSONObject.NULL)
                    put("dueTime", t.dueTimeMinutes ?: JSONObject.NULL)
                    put("startDate", t.startDate?.toEpochDay() ?: JSONObject.NULL)
                    put("startTime", t.startTimeMinutes ?: JSONObject.NULL)
                    put("priority", t.priority); put("repeatRule", t.repeatRule)
                    put("reminderOffset", t.reminderOffsetMinutes ?: JSONObject.NULL)
                    put("done", t.done); put("pinned", t.pinned); put("sortOrder", t.sortOrder)
                    put("createdAt", t.createdAt)
                    put("courseId", t.courseId ?: JSONObject.NULL)
                    put("linkType", t.linkType ?: JSONObject.NULL)
                    put("parentTaskId", t.parentTaskId ?: JSONObject.NULL)
                    put("deletedAt", t.deletedAt ?: JSONObject.NULL)
                    put("abandoned", t.abandoned); put("persistent", t.persistentReminder)
                    put("tagIds", JSONArray(t.tagIds))
                    put("subtasks", JSONArray().apply {
                        t.subtasks.forEach { s ->
                            put(JSONObject().apply {
                                put("id", s.id); put("title", s.title)
                                put("done", s.done)
                            })
                        }
                    })
                    put("sessions", JSONArray().apply {
                        t.sessions.forEach { s ->
                            put(JSONObject().apply {
                                put("courseId", s.courseId); put("week", s.week)
                                put("dayOfWeek", s.dayOfWeek)
                                put("startSection", s.startSection); put("endSection", s.endSection)
                            })
                        }
                    })
                    put("reminders", JSONArray(t.reminderOffsets))
                    put("attachments", JSONArray().apply {
                        t.attachments.forEach { a ->
                            put(JSONObject().apply {
                                put("id", a.id); put("kind", a.kind); put("relPath", a.relPath)
                                put("displayName", a.displayName)
                                put("mime", a.mime ?: JSONObject.NULL)
                                put("sizeBytes", a.sizeBytes)
                                put("durationMs", a.durationMs ?: JSONObject.NULL)
                                put("createdAt", a.createdAt)
                            })
                        }
                    })
                })
            }
        })
        root.put("habits", JSONArray().apply {
            habits.forEach { h ->
                put(JSONObject().apply {
                    put("id", h.id); put("name", h.name); put("color", h.color)
                    put("targetPerWeek", h.targetPerWeek); put("sortOrder", h.sortOrder)
                })
            }
        })
        root.put("habitCheckins", JSONArray().apply {
            checkins.forEach { (habitId, day) ->
                put(JSONObject().apply {
                    put("habitId", habitId); put("epochDay", day)
                })
            }
        })
        root.put("countdowns", JSONArray().apply {
            countdowns.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id); put("name", c.name)
                    put("targetDate", c.targetDate.toEpochDay())
                    put("yearly", c.yearly); put("sortOrder", c.sortOrder)
                })
            }
        })
        root.put("templates", JSONArray().apply {
            templates.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id); put("name", t.name); put("title", t.title); put("note", t.note)
                    put("priority", t.priority); put("tagIds", JSONArray(t.tagIds))
                    put("subtaskTitles", JSONArray(t.subtaskTitles)); put("createdAt", t.createdAt)
                })
            }
        })
        root.put("focusSessions", JSONArray().apply {
            focusSessions.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id); put("taskId", s.taskId ?: JSONObject.NULL)
                    put("startedAt", s.startedAt); put("durationSeconds", s.durationSeconds)
                })
            }
        })
        root.put("exams", JSONArray(encodeExamsJson(exams.map { it.toRow() })))

        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(root.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            val seen = mutableSetOf<String>()
            tasks.forEach { task ->
                task.attachments.forEach { att ->
                    if (!seen.add(att.relPath)) return@forEach
                    val file = File(context.filesDir, att.relPath)
                    if (file.exists()) {
                        zip.putNextEntry(ZipEntry(att.relPath))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }
        }
        return bytes.toByteArray()
    }

    /** 导入：读 zip → 校验 → 单事务覆盖 qd_* → 附件目录整替。成功 true。 */
    fun importZip(context: Context, input: InputStream): Boolean {
        // 先把 zip 全读进内存（个人备份量级可控），解析成功才动现有数据
        val files = mutableMapOf<String, ByteArray>()
        var jsonText: String? = null
        runCatching {
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val data = zip.readBytes()
                    if (entry.name == "backup.json") {
                        jsonText = data.toString(Charsets.UTF_8)
                    } else if (entry.name.startsWith("attachments/")) {
                        files[entry.name] = data
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }.onFailure { return false }
        val root = runCatching { JSONObject(jsonText ?: return false) }.getOrNull() ?: return false
        if (root.optInt("version", -1) != FORMAT_VERSION) return false

        if (!applyQingdanSection(context, root)) return false

        // 附件文件整替（库已提交后做；失败不回滚库——缺文件的附件行点开
        // 会走各自的失败提示，与单文件损坏同级）。
        // 0.5.8：写文件前逐条做规范化路径校验，防 zip slip 把文件写出私有目录。
        runCatching {
            val dir = File(context.filesDir, "attachments")
            dir.deleteRecursively()
            val base = dir.canonicalFile
            files.forEach { (relPath, data) ->
                val target = File(context.filesDir, relPath).canonicalFile
                if (!target.path.startsWith(base.path + File.separator)) return@forEach
                target.parentFile?.mkdirs()
                target.writeBytes(data)
            }
        }
        return true
    }

    /**
     * 只写库：把一份 qingdan 段 JSON（v1 顶层即此形状，v2 的 `qingdan` 段同形状）
     * 单事务整体覆盖 qd_* 全部表。附件文件不在此处理（v1 由 [importZip] 整替、
     * v2 由调用方走临时目录换名交接）。任何一步失败事务回滚、返回 false。
     */
    fun applyQingdanSection(context: Context, root: JSONObject): Boolean {
        val db = SqliteStorage.qingdanDatabase(context)
        val q = db.qingdanQueries
        val ok = runCatching {
            db.transaction {
                q.deleteAllFocusSessions()
                q.deleteAllTemplates()
                q.deleteAllCountdowns()
                q.deleteAllHabitCheckins()
                q.deleteAllHabits()
                q.deleteAllAttachments()
                q.deleteAllTaskReminders()
                q.deleteAllTaskSessions()
                q.deleteAllSubtasks()
                q.deleteAllTaskTags()
                q.deleteAllTasks()
                q.deleteAllTags()
                q.deleteAllLists()
                q.deleteAllFolders()

                root.optJSONArray("folders")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        // created_at 领域类不携带，备份里没有此字段，恢复填 0（排序只看 sort_order）
                        q.insertFolder(o.getString("id"), o.getString("name"), o.getLong("sortOrder"), o.optLong("createdAt", 0L))
                    }
                }
                root.optJSONArray("lists")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        // insertList 不含 folder_id（表结构如此），归属随后用 updateList 补
                        q.insertList(
                            o.getString("id"), o.getString("name"), o.getLong("color"),
                            o.getLong("sortOrder"), o.optLong("createdAt", 0L),
                        )
                        val folderId = if (o.isNull("folderId")) null else o.getString("folderId")
                        val icon = if (o.isNull("icon")) null else o.optString("icon").ifEmpty { null }
                        val bgColor = if (o.isNull("bgColor")) null else o.getLong("bgColor")
                        // folder_id / icon / bg_color 都不在 insertList 里，有任一就补写
                        if (folderId != null || icon != null || bgColor != null) {
                            q.updateList(
                                name = o.getString("name"), color = o.getLong("color"),
                                sort_order = o.getLong("sortOrder"), folder_id = folderId,
                                icon = icon, bg_color = bgColor, id = o.getString("id"),
                            )
                        }
                    }
                }
                root.optJSONArray("tags")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        q.insertTag(o.getString("id"), o.getString("name"), o.getLong("color"), o.optLong("createdAt", 0L))
                    }
                }
                // 任务按父子深度排序写入（parent_task_id 有外键，父必须先行）
                val taskObjects = mutableListOf<JSONObject>()
                root.optJSONArray("tasks")?.let { arr ->
                    for (i in 0 until arr.length()) taskObjects.add(arr.getJSONObject(i))
                }
                val byId = taskObjects.associateBy { it.getString("id") }
                fun depthOf(o: JSONObject, seen: MutableSet<String>): Int {
                    val parentId = if (o.isNull("parentTaskId")) null else o.getString("parentTaskId")
                    val parent = parentId?.let { byId[it] } ?: return 0
                    if (!seen.add(o.getString("id"))) return 0
                    return depthOf(parent, seen) + 1
                }
                taskObjects.sortedBy { depthOf(it, mutableSetOf()) }.forEach { o ->
                    // 列序以 .sq 的 insertTask 为准。done_at：v2 备份带 doneAt
                    // 原值优先；v1 备份不携带，已完成任务以 createdAt 近似
                    // （与 v1 既有行为一致——done_at 只影响完成时间显示）
                    val doneAt: Long? = when {
                        !o.optBoolean("done", false) -> null
                        o.has("doneAt") && !o.isNull("doneAt") -> o.getLong("doneAt")
                        else -> o.getLong("createdAt")
                    }
                    q.insertTask(
                        o.getString("id"), o.getString("title"), o.optString("note", ""),
                        o.getString("listId"),
                        if (o.isNull("dueDate")) null else o.getLong("dueDate"),
                        if (o.isNull("dueTime")) null else o.getLong("dueTime"),
                        o.getLong("priority"), o.optString("repeatRule", ""),
                        if (o.optBoolean("done", false)) 1L else 0L,
                        doneAt,
                        o.getLong("createdAt"),
                        o.getLong("sortOrder"),
                        if (o.optBoolean("pinned", false)) 1L else 0L,
                        if (o.isNull("reminderOffset")) null else o.getLong("reminderOffset"),
                        if (o.isNull("courseId")) null else o.getString("courseId"),
                        if (o.isNull("linkType")) null else o.getString("linkType"),
                        if (o.isNull("parentTaskId")) null else o.getString("parentTaskId"),
                        if (o.isNull("deletedAt")) null else o.getLong("deletedAt"),
                        if (o.optBoolean("abandoned", false)) 1L else 0L,
                        if (o.optBoolean("persistent", false)) 1L else 0L,
                        // 时间段起点（0.5.1）：旧备份无此二字段，isNull 恒真 → 空
                        if (o.isNull("startDate")) null else o.getLong("startDate"),
                        if (o.isNull("startTime")) null else o.getLong("startTime"),
                    )
                    o.optJSONArray("tagIds")?.let { tags ->
                        for (j in 0 until tags.length()) {
                            q.insertTaskTag(o.getString("id"), tags.getString(j))
                        }
                    }
                    o.optJSONArray("subtasks")?.let { subs ->
                        for (j in 0 until subs.length()) {
                            val s = subs.getJSONObject(j)
                            q.insertSubtask(
                                s.getString("id"), o.getString("id"), s.getString("title"),
                                if (s.optBoolean("done", false)) 1L else 0L, j.toLong(),
                            )
                        }
                    }
                    o.optJSONArray("sessions")?.let { sessions ->
                        for (j in 0 until sessions.length()) {
                            val s = sessions.getJSONObject(j)
                            q.insertTaskSession(
                                o.getString("id"), s.getString("courseId"), s.getLong("week"),
                                s.getLong("dayOfWeek"), s.getLong("startSection"), s.getLong("endSection"),
                            )
                        }
                    }
                    o.optJSONArray("reminders")?.let { reminders ->
                        for (j in 0 until reminders.length()) {
                            q.insertTaskReminder(
                                o.getString("id") + ":imp:" + j,
                                o.getString("id"),
                                reminders.getLong(j),
                            )
                        }
                    }
                    o.optJSONArray("attachments")?.let { atts ->
                        for (j in 0 until atts.length()) {
                            val a = atts.getJSONObject(j)
                            q.insertAttachment(
                                a.getString("id"), o.getString("id"), a.getString("kind"),
                                a.getString("relPath"), a.getString("displayName"),
                                if (a.isNull("mime")) null else a.getString("mime"),
                                a.getLong("sizeBytes"),
                                if (a.isNull("durationMs")) null else a.getLong("durationMs"),
                                a.getLong("createdAt"),
                            )
                        }
                    }
                }
                root.optJSONArray("habits")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        q.insertHabit(
                            o.getString("id"), o.getString("name"), o.getLong("color"),
                            o.getLong("targetPerWeek"), o.getLong("sortOrder"), o.optLong("createdAt", 0L),
                        )
                    }
                }
                root.optJSONArray("habitCheckins")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        q.insertHabitCheckin(o.getString("habitId"), o.getLong("epochDay"))
                    }
                }
                root.optJSONArray("countdowns")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        q.insertCountdown(
                            o.getString("id"), o.getString("name"), o.getLong("targetDate"),
                            if (o.optBoolean("yearly", false)) 1L else 0L,
                            o.getLong("sortOrder"), o.optLong("createdAt", 0L),
                        )
                    }
                }
                root.optJSONArray("templates")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val tagIds = o.optJSONArray("tagIds")?.let { tags ->
                            (0 until tags.length()).joinToString(",") { tags.getString(it) }
                        } ?: ""
                        val subTitles = o.optJSONArray("subtaskTitles")?.let { subs ->
                            (0 until subs.length()).joinToString("\n") { subs.getString(it) }
                        } ?: ""
                        q.insertTemplate(
                            o.getString("id"), o.getString("name"), o.getString("title"),
                            o.optString("note", ""), o.getLong("priority"),
                            tagIds, subTitles, o.getLong("createdAt"),
                        )
                    }
                }
                root.optJSONArray("focusSessions")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        q.insertFocusSession(
                            o.getString("id"),
                            if (o.isNull("taskId")) null else o.getString("taskId"),
                            o.getLong("startedAt"), o.getLong("durationSeconds"),
                        )
                    }
                }
                // 考试段（0.8.x）：键存在才整表替换；老备份无此键 → 保持本机考试不动
                replaceExams(q, root.optJSONArray("exams")?.toString())
            }
            true
        }.getOrDefault(false)
        return ok
    }
}
