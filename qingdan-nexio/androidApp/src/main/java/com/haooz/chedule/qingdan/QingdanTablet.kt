package com.haooz.chedule.qingdan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.window.isTabletWidth

/** 平板上清单内容的限宽，与原版文档页（DocumentPageScaffold）的 720dp 限宽同档。 */
internal val QingdanTabletContentMaxWidth = 720.dp

/**
 * 0.3.3 平板限宽：平板形态把内容收进居中的限宽列（全高），手机形态原样直通、
 * 不多包一层盒子——手机布局与 0.3.2.2 逐像素一致（红线）。
 * rail 的横向让位不在这里做，由调用方套 LocalPageStartPadding（宿主提供）。
 */
@Composable
internal fun QingdanWidthLimited(content: @Composable () -> Unit) {
    if (isTabletWidth()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.fillMaxHeight().widthIn(max = QingdanTabletContentMaxWidth)) {
                content()
            }
        }
    } else {
        content()
    }
}
