package com.haooz.chedule.qingdan

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.dropdown.DropdownDefaults
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.switchpreference.SwitchPreference
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.data.platform.showToast
import com.haooz.chedule.data.repo.CourseRepository
import com.haooz.chedule.ui.basic.OverlayDropdownMenu
import com.haooz.chedule.ui.components.DocumentPageScaffold
import com.haooz.chedule.ui.components.text.material.Text
import com.haooz.chedule.ui.navigation.AppRouter
import com.haooz.chedule.ui.utils.AndroidBackupFileController
import java.io.ByteArrayInputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 数据管理页（0.5.8，规格 §9）：全部备份操作收口一页——数据概览 /
 * 备份与恢复（导出/分享/导入预览/自动备份/快照回滚）/ 存储清理。
 * 入口：原版设置页「数据管理」行 + 「我的」页工具卡「数据管理」行。
 * 骨架与控件全走原版口径（DocumentPageScaffold + SmallTitle/Card/
 * SwitchPreference/ArrowPreference/OverlayDropdownMenu），不引入
 * material3（对话框自绘，与「我的」页旧导入确认框同款）。
 *
 * 与原版「备份与同步」的分工：那边只管课表（含 WebDAV），本页是
 * 「有事」全量（清单 + 课表 + 设置白名单 + 附件），两边互不影响。
 */
