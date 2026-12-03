package com.haooz.chedule.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

@Composable
internal actual fun platformMonetMaterialColors(dark: Boolean): ColorScheme = MaterialTheme.colorScheme

/** iOS 无系统级动画时长缩放开关，描绘动效恒正常播放。 */
actual fun platformAnimatorDurationScale(): Float = 1f
