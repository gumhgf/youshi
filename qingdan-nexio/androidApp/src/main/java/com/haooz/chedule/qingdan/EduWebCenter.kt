package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.data.platform.showToast
import com.haooz.chedule.ui.activities.eduimport.WebViewScreen
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.text.material.Text
import com.haooz.chedule.ui.web.WebHost
import com.haooz.chedule.ui.web.evaluateJavascriptAwait
import com.haooz.chedule.ui.web.rememberAndroidWebHost
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * 教务中心（v0.6.2）：**不再自绘教务界面**，直接套用自带「教务系统导入」的网页外壳
 * （[WebViewScreen] + `AndroidWebHost`，与课表导入同一条链路、同一个 WebView Cookie
 * 容器），让用户在本校教务网页里**自己手动登录**，再由页面内 XHR 同源取数、
 * 原生渲染结果。
 *
 * 为什么不用原来的 OkHttp 通道（`EduSession.fetchGrades` 那一套）：
 * 学校走 sdp.lyu.edu.cn 的 WebVPN，接口路径被网关改写、且要求页面上下文 /
 * Referer / UA 绑定，原生 OkHttp 请求会被判未登录（HTTP 200 + 登录页），
 * 这正是 v0.6.0「登录页 DOM 未联调、成绩没解析成功」的根因。改成在 WebView 里
 * 用 XHR 同源取数，天然带上页面 Cookie、经网关改写，行为与用户手点页面一致。
 *
 * 红线：只在页面内发 XHR + 解析，不改动课表导入链路、不改课程模型、不写数据库。
 */

/**
 * 正方登录页（经 WebVPN 改写后的直达地址）。直接落到这个页面，用户就用
 * 学号 + 密码在本校教务自己的登录页上手动登录，跳过 WebVPN 工作台的
 * 「应用没有权限 / 身份验证尝试不受信任」那一跳。
 */
private const val JW_LOGIN_DIRECT =
    "https://sdp.lyu.edu.cn/https/webvpn3146b55e2aeee09087ebc4ebe6dbd770/jwglxt/xtgl/login_slogin.html"

/** 教务网页中心的模块定义（每个模块 = 一个网页入口 + 一段同源取数）。 */
enum class EduWebModule(
    val title: String,
    /** WebView 起始地址：与课表导入同一个 WebVPN 入口，登录后再进教务内页。 */
    val entryUrl: String,
    /** 悬浮条副标题。 */
    val hint: String,
    /** 读取按钮文案。 */
    val actionText: String,
    /** 相对教务根（形如 …/jwglxt/）的接口路径。 */
    val relPath: String,
    /** 额外固定表单字段（成绩需要课程性质筛选）。 */
    val extraForm: Map<String, String> = emptyMap(),
) {
    EXAMS(
        title = "考试信息",
        entryUrl = JW_LOGIN_DIRECT,
        hint = "先在网页里用学号密码登录教务，再点下方按钮读取考试安排与考场",
        actionText = "读取考试信息",
        relPath = "kwgl/kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358105",
    ),
    GRADES(
        title = "成绩查询",
        entryUrl = JW_LOGIN_DIRECT,
        hint = "先在网页里用学号密码登录教务，再点下方按钮读取成绩与学分绩点",
        actionText = "读取成绩",
        relPath = "cjcx/cjcx_cxXsgrcj.html?doType=query&gnmkdm=N305005",
    ),
}

/** 一条结果行（考试/成绩共用同一渲染壳，字段由模块映射）。 */
private data class EduWebRow(
    val title: String,
    val primary: String,
    val secondary: String,
    val term: String,
    /** 百分制分数（等级制课程为 null），用来画单科进度条。 */
    val score: Double? = null,
    val credit: Double? = null,
    val gpa: Double? = null,
    val failed: Boolean = false,
)

private data class EduWebFetchResult(
    val rows: List<EduWebRow> = emptyList(),
    /** 结构化条目（仅 JSON 通道有；成绩模块据此落库）。 */
    val itemsJson: org.json.JSONArray? = null,
    val failure: String? = null,
    val stage: String = "",
    val rawSample: String = "",
    val fetchedAt: Long = 0L,
    val fromCache: Boolean = false,
)

