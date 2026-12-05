package com.haooz.chedule.qingdan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.haooz.nexioui.navigationback.NavigationBackHandlerFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.runtime.getValue
import com.haooz.chedule.ui.utils.AppStyleSettings
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.haooz.chedule.data.platform.showToast
import com.haooz.chedule.data.repo.CourseRepository
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.haooz.nexioui.blurbottomsheet.LocalBlurBottomSheetContentExpanded
import com.haooz.nexioui.blurbottomsheet.LocalSheetContentBackdrop
import com.haooz.nexioui.blurbottomsheet.LocalSheetTopBarMaterial
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Back
import com.haooz.nexioui.icon.extended.Close
import com.haooz.nexioui.icon.extended.Delete
import com.haooz.nexioui.icon.extended.ListView
import com.haooz.nexioui.icon.extended.Mic
import com.haooz.nexioui.icon.extended.Months
import com.haooz.nexioui.icon.extended.More
import com.haooz.nexioui.icon.extended.Ok
import com.haooz.nexioui.icon.extended.Pin
import com.haooz.nexioui.icon.extended.Share
import com.haooz.nexioui.icon.extended.Unpin
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.window.isTabletWidth
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.chedule.ui.components.text.material.Text
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/**
 * 新建 / 编辑任务弹窗：外壳套 AddCourseDialog 的 BlurBottomSheet（✕/标题/✓）。
 *
 * 0.1.4 按滴答清单任务面板重排（信息区占主要部分）：
 * - 高度两档：BlurBottomSheet 自带 detent 状态机（拖把手吸附 CONTENT↔EXPANDED）；
 *   内容侧未展开时把高度定在约 68% 屏高（0.3.4 由 56% 抬高），展开时 fillMaxHeight = 全屏。
 * - 结构自上而下：①清单行（名+切换）→ ②日期行（勾选圆+主题色日期，点击开日期面板）
 *   → ③大号标题 → ④备注占滚动区主要面积 → 关联课程小按钮（点开独立关联页）
 *   → ⑤底部图标工具栏（日期/优先级/标签/子任务，图标代替文字）。
 * - 0.3.1：正文原「时间」「重复」chips 行移除（与顶部日期行重复，统一走日期面板）；
 *   课程 chips 墙改小按钮 + 独立关联页（带关联类型）；底部「删除任务」移除（删除走左滑）。
 * - 0.3.2：清单行点开独立选择面板（当前置顶 + 任务数，一点即换），不再展开 chips；
 *   标签行已选排行首汇总，并可就地新建标签当场选中（onCreateTag）；
 *   属性区集中到面板顶部成组（日期行 + 优先级四档 chips + 标签 chips，在标题
 *   之上），底部工具栏只剩子任务开关与专注入口。
 * - 0.3.2.1：顶部布局按用户口径再合并——清单选择 + 优先级 + 标签横向并到
 *   同一行（固定区内横向滚动条，放不下横向滑，不拆多行；就地新建标签的
 *   输入也在这行内完成），日期行保持紧随其后的独立大行；原纵向的优先级/
 *   标签两行与 CompactRow 一并退休。
 * - 0.3.2.2：顶行再收紧——优先级四档 chips 与标签 chips 墙各收成一个小按钮：
 *   优先级钮显示当前档位、点开四档单选小面板（选中即关）；标签钮显示已选
 *   概要（未选「标签」/ 单选「#名」/ 多选「N 个标签」）、点开标签面板
 *   （QingdanTagSheet：多选 + 新建 + 改名/删除管理）。顶行只剩
 *   [清单选择 ▾][优先级 ▾][标签 ▾] 三个紧凑按钮、不再横向滚动；
 *   SelectChip 与 MetaDivider 随之退休。
 * - 0.5.7 修订（综合设计稿定稿）：正文只剩标题与备注——附件/检查事项/
 *   子任务（隶属+列表）/关联课程全撤出正文：工具栏停靠区（滚动列下、
 *   底栏上）左固定段四钮（曲别针/检查事项/子任务/课程，带计数角标或
 *   课程色点）+ 右可滚 Markdown 格式钮组 + 最右编辑/预览切换；三面板
 *   （附件/检查事项/子任务）在工具栏上方互斥展开、与备注同屏（拖拽
 *   源 = 附件面板行）；持续提醒撤出正文、并入日期面板提醒展开区，
 *   日期行只留「· 持续提醒」摘要痕迹；固定底栏口径不变。
 */
