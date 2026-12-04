package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.chedule.ui.components.text.material.Text
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * 视图批（0.4.0）：四象限 / 看板 / 时间线三个独立页（路由页）。
 *
 * 拖动口径：三页都用独立的简单长按拖放（detectDragGesturesAfterLongPress +
 * graphicsLayer 平移 + 落点按根坐标判区），与列表页已定版的手势状态机毫无
 * 关系、互不影响。落点判定靠各区（象限格/看板列）onGloballyPositioned 记下
 * 的根坐标包围盒，松手时指针根坐标落在哪个盒里就是哪个区。
 * 点任务卡 = 回清单页打开编辑（桥请求 + 切页 + popBack，与课程详情跳编辑同路）。
 */

private val QD_MONTH_DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日")

/** 视图页里的紧凑任务卡：标题 + 日期/清单小字；完成态灰字删除线。 */
@Composable
private fun ViewTaskCard(
    task: QdTask,
    listName: String?,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    // 性能：原来「今天/明天/昨天」的比较在每次重组里各调一次 LocalDate.now()，
    // 一屏几十张卡就是几十次系统时钟读取；这里取一次即可。
    val today = LocalDate.now()
    val todayPlus1 = today.plusDays(1)
    val todayMinus1 = today.minusDays(1)
    val accent = when (task.priority) {
        3 -> Color(0xFFE5484D)
        2 -> Color(0xFFF76B15)
        1 -> Color(0xFF3E9B4F)
        else -> scheme.primary
    }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (highlighted) {
                    Modifier.border(2.dp, scheme.primary, RoundedCornerShape(16.dp))
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick),
        colors = CardDefaults.defaultColors(
            accent.copy(alpha = if (task.done) 0.06f else 0.13f),
            scheme.onSurface,
        ),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                task.title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                color = if (task.done) scheme.onSurfaceVariantSummary else scheme.onSurface,
                textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
            )
            val meta = buildList {
                // 时间段（0.5.1）：与任务行同口径
                val rangeFull = qdRangeFullLabel(task)
                if (rangeFull != null) {
                    add(rangeFull)
                } else {
                    task.dueDate?.let { d ->
                        add(
                            when (d) {
                                today -> "今天"
                                todayPlus1 -> "明天"
                                todayMinus1 -> "昨天"
                                else -> d.format(QD_MONTH_DAY_FORMAT)
                            },
                        )
                    }
                    val rangeTime = qdRangeTimeLabel(task)
                    if (rangeTime != null) {
                        add(rangeTime)
                    } else {
                        task.dueTimeMinutes?.let { m -> add("%02d:%02d".format(m / 60, m % 60)) }
                    }
                }
                listName?.let { add(it) }
                if (task.attachments.isNotEmpty()) add("📎 ${task.attachments.size}")
            }
            if (meta.isNotEmpty()) {
                Text(
                    meta.joinToString(" · "),
                    fontSize = 11.sp,
                    color = scheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

/**
 * 长按拖放的单卡包装：拖动中卡片本体按累计位移平移（zIndex 抬高），
 * 松手把指针最终根坐标交给 [onDrop] 判区；拖完补发的那次 click 被吞掉。
 */
@Composable
private fun DraggableViewCard(
    task: QdTask,
    listName: String?,
    anyDragging: Boolean,
    onDragStateChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    onDrop: (task: QdTask, pointerRoot: Offset) -> Unit,
) {
    var dragging by remember(task.id) { mutableStateOf(false) }
    var dragOffset by remember(task.id) { mutableStateOf(Offset.Zero) }
    var rootTopLeft by remember(task.id) { mutableStateOf(Offset.Zero) }
    var grabLocal by remember(task.id) { mutableStateOf(Offset.Zero) }
    var suppressClick by remember(task.id) { mutableStateOf(false) }
    Box(
        Modifier
            .zIndex(if (dragging) 2f else 0f)
            .onGloballyPositioned { rootTopLeft = it.boundsInRoot().topLeft }
            .graphicsLayer {
                if (dragging) {
                    translationX = dragOffset.x
                    translationY = dragOffset.y
                    alpha = 0.92f
                }
            }
            .pointerInput(task.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset ->
                        dragging = true
                        grabLocal = offset
                        dragOffset = Offset.Zero
                        onDragStateChange(true)
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        dragOffset += amount
                    },
                    onDragEnd = {
                        val pointerRoot = rootTopLeft + grabLocal + dragOffset
                        dragging = false
                        dragOffset = Offset.Zero
                        suppressClick = true
                        onDragStateChange(false)
                        onDrop(task, pointerRoot)
                    },
                    onDragCancel = {
                        dragging = false
                        dragOffset = Offset.Zero
                        onDragStateChange(false)
                    },
                )
            },
    ) {
        ViewTaskCard(
            task = task,
            listName = listName,
            highlighted = dragging,
            onClick = {
                if (suppressClick) {
                    suppressClick = false
                } else if (!anyDragging) {
                    onClick()
                }
            },
        )
    }
}

