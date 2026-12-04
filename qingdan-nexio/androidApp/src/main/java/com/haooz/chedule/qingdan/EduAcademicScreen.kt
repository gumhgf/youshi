package com.haooz.chedule.qingdan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.text.material.Text
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 学业分析（v0.6.8）：把教务「学生学业情况查询」的学分树 + 课程明细翻译成
 * 「我离毕业还差什么、接下来每学期该怎么排」。
 *
 * 数据两块：
 * 1. 学分树（页面 HTML 内联脚本，正则解析）——总进度、模块缺口；
 * 2. 课程明细（点模块时那两个 POST 接口）——每门课的学分、状态、计划学期、
 *    成绩、绩点。未修的课也有「计划学期」，所以能排出未来每学期的负荷，
 *    并提前看到「下学期会开什么课」。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EduAcademicPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = NexioTheme.colorScheme

    var data by remember { mutableStateOf(EduAcademic.loadCached(context)) }
    var courses by remember { mutableStateOf(EduAcademic.loadCoursesCached(context).orEmpty()) }
    var loading by remember { mutableStateOf(false) }
    var scraping by remember { mutableStateOf(false) }
    var scrapeDone by remember { mutableStateOf(0) }
    var scrapeTotal by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var expandedModules by remember { mutableStateOf(setOf<String>()) }
    var openTerm by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<EduAcademic.Course?>(null) }
    var query by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf(EduCourseStatus.ALL) }
    var sortMode by remember { mutableStateOf(EduCourseSort.TERM) }
    var language by remember { mutableStateOf(EduAcademicPrefs.language(context)) }

    fun scrape(current: EduAcademic.Data) {
        if (scraping) return
        scope.launch {
            scraping = true
            error = null
            val list = EduAcademic.fetchCourses(context, current) { done, total ->
                scrapeDone = done
                scrapeTotal = total
            }
            scraping = false
            if (list.isNullOrEmpty()) {
                error = "课程明细没抓到：可能未登录教务网页，或网络不通。"
            } else {
                courses = list
            }
        }
    }

    fun refresh() {
        if (loading) return
        scope.launch {
            loading = true
            error = null
            val fetched = EduAcademic.fetch(context)
            if (fetched == null) {
                error = "读取失败：可能未登录教务网页，或网络不通。到「教务服务」里登录一次再回来。"
            } else {
                data = fetched
                scrape(fetched)
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        if (data == null) {
            refresh()
        } else if (courses.isEmpty()) {
            scrape(data!!)
        }
    }

    // 性能：analyze 要遍历整棵学分树并生成提示文案，applyLanguage 还要重建模块表；
    // 抓取进度的 scrapeDone 每完成一个模块就改一次状态，若不 remember 会随进度整页重算。
    val analysis = remember(data, language) { data?.let { EduAcademic.analyze(it, language = language) } }
    val excluded = remember(data, language) {
        data?.let { EduAcademic.excludedModules(it, language) }.orEmpty()
    }
    val shownModules = remember(data, language) {
        data?.let { EduAcademic.applyLanguage(it, language).first }.orEmpty()
    }
    val visibleCourses = remember(courses, excluded) { courses.filter { it.nodeId !in excluded } }
    val plan = remember(visibleCourses) { planByTerm(visibleCourses) }
    val directions = remember(data, visibleCourses) {
        data?.let { directionModules(it, visibleCourses) }.orEmpty()
    }
    // 每个模块的课程筛选结果（模块数 × 课程数的重复扫描，必须缓存）
    val coursesByModule = remember(visibleCourses, query, statusFilter, sortMode) {
        shownModules.associate { it.id to filterCourses(visibleCourses, it.id, query, statusFilter, sortMode) }
    }

    DocumentPageScaffold(title = "学业分析", onBack = onBack) { scrollBehavior, _ ->
        QingdanWidthLimited {
            LazyColumn(
                Modifier.qingdanDocScroll(scrollBehavior),
                contentPadding = qingdanDocPadding(hasSmallTitle = true),
            ) {
                // ── 总进度 ──────────────────────────────
                item {
                    SmallTitle("毕业进度")
                    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                        Column(Modifier.padding(horizontal = 18.dp, vertical = 18.dp)) {
                            if (analysis == null) {
                                Text(
                                    if (loading) "正在读取学业情况…" else "还没有数据",
                                    color = scheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                )
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ProgressRing(analysis.progress, 104.dp)
                                    Spacer(Modifier.width(18.dp))
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.Bottom) {
                                            Text(
                                                EduAcademic.fmt(analysis.totalEarned),
                                                color = scheme.onSurface,
                                                fontSize = 32.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                " / ${EduAcademic.fmt(analysis.totalRequired)} 学分",
                                                color = scheme.onSurfaceVariantSummary,
                                                fontSize = 12.sp,
                                                modifier = Modifier.padding(start = 3.dp, bottom = 6.dp),
                                            )
                                        }
                                        Text(
                                            "还差 ${EduAcademic.fmt(analysis.gap)} 学分毕业",
                                            color = scheme.onSurfaceVariant,
                                            fontSize = 12.5.sp,
                                            modifier = Modifier.padding(top = 2.dp),
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            StatPill("GPA", data?.summary?.gpa?.toString() ?: "—")
                                            StatPill("在读", "${data?.summary?.inProgress ?: 0}")
                                            StatPill("未修", "${data?.summary?.notTaken ?: 0}")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    SmallTitle("外语主修")
                    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Text(
                                "培养方案把英语 / 日语 / 俄语 / 西班牙语四条线都列了 9 学分，实际只走一条。" +
                                    "选了哪条，其它几条就不再算缺口，课程地图里也会隐藏。",
                                color = scheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                            )
                            Spacer(Modifier.height(12.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                EduAcademic.LANGUAGES.forEach { lang ->
                                    FilterChip(lang, language == lang) {
                                        if (language != lang) {
                                            language = lang
                                            EduAcademicPrefs.setLanguage(context, lang)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (analysis != null) {
                    // ── 未来规划 ─────────────────────────
                    item {
                        SmallTitle("接下来怎么排")
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        "还剩 ${analysis.semestersLeft} 个学期",
                                        color = scheme.onSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Spacer(Modifier.weight(1f))
                                    Text(
                                        "每学期约 ${EduAcademic.fmt(analysis.perSemester)} 学分",
                                        color = scheme.primary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                val plan = plan
                                if (plan.isEmpty()) {
                                    Text(
                                        if (scraping) "正在抓课程明细 ${scrapeDone}/${scrapeTotal}…"
                                        else "还没有课程明细，点下面「抓取课程」",
                                        color = scheme.onSurfaceVariantSummary,
                                        fontSize = 12.sp,
                                    )
                                } else {
                                    val maxCredit = plan.maxOf { it.credit }
                                    plan.take(6).forEach { term ->
                                        TermLoadRow(
                                            term = term,
                                            maxCredit = maxCredit,
                                            open = openTerm == term.term,
                                            onClick = {
                                                openTerm = if (openTerm == term.term) null else term.term
                                            },
                                        )
                                    }
                                    plan.firstOrNull { it.isCurrent }?.let { current ->
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            "标亮的是当前学期；条形长度 = 该学期要修的学分。",
                                            color = scheme.onSurfaceVariantActions,
                                            fontSize = 11.sp,
                                        )
                                    }
                                }
                                if (scraping) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "正在抓课程明细 ${scrapeDone}/${scrapeTotal}…",
                                        color = scheme.onSurfaceVariantSummary,
                                        fontSize = 11.5.sp,
                                    )
                                }
                            }
                        }
                    }

                    // 展开的学期课程
                    val open = openTerm
                    if (open != null) {
                        item {
                            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                    Text(
                                        open,
                                        color = scheme.onSurfaceVariant,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(vertical = 8.dp),
                                    )
                                    visibleCourses.filter { it.status != "4" && it.planTerm == open }
                                        .forEach { course ->
                                            CourseRow(course) { detail = course }
                                        }
                                }
                            }
                        }
                    }

                    // ── 方向二选一 ───────────────────────
                    val directions = directions
                    if (directions.size >= 2) {
                        item {
                            SmallTitle("方向二选一")
                            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                    Text(
                                        "专业选修里有两条培养线，选一条走完即可（不是都要修）。",
                                        color = scheme.onSurfaceVariant,
                                        fontSize = 12.sp,
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    directions.forEach { d ->
                                        Row(
                                            Modifier.padding(vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                Modifier
                                                    .size(7.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(scheme.primary),
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                d.name,
                                                color = scheme.onSurface,
                                                fontSize = 14.sp,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                "${d.count} 门 · ${EduAcademic.fmt(d.credit)} 学分",
                                                color = scheme.onSurfaceVariantSummary,
                                                fontSize = 12.sp,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ── 缺口 ────────────────────────────
                    item {
                        SmallTitle("缺口归属")
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                GapRow("必修（跟着培养方案走）", analysis.mandatoryGap, analysis.gap, scheme.error)
                                Spacer(Modifier.height(10.dp))
                                GapRow("选修（自己挑课）", analysis.electiveGap, analysis.gap, scheme.primary)
                            }
                        }
                    }

                    // ── 课程地图 ─────────────────────────
                    item {
                        SmallTitle("课程地图")
                        CourseFilterBar(
                            query = query,
                            onQueryChange = { query = it },
                            status = statusFilter,
                            onStatusChange = { statusFilter = it },
                            sort = sortMode,
                            onSortChange = { sortMode = it },
                        )
                    }
                    if (query.isNotBlank()) {
                        item {
                            val results = searchCourses(visibleCourses, query, statusFilter, sortMode)
                            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                                Column(Modifier.padding(vertical = 6.dp)) {
                                    Text(
                                        if (results.isEmpty()) "没有匹配的课程" else "${results.size} 门匹配",
                                        color = scheme.onSurfaceVariantActions,
                                        fontSize = 11.5.sp,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                    )
                                    results.take(80).forEach { course ->
                                        CourseRow(course) { detail = course }
                                    }
                                }
                            }
                        }
                    } else {
                    item {
                        val all = shownModules.filter { it.id !in excluded }
                        val ids = all.map { it.id }.toSet()
                        val kids = all.groupBy { it.parentId }
                        val roots = all.filter { it.parentId !in ids }
                        val visible = buildList {
                            fun walk(module: EduAcademic.Module, depth: Int) {
                                add(Pair(module, depth))
                                if (module.id in expandedModules) {
                                    kids[module.id].orEmpty().forEach { walk(it, depth + 1) }
                                }
                            }
                            roots.forEach { walk(it, 0) }
                        }
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                            Column(Modifier.padding(vertical = 4.dp)) {
                                visible.forEach { (module, depth) ->
                                    val hasKids = !kids[module.id].isNullOrEmpty()
                                    ModuleBlock(
                                        module = module,
                                        depth = depth,
                                        overrideEarned = if (depth == 0 && module.required <= 0.0) analysis.totalEarned else null,
                                        overrideRequired = if (depth == 0 && module.required <= 0.0) analysis.totalRequired else null,
                                        hasChildren = hasKids,
                                        courses = if (hasKids) emptyList() else {
                                            coursesByModule[module.id].orEmpty()
                                        },
                                        expanded = module.id in expandedModules,
                                        onToggle = {
                                            expandedModules = if (module.id in expandedModules) {
                                                expandedModules - module.id
                                            } else {
                                                expandedModules + module.id
                                            }
                                        },
                                        onOpenCourse = { detail = it },
                                    )
                                }
                            }
                        }
                    }
                }
                }

                // ── 页脚 ────────────────────────────────
                item {
                    if (error != null) {
                        Text(
                            error ?: "",
                            color = scheme.error,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(vertical = 6.dp),
                        )
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            data?.let {
                                "学校统计 " + (it.summary.statTime ?: "—") +
                                    " · 课程 " + visibleCourses.size + " 门"
                            } ?: "",
                            color = scheme.onSurfaceVariantActions,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f),
                        )
                        if (scraping) {
                            Text(
                                "抓取中 ${scrapeDone}/${scrapeTotal}",
                                color = scheme.onSurfaceVariantActions,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(end = 10.dp),
                            )
                        } else if (courses.isEmpty()) {
                            Pill("抓取课程", scheme.primary) { data?.let { scrape(it) } }
                        } else {
                            Pill("刷新", scheme.primary) { refresh() }
                        }
                    }
                }
            }
        }
    }

    detail?.let { course ->
        CourseDetailDialog(course) { detail = null }
    }
}

// ──────────────────────────────── 组件 ────────────────────────────────

@Composable
private fun ProgressRing(progress: Float, size: androidx.compose.ui.unit.Dp) {
    val scheme = NexioTheme.colorScheme
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = 9.dp.toPx()
            drawArc(
                color = scheme.surfaceContainerHigh,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = scheme.primary,
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                useCenter = false,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Text(
            "${(progress * 100).toInt()}%",
            color = scheme.onSurface,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun StatPill(label: String, value: String) {
    val scheme = NexioTheme.colorScheme
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(scheme.surfaceContainerHigh.copy(alpha = 0.7f))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = scheme.onSurfaceVariantSummary, fontSize = 10.sp)
        Spacer(Modifier.width(4.dp))
        Text(value, color = scheme.onSurface, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun Pill(text: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(text, color = color, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun GapRow(label: String, gap: Double, total: Double, tint: Color) {
    val scheme = NexioTheme.colorScheme
    val fraction = if (total > 0) (gap / total).toFloat().coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = scheme.onSurfaceVariant, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
            Text(
                "${EduAcademic.fmt(gap)} 学分",
                color = scheme.onSurface,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(scheme.surfaceContainerHigh),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(tint),
            )
        }
    }
}

/** 一个学期的负荷（未修 + 在读按计划学期聚合）。 */
private data class TermPlan(val term: String, val count: Int, val credit: Double, val isCurrent: Boolean)

private fun planByTerm(courses: List<EduAcademic.Course>): List<TermPlan> {
    val current = EduAcademic.termLabel(
        run {
            val now = java.time.LocalDate.now()
            val startYear = if (now.monthValue >= 9) now.year else now.year - 1
            "$startYear-${startYear + 1}"
        },
        if (java.time.LocalDate.now().monthValue in 2..8) "12" else "3",
    )
    return courses
        .filter { it.status == "1" || it.status == "3" }
        .filter { it.planTerm.isNotBlank() }
        .groupBy { it.planTerm }
        .map { (term, list) ->
            TermPlan(
                term = term,
                count = list.size,
                credit = list.sumOf { it.credit },
                isCurrent = term == current,
            )
        }
        .sortedBy { it.term }
}

@Composable
private fun TermLoadRow(term: TermPlan, maxCredit: Double, open: Boolean, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                term.term,
                color = if (term.isCurrent) scheme.primary else scheme.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = if (term.isCurrent) FontWeight.Medium else FontWeight.Normal,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${term.count} 门 · ${EduAcademic.fmt(term.credit)} 学分",
                color = scheme.onSurfaceVariantSummary,
                fontSize = 11.5.sp,
            )
            Text(
                if (open) " ▴" else " ▾",
                color = scheme.onSurfaceVariantActions,
                fontSize = 11.sp,
            )
        }
        Spacer(Modifier.height(5.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(50))
                .background(scheme.surfaceContainerHigh),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(if (maxCredit > 0) (term.credit / maxCredit).toFloat() else 0f)
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (term.isCurrent) scheme.primary else scheme.primary.copy(alpha = 0.45f)),
            )
        }
    }
}

@Composable
private fun CourseRow(course: EduAcademic.Course, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    val (dot, statusText) = when {
        course.failed -> scheme.error to "未通过"
        course.passed -> scheme.primary to (course.score.ifBlank { "已通过" })
        course.inProgress -> Color(0xFFF0A020) to "在读"
        else -> scheme.onSurfaceVariantActions to "未修"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(RoundedCornerShape(50)).background(dot))
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(course.name, color = scheme.onSurface, fontSize = 13.5.sp)
            val sub = buildList {
                add("${EduAcademic.fmt(course.credit)} 学分")
                course.planTerm.takeIf { it.isNotBlank() }?.let { add(it) }
                course.kind.takeIf { it.isNotBlank() }?.let { add(it) }
            }.joinToString(" · ")
            Text(sub, color = scheme.onSurfaceVariantSummary, fontSize = 11.sp)
        }
        Text(statusText, color = dot, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ModuleBlock(
    module: EduAcademic.Module,
    depth: Int,
    overrideEarned: Double? = null,
    overrideRequired: Double? = null,
    hasChildren: Boolean,
    courses: List<EduAcademic.Course>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenCourse: (EduAcademic.Course) -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val indent = (depth * 16).dp
    val shownRequired = overrideRequired ?: module.required
    val shownEarned = overrideEarned ?: module.earned
    val fraction = if (shownRequired > 0) (shownEarned / shownRequired).toFloat().coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(start = 16.dp + indent, end = 16.dp)
                .padding(vertical = if (depth == 0) 12.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        module.name,
                        color = if (depth == 0) scheme.onSurface else scheme.onSurfaceVariant,
                        fontSize = if (depth == 0) 14.sp else 13.sp,
                        fontWeight = if (depth == 0) FontWeight.Medium else FontWeight.Normal,
                    )
                    if (!hasChildren && courses.isNotEmpty()) {
                        Text(
                            "  ${courses.size} 门",
                            color = scheme.onSurfaceVariantActions,
                            fontSize = 10.5.sp,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
                Spacer(Modifier.height(if (depth == 0) 6.dp else 4.dp))
                Box(
                    Modifier
                        .fillMaxWidth(if (depth == 0) 0.86f else 0.6f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(scheme.surfaceContainerHigh),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (module.satisfied) scheme.primary else scheme.primary.copy(alpha = 0.5f)),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                "${EduAcademic.fmt(shownEarned)} / ${EduAcademic.fmt(shownRequired)}",
                color = scheme.onSurfaceVariantSummary,
                fontSize = 11.5.sp,
            )
            Text(
                if (expanded) " ▴" else " ▾",
                color = scheme.onSurfaceVariantActions,
                fontSize = 11.sp,
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(180)) + fadeIn(tween(120)),
            exit = shrinkVertically(tween(150)) + fadeOut(tween(100)),
        ) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)) {
                if (hasChildren) {
                    Text(
                        "展开看下面的子模块",
                        color = scheme.onSurfaceVariantActions,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                } else if (courses.isEmpty()) {
                    Text(
                        "这一模块暂无课程明细（或还没抓取）",
                        color = scheme.onSurfaceVariantActions,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                } else {
                    courses.sortedWith(compareBy({ it.planTerm }, { it.name })).forEach { course ->
                        CourseRow(course) { onOpenCourse(course) }
                    }
                }
            }
        }
    }
}

private data class Direction(val name: String, val count: Int, val credit: Double)

private fun directionModules(data: EduAcademic.Data, courses: List<EduAcademic.Course>): List<Direction> {
    val parent = data.modules.firstOrNull { it.name.contains("专业选修") }
    val children = data.modules.filter { it.parentId == parent?.id }
    return children.map { module ->
        val list = courses.filter { it.nodeId == module.id }
        Direction(module.name, list.size, list.sumOf { it.credit })
    }
}

/** 课程详情：不用跳页，底部弹一张卡，把 12 个字段摊开。 */
@Composable
private fun CourseDetailDialog(course: EduAcademic.Course, onDismiss: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(scheme.surfaceContainer)
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        course.name,
                        color = scheme.onSurface,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                when {
                                    course.failed -> scheme.error.copy(alpha = 0.14f)
                                    course.passed -> scheme.primary.copy(alpha = 0.14f)
                                    course.inProgress -> Color(0xFFF0A020).copy(alpha = 0.16f)
                                    else -> scheme.surfaceContainerHigh
                                },
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            when {
                                course.failed -> "未通过 ${course.score}"
                                course.passed -> "已通过 ${course.score}"
                                course.inProgress -> "在读"
                                else -> "未修"
                            },
                            color = when {
                                course.failed -> scheme.error
                                course.passed -> scheme.primary
                                course.inProgress -> Color(0xFFF0A020)
                                else -> scheme.onSurfaceVariant
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                DetailLine("课程号", course.kch.ifBlank { "—" })
                DetailLine("学分", EduAcademic.fmt(course.credit))
                DetailLine("课程性质", course.kind.ifBlank { "—" })
                DetailLine("课程类别", course.category.ifBlank { "—" })
                DetailLine("学时", course.hours.ifBlank { "—" })
                DetailLine("计划学期", course.planTerm.ifBlank { "—" })
                DetailLine("实际修读", course.realTerm.ifBlank { "—" })
                DetailLine("绩点", course.gpa?.toString() ?: "—")
                DetailLine("计划内", if (course.inPlan) "是" else "否（计划外）")
                Spacer(Modifier.height(16.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.primary.copy(alpha = 0.12f))
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("知道了", color = scheme.primary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    val scheme = NexioTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, color = scheme.onSurfaceVariantSummary, fontSize = 12.sp, modifier = Modifier.width(76.dp))
        Text(value, color = scheme.onSurface, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
    }
}

// ──────────────────────────────── 筛选 / 排序 / 搜索 ────────────────────────────────

enum class EduCourseStatus(val label: String) {
    ALL("全部"), NOT_TAKEN("未修"), IN_PROGRESS("在读"), PASSED("通过"), FAILED("未通过"),
}

enum class EduCourseSort(val label: String) {
    TERM("按学期"), CREDIT("按学分"), NAME("按名称"), STATUS("按状态"),
}

private fun matchesStatus(course: EduAcademic.Course, status: EduCourseStatus): Boolean = when (status) {
    EduCourseStatus.ALL -> true
    EduCourseStatus.NOT_TAKEN -> course.notTaken
    EduCourseStatus.IN_PROGRESS -> course.inProgress
    EduCourseStatus.PASSED -> course.passed
    EduCourseStatus.FAILED -> course.failed
}

private fun sortCourses(list: List<EduAcademic.Course>, sort: EduCourseSort): List<EduAcademic.Course> =
    when (sort) {
        EduCourseSort.TERM -> list.sortedWith(compareBy({ it.planTerm }, { it.name }))
        EduCourseSort.CREDIT -> list.sortedByDescending { it.credit }
        EduCourseSort.NAME -> list.sortedBy { it.name }
        EduCourseSort.STATUS -> list.sortedWith(compareBy({ it.status }, { it.planTerm }))
    }

private fun filterCourses(
    all: List<EduAcademic.Course>,
    nodeId: String,
    query: String,
    status: EduCourseStatus,
    sort: EduCourseSort,
): List<EduAcademic.Course> {
    val q = query.trim()
    return sortCourses(
        all.filter { it.nodeId == nodeId }
            .filter { matchesStatus(it, status) }
            .filter { q.isBlank() || it.name.contains(q, ignoreCase = true) || it.kch.contains(q, ignoreCase = true) },
        sort,
    )
}

private fun searchCourses(
    all: List<EduAcademic.Course>,
    query: String,
    status: EduCourseStatus,
    sort: EduCourseSort,
): List<EduAcademic.Course> {
    val q = query.trim()
    return sortCourses(
        all.filter { matchesStatus(it, status) }
            .filter { q.isBlank() || it.name.contains(q, ignoreCase = true) || it.kch.contains(q, ignoreCase = true) },
        sort,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseFilterBar(
    query: String,
    onQueryChange: (String) -> Unit,
    status: EduCourseStatus,
    onStatusChange: (EduCourseStatus) -> Unit,
    sort: EduCourseSort,
    onSortChange: (EduCourseSort) -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    Column(Modifier.padding(bottom = 8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(scheme.surfaceContainerHigh.copy(alpha = 0.6f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("⌕", color = scheme.onSurfaceVariantActions, fontSize = 14.sp)
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = scheme.onSurface),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(scheme.primary),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text("搜课程名或课程号", color = scheme.onSurfaceVariantActions, fontSize = 13.sp)
                    }
                    inner()
                },
            )
            if (query.isNotEmpty()) {
                Text(
                    "✕",
                    color = scheme.onSurfaceVariantActions,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onQueryChange("") }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            EduCourseStatus.entries.forEach { option ->
                FilterChip(option.label, option == status) { onStatusChange(option) }
            }
            Spacer(Modifier.width(2.dp))
            EduCourseSort.entries.forEach { option ->
                FilterChip(option.label, option == sort) { onSortChange(option) }
            }
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) scheme.primary else scheme.surfaceContainerHigh.copy(alpha = 0.6f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            label,
            color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        )
    }
}