@Composable
fun TaskEditSheet(
    show: Boolean,
    task: QdTask?,
    lists: List<QdList>,
    tags: List<QdTag>,
    liquidGlassBackdrop: GlassBackdrop,
    defaultListId: String?,
    onDismiss: () -> Unit,
    onSave: (QdTask, List<String>) -> Unit,
    /** 关联课程候选（0.2.0）；空则不显示课程行。 */
    courses: List<com.haooz.chedule.data.model.Course> = emptyList(),
    /** 从课程详情「加待办」进来时的预置（仅新建时生效）。 */
    presetCourseId: String? = null,
    presetDueDate: LocalDate? = null,
    presetDueTime: Int? = null,
    /** 课节预置（0.3.4 备注融合）：从某节课跳来新建时预置关联类型与课节。 */
    presetLinkType: String? = null,
    presetSessions: List<QdTaskSession> = emptyList(),
    /** 标题预填（0.4.7）：语音新建的识别结果，仅新建时作初始标题。 */
    presetTitle: String? = null,
    /** 专注入口（0.2.0）：非空时工具栏显示，点了由壳层关弹窗开专注页。 */
    onStartFocus: (() -> Unit)? = null,
    /** 就地新建标签（0.3.2）：非空时标签面板带「＋ 新建」，建完同步返回新标签供当场选中。 */
    onCreateTag: ((String) -> QdTag)? = null,
    /** 标签改名（0.3.2.2）：非空时标签面板每行带「改名」，落库由调用方接 Repo。 */
    onRenameTag: ((QdTag, String) -> Unit)? = null,
    /** 标签删除（0.3.2.2）：非空时标签面板每行带「删除」；只解除任务关联、不删任务。 */
    onDeleteTag: ((QdTag) -> Unit)? = null,
    /** 各清单任务数（0.3.2）：清单选择面板每行显示，缺省不显示。 */
    listTaskCounts: Map<String, Int> = emptyMap(),
    /**
     * 父任务名（0.3.6）：编辑的任务是子任务时由宿主按 parentTaskId 查出传入，
     * 编辑页显示隶属行并提供「移出」（保存时脱离为顶级任务）。
     * null = 顶级任务或父任务已不存在，不显示隶属行。
     */
    parentTaskName: String? = null,
    /**
     * 直接子任务（0.3.6.1）：编辑已有任务时由宿主按 parentTaskId 从任务
     * 快照现算传入（置顶 → sort_order）。与隶属行互为回链——0.3.6 只做了
     * 子看父（隶属行），父看子缺失，真机反馈「在父任务里看不到子任务」。
     * 非空且 [onOpenChildTask] 非空时才显示「子任务」区；新建任务恒为空。
     */
    childTasks: List<QdTask> = emptyList(),
    /** 点子任务行跳转（0.3.6.1）：宿主在编辑器内直接换成子任务的编辑。 */
    onOpenChildTask: ((QdTask) -> Unit)? = null,
    /**
     * 附件同步（0.4.0）：附件在编辑页本地增删（文件增时已拷进私有目录），
     * 保存（✓ 或跳子任务）时随任务一起回调宿主落库（Repo.syncAttachments）。
     * 取消保存不回调——文件成孤儿，由 Repo 启动清理兜底。
     */
    onSyncAttachments: ((String, List<QdAttachment>) -> Unit)? = null,
    /** 存为模板（0.4.0）：非空时底部工具栏显示入口，回调带当前编辑构造的任务与检查事项。 */
    onSaveTemplate: ((QdTask, List<String>) -> Unit)? = null,
    /**
     * 置顶即时落库（0.5.8 修订 5''）：··· 菜单「置顶/取消置顶」对既有
     * 任务即时生效——saveTask 的更新分支不动 pinned 列（DB 原值保留），
     * 故既有任务的置顶切换必须走这条专用回调（宿主接 Repo.setTaskPinned，
     * 与任务行右滑置顶同口径）；新建任务的置顶由 buildCurrentTask 的
     * pinned 字段经插入分支落库，不经此回调。
     */
    onSetPinned: ((QdTask, Boolean) -> Unit)? = null,
    /**
     * 删除任务（0.5.8 修订 5''）：非空时 ··· 菜单出现「删除」大钮——
     * 宿主走既有软删 + 4 秒撤销口径（整棵子树进垃圾桶、撤销条恢复），
     * 并负责关编辑页。本页只发信号，不碰数据层。
     */
    onDeleteTask: ((QdTask) -> Unit)? = null,
    /**
     * 保存并新建（0.5.8 修订 5''）：非空时 ··· 菜单出现该项——本页先按
     * 保存口径构造任务回调宿主落库（不关页），宿主随后把编辑对象换成
     * 空白新任务（task 变 null），本页全部字段状态按 remember 键自动
     * 重置为新建态，面板不关不闪。
     */
    onSaveAndNew: ((QdTask, List<String>) -> Unit)? = null,
    /**
     * 创建副本（0.5.8 修订 5''）：非空时 ··· 菜单出现该项——副本由本页
     * 构造（新 id、含检查事项与标签、不带附件），宿主只落库、不关页、
     * 不切换编辑对象（用户留在原任务继续编辑）。
     */
    onDuplicateTask: ((QdTask, List<String>) -> Unit)? = null,
    /**
     * 新建子任务（v0.6.1 ②）：编辑页里「添加子任务」真正落地——宿主只
     * 落库（parentTaskId 已由本页填好）、不关页、不切编辑对象，新子任务
     * 立刻出现在下方「子任务」回链区与工具栏角标里。
     *
     * 旧实现（0.5.8 修订 5'' 起）点「添加子任务」只把 openPanel 设成 3，
     * 而子任务面板对普通顶级任务没有任何可填内容（只有「隶属行」与
     * 「子任务回链」两块、都要求本任务已是子级或已有子任务），于是用户
     * 点完看到的是空白面板 = 真机反馈的「点了没反应」。本回调非空时
     * 面板 3 才带新建入口，宿主没接则维持原只读回链。
     */
    onCreateChildTask: ((QdTask, List<String>) -> Unit)? = null,
) {
    // 0.1.7：关预测性返回后曾变成「直接消失」——根因是 show 一变 false 本函数立刻
    // return，BlurBottomSheet 内部的 320ms 退出动画没机会跑。这里改为保活到退出
    // 动画播完再卸载；字段状态改用 session（每次打开 +1）做 key，退出期间不重置、
    // 下次打开仍是全新初始化。返回仍走 onDismiss → show=false → 库内常规收起动画，
    // 只是不跟手，分级返回链路不变。
    var mounted by remember { mutableStateOf(show) }
    var session by remember { mutableIntStateOf(0) }
    // 浮窗 ⇄ 整页双态（0.5.8）：本状态是编辑页一侧的真源，经
    // QingdanAdaptiveSheet 的 expandedControl opt-in 与容器 detent
    // 双向同步（容器回写只认已落位档位，见 BlurBottomSheet 注释）。
    // 顶栏 chrome（✕/✓ vs ←/···）与容器驱动的关闭口径都读它；
    // 内容侧的布局展开仍读容器 LocalBlurBottomSheetContentExpanded。
    val fullPageControl = remember { mutableStateOf(false) }
    // 头部右上角「···」菜单（0.5.8 修订 5''：滴答式面板，两态同款）开合
    // v0.6.1 修复：键必须是 session——本函数在 show=false 时仍然留在组合树里
    // （只为播完退出动画，见上方 mounted 注释），`remember {}` 无键则状态跨次
    // 打开存活，于是「开着 ··· 直接返回/点外部关掉编辑页」再进同一个任务，
    // 面板仍是展开的。session 每次打开 +1，等于「每次进来都是收起态」。
    var showMoreMenu by remember(session) { mutableStateOf(false) }
    /** 双态翻转请求：true = 进整页 / false = 回浮窗。 */
    fun requestFullPage(target: Boolean) {
        // v0.6.1 ⑤：旧的 600ms 时间防抖已撤——它把「刚滑上去马上滑回来」
        // （用户最自然的纠错动作）整段吃掉，正是真机反馈「快速反向滑常被
        // 吞」的第二重原因。同一记按压内不会二次触发由手势观察器自己的
        // fired 闩锁保证（见 Modifier.qdDualStateGesture），时间窗口不必
        // 再兼职；档位未变时重复请求也只当无事发生。
        if (fullPageControl.value == target) return
        fullPageControl.value = target
    }
    LaunchedEffect(show) {
        if (show) {
            session++
            mounted = true
        } else if (mounted) {
            delay(360)
            mounted = false
        }
    }
    if (!mounted) return

    val scheme = NexioTheme.colorScheme
    val isEdit = task != null
    // v0.6.1 ②（真机修复）：输入法开着时「添加」钮的命中区与视觉会错位——
    // 真机上表现为「点了没反应」，其实是点击落进了 IME 弹起后重排前的旧
    // 位置（框跟着卡上抬、钮也跟着抬）。提交后主动收键盘 + 清焦点，让
    // 面板高度在提交瞬间就回稳，不再和输入法抢一帧。
    val childFocus = LocalFocusManager.current
    // 键提升（0.6.0 构建修复）：task?.id 只算一次供下方全部 remember 键
    // 复用——原先 ~45 处 remember(task?.id, …) 的 safe-call 在同一作用域
    // 累积 DFA 含义图，冷全量编译时数据流分析爆炸（守护进程 GC 饿死）。
    // 键按 equals 比较，taskId 与逐处 task?.id 恒等，行为不变。
    val taskId = task?.id

    var title by remember(taskId, session) { mutableStateOf(task?.title ?: presetTitle ?: "") }
    // 语音填标题（0.4.7）：标题行右侧麦克风调起系统识别（识别在系统
    // 界面完成，不申请录音权限）；结果按 qdMergeSpeechTitle 规则并入
    // 标题末尾，填入后智能识别日期建议条照常按新标题工作。设备无
    // 识别服务时 toast 提示、不硬调。
    val speechContext = LocalContext.current
    val titleSpeechLauncher = rememberLauncherForActivityResult(QdSpeechContract()) { text ->
        if (!text.isNullOrBlank()) {
            title = qdMergeSpeechTitle(title, text)
        }
    }
    fun launchTitleSpeech() {
        if (QdSpeech.isAvailable(speechContext)) {
            runCatching { titleSpeechLauncher.launch(Unit) }
                .onFailure { showToast("语音识别调起失败", false) }
        } else {
            showToast("本机没有可用的语音识别服务", false)
        }
    }
    // 备注状态（0.5.7 前置改造，规格 §4.1）：String → TextFieldValue，
    // 工具栏（选区包裹）与插入（光标定位/拖拽定点）都要选区状态；
    // 存盘口径不变——buildCurrentTask 仍取 text.trim() 落纯文本。
    var noteField by remember(taskId, session) {
        mutableStateOf(TextFieldValue(task?.note ?: ""))
    }
    // 备注撤销/重做历史（0.5.8）：备注的一切变更（打字/格式变换/插入
    // 引用）都经 applyNoteEdit 入账，工具栏撤销/重做钮据此回退/前进。
    val noteHistory = remember(taskId, session) { QdNoteHistory() }

    /** 备注变更的唯一入口（0.5.8）：先入历史账，再落状态。 */
    fun applyNoteEdit(next: TextFieldValue, transform: Boolean) {
        noteHistory.onEdited(noteField, next, transform)
        noteField = next
    }

    /** 0.6.9：预览态勾选/取消勾选 Markdown 任务项，按行号回写源文本。 */
    fun toggleNoteTask(lineIndex: Int) {
        val lines = noteField.text.split("\n").toMutableList()
        if (lineIndex !in lines.indices) return
        val raw = lines[lineIndex]
        val m = Regex("""^([ \t]*[-*+]\s+\[)([ xX])(])([ \t]*)(.*)$""").matchEntire(raw) ?: return
        val flipped = if (m.groupValues[2].lowercase() == "x") " " else "x"
        // 必须保留 ] 与正文之间的空格：TASK_LINE 要求 `]\s+`，原来 [ \t]* 把空格吃掉，
        // 勾上后这行不再被识别为待办（退化成普通项目符号）→ 只能勾不能取消。
        val sep = m.groupValues[4].ifEmpty { " " }
        lines[lineIndex] = m.groupValues[1] + flipped + m.groupValues[3] + sep + m.groupValues[5]
        applyNoteEdit(TextFieldValue(lines.joinToString("\n")), transform = true)
    }
    // 备注输入框的文本布局（拖拽落点 getOffsetForPosition 用）与根坐标
    // （热区判定/坐标换算用），由输入框的 onTextLayout/onGloballyPositioned 回填。
    // 0.5.8 改非快照持有（键盘掉帧排查第 3 项）：这四个坐标只有事件回调
    // 与拖拽轮询循环在读，从不参与组合决策；旧版写进快照状态，键盘
    // 动画期卡片逐帧位移 → onGloballyPositioned 逐帧回写 → 逐帧触发
    // 快照失效与订阅作用域重组。改普通引用后逐帧写只是字段赋值。
    val noteLayoutRef = remember { QdRef<TextLayoutResult>() }
    val noteCoordsRef = remember { QdRef<LayoutCoordinates>() }
    var listId by remember(taskId, session) {
        mutableStateOf(task?.listId ?: defaultListId ?: lists.firstOrNull()?.id ?: "")
    }
    var dueDate by remember(taskId, session) { mutableStateOf(task?.dueDate ?: presetDueDate) }
    var dueTime by remember(taskId, session) { mutableStateOf(task?.dueTimeMinutes ?: presetDueTime) }
    // 截止「手动改过」标记（0.6.0）：日期面板确认 / NLP 点选 / 清除日期
    // 任一发生即置位；已有任务带着截止打开时也视为已手动设过。课节关联
    // 的自动默认截止只在未置位时生效，永不覆盖用户手填。
    var dueManuallyTouched by remember(taskId, session) {
        mutableStateOf(task?.dueDate != null || task?.dueTimeMinutes != null)
    }
    // 本次编辑内由课节关联自动写入的截止（日期/时刻/课节键）：换绑另一
    // 节课时，若当前截止仍等于这份自动值才跟随换到新课节开始时间。
    var autoDue by remember(taskId, session) {
        mutableStateOf<Triple<LocalDate, Int, String>?>(
            if (presetSessions.size == 1 && presetDueDate != null && presetDueTime != null) {
                Triple(
                    presetDueDate!!,
                    presetDueTime!!,
                    presetSessions.first().let {
                        "${it.courseId}|${it.week}|${it.dayOfWeek}|${it.startSection}"
                    },
                )
            } else {
                null
            },
        )
    }
    val courseRepoForSessionDue = remember {
        runCatching { CourseRepository() }.getOrNull()
    }
    // 时间段起点（0.5.1）：与 dueDate/dueTime 同款随保存带回，漏带会静默丢段
    var startDate by remember(taskId, session) { mutableStateOf(task?.startDate) }
    var startTime by remember(taskId, session) { mutableStateOf(task?.startTimeMinutes) }
    var courseId by remember(taskId, session) { mutableStateOf(task?.courseId ?: presetCourseId) }
    var linkType by remember(taskId, session) { mutableStateOf(task?.linkType ?: presetLinkType) }
    // 课节级关联（0.3.4）：只保留与当前 courseId 一致的行（换课/解绑时由
    // 关联面板回写时一并收口，保存时再按 courseId 过滤一道）
    var linkSessions by remember(taskId, session) {
        mutableStateOf(task?.sessions ?: presetSessions)
    }
    // 父任务归属（0.3.6）：必须随保存原样带回——漏带会让子任务编辑一次后
    // 静默变回顶级（父子关系丢失）；隶属行的「移出」把它置空，保存即脱离
    var parentTaskId by remember(taskId, session) { mutableStateOf(task?.parentTaskId) }
    // 本次编辑的任务 id（0.4.0）：新建时也要在打开瞬间就定下来——附件在
    // 保存前就要按任务 id 拷进 files/attachments/<id>/，不能等保存时才生成
    val editingId = remember(taskId, session) { task?.id ?: QingdanRepo.newId() }
    // 多提醒（0.4.0）：一组偏移；旧任务只有单值镜像时折算成单条
    val reminderOffsetsState = remember(taskId, session) {
        mutableStateListOf<Int>().apply {
            val fromTable = task?.reminderOffsets.orEmpty()
            if (fromTable.isNotEmpty()) {
                addAll(fromTable)
            } else {
                task?.reminderOffsetMinutes?.let { add(it) }
            }
        }
    }
    var persistentReminder by remember(taskId, session) {
        mutableStateOf(task?.persistentReminder ?: false)
    }
    var abandonedState by remember(taskId, session) { mutableStateOf(task?.abandoned ?: false) }
    // 附件本地列表（0.4.0）：增删先动这里（增时文件已拷好），保存才经
    // onSyncAttachments 落库；取消保存不落库、不删文件（孤儿清理兜底）
    val attachmentState = remember(taskId, session) {
        mutableStateListOf<QdAttachment>().apply { addAll(task?.attachments ?: emptyList()) }
    }
    // 附件/正文共用件（0.5.7）：filesDir、共享音频播放器（附件区行与正文
    // 播放条同一台，规格 §9.2）、图片大图预览（从附件区提升到本作用域，
    // 两处共用）、附件选择面板、滚动列状态（拖拽锁滚动/自动滚动要提上来）、
    // 拖拽会话状态与各部件根坐标
    val filesDir = remember { speechContext.filesDir }
    val audioPlayer = remember(taskId, session) { QdAudioPlayer(filesDir) }
    DisposableEffect(audioPlayer) {
        onDispose { audioPlayer.release() }
    }
    var imagePreview by remember { mutableStateOf<QdAttachment?>(null) }
    val sheetScrollState = rememberScrollState()
    // 同 noteCoordsRef（0.5.8）：非快照持有，见上方注释
    val scrollCoordsRef = remember { QdRef<LayoutCoordinates>() }
    val sheetRootCoordsRef = remember { QdRef<LayoutCoordinates>() }
    val dragState = remember { QdNoteDragState() }
    var priority by remember(taskId, session) { mutableIntStateOf(task?.priority ?: 0) }
    // 置顶（0.5.8 修订 5''）：头部 ··· 菜单大钮切换的本地态。新任务经
    // buildCurrentTask 的 pinned 字段在插入分支落库；既有任务切换时
    // 另经 onSetPinned 即时落库（更新分支不写 pinned 列），两路都以
    // 本状态为编辑页内的显示真源（菜单文案 置顶/取消置顶 读它）。
    var pinnedState by remember(taskId, session) { mutableStateOf(task?.pinned ?: false) }
    var repeatRule by remember(taskId, session) { mutableStateOf(task?.repeatRule ?: "") }
    val selectedTags = remember(taskId, session) {
        mutableStateListOf<String>().apply { addAll(task?.tagIds ?: emptySet()) }
    }
    val subtaskTitles = remember(taskId, session) {
        mutableStateListOf<String>().apply { addAll(task?.subtasks?.map { it.title } ?: emptyList()) }
    }
    var newSubtask by remember(taskId, session) { mutableStateOf("") }
    // 新建子任务输入（v0.6.1 ②）：与上面的「检查事项」输入分开两条——
    // 两者产物完全不同（检查事项是轻量勾选项、子任务是一条完整任务），
    // 共用一个输入框会让用户分不清当前敲的会变成什么。
    var newChildTask by remember(taskId, session) { mutableStateOf("") }
    var showDatePanel by remember { mutableStateOf(false) }
    // 备注 Markdown 预览（0.4.4）：false = 纯文本编辑 / true = 渲染预览
    // 0.6.9：既有任务且备注非空时默认进预览——用户打开编辑页多半是看
    // 已经写好的备注，而不是接着改；新任务仍从编辑态开始（要能直接敲）。
    var notePreview by remember(taskId, session) {
        mutableStateOf(task?.note?.isNotBlank() == true)
    }
    // 工具栏格式态（0.5.8 修订 1）：true = 工具栏整行切换为 15 枚格式
    // chip（功能段被覆盖、不共存），再点 A̲ 钮回功能态；仅编辑态存在
    var noteFormatMode by remember(taskId, session) { mutableStateOf(false) }
    // 分享小面板（0.4.4）：文本 / 图片二选一
    var showShare by remember { mutableStateOf(false) }
    var showCourseLink by remember { mutableStateOf(false) }
    var showListPick by remember { mutableStateOf(false) }
    var showPriorityPick by remember { mutableStateOf(false) }
    var showTagPanel by remember { mutableStateOf(false) }
    // 0.3.2：就地新建的标签先落在本地（Repo 的 refresh 随后合流，同 id 不重复）
    val extraTags = remember(taskId, session) { mutableStateListOf<QdTag>() }
    // 0.3.2.2：标签改名/删除的本地即时覆盖——改名按 id 存新对象、删除记 id，
    // 标签面板里操作完立刻见效，不等 Repo refresh；refresh 合流后同 id 不重复。
    val tagOverrides = remember(taskId, session) { mutableStateMapOf<String, QdTag>() }
    val deletedTagIds = remember(taskId, session) { mutableStateListOf<String>() }
    // 展开面板（0.5.7 修订）：0 = 无 / 1 = 附件 / 2 = 检查事项 /
    // 3 = 子任务（互斥，默认全收——存量靠统一工具栏的角标提示、一次点按可达）
    var openPanel by remember(taskId, session) { mutableIntStateOf(0) }
    // 展开面板的「最后一档」（v0.6.1 ①/③/④）：AnimatedVisibility 退场期间
    // openPanel 已是 0，若直接按它取内容，退场动画就只能缩一个空盒子。
    // 记下最后打开过的那一档，退场时照它渲染、动画播完才真正消失。
    var lastPanel by remember(taskId, session) { mutableIntStateOf(1) }
    LaunchedEffect(openPanel) {
        if (openPanel != 0) lastPanel = openPanel
    }
    // 当前该渲染哪一档：开着就按 openPanel（新开/切换都立刻生效，不隔帧），
    // 收起时按 lastPanel 撑住退场动画的内容。
    val panelToShow = if (openPanel != 0) openPanel else lastPanel

    val canSave = title.isNotBlank() && listId.isNotBlank()
    val currentList = lists.firstOrNull { it.id == listId }

    // 保存构造（0.3.6.1 抽出）：✓ 按钮与「子任务」行跳转共用同一份——跳转前
    // 先把当前编辑按 ✓ 的同一口径落库，两处若各写一份迟早口径漂移丢字段
    // （parentTaskId 漏带丢父子关系就是 0.3.6 的前车之鉴）。
    fun buildCurrentTask(): QdTask = QdTask(
        id = editingId,
        title = title.trim(),
        note = noteField.text.trim(),
        listId = listId,
        dueDate = dueDate,
        dueTimeMinutes = dueTime,
        startDate = startDate,
        startTimeMinutes = startTime,
        priority = priority,
        repeatRule = repeatRule,
        reminderOffsetMinutes = reminderOffsetsState.firstOrNull(),
        reminderOffsets = reminderOffsetsState.distinct().sorted(),
        attachments = attachmentState.toList(),
        abandoned = abandonedState,
        persistentReminder = persistentReminder,
        courseId = courseId,
        linkType = linkType,
        sessions = if (courseId != null) {
            linkSessions.filter { it.courseId == courseId }
        } else {
            emptyList()
        },
        parentTaskId = parentTaskId,
        pinned = pinnedState,
        done = task?.done ?: false,
        createdAt = task?.createdAt ?: System.currentTimeMillis(),
        tagIds = selectedTags.toSet(),
    )

    /** 保存当前编辑（统一退出路径与跳子任务共用）：任务落库 + 附件集合同步落库。 */
    fun saveCurrent() {
        val built = buildCurrentTask()
        onSave(built, subtaskTitles.toList())
        onSyncAttachments?.invoke(built.id, attachmentState.toList())
    }

    /**
     * 保存并新建（0.5.8 修订 5''）：与 saveCurrent 同口径构造与落库，
     * 但走 onSaveAndNew（宿主落库后把编辑对象换成空白新任务、不关页）；
     * 附件同步仍在本页完成（须赶在宿主换人触发状态重置之前取列表）。
     * 标题为空（canSave=false）时无可存内容，不触发——与统一退出
     * 「新建空标题静默不创建」同一口径。
     */
    fun saveAndStartNew() {
        if (!canSave) return
        val built = buildCurrentTask()
        onSaveAndNew?.invoke(built, subtaskTitles.toList())
        onSyncAttachments?.invoke(built.id, attachmentState.toList())
    }

    /**
     * 创建副本（0.5.8 修订 5''）：当前编辑态整份复制为新任务——新 id、
     * 新创建时间、未完成、含检查事项（subtaskTitles 随回调带走）与
     * 标签（buildCurrentTask 已带 tagIds）；**不带附件**：附件文件在
     * files/attachments/<原任务id>/ 下按任务隔离，副本共用同一批
     * relPath 会让两条任务共用文件、任一方删附件即互相打穿，故副本
     * attachments 置空、也不调 onSyncAttachments（取舍见版本报告）。
     */
    fun duplicateCurrent() {
        val copy = buildCurrentTask().copy(
            id = QingdanRepo.newId(),
            createdAt = System.currentTimeMillis(),
            done = false,
            attachments = emptyList(),
        )
        onDuplicateTask?.invoke(copy, subtaskTitles.toList())
        showToast("已创建副本", true)
    }

    /**
     * 新建子任务（v0.6.1 ②）：把输入串按「子任务 = 一条独立 QdTask」的
     * 模型落库——不复制当前编辑的标题/备注/日期等字段，只继承三样：
     * 清单（子任务挂同一清单，父任务在哪个清单里子任务就在哪）、父 id、
     * 未完成。检查事项（subtaskTitles）不跟随：它们是本任务的轻量勾选
     * 项，与「子任务」是两种东西（0.3.6 术语口径）。
     * 附件恒为空——理由同 duplicateCurrent（files/attachments/<id>/ 按
     * 任务隔离，不能共用 relPath）。
     * 已保存的父任务走 parentId = 当前任务 id；父任务本身尚未入库
     * （新建态）时先按保存口径落库，再用它当父——否则子任务会挂到
     * 一个只有本地 id、库里不存在的父上，重启后变孤儿。
     */
    fun createChildTask(title: String) {
        val childTitle = title.trim()
        if (childTitle.isBlank()) return
        val parentId = if (isEdit) {
            editingId
        } else {
            if (!canSave) {
                showToast("先给任务起个标题", true)
                return
            }
            val built = buildCurrentTask()
            onSave(built, subtaskTitles.toList())
            onSyncAttachments?.invoke(built.id, attachmentState.toList())
            built.id
        }
        val child = QdTask(
            id = QingdanRepo.newId(),
            title = childTitle,
            note = "",
            listId = listId,
            dueDate = null,
            dueTimeMinutes = null,
            priority = 0,
            repeatRule = "",
            done = false,
            createdAt = System.currentTimeMillis(),
            parentTaskId = parentId,
        )
        onCreateChildTask?.invoke(child, emptyList())
        showToast("已添加子任务", true)
        // 提交即收键盘：面板高度立刻回稳，剩下的子任务列表可见，
        // 不用手动 BACK 收键盘再点第二下（真机上就是这个来回）。
        childFocus.clearFocus()
    }

    /** 附件文件走系统打开（FileProvider）；附件区与正文文件卡共用。 */
    fun openAttachmentFile(att: QdAttachment) {
        runCatching {
            val file = File(filesDir, att.relPath)
            val uri = FileProvider.getUriForFile(
                speechContext, speechContext.packageName + ".fileprovider", file,
            )
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                setDataAndType(uri, att.mime ?: "*/*")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            speechContext.startActivity(intent)
        }.onFailure {
            showToast("没有能打开此文件的应用", false)
        }
    }

    /**
     * 点按插入附件引用（规格 §7.2）：附件行「插入正文」与工具栏附件面板
     * 共用。预览态点到先切回编辑态再插；锚点 = 当前光标末端，吸附行末
     * 独占一行（纯函数 qdInsertAttachmentRef）。
     */
    fun insertAttachmentRef(att: QdAttachment) {
        if (notePreview) notePreview = false
        applyNoteEdit(
            qdInsertAttachmentRef(noteField, att, noteField.selection.end),
            transform = true,
        )
    }

    /**
     * 拖拽落点插入（规格 §8.2）：手指根坐标 → 输入框本地坐标 →
     * TextLayoutResult.getOffsetForPosition 得文本偏移 → 同一插入函数。
     * 布局信息缺失（字段从未布局）时按文末处理。坐标全走根坐标口径，
     * 浮窗/整页两态下同理成立（0.5.8 双态自查：根 Box 随卡片形态变
     * 位置，但换算只用事件时刻的实时根坐标，不缓存旧态坐标）。
     */
    fun dropAttachmentRef(att: QdAttachment, root: Offset) {
        val coords = noteCoordsRef.value
        val layout = noteLayoutRef.value
        val offset = if (coords != null && layout != null) {
            runCatching { layout.getOffsetForPosition(root - coords.positionInRoot()) }
                .getOrDefault(noteField.text.length)
        } else {
            noteField.text.length
        }
        applyNoteEdit(qdInsertAttachmentRef(noteField, att, offset), transform = true)
    }

    // 标签候选（工具栏标签钮与标签面板共用同一份）：正式标签 + 就地新建的
    // extraTags 合流（同 id 不重复），再套删除过滤与改名覆盖。
    val knownTagIds = tags.map { it.id }.toSet()
    val effectiveTags = (tags + extraTags.filter { it.id !in knownTagIds })
        .filter { it.id !in deletedTagIds }
        .map { tagOverrides[it.id] ?: it }
    val selectedTagList = effectiveTags.filter { selectedTags.contains(it.id) }

    QingdanAdaptiveSheet(
        show = show,
        // 头部改滴答式（0.5.8 修订 5''）：顶栏不再有居中标题——左侧是
        // 清单选择、右侧是优先级旗子 + ···，标题文本只会与两侧挤撞，
        // 传空串让位（顶栏高度口径不变，容器标题栏仍是固定高）。
        title = "",
        dimBackground = true,
        // 用户反馈：不要预测性返回跟手；按返回走库内常规收起动画平滑退出（0.1.7）
        predictiveBackEnabled = false,
        // 统一退出路径（0.5.8 修订 5'）：容器驱动的关闭（系统返回/点
        // 遮罩/把手甩关/无障碍关闭）与头部 ← 全部同义 = 保存并关闭，
        // 两态一致。canSave 才落库：新建空标题 → 不创建、静默关闭；
        // 既有任务标题被清空 → 无有效内容可存、原样关闭（DB 不动）。
        // 编辑页从此没有「不保存退出」的隐含路径，显式丢弃只剩 ···
        // 菜单里的「放弃任务」。
        onDismissRequest = {
            if (canSave) {
                saveCurrent()
            }
            onDismiss()
        },
        // 双态控制（0.5.8）：opt-in 传给容器 detent，其他弹层不传 = 零变化
        expandedControl = fullPageControl,
        startAction = {
            val material = LocalSheetTopBarMaterial.current
            // 头部左侧（0.5.8 修订 5''）：整页态最左多一枚 ←（保存并
            // 关闭，与系统返回同义，走容器同一条 onDismissRequest）；
            // 浮窗态无 ←（下滑/scrim 保存关闭）。其后恒为清单选择
            // （色点 + 清单名 + ▾，点开既有清单选择面板）——原正文
            // 顶部属性行的清单钮归位到此。
            Row(verticalAlignment = Alignment.CenterVertically) {
                // v0.6.1 ⑤（配套）：← 由「条件挂载」改为常驻 + 宽度/透明度
                // 动画。旧写法 `if (fullPageControl.value) {...}` 让整枚钮
                // 在两态切换瞬间凭空出现/消失，右边清单胶囊同步跳位；
                // 现在槽位宽度 0↔54dp、透明度 0↔1 同步补间，点击只在
                // 可见时受理（alpha 未到位时槽位宽度也为 0，不会误触）。
                val backSlotDp by animateFloatAsState(
                    targetValue = if (fullPageControl.value) 54f else 0f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                    label = "backSlot",
                )
                val backAlpha by animateFloatAsState(
                    targetValue = if (fullPageControl.value) 1f else 0f,
                    animationSpec = tween(durationMillis = 160),
                    label = "backAlpha",
                )
                val listPillStartDp by animateFloatAsState(
                    targetValue = if (fullPageControl.value) 8f else 16f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                    label = "listPillStart",
                )
                Box(
                    Modifier
                        .width(backSlotDp.dp)
                        .clip(RoundedCornerShape(50)),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (backAlpha > 0.01f) {
                        IconButton(
                            onClick = {
                                if (canSave) {
                                    saveCurrent()
                                }
                                onDismiss()
                            },
                            backdrop = LocalSheetContentBackdrop.current ?: liquidGlassBackdrop,
                            icon = if (AppStyleSettings.isMinimal()) {
                                com.haooz.nexioui.icon.MinimalIcons.ChevronBackward
                            } else {
                                NexioIcons.Back
                            },
                            contentDescription = "返回（保存并关闭）",
                            modifier = Modifier
                                .padding(start = 18.dp)
                                .alpha(backAlpha),
                            iconSize = 24.dp,
                            backdropAlpha = material.backdropAlpha,
                            shadowAlpha = material.shadowAlpha,
                        )
                    }
                }
                Row(
                    Modifier
                        .padding(start = listPillStartDp.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable { showListPick = true }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(currentList?.let { Color(it.color) } ?: scheme.primary),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        currentList?.name ?: "选清单",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        " ▾",
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariantSummary,
                    )
                }
            }
        },
        endAction = {
            val material = LocalSheetTopBarMaterial.current
            // 头部右侧（0.5.8 修订 5''）：优先级小旗子（点开既有优先级
            // 面板；已设档位时旗子按档位色着色，未设走默认色）+「···」
            // 更多钮（开合根 Box 浮层的滴答式菜单，两态同款）。原 ✓
            // 保存钮撤销——保存语义已并入统一退出路径。
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { showPriorityPick = true },
                    backdrop = LocalSheetContentBackdrop.current ?: liquidGlassBackdrop,
                    icon = QdFlagIcon,
                    iconTint = if (priority > 0) {
                        priorityColor(priority, scheme.onSurfaceVariantSummary)
                    } else {
                        Color.Unspecified
                    },
                    contentDescription = "优先级",
                    iconSize = 21.dp,
                    backdropAlpha = material.backdropAlpha,
                    shadowAlpha = material.shadowAlpha,
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = { showMoreMenu = !showMoreMenu },
                    backdrop = LocalSheetContentBackdrop.current ?: liquidGlassBackdrop,
                    icon = if (AppStyleSettings.isMinimal()) {
                        com.haooz.nexioui.icon.MinimalIcons.More
                    } else {
                        NexioIcons.More
                    },
                    contentDescription = "更多",
                    modifier = Modifier.padding(end = 18.dp),
                    iconSize = 24.dp,
                    backdropAlpha = material.backdropAlpha,
                    shadowAlpha = material.shadowAlpha,
                )
            }
        },
    ) {
        val expanded = LocalBlurBottomSheetContentExpanded.current
        val windowHeight = with(LocalDensity.current) {
            LocalWindowInfo.current.containerSize.height.toDp()
        }
        // 平板容器（BlurBottomSheetTablet）无下移、也无任何 IME 处理：
        // 内容列自己吃 imePadding（平板分支独此一份，不与任何既有处理
        // 叠加），键盘弹起时内容随列内抬升不被遮挡。
        val onTablet = isTabletWidth()
        // 回滚点（0.5.8 修订 5'）：v0.5.6 常驻底栏整栏撤销后，其专属
        // 的底部让位 footerBottomInset 与唯一的读取方 imeOpen 一并
        // 删除——0.5.6 的「状态栏高 + 5dp」让位口径随底栏自然消解，
        // 内容列底边回到容器原始几何。连带效果：内容 lambda 里不再
        // 有任何 WindowInsets.ime 读取点（修订 3 的 derivedStateOf
        // 修复点随之消失，剩余两处修复——坐标改 QdRef 非快照持有、
        // 工具栏 fieldProvider 惰性取字段——继续生效）；容器的高度 /
        // IME 既有修复（0.3.2 第 6 项、0.3.4 高度）一律不动。
        // 附件拖拽的边缘自动滚动（0.5.7，规格 §8.2）：拖拽中手指进入滚动
        // 视口上/下 48dp 边缘带时以约 600dp/s 持续滚动（备注框与附件区
        // 同列不同屏，这是拖拽可用的前提）；同一循环里顺带刷新备注热区
        // 判定（滚动会让输入框位置变，光靠拖动事件刷新会滞后）。
        val dragDensity = LocalDensity.current
        LaunchedEffect(dragState.active) {
            if (!dragState.active) return@LaunchedEffect
            val bandPx = with(dragDensity) { 48.dp.toPx() }
            val stepPx = with(dragDensity) { 10.dp.toPx() }
            while (true) {
                val viewport = scrollCoordsRef.value?.boundsInRoot()
                val p = dragState.pointerRoot
                if (viewport != null) {
                    when {
                        p.y < viewport.top + bandPx -> sheetScrollState.scrollBy(-stepPx)
                        p.y > viewport.bottom - bandPx -> sheetScrollState.scrollBy(stepPx)
                    }
                    dragState.noteHot = noteCoordsRef.value?.boundsInRoot()?.contains(p) == true
                }
                delay(16)
            }
        }
        // 根 Box（0.5.7）：承载附件拖拽浮层（在全部内容之上绘制），
        // 并采集根坐标供浮层定位换算
        Box(
            Modifier
                .fillMaxWidth()
                // ③ 「工具栏不常驻 / 开 ··· 时闪现」的两个根因（v0.6.1 真修）：
                //
                // (1) 高度定在根 Box 上，不再只靠内容列撑。旧写法根 Box 只有
                //     fillMaxWidth，高度由内容列（0.68 浮窗高）撑出；而 ··· 浮层
                //     里的全屏收起层是 fillMaxSize 子项，按「传进来的最大约束」
                //     铺满，反过来把根 Box 撑到弹层满高——卡被撑成全高、顶边上
                //     移，工具栏跟着跳一下。现在根 Box 自己定高，收起层再
                //     fillMaxSize 也只能填这块定高区域，开 ··· 不再改变卡片几何。
                //
                // (2) 底部让位。手机容器把整卡向下平移「状态栏高 + 5dp」
                //     （BlurBottomSheet.kt 的 sheetOffsetDpValue），卡的这一条
                //     落到屏幕外；其他面板靠内容自己的
                //     `padding(bottom = 18.dp + sheetBottomOverflow())` 补回来，
                //     本页是定高列、原来没有这层补偿——于是最后一行（工具栏）
                //     正好被推到屏幕下沿之外。真机上看到的「没有常驻工具栏」
                //     其实是它在屏幕外；点开 ··· 时卡被撑成全高，它又露出来，
                //     就是用户说的「闪现出现」。故内容列补 sheetBottomOverflow()。
                .then(
                    if (expanded) Modifier.fillMaxHeight()
                    // 0.3.4：默认档 0.56 → 0.68（用户反馈浮窗默认高度普遍太低；
                    // 两档 detent 保留，展开仍全屏，固定区/滚动区结构不变）
                    else Modifier.height(windowHeight * 0.68f),
                )
                // 平板分支内容列吃 imePadding，根盒跟着吃，坐标与浮层才对齐
                .then(if (onTablet) Modifier.imePadding() else Modifier)
                .onGloballyPositioned { sheetRootCoordsRef.value = it },
        ) {
        Column(
            Modifier
                .fillMaxSize()
                // 底边让位见上（2）：工具栏要落在屏幕可视区之内，且不能
                // 贴着屏幕最下沿——手势导航的返回横条压在那一条上，工具
                // 钮会与横条抢触摸。故在容器下移量之外再留 20dp 呼吸。
                .padding(bottom = sheetBottomOverflow() + 20.dp)
                .then(if (onTablet) Modifier.imePadding() else Modifier),
        ) {
            // 标签候选（effectiveTags / selectedTagList）已在函数级算好，
            // 工具栏标签钮与标签面板共用同一份。

            // ── 固定区：只剩日期行（在标题栏下方，不随内容滚动）──
            // 原顶部属性行 [清单▾][优先级▾][标签▾] 整行撤销（0.5.8
            // 修订 5''，滴答实拍对齐）：清单与优先级归位到头部顶栏
            // （左清单选择 / 右小旗子），标签改到下方工具栏功能段
            // 首位；固定区由两行收成一行，日期行保持独立大行（点整
            // 行开日期面板）。
            Column(
                Modifier
                    .fillMaxWidth()
                    // 双态手势命中区 ①（0.5.8）：固定区整列（含 72dp 头部
                    // 留白与两行间隙）——Initial pass 只旁观不消费，行内
                    // 按钮的点击/面板打开照常；竖直拖过阈值才翻转双态
                    .qdDualStateGesture(
                        expandedState = fullPageControl,
                        onExpand = { requestFullPage(true) },
                        onCollapse = { requestFullPage(false) },
                    )
                    .padding(top = 72.dp),
            ) {
                // 日期行：独立大行（勾选圆 + 主题色日期文字，点整行打开日期面板）
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showDatePanel = true }
                        .padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .border(1.8.dp, scheme.primary, CircleShape),
                    )
                    Spacer(Modifier.width(10.dp))
                    // 时间段（0.5.1）：有起点时整行显示区间，单点保持旧两段式
                    val rangeStartDate = startDate
                    if (rangeStartDate != null && dueDate != null) {
                        val endDate = dueDate!!
                        val rangeText = if (rangeStartDate == endDate) {
                            val datePart = "${rangeStartDate.monthValue}月${rangeStartDate.dayOfMonth}日"
                            when {
                                startTime != null && dueTime != null ->
                                    "$datePart %02d:%02d–%02d:%02d".format(
                                        startTime!! / 60, startTime!! % 60, dueTime!! / 60, dueTime!! % 60,
                                    )
                                startTime != null ->
                                    "$datePart %02d:%02d 起".format(startTime!! / 60, startTime!! % 60)
                                dueTime != null ->
                                    "$datePart 至 %02d:%02d".format(dueTime!! / 60, dueTime!! % 60)
                                else -> datePart
                            }
                        } else {
                            val startPart = "${rangeStartDate.monthValue}月${rangeStartDate.dayOfMonth}日" +
                                (startTime?.let { " %02d:%02d".format(it / 60, it % 60) } ?: "")
                            val endPart = "${endDate.monthValue}月${endDate.dayOfMonth}日" +
                                (dueTime?.let { " %02d:%02d".format(it / 60, it % 60) } ?: "")
                            "$startPart – $endPart"
                        }
                        Text(
                            rangeText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = scheme.primary,
                        )
                    } else {
                        Text(
                            dueDate?.let { dueDateLabel(it) } ?: "设置日期",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (dueDate != null) scheme.primary else scheme.onSurfaceVariantSummary,
                        )
                        if (dueTime != null) {
                            Text(
                                " %02d:%02d".format(dueTime!! / 60, dueTime!! % 60),
                                fontSize = 15.sp,
                                color = scheme.primary,
                            )
                        }
                    }
                    if (dueDate != null && reminderOffsetsState.isNotEmpty()) {
                        Text(
                            if (reminderOffsetsState.size == 1) {
                                " · ${reminderLabel(reminderOffsetsState.first())}提醒"
                            } else {
                                " · ${reminderOffsetsState.size} 条提醒"
                            },
                            fontSize = 12.5.sp,
                            color = scheme.onSurfaceVariantSummary,
                        )
                    }
                    // 持续提醒留痕（0.5.7 修订）：开关本体在日期面板的
                    // 提醒展开区里，编辑页只在日期行摘要留这一处尾巴
                    if (dueDate != null && persistentReminder) {
                        Text(
                            " · 持续提醒",
                            fontSize = 12.5.sp,
                            color = scheme.onSurfaceVariantSummary,
                        )
                    }
                    if (dueDate != null) {
                        Spacer(Modifier.weight(1f))
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .clickable {
                                    dueManuallyTouched = true
                                    dueDate = null
                                    dueTime = null
                                    // 时间段随日期一并清（0.5.1）：结束没了段不成立
                                    startDate = null
                                    startTime = null
                                    reminderOffsetsState.clear()
                                    // 持续提醒随日期清除同步关（0.5.7 修订）
                                    persistentReminder = false
                                }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text("清除", fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
                        }
                    }
                }
            }

            // ── 滚动区：标题 → 备注 → 关联课程 → 子任务（属性区已并入固定区）──
            // 滚动状态 0.5.7 提为 sheetScrollState（拖拽时锁滚动 + 边缘
            // 自动滚动要从外面驱动）；视口根坐标经 onGloballyPositioned
            // 回填 scrollCoords 供自动滚动的边缘带判定。
            Column(
                Modifier
                    .weight(1f)
                    .onGloballyPositioned { scrollCoordsRef.value = it }
                    .verticalScroll(sheetScrollState, enabled = !dragState.active)
                    .padding(horizontal = 16.dp),
            ) {
                DividerLine()
                // 标题行（0.4.7 加麦克风）：输入框占满剩余宽度，右侧
                // 36dp 麦克风钮与首行文字同高对齐（多行时钉在首行）
                // 极简（0.5.0，§3.11）：标题无框、底部一条线——常态弱线，
                // 聚焦换强线（线宽仍 1dp，靠色分档）。
                var titleFocused by remember { mutableStateOf(false) }
                val titleLineColor = if (qdMinimal()) {
                    if (titleFocused) rememberQdMinimalPalette().frame
                    else rememberQdMinimalPalette().hairline
                } else {
                    null
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (titleLineColor != null) {
                                Modifier.drawWithContent {
                                    drawContent()
                                    val y = size.height - 0.5.dp.toPx()
                                    drawLine(
                                        titleLineColor,
                                        androidx.compose.ui.geometry.Offset(0f, y),
                                        androidx.compose.ui.geometry.Offset(size.width, y),
                                        1.dp.toPx(),
                                    )
                                }
                            } else {
                                Modifier
                            },
                        ),
                    verticalAlignment = Alignment.Top,
                ) {
                    BasicTextField(
                        value = title,
                        onValueChange = { title = it },
                        textStyle = TextStyle(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        ),
                        cursorBrush = SolidColor(scheme.primary),
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 8.dp)
                            .onFocusChanged { titleFocused = it.isFocused },
                        decorationBox = { inner ->
                            if (title.isEmpty()) {
                                Text("任务标题", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurfaceVariantSummary)
                            }
                            inner()
                        },
                    )
                    Box(
                        Modifier
                            .padding(top = 2.dp)
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable { launchTitleSpeech() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            imageVector = if (AppStyleSettings.isMinimal()) {
                                com.haooz.nexioui.icon.MinimalIcons.Mic
                            } else {
                                NexioIcons.Mic
                            },
                            contentDescription = "语音输入",
                            modifier = Modifier.size(20.dp),
                            colorFilter = ColorFilter.tint(scheme.primary),
                        )
                    }
                }
                // 智能识别日期（0.4.0）：标题里认出时间表达时给一条建议，
                // 点了才写进日期（不自动改标题、不自动生效）；已设成同一
                // 日期时刻时不再打扰
                val nlpSuggestion = remember(title) { QingdanDateNlp.parse(title) }
                if (nlpSuggestion != null &&
                    (nlpSuggestion.date != dueDate || nlpSuggestion.timeMinutes != dueTime)
                ) {
                    Row(
                        Modifier
                            .padding(vertical = 2.dp)
                            .then(
                                // 极简（0.5.0，§3.7）：建议条描边化——4dp 角 +
                                // 1dp 弱线、透明底、ink 文；不再用主色淡底胶囊。
                                if (qdMinimal()) {
                                    Modifier
                                        .clip(RoundedCornerShape(qdMinimalCorner()))
                                        .border(
                                            1.dp,
                                            rememberQdMinimalPalette().hairline,
                                            RoundedCornerShape(qdMinimalCorner()),
                                        )
                                } else {
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(scheme.primary.copy(alpha = 0.12f))
                                },
                            )
                            .clickable {
                                dueManuallyTouched = true
                                dueDate = nlpSuggestion.date
                                if (nlpSuggestion.timeMinutes != null) {
                                    dueTime = nlpSuggestion.timeMinutes
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "识别到日期：${nlpSuggestion.label}，点此设置",
                            fontSize = 12.5.sp,
                            color = if (qdMinimal()) scheme.onSurface else scheme.primary,
                        )
                    }
                }
                DividerLine()
                // 备注区（0.5.8 修订 2）：编辑/预览切换撤出工具栏，改成
                // 备注区右上角的紧凑小钮。不恢复整行头行：只在备注区
                // 顶部留 26dp 让位带、角钮（22dp 高）独占右上，正文
                // 首行从让位带下方开始——与角钮零重叠、不靠半透明
                // 遮盖。单钮切换（编辑态显示「预览」、预览态显示
                // 「编辑」），两态常驻可达；切到预览时顺带退出格式态。
                Box(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(top = 26.dp)) {
                if (notePreview) {
                    if (noteField.text.isBlank()) {
                        Text(
                            "备注为空",
                            fontSize = 14.sp,
                            color = scheme.onSurfaceVariantSummary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 110.dp)
                                .padding(vertical = 8.dp),
                        )
                    } else {
                        // 预览（0.5.7）：带附件表/共享播放器渲染，附件引用
                        // 内嵌成图/播放条/文件卡（规格 §7.3）
                        QingdanMarkdownText(
                            text = noteField.text,
                            attachments = attachmentState.toList(),
                            filesDir = filesDir,
                            audioPlayer = audioPlayer,
                            onOpenImage = { att -> imagePreview = att },
                            onOpenFile = { att -> openAttachmentFile(att) },
                            // 0.6.9：预览正文与编辑态同字号（编辑框 15sp），
                            // 切态不再「字突然变小」
                            bodyFontSize = 15.sp,
                            // 预览里可直接勾选 Markdown 任务项，与清单任务
                            // 同样交互；回写整段文本并进撤销历史
                            onToggleTask = { lineIndex -> toggleNoteTask(lineIndex) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 110.dp)
                                .padding(vertical = 8.dp),
                        )
                    }
                } else {
                    // 拖拽热区高亮框的色（玻璃 primary / 极简强线，与焦点线同语言）
                    val noteHotColor = if (qdMinimal()) {
                        rememberQdMinimalPalette().frame
                    } else {
                        scheme.primary
                    }
                    BasicTextField(
                        value = noteField,
                        // 0.5.8：打字也经 applyNoteEdit 入历史账（burst 合并
                        // 在 QdNoteHistory 内），撤销/重做才有据可依
                        onValueChange = { applyNoteEdit(it, transform = false) },
                        onTextLayout = { noteLayoutRef.value = it },
                        textStyle = TextStyle(fontSize = 15.sp, color = scheme.onSurface),
                        cursorBrush = SolidColor(scheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 110.dp)
                            .padding(vertical = 8.dp)
                            .onGloballyPositioned { noteCoordsRef.value = it }
                            .then(
                                if (dragState.noteHot) {
                                    Modifier.border(
                                        1.5.dp,
                                        noteHotColor,
                                        RoundedCornerShape(6.dp),
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                        decorationBox = { inner ->
                            if (noteField.text.isEmpty()) {
                                Text("备注", fontSize = 15.sp, color = scheme.onSurfaceVariantSummary)
                            }
                            inner()
                        },
                    )
                }
                }
                QdNoteCornerToggle(
                    preview = notePreview,
                    onToggle = {
                        notePreview = !notePreview
                        if (notePreview) noteFormatMode = false
                    },
                    modifier = Modifier.align(Alignment.TopEnd),
                )
                }
                DividerLine()

                // 0.3.1：底部「删除任务」按钮移除（删除走任务行左滑，带 4 秒撤销）。
                // 内容下方空区（0.5.8）：兼作双态手势命中区 ③——浮窗态
                // 上滑进整页；整页态仅在已滚到顶（value == 0）时下滑才
                // 回浮窗（判定在触发时刻现读滚动值，不进组合订阅，
                // 防长内容回滚浏览被误判成退态手势）。
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(88.dp)
                        .qdDualStateGesture(
                            expandedState = fullPageControl,
                            onExpand = { requestFullPage(true) },
                            onCollapse = { requestFullPage(false) },
                            canCollapse = { sheetScrollState.value == 0 },
                        ),
                )
            }

            // ── 展开面板 + 统一工具栏（0.5.7 修订：综合设计稿定稿）──
            // 正文撤出的内容收进本停靠区：工具栏功能段（标签/曲别针/
            // 检查事项/子任务/课程，不滚动）+ A̲ 格式态整行（0.5.8
            // 修订 1）+ 撤销/重做（修订 4）；编辑/预览切换已移出本行
            // （修订 2，备注区右上角小钮）。点面板钮在工具栏上方展开
            // 对应面板——非模态展开区、与滚动列里的备注同屏（拖拽插入
            // 的前提：源在附件面板行、落点在备注框，根坐标换算不经
            // 容器），三面板互斥；课程钮直开既有课程关联面板。
            // 角标防存量「看不见」：曲别针 = 附件数、检查事项 = 未完成
            // 数（全完成回落总数）、子任务 = 子任务数（无子任务且本任务
            // 非子级时整钮隐藏）、课程 = 已关联时亮课程色点+选中态；
            // 不打开也知道有东西、一次点按可达。本区在滚动列之外、
            // 是内容列的最后一行固定区（0.5.8 修订 5' 底栏撤销后）：
            // 键盘弹起整卡上抬时落在键盘上方（滴答同位）。
            val checklistBadge = when {
                subtaskTitles.isEmpty() -> 0
                else -> subtaskTitles.count { t ->
                    task?.subtasks?.firstOrNull { it.title == t }?.done != true
                }.takeIf { it > 0 } ?: subtaskTitles.size
            }
            DividerLine()
            // 展开面板的开合动画（v0.6.1 ①/③/④）：面板区改为常驻容器 +
            // 高度/透明度补间，从工具栏上沿向上生长、收起时向下收回。
            // 旧实现是 when(openPanel) 裸切分支——零帧硬切，面板一开
            // 一关整列高度瞬变，工具栏跟着跳一下（真机「脱锚浮空」观感），
            // 也完全没有「从工具栏长出来」的方向感。
            // 容器本身恒定存在（不参与 when），工具栏永远贴在它下方，
            // 高度变化只由 AnimatedVisibility 的 expand/shrink 承担。
            AnimatedVisibility(
                visible = openPanel != 0,
                enter = expandVertically(
                    animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                    expandFrom = Alignment.Bottom,
                ) + fadeIn(animationSpec = tween(durationMillis = 130)),
                exit = shrinkVertically(
                    animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
                    shrinkTowards = Alignment.Bottom,
                ) + fadeOut(animationSpec = tween(durationMillis = 110)),
            ) {
            Column(Modifier.fillMaxWidth()) {
            when (panelToShow) {
                1 -> {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .verticalScroll(
                                rememberScrollState(),
                                enabled = !dragState.active,
                            )
                            .padding(horizontal = 16.dp),
                    ) {
                        // 附件区（0.4.0；0.5.7 接共享播放器/插入正文/拖拽）：
                        // 拍照 / 相册 / 录音 / 文件四入口 + 列表（图片缩略图可点开
                        // 大图、录音可播、文件走系统打开；每行可「插入正文」，
                        // 编辑态长按可拖进备注框）
                        TaskAttachmentsSection(
                            editingId = editingId,
                            attachments = attachmentState,
                            audioPlayer = audioPlayer,
                            noteText = noteField.text,
                            dragEnabled = !notePreview,
                            dragState = dragState,
                            onAdd = { attachmentState.add(it) },
                            onRemove = { attachmentState.remove(it) },
                            onInsertToNote = { att -> insertAttachmentRef(att) },
                            onPreviewImage = { att -> imagePreview = att },
                            onOpenFile = { att -> openAttachmentFile(att) },
                            onDragStart = { att, root -> dragState.begin(att, root) },
                            onDragMove = { root ->
                                dragState.moveTo(root)
                                dragState.noteHot =
                                    noteCoordsRef.value?.boundsInRoot()?.contains(root) == true
                            },
                            onDragEnd = {
                                val att = dragState.att
                                val root = dragState.pointerRoot
                                val hot = dragState.noteHot
                                dragState.end()
                                if (att != null && hot) dropAttachmentRef(att, root)
                            },
                            onDragCancel = { dragState.end() },
                        )
                    }
                    DividerLine()
                }
                2 -> {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(
                                rememberScrollState(),
                                enabled = !dragState.active,
                            )
                            .padding(horizontal = 16.dp),
                    ) {
                        Text(
                            // 0.3.6 术语：qd_subtask 在界面上改称「检查事项」，
                            // 「子任务」专指子级任务（在子任务面板里）
                            "检查事项",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                        )
                        subtaskTitles.forEachIndexed { index, sub ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(scheme.onSurfaceVariantSummary),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                Box(
                                    Modifier
                                        .clip(CircleShape)
                                        .background(scheme.error.copy(alpha = 0.12f))
                                        .clickable { subtaskTitles.removeAt(index) }
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text("✕", fontSize = 11.sp, color = scheme.error)
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicTextField(
                                value = newSubtask,
                                onValueChange = { newSubtask = it },
                                textStyle = TextStyle(fontSize = 14.sp, color = scheme.onSurface),
                                cursorBrush = SolidColor(scheme.primary),
                                singleLine = true,
                                // 回车即提交（同 v0.6.1 ② 子任务输入的口径）
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (newSubtask.isNotBlank()) {
                                            subtaskTitles.add(newSubtask.trim())
                                            newSubtask = ""
                                        }
                                    },
                                ),
                                modifier = Modifier.weight(1f),
                                decorationBox = { inner ->
                                    if (newSubtask.isEmpty()) {
                                        Text("添加检查事项", fontSize = 14.sp, color = scheme.onSurfaceVariantSummary)
                                    }
                                    inner()
                                },
                            )
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (newSubtask.isBlank()) scheme.surfaceContainer else scheme.primary)
                                    .clickable(enabled = newSubtask.isNotBlank()) {
                                        subtaskTitles.add(newSubtask.trim())
                                        newSubtask = ""
                                    }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                            ) {
                                Text("添加", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = scheme.onPrimary)
                            }
                        }
                    }
                    DividerLine()
                }
                3 -> {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(
                                rememberScrollState(),
                                enabled = !dragState.active,
                            )
                            .padding(horizontal = 16.dp),
                    ) {
                        // 子任务隶属行（0.3.6）：本任务是某任务的子任务时显示父任务名，
                        // 「移出」= 脱离为顶级任务（只改本地状态，✓ 保存才落库、✕ 不生效）
                        if (parentTaskId != null && parentTaskName != null) {
                            Row(
                                Modifier
                                    .padding(vertical = 5.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(scheme.surfaceContainerHigh)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "子任务 · 隶属「$parentTaskName」",
                                    fontSize = 13.sp,
                                    color = scheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(scheme.surface)
                                        .clickable { parentTaskId = null }
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text("移出", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = scheme.primary)
                                }
                            }
                        }

                        // 新建子任务输入（v0.6.1 ②）：列表在下方、输入在上方
                        // ——父任务里「加一条子任务」是最常用动作，放在
                        // 回链列表之前才不用滚到底。宿主接了 onCreateChildTask
                        // 才出现（没接时本面板退化成只读回链）。
                        if (onCreateChildTask != null) {
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BasicTextField(
                                    value = newChildTask,
                                    onValueChange = { newChildTask = it },
                                    textStyle = TextStyle(fontSize = 14.sp, color = scheme.onSurface),
                                    cursorBrush = SolidColor(scheme.primary),
                                    singleLine = true,
                                    // 键盘回车 = 直接提交（真机最顺的一条路：
                                    // 打完字拇指就在回车键上，不用去够右侧钮）。
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            if (newChildTask.isNotBlank()) {
                                                createChildTask(newChildTask)
                                                newChildTask = ""
                                            }
                                        },
                                    ),
                                    modifier = Modifier.weight(1f),
                                    decorationBox = { inner ->
                                        if (newChildTask.isEmpty()) {
                                            Text(
                                                "添加子任务",
                                                fontSize = 14.sp,
                                                color = scheme.onSurfaceVariantSummary,
                                            )
                                        }
                                        inner()
                                    },
                                )
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            if (newChildTask.isBlank()) {
                                                scheme.surfaceContainer
                                            } else {
                                                scheme.primary
                                            },
                                        )
                                        .clickable(enabled = newChildTask.isNotBlank()) {
                                            createChildTask(newChildTask)
                                            newChildTask = ""
                                        }
                                        // 命中区 36dp 高（原 24dp）：真机上
                                        // 拇指点按偏下，薄胶囊容易点空。
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                ) {
                                    Text(
                                        "添加",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (newChildTask.isBlank()) {
                                            scheme.onSurfaceVariantSummary
                                        } else {
                                            scheme.onPrimary
                                        },
                                    )
                                }
                            }
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp)
                                    .height(1.dp)
                                    .background(
                                        if (qdMinimal()) {
                                            rememberQdMinimalPalette().hairline
                                        } else {
                                            scheme.outline.copy(alpha = 0.2f)
                                        },
                                    ),
                            )
                        }

                        // 子任务区（0.3.6.1）：父任务一侧的回链——列直接子任务
                        // （完成态小圆只读指示 + 标题 + 日期摘要），点一行跳去编辑
                        // 那个子任务。跳转做法：先按 ✓ 同一逻辑保存当前编辑（可保存
                        // 时；标题被清空等不可保存状态按 ✕ 关闭处理，无有效内容可丢），
                        // 再请宿主在编辑器内直接换成子任务（editingTask 换人、面板
                        // 不关，字段状态按 task id 重新初始化），当前编辑不丢。
                        // 无子任务 / 新建任务 / 宿主没接跳转时整区不显示。
                        if (isEdit && childTasks.isNotEmpty() && onOpenChildTask != null) {
                            Text(
                                "子任务",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                            )
                            childTasks.forEach { child ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (canSave) {
                                                saveCurrent()
                                            }
                                            onOpenChildTask(child)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (child.done) scheme.primary else Color.Transparent,
                                            )
                                            .border(
                                                1.5.dp,
                                                if (child.done) {
                                                    scheme.primary
                                                } else {
                                                    scheme.onSurfaceVariantSummary
                                                },
                                                CircleShape,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (child.done) {
                                            Text(
                                                "✓",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = scheme.onPrimary,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        child.title,
                                        fontSize = 14.sp,
                                        color = if (child.done) {
                                            scheme.onSurfaceVariantSummary
                                        } else {
                                            scheme.onSurface
                                        },
                                        textDecoration = if (child.done) {
                                            TextDecoration.LineThrough
                                        } else {
                                            TextDecoration.None
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    val childDateLabel = child.dueDate?.let { d ->
                                        when (d) {
                                            LocalDate.now() -> "今天"
                                            LocalDate.now().plusDays(1) -> "明天"
                                            else -> d.format(DateTimeFormatter.ofPattern("M月d日"))
                                        }
                                    }
                                    if (childDateLabel != null) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            childDateLabel,
                                            fontSize = 12.sp,
                                            color = scheme.onSurfaceVariantSummary,
                                        )
                                    }
                                    Text(
                                        " ›",
                                        fontSize = 13.sp,
                                        color = scheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                        }
                    }
                    DividerLine()
                }
            }
            }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    // 双态手势命中区 ②（0.5.8）：工具栏整行（含钮间空白
                    // 段）——横滚 chip 的横向拖动与各钮点击各行其道，
                    // 竖直拖过阈值才翻转双态，口径同命中区 ①
                    .qdDualStateGesture(
                        expandedState = fullPageControl,
                        onExpand = { requestFullPage(true) },
                        onCollapse = { requestFullPage(false) },
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (noteFormatMode && !notePreview) {
                    // ── 格式态（0.5.8 修订 1）：整行只剩 A̲（选中态，
                    // 再点回功能态）+ 15 枚格式 chip 横滚占满，功能段
                    // 被覆盖不共存，让用户只专注文字编辑。chip 行为与
                    // 格式变换逻辑一字未动，只换承载方式。
                    QdBarIconButton(
                        icon = QdTextFormatIcon,
                        badge = 0,
                        selected = true,
                        contentDescription = "文字编辑（点击返回功能栏）",
                    ) { noteFormatMode = false }
                    Spacer(Modifier.width(8.dp))
                    Row(
                        Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        QdNoteToolbar(
                            fieldProvider = { noteField },
                            onFieldChange = { applyNoteEdit(it, transform = true) },
                        )
                    }
                } else {
                // ── 功能态（默认）：左固定段（不滚动），顺序（0.5.8
                // 修订 5'' 定稿）：标签 / 曲别针 / 检查事项 / 子任务 /
                // 课程；其后（仅编辑态）A̲ 文字编辑钮 + 撤销 / 重做
                // （修订 4，学滴答整合式布局：A̲ 之后紧跟两箭头，无
                // 历史时置灰不可点）。编辑/预览切换已移出本行（修订
                // 2，备注区右上角小钮）。标签原在正文顶部属性行，
                // 属性行撤销后归位到此（修订 5''）。
                QdBarIconButton(
                    icon = QdTagIcon,
                    badge = selectedTags.size,
                    selected = selectedTags.isNotEmpty(),
                    contentDescription = "标签",
                ) { showTagPanel = true }
                Spacer(Modifier.width(6.dp))
                QdBarIconButton(
                    icon = QdPaperclipIcon,
                    badge = attachmentState.size,
                    selected = openPanel == 1,
                    contentDescription = "附件",
                ) { openPanel = if (openPanel == 1) 0 else 1 }
                Spacer(Modifier.width(6.dp))
                QdBarIconButton(
                    icon = if (AppStyleSettings.isMinimal()) {
                        com.haooz.nexioui.icon.MinimalIcons.Tasks
                    } else {
                        NexioIcons.ListView
                    },
                    badge = checklistBadge,
                    selected = openPanel == 2,
                    contentDescription = "检查事项",
                ) { openPanel = if (openPanel == 2) 0 else 2 }
                // 子任务钮：有子任务、或本任务本身是子级时才出现
                // （角标 = 子任务数；两样都没有时整钮隐藏，设计稿 §4）。
                // v0.6.1 ②：宿主接了 onCreateChildTask 后整钮恒在——
                // 否则顶级空任务根本没有进子任务面板的路（入口只剩 ···
                // 菜单），而「给任务加子任务」正是这一版要修的那件事。
                if (onCreateChildTask != null || parentTaskId != null || childTasks.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    QdBarIconButton(
                        icon = QdSubtaskIcon,
                        badge = childTasks.size,
                        selected = openPanel == 3,
                        contentDescription = "子任务",
                    ) { openPanel = if (openPanel == 3) 0 else 3 }
                }
                // 课程钮：直开既有课程关联面板；已关联亮课程色点 + 选中态
                if (courses.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    val linkedCourse = courses.firstOrNull { it.id == courseId }
                    QdBarIconButton(
                        icon = if (AppStyleSettings.isMinimal()) {
                            com.haooz.nexioui.icon.MinimalIcons.Schedule
                        } else {
                            NexioIcons.Months
                        },
                        badge = 0,
                        selected = linkedCourse != null,
                        contentDescription = "关联课程",
                        dotColor = linkedCourse?.let { Color(it.colorRes.toInt()) },
                    ) { showCourseLink = true }
                }
                if (!notePreview) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .width(1.dp)
                            .height(20.dp)
                            .background(
                                if (qdMinimal()) {
                                    rememberQdMinimalPalette().hairline
                                } else {
                                    scheme.outline.copy(alpha = 0.25f)
                                },
                            ),
                    )
                    Spacer(Modifier.width(8.dp))
                    // A̲ 文字编辑钮（0.5.8 修订 1）：点开整行切格式态
                    QdBarIconButton(
                        icon = QdTextFormatIcon,
                        badge = 0,
                        selected = false,
                        contentDescription = "文字编辑",
                    ) {
                        noteFormatMode = true
                        // 进格式态顺带收起展开面板：只专注文字编辑
                        openPanel = 0
                    }
                    Spacer(Modifier.width(6.dp))
                    // 撤销 / 重做（0.5.8 修订 4）：作用于备注编辑历史
                    // （QdNoteHistory，打字/格式变换/插入引用全入账）；
                    // 栈空时置灰不可点（enabled=false：玻璃/极简同为
                    // 图标 35% 透明 + 无点击）
                    QdBarIconButton(
                        icon = QdUndoIcon,
                        badge = 0,
                        selected = false,
                        enabled = noteHistory.canUndo,
                        contentDescription = "撤销",
                    ) {
                        noteHistory.undo(noteField)?.let { noteField = it }
                    }
                    Spacer(Modifier.width(6.dp))
                    QdBarIconButton(
                        icon = QdRedoIcon,
                        badge = 0,
                        selected = false,
                        enabled = noteHistory.canRedo,
                        contentDescription = "重做",
                    ) {
                        noteHistory.redo(noteField)?.let { noteField = it }
                    }
                }
                }
            }
            // ── 常驻底栏已撤销（0.5.8 修订 5'）──
            // v0.5.6 的固定底栏（存为模板/放弃/分享/专注）整栏删除：
            // 四件全部收进头部「···」滴答式菜单（见下方浮层），两态
            // 都不再有底栏；其专属的底部让位口径已在根 Column 上方
            // 一并回滚。工具栏自此是编辑页的最后一行固定区。
        }
        // 「···」菜单浮层（0.5.8 修订 5''，滴答式面板）：头部 ··· 钮
        // 开合，两态同款（不再只限整页态——底栏撤销后这是四件与新增
        // 动作的唯一承载）。面板贴根 Box 右上（顶栏下方）：顶部一排
        // 大图标钮（置顶/分享/放弃/删除）+ 下方列表项（添加子任务/
        // 关联课程/开始专注/存为模板/保存并新建/创建副本），单层装
        // 完——无评论/链接/动态等云端功能，不做滴答的第二层「更多」。
        // 呈现沿用本页既有浮层收口（玻璃 surfaceContainerHigh / 极简
        // 实色 + 1dp 强线），不新造容器；点面板外空白收起，点条目先
        // 收起再执行（删除/保存并新建等自带后续流程的除外，见各项）。
        // v0.6.1 ①：「···」面板补开合动画。旧实现是 `if (showMoreMenu)`
        // 裸挂整块——出现/消失都在一帧内硬切，无过渡。现在改为常驻
        // AnimatedVisibility 两段：①全屏收起层淡入淡出（不缩放，避免
        // 视觉上"整页在动"）；②面板本体从右上角（transformOrigin 1,0）
        // 缩放 + 淡入并向下展开，关闭时反向播完才真正卸载。
        // 语义不变：点面板外空白 / 点条目仍是 showMoreMenu = false，
        // 只是卸载被动画接管（AnimatedVisibility 内部保留 240ms 退场）。
        val moreMenuSpec = tween<Float>(durationMillis = 180, easing = FastOutSlowInEasing)
        AnimatedVisibility(
            visible = showMoreMenu,
            enter = fadeIn(animationSpec = tween(durationMillis = 150)),
            exit = fadeOut(animationSpec = tween(durationMillis = 130)),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { showMoreMenu = false },
            )
        }
        AnimatedVisibility(
            visible = showMoreMenu,
            modifier = Modifier.align(Alignment.TopEnd),
            enter = fadeIn(animationSpec = tween(durationMillis = 160)) + scaleIn(
                animationSpec = moreMenuSpec,
                initialScale = 0.86f,
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f),
            ),
            exit = fadeOut(animationSpec = tween(durationMillis = 130)) + scaleOut(
                animationSpec = tween(durationMillis = 140),
                targetScale = 0.9f,
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f),
            ),
        ) {
            Column(
                Modifier
                    .padding(top = 68.dp, end = 12.dp)
                    .width(272.dp)
                    .clip(
                        RoundedCornerShape(
                            if (qdMinimal()) qdMinimalCorner() else 14.dp,
                        ),
                    )
                    .then(
                        if (qdMinimal()) {
                            Modifier
                                .background(rememberQdMinimalPalette().bg)
                                .border(
                                    1.dp,
                                    rememberQdMinimalPalette().frame,
                                    RoundedCornerShape(qdMinimalCorner()),
                                )
                        } else {
                            Modifier.background(scheme.surfaceContainerHigh)
                        },
                    )
                    .padding(vertical = 10.dp),
            ) {
                // ── 大钮排（滴答同构：图标在上、文案在下）──
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    // 置顶 / 取消置顶：恒在。既有任务即时经 onSetPinned
                    // 落库（与右滑置顶同口径）；新任务只翻本地态、随
                    // 统一退出保存时经插入分支落库。
                    QdMoreMenuBigButton(
                        icon = if (pinnedState) {
                            if (AppStyleSettings.isMinimal()) {
                                com.haooz.nexioui.icon.MinimalIcons.Unpin
                            } else {
                                NexioIcons.Unpin
                            }
                        } else {
                            if (AppStyleSettings.isMinimal()) {
                                com.haooz.nexioui.icon.MinimalIcons.Pin
                            } else {
                                NexioIcons.Pin
                            }
                        },
                        label = if (pinnedState) "取消置顶" else "置顶",
                    ) {
                        val next = !pinnedState
                        pinnedState = next
                        if (isEdit) {
                            task?.let { onSetPinned?.invoke(it, next) }
                        }
                        showMoreMenu = false
                    }
                    // 分享：当前编辑态（与原底栏分享同源），标题为空禁用
                    QdMoreMenuBigButton(
                        icon = if (AppStyleSettings.isMinimal()) {
                            com.haooz.nexioui.icon.MinimalIcons.Export
                        } else {
                            NexioIcons.Share
                        },
                        label = "分享",
                        enabled = title.isNotBlank(),
                    ) {
                        showMoreMenu = false
                        showShare = true
                    }
                    // 放弃 / 恢复：只改本地态，统一退出保存时落库（与原
                    // 底栏同口径）；显式丢弃的唯一入口就是这里
                    if (isEdit) {
                        QdMoreMenuBigButton(
                            icon = QdAbandonIcon,
                            label = if (abandonedState) "恢复任务" else "放弃任务",
                        ) {
                            abandonedState = !abandonedState
                            showMoreMenu = false
                        }
                    }
                    // 删除（0.5.8 修订 5'' 恢复入口）：走宿主既有软删 +
                    // 4 秒撤销路径、删后宿主关页。本版按滴答模型把删除
                    // 收回 ··· 大钮排——推翻 v0.3.1「编辑页移除删除钮」
                    // 的旧决定（当时删的是正文底部独立删除按钮、且编辑
                    // 页还没有统一承载；现删除只在 ··· 内、与置顶/分享
                    // 同级，不回正文）。
                    if (isEdit && onDeleteTask != null) {
                        QdMoreMenuBigButton(
                            icon = if (AppStyleSettings.isMinimal()) {
                                com.haooz.nexioui.icon.MinimalIcons.Delete
                            } else {
                                NexioIcons.Delete
                            },
                            label = "删除",
                            danger = true,
                        ) {
                            showMoreMenu = false
                            task?.let { onDeleteTask(it) }
                        }
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .height(if (qdMinimal()) 1.dp else 0.5.dp)
                        .background(
                            if (qdMinimal()) {
                                rememberQdMinimalPalette().hairline
                            } else {
                                scheme.outline.copy(alpha = 0.25f)
                            },
                        ),
                )
                // ── 列表项 ──
                // 添加子任务（v0.6.1 ② 修）：旧实现点它只 openPanel = 3，
                // 而子任务面板对普通顶级任务没有任何可填内容（只有隶属行
                // 与子任务回链，两者都要求本任务已是子级或已有子任务）
                // → 用户点完只见一块空白，观感就是「点了没反应」。
                // 现在面板 3 顶部带「添加子任务」输入框（宿主接了
                // onCreateChildTask 时才有），本项就是打开它、落点直达输入。
                // 面板 3 无内容可给时不显示本项：要么宿主接了新建回调
                // （面板里是输入框），要么本任务已在父子关系里（面板里
                // 是隶属行 / 子任务回链）。
                if (onCreateChildTask != null || parentTaskId != null || childTasks.isNotEmpty()) {
                    QdMoreMenuItem("添加子任务") {
                        showMoreMenu = false
                        openPanel = 3
                    }
                }
                // 关联课程：开既有课程关联面板（无课程候选时不出现，
                // 与工具栏课程钮同条件）
                if (courses.isNotEmpty()) {
                    QdMoreMenuItem("关联课程") {
                        showMoreMenu = false
                        showCourseLink = true
                    }
                }
                if (onStartFocus != null) {
                    QdMoreMenuItem("开始专注") {
                        showMoreMenu = false
                        onStartFocus()
                    }
                }
                if (onSaveTemplate != null && isEdit) {
                    QdMoreMenuItem("存为模板", enabled = title.isNotBlank()) {
                        showMoreMenu = false
                        onSaveTemplate(buildCurrentTask(), subtaskTitles.toList())
                    }
                }
                // 保存并新建：落库不关页，宿主把编辑对象换成空白新
                // 任务；标题为空无可存内容时整项禁用（口径同统一退出）
                if (onSaveAndNew != null) {
                    QdMoreMenuItem("保存并新建", enabled = canSave) {
                        showMoreMenu = false
                        saveAndStartNew()
                    }
                }
                // 创建副本：含检查事项与标签、不带附件（取舍见
                // duplicateCurrent 注释）；落库后留在原任务继续编辑
                if (onDuplicateTask != null && isEdit) {
                    QdMoreMenuItem("创建副本") {
                        showMoreMenu = false
                        duplicateCurrent()
                    }
                }
            }
        }
        // 附件拖拽浮层（0.5.7）：被拖附件化作跟手 chip，在根 Box 浮层绘制；
        // 根坐标换算到 Box 局部坐标，手指锚点在 chip 左上偏内 12dp。
        // 松手在热区外 → 状态直接清掉、chip 消失（不做回弹，规格 §8.2）。
        val dragAtt = dragState.att
        if (dragState.active && dragAtt != null) {
            val rootPos = sheetRootCoordsRef.value?.positionInRoot() ?: Offset.Zero
            val chipOffset = dragState.pointerRoot - rootPos
            QdDragChip(
                att = dragAtt,
                filesDir = filesDir,
                modifier = Modifier.offset {
                    IntOffset(
                        (chipOffset.x - 12.dp.toPx()).roundToInt(),
                        (chipOffset.y - 12.dp.toPx()).roundToInt(),
                    )
                },
            )
        }
        }

        // v0.6.1 ②：「···」面板开着时，系统返回 / 侧滑返回先收起面板，
        // 而不是直接把编辑页存盘关掉——否则一次误触 ··· 再返回，整个
        // 编辑页就没了。注册点刻意放在内容 lambda 内：容器自己的
        // backState.handler 在本 lambda 之前注册（见 BlurBottomSheet），
        // 同一事件里后注册者优先，所以这里才能真正抢在关页之前。
        NavigationBackHandlerFor(
            enabled = showMoreMenu,
            onBackCompleted = { showMoreMenu = false },
            onBackCancelled = {},
        )
    }

    // 分享小面板（0.4.4）：文本 / 图片二选一；图片失败自动回落文本
    val shareContext = LocalContext.current
    QingdanShareSheet(
        show = showShare,
        onDismiss = { showShare = false },
        onShareText = {
            showShare = false
            val shareTask = buildCurrentTask().copy(
                subtasks = subtaskTitles.map { t ->
                    task?.subtasks?.firstOrNull { it.title == t }
                        ?: QdSubtask(id = "", taskId = editingId, title = t, done = false)
                },
            )
            QingdanShare.shareText(shareContext, shareTask, currentList?.name)
        },
        onShareImage = {
            showShare = false
            val shareTask = buildCurrentTask().copy(
                subtasks = subtaskTitles.map { t ->
                    task?.subtasks?.firstOrNull { it.title == t }
                        ?: QdSubtask(id = "", taskId = editingId, title = t, done = false)
                },
            )
            if (!QingdanShare.shareImage(shareContext, shareTask, currentList?.name)) {
                QingdanShare.shareText(shareContext, shareTask, currentList?.name)
            }
        },
    )

    // 0.1.6：日期/时间/提醒/重复统一走自绘日期面板（带农历小字），
    // 替代原 material3 DatePickerDialog 与 TimePicker 弹窗。
    QingdanDateSheet(
        show = showDatePanel,
        initial = QdDateSelection(
            dueDate, dueTime, reminderOffsetsState.firstOrNull(), repeatRule,
            reminders = reminderOffsetsState.toList(),
            startDate = startDate,
            startTimeMinutes = startTime,
            persistentReminder = persistentReminder,
        ),
        onDismiss = { showDatePanel = false },
        onConfirm = { selection ->
            dueManuallyTouched = true
            dueDate = selection.date
            dueTime = selection.timeMinutes
            startDate = selection.startDate
            startTime = selection.startTimeMinutes
            reminderOffsetsState.clear()
            reminderOffsetsState.addAll(
                (selection.reminders ?: selection.reminderOffsetMinutes?.let { listOf(it) } ?: emptyList())
                    .distinct().sorted(),
            )
            repeatRule = selection.repeatRule
            // 持续提醒（0.5.7 修订）：null = 面板没碰过开关，保持原值
            selection.persistentReminder?.let { persistentReminder = it }
            showDatePanel = false
        },
    )

    // 0.3.2：清单归属选择面板（与关联页同款 BlurBottomSheet）；一点即换、即关。
    QingdanListPickSheet(
        show = showListPick,
        lists = lists,
        counts = listTaskCounts,
        currentListId = listId,
        onDismiss = { showListPick = false },
        onPick = { picked ->
            listId = picked.id
            showListPick = false
        },
    )

    // 0.3.2.2：优先级小面板（四档单选，选中即关）。
    QingdanPrioritySheet(
        show = showPriorityPick,
        current = priority,
        onDismiss = { showPriorityPick = false },
        onPick = { value ->
            priority = value
            showPriorityPick = false
        },
    )

    // 0.3.2.2：标签面板（多选 + 新建 + 改名/删除管理）。面板只转发回调：
    // 选中态、就地新建与改名/删除的本地覆盖都在本页维护，落库走三个回调。
    QingdanTagSheet(
        show = showTagPanel,
        tags = effectiveTags,
        selectedIds = selectedTags.toSet(),
        onDismiss = { showTagPanel = false },
        onToggle = { tag ->
            if (selectedTags.contains(tag.id)) {
                selectedTags.remove(tag.id)
            } else {
                selectedTags.add(tag.id)
            }
        },
        onCreate = if (onCreateTag == null) null else { name: String ->
            // 同名已有则直接选中那个；否则同步新建并当场选中（与 0.3.2 同口径）。
            val existing = effectiveTags.firstOrNull { it.name == name }
            if (existing != null) {
                if (!selectedTags.contains(existing.id)) {
                    selectedTags.add(existing.id)
                }
            } else {
                val created = onCreateTag(name)
                extraTags.add(created)
                selectedTags.add(created.id)
            }
        },
        onRename = if (onRenameTag == null) null else { tag: QdTag, newName: String ->
            tagOverrides[tag.id] = tag.copy(name = newName)
            onRenameTag(tag, newName)
        },
        onDelete = if (onDeleteTag == null) null else { tag: QdTag ->
            selectedTags.remove(tag.id)
            extraTags.removeAll { it.id == tag.id }
            tagOverrides.remove(tag.id)
            if (!deletedTagIds.contains(tag.id)) {
                deletedTagIds.add(tag.id)
            }
            onDeleteTag(tag)
        },
    )

    // 0.3.1：关联课程独立页（与日期面板同层级同转场）；确认才回写，取消不改。
    // 0.3.4：确认回写多带课节选择（sessions），与 courseId/linkType 同进同出。
    QingdanCourseLinkSheet(
        show = showCourseLink,
        courses = courses,
        initialCourseId = courseId,
        initialLinkType = linkType,
        initialSessions = linkSessions,
        onDismiss = { showCourseLink = false },
        onConfirm = { newCourseId, newLinkType, newSessions ->
            courseId = newCourseId
            linkType = newLinkType
            linkSessions = newSessions
            showCourseLink = false
            // 课节截止默认（0.6.0）：设置开启 + 恰关联单节课 + 用户未手填
            // 日期时间 + 未设时间段时，截止默认设为该节课开始时间；
            // 当前截止仍是上次自动值时，换绑另一节课可跟随更新。
            if (QdSessionDueSettings.useSessionStart && newSessions.size == 1 &&
                !dueManuallyTouched && startDate == null
            ) {
                val sessionLink = newSessions.first()
                val course = courses.firstOrNull { it.id == sessionLink.courseId }
                val repo = courseRepoForSessionDue
                val currentIsAuto = autoDue?.let {
                    it.first == dueDate && it.second == dueTime
                } == true
                if (course != null && repo != null &&
                    ((dueDate == null && dueTime == null) || currentIsAuto)
                ) {
                    qdSessionStartDateTime(sessionLink, course, repo)?.let { (date, minutes) ->
                        dueDate = date
                        dueTime = minutes
                        autoDue = Triple(
                            date,
                            minutes,
                            "${sessionLink.courseId}|${sessionLink.week}|" +
                                "${sessionLink.dayOfWeek}|${sessionLink.startSection}",
                        )
                    }
                }
            }
        },
    )

    // 图片大图预览（0.5.7 从附件区提升到本作用域：附件行与正文内嵌图共用）
    QdImagePreviewDialog(
        att = imagePreview,
        filesDir = filesDir,
        onDismiss = { imagePreview = null },
    )
}