@Composable
fun QingdanDataRoute(router: AppRouter) {
    val context = LocalContext.current
    val repo = remember { QingdanRepo(context) }
    val scope = rememberCoroutineScope()
    val controller = remember { AndroidBackupFileController(context) }
    val scheme = NexioTheme.colorScheme

    val tasks by repo.tasks.collectAsState()
    val trashed by repo.trashedTasks.collectAsState()
    val lists by repo.lists.collectAsState()
    val tags by repo.tags.collectAsState()
    val habits by repo.habits.collectAsState()
    val countdowns by repo.countdowns.collectAsState()
    val templates by repo.templates.collectAsState()
    val focusSessions by repo.focusSessions.collectAsState()

    // IO 侧统计（附件聚合/课表计数/库与缓存体积/快照清单）：进页与
    // 每次写操作后（statsTick++）重拉
    var ioStats by remember { mutableStateOf<QdDataIoStats?>(null) }
    var statsTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(statsTick) {
        ioStats = withContext(Dispatchers.IO) { loadIoStats(context, repo) }
    }

    // ── 导出（系统另存为）──
    var pendingExportName by remember { mutableStateOf("") }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val pkg = QingdanBackupV2.buildPackage(context)
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(pkg.bytes)
                        } ?: error("openOutputStream null")
                        QingdanBackupV2.recordLastBackup(pendingExportName, pkg.manifestJson)
                        true
                    }.getOrDefault(false)
                }
                showToast(if (ok) "备份已导出" else "导出失败：备份组装出错（数据量可能过大）", false)
            }
        }
    }

    // ── 导入（先 inspect 出预览，确认才落库）──
    var pendingImport by remember { mutableStateOf<QdPendingImport?>(null) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    }.getOrNull()
                }
                if (bytes == null) {
                    showToast("读取备份文件失败", false)
                    return@launch
                }
                pendingImport = when (
                    val result = withContext(Dispatchers.IO) {
                        QingdanBackupV2.inspectZip(bytes)
                    }
                ) {
                    is QingdanBackupV2.InspectResult.Ok ->
                        QdPendingImport(bytes, result.preview, null, null)
                    is QingdanBackupV2.InspectResult.Invalid ->
                        QdPendingImport(bytes, null, result.reason, null)
                }
            }
        }
    }

    fun confirmImport(pending: QdPendingImport) {
        pendingImport = null
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                when {
                    pending.snapshotFile != null -> QingdanBackupV2.importPackage(
                        context, pending.bytes,
                        isSnapshotRestore = true, sourceLabel = "恢复快照",
                    )
                    pending.preview?.isV2 == true -> QingdanBackupV2.importPackage(
                        context, pending.bytes,
                        isSnapshotRestore = false, sourceLabel = "导入恢复",
                    )
                    else -> {
                        // v1 旧包：先强制快照，再走既有 v1 导入（行为不回归）
                        if (!QingdanBackupV2.createSnapshot(context, "导入 v1 备份")) {
                            QingdanBackupV2.ImportOutcome.Failure(
                                "快照", "导入前快照失败，已中止导入（当前数据未动）",
                            )
                        } else if (
                            QingdanBackup.importZip(
                                context, ByteArrayInputStream(pending.bytes),
                            )
                        ) {
                            QingdanBackupV2.reloadAfterRestore(context)
                            QingdanBackupV2.ImportOutcome.Success
                        } else {
                            QingdanBackupV2.ImportOutcome.Failure(
                                "清单", "旧版备份导入失败，可用快照回滚",
                            )
                        }
                    }
                }
            }
            when (outcome) {
                is QingdanBackupV2.ImportOutcome.Success -> {
                    showToast(
                        if (pending.snapshotFile != null) "已恢复到快照" else "恢复完成",
                        true,
                    )
                }
                is QingdanBackupV2.ImportOutcome.Failure ->
                    showToast("恢复失败（${outcome.stage}）：${outcome.message}", false)
            }
            statsTick++
        }
    }

    // ── 自动备份 UI 态（真源在 QdAutoBackupSettings，这里只镜像）──
    var autoEnabled by remember { mutableStateOf(QdAutoBackupSettings.enabled) }
    var autoKeep by remember { mutableStateOf(QdAutoBackupSettings.keep) }
    var dirAuthorized by remember { mutableStateOf(controller.isBackupDirectoryAuthorized()) }
    var dirLabel by remember { mutableStateOf(controller.backupDirectoryLabel()) }

    fun refreshDir() {
        dirAuthorized = controller.isBackupDirectoryAuthorized()
        dirLabel = controller.backupDirectoryLabel()
    }

    var confirmPurge by remember { mutableStateOf(false) }
    var showLastManifest by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    DocumentPageScaffold(
        title = "数据管理",
        onBack = { router.popBack() },
    ) { scrollBehavior, backdrop ->
        QingdanWidthLimited {
            val dropdownColors = DropdownDefaults.dropdownColors(
                containerColor = Color.Transparent,
                selectedContainerColor = Color.Transparent,
            )
            LazyColumn(
                Modifier.fillMaxSize().qingdanDocScroll(scrollBehavior),
                contentPadding = qingdanDocPadding(hasSmallTitle = true),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // ── ① 数据概览 ──
                item {
                    SmallTitle(text = "数据概览")
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(0.dp),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            OverviewRow(
                                "任务",
                                "未完成 ${tasks.count { !it.done }} · 已完成 " +
                                    "${tasks.count { it.done }} · 垃圾桶 ${trashed.size}",
                            )
                            OverviewRow(
                                "清单与标签",
                                "清单 ${lists.size} · 标签 ${tags.size}",
                            )
                            OverviewRow(
                                "习惯与倒数日",
                                "习惯 ${habits.size} · 倒数日 ${countdowns.size}",
                            )
                            OverviewRow(
                                "模板与专注",
                                "模板 ${templates.size} · 专注 ${focusSessions.size} 次",
                            )
                            OverviewRow(
                                "课表",
                                ioStats?.let {
                                    "${it.schedules} 张 · 课程 ${it.courses} 门"
                                } ?: "统计中…",
                            )
                            OverviewRow(
                                "附件",
                                ioStats?.let {
                                    "${it.attachmentCount} 个 · ${formatBytes(it.attachmentBytes)}"
                                } ?: "统计中…",
                            )
                            OverviewRow(
                                "数据库",
                                ioStats?.let { "nexio.db · ${formatBytes(it.dbBytes)}" }
                                    ?: "统计中…",
                            )
                            OverviewRow(
                                "缓存",
                                ioStats?.let { formatBytes(it.cacheBytes) } ?: "统计中…",
                            )
                        }
                    }
                }

                // ── ② 备份与恢复 ──
                item {
                    SmallTitle(text = "备份与恢复")
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(0.dp),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            ArrowPreference(
                                title = "导出备份",
                                summary = "全量备份包（清单 + 课表 + 设置 + 附件），保存到你选择的位置",
                                onClick = {
                                    pendingExportName = QingdanBackupV2.stampFileName(
                                        QingdanBackupV2.MANUAL_PREFIX,
                                    )
                                    exportLauncher.launch(pendingExportName)
                                },
                            )
                            ArrowPreference(
                                title = "分享备份",
                                summary = "生成同一份全量备份包并调起系统分享",
                                onClick = {
                                    if (busy) return@ArrowPreference
                                    busy = true
                                    scope.launch {
                                        val ok = withContext(Dispatchers.IO) {
                                            runCatching {
                                                val pkg = QingdanBackupV2.buildPackage(context)
                                                val dir = File(context.cacheDir, "share")
                                                    .apply { mkdirs() }
                                                val name = QingdanBackupV2.stampFileName(
                                                    QingdanBackupV2.MANUAL_PREFIX,
                                                )
                                                val file = File(dir, name)
                                                file.writeBytes(pkg.bytes)
                                                val uri = FileProvider.getUriForFile(
                                                    context,
                                                    context.packageName + ".fileprovider",
                                                    file,
                                                )
                                                val intent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "application/zip"
                                                    putExtra(Intent.EXTRA_STREAM, uri)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(
                                                    Intent.createChooser(intent, "分享备份"),
                                                )
                                                QingdanBackupV2.recordLastBackup(
                                                    name, pkg.manifestJson,
                                                )
                                                true
                                            }.getOrDefault(false)
                                        }
                                        busy = false
                                        if (!ok) {
                                            showToast(
                                                "分享失败：备份组装出错（数据量可能过大）",
                                                false,
                                            )
                                        }
                                    }
                                },
                            )
                            ArrowPreference(
                                title = "导入恢复",
                                summary = "选择备份包，先看预览再确认；导入前自动拍快照可回滚",
                                onClick = {
                                    importLauncher.launch(
                                        arrayOf("application/zip", "application/octet-stream"),
                                    )
                                },
                            )
                        }
                    }
                }

                // ── ③ 自动备份 ──
                item {
                    SmallTitle(text = "自动备份")
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(0.dp),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            SwitchPreference(
                                title = "自动备份",
                                summary = "打开 App 时距上次满 24 小时自动备份一份到所选目录",
                                checked = autoEnabled,
                                onCheckedChange = { want ->
                                    if (want && !dirAuthorized) {
                                        // 开启前置：先选目录（SAF 持久授权，
                                        // 复用原版备份中心的已验证实现）
                                        controller.chooseBackupDirectory { ok ->
                                            refreshDir()
                                            if (ok) {
                                                QdAutoBackupSettings.enabled = true
                                                QdAutoBackupSettings.failed = false
                                                autoEnabled = true
                                            }
                                        }
                                    } else {
                                        QdAutoBackupSettings.enabled = want
                                        if (want) QdAutoBackupSettings.failed = false
                                        autoEnabled = want
                                    }
                                },
                            )
                            ArrowPreference(
                                title = "备份目录",
                                summary = dirLabel,
                                onClick = {
                                    controller.chooseBackupDirectory { refreshDir() }
                                },
                            )
                            OverlayDropdownMenu(
                                title = "保留份数",
                                summary = "保留最近 $autoKeep 份自动备份（手动导出不参与轮转）",
                                entry = DropdownEntry(
                                    items = listOf(3, 5, 7, 10).map { n ->
                                        DropdownItem(
                                            text = "$n 份",
                                            selected = n == autoKeep,
                                            onClick = {
                                                QdAutoBackupSettings.keep = n
                                                autoKeep = n
                                            },
                                        )
                                    },
                                ),
                                collapseOnSelection = true,
                                liquidGlassBackdrop = backdrop,
                                dropdownColors = dropdownColors,
                            )
                            if (QdAutoBackupSettings.failed) {
                                Text(
                                    "自动备份失败：目录不可用，请重新选择备份目录",
                                    fontSize = 13.sp,
                                    color = scheme.error,
                                    modifier = Modifier.padding(
                                        start = 16.dp, end = 16.dp,
                                        top = 4.dp, bottom = 12.dp,
                                    ),
                                )
                            } else {
                                val lastName = QingdanBackupV2.lastBackupName()
                                ArrowPreference(
                                    title = "最近备份",
                                    summary = lastName ?: "暂无记录",
                                    onClick = if (
                                        QingdanBackupV2.lastBackupManifest() != null
                                    ) {
                                        { showLastManifest = true }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                }

                // ── ④ 快照（有才显示）──
                val snapshotInfos = ioStats?.snapshots ?: emptyList()
                if (snapshotInfos.isNotEmpty()) {
                    item {
                        SmallTitle(text = "导入前快照")
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(0.dp),
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                snapshotInfos.forEach { info ->
                                    ArrowPreference(
                                        title = info.file.name.removePrefix(
                                            QingdanBackupV2.SNAPSHOT_PREFIX,
                                        ).removeSuffix(".zip"),
                                        summary = buildString {
                                            info.preview?.exportedAtText
                                                ?.takeIf { it.isNotEmpty() }
                                                ?.let { append("拍于 $it") }
                                            info.preview?.snapshotSource?.let {
                                                if (isNotEmpty()) append(" · ")
                                                append(it)
                                            }
                                            if (isEmpty()) append("点按恢复到这份快照")
                                        },
                                        onClick = {
                                            pendingImport = QdPendingImport(
                                                info.bytes, info.preview, null, info.file,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                        Text(
                            "每次覆盖导入前自动拍一份，保留最近 3 份；恢复快照本身不再拍新快照。",
                            fontSize = 12.sp,
                            color = scheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(start = 4.dp, top = 6.dp),
                        )
                    }
                }

                // ── ⑤ 存储清理 ──
                item {
                    SmallTitle(text = "存储清理")
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(0.dp),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            ArrowPreference(
                                title = "清理缓存",
                                summary = "清应用缓存目录，不动任务与附件数据",
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            context.cacheDir.listFiles()?.forEach {
                                                it.deleteRecursively()
                                            }
                                        }
                                        showToast("缓存已清理", true)
                                        statsTick++
                                    }
                                },
                            )
                            ArrowPreference(
                                title = "清理孤儿附件",
                                summary = "删已无任务引用的附件文件（删任务/取消保存的残留）",
                                onClick = {
                                    repo.cleanupOrphanAttachmentsNow { count, bytes ->
                                        showToast(
                                            if (count > 0) {
                                                "已清理 $count 个孤儿附件（${formatBytes(bytes)}）"
                                            } else {
                                                "没有孤儿附件"
                                            },
                                            true,
                                        )
                                        statsTick++
                                    }
                                },
                            )
                            ArrowPreference(
                                title = "清空垃圾桶",
                                summary = "彻底删除垃圾桶里的 ${trashed.size} 条任务，不可恢复",
                                onClick = { confirmPurge = true },
                            )
                        }
                    }
                }

                // ── 页脚说明 ──
                item {
                    Text(
                        "说明：本页的全量备份含课表与设置白名单；WebDAV 密码与教务" +
                            "凭据从不进备份包，恢复后如需使用请重新配置。原版「备份" +
                            "与同步」只管课表，与本页互不影响。",
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                    )
                }
            }
        }
    }

    // ── 导入预览对话框（自绘，不用 material3）──
    val pending = pendingImport
    if (pending != null) {
        QdImportPreviewDialog(
            pending = pending,
            onCancel = { pendingImport = null },
            onConfirm = { confirmImport(pending) },
        )
    }

    // ── 清空垃圾桶两段确认 ──
    if (confirmPurge) {
        QdConfirmDialog(
            title = "清空垃圾桶？",
            body = "垃圾桶里的 ${trashed.size} 条任务将被彻底删除（含其子任务与" +
                "附件记录），不可恢复。任务列表里的数据不受影响。",
            confirmLabel = "彻底删除",
            onCancel = { confirmPurge = false },
            onConfirm = {
                confirmPurge = false
                repo.purgeAllTrashed()
                showToast("垃圾桶已清空", true)
                statsTick++
            },
        )
    }

    // ── 最近备份摘要（manifest 原文现解析）──
    if (showLastManifest) {
        val manifest = remember {
            QingdanBackupV2.lastBackupManifest()?.let {
                runCatching { JSONObject(it) }.getOrNull()
            }
        }
        QdConfirmDialog(
            title = "最近备份",
            body = if (manifest != null) {
                val counts = manifest.optJSONObject("counts")
                buildString {
                    append("文件：${QingdanBackupV2.lastBackupName() ?: ""}\n")
                    append("时间：${manifest.optString("exportedAtText")}\n")
                    append("版本：v${manifest.optString("appVersion")}\n")
                    if (counts != null) {
                        append(
                            "任务 ${counts.optInt("tasks")} · 清单 " +
                                "${counts.optInt("lists")} · 课表 " +
                                "${counts.optInt("schedules")} 张/" +
                                "${counts.optInt("courses")} 门 · 考试 " +
                                "${counts.optInt("exams")} 场 · 附件 " +
                                "${counts.optInt("attachments")} 个",
                        )
                    }
                }
            } else {
                "暂无备份记录"
            },
            confirmLabel = "知道了",
            onCancel = { showLastManifest = false },
            onConfirm = { showLastManifest = false },
        )
    }
}

