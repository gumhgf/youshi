package com.haooz.chedule.qingdan

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.blurbottomsheet.LocalBlurBottomSheetContentExpanded
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.data.model.Course
import com.haooz.chedule.ui.components.text.material.Text
import kotlinx.coroutines.delay

/**
 * 关联课程独立页（0.3.1）：从任务编辑页的「关联课程」小按钮打开，与日期面板同款
 * BlurBottomSheet（同层级、同转场、同保活口径）。结构：
 * - 「不关联」一行（选中即解绑，类型与课节一并清）；
 * - 选课态：课程列表（与原 chips 同色源 course.colorRes），点行单选；
 * - 选了课程转入课节态：先是「关联类型」区（笔记 / 作业 / 备忘录 / 提醒 单选
 *   chips；刚选课程且还没类型时默认落「作业」），再是「关联到具体课节」区。
 * 顶栏 ✕ = 取消不改，✓ = 确认回写（onConfirm(courseId, linkType, sessions)，
 * 不关联时三者皆空）。
 *
 * 课节级关联（0.3.4）：课节态列出该课全部有效周次的课节实例（课程 + 周次
 * 定位，星期/节次由课程决定），点行多选切换；长按某行 = 以最近一次点选的
 * 周次为锚、把锚到本行之间的连续周次一并选中（范围选的等效实现）。
 * 不选任何课节 = 整课关联（0.3.1 以来的既有语义）。「更换课程」回到选课态，
 * 换课即清掉原课的课节选择。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun QingdanCourseLinkSheet(
    show: Boolean,
    courses: List<Course>,
    initialCourseId: String?,
    initialLinkType: String?,
    initialSessions: List<QdTaskSession> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (courseId: String?, linkType: String?, sessions: List<QdTaskSession>) -> Unit,
) {
    // 与日期面板同款保活：show 变 false 先不卸载，等退出动画播完再移除；
    // 临时选择用 session 做 key，退出期间 initial 变化不重置画面。
    var mounted by remember { mutableStateOf(show) }
    var session by remember { mutableIntStateOf(0) }
    LaunchedEffect(show) {
        if (show) {
            session++
            mounted = true
        } else if (mounted) {
            delay(360)
            mounted = false
        }
    }
    if (!mounted) return
    val scheme = NexioTheme.colorScheme

    var selCourseId by remember(session) { mutableStateOf(initialCourseId) }
    var selLinkType by remember(session) { mutableStateOf(initialLinkType) }
    var selSessions by remember(session) {
        mutableStateOf(initialSessions.filter { it.courseId == initialCourseId })
    }
    // 选课态 / 课节态：带初始课程进来直接落在课节态，否则先选课
    var pickingCourse by remember(session) { mutableStateOf(initialCourseId == null) }
    // 范围选的锚：最近一次点选切换过的周次
    var anchorWeek by remember(session) { mutableStateOf<Int?>(null) }

    val selCourse = courses.firstOrNull { it.id == selCourseId }
    // 该课全部有效周次（自定义周次优先，否则按起止周 + 单双周过滤）
    val activeWeeks = remember(selCourse?.id, selCourse?.selectedWeeks, selCourse?.startWeek, selCourse?.endWeek) {
        val course = selCourse ?: return@remember emptyList()
        if (course.selectedWeeks.isNotEmpty()) {
            course.selectedWeeks.distinct().sorted()
        } else {
            val lo = minOf(course.startWeek, course.endWeek)
            val hi = maxOf(course.startWeek, course.endWeek)
            if (hi < lo) emptyList() else (lo..hi).filter { course.isActiveInWeek(it) }
        }
    }

    fun sessionOf(course: Course, week: Int) = QdTaskSession(
        taskId = "",
        courseId = course.id,
        week = week,
        dayOfWeek = course.dayOfWeek,
        startSection = course.startSection,
        endSection = course.endSection,
    )

    QingdanAdaptiveSheet(
        show = show,
        title = "关联课程",
        dimBackground = true,
        predictiveBackEnabled = false,
        onDismissRequest = onDismiss,
        startAction = {
            Box(
                Modifier
                    .padding(start = 18.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Text("✕", fontSize = 15.sp, color = scheme.onSurface)
            }
        },
        endAction = {
            Box(
                Modifier
                    .padding(end = 18.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(scheme.primary)
                    .clickable {
                        onConfirm(
                            selCourseId,
                            if (selCourseId == null) null else selLinkType ?: QdLinkType.HOMEWORK,
                            if (selCourseId == null) emptyList() else selSessions,
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("✓", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = scheme.onPrimary)
            }
        },
    ) {
        val expanded = LocalBlurBottomSheetContentExpanded.current
        val windowHeight = with(LocalDensity.current) {
            LocalWindowInfo.current.containerSize.height.toDp()
        }
        Column(
            Modifier
                .fillMaxWidth()
                .then(
                    if (expanded) Modifier.fillMaxHeight()
                    // 0.3.4：默认档 0.56 → 0.68（浮窗高度系统性抬高，同任务编辑）
                    else Modifier.height(windowHeight * 0.68f),
                )
                .padding(start = 16.dp, end = 16.dp, top = 72.dp),
        ) {
            // ── 不关联 ──
            LinkOptionRow(
                selected = selCourseId == null,
                onClick = {
                    selCourseId = null
                    selLinkType = null
                    selSessions = emptyList()
                    pickingCourse = true
                },
            ) {
                Text("不关联", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
            }

            if (pickingCourse || selCourse == null) {
                // ── 选课态：课程列表 ──
                Text(
                    "选择课程",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
                )
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(courses, key = { it.id }) { course ->
                        LinkOptionRow(
                            selected = selCourseId == course.id,
                            onClick = {
                                if (selCourseId != course.id) {
                                    selSessions = emptyList()
                                }
                                selCourseId = course.id
                                if (selLinkType == null) selLinkType = QdLinkType.HOMEWORK
                                anchorWeek = null
                                pickingCourse = false
                            },
                        ) {
                            Box(
                                Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(course.colorRes.toInt())),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    course.name,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = scheme.onSurface,
                                )
                                val sub = listOf(course.teacher, course.classroom)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · ")
                                if (sub.isNotEmpty()) {
                                    Text(sub, fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
                                }
                            }
                        }
                    }
                    // 固定高度 + 内部列表滚动：末尾留白补容器下移量（0.3.2.1 口径）
                    item { Spacer(Modifier.height(10.dp + sheetBottomOverflow())) }
                }
            } else {
                // ── 课节态：已选课程 + 类型 + 课节多选 ──
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(selCourse.colorRes.toInt())),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        selCourse.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(scheme.surfaceContainerHigh)
                            .clickable { pickingCourse = true }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text("更换课程", fontSize = 12.5.sp, color = scheme.onSurface)
                    }
                }

                // ── 关联类型 ──
                Text(
                    "关联类型",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QdLinkType.all.forEach { (value, label) ->
                        LinkTypeChip(
                            label = label,
                            selected = (selLinkType ?: QdLinkType.HOMEWORK) == value,
                            onClick = { selLinkType = value },
                        )
                    }
                }

                // ── 课节多选 ──
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "关联到具体课节",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.weight(1f),
                    )
                    if (activeWeeks.isNotEmpty()) {
                        Text(
                            "全选",
                            fontSize = 12.5.sp,
                            color = scheme.primary,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    selSessions = activeWeeks.map { sessionOf(selCourse, it) }
                                }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                        Text(
                            "清空",
                            fontSize = 12.5.sp,
                            color = scheme.onSurfaceVariantSummary,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { selSessions = emptyList() }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    if (selSessions.isEmpty()) {
                        "不选课节 = 关联整门课；点选多节，长按可连选一段"
                    } else {
                        "已选 ${selSessions.size} 节课"
                    },
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(activeWeeks, key = { it }) { week ->
                        val selected = selSessions.any { it.week == week }
                        val probe = sessionOf(selCourse, week)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) scheme.primary.copy(alpha = 0.10f)
                                    else scheme.surfaceContainerHigh.copy(alpha = 0.55f),
                                )
                                .combinedClickable(
                                    onClick = {
                                        selSessions = if (selected) {
                                            selSessions.filter { it.week != week }
                                        } else {
                                            (selSessions + probe).sortedBy { it.week }
                                        }
                                        anchorWeek = week
                                    },
                                    onLongClick = {
                                        // 范围选：锚（最近点选的周次）到本行之间的
                                        // 连续周次一并选中；无锚时退化为选中本行
                                        val anchor = anchorWeek
                                        if (anchor == null || anchor == week) {
                                            if (!selected) {
                                                selSessions = (selSessions + probe).sortedBy { it.week }
                                            }
                                        } else {
                                            val lo = minOf(anchor, week)
                                            val hi = maxOf(anchor, week)
                                            val inRange = activeWeeks.filter { it in lo..hi }
                                            val merged = (selSessions.map { it.week }.toSet() + inRange)
                                            selSessions = merged.sorted().map { sessionOf(selCourse, it) }
                                        }
                                        anchorWeek = week
                                    },
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(21.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) scheme.primary else Color.Transparent)
                                    .then(
                                        if (selected) Modifier else Modifier.border(
                                            1.6.dp,
                                            scheme.onSurfaceVariantSummary,
                                            CircleShape,
                                        ),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Text("✓", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = scheme.onPrimary)
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                qdSessionLabel(probe),
                                fontSize = 14.5.sp,
                                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                color = scheme.onSurface,
                            )
                        }
                    }
                    if (activeWeeks.isEmpty()) {
                        item {
                            Text(
                                "这门课没有可定位的周次",
                                fontSize = 13.sp,
                                color = scheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(vertical = 6.dp),
                            )
                        }
                    }
                    item { Spacer(Modifier.height(10.dp + sheetBottomOverflow())) }
                }
            }
        }
    }
}

/** 单选行：左侧单选圆（选中实心点），整行可点，选中行淡底。 */
@Composable
private fun LinkOptionRow(
    selected: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (selected) Modifier.background(scheme.primary.copy(alpha = 0.10f))
                else Modifier,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(1.8.dp, if (selected) scheme.primary else scheme.onSurfaceVariantSummary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(scheme.primary),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        content()
    }
}

@Composable
private fun LinkTypeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = NexioTheme.colorScheme
    Box(
        Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) scheme.primary else scheme.surfaceContainerHigh)
            .then(
                if (selected) Modifier
                else Modifier.border(0.5.dp, scheme.outline.copy(alpha = 0.2f), RoundedCornerShape(9.dp)),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) scheme.onPrimary else scheme.onSurface,
        )
    }
}
