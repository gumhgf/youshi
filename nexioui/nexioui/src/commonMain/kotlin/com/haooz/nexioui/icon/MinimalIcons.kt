// Copyright 2026, NexioSchedule fork contributors
// SPDX-License-Identifier: AGPL-3.0

package com.haooz.nexioui.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 极简线图标集（0.5.5）：与极简线框规格同源的单色描边线图标，替代
 * MIUIX 填充图标在极简风格下的出场。玻璃风格不读本集（各调用点按
 * `LocalNexioMinimalStyle` / 宿主风格状态二选一），原图标资源保留。
 *
 * 设计语言定版（全套贯彻）：
 * - 画布 24×24，与 Material/NexioIcons 同视口，调用点尺寸不变；
 * - 统一线宽 1.8（视口单位），全套一致，不随图标缩放另设刻度；
 * - 端点 = Square（方正端点，技术制图感）、转角 = Round（圆角转角，
 *   小尺寸下不刺眼），全套一致；
 * - 无填充色块：造型全靠描边骨架；唯一例外是「点」——更多竖点、
 *   日历今日点这类语义点用实心小圆点（与风格规格的色点配额同源）；
 * - 颜色不写死语义：路径统一以黑色描边/填充著录，实际颜色由调用点
 *   的 Icon tint（currentColor 语义）决定；红色白名单不进图标。
 * - 选中态不换造型：仍靠宿主既有机制（底栏指示短线、反色块等）表达，
 *   本集每个图标只有一态。
 */
object MinimalIcons {