/**
 * 图片大图预览（自绘 Dialog，不用 material3）。0.4.0 时是附件区私有，
 * 0.5.7 提升到编辑页作用域：附件行点图与正文内嵌图点开共用同一份。
 */
@Composable
private fun QdImagePreviewDialog(
    att: QdAttachment?,
    filesDir: File,
    onDismiss: () -> Unit,
) {
    if (att == null) return
    val scheme = NexioTheme.colorScheme
    var fullBmp by remember(att.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(att.id) {
        fullBmp = withContext(Dispatchers.IO) {
            qdDecodeSampled(File(filesDir, att.relPath), 1600)
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(scheme.surface)
                .clickable { onDismiss() }
                .padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (fullBmp != null) {
                Image(
                    bitmap = fullBmp!!.asImageBitmap(),
                    contentDescription = att.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
                )
            } else {
                Text("加载中…", fontSize = 14.sp, color = scheme.onSurfaceVariantSummary)
            }
        }
    }
}

private fun dueDateLabel(date: LocalDate): String {
    val today = LocalDate.now()
    val dow = "一二三四五六日"[date.dayOfWeek.value - 1]
    val md = "${date.monthValue}月${date.dayOfMonth}日"
    return when {
        date == today -> "今天，$md"
        date == today.plusDays(1) -> "明天，$md"
        date == today.minusDays(1) -> "昨天，$md"
        else -> {
            val thisMonday = today.minusDays((today.dayOfWeek.value - 1).toLong())
            val nextMonday = thisMonday.plusDays(7)
            when {
                date >= nextMonday && date < nextMonday.plusDays(7) -> "下周$dow，$md"
                date >= thisMonday && date < nextMonday -> "周$dow，$md"
                date.year != today.year -> "${date.year}年$md，周$dow"
                else -> "$md，周$dow"
            }
        }
    }
}

private fun priorityColor(priority: Int, fallback: Color): Color = when (priority) {
    3 -> Color(0xFFE5484D)
    2 -> Color(0xFFF76B15)
    1 -> Color(0xFF3E9B4F)
    else -> fallback
}

/**
 * 曲别针（0.5.7 修订）：图标集里没有现成的回形针，按线语言本地画一枚
 * 描边矢量（24 视口、线宽 1.8、圆头圆角），玻璃/极简共用、颜色走 tint。
 * 路径是经典回形针的单线走法（外圈大弯 + 内圈小弯）。
 */
private val QdPaperclipIcon: ImageVector by lazy {
    ImageVector.Builder("QdPaperclip", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(21.44f, 11.05f)
            lineTo(12.25f, 20.24f)
            arcTo(6f, 6f, 0f, false, true, 3.76f, 11.75f)
            lineTo(12.95f, 2.56f)
            arcTo(4f, 4f, 0f, false, true, 18.61f, 8.22f)
            lineTo(9.41f, 17.42f)
            arcTo(2f, 2f, 0f, false, true, 6.58f, 14.59f)
            lineTo(15.07f, 6.10f)
        }
    }.build()
}

