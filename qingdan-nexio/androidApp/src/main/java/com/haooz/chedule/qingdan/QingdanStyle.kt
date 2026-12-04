package com.haooz.chedule.qingdan

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.theme.LocalNexioMotionScale
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.chedule.ui.utils.AppStyleSettings

/**
 * 清单侧风格包接入（0.5.0 极简一期）。
 *
 * 风格状态的唯一事实源是 ui-shared 的 [AppStyleSettings]（设置页总开关写它、
 * 启动时 NexioApplication 载入）；本文件只做清单自有控件需要的派生：
 * - [qdMinimal]：组合期读全局风格（mutableStateOf，切档当场重组）；
 * - [QdMinimalPalette]：规格 §2.1 中 NexioColorScheme 没槽位的 token
 *   （frame/hairline/ink3/surfaceAlt 等）——极简色板已把它们编进 scheme 的
 *   对应角色（outline=frame、dividerLine=hairline、onSurfaceVariant=ink2、
 *   onSurfaceVariantActions=ink3、surfaceContainerHigh=surfaceAlt、
 *   error=唯一强调红），这里只是给清单控件一组顺手的名字，不另存数值；
 * - 动效总闸：描绘动画读 nexioui 下发的 `LocalNexioMotionScale`
 *   （系统动画关 → 0 → 整体瞬时），各场景在自己的 Animatable 驱动里判。
 */

/** 当前是否为极简风格包（组合期可观察）。 */
@Composable
fun qdMinimal(): Boolean = AppStyleSettings.isMinimal()

/** 描绘动效总闸（0 = 系统动画已关，描绘层整体回退瞬时）。 */
@Composable
fun qdMotionScale(): Float = LocalNexioMotionScale.current

/**
 * 线框圆角令牌（0.5.4）：清单侧控件读它与 nexioui 控件同刻度——唯一定义
 * 在 [AppStyleSettings.cornerDpOf]（偏好设置四档），组合期可观察、切档
 * 当场重组。仅在极简分支里使用。
 */
@Composable
fun qdMinimalCorner(): Dp = AppStyleSettings.minimalCornerDp.dp

/** 极简 token 的清单侧命名（数值全部来自当前 NexioColorScheme，见文件头）。 */
class QdMinimalPalette(
    val bg: Color,
    val ink: Color,
    val ink2: Color,
    val ink3: Color,
    val hairline: Color,
    val frame: Color,
    val surfaceAlt: Color,
    val accent: Color,
)

@Composable
fun rememberQdMinimalPalette(): QdMinimalPalette {
    // 性能：本函数在清单侧有 29 处调用点，几乎每一帧都会被读到。原来每次重组都
    // new 一个 QdMinimalPalette（普通 class，无 equals），下游凡是把它当参数的
    // Composable 都会因「参数变了」被迫重组；改成按当前色板 remember 后，同一套
    // 色板下实例恒定，切风格/切深浅才重建。
    val s = NexioTheme.colorScheme
    return remember(s) {
        QdMinimalPalette(
            bg = s.background,
            ink = s.onSurface,
            ink2 = s.onSurfaceVariant,
            ink3 = s.onSurfaceVariantActions,
            hairline = s.dividerLine,
            frame = s.outline,
            surfaceAlt = s.surfaceContainerHigh,
            accent = s.error,
        )
    }
}

/**
 * 优先级形态编码（规格 §3.6，零颜色）：高 = 6dp 实心方、中 = 6dp 空心方
 * （1dp 描边）、低 = 6dp 虚线方（ink3）、无 = 不画（调用方判 priority > 0）。
 */
@Composable
fun QdPriorityShape(priority: Int, ink: Color, ink3: Color, size: Dp = 6.dp) {
    Canvas(Modifier.size(size)) {
        val stroke = 1.dp.toPx()
        val inset = stroke / 2f
        when (priority) {
            3 -> drawRect(color = ink)
            2 -> drawRect(
                color = ink,
                topLeft = Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(
                    this.size.width - stroke,
                    this.size.height - stroke,
                ),
                style = Stroke(width = stroke),
            )
            1 -> drawRect(
                color = ink3,
                topLeft = Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(
                    this.size.width - stroke,
                    this.size.height - stroke,
                ),
                style = Stroke(
                    width = stroke,
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(2.2.dp.toPx(), 1.6.dp.toPx()),
                    ),
                ),
            )
        }
    }
}