    /** 今日：日历框 + 挂耳 + 今日点（实心点为例外条款）。 */
    val Today: ImageVector by lazy {
        ImageVector.Builder("MinimalToday", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = MINIMAL_ICON_STROKE,
                strokeLineCap = StrokeCap.Square,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                roundedRect(4.6f, 5.6f, 19.4f, 19.8f, 2f)
                moveTo(8.6f, 3.6f)
                lineTo(8.6f, 7.6f)
                moveTo(15.4f, 3.6f)
                lineTo(15.4f, 7.6f)
                moveTo(4.6f, 10.4f)
                lineTo(19.4f, 10.4f)
            }
            filledDotsPath(12f to 15.2f to 1.7f)
        }.build()
    }

    /** 清单：三行方形项目符号 + 文本线。 */
    val Tasks: ImageVector by lazy {
        strokeIcon("MinimalTasks") {
            roundedRect(4f, 4.9f, 7.2f, 8.1f, 0.8f)
            moveTo(10.6f, 6.5f)
            lineTo(20f, 6.5f)
            roundedRect(4f, 10.4f, 7.2f, 13.6f, 0.8f)
            moveTo(10.6f, 12f)
            lineTo(20f, 12f)
            roundedRect(4f, 15.9f, 7.2f, 19.1f, 0.8f)
            moveTo(10.6f, 17.5f)
            lineTo(20f, 17.5f)
        }
    }

    /** 课表：日历框 + 表头线 + 网格竖/横线（与线框课表同语言）。 */
    val Schedule: ImageVector by lazy {
        strokeIcon("MinimalSchedule") {
            roundedRect(4.2f, 5f, 19.8f, 19.8f, 2f)
            moveTo(4.2f, 9.9f)
            lineTo(19.8f, 9.9f)
            moveTo(9.4f, 9.9f)
            lineTo(9.4f, 19.8f)
            moveTo(14.6f, 9.9f)
            lineTo(14.6f, 19.8f)
            moveTo(4.2f, 14.9f)
            lineTo(19.8f, 14.9f)
        }
    }

    /** 我的：圆形头 + 肩线弧。 */
    val Mine: ImageVector by lazy {
        strokeIcon("MinimalMine") {
            circle(12f, 8.4f, 3.3f)
            moveTo(5f, 19.9f)
            curveTo(5f, 15.9f, 8.2f, 14.3f, 12f, 14.3f)
            curveTo(15.8f, 14.3f, 19f, 15.9f, 19f, 19.9f)
        }
    }

    /** 切换课表：上下两支反向横箭头。 */
    val Switch: ImageVector by lazy {
        strokeIcon("MinimalSwitch") {
            moveTo(4f, 8.2f)
            lineTo(16.6f, 8.2f)
            moveTo(13.6f, 5.2f)
            lineTo(16.9f, 8.2f)
            lineTo(13.6f, 11.2f)
            moveTo(20f, 15.8f)
            lineTo(7.4f, 15.8f)
            moveTo(10.4f, 12.8f)
            lineTo(7.1f, 15.8f)
            lineTo(10.4f, 18.8f)
        }
    }

    /** 跳转周数：双三角快进。 */
    val FastForward: ImageVector by lazy {
        strokeIcon("MinimalFastForward") {
            moveTo(5.6f, 6.8f)
            lineTo(12.1f, 12f)
            lineTo(5.6f, 17.2f)
            close()
            moveTo(12.1f, 6.8f)
            lineTo(18.6f, 12f)
            lineTo(12.1f, 17.2f)
            close()
        }
    }

    /** 外观自定义：三行滑杆（线段在旋钮处断开，旋钮为空心圆）。 */
    val Customize: ImageVector by lazy {
        strokeIcon("MinimalCustomize") {
            moveTo(3.8f, 7f)
            lineTo(6.9f, 7f)
            moveTo(11.1f, 7f)
            lineTo(20.2f, 7f)
            circle(9f, 7f, 2.1f)
            moveTo(3.8f, 12f)
            lineTo(12.9f, 12f)
            moveTo(17.1f, 12f)
            lineTo(20.2f, 12f)
            circle(15f, 12f, 2.1f)
            moveTo(3.8f, 17f)
            lineTo(4.9f, 17f)
            moveTo(9.1f, 17f)
            lineTo(20.2f, 17f)
            circle(7f, 17f, 2.1f)
        }
    }

    /** 更多：竖三实心点（点例外条款）。 */
    val More: ImageVector by lazy {
        ImageVector.Builder("MinimalMore", 24.dp, 24.dp, 24f, 24f).apply {
            filledDotsPath(12f to 5.8f to 1.7f, 12f to 12f to 1.7f, 12f to 18.2f to 1.7f)
        }.build()
    }

    /** 新建：十字。 */
    val Add: ImageVector by lazy {
        strokeIcon("MinimalAdd") {
            moveTo(12f, 5f)
            lineTo(12f, 19f)
            moveTo(5f, 12f)
            lineTo(19f, 12f)
        }
    }

    /** 返回：左向折线箭头。 */
    val ChevronBackward: ImageVector by lazy {
        strokeIcon("MinimalChevronBackward") {
            moveTo(14.8f, 5.8f)
            lineTo(8.2f, 12f)
            lineTo(14.8f, 18.2f)
        }
    }

    /** 关闭：叉。 */
    val Close: ImageVector by lazy {
        strokeIcon("MinimalClose") {
            moveTo(6f, 6f)
            lineTo(18f, 18f)
            moveTo(18f, 6f)
            lineTo(6f, 18f)
        }
    }

    /** 确认：勾。 */
    val Check: ImageVector by lazy {
        strokeIcon("MinimalCheck") {
            moveTo(4.8f, 12.8f)
            lineTo(9.8f, 17.8f)
            lineTo(19.2f, 6.8f)
        }
    }

    /** 语音：话筒体（圆角矩形）+ 托弧 + 立杆 + 底线。 */
    val Mic: ImageVector by lazy {
        strokeIcon("MinimalMic") {
            roundedRect(9.2f, 3.2f, 14.8f, 14.2f, 2.8f)
            moveTo(6.2f, 11f)
            arcToRelative(5.8f, 5.8f, 0f, false, true, 11.6f, 0f)
            moveTo(12f, 17.2f)
            lineTo(12f, 20.4f)
            moveTo(8.6f, 20.4f)
            lineTo(15.4f, 20.4f)
        }
    }

    /** 置顶：图钉（钉帽 + 钉身 + 横压线 + 针）。 */
    val Pin: ImageVector by lazy {
        strokeIcon("MinimalPin") {
            moveTo(9.6f, 3.8f)
            lineTo(14.4f, 3.8f)
            lineTo(14.4f, 9.6f)
            lineTo(17.2f, 12.6f)
            lineTo(6.8f, 12.6f)
            lineTo(9.6f, 9.6f)
            close()
            moveTo(12f, 12.6f)
            lineTo(12f, 20.2f)
        }
    }

    /** 取消置顶：图钉 + 斜杠。 */
    val Unpin: ImageVector by lazy {
        strokeIcon("MinimalUnpin") {
            moveTo(9.6f, 3.8f)
            lineTo(14.4f, 3.8f)
            lineTo(14.4f, 9.6f)
            lineTo(17.2f, 12.6f)
            lineTo(6.8f, 12.6f)
            lineTo(9.6f, 9.6f)
            close()
            moveTo(12f, 12.6f)
            lineTo(12f, 20.2f)
            moveTo(4.6f, 4.6f)
            lineTo(19.4f, 19.4f)
        }
    }

    /** 删除：垃圾桶（盖 + 提手 + 桶身 + 两条内线）。 */
    val Delete: ImageVector by lazy {
        strokeIcon("MinimalDelete") {
            moveTo(4.4f, 6.6f)
            lineTo(19.6f, 6.6f)
            moveTo(9.6f, 6.6f)
            lineTo(9.6f, 4.6f)
            lineTo(14.4f, 4.6f)
            lineTo(14.4f, 6.6f)
            moveTo(6.8f, 6.6f)
            lineTo(7.6f, 19.2f)
            lineTo(16.4f, 19.2f)
            lineTo(17.2f, 6.6f)
            moveTo(10.3f, 10.4f)
            lineTo(10.3f, 15.4f)
            moveTo(13.7f, 10.4f)
            lineTo(13.7f, 15.4f)
        }
    }

    /** 移动到清单：左侧三行清单线 + 右向箭头。 */
    val MoveToList: ImageVector by lazy {
        strokeIcon("MinimalMoveToList") {
            moveTo(3.8f, 7.4f)
            lineTo(9.4f, 7.4f)
            moveTo(3.8f, 12f)
            lineTo(9.4f, 12f)
            moveTo(3.8f, 16.6f)
            lineTo(9.4f, 16.6f)
            moveTo(12.4f, 12f)
            lineTo(19.6f, 12f)
            moveTo(16.5f, 8.9f)
            lineTo(19.9f, 12f)
            lineTo(16.5f, 15.1f)
        }
    }

    /** 导出/备份：托盘 + 上箭头。 */
    val Export: ImageVector by lazy {
        strokeIcon("MinimalExport") {
            moveTo(12f, 3.6f)
            lineTo(12f, 13.4f)
            moveTo(8f, 6.8f)
            lineTo(12f, 3.4f)
            lineTo(16f, 6.8f)
            moveTo(4.2f, 14.6f)
            lineTo(4.2f, 19.6f)
            lineTo(19.8f, 19.6f)
            lineTo(19.8f, 14.6f)
        }
    }

    /** 校园（0.6.33）：教学楼外轮廓 + 坡屋顶 + 窗格 + 门（与线框语言一致）。 */
    val Campus: ImageVector by lazy {
        strokeIcon("MinimalCampus") {
            roundedRect(4.4f, 9.6f, 19.6f, 20.2f, 1.6f)
            // 屋顶
            moveTo(4.4f, 9.6f)
            lineTo(12f, 4f)
            lineTo(19.6f, 9.6f)
            // 三扇窗
            moveTo(8.4f, 12.6f)
            lineTo(8.4f, 15.2f)
            moveTo(12f, 12.6f)
            lineTo(12f, 15.2f)
            moveTo(15.6f, 12.6f)
            lineTo(15.6f, 15.2f)
            // 门
            moveTo(10.6f, 20.2f)
            lineTo(10.6f, 17.4f)
            lineTo(13.4f, 17.4f)
            lineTo(13.4f, 20.2f)
        }
    }

    /** 成绩/学业分析（0.6.34）：三根柱 + 基线。 */
    val Grades: ImageVector by lazy {
        strokeIcon("MinimalGrades") {
            moveTo(4.2f, 20.2f)
            lineTo(19.8f, 20.2f)
            moveTo(7.6f, 20.2f)
            lineTo(7.6f, 13.6f)
            moveTo(12f, 20.2f)
            lineTo(12f, 8.2f)
            moveTo(16.4f, 20.2f)
            lineTo(16.4f, 11.2f)
        }
    }

    /** 考试/成绩单（0.6.34）：纸张 + 三行。 */
    val Exam: ImageVector by lazy {
        strokeIcon("MinimalExam") {
            roundedRect(5.2f, 4.2f, 18.8f, 19.8f, 1.6f)
            moveTo(8.4f, 9.4f)
            lineTo(15.6f, 9.4f)
            moveTo(8.4f, 13f)
            lineTo(15.6f, 13f)
            moveTo(8.4f, 16.6f)
            lineTo(12.6f, 16.6f)
        }
    }

    /** 洗澡/用水（0.6.34）：水滴。 */
    val Water: ImageVector by lazy {
        strokeIcon("MinimalWater") {
            moveTo(12f, 4.2f)
            curveTo(9.4f, 8.2f, 6.8f, 11.2f, 6.8f, 14.2f)
            curveTo(6.8f, 17.1f, 9.1f, 19.4f, 12f, 19.4f)
            curveTo(14.9f, 19.4f, 17.2f, 17.1f, 17.2f, 14.2f)
            curveTo(17.2f, 11.2f, 14.6f, 8.2f, 12f, 4.2f)
            close()
        }
    }
}