/**
 * 子任务（0.5.7 修订）：父节点方框在左、两子节点方框在右、折线相连，
 * 与曲别针同款本地描边矢量（24 视口、线宽 1.8、圆头圆角），两风格共用。
 */
private val QdSubtaskIcon: ImageVector by lazy {
    ImageVector.Builder("QdSubtask", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // 父节点（左中方框）
            moveTo(3.5f, 9.5f)
            lineTo(8.5f, 9.5f)
            lineTo(8.5f, 14.5f)
            lineTo(3.5f, 14.5f)
            close()
            // 子节点（右上方框）
            moveTo(15.5f, 3.5f)
            lineTo(20.5f, 3.5f)
            lineTo(20.5f, 8.5f)
            lineTo(15.5f, 8.5f)
            close()
            // 子节点（右下方框）
            moveTo(15.5f, 15.5f)
            lineTo(20.5f, 15.5f)
            lineTo(20.5f, 20.5f)
            lineTo(15.5f, 20.5f)
            close()
            // 连接折线：父右缘 → 中线 → 上下分叉到两子左缘
            moveTo(8.5f, 12f)
            lineTo(12f, 12f)
            moveTo(12f, 12f)
            lineTo(12f, 6f)
            lineTo(15.5f, 6f)
            moveTo(12f, 12f)
            lineTo(12f, 18f)
            lineTo(15.5f, 18f)
        }
    }.build()
}

