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
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.text.material.Text
import kotlinx.coroutines.delay

/**
 * 文件夹编辑面板（0.3.6）：改名 + 排序（上移/下移）+ 删除。
 *
 * 与清单编辑面板同款容器与保活口径（QingdanAdaptiveSheet、✕ 取消 / ✓ 保存）。
 * 文件夹排序不用拖动：文件夹组是变高区块（组头 + 组内清单行），拖动下标
 * 数学不成立，改用上移/下移按钮——点一次与相邻文件夹换位、立即落库，
 * 面板不关（session 不变，输入中的名字不丢）。
 * 删除两段确认，文案写明数据口径：删文件夹只把其下清单的 folder_id 置空
 * 回未归类，清单与任务一条不删（Repo.deleteFolder 事务保证）。
 */
@Composable
fun FolderEditSheet(
    folder: QdFolder?,
    /** 当前全部文件夹（按显示序）：定上移/下移的可用性与相邻目标。 */
    folders: List<QdFolder>,
    listCount: Int,
    onDismiss: () -> Unit,
    onRename: (QdFolder, String) -> Unit,
    onMove: (QdFolder, Int) -> Unit,
    onDelete: (QdFolder) -> Unit,
) {
    var mounted by remember { mutableStateOf(folder != null) }
    var lastFolder by remember { mutableStateOf(folder) }
    var session by remember { mutableIntStateOf(0) }
    LaunchedEffect(folder) {
        if (folder != null) {
            lastFolder = folder
            session++
            mounted = true
        } else if (mounted) {
            delay(360)
            mounted = false
        }
    }
    val renderFolder = lastFolder
    if (!mounted || renderFolder == null) return
    val scheme = NexioTheme.colorScheme
    var name by remember(session) { mutableStateOf(renderFolder.name) }
    var confirmingDelete by remember(session) { mutableStateOf(false) }
    // 排序位置按最新 folders 算（上移/下移落库后 Repo 回流新序，按钮可用性跟着变）
    val liveFolder = folders.firstOrNull { it.id == renderFolder.id } ?: renderFolder
    val index = folders.indexOfFirst { it.id == renderFolder.id }

    QingdanAdaptiveSheet(
        show = folder != null,
        title = "编辑文件夹",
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
                    .background(if (name.isBlank()) scheme.surfaceContainer else scheme.primary)
                    .clickable(enabled = name.isNotBlank()) {
                        onRename(renderFolder, name.trim())
                        onDismiss()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("✓", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = scheme.onPrimary)
            }
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 72.dp, bottom = 18.dp + sheetBottomOverflow()),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.surface)
                    .border(1.dp, scheme.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                BasicTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 15.sp, color = scheme.onSurface),
                    cursorBrush = SolidColor(scheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (name.isEmpty()) {
                            Text("文件夹名称", fontSize = 15.sp, color = scheme.onSurfaceVariantSummary)
                        }
                        inner()
                    },
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "共 $listCount 个清单",
                    fontSize = 12.sp, color = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.weight(1f),
                )
                // 排序：上移/下移与相邻文件夹换位，立即生效（面板保持打开）
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(scheme.surfaceContainerHigh)
                        .clickable(enabled = index > 0) { onMove(liveFolder, -1) }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        "上移",
                        fontSize = 12.5.sp,
                        color = if (index > 0) scheme.onSurface else scheme.onSurfaceVariantSummary,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(scheme.surfaceContainerHigh)
                        .clickable(enabled = index >= 0 && index < folders.lastIndex) {
                            onMove(liveFolder, 1)
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        "下移",
                        fontSize = 12.5.sp,
                        color = if (index >= 0 && index < folders.lastIndex) {
                            scheme.onSurface
                        } else {
                            scheme.onSurfaceVariantSummary
                        },
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            if (!confirmingDelete) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(scheme.error.copy(alpha = 0.12f))
                        .clickable { confirmingDelete = true }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                ) {
                    Text("删除文件夹", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = scheme.error)
                }
            } else {
                Column {
                    Text(
                        "删除文件夹「${renderFolder.name}」？其下 $listCount 个清单将回到未归类，清单和任务不会被删除。",
                        fontSize = 13.sp, color = scheme.onSurface,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(scheme.error)
                                .clickable {
                                    onDelete(renderFolder)
                                    onDismiss()
                                }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                        ) {
                            Text("确认删除", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = scheme.onPrimary)
                        }
                        Spacer(Modifier.width(10.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(scheme.surfaceContainerHigh)
                                .clickable { confirmingDelete = false }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                        ) {
                            Text("取消", fontSize = 13.sp, color = scheme.onSurface)
                        }
                    }
                }
            }
        }
    }
}
