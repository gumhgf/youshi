/**
 * 初始化向导的宿主能力槽与断点存档。
 *
 * 向导骨架在 `:ui-shared` 的 commonMain，教务登录（EduSession / WebView）与洗澡绑定
 * （ShowerStore / ShowerApi）都是 Android 专有能力，无法在 commonMain 直接引用。
 * 这里用 [LocalOobeHostSlots] 把这两步的「内容」留给宿主注入：
 *
 * - Android 注入真实实现（内嵌教务网页外壳 + ShowerStore 状态回显）；
 * - 桌面 / iOS / 鸿蒙不注入（槽为 null），向导渲染「当前平台可跳过」的占位，仍能走完流程。
 *
 * 与 `CourseScheduleApp` 既有的 `settingsPane` / `todayDayExtraContent` 等槽位同一思路：
 * 共享层只认回调，不认平台类型。
 */
package com.haooz.chedule.ui.activities.oobe

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.haooz.chedule.data.storage.AppStorage

/** 教务登录步骤结果，回填给向导做「继续」门禁与完成页小结。 */
data class OobeEduStatus(
    val loggedIn: Boolean = false,
    val skipped: Boolean = false,
)

/** 生活服务步骤结果，回填给完成页小结。 */
data class OobeLifeStatus(
    val boundCount: Int = 0,
    val skipped: Boolean = false,
)

/**
 * 宿主注入的两个新步骤内容槽。
 *
 * @param eduLoginStep 教务登录步骤正文；`onLoggedIn` 在会话探测通过后调用（放行「继续」），
 *   `onSkip` 对应「跳过 = 直接结束向导并标记完成」。
 * @param lifeStep 生活服务步骤正文；`onBoundCount` 回报已绑定洗澡设备数，`onSkip` 进下一步。
 */
class OobeHostSlots(
    val eduLoginStep: (@Composable (onLoggedIn: () -> Unit, onSkip: () -> Unit) -> Unit)? = null,
    val lifeStep: (@Composable (onBoundCount: (Int) -> Unit, onSkip: () -> Unit) -> Unit)? = null,
)

/** 未注入时为全 null：向导据此渲染可跳过的平台占位。 */
val LocalOobeHostSlots = staticCompositionLocalOf { OobeHostSlots() }

/**
 * 初始化向导断点存档。
 *
 * 独立文件 `oobe_state`，不碰 `app_preferences` 的隐私同意键（那是门禁，本对象只记进度）：
 * - `step_bookmark`：全局步序（0 欢迎 / 1 协议 / 2 基础 / 3 教务 / 4 生活 / 5 完成）；
 * - `wizard_version`：向导版本号，当前 4；
 * - `completed`：是否走完过一遍。
 */
object OobeBookmark {

    const val WIZARD_VERSION: Int = 4
    const val LAST_STEP: Int = 5

    private const val PREFS_NAME = "oobe_state"
    private const val KEY_STEP = "step_bookmark"
    private const val KEY_VERSION = "wizard_version"
    private const val KEY_COMPLETED = "completed"

    private fun prefs() = AppStorage.store(PREFS_NAME)

    /** 读断点（0..5）。 */
    fun readStep(): Int = prefs().getInt(KEY_STEP, 0).coerceIn(0, LAST_STEP)

    /** 每次切步写一次。 */
    fun saveStep(step: Int) {
        prefs().edit {
            putInt(KEY_STEP, step.coerceIn(0, LAST_STEP))
            putInt(KEY_VERSION, WIZARD_VERSION)
        }
    }

    fun isCompleted(): Boolean = prefs().getBoolean(KEY_COMPLETED, false)

    /** 走完向导：标记完成并写入版本号（断点保留在最后一步，便于「重跑」判断）。 */
    fun markCompleted() {
        prefs().edit {
            putBoolean(KEY_COMPLETED, true)
            putInt(KEY_VERSION, WIZARD_VERSION)
        }
    }

    /** 设置页「重新运行」：回到第一步并清完成标记。 */
    fun reset() {
        prefs().edit {
            putInt(KEY_STEP, 0)
            putBoolean(KEY_COMPLETED, false)
            putInt(KEY_VERSION, WIZARD_VERSION)
        }
    }
}