/**
 * 优先级旗子（0.5.8 修订 5''）：头部顶栏右侧小旗子，与曲别针同款本地
 * 描边矢量（24 视口、线宽 1.8、圆头圆角），两风格共用；着色经
 * IconButton 的 iconTint 按优先级档位走（未设档位不着色）。
 */
private val QdFlagIcon: ImageVector by lazy {
    ImageVector.Builder("QdFlag", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // 旗杆
            moveTo(5.5f, 21.5f)
            lineTo(5.5f, 3.5f)
            // 旗面（右凸折返的小旗）
            moveTo(5.5f, 4.2f)
            lineTo(18.5f, 4.2f)
            lineTo(15.8f, 7.8f)
            lineTo(18.5f, 11.4f)
            lineTo(5.5f, 11.4f)
        }
    }.build()
}

/**
 * 标签（0.5.8 修订 5''）：工具栏功能段首位，与曲别针同款本地描边
 * 矢量；斜挂的价签轮廓 + 左上圆孔。
 */
private val QdTagIcon: ImageVector by lazy {
    ImageVector.Builder("QdTag", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(3.8f, 3.8f)
            lineTo(12.2f, 3.8f)
            lineTo(20.2f, 11.8f)
            lineTo(12.2f, 19.8f)
            lineTo(3.8f, 11.8f)
            close()
        }
        path(fill = SolidColor(Color.Black)) {
            // 圆孔（实心小圆，arc 双半圆拼）
            moveTo(7.6f, 6.5f)
            arcTo(1.15f, 1.15f, 0f, false, true, 7.6f, 8.8f)
            arcTo(1.15f, 1.15f, 0f, false, true, 7.6f, 6.5f)
            close()
        }
    }.build()
}

