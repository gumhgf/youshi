package com.haooz.chedule.qingdan

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.components.text.material.Text
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 备注附件拖拽插入的会话状态（0.5.7，规格 §8）：TaskEditSheet 作用域
 * 持有一份，附件行（起拖/跟随）、编辑页（自动滚动/落点判定/浮层绘制）
 * 共用。不用系统 dragAndDrop（落点与文本偏移无官方桥），走工程内已验证
 * 的自研窗口内拖拽：全部坐标统一用根坐标（positionInRoot 口径），
 * 换算只在起拖与落点两处发生。
 *
 * 红线：本状态只服务 TaskEditSheet 内的新拖拽，不碰 QingdanSwipeRow
 * 与清单页既有拖动会话的任何代码。
 */
class QdNoteDragState {

    /** 拖拽进行中（浮层显示、滚动列锁定、自动滚动协程运行都看它）。 */
    var active by mutableStateOf(false)

    /** 被拖的附件。 */
    var att by mutableStateOf<QdAttachment?>(null)

    /** 手指当前根坐标。 */
    var pointerRoot by mutableStateOf(Offset.Zero)

    /** 手指是否悬在备注输入框热区上（输入框高亮框看它）。 */
    var noteHot by mutableStateOf(false)

    /**
     * 上次拖拽结束时刻：附件行 click 守卫用——拖拽松手的尾随 click 若
     * 漏过消费，会在 250ms 内被行点击判定为误触而吞掉。
     */
    var lastEndMillis by mutableLongStateOf(0L)

    fun begin(att: QdAttachment, root: Offset) {
        this.att = att
        pointerRoot = root
        noteHot = false
        active = true
    }

    fun moveTo(root: Offset) {
        pointerRoot = root
    }

    fun end() {
        active = false
        att = null
        noteHot = false
        lastEndMillis = System.currentTimeMillis()
    }
}

/**
 * 拖拽浮层 chip（规格 §8.2）：40dp 缩略图/字标 + 显示名（宽 ≤200dp），
 * 不透明度 0.92；玻璃带轻阴影，极简 1dp 强线描边。位置由调用方用
 * offset 给（根坐标换算后的局部坐标，锚点偏内 12dp 在调用方处理）。
 */
@Composable
fun QdDragChip(att: QdAttachment, filesDir: File, modifier: Modifier = Modifier) {
    val scheme = NexioTheme.colorScheme
    val minimal = qdMinimal()
    val shape = RoundedCornerShape(if (minimal) qdMinimalCorner() else 10.dp)
    Row(
        modifier
            .alpha(0.92f)
            .clip(shape)
            .background(scheme.surface)
            .then(
                if (minimal) {
                    Modifier.border(1.dp, rememberQdMinimalPalette().frame, shape)
                } else {
                    Modifier.shadow(8.dp, shape)
                },
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (att.kind) {
            "image" -> {
                var bmp by remember(att.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
                LaunchedEffect(att.id) {
                    bmp = withContext(Dispatchers.IO) {
                        qdDecodeSampled(File(filesDir, att.relPath), 160)
                    }
                }
                if (bmp != null) {
                    Image(
                        bitmap = bmp!!.asImageBitmap(),
                        contentDescription = att.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                    )
                } else {
                    Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(8.dp))
                            .background(scheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) { Text("图", fontSize = 13.sp, color = scheme.onSurfaceVariant) }
                }
            }
            "audio" -> {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(scheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) { Text("▶", fontSize = 14.sp, color = scheme.onSurface) }
            }
            else -> {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(8.dp))
                        .background(scheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) { Text("文", fontSize = 13.sp, color = scheme.onSurfaceVariant) }
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            att.displayName,
            fontSize = 13.sp,
            color = scheme.onSurface,
            maxLines = 1,
            modifier = Modifier.widthIn(max = 140.dp),
        )
    }
}