@Composable
fun EduWebCenterPage(
    module: EduWebModule,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf<WebHost?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<EduWebFetchResult?>(null) }
    var analysis by remember { mutableStateOf<EduAnalysis?>(null) }
    val backdrop = rememberLayerBackdrop()

    // 成绩是本地化资产：进来先端库里的明细 + 分析，没网/没登录也能看（0.6.3）
    LaunchedEffect(module) {
        if (module == EduWebModule.GRADES) {
            val local = runCatching { EduGradeRepo.loadGrades(context) }.getOrDefault(emptyList())
            if (local.isNotEmpty()) {
                analysis = EduGradeAnalysis.analyze(local)
                if (result == null) {
                    val lastSync = runCatching { EduGradeRepo.snapshots(context) }
                        .getOrDefault(emptyList()).firstOrNull()?.fetchedAt ?: 0L
                    result = EduWebFetchResult(
                        rows = gradesToRows(local),
                        stage = "local",
                        fetchedAt = lastSync,
                        fromCache = true,
                    )
                }
            }
        }
        val cached = EduRowCache.load(context, module)
        if (cached != null && result == null) {
            result = EduWebFetchResult(
                rows = cached.first,
                stage = "cache",
                fetchedAt = cached.second,
                fromCache = true,
            )
        }
    }

    fun read() {
        val h = host
        if (h == null) {
            showToast("网页还没准备好，稍等一下再试", true)
            return
        }
        if (busy) return
        busy = true
        scope.launch {
            val raw = h.evaluateJavascriptAwait(eduFetchJs(module), 35_000L)
            busy = false
            val fetched = EduWebPayload.decode(raw, module)
            // 无论成败都留一份原文，便于 adb 拉回定位（私有目录，不进备份包）
            runCatching {
                File(context.filesDir, "edu_web_${module.name.lowercase()}_raw.txt")
                    .writeText(fetched.rawSample)
            }
            var shown = fetched
            if (module == EduWebModule.GRADES && fetched.failure == null &&
                (fetched.itemsJson?.length() ?: 0) > 0
            ) {
                val parsed = EduSession.parseItems(fetched.itemsJson)
                if (parsed.isNotEmpty()) {
                    val analysed = EduGradeAnalysis.analyze(parsed)
                    runCatching {
                        EduGradeRepo.saveGrades(context, parsed)
                        EduGradeRepo.recordSnapshot(context, analysed)
                    }.onFailure { showToast("成绩写入本地失败：${it.message}", true) }
                    analysis = analysed
                    // 行文本改由库里那份模型生成：网页 JSON 与本地展示永远同一口径
                    shown = fetched.copy(rows = gradesToRows(parsed))
                }
            }
            if (fetched.failure == null && fetched.rows.isNotEmpty()) {
                EduRowCache.save(context, module, shown.rows)
            }
            result = shown
            if (fetched.failure == null && fetched.rows.isEmpty()) {
                showToast("没有读到${module.title}（可能是本学期还没有数据）")
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        WebViewScreen(
            schoolName = "教务 · 临沂大学",
            resourceFolder = "",
            adapterId = "",
            importUrl = module.entryUrl,
            assetJsPath = null,
            webContentBackdrop = backdrop,
            initialDesktopMode = true,
            onBack = onBack,
            onImportComplete = {},
            dockTitle = "教务",
            dockSubtitle = module.hint,
            primaryActionText = if (busy) "正在读取…" else module.actionText,
            primaryActionEnabled = !busy,
            onPrimaryAction = { read() },
            onHostReady = { host = it },
            webHostFactory = { config, events -> rememberAndroidWebHost(config, events) },
        )

        val shown = result
        if (shown != null) {
            EduResultOverlay(
                module = module,
                result = shown,
                analysis = analysis,
                onClose = { result = null },
                onRetry = {
                    result = null
                    read()
                },
            )
        }
    }
}

/** 结果页（原生渲染，样式沿用文档页口径）。 */
@Composable
private fun EduResultOverlay(
    module: EduWebModule,
    result: EduWebFetchResult,
    analysis: EduAnalysis?,
    onClose: () -> Unit,
    onRetry: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    // 按学期倒序分组；只有被展开的学期才会真正把行塞进 LazyColumn（成绩一多不能一次性铺开）
    val termGroups = remember(result.rows) {
        result.rows.groupBy { it.term }.entries.sortedByDescending { termOrder(it.key) }
    }
    var expandedTerms by remember(result.rows) {
        mutableStateOf(setOf(termGroups.firstOrNull()?.key ?: ""))
    }
    val listState = rememberLazyListState()
    var pendingTerm by remember(result.rows) { mutableStateOf<String?>(null) }

    // 概况里的「挂科 N 门 · 查看」和挂科块里的条目都要能把人送到那一学期，
    // 否则「可点」只是视觉上的：只展开不滚动，用户还停在原来的位置。
    fun jumpTo(term: String) {
        expandedTerms = setOf(term)
        pendingTerm = term
    }
    LaunchedEffect(pendingTerm, result.rows) {
        val target = pendingTerm ?: return@LaunchedEffect
        val index = termGroups.indexOfFirst { it.key == target }
        if (index >= 0) {
            // 前面的固定块：概况卡 + 「共 N 门」 + 挂科块（未挂科时少一块）
            val base = 1 + 1 + if (analysis?.failed?.isNotEmpty() == true) 1 else 0
            listState.animateScrollToItem((base + index).coerceAtLeast(0))
        }
        pendingTerm = null
    }

    DocumentPageScaffold(title = module.title, onBack = onClose) { scrollBehavior, _ ->
        QingdanWidthLimited {
            LazyColumn(
                Modifier.qingdanDocScroll(scrollBehavior),
                state = listState,
                contentPadding = qingdanDocPadding(hasSmallTitle = true),
            ) {
                val failure = result.failure
                if (failure != null) {
                    item {
                        SmallTitle("没读出来")
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                            Column(Modifier.padding(16.dp)) {
                                Text(failure, color = scheme.onSurface, fontSize = 14.sp)
                                Spacer(Modifier.height(6.dp))
                                Text("阶段：${result.stage}", color = scheme.onSurfaceVariant, fontSize = 12.sp)
                                Spacer(Modifier.height(10.dp))
                                Row {
                                    EduTinyButton("重试", onRetry)
                                    Spacer(Modifier.width(10.dp))
                                    EduTinyButton("收起") { onClose() }
                                }
                            }
                        }
                        if (result.rawSample.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            SmallTitle("页面返回（前 600 字，便于定位）")
                            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                                Text(
                                    result.rawSample.take(600),
                                    color = scheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                } else if (result.rows.isEmpty()) {
                    item {
                        Text(
                            "还没有读到${module.title}。",
                            color = scheme.onSurfaceVariant,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                } else {
                    if (module == EduWebModule.GRADES && analysis != null) {
                        item {
                            EduAnalysisCard(analysis) { term -> jumpTo(term) }
                        }
                    }
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                buildString {
                                    append("共 ${result.rows.size} 门")
                                    if (result.fetchedAt > 0L) {
                                        append(" · ")
                                        append(if (result.fromCache) "上次同步 " else "同步于 ")
                                        append(formatSyncTime(result.fetchedAt))
                                    }
                                },
                                color = scheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "重新读取",
                                color = scheme.primary,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .clickable { onRetry() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                    if (module == EduWebModule.GRADES && analysis != null && analysis.failed.isNotEmpty()) {
                        item {
                            EduFailedSection(analysis) { term -> jumpTo(term) }
                        }
                    }
                    termGroups.forEach { (term, termRows) ->
                        val expanded = term in expandedTerms
                        item(key = "head-$term") {
                            EduTermHeader(
                                term = term,
                                rows = termRows,
                                expanded = expanded,
                                onToggle = {
                                    expandedTerms = if (expanded) expandedTerms - term else expandedTerms + term
                                },
                            )
                        }
                        if (expanded) {
                            termRows.forEachIndexed { index, row ->
                                item(key = "row-$term-$index") {
                                    EduRowCard(
                                        row = row,
                                        first = index == 0,
                                        last = index == termRows.lastIndex,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 学期标题（可点开合）。GPA 与门数常驻可见，不展开也知道这学期什么水平。 */
@Composable
private fun EduTermHeader(
    term: String,
    rows: List<EduWebRow>,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val credits = rows.sumOf { it.credit ?: 0.0 }
    val gpaPairs = rows.mapNotNull { r -> r.gpa?.let { it to (r.credit ?: 0.0) } }.filter { it.second > 0.0 }
    val gpa = if (gpaPairs.isEmpty()) null
    else gpaPairs.sumOf { (v, c) -> v * c } / gpaPairs.sumOf { it.second }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onToggle() }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (expanded) "▾" else "▸",
            color = scheme.onSurfaceVariant,
            fontSize = 12.sp,
            modifier = Modifier.width(14.dp),
        )
        Text(
            term.ifBlank { "未标注学期" },
            color = scheme.onSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Text(
            buildString {
                append("${rows.size} 门")
                if (credits > 0.0) append(" · ${EduGradeAnalysis.fmt(credits, 1)} 学分")
                gpa?.let { append(" · GPA ${EduGradeAnalysis.fmt(it)}") }
            },
            color = scheme.onSurfaceVariantSummary,
            fontSize = 11.5.sp,
        )
    }
}

/** 一行 = 一张小卡；靠 first/last 把同组行的圆角拼成一整块。 */
@Composable
private fun EduRowCard(row: EduWebRow, first: Boolean, last: Boolean) {
    val scheme = NexioTheme.colorScheme
    val shape = when {
        first && last -> RoundedCornerShape(16.dp)
        first -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
        last -> RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
        else -> RoundedCornerShape(0.dp)
    }
    Column(Modifier.fillMaxWidth().clip(shape).background(scheme.surfaceContainer)) {
        EduRowView(row)
        if (!last) {
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(scheme.dividerLine))
        }
    }
}

/** 挂科与重修单独成块：既是提醒，也能点进去看是哪一学期。 */
@Composable
private fun EduFailedSection(analysis: EduAnalysis, onPick: (String) -> Unit) {
    val scheme = NexioTheme.colorScheme
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("挂科与重修", color = scheme.error, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f))
                Text("${analysis.failed.size} 门", color = scheme.onSurfaceVariantSummary, fontSize = 11.5.sp)
            }
            analysis.failed.forEach { g ->
                val score = EduGradeAnalysis.scoreOf(g)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onPick(g.termLabel) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(g.kcmc, color = scheme.onSurface, fontSize = 13.5.sp)
                        Text(
                            buildString {
                                append(g.termLabel)
                                if (g.xf.isNotBlank()) append(" · ${g.xf} 学分")
                                if (g.isMakeupOrRetake) append(" · 补考/重修")
                            },
                            color = scheme.onSurfaceVariantSummary,
                            fontSize = 11.sp,
                        )
                    }
                    Text(
                        if (score != null) EduGradeAnalysis.fmt(score, 0) else g.cj.ifBlank { "—" },
                        color = scheme.error,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(" ›", color = scheme.onSurfaceVariantSummary, fontSize = 13.sp)
                }
            }
        }
    }
}

/** 学期名 → 排序键（学年 4 位 × 10 + 学期序号），文本直接比会错。 */
private fun termOrder(term: String): Int {
    val year = Regex("(\\d{4})").find(term)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    val quarter = when {
        term.contains("第三学期") || term.contains("第 16 学期") -> 3
        term.contains("第二学期") || term.contains("第 12 学期") -> 2
        else -> 1
    }
    return year * 10 + quarter
}

/** 把本地明细转成与网页通道同口径的行文本（同一个渲染壳，两种来源看起来一致）。 */
private fun gradesToRows(grades: List<EduGrade>): List<EduWebRow> = grades.map { g ->
    val scoreValue = EduGradeAnalysis.scoreOf(g)
    EduWebRow(
        title = g.kcmc.ifBlank { "（未命名课程）" },
        primary = buildList {
            val score = g.cj.ifBlank { g.bfzcj }
            if (score.isNotBlank()) add("成绩 $score")
            if (g.xf.isNotBlank()) add("学分 ${g.xf}")
            if (g.jd.isNotBlank()) add("绩点 ${g.jd}")
        }.joinToString(" · "),
        secondary = buildList {
            val nature = g.kcxzmc.ifBlank { g.kclbmc }
            if (nature.isNotBlank()) add(nature)
            if (g.jsxm.isNotBlank()) add(g.jsxm)
            if (g.khfsmc.isNotBlank()) add(g.khfsmc)
            if (g.isMakeupOrRetake) add("补考/重修")
        }.joinToString(" · "),
        term = g.termLabel,
        score = scoreValue,
        credit = g.creditValue.takeIf { it > 0.0 },
        gpa = g.jd.toDoubleOrNull(),
        failed = g.isFail,
    )
}

/** 教务页里给成绩模块加的一段小标题分组（与 SmallTitle 同口径，但允许右侧挂小字）。 */
@Composable
private fun EduMiniHeader(text: String, trailing: String? = null) {
    val scheme = NexioTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text,
            color = scheme.onSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        if (!trailing.isNullOrBlank()) {
            Text(trailing, color = scheme.onSurfaceVariantSummary, fontSize = 11.5.sp)
        }
    }
}

/**
 * 成绩分析卡（0.6.3）。
 *
 * 只呈现**能从本地明细算出来**的东西：加权 GPA / 加权均分 / 学分与门数 / 学期走势 /
 * 学分构成 / 挂科与重修。排名、班级位次这类教务没开放的数据一律不画——
 * 画了就是假数据，比不画更糟。
 */
@Composable
private fun EduAnalysisCard(a: EduAnalysis, onPickTerm: (String) -> Unit) {
    val scheme = NexioTheme.colorScheme
    Column {
        SmallTitle("学业概况")
        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    EduStatCell("加权 GPA", EduGradeAnalysis.fmt(a.weightedGpa), Modifier.weight(1f))
                    EduStatCell("加权均分", EduGradeAnalysis.fmt(a.weightedScore, 1), Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth()) {
                    EduStatCell("总学分", EduGradeAnalysis.fmt(a.totalCredits, 1), Modifier.weight(1f))
                    EduStatCell("课程门数", a.total.toString(), Modifier.weight(1f))
                }
                val targetNote = targetNote(a)
                if (targetNote != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(targetNote, color = scheme.onSurfaceVariant, fontSize = 12.5.sp)
                }
                if (a.failed.isNotEmpty() || a.retakes.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    // 挂科给成可点的入口：直接跳到那一学期，而不是一行不可交互的红字
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(scheme.error.copy(alpha = 0.10f))
                            .clickable { a.failed.firstOrNull()?.let { onPickTerm(it.termLabel) } }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            buildString {
                                if (a.failed.isNotEmpty()) append("挂科 ${a.failed.size} 门")
                                if (a.retakes.isNotEmpty()) {
                                    if (a.failed.isNotEmpty()) append(" · ")
                                    append("补考/重修 ${a.retakes.size} 门")
                                }
                            },
                            color = scheme.error,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        Text("查看 ›", color = scheme.error, fontSize = 12.5.sp)
                    }
                }
            }
        }

        if (a.terms.size > 1) {
            EduMiniHeader("学期走势", "按学期加权 GPA")
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    a.terms.forEach { term ->
                        EduBarRow(
                            label = term.termLabel,
                            value = term.weightedGpa,
                            max = 4.0,
                            valueText = EduGradeAnalysis.fmt(term.weightedGpa),
                            caption = "${EduGradeAnalysis.fmt(term.credits, 1)} 学分 · ${term.count} 门",
                        )
                    }
                }
            }
        }

        if (a.creditsByNature.isNotEmpty()) {
            EduMiniHeader("学分构成")
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    a.creditsByNature.forEach { (nature, credits) ->
                        EduBarRow(
                            label = nature,
                            value = credits,
                            max = a.totalCredits,
                            valueText = EduGradeAnalysis.fmt(credits, 1),
                            caption = null,
                        )
                    }
                }
            }
        }
    }
}