/**
 * 放弃（0.5.8 修订 5''）：··· 菜单大钮排用，圆 + 斜杠（禁止/搁置
 * 语义），与曲别针同款本地描边矢量，两风格共用。
 */
private val QdAbandonIcon: ImageVector by lazy {
    ImageVector.Builder("QdAbandon", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 3.6f)
            arcTo(8.4f, 8.4f, 0f, false, true, 12f, 20.4f)
            arcTo(8.4f, 8.4f, 0f, false, true, 12f, 3.6f)
            moveTo(6.2f, 6.2f)
            lineTo(17.8f, 17.8f)
        }
    }.build()
}

/**
 * 统一工具栏图标钮（0.5.7 修订）：32dp 方钮，玻璃 = surfaceContainerHigh
 * 胶囊、选中 primary 16% 洗色；极简 = 1dp 描边、选中反色——与工具栏
 * chip 同语言。badge > 0 时右上角标计数（玻璃 error 底、极简 accent
 * 底，两边同为 error 色），是存量附件/检查事项收纳后的可见性兜底。
 */
@Composable
private fun QdBarIconButton(
    icon: ImageVector,
    badge: Int,
    selected: Boolean,
    contentDescription: String,
    dotColor: Color? = null,
    // 置灰（0.5.8，撤销/重做无历史时用）：图标 35% 透明 + 不可点，
    // 热区仍是 32dp 不缩；缺省 true，老调用点零变化
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val minimal = qdMinimal()
    val shape = if (minimal) {
        RoundedCornerShape(qdMinimalCorner())
    } else {
        RoundedCornerShape(50)
    }
    val iconTint: Color
    val buttonSurface: Modifier
    if (minimal) {
        val pal = rememberQdMinimalPalette()
        iconTint = if (selected) pal.bg else pal.ink
        buttonSurface = if (selected) {
            Modifier.background(pal.ink)
        } else {
            Modifier.border(1.dp, pal.hairline, shape)
        }
    } else {
        iconTint = scheme.onSurface
        buttonSurface = Modifier.background(
            if (selected) scheme.primary.copy(alpha = 0.16f)
            else scheme.surfaceContainerHigh,
        )
    }
    Box {
        Box(
            Modifier
                .size(32.dp)
                .clip(shape)
                .then(buttonSurface)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(18.dp),
                colorFilter = ColorFilter.tint(
                    if (enabled) iconTint else iconTint.copy(alpha = 0.35f),
                ),
            )
        }
        if (dotColor != null) {
            // 状态色点（0.5.7 修订，课程钮用）：右下角亮关联课程的色，
            // 描一圈底色边与钮面分开——「图标即状态回显位」
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(1.5.dp, scheme.surface, CircleShape),
            )
        }
        if (badge > 0) {
            val badgeBg = if (minimal) {
                rememberQdMinimalPalette().accent
            } else {
                scheme.error
            }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 3.dp, y = (-3).dp)
                    .size(15.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    badge.coerceAtMost(99).toString(),
                    fontSize = 9.sp,
                    color = Color.White,
                )
            }
        }
    }
}

