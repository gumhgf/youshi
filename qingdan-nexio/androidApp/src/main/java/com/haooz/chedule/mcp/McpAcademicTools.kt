package com.haooz.chedule.mcp

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.haooz.chedule.qingdan.EduAcademic
import com.haooz.chedule.qingdan.EduGradeRepo

/**
 * 「学业管理」的 MCP 只读工具：成绩、学业分析（GPA/学分/模块）、学分树课程明细。
 *
 * 学业数据是本地缓存（`EduGradeRepo` / `EduAcademic`），本质只读——没有写操作。
 * 返回 null 表示不是学业工具。
 */
object McpAcademicTools {

    private val gson = Gson()

    fun handle(name: String, args: JsonObject, ctx: Context): String? = when (name) {
        "edu_grades" -> gradesJson(ctx)
        "edu_analysis" -> analysisJson(ctx)
        "edu_courses" -> coursesJson(ctx, args)
        else -> null
    }

    private fun gradesJson(ctx: Context): String {
        val grades = EduGradeRepo.loadGrades(ctx)
        val arr = JsonArray()
        grades.forEach { g ->
            arr.add(JsonObject().apply {
                addProperty("course", g.kcmc)
                addProperty("score", g.cj)
                g.xf.toDoubleOrNull()?.let { addProperty("credit", it) }
                g.jd.toDoubleOrNull()?.let { addProperty("gpa", it) }
                addProperty("term", g.xqmmc)
                addProperty("nature", g.ksxzText.ifBlank { g.kcxzmc })
            })
        }
        return gson.toJson(JsonObject().apply {
            addProperty("count", grades.size)
            add("grades", arr)
        })
    }

    private fun analysisJson(ctx: Context): String {
        val grades = EduGradeRepo.loadGrades(ctx)
        val a = com.haooz.chedule.qingdan.EduGradeAnalysis.analyze(grades)
        val obj = JsonObject().apply {
            addProperty("courseCount", a.total)
            addProperty("totalCredits", round2(a.totalCredits))
            a.weightedGpa?.let { addProperty("weightedGpa", round2(it)) }
            a.weightedScore?.let { addProperty("weightedScore", round2(it)) }
            a.meanScore?.let { addProperty("meanScore", round2(it)) }
            addProperty("failedCount", a.failed.size)
            addProperty("retakeCount", a.retakes.size)
            add("creditsByNature", JsonArray().apply {
                a.creditsByNature.forEach { (nature, credit) -> add(JsonObject().apply {
                    addProperty("nature", nature); addProperty("credit", round2(credit))
                }) }
            })
        }
        // 教务「学业分析」缓存摘要（若抓过）：计划进度 + 顶层模块学分
        EduAcademic.loadCached(ctx)?.let { data ->
            obj.add("academic", JsonObject().apply {
                data.summary.gpa?.let { addProperty("gpa", round2(it)) }
                data.summary.planCount?.let { addProperty("planCount", it) }
                data.summary.passed?.let { addProperty("passed", it) }
                data.summary.failed?.let { addProperty("failed", it) }
                data.summary.notTaken?.let { addProperty("notTaken", it) }
                data.summary.inProgress?.let { addProperty("inProgress", it) }
                add("modules", JsonArray().apply {
                    data.modules.filter { it.parentId == null }.forEach { m -> add(JsonObject().apply {
                        addProperty("name", m.name)
                        addProperty("required", round2(m.required))
                        addProperty("earned", round2(m.earned))
                        addProperty("satisfied", m.satisfied)
                    }) }
                })
            })
        }
        return gson.toJson(obj)
    }

    private fun coursesJson(ctx: Context, args: JsonObject): String {
        val courses = EduAcademic.loadCoursesCached(ctx).orEmpty()
        val query = args.str("query")?.trim()?.lowercase()
        val limit = (args.int("limit") ?: 200).coerceIn(1, 1000)
        val filtered = courses.filter {
            query.isNullOrEmpty() || it.name.lowercase().contains(query) || it.kch.contains(query)
        }.take(limit)
        val arr = JsonArray()
        filtered.forEach { c ->
            arr.add(JsonObject().apply {
                addProperty("code", c.kch)
                addProperty("name", c.name)
                addProperty("credit", round2(c.credit))
                addProperty("term", c.realTerm.ifBlank { c.planTerm })
                addProperty("score", c.score)
                c.gpa?.let { addProperty("gpa", round2(it)) }
                addProperty("kind", c.kind)
                addProperty("category", c.category)
                addProperty("passed", c.passed)
                addProperty("failed", c.failed)
            })
        }
        return gson.toJson(JsonObject().apply {
            addProperty("count", filtered.size)
            add("courses", arr)
        })
    }

    private fun round2(v: Double): Double = Math.round(v * 100.0) / 100.0
}

private fun JsonObject.str(key: String): String? =
    get(key)?.takeIf { it.isJsonPrimitive }?.asString

private fun JsonObject.int(key: String): Int? =
    get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asInt
