// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.qingdan

import android.content.Context
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.chedule.data.storage.SqliteStorage
import com.haooz.chedule.data.util.localDateFromEpochDays
import com.haooz.chedule.ui.qingdan.QingdanExamBridge

/**
 * 「导入课表」开关（0.8.x 派活清单 §四）。
 *
 * 两层：
 * - **总开关**（[allImportEnabled]）：默认开。关掉 = 课表一格都不占（每门考试自己的开关保持原样，
 *   再打开总开关时各自开关原样恢复）；
 * - **每场考试的开关**（`qd_exam.import_schedule`）：默认关，逐门打开。
 *
 * 所以刚装好（总开关开、每门关）课表是干净的；打开某门考试的开关后那门才占格。
 */
object QdExamImportSettings {
    private const val KEY_ALL = "qingdan_exam_import_all_enabled"

    /** 全部导入总开关（默认开）。 */
    var allImportEnabled: Boolean = true
        private set

    fun load() {
        allImportEnabled = runCatching {
            AppStorage.store("app_preferences").getBoolean(KEY_ALL, true)
        }.getOrDefault(true)
    }

    fun setAllImportEnabled(context: Context, value: Boolean) {
        allImportEnabled = value
        AppStorage.store("app_preferences").edit { putBoolean(KEY_ALL, value) }
        push(context)
    }

    /**
     * 把「当前应占格的考试」推到课表桥（[QingdanExamBridge]）。
     *
     * 过滤条件：总开关开 && 该考试自己的 importSchedule 开。
     */
    fun push(context: Context) {
        val rows = runCatching {
            SqliteStorage.qingdanDatabase(context.applicationContext)
                .qingdanQueries
                .selectAllExams()
                .executeAsList()
        }.getOrDefault(emptyList())
        val entries = if (!allImportEnabled) {
            emptyList()
        } else {
            rows.filter { it.import_schedule != 0L }.mapNotNull { row ->
                val date = localDateFromEpochDays(row.exam_date) ?: return@mapNotNull null
                QingdanExamBridge.ExamGridEntry(
                    id = row.id,
                    course = row.course,
                    date = date,
                    startTime = row.start_time,
                    endTime = row.end_time,
                    location = row.location,
                    seat = row.seat,
                    note = row.note,
                )
            }
        }
        QingdanExamBridge.update(entries)
    }
}
