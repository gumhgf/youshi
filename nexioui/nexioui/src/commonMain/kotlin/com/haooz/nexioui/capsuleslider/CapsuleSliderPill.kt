package com.haooz.nexioui.capsuleslider

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import com.haooz.nexioui.theme.LocalNexioMinimalNavCorner
import com.haooz.nexioui.theme.LocalNexioMinimalStyle
import com.haooz.nexioui.theme.isNexioNavCornerCapsule
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.ContinuousRoundedRectangle

/**
 * 胶囊滑块唯一绘制实现：位置/宽度在 layout 期读（[capsuleBounds]），按压缩放走 `graphicsLayer`；只收缩、不压暗，无水波纹或遮罩层。
 *
 * @param heightPx 胶囊高度（px）。
 * @param pressProgress 按压进度 0..1。
 * @param visibility 额外透明度（形变中途才开始显形时用），默认全不透明。
 */
@Composable
fun Modifier.capsuleSliderPill(
    selector: CapsuleSelector,
    heightPx: Int,
    pressProgress: () -> Float,
    visibility: () -> Float = { 1f },
): Modifier = this
    .capsuleBounds(selector, heightPx)
    .graphicsLayer {
        val progress = pressProgress()
        if (progress > 0f && size.width > 0f && size.height > 0f) {
            val shrink = CapsuleSlider.PressShrink.toPx() * 2f
            val targetX = ((size.width - shrink) / size.width).coerceAtLeast(0.5f)
            val targetY = ((size.height - shrink) / size.height).coerceAtLeast(0.5f)
            scaleX = 1f - (1f - targetX) * progress
            scaleY = 1f - (1f - targetY) * progress
        }
        val v = visibility()
        if (v < 1f) alpha = v
    }
    // 0.5.4：极简下选中药丸的裁剪跟随圆角令牌，与底栏外框同刻度；
    // 0.5.5：改读导航栏独立令牌（底栏自成一档，可与线框圆角分开设，
    // 含「全圆」哨兵）；玻璃恒胶囊。位置/缩放逻辑不动。
    .clip(
        if (LocalNexioMinimalStyle.current &&
            !LocalNexioMinimalNavCorner.current.isNexioNavCornerCapsule()
        ) {
            ContinuousRoundedRectangle(LocalNexioMinimalNavCorner.current)
        } else {
            ContinuousCapsule()
        },
    )
    .background(CapsuleSlider.color())
