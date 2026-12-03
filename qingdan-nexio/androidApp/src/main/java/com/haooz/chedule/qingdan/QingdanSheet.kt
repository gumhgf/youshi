package com.haooz.chedule.qingdan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheetTablet
import com.haooz.nexioui.window.isTabletWidth

/**
 * 清单面板的形态自适应容器（0.3.3）：手机走 [BlurBottomSheet]（底部升起），
 * 平板走原版同款 [BlurBottomSheetTablet]（居中悬浮卡，限宽 560dp / 限高 80%），
 * 与原版编辑面板的逐页分支（AddEditCourseBottomSheet 等）同一口径。
 *
 * 两容器同源（nexioui），参数面在清单用到的子集上完全对齐
 * （show / title / dimBackground / startAction / endAction），且都提供
 * LocalSheetTopBarMaterial / LocalSheetContentBackdrop /
 * LocalBlurBottomSheetContentExpanded 三个 Local，内容代码零改动即可切换。
 * 差异只有两点，都收在本函数里：
 * - predictiveBackEnabled 是手机容器独有参数，平板容器没有（其返回处理是
 *   容器自身行为，与原版平板编辑面板一致），故只透传给手机分支；
 * - 手机容器有整体下移量、平板容器没有：靠下移补偿的 sheetBottomOverflow()
 *   在平板返回 0（见 QingdanListPickSheet），内容侧无需逐个判断。
 */
@Composable
internal fun QingdanAdaptiveSheet(
    show: Boolean,
    title: String,
    dimBackground: Boolean = true,
    predictiveBackEnabled: Boolean = true,
    onDismissRequest: () -> Unit,
    startAction: @Composable (() -> Unit)? = null,
    endAction: @Composable (() -> Unit)? = null,
    // 展开档位外部控制（opt-in，0.5.8）：默认 null——其余全部弹层不传、
    // 两容器行为零变化；仅任务编辑页双态传自己的控制状态。平板分支
    // 同样透传（展开上限 = 卡片限高，容器既有口径）。
    expandedControl: MutableState<Boolean>? = null,
    content: @Composable () -> Unit,
) {
    if (isTabletWidth()) {
        BlurBottomSheetTablet(
            show = show,
            title = title,
            dimBackground = dimBackground,
            onDismissRequest = onDismissRequest,
            startAction = startAction,
            endAction = endAction,
            expandedControl = expandedControl,
            content = content,
        )
    } else {
        BlurBottomSheet(
            show = show,
            title = title,
            dimBackground = dimBackground,
            predictiveBackEnabled = predictiveBackEnabled,
            onDismissRequest = onDismissRequest,
            startAction = startAction,
            endAction = endAction,
            expandedControl = expandedControl,
            content = content,
        )
    }
}