/** 目标反推的一句人话；没有绩点数据或已达标时返回 null/达标文案。 */
private fun targetNote(a: EduAnalysis): String? {
    val need = a.creditsToTarget ?: return null
    if (need <= 0.0) return "加权 GPA 已达到 ${EduGradeAnalysis.fmt(a.target, 1)}。"
    return "若剩余课程全拿满绩点，再修约 ${EduGradeAnalysis.fmt(need, 1)} 学分可把加权 GPA 提到 " +
        "${EduGradeAnalysis.fmt(a.target, 1)}。"
}

@Composable
private fun EduStatCell(label: String, value: String, modifier: Modifier = Modifier) {
    val scheme = NexioTheme.colorScheme
    Column(modifier) {
        Text(value, color = scheme.onSurface, fontSize = 22.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(2.dp))
        Text(label, color = scheme.onSurfaceVariant, fontSize = 11.5.sp)
    }
}

@Composable
private fun EduBarRow(label: String, value: Double?, max: Double, valueText: String, caption: String?) {
    val scheme = NexioTheme.colorScheme
    val fraction = if (value == null || max <= 0.0) 0f else (value / max).coerceIn(0.0, 1.0).toFloat()
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                color = scheme.onSurface,
                fontSize = 12.5.sp,
                modifier = Modifier.weight(1f),
            )
            if (caption != null) {
                Text(caption, color = scheme.onSurfaceVariantSummary, fontSize = 11.sp)
                Spacer(Modifier.width(8.dp))
            }
            Text(valueText, color = scheme.onSurface, fontSize = 12.5.sp)
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(scheme.dividerLine),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(scheme.primary),
            )
        }
    }
}

