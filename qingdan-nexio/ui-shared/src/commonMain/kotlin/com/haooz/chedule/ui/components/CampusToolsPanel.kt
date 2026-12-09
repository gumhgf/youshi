// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.chedule.ui.components.text.miuix.Text
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.checkboxpreference.CheckboxPreference
import com.haooz.nexioui.icon.MinimalIcons
import com.haooz.nexioui.navigationback.NavigationBackHandlerFor
import com.haooz.nexioui.theme.NexioTheme
import kotlin.math.abs

// ────────────────────────────────────────────────────────────────────────────
// 持久化
// ────────────────────────────────────────────────────────────────────────────

/**
 * 「常用工具」面板偏好（0.6.x）。
 *
 * 与项目其余清单偏好同文件同口径：[AppStorage.store] 的 `app_preferences`，
 * 键名见下，Android / iOS / 桌面共读共写，改完无需重启即生效。
 */
object CampusToolPrefs {
    /** 面板总开关：false 时手机底栏上方的把手与面板都不出现。 */
    const val KEY = "campus_tool_panel_enabled"

    /** 工具 id 序列（逗号分隔，顺序即面板内网格顺序）。 */
    const val KEY_ITEMS = "campus_tool_items"

    private const val PREFS_NAME = "app_preferences"

    private const val DEFAULT_ITEMS = "grades,shower,new_task,dorm_power,classroom,express"

    /** 面板是否启用，默认开。 */
    fun enabled(): Boolean =
        AppStorage.store(PREFS_NAME).getBoolean(KEY, true)

    /** 写面板总开关。 */
    fun setEnabled(value: Boolean) {
        AppStorage.store(PREFS_NAME).edit { putBoolean(KEY, value) }
    }

