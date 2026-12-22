package com.haooz.chedule.data

import com.haooz.chedule.data.backup.EXAMS_KEY
import com.haooz.chedule.data.backup.decodeExamsJson
import com.haooz.chedule.data.backup.encodeExamsJson
import com.haooz.chedule.data.backup.replaceExams
import com.haooz.chedule.data.db.NexioDatabase
import com.haooz.chedule.data.db.Qd_exam
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 考试段（`exams`）备份的往返回归：
 * - 导出 → 清空 → 导入后每一列都一致（含 import_schedule / source / note / 时间戳）；
 * - 老备份没有 `exams` 键时跳过考试段，本机既有考试一条不动；
 * - 残缺行不让整包导入失败。
 */
class ExamBackupRoundTripTest {

    private lateinit var driver: app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
    private lateinit var db: NexioDatabase

    @BeforeTest
    fun setUp() {
        driver = openInMemoryDriver()
        NexioDatabase.Schema.create(driver)
        db = NexioDatabase(driver)
    }

    @AfterTest
    fun tearDown() {
        driver.close()
    }

    private fun exam(
        id: String,
        course: String,
        examDate: Long,
        importSchedule: Long = 0L,
        source: String = "manual",
    ) = Qd_exam(
        id = id,
        course = course,
        exam_date = examDate,
        start_time = "09:00",
        end_time = "11:00",
        location = "教 201",
        seat = "A-17",
        note = "开卷\n记得带学生证",
        source = source,
        import_schedule = importSchedule,
        created_at = 1_700_000_000_000L,
        updated_at = 1_700_000_001_000L,
    )

    private fun insert(row: Qd_exam) {
        db.qingdanQueries.insertExam(
            row.id, row.course, row.exam_date, row.start_time, row.end_time,
            row.location, row.seat, row.note, row.source, row.import_schedule,
            row.created_at, row.updated_at,
        )
    }

    private fun allExams(): List<Qd_exam> = db.qingdanQueries.selectAllExams().executeAsList()

    @Test
    fun `考试导出再导入后逐列一致`() {
        val rows = listOf(
            exam("e1", "高等数学", 20_400L, importSchedule = 1L, source = "edu"),
            exam("e2", "大学英语", 20_401L, source = "ai"),
        )
        rows.forEach { insert(it) }
        val before = allExams()

        val json = encodeExamsJson(before)

        // 清空本机（模拟换机 / 覆盖恢复）
        db.qingdanQueries.deleteAllExams()
        assertEquals(0, allExams().size, "前置条件：清空后应为空")

        val replaced = replaceExams(db.qingdanQueries, json)
        assertTrue(replaced)
        assertEquals(before, allExams())
    }

    @Test
    fun `老备份没有考试键时保持本机考试不动`() {
        insert(exam("keep", "有机化学", 20_402L))
        val before = allExams()

        // v1 / 0.5.8 的 v2 备份：清单段里没有 exams 键
        assertFalse(replaceExams(db.qingdanQueries, null))
        assertEquals(before, allExams(), "无 exams 键必须跳过考试段")

        assertNull(decodeExamsJson(null), "无键应返回 null 以便调用方跳过")
    }

    @Test
    fun `考试段存在但为空时清空本机考试`() {
        insert(exam("gone", "线性代数", 20_403L))
        // 键存在且是空数组 = 备份里明确没有考试 → 整表替换为空
        assertTrue(replaceExams(db.qingdanQueries, "[]"))
        assertEquals(0, allExams().size)
    }

    @Test
    fun `残缺行被跳过且不影响其余考试`() {
        val text = """
            [
              {"id":"ok","course":"概率论","examDate":20404,"startTime":"14:00","endTime":"16:00",
               "location":"","seat":"","note":"","source":"manual","importSchedule":true,
               "createdAt":1,"updatedAt":2},
              {"id":"","course":"没有 id","examDate":20404},
              {"id":"nocourse","course":"","examDate":20404},
              {"id":"baddate","course":"日期越界","examDate":99999999999999}
            ]
        """.trimIndent()
        val decoded = decodeExamsJson(text)
        assertNotNull(decoded)
        assertEquals(1, decoded.size)
        assertEquals("ok", decoded.single().id)
        assertEquals(1L, decoded.single().import_schedule)

        insert(exam("old", "旧考试", 20_400L))
        assertTrue(replaceExams(db.qingdanQueries, text))
        assertEquals(listOf("ok"), allExams().map { it.id })
    }

    @Test
    fun `解码认键不认多余字段且缺字段取默认值`() {
        val text = """[{"id":"x","course":"人体解剖","examDate":20405,"futureField":"ignored"}]"""
        val decoded = decodeExamsJson(text)
        assertNotNull(decoded)
        val row = decoded.single()
        assertEquals("", row.start_time)
        assertEquals("", row.location)
        assertEquals("manual", row.source, "缺 source 按手动来源兜底")
        assertEquals(0L, row.import_schedule, "缺 importSchedule 按不占格兜底")
        assertEquals(0L, row.created_at)
        assertEquals(0L, row.updated_at)
    }

    @Test
    fun `导入替换会清掉旧考试的提醒记录`() {
        val q = db.qingdanQueries
        insert(exam("old", "旧考试", 20_400L))
        q.insertExamReminder("old", 7L, 1_700_000_000_000L)
        assertEquals(1, q.selectExamReminders("old").executeAsList().size)

        val json = encodeExamsJson(listOf(exam("new", "新考试", 20_406L)))
        assertTrue(replaceExams(q, json))

        assertEquals(0, q.selectExamReminders("old").executeAsList().size, "旧提醒记录应随旧考试清掉")
        assertEquals(listOf("new"), allExams().map { it.id })
        assertTrue(EXAMS_KEY.isNotBlank())
    }

    @Test
    fun `导出字段名与清单段约定一致`() {
        val json = encodeExamsJson(listOf(exam("e1", "高等数学", 20_400L, importSchedule = 1L)))
        listOf(
            "\"id\"", "\"course\"", "\"examDate\"", "\"startTime\"", "\"endTime\"",
            "\"location\"", "\"seat\"", "\"note\"", "\"source\"", "\"importSchedule\"",
            "\"createdAt\"", "\"updatedAt\"",
        ).forEach { key ->
            assertTrue(json.contains(key), "缺字段 $key")
        }
    }
}