@Composable
private fun EduRowView(row: EduWebRow) {
    val scheme = NexioTheme.colorScheme
    val score = row.score
    val tone = when {
        row.failed -> scheme.error
        score != null && score >= 90.0 -> scheme.primary
        else -> scheme.primary
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                row.title.ifBlank { "（未命名）" },
                color = scheme.onSurface,
                fontSize = if (score != null) 15.sp else 15.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            if (score != null) {
                Text(
                    EduGradeAnalysis.fmt(score, 0),
                    color = tone,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(" /100", color = scheme.onSurfaceVariantSummary, fontSize = 10.5.sp)
            }
        }
        if (score != null) {
            Spacer(Modifier.height(7.dp))
            // 单科进度条：一眼看出这门拿了多少分、离及格线还差多少
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(scheme.dividerLine),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth((score / 100.0).toFloat().coerceIn(0f, 1f))
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(tone),
                )
                // 60 分及格刻度
                Box(
                    Modifier
                        .fillMaxWidth(0.6f)
                        .height(6.dp),
                ) {
                    Box(
                        Modifier
                            .align(Alignment.CenterEnd)
                            .width(1.dp)
                            .height(6.dp)
                            .background(scheme.surfaceContainer),
                    )
                }
            }
        } else if (row.primary.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(row.primary, color = scheme.onSurface, fontSize = 13.sp)
        }
        val meta = buildList {
            row.credit?.let { add("${EduGradeAnalysis.fmt(it, 1)} 学分") }
            row.gpa?.let { add("绩点 ${EduGradeAnalysis.fmt(it)}") }
            if (row.secondary.isNotBlank()) add(row.secondary)
        }
        if (meta.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                meta.joinToString(" · "),
                color = if (row.failed) scheme.error else scheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun EduTinyButton(text: String, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(scheme.primary)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = scheme.onPrimary, fontSize = 13.sp)
    }
}