// ── 四象限 ───────────────────────────────────────────────

/**
 * 四象限（0.4.0）：重要 = 优先级 中/高（>=2）；紧急 = 到期时刻在 24 小时内
 * 或已过期（无时刻按当天 09:00 算，与提醒基准同口径）。只显示未完成、
 * 未放弃任务。拖动落格改属性的映射（滴答口径）：
 * - 落入「重要」列：优先级 <2 时设为 高(3)，已重要保持原档；
 * - 落入「不重要」列：优先级 >=2 时设为 低(1)，已不重要保持；
 * - 落入「紧急」行：尚不紧急时把日期改为今天（时刻保留）；
 * - 落入「不紧急」行：正紧急时把日期顺延到 3 天后（时刻保留）。
 */
@Composable
fun QuadrantPage(
    repo: QingdanRepo,
    tasks: List<QdTask>,
    lists: List<QdList>,
    onOpenTask: (QdTask) -> Unit,
    scrollBehavior: SharedScrollBehavior? = null,
) {
    val scheme = NexioTheme.colorScheme
    val listById = remember(lists) { lists.associateBy { it.id } }
    fun isUrgent(task: QdTask, horizon: Long): Boolean {
        val due = QdReminderScheduler.dueMillis(task) ?: return false
        return due <= horizon
    }
    fun isImportant(task: QdTask): Boolean = task.priority >= 2
    // 性能：四象限分桶原来在正文里跑（4 次全量 filter，且每帧都算）。改成按
    // 「任务集 + 分钟级时间片」remember——四象限的「紧急」是相对当前时刻 24h
    // 判定，用分钟粒度做键既保证语义新鲜又不会每帧失效。
    val minuteBucket = System.currentTimeMillis() / 60_000L
    val quadrants: List<Triple<String, Color, List<QdTask>>> = remember(tasks, minuteBucket) {
        val horizon = System.currentTimeMillis() + 24 * 60 * 60 * 1000L
        val visible = tasks.filter { !it.done && !it.abandoned }
        listOf(
            Triple("重要 · 紧急", Color(0xFFE5484D), visible.filter { isImportant(it) && isUrgent(it, horizon) }),
            Triple("重要 · 不紧急", Color(0xFFF76B15), visible.filter { isImportant(it) && !isUrgent(it, horizon) }),
            Triple("不重要 · 紧急", Color(0xFF3E9B4F), visible.filter { !isImportant(it) && isUrgent(it, horizon) }),
            Triple("不重要 · 不紧急", Color(0xFF7FA8D9), visible.filter { !isImportant(it) && !isUrgent(it, horizon) }),
        )
    }
    var cellBounds by remember { mutableStateOf<Map<Int, Rect>>(emptyMap()) }
    var anyDragging by remember { mutableStateOf(false) }

    fun handleDrop(task: QdTask, pointerRoot: Offset) {
        val targetIndex = cellBounds.entries.firstOrNull { (_, rect) ->
            pointerRoot.x >= rect.left && pointerRoot.x <= rect.right &&
                pointerRoot.y >= rect.top && pointerRoot.y <= rect.bottom
        }?.key ?: return
        val targetImportant = targetIndex == 0 || targetIndex == 1
        val targetUrgent = targetIndex == 0 || targetIndex == 2
        if (targetImportant && task.priority < 2) {
            repo.batchSetPriority(listOf(task.id), 3)
        } else if (!targetImportant && task.priority >= 2) {
            repo.batchSetPriority(listOf(task.id), 1)
        }
        val today = LocalDate.now()
        val dropHorizon = System.currentTimeMillis() + 24 * 60 * 60 * 1000L
        if (targetUrgent && !isUrgent(task, dropHorizon)) {
            repo.setTaskDueDate(task, today)
        } else if (!targetUrgent && isUrgent(task, dropHorizon)) {
            repo.setTaskDueDate(task, today.plusDays(3))
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .collapsibleTopInset(scrollBehavior)
            .padding(start = 16.dp, end = 16.dp, top = qingdanDocTopPadding(), bottom = 16.dp),
    ) {
        Text(
            "长按拖动任务到其它象限，优先级与日期会按落点自动调整",
            fontSize = 12.sp,
            color = scheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            listOf(0 to 1, 2 to 3).forEach { (leftIndex, rightIndex) ->
                Row(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    listOf(leftIndex, rightIndex).forEach { index ->
                        val (label, color, cellTasks) = quadrants[index]
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(16.dp))
                                .background(color.copy(alpha = 0.08f))
                                .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                .onGloballyPositioned { coordinates ->
                                    cellBounds = cellBounds + (index to coordinates.boundsInRoot())
                                }
                                .padding(8.dp),
                        ) {
                            Text(
                                "$label · ${cellTasks.size}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = color,
                            )
                            Spacer(Modifier.height(6.dp))
                            Column(
                                Modifier
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                cellTasks.forEach { task ->
                                    DraggableViewCard(
                                        task = task,
                                        listName = listById[task.listId]?.name,
                                        anyDragging = anyDragging,
                                        onDragStateChange = { anyDragging = it },
                                        onClick = { onOpenTask(task) },
                                        onDrop = { dropped, pointer -> handleDrop(dropped, pointer) },
                                    )
                                }
                                if (cellTasks.isEmpty()) {
                                    Text(
                                        "（空）",
                                        fontSize = 11.5.sp,
                                        color = scheme.onSurfaceVariantSummary,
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

// ── 看板 ─────────────────────────────────────────────────

/**
 * 看板（0.4.0）：按清单分列（列序同清单序），列内未完成在前、已完成灰显
 * 在后。长按拖动跨列 = 改清单归属。列宽 232dp，横向滑动看更多列；
 * 拖动进行中横滑锁定，避免拖到一半列跟着跑。
 */
@Composable
fun KanbanPage(
    repo: QingdanRepo,
    tasks: List<QdTask>,
    lists: List<QdList>,
    onOpenTask: (QdTask) -> Unit,
    scrollBehavior: SharedScrollBehavior? = null,
) {
    val scheme = NexioTheme.colorScheme
    var columnBounds by remember { mutableStateOf<Map<String, Rect>>(emptyMap()) }
    var anyDragging by remember { mutableStateOf(false) }
    // 性能：列内任务表只跟 tasks 有关，remember 一次即可。此前 `filter + sortedWith`
    // 写在 LazyRow 的 items lambda 里，而列坐标回写（columnBounds）会触发整页重组，
    // 于是拖拽时每帧都要把所有列全量筛一遍、排一遍。
    val tasksByList = remember(tasks) {
        tasks.filter { !it.abandoned }
            .groupBy { it.listId }
            .mapValues { (_, listTasks) ->
                listTasks.sortedWith(
                    compareBy<QdTask> { it.done }
                        .thenByDescending { it.pinned }
                        .thenBy { it.sortOrder },
                )
            }
    }

    fun handleDrop(task: QdTask, pointerRoot: Offset) {
        val targetListId = columnBounds.entries.firstOrNull { (_, rect) ->
            pointerRoot.x >= rect.left && pointerRoot.x <= rect.right
        }?.key ?: return
        if (targetListId != task.listId) {
            repo.moveTaskToList(task, targetListId)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .collapsibleTopInset(scrollBehavior)
            .padding(top = qingdanDocTopPadding(), bottom = 16.dp),
    ) {
        Text(
            "长按拖动任务到其它列即可换清单",
            fontSize = 12.sp,
            color = scheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(
            Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            userScrollEnabled = !anyDragging,
        ) {
            items(lists, key = { it.id }) { list ->
                val columnTasks = tasksByList[list.id].orEmpty()
                Column(
                    Modifier
                        .width(232.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(list.color).copy(alpha = 0.10f))
                        .border(1.dp, Color(list.color).copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .onGloballyPositioned { coordinates ->
                            columnBounds = columnBounds + (list.id to coordinates.boundsInRoot())
                        }
                        .padding(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .padding(end = 6.dp)
                                .background(Color(list.color), RoundedCornerShape(50))
                                .size(10.dp),
                        )
                        Text(
                            list.name,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${columnTasks.count { !it.done }} 待办",
                            fontSize = 11.5.sp,
                            color = scheme.onSurfaceVariantSummary,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        userScrollEnabled = !anyDragging,
                    ) {
                        items(columnTasks, key = { it.id }) { task ->
                            DraggableViewCard(
                                task = task,
                                listName = null,
                                anyDragging = anyDragging,
                                onDragStateChange = { anyDragging = it },
                                onClick = { onOpenTask(task) },
                                onDrop = { dropped, pointer -> handleDrop(dropped, pointer) },
                            )
                        }
                        if (columnTasks.isEmpty()) {
                            item {
                                Text(
                                    "（空）",
                                    fontSize = 11.5.sp,
                                    color = scheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── 时间线 ───────────────────────────────────────────────

private val QD_WEEKDAY_NAMES = listOf("一", "二", "三", "四", "五", "六", "日")

/**
 * 时间线（0.4.0）：只列有日期的任务，按日期纵轴：已过期（最早在前）→
 * 今天 → 明天 → 之后逐日成组。已完成照常显示（灰字）。点卡回清单页编辑。
 */
@Composable
fun TimelinePage(
    tasks: List<QdTask>,
    lists: List<QdList>,
    onOpenTask: (QdTask) -> Unit,
    scrollBehavior: SharedScrollBehavior? = null,
) {
    val scheme = NexioTheme.colorScheme
    val listById = remember(lists) { lists.associateBy { it.id } }
    val today = LocalDate.now()
    // 性能：过滤/分组/排序整条管线 remember 起来（键：任务集 + 今天）。原来裸写在
    // 正文里，本页任何一次重组（顶栏折叠进度、弹窗、切页）都要把全量任务扫三遍
    // 再建一次有序 map；日期跨天时 today 变化会自动失效重算。
    val timeline = remember(tasks, today) {
        val dated = tasks.filter { !it.abandoned && it.dueDate != null }
        val overdue = dated.filter { it.dueDate!!.isBefore(today) }
            .sortedWith(compareBy<QdTask> { it.dueDate }.thenBy { it.dueTimeMinutes ?: Int.MAX_VALUE })
        val futureByDate = dated.filter { !it.dueDate!!.isBefore(today) }
            .groupBy { it.dueDate!! }
            .toSortedMap()
            .mapValues { (_, dayTasks) ->
                dayTasks.sortedWith(
                    compareBy<QdTask> { it.done }.thenBy { it.dueTimeMinutes ?: Int.MAX_VALUE },
                )
            }
        Triple(dated, overdue, futureByDate)
    }
    val dated = timeline.first
    val overdue = timeline.second
    val futureByDate = timeline.third

    LazyColumn(
        Modifier.fillMaxSize().qingdanDocScroll(scrollBehavior),
        contentPadding = qingdanDocPadding(hasSmallTitle = false),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (dated.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) {
                    Text("还没有带日期的任务", fontSize = 14.sp, color = scheme.onSurfaceVariantSummary)
                }
            }
        }
        if (overdue.isNotEmpty()) {
            item { TimelineHeader("已过期 · ${overdue.size}", scheme.error) }
            items(overdue, key = { it.id }) { task ->
                ViewTaskCard(
                    task = task,
                    listName = listById[task.listId]?.name,
                    highlighted = false,
                    onClick = { onOpenTask(task) },
                )
            }
        }
        futureByDate.forEach { (date, dayTasks) ->
            val label = when (date) {
                today -> "今天"
                today.plusDays(1) -> "明天"
                else -> "${date.monthValue}月${date.dayOfMonth}日"
            } + " · 周${QD_WEEKDAY_NAMES[date.dayOfWeek.value - 1]}"
            item(key = "tl-$date") { TimelineHeader("$label · ${dayTasks.size}", scheme.onSurface) }
            items(dayTasks, key = { it.id }) { task ->
                ViewTaskCard(
                    task = task,
                    listName = listById[task.listId]?.name,
                    highlighted = false,
                    onClick = { onOpenTask(task) },
                )
            }
        }
    }
}

@Composable
private fun TimelineHeader(text: String, color: Color) {
    Box(
        Modifier
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(50))
            .background(NexioTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = color)
    }
}
