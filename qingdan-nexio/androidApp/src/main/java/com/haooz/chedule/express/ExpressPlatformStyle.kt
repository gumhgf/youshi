// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import androidx.compose.ui.graphics.Color
import com.haooz.chedule.express.platform.model.Platform

/**
 * 快递平台的视觉标识（平台色 + 首字图标）。
 *
 * 平台色**只做小面积点缀**（色块、标签、状态点），不整卡染色——这是全站设计语言。
 * 色值取自各平台品牌色（与上游 Brand.PlatformColor 同源）。
 */
object ExpressPlatformStyle {

    /** 平台品牌色。 */
    fun color(platform: Platform): Color = when (platform) {
        Platform.PDD -> Color(0xFFE02E24)
        Platform.TAOBAO -> Color(0xFFFF6A00)
        Platform.JD -> Color(0xFFE1251B)
        Platform.SF -> Color(0xFF00396F)
    }

    /** 平台首字（方块图标里的那个字）。 */
    fun initial(platform: Platform): String = when (platform) {
        Platform.PDD -> "拼"
        Platform.TAOBAO -> "淘"
        Platform.JD -> "京"
        Platform.SF -> "顺"
    }
}