package com.haooz.chedule.qingdan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.window.isTabletWidth
import com.haooz.chedule.ui.components.text.material.Text
import kotlinx.coroutines.delay

/**
 * 任务编辑页的清单归属选择面板（0.3.2）：替代原先挤在清单行下面的 chips 一行。
 * 与「移动到清单」同款 BlurBottomSheet 口径（同层级、同保活退场），差异：
 * - 当前清单置顶并高亮（淡主色底 + 「当前」注记），其余按清单原有顺序；
 * - 每行带任务数（[counts] 里的总数，调用方统计；缺省不显示）；
 * - 一点即换：点行立刻 onPick 并关面板，不再要确认键。
 * - 0.3.2.1：高度按内容自适应（少则全显、多则封顶可用高度 85% 再滚动），
 *   底部补 [sheetBottomOverflow] 防最后一行被容器下移量裁掉。
 */
@Composable
fun QingdanListPickSheet(
    show: Boolean,
    lists: List<QdList>,
    counts: Map<String, Int>,
    currentListId: String,
    onDismiss: () -> Unit,
    onPick: (QdList) -> Unit,
) {
    // 与编辑/日期弹窗同款保活：show 变 false 先不卸载，等退出动画播完再移除；
    // 画面数据用打开瞬间快照撑住，退出期间 lists 变化不闪。
    var mounted by remember { mutableStateOf(show) }
    var snapshot by remember { mutableStateOf(lists) }
    var snapshotCurrent by remember { mutableStateOf(currentListId) }
    LaunchedEffect(show) {
        if (show) {
            snapshot = lists
            snapshotCurrent = currentListId
            mounted = true
        } else if (mounted) {
            delay(360)
            mounted = false
        }
    }
    if (!mounted) return
    val scheme = NexioTheme.colorScheme
    val ordered = remember(snapshot, snapshotCurrent) {
        snapshot.sortedByDescending { it.id == snapshotCurrent }
    }
    QingdanAdaptiveSheet(
        show = show,
        title = "选择清单",
        dimBackground = true,
        predictiveBackEnabled = false,
        onDismissRequest = onDismiss,
    ) {
        // 0.3.2.1：高度按内容自适应——清单少时面板就是内容高度、一条不藏；
        // 多到超过可用高度（窗口高 − 键盘高）的约 85% 才封顶、超出部分滚动。
        // 底部 padding 另补 sheetBottomOverflow()：否则自然高度下最后一行会被
        // 容器下移量裁掉约半行（0.3.2 真机实测只露两行半、要手动翻）。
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
            ordered.forEach { list ->
                val current = list.id == snapshotCurrent
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (current) scheme.primary.copy(alpha = 0.12f)
                            else scheme.surfaceContainerHigh,
                        )
                        .clickable(enabled = !current) { onPick(list) }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(Color(list.color)))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        list.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    counts[list.id]?.let { count ->
                        Text("$count 个任务", fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
                        Spacer(Modifier.width(8.dp))
                    }
                    if (current) {
                        Text("当前", fontSize = 12.sp, color = scheme.primary)
                    }
                }
            }
        }
    }
}

/**
 * BlurBottomSheet 卡片的「底边溢出量」（0.3.2.1）：容器把卡片按
 * 状态栏高 + 5dp 整体下移（上游半屏态「底边溢出屏幕」的设计），卡片底部
 * 同等高度落在屏幕之外。自然高度/内部滚动的面板内容底部若不补这段，
 * 最后一行会被屏幕底边裁掉（0.3.2 真机实测：选择清单 3 个清单只露两行半）。
 * 键盘弹起时容器改为把卡片抬到键盘顶边、下移归零，本值同步为 0，
 * 与 0.3.2 的 IME 口径一致、不重复补偿。
 * 0.3.3：平板容器（BlurBottomSheetTablet）没有整体下移，本值恒为 0，
 * 否则平板上会多出一段假底边距。
 */
@Composable
internal fun sheetBottomOverflow(): Dp {
    if (isTabletWidth()) return 0.dp
    val density = LocalDensity.current
    val full = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 5.dp
    // v0.6.10：与 BlurBottomSheet 的卡片下移量用同一条「随键盘 inset 连续缩放」的
    // 曲线（原先是 ime>0 ? 0 : full 的硬切换）。这两个量在工具栏位置上本应相抵
    // （工具栏只应随键盘升降）；硬切换会在键盘收完那一帧才补上 full，与卡片下移
    // 错帧，导致工具栏先被顶到屏幕外、末帧再闪回底部。连续缩放后两者始终相抵。
    val imePx = WindowInsets.ime.getBottom(density)
    val holder = remember { FloatArray(1) }
    if (imePx > holder[0]) holder[0] = imePx.toFloat()
    val imeFraction = if (holder[0] > 0f) (imePx / holder[0]).coerceIn(0f, 1f) else 0f
    return full * (1f - imeFraction)
}

/**
 * 面板内容可用高度 = 窗口高 − 键盘高（0.3.4 抽成共用）：内容型面板统一以
 * 「可用高度的 85%」封顶、超出滚动（0.3.2.1 选择清单面板起的口径）。
 * 平板上该值可大于平板容器的 80% 封顶，实际高度以容器封顶为准，不冲突。
 */
@Composable
internal fun sheetAvailableHeight(): Dp {
    val density = LocalDensity.current
    return with(density) { LocalWindowInfo.current.containerSize.height.toDp() } -
        with(density) { WindowInsets.ime.getBottom(density).toDp() }
}