/**
 * 备注区右上角切换小钮（0.5.8 修订 2，替代已退休的 QdNoteModeToggle）：
 * 单钮切换——编辑态显示「预览」、预览态显示「编辑」；22dp 高小胶囊，
 * 独占备注区顶部 26dp 让位带的右上，正文首行在让位带下方、零重叠。
 * 玻璃 = surfaceContainerHigh 胶囊；极简 = 1dp 弱线描边 + 线框圆角。
 */
@Composable
private fun QdNoteCornerToggle(
    preview: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = NexioTheme.colorScheme
    val label = if (preview) "编辑" else "预览"
    if (qdMinimal()) {
        val pal = rememberQdMinimalPalette()
        val shape = RoundedCornerShape(qdMinimalCorner())
        Box(
            modifier
                .padding(top = 2.dp, end = 2.dp)
                .height(22.dp)
                .clip(shape)
                .border(1.dp, pal.hairline, shape)
                .clickable { onToggle() }
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, fontSize = 11.sp, color = pal.ink)
        }
        return
    }
    Box(
        modifier
            .padding(top = 2.dp, end = 2.dp)
            .height(22.dp)
            .clip(RoundedCornerShape(50))
            .background(scheme.surfaceContainerHigh)
            .clickable { onToggle() }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 11.sp, color = scheme.onSurface)
    }
}

/**
 * 「···」滴答式菜单顶部大钮（0.5.8 修订 5''）：52dp 圆角方块（玻璃
 * surfaceContainer 底 / 极简 1dp 描边）+ 22dp 图标 + 下方 11sp 文案，
 * 与滴答大钮排同构。danger = 删除（error 色）；enabled=false 时
 * 图标与文案同走 35% 透明、不可点（与工具栏置灰同口径）。
 */
@Composable
private fun QdMoreMenuBigButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val tint = when {
        !enabled -> scheme.onSurface.copy(alpha = 0.35f)
        danger -> scheme.error
        else -> scheme.onSurface
    }
    Column(
        Modifier
            .width(60.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(46.dp)
                .clip(
                    RoundedCornerShape(
                        if (qdMinimal()) qdMinimalCorner() else 12.dp,
                    ),
                )
                .then(
                    if (qdMinimal()) {
                        Modifier.border(
                            1.dp,
                            rememberQdMinimalPalette().hairline,
                            RoundedCornerShape(qdMinimalCorner()),
                        )
                    } else {
                        Modifier.background(scheme.surfaceContainer)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(22.dp),
                colorFilter = ColorFilter.tint(tint),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            fontSize = 11.sp,
            color = tint,
            maxLines = 1,
        )
    }
}

/** 「···」菜单的列表条目行（0.5.8 修订 5''）：大钮排之下的动作列表。 */
@Composable
private fun QdMoreMenuItem(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            label,
            fontSize = 13.5.sp,
            color = if (enabled) scheme.onSurface else scheme.onSurfaceVariantSummary,
        )
    }
}

/**
 * 非快照值持有（0.5.8，键盘掉帧排查）：坐标/布局类数据只有事件回调
 * 与轮询循环读、从不参与组合决策，放普通引用里——逐帧回写只是字段
 * 赋值，不再触发快照失效与订阅作用域重组。
 */
private class QdRef<T> {
    var value: T? = null
}

/**
 * 浮窗 ⇄ 整页双态的空白区滑动观察器（0.5.8）：挂在非交互/弱交互区
 * （固定区整列、工具栏整行、内容下方空区），Initial pass 只旁观、
 * 全程不消费——区内按钮点击、chip 横滚、行点击都先行或并行工作，
 * 与底栏上滑观察器（QingdanBarGesture）同款共存方式。
 *
 * 判定：单指竖直位移过 44dp 且竖直占优（|dy| > 1.5×|dx|）触发一次
 * （浮窗态只认上滑、整页态只认下滑）；[canCollapse] 在触发时刻现读
 * （如滚动位置），不进组合订阅。排空沿用 0.5.6/0.5.7 根因修复口径：
 * 只在跟踪循环退出帧确有其他手指仍按着时才排，不盲等下一记按压。
 */
private fun Modifier.qdDualStateGesture(
    expandedState: MutableState<Boolean>,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    canCollapse: () -> Boolean = { true },
): Modifier = pointerInput(Unit) {
    // v0.6.1 ⑤：观察器不再以 expanded 为 pointerInput 键。
    // 旧实现 `pointerInput(expanded)`：一记滑动翻转双态后，容器把新档位
    // 回写进 expanded → 键变化 → 本协程连同正在跟踪的手指、fired 闩锁
    // 一起被重启；用户「滑上去马上往回滑」时，反向那一程落在重启后的
    // 空观察器上（前一次按压的余程也被吞），故快速反向滑常失效。
    // 现在键固定 Unit、档位改读传入的 MutableState（悬空读取不订阅），
    // 协程全程只起一次，fired 闩锁按「一记按压」粒度有效：
    // 同一记按压内绝不二次触发，下一记按压立刻可反向——不再需要
    // 旧的 600ms 时间防抖（那正是「快速反向被吞」的第二重原因）。
    awaitPointerEventScope {
        while (true) {
            val downEvent = awaitPointerEvent(PointerEventPass.Initial)
            val down = downEvent.changes.firstOrNull { it.pressed } ?: continue
            val downPos = down.position
            val downId = down.id
            val thresholdPx = 44.dp.toPx()
            var fired = false
            var anyPressedAtExit = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                anyPressedAtExit = event.changes.any { it.pressed }
                val change = event.changes.firstOrNull { it.id == downId }
                if (change == null || !change.pressed) break
                if (fired) continue
                val dy = change.position.y - downPos.y
                val dx = change.position.x - downPos.x
                val expandedNow = expandedState.value
                if (!expandedNow && -dy > thresholdPx && -dy > abs(dx) * 1.5f) {
                    fired = true
                    onExpand()
                } else if (expandedNow && dy > thresholdPx && dy > abs(dx) * 1.5f &&
                    canCollapse()
                ) {
                    fired = true
                    onCollapse()
                }
            }
            // 收尾排空（v0.5.6 口径）：仅多指确有余指未抬时才排空，
            // 单指会话直接跳过，避免盲等下一次按压、把下一记手势吃掉。
            if (anyPressedAtExit) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.none { it.pressed }) break
                }
            }
        }
    }
}

/**
 * 文字编辑钮图标「A̲」（0.5.8 修订 1，用户点名形态）：字母 A 的描边
 * 走法 + 下方一条横线，与曲别针同款本地描边矢量（24 视口、线宽
 * 1.8、圆头圆角），玻璃/极简共用、颜色走 tint。
 */
private val QdTextFormatIcon: ImageVector by lazy {
    ImageVector.Builder("QdTextFormat", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // A：左斜 → 顶 → 右斜 + 横画
            moveTo(6.5f, 16.5f)
            lineTo(12f, 4.5f)
            lineTo(17.5f, 16.5f)
            moveTo(8.6f, 11.8f)
            lineTo(15.4f, 11.8f)
            // 下划线
            moveTo(5f, 20.5f)
            lineTo(19f, 20.5f)
        }
    }.build()
}

/** 撤销弯箭头（0.5.8 修订 4）：与滴答同位的左弯箭头，同款描边矢量。 */
private val QdUndoIcon: ImageVector by lazy {
    ImageVector.Builder("QdUndo", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // 箭头头：左指折线
            moveTo(8.6f, 5.2f)
            lineTo(4.4f, 9.4f)
            lineTo(8.6f, 13.6f)
            // 箭身：横线右行后下弯回落
            moveTo(4.4f, 9.4f)
            lineTo(13.8f, 9.4f)
            quadTo(18.6f, 9.4f, 18.6f, 14.2f)
            quadTo(18.6f, 19f, 13.8f, 19f)
            lineTo(10.6f, 19f)
        }
    }.build()
}

/** 重做弯箭头（0.5.8 修订 4）：撤销箭头的镜像。 */
private val QdRedoIcon: ImageVector by lazy {
    ImageVector.Builder("QdRedo", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(15.4f, 5.2f)
            lineTo(19.6f, 9.4f)
            lineTo(15.4f, 13.6f)
            moveTo(19.6f, 9.4f)
            lineTo(10.2f, 9.4f)
            quadTo(5.4f, 9.4f, 5.4f, 14.2f)
            quadTo(5.4f, 19f, 10.2f, 19f)
            lineTo(13.4f, 19f)
        }
    }.build()
}

@Composable
private fun ToolbarIcon(icon: ImageVector, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            colorFilter = ColorFilter.tint(tint),
        )
    }
}

@Composable
private fun ToolbarTextIcon(
    glyph: String,
    active: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            glyph,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) activeColor else inactiveColor,
        )
    }
}

@Composable
private fun DividerLine() {
    // 极简（0.5.0，规格 §3.11）：分隔线走 token 弱线整 1dp（编辑页即规格表，
    // 行与行靠它分界），不再是 0.5dp 的 outline 淡色。
    if (qdMinimal()) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp)
                .height(1.dp)
                .background(rememberQdMinimalPalette().hairline),
        )
        return
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .height(0.5.dp)
            .background(NexioTheme.colorScheme.outline.copy(alpha = 0.25f)),
    )
}

// ── 附件区（0.4.0）───────────────────────────────────────
// 文件在「添加」那一刻就拷进 files/attachments/<editingId>/（保存前任务
// 可能还没 id，靠打开瞬间定下的 editingId 定位）；附件行只在编辑页本地
// 列表里增删，保存时经 onSyncAttachments 落库。拍照走系统相机契约
// （TakePicture，不用 CAMERA 权限）；录音用 MediaRecorder（需 RECORD_AUDIO
// 运行时权限，被拒给提示不崩）；选图走系统照片选择器；选文件走
// OpenDocument 任意类型。播放用 MediaPlayer；图片缩略图 BitmapFactory
// 采样解码；文件打开走 FileProvider + ACTION_VIEW。

// qdFormatFileSize / qdFormatDuration / qdDecodeSampled 已于 0.5.7 迁到
// QingdanMarkdown.kt 改 internal 共享（正文内嵌渲染也要用），本文件直接调用。

