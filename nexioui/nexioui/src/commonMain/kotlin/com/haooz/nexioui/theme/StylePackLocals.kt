package com.haooz.nexioui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 风格包下发（0.5.0 风格包总开关）：宿主在主题根部按当前风格包提供。
 *
 * NexioUI 本身不认识「极简 / 玻璃」这些产品概念，只读这两个开关决定是否走
 * 线框分支：[LocalNexioMinimalStyle] 为 true 时，卡片 / 底栏 / 顶栏 / 底部
 * 弹层等框架控件改走线框形态（纯色面 + 1dp 强线 + 小圆角刻度），false
 * （缺省）时与旧行为逐像素一致，上游其它宿主不受影响。
 */
val LocalNexioMinimalStyle = staticCompositionLocalOf { false }

/**
 * 极简线框圆角令牌（0.5.4）：宿主按用户在偏好设置里选的「线框圆角」档位
 * （直角 0 / 微圆 4 / 圆润 8 / 大圆 16dp）提供；缺省 4dp = 0.5.0 写死的
 * 极简圆角刻度，宿主不提供时行为与 0.5.0 一致。只在
 * [LocalNexioMinimalStyle] 为 true 时被各控件读取，玻璃包不读。
 */
val LocalNexioMinimalCorner = staticCompositionLocalOf { 4.dp }

/**
 * 「全圆（胶囊）」哨兵值（0.5.5）：导航栏圆角令牌取此值时，底栏控件用
 * ContinuousCapsule 而非圆角矩形。用负 dp 表达——合法圆角刻度恒 ≥ 0，
 * 不会与真实档位撞值；控件比较时用 [isNexioNavCornerCapsule]。
 */
val NexioNavCornerCapsule: Dp = (-1).dp

/** 本值是否为「全圆（胶囊）」哨兵（见 [NexioNavCornerCapsule]）。 */
fun Dp.isNexioNavCornerCapsule(): Boolean = this == NexioNavCornerCapsule

/**
 * 极简导航栏圆角令牌（0.5.5）：底栏独立于 [LocalNexioMinimalCorner] 的
 * 圆角刻度——宿主按偏好设置「导航栏圆角」档位提供（跟随线框圆角时由
 * 宿主解析成与 [LocalNexioMinimalCorner] 相同的值；全圆档提供
 * [NexioNavCornerCapsule] 哨兵）。缺省 4dp 与线框圆角缺省一致。
 * 只被底栏（胶囊容器 / 圆钮 / 选中药丸）读取，只在
 * [LocalNexioMinimalStyle] 为 true 时生效。
 */
val LocalNexioMinimalNavCorner = staticCompositionLocalOf { 4.dp }

/**
 * 系统动画时长缩放（0.5.0 描绘动效总闸的下发通道）：宿主在 Android 侧读
 * `ValueAnimator.areAnimatorsEnabled()` / 时长缩放后提供；0 = 系统动画已关，
 * 描绘类动画整体回退瞬时。缺省 1（正常播放）。只影响风格包描绘层，
 * 不门控任何宿主机制动画。
 */
val LocalNexioMotionScale = staticCompositionLocalOf { 1f }
