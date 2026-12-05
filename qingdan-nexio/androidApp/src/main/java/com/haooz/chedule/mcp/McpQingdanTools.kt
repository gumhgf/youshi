package com.haooz.chedule.mcp

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.haooz.chedule.data.storage.SqliteStorage
import java.time.LocalDate

/**
 * 「有事」清单（qd_*）的 MCP 工具：读 + 写。
 *
 * 与课表工具同一套契约：写操作「先预览、再 confirm 落库」，成功写后把逆操作登记到
 * [McpUndo]，供 `undo_last_change` 回滚。直接走 SQLDelight 查询（同步、返回结果），
 * 不进 QingdanRepo 的 StateFlow（那是给 UI 用的异步通道）。
 *
 * 撤销用「各操作各自的逆操作」而非整表快照：整表 delete+insert 会因 FK 级联把
 * 子任务/标签/提醒一起删掉，撤销反而丢数据。
 */
object McpQingdanTools {

    private val gson = Gson()
    private const val PENDING_TTL_MS = 5 * 60 * 1000L

    private class Plan(val summary: String, val run: () -> Pair<String, () -> String>)
    private class Pending(val id: String, val createdAt: Long, val summary: String, val run: () -> Pair<String, () -> String>)

    private val pending = mutableMapOf<String, Pending>()

    private fun db(ctx: Context) = SqliteStorage.qingdanDatabase(ctx.applicationContext)
    private fun q(ctx: Context) = db(ctx).qingdanQueries

    /** 返回 null 表示不是清单工具，交回上层继续分发。 */
    fun handle(name: String, args: JsonObject, ctx: Context): String? = when (name) {
        "qd_lists" -> listsJson(ctx)
        "qd_tasks" -> tasksJson(ctx, args)
        "qd_task" -> taskDetailJson(ctx, args)
        "qd_add_task" -> write("qd_add_task", args) { planAdd(ctx, args) }
        "qd_update_task" -> write("qd_update_task", args) { planUpdate(ctx, args) }
        "qd_set_done" -> write("qd_set_done", args) { planSetDone(ctx, args) }
        "qd_move_task" -> write("qd_move_task", args) { planMove(ctx, args) }
        "qd_delete_task" -> write("qd_delete_task", args) { planDelete(ctx, args) }
        else -> null
    }

    // ── 读 ────────────────────────────────────────────────────────────────

    private fun listsJson(ctx: Context): String {
        val tasks = q(ctx).selectAllTasks().executeAsList().filter { it.deleted_at == null }
        val arr = JsonArray()
        q(ctx).selectAllLists().executeAsList().forEach { l ->
            val mine = tasks.filter { it.list_id == l.id }
            arr.add(JsonObject().apply {
                addProperty("id", l.id)
                addProperty("name", l.name)
                addProperty("todo", mine.count { it.done == 0L })
                addProperty("total", mine.size)
            })
        }
        return gson.toJson(arr)
    }

    private fun tasksJson(ctx: Context, args: JsonObject): String {
        val all = q(ctx).selectAllTasks().executeAsList().filter { it.deleted_at == null }
        val listId = resolveListId(ctx, args.str("list"), required = false)
        val dateStr = args.str("date")
        val needDate = dateStr?.let { parseDate(it).toEpochDay() }
        val doneFilter = args.bool("done")
        val query = args.str("query")?.trim()?.lowercase()
        val limit = (args.int("limit") ?: 50).coerceIn(1, 200)

        val filtered = all.filter { t ->
            (listId == null || t.list_id == listId) &&
                (needDate == null || t.due_date == needDate) &&
                (doneFilter == null || (t.done != 0L) == doneFilter) &&
                (query.isNullOrEmpty() ||
                    t.title.lowercase().contains(query) || t.note.lowercase().contains(query))
        }.sortedWith(compareBy({ it.done }, { it.due_date ?: Long.MAX_VALUE }, { it.sort_order }))
            .take(limit)

        val listNames = q(ctx).selectAllLists().executeAsList().associate { it.id to it.name }
        val arr = JsonArray()
        filtered.forEach { t ->
            arr.add(JsonObject().apply {
                addProperty("id", t.id)
                addProperty("title", t.title)
                addProperty("list", listNames[t.list_id] ?: t.list_id)
                addProperty("done", t.done != 0L)
                t.due_date?.let { addProperty("dueDate", LocalDate.ofEpochDay(it).toString()) }
                t.due_time?.let { addProperty("dueTime", formatHm(it)) }
                addProperty("priority", t.priority.toInt())
            })
        }
        return gson.toJson(JsonObject().apply {
            addProperty("count", filtered.size)
            add("tasks", arr)
        })
    }

