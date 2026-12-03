package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.text.material.Text
import kotlinx.coroutines.delay

/**
 * 任务编辑页的标签面板（0.3.2.2）：替代顶行摊开的标签 chips 墙，从「标签」
 * 小按钮点开。与选择清单面板同款 BlurBottomSheet 口径（同层级、保活退场、
 * 内容自适应封顶 85%、底部补 [sheetBottomOverflow]）。
 *
 * 面板内一站式完成三件事：
 * - 选择：点行多选/取消（选中行淡主色底 + ✓），面板不关、可连选；
 * - 新建：顶部「＋ 新建标签」展开行内输入，建完由调用方当场选中
 *   （同名已有则直接选中那个，判定在调用方）；
 * - 管理（[onRename]/[onDelete] 非空时才出现）：每行「改名」进本行内联
 *   编辑（输入 + 保存/取消）；「删除」进本行两段确认（文案明示只解除
 *   任务关联、不删任务），确认后调用方删标签并同步本地状态。
 *
 * 选择与标签数据都是调用方的状态（面板只转发回调），Repo refresh 合流后
 * 列表自然更新；退出动画期间靠保活撑住画面。
 */
@Composable
fun QingdanTagSheet(
    show: Boolean,
    tags: List<QdTag>,
    selectedIds: Set<String>,
    onDismiss: () -> Unit,
    onToggle: (QdTag) -> Unit,
    onCreate: ((String) -> Unit)? = null,
    onRename: ((QdTag, String) -> Unit)? = null,
    onDelete: ((QdTag) -> Unit)? = null,
) {
    // 与编辑/日期/清单弹窗同款保活：show 变 false 先不卸载，等退出动画播完再移除。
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

    // 行内编辑态：同一时刻至多一行处于改名/删确认/新建输入，互斥由这组状态保证。
    var creating by remember(session) { mutableStateOf(false) }
    var newName by remember(session) { mutableStateOf("") }
    var renamingId by remember(session) { mutableStateOf<String?>(null) }
    var renameText by remember(session) { mutableStateOf("") }
    var deletingId by remember(session) { mutableStateOf<String?>(null) }

    QingdanAdaptiveSheet(
        show = show,
        title = "标签",
        dimBackground = true,
        predictiveBackEnabled = false,
        onDismissRequest = onDismiss,
    ) {
        // 与选择清单面板同口径：可用高度（窗口高 − 键盘高）的 85% 封顶，
        // 少时内容高度、多时超出滚动；底部补 overflow 防末行被裁。
        val density = LocalDensity.current
        val availableHeight = with(density) {
            LocalWindowInfo.current.containerSize.height.toDp()
        } - with(density) { WindowInsets.ime.getBottom(density).toDp() }
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = (availableHeight * 0.85f).coerceAtLeast(0.dp))
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 72.dp, bottom = 18.dp + sheetBottomOverflow()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // ── 新建：展开行内输入，建完收起（选中与同名判定在调用方）──
            if (onCreate != null) {
                if (creating) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(scheme.surfaceContainerHigh)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            textStyle = TextStyle(fontSize = 14.sp, color = scheme.onSurface),
                            cursorBrush = SolidColor(scheme.primary),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            decorationBox = { inner ->
                                if (newName.isEmpty()) {
                                    Text("新标签名", fontSize = 14.sp, color = scheme.onSurfaceVariantSummary)
                                }
                                inner()
                            },
                        )
                        TagSheetPill(
                            text = "添加",
                            filled = true,
                            enabled = newName.isNotBlank(),
                            onClick = {
                                onCreate(newName.trim())
                                newName = ""
                                creating = false
                            },
                        )
                        Spacer(Modifier.width(6.dp))
                        TagSheetPill(
                            text = "取消",
                            filled = false,
                            onClick = {
                                creating = false
                                newName = ""
                            },
                        )
                    }
                } else {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(scheme.surfaceContainerHigh)
                            .clickable {
                                creating = true
                                renamingId = null
                                deletingId = null
                            }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("＋ 新建标签", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = scheme.primary)
                    }
                }
            }

            if (tags.isEmpty()) {
                Text(
                    "还没有标签",
                    fontSize = 13.sp,
                    color = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }

            // ── 标签行：普通（点选 + 管理入口）/ 改名（行内编辑）/ 删除（行内确认）──
            tags.forEach { tag ->
                val selected = selectedIds.contains(tag.id)
                when {
                    renamingId == tag.id && onRename != null -> {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(scheme.surfaceContainerHigh)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(tag.color)))
                            Spacer(Modifier.width(10.dp))
                            BasicTextField(
                                value = renameText,
                                onValueChange = { renameText = it },
                                textStyle = TextStyle(fontSize = 15.sp, color = scheme.onSurface),
                                cursorBrush = SolidColor(scheme.primary),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                decorationBox = { inner ->
                                    if (renameText.isEmpty()) {
                                        Text("标签名", fontSize = 15.sp, color = scheme.onSurfaceVariantSummary)
                                    }
                                    inner()
                                },
                            )
                            TagSheetPill(
                                text = "保存",
                                filled = true,
                                enabled = renameText.isNotBlank(),
                                onClick = {
                                    val name = renameText.trim()
                                    if (name.isNotEmpty() && name != tag.name) {
                                        onRename(tag, name)
                                    }
                                    renamingId = null
                                },
                            )
                            Spacer(Modifier.width(6.dp))
                            TagSheetPill(
                                text = "取消",
                                filled = false,
                                onClick = { renamingId = null },
                            )
                        }
                    }
                    deletingId == tag.id && onDelete != null -> {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(scheme.error.copy(alpha = 0.10f))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "删除「${tag.name}」？仅解除任务关联",
                                fontSize = 13.5.sp,
                                color = scheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            TagSheetPill(
                                text = "删除",
                                filled = true,
                                danger = true,
                                onClick = {
                                    onDelete(tag)
                                    deletingId = null
                                },
                            )
                            Spacer(Modifier.width(6.dp))
                            TagSheetPill(
                                text = "取消",
                                filled = false,
                                onClick = { deletingId = null },
                            )
                        }
                    }
                    else -> {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) scheme.primary.copy(alpha = 0.12f)
                                    else scheme.surfaceContainerHigh,
                                )
                                .clickable { onToggle(tag) }
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(tag.color)))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "#${tag.name}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                Text("✓", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
                                Spacer(Modifier.width(10.dp))
                            }
                            if (onRename != null) {
                                Box(
                                    Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            renamingId = tag.id
                                            renameText = tag.name
                                            deletingId = null
                                            creating = false
                                        }
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text("改名", fontSize = 12.5.sp, color = scheme.onSurfaceVariantSummary)
                                }
                            }
                            if (onDelete != null) {
                                Box(
                                    Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            deletingId = tag.id
                                            renamingId = null
                                            creating = false
                                        }
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text("删除", fontSize = 12.5.sp, color = scheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 标签面板里的小胶囊按钮：filled 主色（danger 时红）实心，其余纯文字。 */
@Composable
private fun TagSheetPill(
    text: String,
    filled: Boolean,
    danger: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .then(
                if (filled) {
                    Modifier.background(
                        when {
                            !enabled -> scheme.surfaceContainer
                            danger -> scheme.error
                            else -> scheme.primary
                        },
                    )
                } else {
                    Modifier
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (filled) 14.dp else 10.dp, vertical = 6.dp),
    ) {
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = if (filled) FontWeight.SemiBold else FontWeight.Normal,
            color = if (filled) scheme.onPrimary else scheme.onSurfaceVariantSummary,
        )
    }
}