    /** 读取已启用的工具 id（按用户排序），默认 6 项。 */
    fun items(): List<String> {
        val raw = AppStorage.store(PREFS_NAME).getString(KEY_ITEMS, DEFAULT_ITEMS)
        return raw.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    /** 写工具 id 序列（调用方保证是 [CampusToolCatalog] 里的合法 id）。 */
    fun setItems(ids: List<String>) {
        val joined = ids.filter { it.isNotBlank() }.joinToString(",")
        AppStorage.store(PREFS_NAME).edit { putString(KEY_ITEMS, joined) }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// 工具定义
// ────────────────────────────────────────────────────────────────────────────

/**
 * 一个常用工具。
 *
 * @param id 稳定 id（持久化用，不能改）。
 * @param title 卡片主标题。
 * @param subtitle 一行副标题 / 状态。
 * @param icon 线框图标（双风格共用）。
 * @param badge 右上角角标（「即将推出」）；null 不画。
 * @param enabled 是否可点；false 为占位（点击不下发）。
 */
data class CampusTool(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val badge: String? = null,
    val enabled: Boolean = true,
)

/** 内置工具表：覆盖面板可用到的全部 id。 */
object CampusToolCatalog {
    val all: List<CampusTool> = listOf(
        CampusTool(
            id = "grades",
            title = "成绩查询",
            subtitle = "按学期查看成绩、学分与绩点",
            icon = MinimalIcons.Grades,
        ),
        CampusTool(
            id = "shower",
            title = "洗澡",
            subtitle = "查看浴室空闲与热水",
            icon = MinimalIcons.Water,
        ),
        CampusTool(
            id = "new_task",
            title = "新建任务",
            subtitle = "快速记一条待办",
            icon = MinimalIcons.Add,
        ),
        CampusTool(
            id = "dorm_power",
            title = "宿舍电费",
            subtitle = "即将推出",
            icon = MinimalIcons.Water,
            badge = "即将推出",
            enabled = false,
        ),
        CampusTool(
            id = "air_power",
            title = "空调电费",
            subtitle = "即将推出",
            icon = MinimalIcons.Water,
            badge = "即将推出",
            enabled = false,
        ),
        CampusTool(
            id = "classroom",
            title = "空闲教室",
            subtitle = "即将推出",
            icon = MinimalIcons.Campus,
            badge = "即将推出",
            enabled = false,
        ),
        CampusTool(
            id = "express",
            title = "快递",
            subtitle = "即将推出",
            icon = MinimalIcons.Export,
            badge = "即将推出",
            enabled = false,
        ),
        CampusTool(
            id = "add_course",
            title = "新建课程",
            subtitle = "在课表中添加一门课",
            icon = MinimalIcons.Add,
        ),
    )

    private val byId: Map<String, CampusTool> = all.associateBy { it.id }

    fun find(id: String): CampusTool? = byId[id]
}

// ────────────────────────────────────────────────────────────────────────────
// 把手
// ────────────────────────────────────────────────────────────────────────────

/**
 * 底栏上方的居中把手（0.6.x）。
 *
 * - 视觉：40dp × 4dp 圆角条，颜色取主题 [NexioTheme.colorScheme.outline]，
 *   深色 / 玻璃下都不自绘背景，跟随 token；
 * - 触摸：外层留 24dp 高的独立小热区（不拦截底栏本身点击），点按打开面板，
 *   向上滑动超过 24dp 也打开面板；用单个 [pointerInput] 手势循环实现，
 *   避免 tap 与 drag 两套识别器抢事件。
 */
@Composable
fun CampusToolsHandle(
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val outline = NexioTheme.colorScheme.outline
    Box(
        modifier = modifier
            .width(120.dp)
            .height(24.dp)
            .pointerInput(onOpen) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val thresholdPx = 24.dp.toPx()
                    var totalDy = 0f
                    var dragged = false
                    var fired = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        totalDy += change.position.y - change.previousPosition.y
                        if (!dragged && abs(totalDy) > viewConfiguration.touchSlop) dragged = true
                        if (!fired && totalDy < -thresholdPx) {
                            fired = true
                            change.consume()
                            onOpen()
                        }
                        if ((dragged || fired) && change.pressed) change.consume()
                    }
                    // 没拖动就是一次普通点按
                    if (!fired && !dragged) onOpen()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 40.dp, height = 4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(outline),
        )
    }
}

// ────────────────────────────────────────────────────────────────────────────
// 面板
// ────────────────────────────────────────────────────────────────────────────

/**
 * 全局常用工具面板（0.6.x，手机底栏把手拉起）。
 *
 * 结构：全屏半透明 scrim（点击关闭）+ 底部 [Card] 容器（标题「常用工具」+
 * 双列 [CampusModuleCard] 网格 + 底部「编辑」按钮）。容器**不做页面级风格判断**，
 * 直接用 [Card] 的主题 token，深色 / 玻璃下不会自绘背景。
 *
 * 编辑模式：面板内切到 `editing`，显示全部工具的复选框列表（勾选增删、
 * 「上移 / 下移」调序），「保存」写回 [CampusToolPrefs]。
 *
 * 返回键通过 [NavigationBackHandlerFor] 关闭；进出用 [AnimatedVisibility]
 * fade + slide。
 */
@Composable
fun CampusToolsPanel(
    show: Boolean,
    onDismiss: () -> Unit,
    onTool: (String) -> Unit,
) {
    // 返回键关闭（仅在展示时挂载）；onBackCancelled 是现网 API 的必填参数，这里无需处理取消态
    NavigationBackHandlerFor(
        enabled = show,
        onBackCompleted = onDismiss,
        onBackCancelled = {},
    )

    // 当前展示的 id 序列：进面板时从偏好同步，编辑保存后本地更新
    var panelIds by remember { mutableStateOf(CampusToolPrefs.items()) }
    var editing by remember { mutableStateOf(false) }
    var editIds by remember { mutableStateOf<List<String>>(emptyList()) }

    // 每次打开都重新读取偏好并退出编辑态，避免残留上一次的临时排序
    LaunchedEffect(show) {
        if (show) {
            panelIds = CampusToolPrefs.items()
            editing = false
        }
    }

    val scheme = NexioTheme.colorScheme
    val bottomInset = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize()) {
        // 半透明 scrim：点击关闭（无涟漪）
        AnimatedVisibility(
            visible = show,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onDismiss() },
            )
        }

        // 底部 Card 容器：从底部滑入
        AnimatedVisibility(
            visible = show,
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = bottomInset + 12.dp),
                insideMargin = PaddingValues(16.dp),
            ) {
                Text(
                    text = "常用工具",
                    color = scheme.onSurface,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(12.dp))

                if (editing) {
                    CampusToolsEditor(
                        editIds = editIds,
                        onToggle = { id, on ->
                            editIds = if (on) editIds + id else editIds - id
                        },
                        onMoveUp = { id ->
                            val i = editIds.indexOf(id)
                            if (i > 0) {
                                editIds = editIds.toMutableList().also {
                                    val v = it.removeAt(i)
                                    it.add(i - 1, v)
                                }
                            }
                        },
                        onMoveDown = { id ->
                            val i = editIds.indexOf(id)
                            if (i >= 0 && i < editIds.lastIndex) {
                                editIds = editIds.toMutableList().also {
                                    val v = it.removeAt(i)
                                    it.add(i + 1, v)
                                }
                            }
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FlatTextButton(
                            text = "取消",
                            onClick = { editing = false },
                            minWidth = 0.dp,
                            minHeight = 0.dp,
                            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        )
                        Spacer(Modifier.weight(1f))
                        FlatTextButton(
                            text = "保存",
                            onClick = {
                                CampusToolPrefs.setItems(editIds)
                                panelIds = editIds
                                editing = false
                            },
                            minWidth = 0.dp,
                            minHeight = 0.dp,
                            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                } else {
                    CampusToolsGrid(
                        tools = panelIds.mapNotNull { CampusToolCatalog.find(it) },
                        onTool = onTool,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Spacer(Modifier.weight(1f))
                        FlatTextButton(
                            text = "编辑",
                            onClick = {
                                editIds = panelIds
                                editing = true
                            },
                            minWidth = 0.dp,
                            minHeight = 0.dp,
                            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 双列卡片网格：每张卡 `weight(1f)`，2 个一行，奇数补空位。 */
@Composable
private fun CampusToolsGrid(
    tools: List<CampusTool>,
    onTool: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        tools.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                row.forEach { tool ->
                    CampusModuleCard(
                        icon = tool.icon,
                        title = tool.title,
                        subtitle = tool.subtitle,
                        badge = tool.badge,
                        enabled = tool.enabled,
                        onClick = if (tool.enabled) ({ onTool(tool.id) }) else null,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

/** 编辑列表：已选工具按顺序排在前面（可上移 / 下移），未选工具在下（可勾选加入）。 */
@Composable
private fun CampusToolsEditor(
    editIds: List<String>,
    onToggle: (String, Boolean) -> Unit,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
) {
    val selected = editIds.mapNotNull { CampusToolCatalog.find(it) }
    val unselected = CampusToolCatalog.all.filter { it.id !in editIds }
    val ordered = selected + unselected

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        ordered.forEach { tool ->
            val index = editIds.indexOf(tool.id)
            CheckboxPreference(
                title = tool.title,
                summary = tool.subtitle,
                checked = index >= 0,
                onCheckedChange = { on -> onToggle(tool.id, on) },
                endActions = {
                    if (index >= 0) {
                        FlatTextButton(
                            text = "上移",
                            onClick = { onMoveUp(tool.id) },
                            enabled = index > 0,
                            minWidth = 0.dp,
                            minHeight = 0.dp,
                            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        )
                        FlatTextButton(
                            text = "下移",
                            onClick = { onMoveDown(tool.id) },
                            enabled = index < editIds.lastIndex,
                            minWidth = 0.dp,
                            minHeight = 0.dp,
                            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                },
            )
        }
    }
}