/** 概览只读行（标题 + 右侧值，无箭头无点击）。 */
@Composable
private fun OverviewRow(title: String, value: String) {
    val scheme = NexioTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontSize = 15.sp, color = scheme.onSurface)
        Spacer(Modifier.weight(1f))
        Text(value, fontSize = 13.sp, color = scheme.onSurfaceVariantSummary)
    }
}

/** 待确认的导入：包字节 + 预览（或无效原因）；snapshotFile 非空 = 快照恢复。 */
private class QdPendingImport(
    val bytes: ByteArray,
    val preview: QingdanBackupV2.PreviewData?,
    val invalidReason: String?,
    val snapshotFile: File?,
)

private class QdSnapshotInfo(
    val file: File,
    val bytes: ByteArray,
    val preview: QingdanBackupV2.PreviewData?,
)

private class QdDataIoStats(
    val attachmentCount: Long,
    val attachmentBytes: Long,
    val schedules: Int,
    val courses: Int,
    val dbBytes: Long,
    val cacheBytes: Long,
    val snapshots: List<QdSnapshotInfo>,
)

/** IO 侧统计装载（附件聚合/课表/体积/快照预览），在 IO 线程跑。 */
private fun loadIoStats(context: android.content.Context, repo: QingdanRepo): QdDataIoStats {
    val (attCount, attBytes) = runCatching { repo.attachmentTotalsBlocking() }
        .getOrDefault(0L to 0L)
    val courseRepo = runCatching { CourseRepository() }.getOrNull()
    val scheduleNames = runCatching { courseRepo?.getScheduleNames() }
        .getOrNull() ?: emptyList()
    val courseCount = scheduleNames.sumOf {
        runCatching { courseRepo?.getCoursesForSchedule(it)?.size }.getOrNull() ?: 0
    }
    fun dirSize(file: File): Long = when {
        !file.exists() -> 0L
        file.isFile -> file.length()
        else -> file.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }
    val dbFile = context.getDatabasePath("nexio.db")
    val dbBytes = (if (dbFile.exists()) dbFile.length() else 0L) +
        File(dbFile.path + "-wal").let { if (it.exists()) it.length() else 0L }
    val snapshots = QingdanBackupV2.listSnapshots(context).map { file ->
        val bytes = runCatching { file.readBytes() }.getOrDefault(ByteArray(0))
        val preview = (QingdanBackupV2.inspectZip(bytes) as?
            QingdanBackupV2.InspectResult.Ok)?.preview
        QdSnapshotInfo(file, bytes, preview)
    }
    return QdDataIoStats(
        attachmentCount = attCount,
        attachmentBytes = attBytes,
        schedules = scheduleNames.size,
        courses = courseCount,
        dbBytes = dbBytes,
        cacheBytes = dirSize(context.cacheDir),
        snapshots = snapshots,
    )
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1024 * 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    else -> "%.2f GB".format(bytes / 1024.0 / 1024.0 / 1024.0)
}