// ────────────────────────────── 页面内取数 JS ──────────────────────────────

/**
 * 生成「在教务页里同源读取 + 解析」的 JS。
 *
 * 约定：**同步** XHR（阻塞脚本线程、不卡 Compose 主线程），一次
 * `evaluateJavascript` 就把结果字符串带回来，省掉轮询与 Promise 桥。
 * 所有异常都兜成 `{ok:false,stage}`，绝不让 WebView 抛未捕获异常。
 */
private fun eduFetchJs(module: EduWebModule): String {
    // 成绩要把**所有**学期都扫一遍：正方 cjcx 的空 xnm/xqm 在部分部署（含临沂）只回
    // 当前学期，靠空参拿不全，只能按「学年 × 学期」穷举。学号入学年推断不可靠，于是
    // 从当前学年往前推 5 个学年（10 个学期）——专升本/延毕也在范围内；多余的学年
    // 只会回空列表，代价是几次同源 XHR。
    // 考试仍按「本学期 + 相邻学期」查（考试表按学期组织，历史考试没有查询价值）。
    val terms = if (module == EduWebModule.GRADES) allTermsJson() else currentTermsJson()
    val extra = module.extraForm.entries.joinToString("") { "+\"&${it.key}=${it.value}\"" }
    return """
(function(){
  function jwBase(){
    var m = location.href.match(/^(.*\/jwglxt\/)/);
    if (m) return m[1];
    var as = document.querySelectorAll("a[href*='/jwglxt/']");
    for (var i = 0; i < as.length; i++) {
      var h = as[i].href || "";
      var j = h.indexOf("/jwglxt/");
      if (j >= 0) return h.substring(0, j + 8) + "/";
    }
    return null;
  }
  function post(url, body){
    var x = new XMLHttpRequest();
    x.open("POST", url, false);
    x.setRequestHeader("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
    x.setRequestHeader("X-Requested-With", "XMLHttpRequest");
    x.send(body);
    return x.responseText || "";
  }
  function tableRows(html){
    var doc = new DOMParser().parseFromString(html, "text/html");
    var trs = doc.querySelectorAll("table tr");
    if (trs.length <= 1) return null;
    var head = [];
    var ths = trs[0].querySelectorAll("th,td");
    for (var i = 0; i < ths.length; i++) head.push((ths[i].textContent || "").replace(/\s+/g, " ").trim());
    var out = [];
    for (var k = 1; k < trs.length; k++) {
      var tds = trs[k].querySelectorAll("td");
      if (tds.length < 3) continue;
      var cells = [];
      for (var q = 0; q < tds.length; q++) {
        cells.push((tds[q].textContent || "").replace(/\s+/g, " ").trim());
      }
      out.push({ cells: cells, head: head });
    }
    return out;
  }
  try {
    var base = jwBase();
    if (!base) return JSON.stringify({ ok: false, stage: "no-jwglxt-base", url: document.URL });
    var terms = $terms;
    var all = [];
    var samples = [];
    var anyOk = false;
    var lastStage = "empty";
    var emptyStreak = 0;
    for (var t = 0; t < terms.length; t++) {
      // 从最新往旧扫：连着 4 个学期没数据就认定入学前的年份，停手（省 6 次左右请求）
      if (terms.length > 2 && emptyStreak >= 4) break;
      var body = "xnm=" + terms[t].xnm + "&xqm=" + terms[t].xqm + "$extra" +
        "&queryModel.showCount=100&queryModel.currentPage=1" +
        "&queryModel.sortName=&queryModel.sortOrder=asc&_search=false&nd=" +
        (new Date().getTime()) + "&time=1";
      var txt = "";
      try { txt = post(base + "${module.relPath}", body); }
      catch (e) { lastStage = "xhr:" + String(e); continue; }
      samples.push(txt.substring(0, 400));
      if (!txt) { lastStage = "empty-body"; continue; }
      var items = null;
      try {
        var j = JSON.parse(txt);
        if (j && j.items && j.items.length !== undefined) items = j.items;
      } catch (e) { /* 不是 JSON，走表格兜底 */ }
      if (!items) items = tableRows(txt);
      if (items && items.length) {
        anyOk = true;
        emptyStreak = 0;
        for (var n = 0; n < items.length; n++) {
          if (terms[t].label) items[n].__term = terms[t].label;
          all.push(items[n]);
        }
      } else {
        emptyStreak++;
        lastStage = "no-items(" + txt.length + "B)";
      }
    }
    if (!anyOk) {
      return JSON.stringify({
        ok: false, stage: lastStage, base: base,
        url: document.URL, raw: samples.join("\n----\n").substring(0, 6000)
      });
    }
    return JSON.stringify({ ok: true, stage: "ok", base: base, url: document.URL, items: all });
  } catch (e) {
    return JSON.stringify({ ok: false, stage: "fatal", err: String(e && e.message || e), url: document.URL });
  }
})()
"""
}