    private fun taskDetailJson(ctx: Context, args: JsonObject): String {
        val id = args.str("task_id")?.trim().orEmpty()
        require(id.isNotEmpty()) { "缺少 task_id" }
        val t = q(ctx).selectAllTasks().executeAsList().firstOrNull { it.id == id }
            ?: throw IllegalArgumentException("找不到任务 $id")
        val listName = q(ctx).selectAllLists().executeAsList().firstOrNull { it.id == t.list_id }?.name
        val subtasks = q(ctx).selectAllSubtasks().executeAsList().filter { it.task_id == id }
        return gson.toJson(JsonObject().apply {
            addProperty("id", t.id)
            addProperty("title", t.title)
            addProperty("note", t.note)
            addProperty("list", listName ?: t.list_id)
            addProperty("done", t.done != 0L)
            t.due_date?.let { addProperty("dueDate", LocalDate.ofEpochDay(it).toString()) }
            t.due_time?.let { addProperty("dueTime", formatHm(it)) }
            addProperty("priority", t.priority.toInt())
            add("subtasks", JsonArray().apply {
                subtasks.forEach { s -> add(JsonObject().apply {
                    addProperty("id", s.id); addProperty("title", s.title); addProperty("done", s.done != 0L)
                }) }
            })
        })
    }

    // ── 写（预览 / 确认 / 撤销）────────────────────────────────────────────

    private fun write(toolName: String, args: JsonObject, build: () -> Plan): String {
        val confirm = args.bool("confirm") == true
        val pendingId = args.str("pending_id")
        if (confirm && !pendingId.isNullOrBlank()) {
            purgeExpired()
            val p = pending.remove(pendingId)
                ?: throw IllegalArgumentException("预览不存在或已过期，请重新调用 $toolName 生成预览")
            val (result, undo) = p.run()
            McpUndo.last = undo
            return result
        }
        val plan = build()
        purgeExpired()
        val id = randomId()
        pending[id] = Pending(id, System.currentTimeMillis(), plan.summary, plan.run)
        return gson.toJson(JsonObject().apply {
            addProperty("requiresConfirmation", true)
            addProperty("pendingId", id)
            addProperty("summary", plan.summary)
            addProperty("hint", "确认执行请再次调用 $toolName，参数传 {\"confirm\":true,\"pending_id\":\"$id\"}")
        })
    }

    private fun okJson(summary: String, extra: JsonObject? = null): String =
        gson.toJson(JsonObject().apply {
            addProperty("ok", true)
            addProperty("summary", summary)
            extra?.entrySet()?.forEach { (k, v) -> add(k, v) }
            addProperty("undoHint", "可用 undo_last_change 撤销本次修改")
        })

    private fun purgeExpired() {
        val now = System.currentTimeMillis()
        pending.entries.removeAll { now - it.value.createdAt > PENDING_TTL_MS }
    }

    private fun randomId(): String = buildString {
        val chars = "abcdefghijkmnpqrstuvwxyz23456789"
        repeat(10) { append(chars[kotlin.random.Random.nextInt(chars.length)]) }
    }