/**
 * 导入预览对话框（自绘，规格 §9.2）：先给人看清「这包里有什么、
 * 会覆盖什么」再确认。无效包只有取消、没有确认钮。
 */
@Composable
private fun QdImportPreviewDialog(
    pending: QdPendingImport,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val preview = pending.preview
    val isSnapshot = pending.snapshotFile != null
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.surface)
                .padding(20.dp),
        ) {
            Text(
                when {
                    pending.invalidReason != null -> "无法导入"
                    isSnapshot -> "恢复这份快照？"
                    preview?.isV2 == true -> "导入全量备份？"
                    else -> "导入旧版备份？"
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            if (pending.invalidReason != null) {
                Text(
                    pending.invalidReason,
                    fontSize = 13.sp,
                    color = scheme.error,
                )
            } else if (preview != null) {
                val c = preview.counts
                val lines = mutableListOf<String>()
                if (preview.exportedAtText.isNotEmpty()) {
                    lines += "备份时间：${preview.exportedAtText}"
                }
                preview.appVersion?.let { lines += "应用版本：v$it" }
                lines += "任务 ${c.tasks} 条（已完成 ${c.tasksDone} · 垃圾桶 ${c.tasksTrashed}）"
                lines += "清单 ${c.lists} · 标签 ${c.tags} · 习惯 ${c.habits}" +
                    " · 倒数日 ${c.countdowns} · 模板 ${c.templates}"
                if (c.exams > 0) {
                    lines += "考试 ${c.exams} 场"
                }
                if (preview.isV2) {
                    lines += "课表 ${c.schedules} 张 · 课程 ${c.courses} 门"
                }
                lines += "附件 ${c.attachments} 个 · ${formatBytes(c.attachmentBytes)}"
                lines.forEach { line ->
                    Text(
                        line,
                        fontSize = 13.sp,
                        color = scheme.onSurface,
                        modifier = Modifier.padding(vertical = 1.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (!preview.isV2) {
                    Text(
                        "旧版备份：不含课表与设置，导入只覆盖清单数据，课表不受影响。",
                        fontSize = 13.sp,
                        color = scheme.error,
                    )
                }
                if (preview.isV2 && preview.includesSchedule) {
                    Text(
                        "包含课表：将整体覆盖当前全部课表。",
                        fontSize = 13.sp,
                        color = scheme.error,
                    )
                }
                if (preview.isV2 && preview.includesSettings) {
                    Text(
                        "包含设置：恢复后 WebDAV 与教务需重新配置（凭据从不进备份包）。",
                        fontSize = 13.sp,
                        color = scheme.onSurfaceVariantSummary,
                    )
                }
                Text(
                    if (isSnapshot) {
                        "恢复快照不会再拍新快照；恢复后如需反悔，请先手动导出当前备份。"
                    } else {
                        "导入前会自动给当前数据拍一份快照（保留最近 3 份），导错了可在本页回滚。"
                    },
                    fontSize = 13.sp,
                    color = scheme.onSurfaceVariantSummary,
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(scheme.surfaceContainerHigh)
                        .clickable { onCancel() }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("取消", fontSize = 14.sp, color = scheme.onSurface)
                }
                if (pending.invalidReason == null) {
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(scheme.primary)
                            .clickable { onConfirm() }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (isSnapshot) "恢复快照" else "确认导入",
                            fontSize = 14.sp,
                            color = scheme.onPrimary,
                        )
                    }
                }
            }
        }
    }
}

/** 通用两段确认对话框（自绘，与导入预览同款）。 */
@Composable
private fun QdConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.surface)
                .padding(20.dp),
        ) {
            Text(
                title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(8.dp))
            Text(body, fontSize = 13.sp, color = scheme.onSurfaceVariantSummary)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(scheme.surfaceContainerHigh)
                        .clickable { onCancel() }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("取消", fontSize = 14.sp, color = scheme.onSurface)
                }
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(scheme.primary)
                        .clickable { onConfirm() }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(confirmLabel, fontSize = 14.sp, color = scheme.onPrimary)
                }
            }
        }
    }
}
