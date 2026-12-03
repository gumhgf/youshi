package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.data.model.Course
import com.haooz.chedule.ui.components.TabletNavSideState
import com.haooz.chedule.ui.components.text.material.Text
import com.haooz.chedule.ui.qingdan.QingdanMenuBridge

/**
 * 备注融合（0.3.4）：原版课程详情页备注区下方的「这节课的待办」块。
 *
 * 经 [QingdanMenuBridge.courseSessionContent] 槽位注入到原版 CourseDetailCard
 * （卡片内、备注块之下），装配点在 MainActivity。内容 = 已关联到这节课
 * （课程 + 周次精确命中 qd_task_session）的任务：勾选圆圈当场完成/取消，
 * 点行跳清单页打开该任务编辑；底部「＋ 新建关联任务」跳清单页打开新建
 * 编辑器并预置这节课的关联（课程 + 该课节 + 类型默认作业）。
 *
 * 跨页签动作的顺序固定为：先关详情页 → 写桥请求 → 写 pendingMainTab 切页
 * （页号 1 = 清单，0.3.3 起手机/平板一致）；清单页体用 LaunchedEffect
 * 消费请求打开编辑器。切页后详情页随课表页一起离场，不会残留在清单页上。
 */
@Composable
fun QingdanSessionTasksBlock(
    repo: QingdanRepo,
    courses: List<Course>,
    courseId: String,
    week: Int,
    dismissSheet: () -> Unit,
) {
    val tasks by repo.tasks.collectAsState()
    val scheme = NexioTheme.colorScheme
    val course = courses.firstOrNull { it.id == courseId }
    val sessionTasks = tasks.filter { task ->
        task.sessions.any { it.courseId == courseId && it.week == week }
    }

    fun jumpToChecklist(action: () -> Unit) {
        dismissSheet()
        action()
        // 清单页签页号：0.3.3 页号契约统一后两形态恒为 1
        TabletNavSideState.pendingMainTab = 1
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "这节课的待办",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (sessionTasks.isNotEmpty()) {
                Text(
                    "${sessionTasks.count { !it.done }}/${sessionTasks.size} 未完成",
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariantSummary,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        sessionTasks.forEach { task ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        jumpToChecklist { QingdanMenuBridge.requestEditTask(task.id) }
                    }
                    .padding(horizontal = 6.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(21.dp)
                        .clip(CircleShape)
                        .background(
                            if (task.done) scheme.primary else scheme.surfaceContainerHigh,
                        )
                        .then(
                            if (task.done) Modifier else Modifier.border(
                                1.6.dp,
                                scheme.onSurfaceVariantSummary,
                                CircleShape,
                            ),
                        )
                        .clickable { repo.setTaskDone(task, !task.done) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (task.done) {
                        Text("✓", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = scheme.onPrimary)
                    }
                }
                Spacer(Modifier.width(9.dp))
                Text(
                    task.title,
                    fontSize = 14.sp,
                    color = if (task.done) scheme.onSurfaceVariantSummary else scheme.onSurface,
                    textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (sessionTasks.isEmpty()) {
            Text(
                "还没有关联到这节课的任务",
                fontSize = 12.5.sp,
                color = scheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(scheme.primary.copy(alpha = 0.12f))
                .clickable {
                    jumpToChecklist {
                        QingdanMenuBridge.requestNewSessionTask(courseId, week)
                    }
                }
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "＋ 新建关联任务${course?.let { "（${it.name} · 第${week}周）" } ?: ""}",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.primary,
            )
        }
    }
}