    private fun planAdd(ctx: Context, args: JsonObject): Plan {
        val title = args.str("title")?.trim().orEmpty()
        require(title.isNotEmpty()) { "缺少 task title" }
        val listId = resolveListId(ctx, args.str("list"), required = true)!!
        val note = args.str("note").orEmpty()
        val dueDate = args.str("due_date")?.let { parseDate(it).toEpochDay() }
        val dueTime = args.str("due_time")?.let { parseHm(it) }
        val priority = args.int("priority") ?: 0
        val id = "mcp-" + randomId()
        val now = System.currentTimeMillis()
        val sort = (q(ctx).selectAllTasks().executeAsList().maxOfOrNull { it.sort_order } ?: 0L) + 1
        val summary = buildString {
            append("新增任务《$title》")
            val ln = q(ctx).selectAllLists().executeAsList().firstOrNull { it.id == listId }?.name
            if (ln != null) append("到清单《$ln》")
            if (dueDate != null) append("，截止 ${LocalDate.ofEpochDay(dueDate)}")
        }
        return Plan(summary) {
            q(ctx).insertTask(
                id = id, title = title, note = note, list_id = listId,
                due_date = dueDate, due_time = dueTime, priority = priority.toLong(),
                repeat_rule = "", done = 0L, done_at = null, created_at = now,
                sort_order = sort, pinned = 0L, reminder_offset = null,
                course_id = null, link_type = null, parent_task_id = null,
                deleted_at = null, abandoned = 0L, persistent_reminder = 0L,
                start_date = null, start_time = null,
            )
            okJson(summary, JsonObject().apply { addProperty("taskId", id) }) to
                { q(ctx).deleteTask(id); "已撤销：删除新增任务《$title》" }
        }
    }

    private fun planUpdate(ctx: Context, args: JsonObject): Plan {
        val id = args.str("task_id")?.trim().orEmpty()
        require(id.isNotEmpty()) { "缺少 task_id" }
        val cur = q(ctx).selectAllTasks().executeAsList().firstOrNull { it.id == id }
            ?: throw IllegalArgumentException("找不到任务 $id")
        val newTitle = args.str("title")?.trim() ?: cur.title
        val newNote = args.str("note") ?: cur.note
        val newPriority = args.int("priority") ?: cur.priority.toInt()
        val newDue = if (args.has("clear_due") && args.bool("clear_due") == true) {
            null
        } else {
            args.str("due_date")?.let { parseDate(it).toEpochDay() } ?: cur.due_date
        }
        val newDueTime = if (args.has("clear_due") && args.bool("clear_due") == true) {
            null
        } else if (args.has("due_time")) {
            args.str("due_time")?.let { parseHm(it) }
        } else {
            cur.due_time
        }
        val summary = "修改任务《${cur.title}》"
        return Plan(summary) {
            q(ctx).updateTask(
                title = newTitle, note = newNote, list_id = cur.list_id,
                due_date = newDue, due_time = newDueTime, priority = newPriority.toLong(),
                repeat_rule = cur.repeat_rule, reminder_offset = cur.reminder_offset,
                course_id = cur.course_id, link_type = cur.link_type,
                parent_task_id = cur.parent_task_id, abandoned = cur.abandoned,
                persistent_reminder = cur.persistent_reminder,
                start_date = cur.start_date, start_time = cur.start_time, id = id,
            )
            okJson(summary) to {
                q(ctx).updateTask(
                    title = cur.title, note = cur.note, list_id = cur.list_id,
                    due_date = cur.due_date, due_time = cur.due_time, priority = cur.priority,
                    repeat_rule = cur.repeat_rule, reminder_offset = cur.reminder_offset,
                    course_id = cur.course_id, link_type = cur.link_type,
                    parent_task_id = cur.parent_task_id, abandoned = cur.abandoned,
                    persistent_reminder = cur.persistent_reminder,
                    start_date = cur.start_date, start_time = cur.start_time, id = id,
                )
                "已撤销：还原任务《${cur.title}》"
            }
        }
    }