/** 当前学年往前推 5 个学年的全部学期（10 段），供成绩一次扫全。 */
private fun allTermsJson(): String {
    val now = LocalDate.now()
    val startYear = if (now.monthValue >= 9) now.year else now.year - 1
    val list = ArrayList<String>()
    // 从最新学年往旧排：早停靠「连续 4 个空学期」，顺序反了会在入学前的老学年就 break，
    // 根本走不到真正的学期（v0.6.5 第一版就这么翻车过，实测 no-items(244B)）。
    for (y in startYear downTo startYear - 4) {
        // 同一学年里第二学期比第一学期新，先排第二学期才是严格的「从新到旧」
        list += """{"xnm":$y,"xqm":12,"label":"$y-${y + 1} 学年 · 第二学期"}"""
        list += """{"xnm":$y,"xqm":3,"label":"$y-${y + 1} 学年 · 第一学期"}"""
    }
    return list.joinToString(",", "[", "]")
}

/** 本学期 + 相邻学期（正方 xnm = 学年起始年、xqm = 3/12），并给每段中文标签。 */
private fun currentTermsJson(): String {
    val now = LocalDate.now()
    val startYear = if (now.monthValue >= 9) now.year else now.year - 1
    val firstTerm = now.monthValue >= 9 || now.monthValue == 1
    data class T(val xnm: Int, val xqm: Int, val label: String)
    val list = if (firstTerm) {
        listOf(
            T(startYear, 3, "$startYear-${startYear + 1} 学年 · 第一学期"),
            T(startYear - 1, 12, "${startYear - 1}-$startYear 学年 · 第二学期"),
        )
    } else {
        listOf(
            T(startYear, 12, "$startYear-${startYear + 1} 学年 · 第二学期"),
            T(startYear, 3, "$startYear-${startYear + 1} 学年 · 第一学期"),
        )
    }
    return list.joinToString(",", "[", "]") {
        """{"xnm":${it.xnm},"xqm":${it.xqm},"label":"${it.label}"}"""
    }
}

// ────────────────────────────── 结果解析 ──────────────────────────────

private object EduWebPayload {

    /** WebView 回传的是「JSON 编码过的字符串」，先剥一层，再按业务解析。 */
    fun decode(raw: String?, module: EduWebModule): EduWebFetchResult {
        if (raw.isNullOrBlank() || raw == "null") {
            return EduWebFetchResult(
                failure = "页面没有返回数据（可能还没登录，或页面未加载完）",
                stage = "no-callback",
            )
        }
        val text = unquote(raw)
        val json = runCatching { JSONObject(text) }.getOrNull()
            ?: return EduWebFetchResult(
                failure = "返回值不是 JSON",
                stage = "bad-json",
                rawSample = text.take(2000),
            )
        if (!json.optBoolean("ok")) {
            val stage = json.optString("stage")
            val rawSample = json.optString("raw").ifBlank { json.optString("err") }
            return EduWebFetchResult(
                failure = when {
                    stage.startsWith("no-jwglxt") ->
                        "当前页面还不在教务系统内（停在 WebVPN 或登录页），请先完成登录再读取"
                    else -> "读取失败：$stage"
                },
                stage = stage,
                rawSample = rawSample.take(6000),
            )
        }
        val items = json.optJSONArray("items") ?: JSONArray()
        val rows = ArrayList<EduWebRow>(items.length())
        for (i in 0 until items.length()) {
            val o = items.optJSONObject(i) ?: continue
            rows += when (module) {
                EduWebModule.EXAMS -> examRow(o)
                EduWebModule.GRADES -> gradeRow(o)
            }
        }
        return EduWebFetchResult(
            rows = rows,
            itemsJson = items,
            stage = "ok",
            rawSample = text.take(4000),
        )
    }

    private fun examRow(o: JSONObject): EduWebRow {
        val term = o.optString("__term")
        val cells = o.optJSONArray("cells")
        if (cells != null && cells.length() > 0) {
            // HTML 表格兜底：正方考试表常见列序 = 序号/课程/时间/地点/座位/…
            val c = (0 until cells.length()).map { cells.optString(it, "") }
            fun at(idx: Int) = c.getOrNull(idx)?.takeIf { it.isNotBlank() } ?: ""
            return EduWebRow(
                title = at(1).ifBlank { at(0) },
                primary = listOf(at(2), at(3)).filter { it.isNotBlank() }.joinToString(" · "),
                secondary = (listOf(at(4)) + c.drop(5)).filter { it.isNotBlank() }
                    .joinToString(" · "),
                term = term,
            )
        }
        return EduWebRow(
            title = pick(o, "kcmc", "kcbmc"),
            primary = pick(o, "kssj", "kssjms", "ksrq"),
            secondary = buildList {
                val place = pick(o, "cdmc", "kscdmc", "jsmc")
                if (place.isNotBlank()) add(place)
                val seat = pick(o, "zwh")
                if (seat.isNotBlank()) add("座位 $seat")
                val kind = pick(o, "ksfsmc", "ksfs", "ksxzmc")
                if (kind.isNotBlank()) add(kind)
            }.joinToString(" · "),
            term = term,
        )
    }