/** 全套统一的描边规格（见 [MinimalIcons] 定版说明）：1.8 线宽、方端点、圆转角。 */
internal const val MINIMAL_ICON_STROKE = 1.8f

internal fun strokeIcon(name: String, block: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = MINIMAL_ICON_STROKE,
            strokeLineCap = StrokeCap.Square,
            strokeLineJoin = StrokeJoin.Round,
        ) { block() }
    }.build()

/** 实心点组（填充，无描边）：(cx, cy) to 半径。 */
internal fun ImageVector.Builder.filledDotsPath(vararg dots: Pair<Pair<Float, Float>, Float>) {
    path(fill = SolidColor(Color.Black)) {
        dots.forEach { (center, r) ->
            val (cx, cy) = center
            moveTo(cx - r, cy)
            arcToRelative(r, r, 0f, true, true, r * 2, 0f)
            arcToRelative(r, r, 0f, true, true, -r * 2, 0f)
            close()
        }
    }
}

/** 描边圆（两段半圆弧拼整圆）。 */
internal fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    moveTo(cx - r, cy)
    arcToRelative(r, r, 0f, true, true, r * 2, 0f)
    arcToRelative(r, r, 0f, true, true, -r * 2, 0f)
    close()
}

/** 描边圆角矩形（顺时针：上边起笔、四角圆弧收尾）。 */
internal fun PathBuilder.roundedRect(l: Float, t: Float, r: Float, b: Float, rad: Float) {
    moveTo(l + rad, t)
    lineTo(r - rad, t)
    arcToRelative(rad, rad, 0f, false, true, rad, rad)
    lineTo(r, b - rad)
    arcToRelative(rad, rad, 0f, false, true, -rad, rad)
    lineTo(l + rad, b)
    arcToRelative(rad, rad, 0f, false, true, -rad, -rad)
    lineTo(l, t + rad)
    arcToRelative(rad, rad, 0f, false, true, rad, -rad)
    close()
}