    private fun planSetDone(ctx: Context, args: JsonObject): Plan {
        val id = args.str("task_id")?.trim().orEmpty()
        require(id.isNotEmpty()) { "缺少 task_id" }
        val done = args.bool("done") ?: true
        val cur = q(ctx).selectAllTasks().executeAsList().firstOrNull { it.id == id }
            ?: throw IllegalArgumentException("找不到任务 $id")
        val summary = if (done) "完成任务《${cur.title}》" else "取消完成《${cur.title}》"
        return Plan(summary) {
            q(ctx).setTaskDone(done = if (done) 1L else 0L, done_at = if (done) System.currentTimeMillis() else null, id = id)
            okJson(summary) to {
                q(ctx).setTaskDone(done = cur.done, done_at = cur.done_at, id = id)
                "已撤销：${cur.title} 完成态还原"
            }
        }
    }

    private fun planMove(ctx: Context, args: JsonObject): Plan {
        val id = args.str("task_id")?.trim().orEmpty()
        require(id.isNotEmpty()) { "缺少 task_id" }
        val listId = resolveListId(ctx, args.str("list"), required = true)!!
        val cur = q(ctx).selectAllTasks().executeAsList().firstOrNull { it.id == id }
            ?: throw IllegalArgumentException("找不到任务 $id")
        val listName = q(ctx).selectAllLists().executeAsList().firstOrNull { it.id == listId }?.name ?: listId
        val summary = "把任务《${cur.title}》移到清单《$listName》"
        return Plan(summary) {
            q(ctx).setTaskList(list_id = listId, id = id)
            okJson(summary) to {
                q(ctx).setTaskList(list_id = cur.list_id, id = id)
                "已撤销：${cur.title} 移回原清单"
            }
        }
    }

    private fun planDelete(ctx: Context, args: JsonObject): Plan {
        val id = args.str("task_id")?.trim().orEmpty()
        require(id.isNotEmpty()) { "缺少 task_id" }
        val cur = q(ctx).selectAllTasks().executeAsList().firstOrNull { it.id == id }
            ?: throw IllegalArgumentException("找不到任务 $id")
        val summary = "删除任务《${cur.title}》（进垃圾桶，可撤销）"
        return Plan(summary) {
            q(ctx).setTaskDeletedAt(deleted_at = System.currentTimeMillis(), id = id)
            okJson(summary) to {
                q(ctx).setTaskDeletedAt(deleted_at = cur.deleted_at, id = id)
                "已撤销：恢复任务《${cur.title}》"
            }
        }
    }

    // ── 小工具 ────────────────────────────────────────────────────────────

    private fun resolveListId(ctx: Context, token: String?, required: Boolean): String? {
        val lists = q(ctx).selectAllLists().executeAsList()
        if (token.isNullOrBlank()) {
            if (required && lists.isEmpty()) throw IllegalArgumentException("还没有任何清单")
            return lists.minByOrNull { it.sort_order }?.id
        }
        val t = token.trim()
        return lists.firstOrNull { it.id == t }?.id
            ?: lists.firstOrNull { it.name == t }?.id
            ?: lists.firstOrNull { it.name.contains(t) }?.id
            ?: if (required) throw IllegalArgumentException("找不到清单「$token」") else null
    }

    private fun parseDate(s: String): LocalDate =
        runCatching { LocalDate.parse(s.trim()) }
            .getOrElse { throw IllegalArgumentException("日期格式应为 YYYY-MM-DD：$s") }

    /** "HH:MM" → 当天分钟数。 */
    private fun parseHm(s: String): Long {
        val m = Regex("""^(\d{1,2}):(\d{2})$""").matchEntire(s.trim())
            ?: throw IllegalArgumentException("时间格式应为 HH:MM：$s")
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        require(h in 0..23 && min in 0..59) { "时间不合法：$s" }
        return (h * 60 + min).toLong()
    }

    private fun formatHm(minutes: Long): String {
        val m = minutes.toInt()
        return "%02d:%02d".format(m / 60, m % 60)
    }
}

// 文件内 JSON 取值辅助（与 McpLocalServer 的同名扩展互不影响：均为 file-private）
private fun JsonObject.str(key: String): String? =
    get(key)?.takeIf { it.isJsonPrimitive }?.asString

private fun JsonObject.int(key: String): Int? =
    get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asInt

private fun JsonObject.bool(key: String): Boolean? =
    get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean
