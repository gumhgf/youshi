package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * 教务实验室（v0.6.6）：**给自己看的抓取台**。
 *
 * 目的不是给用户用的功能，而是把「学校教务到底有什么」变成可离线分析的数据：
 * 用户在网页里登录后点一下「抓取本页」，这里会把当前页面的功能菜单、表格表头、
 * 表单字段、iframe、本地存储键名整包记下来，再对菜单里的每个 `/jwglxt/` 链接
 * 做一次同源 GET 探测（状态码 + 字节数 + 开头片段），据此判断哪些页面是真的有数据、
 * 哪些只是壳子。抓完的结果写进 `filesDir/edu_lab_*.json`，再由 adb 拉回来分析，
 * 之后照着真实接口逐个本机化（成绩、考试、课表、学籍、空教室、评价……）。
 */
private const val EDU_LAB_ENTRY =
    "https://sdp.lyu.edu.cn/https/webvpn3146b55e2aeee09087ebc4ebe6dbd770/jwglxt/xtgl/login_slogin.html"

/** 抓取结果（一次抓取 = 一个页面快照 + 可选的接口探测结果）。 */
private data class EduLabReport(
    val title: String,
    val url: String,
    val menus: List<Pair<String, String>>,
    val tables: List<List<String>>,
    val forms: List<String>,
    val iframes: List<String>,
    val storage: List<String>,
    val savedFile: String,
    val probes: List<EduLabProbe> = emptyList(),
)

private data class EduLabProbe(
    val name: String,
    val url: String,
    val status: Int,
    val bytes: Int,
    val looksLoggedIn: Boolean,
    val head: String,
)

@Composable
fun EduLabPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var host by remember { mutableStateOf<WebHost?>(null) }
    var busy by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<EduLabReport?>(null) }
    val backdrop = rememberLayerBackdrop()

    WebViewScreen(
        schoolName = "教务实验室",
        resourceFolder = "",
        adapterId = "",
        importUrl = EDU_LAB_ENTRY,
        assetJsPath = null,
        webContentBackdrop = backdrop,
        onBack = onBack,
        onImportComplete = {},
        dockTitle = "教务实验室",
        dockSubtitle = "登录后点「抓取本页」，把菜单、表格与接口一起记下来",
        primaryActionText = if (busy) "抓取中…" else "抓取本页",
        primaryActionEnabled = !busy,
        onPrimaryAction = {
            val h = host
            if (h == null) {
                showToast("网页还没准备好，稍等一下", true)
            } else if (!busy) {
                busy = true
                scope.launch {
                    val raw = h.evaluateJavascriptAwait(EDU_LAB_SNAPSHOT_JS, 25_000L)
                    busy = false
                    val parsed = parseLabSnapshot(raw)
                    if (parsed == null) {
                        showToast("没抓到内容（页面可能还没加载完）", true)
                    } else {
                        val file = runCatching { saveLabReport(context, parsed) }.getOrNull()
                        report = parsed.copy(savedFile = file?.absolutePath ?: "")
                        showToast("已抓取 ${parsed.menus.size} 个菜单入口", true)
                    }
                }
            }
        },
        onHostReady = { host = it },
        webHostFactory = { config, events -> rememberAndroidWebHost(config, events) },
    )

    val shown = report
    if (shown != null) {
        EduLabReportScreen(
            report = shown,
            onClose = { report = null },
            onProbe = {
                val h = host
                if (h == null) {
                    showToast("网页还没准备好", true)
                } else if (!busy) {
                    busy = true
                    scope.launch {
                        val raw = h.evaluateJavascriptAwait(EDU_LAB_PROBE_JS, 60_000L)
                        busy = false
                        val rows = parseLabProbes(raw)
                        if (rows.isEmpty()) {
                            showToast("探测没有返回结果", true)
                        } else {
                            val merged = report?.copy(probes = rows)
                            if (merged != null) {
                                runCatching { saveLabReport(context, merged) }
                                report = merged
                            }
                            showToast("探测完成：${rows.count { it.looksLoggedIn }} 个可用", true)
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun EduLabReportScreen(
    report: EduLabReport,
    onClose: () -> Unit,
    onProbe: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    DocumentPageScaffold(title = "抓取结果", onBack = onClose) { scrollBehavior, _ ->
        QingdanWidthLimited {
            LazyColumn(
                Modifier.qingdanDocScroll(scrollBehavior),
                contentPadding = qingdanDocPadding(hasSmallTitle = true),
            ) {
                item {
                    SmallTitle("页面")
                    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(report.title.ifBlank { "（无标题）" }, color = scheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(4.dp))
                            Text(report.url, color = scheme.onSurfaceVariant, fontSize = 11.sp)
                            if (report.savedFile.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text("存档：${report.savedFile.substringAfterLast('/')}", color = scheme.onSurfaceVariantSummary, fontSize = 11.sp)
                            }
                        }
                    }
                }
                item {
                    SmallTitle("功能菜单 ${report.menus.size} 项")
                    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                        Column {
                            report.menus.forEachIndexed { index, (name, url) ->
                                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp)) {
                                    Text(name, color = scheme.onSurface, fontSize = 13.5.sp)
                                    Text(url, color = scheme.onSurfaceVariantSummary, fontSize = 10.5.sp)
                                }
                                if (index < report.menus.lastIndex) {
                                    Box(Modifier.fillMaxWidth().height(0.5.dp).background(scheme.dividerLine))
                                }
                            }
                        }
                    }
                }
                if (report.probes.isNotEmpty()) {
                    item { SmallTitle("接口探测 ${report.probes.size} 项") }
                    item {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                            Column {
                                report.probes.forEachIndexed { index, p ->
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(p.name, color = scheme.onSurface, fontSize = 13.5.sp)
                                            Text(
                                                "HTTP ${p.status} · ${p.bytes} B · ${if (p.looksLoggedIn) "有内容" else "疑似登录页"}",
                                                color = if (p.looksLoggedIn) scheme.primary else scheme.error,
                                                fontSize = 11.sp,
                                            )
                                            if (p.head.isNotBlank()) {
                                                Text(p.head, color = scheme.onSurfaceVariantSummary, fontSize = 10.5.sp)
                                            }
                                        }
                                    }
                                    if (index < report.probes.lastIndex) {
                                        Box(Modifier.fillMaxWidth().height(0.5.dp).background(scheme.dividerLine))
                                    }
                                }
                            }
                        }
                    }
                }
                if (report.tables.isNotEmpty()) {
                    item {
                        SmallTitle("页面上的表格表头")
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                report.tables.forEach { header ->
                                    Text(
                                        header.joinToString(" | "),
                                        color = scheme.onSurfaceVariant,
                                        fontSize = 11.5.sp,
                                        modifier = Modifier.padding(vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (report.forms.isNotEmpty() || report.iframes.isNotEmpty() || report.storage.isNotEmpty()) {
                    item {
                        SmallTitle("表单 / 框架 / 存储")
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                report.forms.forEach { Text(it, color = scheme.onSurfaceVariant, fontSize = 11.5.sp) }
                                report.iframes.forEach { Text("iframe: $it", color = scheme.onSurfaceVariant, fontSize = 11.5.sp) }
                                report.storage.forEach { Text("storage: $it", color = scheme.onSurfaceVariant, fontSize = 11.5.sp) }
                            }
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(scheme.primary.copy(alpha = 0.14f))
                                .clickable { onProbe() }
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                        ) {
                            Text("探测这些菜单接口", color = scheme.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                        Spacer(Modifier.width(10.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(scheme.surfaceContainerHigh)
                                .clickable { onClose() }
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                        ) {
                            Text("回到网页", color = scheme.onSurface, fontSize = 13.sp)
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

/** WebView 回传的是「JSON 编码过的字符串」，先剥一层再当对象用（与 EduWebPayload 同法）。 */
private fun unwrapRaw(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    return runCatching { JSONArray("[$raw]").getString(0) }.getOrNull()
}

private fun parseLabSnapshot(raw: String?): EduLabReport? {
    val text = unwrapRaw(raw) ?: return null
    val obj = runCatching { JSONObject(text) }.getOrNull() ?: return null
    val menus = mutableListOf<Pair<String, String>>()
    obj.optJSONArray("menus")?.let { arr ->
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            menus += (o.optString("t") to o.optString("u"))
        }
    }
    val tables = mutableListOf<List<String>>()
    obj.optJSONArray("tables")?.let { arr ->
        for (i in 0 until arr.length()) {
            val row = arr.optJSONArray(i) ?: continue
            tables += (0 until row.length()).map { row.optString(it, "") }
        }
    }
    fun strings(key: String): List<String> {
        val out = mutableListOf<String>()
        obj.optJSONArray(key)?.let { arr ->
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "")
                if (s.isNotBlank()) out += s
            }
        }
        return out
    }
    return EduLabReport(
        title = obj.optString("title"),
        url = obj.optString("url"),
        menus = menus,
        tables = tables,
        forms = strings("forms"),
        iframes = strings("iframes"),
        storage = strings("storage"),
        savedFile = "",
    )
}

private fun parseLabProbes(raw: String?): List<EduLabProbe> {
    val text = unwrapRaw(raw) ?: return emptyList()
    val arr = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
    val out = mutableListOf<EduLabProbe>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        out += EduLabProbe(
            name = o.optString("n"),
            url = o.optString("u"),
            status = o.optInt("s", -1),
            bytes = o.optInt("b", -1),
            looksLoggedIn = o.optBoolean("ok", false),
            head = o.optString("h"),
        )
    }
    return out
}

/** 存档：一次抓取一份 JSON（含探测结果），JSON 里 s/menus/probes 都是自解释字段名。 */
private fun saveLabReport(context: android.content.Context, report: EduLabReport): File {
    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
    val obj = JSONObject().apply {
        put("title", report.title)
        put("url", report.url)
        put("captured_at", System.currentTimeMillis())
        put("menus", JSONArray().apply {
            report.menus.forEach { (n, u) ->
                put(JSONObject().apply { put("name", n); put("url", u) })
            }
        })
        put("tables", JSONArray().apply {
            report.tables.forEach { row -> put(JSONArray(row)) }
        })
        put("forms", JSONArray(report.forms))
        put("iframes", JSONArray(report.iframes))
        put("storage", JSONArray(report.storage))
        put("probes", JSONArray().apply {
            report.probes.forEach { p ->
                put(JSONObject().apply {
                    put("name", p.name)
                    put("url", p.url)
                    put("status", p.status)
                    put("bytes", p.bytes)
                    put("looks_logged_in", p.looksLoggedIn)
                    put("head", p.head)
                })
            }
        })
    }
    val file = File(context.filesDir, "edu_lab_$stamp.json")
    file.writeText(obj.toString(2))
    return file
}

/**
 * 页面快照：只抓「能用得上的结构」——菜单链接（带中文名）、表格表头、表单字段、
 * iframe 与 localStorage 键名。不抓正文，避免动辄几百 KB 的 HTML 灌进 JSON。
 */
private val EDU_LAB_SNAPSHOT_JS = """
(function(){
  var out={url:location.href,title:document.title,menus:[],tables:[],forms:[],iframes:[],storage:[]};
  var seen={};
  var els=document.querySelectorAll('a[href]');
  for(var i=0;i<els.length;i++){
    var a=els[i], h=a.getAttribute('href')||'';
    if(h.indexOf('jwglxt')<0) continue;
    var t=(a.textContent||'').replace(/\s+/g,' ').trim();
    if(!t) continue;
    var k=t+'|'+h;
    if(seen[k]) continue;
    seen[k]=1;
    out.menus.push({t:t.slice(0,40),u:h});
    if(out.menus.length>=120) break;
  }
  var tbs=document.querySelectorAll('table');
  for(var j=0;j<tbs.length && j<6;j++){
    var th=[], trs=tbs[j].querySelectorAll('tr');
    if(trs.length){ var cs=trs[0].querySelectorAll('th,td'); for(var k2=0;k2<cs.length && k2<14;k2++){ th.push((cs[k2].textContent||'').trim().slice(0,18)); } }
    if(th.length) out.tables.push(th);
  }
  var fs=document.querySelectorAll('form');
  for(var m=0;m<fs.length && m<6;m++){
    var f=fs[m], names=[], ins=f.querySelectorAll('input,select,textarea');
    for(var n=0;n<ins.length && n<16;n++){ var c=ins[n]; names.push((c.name||c.id||c.type||'?')+':'+(c.type||'')); }
    var act=f.getAttribute('action')||'';
    out.forms.push('action='+act+' {'+names.join(', ')+'}');
  }
  var ifr=document.querySelectorAll('iframe');
  for(var p=0;p<ifr.length && p<8;p++){ out.iframes.push(ifr[p].getAttribute('src')||''); }
  try{ for(var q=0;q<localStorage.length && q<20;q++){ var kk=localStorage.key(q); out.storage.push(kk+'='+String(localStorage.getItem(kk)).slice(0,40)); } }catch(e){}
  return JSON.stringify(out);
})()
""".trimIndent()

/**
 * 接口探测：把页面里所有 `/jwglxt/` 链接同源 GET 一遍（最多 14 个，每个 8s 超时），
 * 记状态码、字节数与开头片段。用同步 XHR 是为了「一次 evaluateJavascript 就带回
 * 全部结果」，不依赖页面上有没有全局对象；阻塞的只是 WebView 的 JS 线程。
 */
private val EDU_LAB_PROBE_JS = """
(function(){
  var seen={}, list=[];
  var els=document.querySelectorAll('a[href]');
  for(var i=0;i<els.length;i++){
    var a=els[i], h=a.getAttribute('href')||'';
    if(h.indexOf('jwglxt')<0) continue;
    var t=(a.textContent||'').replace(/\s+/g,' ').trim();
    if(!t) continue;
    var k=t+'|'+h;
    if(seen[k]) continue;
    seen[k]=1;
    list.push({n:t.slice(0,30),u:h});
    if(list.length>=14) break;
  }
  var res=[];
  for(var j=0;j<list.length;j++){
    var it=list[j], st=-1, body='', ok=false;
    try{
      var x=new XMLHttpRequest();
      x.open('GET', it.u, false);
      x.send(null);
      st=x.status;
      body=(x.responseText||'');
      ok = st===200 && body.length>400 &&
           body.indexOf('login_slogin')<0 && body.indexOf('name="yhm"')<0 &&
           body.indexOf('统一身份认证')<0;
    }catch(e){ body='' + e; }
    var head=body.replace(/<script[\s\S]*?<\/script>/gi,' ').replace(/<style[\s\S]*?<\/style>/gi,' ')
                  .replace(/<[^>]+>/g,' ').replace(/\s+/g,' ').trim().slice(0,90);
    res.push({n:it.n,u:it.u,s:st,b:body.length,ok:ok,h:head});
  }
  return JSON.stringify(res);
})()
""".trimIndent()