@Composable
private fun TaskAttachmentsSection(
    editingId: String,
    attachments: List<QdAttachment>,
    audioPlayer: QdAudioPlayer,
    noteText: String,
    dragEnabled: Boolean,
    dragState: QdNoteDragState,
    onAdd: (QdAttachment) -> Unit,
    onRemove: (QdAttachment) -> Unit,
    onInsertToNote: (QdAttachment) -> Unit,
    onPreviewImage: (QdAttachment) -> Unit,
    onOpenFile: (QdAttachment) -> Unit,
    onDragStart: (QdAttachment, Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val filesDir = remember { context.filesDir }

    fun stagingDir(): File = File(filesDir, "attachments/$editingId").apply { mkdirs() }

    fun registerFile(file: File, kind: String, displayName: String, mime: String?, durationMs: Long?) {
        onAdd(
            QdAttachment(
                id = QingdanRepo.newId(),
                taskId = editingId,
                kind = kind,
                relPath = "attachments/$editingId/${file.name}",
                displayName = displayName,
                mime = mime,
                sizeBytes = if (file.exists()) file.length() else 0L,
                durationMs = durationMs,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    /** 把外部 Uri 内容拷进任务附件目录（相册/文件选择共用）。 */
    fun copyFromUri(uri: android.net.Uri, forcedKind: String?) {
        scope.launch {
            val copied = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = context.contentResolver
                    var displayName = "附件"
                    var size = 0L
                    resolver.query(uri, null, null, null, null)?.use { cursor ->
                        val nameIdx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                        if (cursor.moveToFirst()) {
                            if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                            if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                        }
                    }
                    val mime = resolver.getType(uri)
                    val ext = displayName.substringAfterLast('.', "")
                        .takeIf { it.isNotEmpty() && it.length <= 8 }
                        ?: when {
                            mime?.startsWith("image/") == true -> "jpg"
                            mime?.startsWith("audio/") == true -> "m4a"
                            else -> "bin"
                        }
                    val target = File(stagingDir(), "${UUID.randomUUID()}.$ext")
                    resolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    } ?: return@runCatching null
                    Triple(target, mime, displayName) to size
                }.getOrNull()
            }
            if (copied == null) {
                showToast("读取所选文件失败", false)
                return@launch
            }
            val (fileInfo, _) = copied
            val (file, mime, displayName) = fileInfo
            val kind = forcedKind ?: if (mime?.startsWith("image/") == true) "image" else "file"
            registerFile(file, kind, displayName, mime, null)
        }
    }

    // 拍照：先建暂存文件再拉系统相机（契约只回成功与否）
    var pendingPhoto by remember { mutableStateOf<File?>(null) }
    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success ->
        val file = pendingPhoto
        pendingPhoto = null
        if (success && file != null && file.exists() && file.length() > 0) {
            registerFile(file, "image", "照片 ${java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date())}", "image/jpeg", null)
        } else {
            file?.delete()
        }
    }
    val pickImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) copyFromUri(uri, "image") }
    val openDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) copyFromUri(uri, null) }

    // 录音：MediaRecorder 到暂存 .m4a；权限被拒给提示不崩
    var recorder by remember { mutableStateOf<android.media.MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var recordingStartedAt by remember { mutableLongStateOf(0L) }
    var recordElapsedSec by remember { mutableIntStateOf(0) }
    val isRecording = recorder != null
    fun startRecording() {
        runCatching {
            val file = File(stagingDir(), "${UUID.randomUUID()}.m4a")
            val rec = if (android.os.Build.VERSION.SDK_INT >= 31) {
                android.media.MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION") android.media.MediaRecorder()
            }
            rec.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
            rec.setOutputFile(file.absolutePath)
            rec.prepare()
            rec.start()
            recorder = rec
            recordingFile = file
            recordingStartedAt = System.currentTimeMillis()
            recordElapsedSec = 0
        }.onFailure {
            showToast("录音启动失败", false)
        }
    }
    fun stopRecording() {
        val rec = recorder ?: return
        val file = recordingFile
        val duration = System.currentTimeMillis() - recordingStartedAt
        recorder = null
        recordingFile = null
        runCatching { rec.stop() }
        rec.release()
        if (file != null && file.exists() && file.length() > 0) {
            registerFile(file, "audio", "录音 ${qdFormatDuration(duration)}", "audio/mp4", duration)
        } else {
            file?.delete()
        }
    }
    LaunchedEffect(isRecording) {
        while (recorder != null) {
            recordElapsedSec = ((System.currentTimeMillis() - recordingStartedAt) / 1000).toInt()
            delay(250)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            recorder?.let { rec ->
                runCatching { rec.stop() }
                rec.release()
            }
            recorder = null
        }
    }
    val recordPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startRecording() else showToast("没有录音权限，无法录音", false)
    }

    // 播放（0.5.7）：改走编辑页作用域的共享 QdAudioPlayer（与正文播放条
    // 同一台、互斥同步，规格 §9.2）；大图预览与系统打开也提升到编辑页
    // 作用域，经 onPreviewImage / onOpenFile 回调走，本区不再自持。

    Column(Modifier.padding(top = 4.dp)) {
        Text(
            "附件${if (attachments.isNotEmpty()) " · ${attachments.size}" else ""}",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
        )
        attachments.forEach { att ->
            // 行根坐标（拖拽坐标换算用）：onGloballyPositioned 持续回填，
            // localToRoot 按当前布局换算，自动滚动中行位置变了也不漂
            val rowCoordsRef = remember { QdRef<LayoutCoordinates>() }
            val rowHaptic = LocalHapticFeedback.current
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(scheme.surfaceContainerHigh)
                    .clickable {
                        // 拖拽松手的尾随 click 守卫：刚结束 250ms 内的点击
                        // 视为拖拽残留吞掉，防「拖完顺手把图打开/把音播了」
                        if (System.currentTimeMillis() - dragState.lastEndMillis > 250) {
                            when (att.kind) {
                                "image" -> onPreviewImage(att)
                                "audio" -> if (!audioPlayer.toggle(att)) {
                                    showToast("播放失败", false)
                                }
                                else -> onOpenFile(att)
                            }
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .onGloballyPositioned { rowCoordsRef.value = it }
                    .then(
                        // 拖拽起拖（0.5.7，规格 §8.2）：长按 350ms 起拖
                        // （detectDragGesturesAfterLongPress 的超时即系统
                        // 长按口径）；长按超时前纵向位移超阈值 → 判定让给
                        // 滚动（检测器自动取消），与清单拖动会话同策略。
                        // 只接管长按路径，短按仍走上面的 clickable 原行为。
                        if (dragEnabled) {
                            Modifier.pointerInput(att.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { offset ->
                                        rowCoordsRef.value?.let { c ->
                                            onDragStart(att, c.localToRoot(offset))
                                        }
                                        rowHaptic.performHapticFeedback(
                                            HapticFeedbackType.LongPress,
                                        )
                                    },
                                    onDragEnd = { onDragEnd() },
                                    onDragCancel = { onDragCancel() },
                                    onDrag = { change, _ ->
                                        rowCoordsRef.value?.let { c ->
                                            onDragMove(c.localToRoot(change.position))
                                        }
                                        change.consume()
                                    },
                                )
                            }
                        } else {
                            Modifier
                        },
                    ),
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
                                    .background(scheme.surface),
                                contentAlignment = Alignment.Center,
                            ) { Text("图", fontSize = 13.sp, color = scheme.onSurfaceVariantSummary) }
                        }
                    }
                    "audio" -> {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape)
                                .background(if (audioPlayer.playingId == att.id) scheme.primary else scheme.surface),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (audioPlayer.playingId == att.id) "⏸" else "▶",
                                fontSize = 14.sp,
                                color = if (audioPlayer.playingId == att.id) scheme.onPrimary else scheme.onSurface,
                            )
                        }
                    }
                    else -> {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(8.dp))
                                .background(scheme.surface),
                            contentAlignment = Alignment.Center,
                        ) { Text("文", fontSize = 13.sp, color = scheme.onSurfaceVariantSummary) }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(att.displayName, fontSize = 13.5.sp, color = scheme.onSurface, maxLines = 1)
                    Text(
                        buildString {
                            append(qdFormatFileSize(att.sizeBytes))
                            if (att.kind == "audio") {
                                att.durationMs?.let { append(" · ${qdFormatDuration(it)}") }
                                if (audioPlayer.playingId == att.id) append(" · 播放中")
                            }
                            if (att.kind == "image") append(" · 点开看大图")
                            if (att.kind == "file") append(" · 点开试着打开")
                            // 已插入正文标记（0.5.7，规格 §7.5）：正文含
                            // qdatt:<id> 引用即显示，字符串判定随重组刷新
                            if (noteText.contains("qdatt:${att.id}")) append(" · 已插入正文")
                        },
                        fontSize = 11.5.sp,
                        color = scheme.onSurfaceVariantSummary,
                    )
                }
                // 插入正文（0.5.7 点按通道）：点一下在备注光标处插入引用
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(scheme.surface)
                        .clickable { onInsertToNote(att) }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text("插入正文", fontSize = 11.sp, color = scheme.primary)
                }
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(scheme.error.copy(alpha = 0.12f))
                        .clickable {
                            if (audioPlayer.playingId == att.id) audioPlayer.toggle(att)
                            onRemove(att)
                        }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text("✕", fontSize = 11.sp, color = scheme.error)
                }
            }
        }
        if (isRecording) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(scheme.error.copy(alpha = 0.10f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(scheme.error))
                Spacer(Modifier.width(10.dp))
                Text(
                    "录音中 ${qdFormatDuration(recordElapsedSec * 1000L)}",
                    fontSize = 13.5.sp,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(scheme.error)
                        .clickable { stopRecording() }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text("停止", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("拍照", "相册", "录音", "文件").forEach { label ->
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(scheme.surfaceContainerHigh)
                            .clickable {
                                when (label) {
                                    "拍照" -> {
                                        val file = File(stagingDir(), "${UUID.randomUUID()}.jpg")
                                        pendingPhoto = file
                                        val uri = FileProvider.getUriForFile(
                                            context, context.packageName + ".fileprovider", file,
                                        )
                                        takePictureLauncher.launch(uri)
                                    }
                                    "相册" -> pickImageLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                    "录音" -> {
                                        val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                                            context, android.Manifest.permission.RECORD_AUDIO,
                                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                        if (granted) startRecording()
                                        else recordPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                                    }
                                    else -> openDocLauncher.launch(arrayOf("*/*"))
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Text(label, fontSize = 12.5.sp, color = scheme.onSurface)
                    }
                }
            }
        }
    }

    // 图片大图预览已于 0.5.7 提升到编辑页作用域（QdImagePreviewDialog），
    // 附件行点图经 onPreviewImage 走，本区不再自持 Dialog。
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowChips(content: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

/**
 * 优先级选择小面板（0.3.2.2）：从顶行「优先级」小按钮点开，与选择清单面板
 * 同款 BlurBottomSheet 口径（同层级、保活退场、内容自适应封顶、底部补
 * [sheetBottomOverflow]）。四档单选：当前档高亮 + 「当前」注记，
 * 点任意一档即 onPick 并关面板。
 */
@Composable
internal fun QingdanPrioritySheet(
    show: Boolean,
    current: Int,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    // 与清单选择面板同款保活 + 打开瞬间快照撑住退出画面。
    var mounted by remember { mutableStateOf(show) }
    var snapshotCurrent by remember { mutableIntStateOf(current) }
    LaunchedEffect(show) {
        if (show) {
            snapshotCurrent = current
            mounted = true
        } else if (mounted) {
            delay(360)
            mounted = false
        }
    }
    if (!mounted) return
    val scheme = NexioTheme.colorScheme
    QingdanAdaptiveSheet(
        show = show,
        title = "优先级",
        dimBackground = true,
        predictiveBackEnabled = false,
        onDismissRequest = onDismiss,
    ) {
        val density = LocalDensity.current
        val availableHeight = with(density) {
            LocalWindowInfo.current.containerSize.height.toDp()
        } - with(density) { WindowInsets.ime.getBottom(density).toDp() }
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = (availableHeight * 0.85f).coerceAtLeast(0.dp))
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 72.dp, bottom = 18.dp + sheetBottomOverflow()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                0 to "无优先级",
                1 to "低优先级",
                2 to "中优先级",
                3 to "高优先级",
            ).forEach { (value, label) ->
                val isCurrent = value == snapshotCurrent
                // 极简（0.5.0，§3.6/§3.11）：选项行线框化——透明底 + 弱线
                // 描边（当前项换强线），色点换优先级形态编码。
                if (qdMinimal()) {
                    val pal = rememberQdMinimalPalette()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(qdMinimalCorner()))
                            .border(
                                1.dp,
                                if (isCurrent) pal.frame else pal.hairline,
                                RoundedCornerShape(qdMinimalCorner()),
                            )
                            .clickable { onPick(value) }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (value > 0) {
                            QdPriorityShape(
                                value,
                                ink = pal.ink,
                                ink3 = pal.ink3,
                                size = 8.dp,
                            )
                        } else {
                            Box(Modifier.size(8.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            label,
                            fontSize = 15.sp,
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                            color = pal.ink,
                            modifier = Modifier.weight(1f),
                        )
                        if (isCurrent) {
                            Text("当前", fontSize = 12.sp, color = pal.ink2)
                        }
                    }
                    return@forEach
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isCurrent) scheme.primary.copy(alpha = 0.12f)
                            else scheme.surfaceContainerHigh,
                        )
                        .clickable { onPick(value) }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(
                                if (value == 0) scheme.onSurfaceVariantSummary
                                else priorityColor(value, scheme.onSurfaceVariantSummary),
                            ),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        label,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    if (isCurrent) {
                        Text("当前", fontSize = 12.sp, color = scheme.primary)
                    }
                }
            }
        }
    }
}

/**
 * 分享方式小面板（0.4.4）：与优先级面板同款 BlurBottomSheet 口径
 * （保活退场、内容自适应封顶、底部补 [sheetBottomOverflow]）。
 * 两行：分享为文本 / 分享为图片，点选即执行并关面板。
 */
@Composable
private fun QingdanShareSheet(
    show: Boolean,
    onDismiss: () -> Unit,
    onShareText: () -> Unit,
    onShareImage: () -> Unit,
) {
    var mounted by remember { mutableStateOf(show) }
    LaunchedEffect(show) {
        if (show) {
            mounted = true
        } else if (mounted) {
            delay(360)
            mounted = false
        }
    }
    if (!mounted) return
    val scheme = NexioTheme.colorScheme
    QingdanAdaptiveSheet(
        show = show,
        title = "分享任务",
        dimBackground = true,
        predictiveBackEnabled = false,
        onDismissRequest = onDismiss,
    ) {
        val density = LocalDensity.current
        val availableHeight = with(density) {
            LocalWindowInfo.current.containerSize.height.toDp()
        } - with(density) { WindowInsets.ime.getBottom(density).toDp() }
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = (availableHeight * 0.85f).coerceAtLeast(0.dp))
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 72.dp, bottom = 18.dp + sheetBottomOverflow()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "分享为文本" to "标题、日期、备注与检查事项拼成纯文本",
                "分享为图片" to "渲染成一张任务卡片图（PNG）",
            ).forEachIndexed { index, (label, note) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.surfaceContainerHigh)
                        .clickable { if (index == 0) onShareText() else onShareImage() }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(note, fontSize = 12.sp, color = scheme.onSurfaceVariantSummary)
                    }
                    Text("›", fontSize = 15.sp, color = scheme.onSurfaceVariantSummary)
                }
            }
        }
    }
}