    private fun gradeRow(o: JSONObject): EduWebRow {
        val term = o.optString("__term").ifBlank {
            listOf(pick(o, "xnmmc"), pick(o, "xqmmc")).filter { it.isNotBlank() }.joinToString(" ")
        }
        val cells = o.optJSONArray("cells")
        if (cells != null && cells.length() > 0) {
            val c = (0 until cells.length()).map { cells.optString(it, "") }
            val rawScore = c.getOrNull(2)?.toDoubleOrNull()
            return EduWebRow(
                title = c.getOrNull(1)?.ifBlank { c.getOrNull(0) ?: "" } ?: "",
                primary = c.drop(2).take(3).filter { it.isNotBlank() }.joinToString(" · "),
                secondary = c.drop(5).filter { it.isNotBlank() }.joinToString(" · "),
                term = term,
                score = rawScore,
                failed = rawScore != null && rawScore < 60.0,
            )
        }
        val score = pick(o, "cj", "bfzcj")
        val credit = pick(o, "xf")
        val point = pick(o, "jd", "xfjd")
        val scoreValue = score.toDoubleOrNull()
        return EduWebRow(
            title = pick(o, "kcmc"),
            primary = buildList {
                if (score.isNotBlank()) add("成绩 $score")
                if (credit.isNotBlank()) add("学分 $credit")
                if (point.isNotBlank()) add("绩点 $point")
            }.joinToString(" · "),
            secondary = buildList {
                val kind = pick(o, "kcxzmc", "kclbmc")
                if (kind.isNotBlank()) add(kind)
                val teacher = pick(o, "jsxm")
                if (teacher.isNotBlank()) add(teacher)
                val examKind = pick(o, "khfsmc")
                if (examKind.isNotBlank()) add(examKind)
            }.joinToString(" · "),
            term = term,
            score = scoreValue,
            credit = credit.toDoubleOrNull(),
            gpa = point.toDoubleOrNull(),
            failed = scoreValue != null && scoreValue < 60.0,
        )
    }

    private fun pick(o: JSONObject, vararg keys: String): String {
        for (k in keys) {
            val v = o.optString(k)
            if (v.isNotBlank() && v != "null") return v
        }
        return ""
    }

    private fun unquote(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("\"")) return trimmed
        return runCatching { JSONArray("[${trimmed}]").getString(0) }.getOrDefault(trimmed)
    }
}

private fun formatSyncTime(millis: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(millis))

/** 「导入查看」的本地缓存：把上次读到的行存到私有目录，下次进来直接端出来。 */
private object EduRowCache {

    private fun file(context: android.content.Context, module: EduWebModule) =
        File(context.filesDir, "edu_web_cache_${module.name.lowercase()}.json")

    fun save(context: android.content.Context, module: EduWebModule, rows: List<EduWebRow>) {
        runCatching {
            val arr = JSONArray()
            rows.forEach { row ->
                arr.put(
                    JSONObject()
                        .put("t", row.title)
                        .put("p", row.primary)
                        .put("s", row.secondary)
                        .put("term", row.term),
                )
            }
            val root = JSONObject()
                .put("fetched_at", System.currentTimeMillis())
                .put("rows", arr)
            file(context, module).writeText(root.toString())
        }
    }

    fun load(context: android.content.Context, module: EduWebModule): Pair<List<EduWebRow>, Long>? =
        runCatching {
            val f = file(context, module)
            if (!f.exists()) return null
            val root = JSONObject(f.readText())
            val arr = root.optJSONArray("rows") ?: return null
            val rows = ArrayList<EduWebRow>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                rows += EduWebRow(
                    title = o.optString("t"),
                    primary = o.optString("p"),
                    secondary = o.optString("s"),
                    term = o.optString("term"),
                )
            }
            if (rows.isEmpty()) null else rows to root.optLong("fetched_at")
        }.getOrNull()
}

/**
 * 教务缓存里的考试行（0.8.x 派活清单 §四）：给考试页「从教务同步」用。
 *
 * 只读缓存文件、不重新抓网——教务页那边点「读取考试信息」后留下的就是这份。
 * 返回 (title, primary, secondary) 三元组（只读所需字段）。
 */
fun eduCachedExamRows(context: android.content.Context): List<Triple<String, String, String>> {
    val cached = eduPrivateRowCacheLoad(context, EduWebModule.EXAMS) ?: return emptyList()
    return cached.first
}

/** 供同包函数读私有缓存（[EduRowCache] 是 private，这里包一层）。 */
private fun eduPrivateRowCacheLoad(
    context: android.content.Context,
    module: EduWebModule,
): Pair<List<Triple<String, String, String>>, Long>? =
    runCatching {
        val cached = EduRowCache.load(context, module) ?: return@runCatching null
        cached.first.map { Triple(it.title, it.primary, it.secondary) } to cached.second
    }.getOrNull()
