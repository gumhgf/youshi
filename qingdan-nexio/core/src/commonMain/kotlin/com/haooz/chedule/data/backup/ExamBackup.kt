package com.haooz.chedule.data.backup

import com.haooz.chedule.data.db.Qd_exam
import com.haooz.chedule.data.db.QingdanQueries
import com.haooz.chedule.data.util.localDateFromEpochDays
import com.haooz.chedule.data.util.optBoolean
import com.haooz.chedule.data.util.optLong
import com.haooz.chedule.data.util.optString
import com.haooz.chedule.data.util.parseJsonElement
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** 清单备份里考试段的键名（v1 顶层与 v2 的 `qingdan` 段共用）。 */
const val EXAMS_KEY = "exams"

/**
 * 考试（`qd_exam`）的备份编解码。
 *
 * 字段与表列一一对应：`examDate` 走 epoch day（与任务 dueDate、倒数日 targetDate 同口径），
 * 起止时间保持 `HH:mm` 文本（空串 = 未定），`source` 记来源，`importSchedule` 记该场
 * 是否占课表格。清单段由 androidApp 的 org.json 组装/解析，这里只进出 JSON 文本，
 * 便于在 JVM 单测里直接跑通「写库 → 导出 → 清空 → 导入 → 读回」。
 */

/** 考试行 → JSON 数组文本。 */
fun encodeExamsJson(rows: List<Qd_exam>): String {
    val array: JsonArray = buildJsonArray {
        rows.forEach { row ->
            add(
                buildJsonObject {
                    put("id", row.id)
                    put("course", row.course)
                    put("examDate", row.exam_date)
                    put("startTime", row.start_time)
                    put("endTime", row.end_time)
                    put("location", row.location)
                    put("seat", row.seat)
                    put("note", row.note)
                    put("source", row.source)
                    put("importSchedule", row.import_schedule != 0L)
                    put("createdAt", row.created_at)
                    put("updatedAt", row.updated_at)
                },
            )
        }
    }
    return array.toString()
}

/**
 * JSON 数组文本 → 考试行。
 *
 * 文本为 null = 清单段里没有 `exams` 键（老备份）：返回 null，调用方必须**跳过考试段、
 * 保持本机考试不动**。键存在但个别元素残缺（缺 id/course、日期不可解析、不是对象）
 * 只跳过该条，不让整包导入失败。
 */
fun decodeExamsJson(text: String?): List<Qd_exam>? {
    if (text == null) return null
    val array = runCatching { parseJsonElement(text) as? JsonArray }.getOrNull() ?: return null
    val out = mutableListOf<Qd_exam>()
    for (i in 0 until array.size) {
        val o = array[i] as? JsonObject ?: continue
        val id = o.optString("id")
        val course = o.optString("course")
        if (id.isBlank() || course.isBlank()) continue
        val examDate = o.optLong("examDate", Long.MIN_VALUE)
        if (localDateFromEpochDays(examDate) == null) continue
        out += Qd_exam(
            id = id,
            course = course,
            exam_date = examDate,
            start_time = o.optString("startTime"),
            end_time = o.optString("endTime"),
            location = o.optString("location"),
            seat = o.optString("seat"),
            note = o.optString("note"),
            source = o.optString("source").ifBlank { "manual" },
            import_schedule = if (o.optBoolean("importSchedule", false)) 1L else 0L,
            created_at = o.optLong("createdAt", 0L),
            updated_at = o.optLong("updatedAt", 0L),
        )
    }
    return out
}

/**
 * 恢复考试段：`examsJson` 非 null 才整表替换（清 `qd_exam` → 逐条写回）；
 * 为 null（老备份无 `exams` 键）返回 false，**一条都不动**。
 *
 * 已有提醒记录（`qd_exam_reminder`）随旧考试一并清掉；新考试的提醒由恢复后的
 * 重排逻辑按当前考试集重新注册，已发记录也就无从沿用。
 */
fun replaceExams(q: QingdanQueries, examsJson: String?): Boolean {
    val rows = decodeExamsJson(examsJson) ?: return false
    q.selectAllExams().executeAsList().forEach { old -> q.deleteExamReminders(old.id) }
    q.deleteAllExams()
    rows.forEach { row ->
        q.insertExam(
            row.id, row.course, row.exam_date,
            row.start_time, row.end_time, row.location, row.seat, row.note,
            row.source, row.import_schedule, row.created_at, row.updated_at,
        )
    }
    return true
}
