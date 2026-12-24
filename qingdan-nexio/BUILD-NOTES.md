# 清单（新版）BUILD-NOTES

## 2026-12-24 升库 PR（pr/library-upgrade，未真机验）

- vendored 库源码升到与上游 NexioSchedule 同版：softglass 0.1.4→0.1.11、
  nexioui 0.1.2→0.1.13（上游 tag 源码树替换，不含 nexioui :gallery）。
  本地补丁保留：softglass 的 RenderNode 重入兜底（跨品牌闪退红线）、
  nexioui 的 barcode/dotmatrix/MinimalIcons/StylePack 与极简风格适配
  （三方合并，BottomBar 的 action 圆钮随上游砍掉、app 未使用）、
  BlurBottomSheet 的 expandedControl/predictiveBackEnabled/ime 抬升。
  材质分档降级在 app 侧（AppMaterialSettings）+ 库 NexioMaterial 门面，未动。
- 构建工具链**未升**：仍 Kotlin 2.4.10 / CMP 1.12.0 / AGP 9.2.1
  （上游库为 2.5.0 / 1.13.0 / 9.5.3，本地 Maven 无新插件，离线编不了）。
  库构建文件已适配：插件版本、compileSdk 37、material3 1.9.0、
  datetime 0.6.2 的 dayOfMonth、名称解构 only-syntax 开关、关 ios/wasm。
  工具链升级另开 PR 时把这些适配逐项还原。
- AppNavHost 换库版 NexioNavStack（上游 51 行适配层），自研转场删除；
  NavTransitionState 改 typealias 兼容层。
- 撤旧库补丁：28120a7 冻结/节流/降采样（恢复 isAnimating 逐帧录、
  静态 recordKey）、9847dd4 快捷工具串行化、0ac57ba 首帧 delay(380)
  （控制器常驻保留）。
- 验证：本地离线 `:androidApp:compileDebugKotlin` 成功（settings 临时
  指 local-maven、排除 SQLDelight 生成任务，编后已恢复；local-maven
  缺 ui-tooling 三件 aar 已从 Gradle 缓存补 1.12.0/1.12.1）。
  **未真机验**：切页/滑动帧率、二级页进场、快捷工具同帧导航、
  模块页底栏采样跟随（静态键+动画期录制，页内滚动时底栏磨砂是否
  跟得上要真机看）、极简风格各页、跨品牌不闪退。

## 2026-12-14 校园视觉预览第三版

### 实机反馈后的最终方向（优先于下列早期描述）

- 最终修正版 `assembleRelease` 成功（4m49s），已保留数据覆盖安装到 `cd5a7dc9`。实际打开学习、生活段截图，确认校徽/校名/头像同栏、页面与卡片恢复明暗区分；没有声称浅色、大字体或所有详情交互已通过。
- 交付包：`dist/youshi-campus-workbench-0.7.3-preview.3-chrome-fix-release.apk`，8,034,794 bytes（7.66 MiB），SHA-256 `e1e93aae03d167b1e251ed9ca7355593715feff54899a315a182c66e42f37df5`。同为 preview.3 / 83，须按文件名与哈希区别首个有视觉问题的预览包。

- 页面底色改回现有页架 `surface`，卡片沿用 `surfaceContainer`，修复背景同色导致卡片消失的视觉问题。
- 废弃自定义“校园”标题行；复用其他页面已有的 `ProgressiveBlurTopBar + CollapsibleTopAppBar`，校徽、学校名和头像统一进入顶栏，不在内容中重复学校身份区。
- 含顶栏的首次预览已装机，但被用户指出以上两处风格问题；后续以独立命名的修正版 APK 和实机截图为准，不将首包视作已验收。

- 版本 `0.7.3-preview.3` / 83，仅调整校园概览及洗澡、电费详情页；不改首页、清单和设置。
- 校园补固定顶栏，头像进入顶栏；学校身份与日期留在滚动内容区。生活概览不再重复占用两行标题。
- 洗澡卡按余额、设备状态和主操作分区；快捷开水使用强调色，刷新与账户详情为轻量入口。主操作视觉高度与至少 48dp 触控区域分离。
- 电费刷新与详情去除厚重填充底色并保持相邻；详情余额刷新与状态同行，图表高度提升到 224dp，不因数据稀疏缩小图表。
- 洗澡详情余额提前，用水操作在后；缓存、账户、计费与开关水控制器未修改。
- 首轮 Release 构建成功；补顶栏后的最终构建与实机结果待下文补充。首次最终构建命令误带无效参数，已改用正确测试过滤参数，不作为源码编译失败。


fork 自 NexioSchedule（AGPL-3.0），只套外观层，业务换成清单。工程由三个模块组成：
`:androidApp`、`:ui-shared`、`:core`（settings 里已摘掉 desktopApp；iosApp/harmonyApp
本来就不在 settings 里）。softglass 是 composite build，工程在 `~/workspace/softglass/`
（settings 里以相对路径 `../softglass` 引用，两边仓库都改成了本地 maven shim）。

## 构建命令（本机唯一可用配方）

```bash
cd ~/workspace/qingdan-nexio
LANG=C.UTF-8 LC_ALL=C.UTF-8 \
JAVA_HOME=~/workspace/jdk-21 \
ANDROID_HOME=~/workspace/android-sdk \
GRADLE_USER_HOME=/home/hatch/.gradle \
JAVA_TOOL_OPTIONS="-Djava.net.preferIPv4Stack=true" \
~/workspace/gradle-9.5.1/bin/gradle :androidApp:assembleRelease \
  --no-daemon --max-workers=2 --console=plain
```

- 不要用 gradlew（wrapper 的 JVM 下载走不通代理）。
- `LANG=C.UTF-8` 必须有：否则 Kotlin 编译 worker 的 jnu 编码是 ASCII，
  模块名里的中文（Nexio课程表_core.kotlin_module）会报 InvalidPathException。
- 构建前确认 maven shim 在跑：`curl http://127.0.0.1:18082/central/` 应返回 200；
  没在跑就 `cd ~/workspace/maven-shim && (nohup python3 shim.py >> shim.log 2>&1 &)`。
  shim 会被运行时重启杀掉，属正常现象，重启即可。
- release 约 14 分钟（R8 慢），debug 约 2 分钟（增量）。

## 本机三大坑（都已根治，别再踩）

1. **代理 MITM + 无 ALPN**：Java 的 HTTPS 全部被掐。解法是 maven shim
   （`~/workspace/maven-shim/shim.py`，127.0.0.1:18082），它用 Python 自己发
   HTTPS 再以明文 HTTP 喂给 Gradle；两个工程的 settings 仓库都指向它。
   shim 是流式转发版（v2），别改回整包缓冲。
2. **processIsolation worker 连不上守护进程**：沙箱掐 IPv4-mapped-IPv6 回环
   （::ffff:127.0.0.1），而 Gradle 会把 JAVA_TOOL_OPTIONS 从 worker 环境里剥掉。
   根治：`~/workspace/jdk-21/bin/java` 与 `~/workspace/jdk-25/bin/java` 已换成
   包装脚本（真二进制改名 `java.real`），启动时强制带
   `-Djava.net.preferIPv4Stack=true`。**不要动这两个包装**；重装 JDK 后要重做。
   （jdk-25 的真二进制曾被误覆盖，已从 Adoptium 重新下载恢复。）
3. **SDK 37 是手工装的**：`platforms/android-37.0`（含手写 package.xml，
   api-level 写 "37.0"）+ `build-tools/37.0.0`，都是 curl 下 zip 解压的，
   sdkmanager 在本机走不通代理。

## 签名

根目录 `keystore.properties` 指向保全密钥
`~/workspace/todo-apk-flutter/qingdan-debug.keystore`（密码/别名 android /
androiddebugkey），androidApp 的构建脚本原生支持这套 keyMaterial 逻辑。
证书 SHA-256 = `7b69bf5522ab09e02dff4920600db11f4cd89a3867d80364490f7f9424a0a0d8`，
与现有清单 v2.0.0 release 起的证书一致。

## 本 fork 的改动清单（相对上游）

- `androidApp/build.gradle.kts`：applicationId = `com.yier.qingdan.nexio`，
  versionCode 1 / versionName 0.1.0（第一步·外观骨架版）。
- `strings.xml`：app_name = 「清单（新版）」。
- `AndroidManifest.xml`：LAUNCHER 入口改到 `.qingdan.QingdanActivity`；
  原 MainActivity 保留声明、摘掉 LAUNCHER（课程表代码全部留着不接线）。
- 新增包 `com.haooz.chedule.qingdan`（androidApp 内）：
  - `QingdanActivity / QingdanShell`：壳。CourseScheduleTheme 原样套用；
    背景层 + 内容层双 layerBackdrop 合成给玻璃采样（原 App 同款做法）；
    玻璃胶囊顶栏（QingdanGlass，材质配方抄 LiquidGlassBottomBar）；
    底栏结构抄 ScheduleBottomBar：液态档 LiquidGlassBottomBar（4 页签）
    + 独立圆钮（我的），其余档 NexioUI BottomBar + action 圆钮。
  - `QingdanPages`：任务（分组+粉彩卡+勾选圆圈）/ 清单（粉彩卡+新建）/
    日历（月历+当天任务）/ 专注（番茄钟，可用）/ 我的（统计+入口）。
  - `TaskEditSheet`：外壳原样套 AddCourseDialog 的 BlurBottomSheet
    （✕/标题/✓ + 分组白卡），字段换成 标题/备注/清单/日期/时间/优先级/
    重复/标签/子任务；日期时间用 M3 选择器。提醒、附件属第 ⑤ 步，本版没放。
  - `QingdanAppearance`：外观页。材质四档/真渐进模糊走 AppMaterialSettings，
    主题模式/莫奈写 app_theme_prefs，触感写 app_preferences——与原设置页
    同一套存储，全应用即时生效；顶部有实时预览（自采样背景层）。
  - `QingdanData`：仓库层，走 SQLDelight（见下）。空库首启播种示例数据
    （收集箱/工作/生活 + #代购 #快递 #京东 + 8 条示例任务），只播一次。
- 数据（core）：新增 `Qingdan.sq`（qd_list / qd_tag / qd_task / qd_task_tag /
  qd_subtask）+ 迁移 `2.sqm`（schema 2→3）+ 基线快照 `databases/2.db`；
  `SqliteStorage.qingdanDatabase(context)` 是新加的公开门面，与课程表共用
  同一个 nexio.db 连接。数据从空白开始，不做旧版 JSON 导入（用户定的）。

## 0.1.1 热修（2026-11-28）：release 启动闪退

- 现象：0.1.0 release 在一加 Ace 5 Pro（Android 15）点开瞬间闪退、主页不可见。
- 根因（静态证据链）：R8（-optimizationpasses 3 + allowaccessmodification）把
  Application.onCreate 同步依赖的存储层改写坏了——`AndroidSqlBackend` 整类被
  水平合并进无关第三方类 `com.xiaomi.xms.wearable.t.f`（dex 中类名消失，debug
  包里则完整存在）；`SqliteStorage` 被改成 abstract+静态成员，`store()` /
  `courseRows()` / `qingdanDatabase()` 被消除；`NexioDatabase` 接口的
  `getQingdanQueries()` / `getScheduleQueries()` 被删。而启动链
  （LegacyStorageMigration → SqliteStorage.markLegacyScanComplete 同步开库）
  正好全程走这层。
- 修复：`androidApp/proguard-rules.pro` 末尾加整体 keep：
  `com.haooz.chedule.**`、`com.haooz.softglass.**`、`com.haooz.nexioui.**`
  （均 `{ *; }`），禁止 R8 对第一方与玻璃/UI 库裁剪/合并。第三方库照常压缩。
  APK 从 4.9 MB 涨到 6.7 MB，属预期。
- 验证：新 release dex 中 AndroidSqlBackend、SqliteStorage 全量 API、
  NexioDatabase 两个 getter 均已回归；证书仍为保全密钥（7b69bf55…）；
  versionCode 2 / versionName 0.1.1。未真机复测（无设备），靠结构证据链确认。

## 0.1.2-debug 判别包（2026-11-28）：0.1.1 实测仍闪退

- 用户实测 0.1.1 仍瞬间闪退——上一轮的 R8 结论没修好，不要再信纯静态推断。
- 全量审计（对着已发货的 0.1.1 APK 本体查，非构建中间产物）：
  - qingdan 新代码包名就是 `com.haooz.chedule.qingdan`（在 keep 覆盖内）；
    release dex 中 QingdanActivity、QdTask/QdList/QdTag/QdSubtask、QingdanRepo、
    QingdanPagesKt 等类齐全且未改名；usage.txt 里 qingdan 相关只有空
    `<clinit>` 删除与一个合成 lambda 字段，属无害。
  - 二进制 Manifest 正确：Application = NexioApplication，
    QingdanActivity 已声明且 exported。
  - 生成 schema version=3，create 与 migrate(2→3) 均含 qd_* 五表，
    verifyMigrations 开着，生成层无问题。
  → 审计没找到能解释闪退的确切根因，R8 静态面基本排清。
- 模拟器抓 logcat 此路不通：/dev/kvm 不存在、SDK 里没有 emulator 与
  system-images、sdkmanager 走不通代理（SDK 37 都是手工装的）。
- 产物：同代码 debug 构建（无 R8），versionCode 3 / versionName 0.1.2-debug，
  debug 构建类型已接同一保全密钥签名，可覆盖安装。判别逻辑：
  debug 能开 → 问题在 release 打包链（查 shrinkResources / R8 优化行为）；
  debug 也崩 → 代码/启动逻辑或 0.1.0 残留的坏数据库状态——再让用户
  卸载后全新装 debug 包区分：全新装能开 = 0.1.0 首启把 nexio.db 写坏了
  （覆盖安装一直带着坏状态），全新装还崩 = 启动代码本身在该机型上抛异常，
  下一步考虑出原版 Nexio 基线包（com.haooz.chedule）同机对照，
  区分 fork 引入还是上游代码与 ColorOS 的兼容问题。
- 当前 build.gradle.kts 版本停在 3 / 0.1.2-debug，下次出 release 记得改 4 / 0.1.3。

## 0.1.3 修复（2026-11-28）：真根因——nexioui 制品与 softglass 版本错位

- 用户从 0.1.2-debug 包抓到真实堆栈（dropbox）：
  `NoSuchMethodError: SoftGlassStyle.copy-NZbQTLE$default(...)`，
  崩在 `NexioMaterial.chromeGlassStyle(NexioMaterial.kt:99)` ← 顶栏 IconButton
  ← `QingdanShell` 首帧。前两轮的 R8 结论作废（debug 无 R8 同样崩）。
- 版本链查清（逐字比对签名）：
  - JitPack 上的 **nexioui 0.1.1 AAR**（fork 回落到的制品）是按
    **softglass 0.1.3** 编译的（其 POM/module 元数据自带 softglass 0.1.3 依赖）：
    `SoftGlassStyle` 48 个字段，copy 名哈希 `NZbQTLE`。
  - 本机复合构建的 **softglass 源码是 0.1.4**：相对 0.1.3 只多一个字段
    `bodyDensity`（插在 innerColorMix 之后），49 字段 → 构造器多一个 F 参数、
    copy 名哈希变成 `bHWRYIo`。nexioui 按 48 字段签名调用 → 运行期找不到方法秒崩。
  - 错位来源：上游作者的开发拓扑是 softglass + nexioui **双源码复合构建**
    （settings 里两个 includeBuild 都是这个意图）；本 fork 此前只有 softglass
    源码在位（`~/workspace/softglass`），`~/workspace/nexioui` 缺失 → nexioui
    回落到 JitPack 旧制品 0.1.1，与本地 softglass 0.1.4 源码错位一个版本。
  - 反方向（把 softglass 钉回 JitPack 0.1.3 AAR）不可行：ui-shared 源码用到
    0.1.4 独有 API——`GlassMaterialLevelKt.liquidClear(...)`、49 字段的
    `SoftGlassStyle` 构造器与 `copy-bHWRYIo$default`，对着 0.1.3 编不过。
- 修复（恢复上游原法）：从 GitHub 克隆 **NexioUI 源码（tag 0.1.2 = HEAD，
  其版本目录自带 softglass 0.1.4 坐标）** 到 `~/workspace/nexioui`，
  settings 的 includeBuild 自动生效、依赖替换到源码工程，nexioui 与
  softglass 0.1.4 同构建编译，二进制天然对齐。nexioui 源码零改动；
  只把其 settings.gradle.kts 的仓库改成本地 maven shim（与 softglass 的
  settings 同款改法，本机网络环境适配）。构建命令加 `-Pnexioui.ios=false`
  （NexioUI 自带开关，Linux 上跳过 iOS 目标）。
- 验证（全部实测）：
  - debug 与 release 均 BUILD SUCCESSFUL；release dex 中
    `SoftGlassStyle.copy-bHWRYIo$default` 的**定义**与 NexioMaterial 的
    **调用**描述符逐字一致；旧的 `copy-NZbQTLE` 在包内已不存在。
  - 全量交叉核对：nexioui + ui-shared 对 softglass 的 79 处成员引用，
    77 处在 softglass 内直接有定义，另 2 处经 androidx 继承解析
    （`GlassEffectScope.toPx-0680j_4` ← `androidx.compose.ui.unit.Density`；
    `ContinuousRoundedRectangle.createOutline-Pq9zytI` ←
    `androidx.compose.foundation.shape.CornerBasedShape`），无悬空引用。
  - versionCode 4 / versionName 0.1.3，包名 com.yier.qingdan.nexio，
    证书仍为保全密钥（7b69bf55…）。未真机复测，等用户装机确认。

## 0.1.4 修复（2026-11-28）：底栏超宽 + 清单页闪退 + 编辑弹窗重排

### ① 底部导航栏超出屏幕（根因）
- 现象：用户真机截图——胶囊几乎占满屏宽，右侧独立圆形「我的」按钮一半滑出右边缘。
- 根因：原 Nexio 的 ScheduleBottomBar 是 **2 个页签**设计的：每格占屏比 0.21，
  胶囊 = 0.21×2 = 42% 屏宽，再加 间隔 10dp + 圆钮 56dp 绰绰有余。
  清单壳照抄公式换成 **4 个页签**：胶囊 = 0.21×4 = **84% 屏宽**，公式里根本没给
  间隔和圆钮留位置——以 360dp 屏宽算：胶囊 302.4 + 间隔 10 + 圆钮 56 = 368.4dp > 360dp，
  居中偏移 nodeLeft 变负，圆钮右半被推出屏幕。nexioui BottomBar 默认
  tabWidthFraction 同为 0.21，非液态档同病（其内部 startX 有 coerceAtLeast(0)，
  溢出量全压到右侧圆钮上）。
- 修复（QingdanShell.kt QingdanBottomBar，两档同改）：先给整条底栏扣左右 16dp 边距，
  胶囊宽度改为「可用宽 − 间隔 10dp − 圆钮 56dp」、吃掉剩余宽度，圆钮紧随其后，
  不再用占屏比反推。非液态档把 tabWidthFraction 按同一公式反算后传给 BottomBar。
  量算（1080px / density 3 → 360dp 屏宽）：可用 328dp = 胶囊 262 + 间隔 10 + 圆钮 56，
  含边距总宽 360dp = 1080px，不超屏；每格约 65.5dp。

### ② 清单页闪退（真实堆栈坐实）
- 堆栈（用户 dropbox 日志 crashlog2，v0.1.3，2026-11-28 14:40:29，进程运行 35 秒切页后崩）：
  `java.lang.ClassCastException: androidx.compose.material3.OutlinedTextFieldDefaults$$ExternalSyntheticLambda0 cannot be cast to androidx.compose.foundation.style.Style$Companion`，
  触发点 foundation 的 StyleInnerNode.onAttach / StyleOuterNode.resolveStyleAndInvalidate，
  经 LazyLayout 子组合测量触发。
- 根因：清单页 LazyColumn 里新建清单表单用的 material3 `OutlinedTextField`
  （material3 1.5.0-alpha19 alpha 版）与当前 foundation 运行时的 Style 系统类型不兼容，
  首次组合即崩。与 softglass/nexioui 无关（全 dex 44,017 处引用核对无悬空，已排除）。
- 修复：清单业务代码（com.haooz.chedule.qingdan 包）内**移除全部 material3
  OutlinedTextField/TextField**（仅此一处，QingdanPages.kt 新建清单表单），换成与编辑
  弹窗一致的自绘 BasicTextField 输入框（圆角边框盒 + decorationBox 占位文字）。
  日期/时间选择器（DatePicker/TimePicker）不走 TextField 路径，未动。

### ③ 任务编辑弹窗按滴答清单重排（TaskEditSheet.kt）
- 高度两档：BlurBottomSheet 本就有 detent 状态机（把手拖动，CONTENT↔EXPANDED 弹簧
  吸附，内容经 LocalBlurBottomSheetContentExpanded 感知展开态）。此前内容是自然高度
  的滚动 Column，收起高度≈内容全高，没有「半屏」档。本版内容侧未展开时高度定为
  约 56% 屏高（LocalWindowInfo 容器高×0.56）= 默认半屏；展开时 fillMaxHeight = 全屏；
  上滑展开、下滑回半屏、继续下滑关闭，均为库自带行为。
- 结构（自上而下）：固定区 ①清单行（色点+清单名+▾，点击展开筹片切换；右侧显示
  优先级文案）②日期行（勾选圆 + 主题色日期文案「下周日，12月6日」式相对格式，
  点整行打开日期选择，带时间显示与清除）；滚动区 ③20sp 大号标题 → ④备注
  （minHeight 110dp，占滚动区主要面积）→ 时间/重复收成「小标签+筹片」紧凑行，
  标签/子任务默认收起（有内容时展开）；底部固定图标工具栏：日期图标、优先级色点
  胶囊（点击循环 无→低→中→高）、# 标签开关、子任务开关。筹片高度 32→28dp、
  行距整体收紧，一屏可见字段明显变多。附件入口属第 ⑤ 步，未在本版放。

- versionCode 5 / versionName 0.1.4，证书仍为保全密钥（7b69bf55…）。

## 0.1.5（2026-11-28）：动画设置 + 切页动画 + 分级/预测性返回 + 底栏滑块残留 + 新图标

### ① 动画设置组（外观页新增「动画」卡）
- 新文件 `qingdan/QingdanAnimSettings.kt`：沿用 AppMaterialSettings 的机制
  （AppStorage `app_preferences` + Compose mutableStateOf），存
  `qingdan_page_anim_style` / `qingdan_page_anim_speed`，NexioApplication 启动 load。
- 样式四档：无 / 淡入淡出（默认）/ 横向滑动（按页签序号定方向，外观页记为 5 号键）/
  缩放淡入（0.92 起）；速度三档：快 150ms / 标准 300ms / 慢 480ms。
- 外观页「动画」卡两行 OptionChips（与材质/主题行同款），改完当帧生效。

### ② 切页与进出动画
- QingdanShell 内容层 `when` 硬切改为 `AnimatedContent(targetState = pageKey)`，
  transitionSpec 读 QingdanAnimSettings；顶栏/底栏改 AnimatedVisibility 淡入淡出
  （200ms）配合外观页进出。玻璃采样层结构未动（背景层/内容层 layerBackdrop 照旧，
  动画只作用于内容组合，无新增全屏模糊）。编辑弹窗动画是 BlurBottomSheet 自带的，未动。

### ③ 分级返回 + 预测性返回
- 撤掉原 androidx `BackHandler`，统一走 nexioui navigationevent 通道
  （`rememberNavigationBack`，与弹窗同一套机制）。优先级（注册越晚越高）：
  编辑弹窗（BlurBottomSheet 自带 handler + backProgress 跟随，本轮未改它）→
  外观页（`PredictiveBackAnimation` 驱动 Animatable：手势时页面 translateX/alpha/scale
  跟随滑出预览，取消回弹 220ms，完成才真正关闭）→ 清单过滤（tab=0 且 listFilter≠null
  先清过滤）→ tab≠0 回任务页 → 根状态不拦截、放行系统退出。
- Manifest：application 级原已有 `enableOnBackInvokedCallback=true`，
  本轮给 QingdanActivity 也显式加上。

### ④ 底栏滑块残留（tab=4「我的」）
- 根因：壳层 `selectedTab.coerceAtMost(3)` 把「我的」硬映射成「专注」。
- 液态档：`LiquidGlassBottomBar` 新增参数 `showSlider`（默认 true，上游课表行为不变），
  false 时滑块 animateFloatAsState 淡出且不挂手势修饰符；内部选中索引仍停在 3（隐藏中），
  切回页签时滑块从原位动画过去。壳层给独立圆钮加选中态：iconTint=primary +
  containerColor=primary 22%。
- 非液态档：nexioui `BottomBar` 新增参数 `selectorVisible`（走 capsuleSliderPill 既有的
  visibility 通道淡出）与 `actionIconTint`（「我的」选中时传 primary）。⚠ nexioui 源码
  自本轮起不再是零改动：仅新增这两个带默认值的可选参数，默认值保持上游行为，
  双源码复合构建的版本对齐不受影响（0.1.3 的教训在于版本错位，与本次同构建内改源码无关）。
- 壳层两档都以 `mineSelected = selectedTab == 4` 驱动。

### ⑤ 新启动图标（用户选定的水彩 Q 版初音图）
- 源图 `icon-options/media-generation-…9137.webp`（1600²，四角纯白、纸面薄荷绿水彩）。
  处理：采样纸面环带非白像素得底色 #C1E4CF；垫底用原图强模糊版盖住四角白色（水彩色
  自然延伸，无白角）；legacy PNG 五档 48/72/96/144/192（`mipmap-*/ic_qingdan.png`）；
  adaptive 前景 108dp 画布、内容缩到 72% 居中（`ic_qingdan_fg.png` 五档），
  `mipmap-anydpi-v26/ic_qingdan.xml` / `ic_qingdan_round.xml` 背景用 @color/ic_qingdan_bg。
- 只给 QingdanActivity 指定 `android:icon/roundIcon`；application 图标仍是课程表旧图——
  原 MainActivity 在本 fork 已摘 LAUNCHER、用户进不去，不受影响，桌面图标走 Activity 级。
- aapt2 已验：launchable-activity icon 与 application icon 是两个不同资源，
  mipmap/ic_qingdan{,_fg,_round} 与 color/ic_qingdan_bg 都在包内。

### 暂停项的预埋（本轮按用户指示只保留不接线，等调研排期后再做）
- 数据层：qd_task 已加 `pinned` 列（Qingdan.sq 末列 + `3.sqm` ALTER ADD COLUMN +
  按注释流程先生成的 `databases/3.db` 基线，schema 3→4，verifyMigrations 已随构建通过；
  老数据 pinned 默认 0，无损）。insertTask 已带 pinned 参数；Repo 已有
  setTaskPinned / moveTaskToList / setTaskDueDate / reorderTasks 四个方法与
  QdTask.pinned/sortOrder 字段。sort_order 列与 selectAllTasks 的排序口径是既有的，未动。
  **任务页 UI 未接**：没有滑动行、没有置顶入口，现有行为与 0.1.4 完全一致。
- 滑动自定义：`qingdan/QingdanSwipeSettings.kt` 已就绪（动作池 5 个、右≤2/左≤3、
  两侧互斥、默认滴答映射、app_preferences 持久化、Application 已 load），
  但外观页没有它的设置组、任务页没有消费它——纯闲置代码，零行为影响。
- 日期面板细化：未动工，编辑弹窗与其它入口仍用原 material3 DatePickerDialog。

- versionCode 6 / versionName 0.1.5，证书仍为保全密钥（7b69bf55…），
  debug + release 均 BUILD SUCCESSFUL。未真机复测，等用户实测。

## 第一步未做（后续步骤）

习惯打卡、倒数纪念日、看板、时间线、四象限、附件、提醒（含持续/艾宾浩斯）、
搜索、标签管理页（增删标签目前只能在数据层）、重复任务的实例展开
（repeat_rule 先存规则）。课程表自带功能（教务导入/排班/WebDAV/小部件/
超级岛）按用户要求留在代码里不接线，不要删。

## v0.1.6（第一批：滑动/拖动/日期面板）

- versionCode 7 / versionName 0.1.6，产物
  `~/workspace/your_files/todo-apk/qingdan-nexio-step1-0.1.6.apk`，
  7,147,756 B，sha256 `ba033979885784b2676115f7073a001d43d4a617147596104d2cf71ea6664981`，
  证书仍为保全密钥（7b69bf55…，apksigner 已验），可覆盖安装 0.1.5。
  debug + release 均 BUILD SUCCESSFUL。**未真机测试。**
- 0. 编辑弹窗关预测性返回：nexioui `BlurBottomSheet`/`BlurBottomSheetContent` 新增
  `predictiveBackEnabled: Boolean = true` 参数（默认保持上游行为）；false 时跳过
  backProgress 收集，跟手位移/变暗消失，按返回走 onBackCompleted → 正常 320ms
  收起动画。`TaskEditSheet` 及本版新增的两个弹窗（移动清单/日期面板）传 false；
  外观页预测性返回未动。
- 1. 任务行左右滑：新文件 `qingdan/QingdanSwipeRow.kt`，全手写手势（未用
  material3 SwipeToDismissBox）。单个 `awaitEachGesture` 状态机三路判定：
  长按超时前横移过 slop 且横向占优→滑动；纵向占优→不消费、列表照常滚动；
  按住到长按超时→拖动排序。锚点 {−左露宽, 0, +右露宽}，露宽=(16+n×54)dp，
  过阈值/fling(|vx|>900) 吸附，220ms tween。动作钮 46dp 圆钮，仅 |offset|>1px
  时才组合。颜色/图标：完成绿 0xFF3E9B4F(Ok)、置顶橙 0xFFF76B15(Pin/Unpin)、
  设置日期橙(Months)、移动蓝 0xFF3482FF(MoveFile)、删除红 0xFFE5484D(Delete)。
  同时只开一行由 TasksPage 的 openSwipeId 托管，列表滚动/点别行自动收起。
  删除有 4 秒撤销条（Repo 新增 restoreTask）。移动走 BlurBottomSheet 选单。
  排序口径：组内 pinned 最前 → sort_order → 原顺序（稳定排序）。
  ⚠️ 坑：CMP 下 `awaitEachGesture`/`awaitFirstDown` 在
  `androidx.compose.foundation.gestures` 包（不在 ui.input.pointer）；
  `changedToUpOrCanceled` 本工程版本不存在，抬手判定用 `!change.pressed`
  （与 ui-shared 底栏同款写法）；`withTimeoutOrNull` 需显式 import
  kotlinx.coroutines。初版按 AndroidX 包名写曾整文件编译失败。
- 2. 滑动自定义接线：外观页新增「滑动操作」设置卡（右滑≤2/左滑≤3 的
  FlowRow 多选筹片，读写 QingdanSwipeSettings，两侧互斥由设置对象保证），
  任务行直接消费，改完即时生效不用重启。
- 3. 长按拖动排序：TasksPage 托管拖动态，每次拖动事件至多交换一位（按
  LazyListState.layoutInfo 可见项中心 + 10dp 间距补偿计算）；拖动中关列表
  滚动，被拖行 graphicsLayer 平移+scale 1.02+alpha 0.96+zIndex 1，兄弟项
  animateItem()；松手 repo.reorderTasks 落库组内 sort_order。进入拖动与
  吸附打开均有 LongPress 触感。
- 4. 日期面板：新文件 `qingdan/QingdanDatePanel.kt`，替换编辑弹窗原
  material3 DatePicker/TimePicker 对话框（时间选择仍用 M3 TimePicker 于
  AlertDialog 内，与旧编辑器同组件、无新增风险）。BlurBottomSheet 顶栏
  ✕/✓ +「日期」「时间段」两页签；月历周一起始、上下月箭头；每格小字：
  农历（android.icu.util.ChineseCalendar）> 农历节日（春节/元宵/端午/七夕/
  中秋/重阳/除夕，除夕按次日为正月初一判定，主题色）> 节气（21 世纪公式
  day=floor(Y×0.2422+C)−floor(Y/4)，C 表硬编码，个别年份可能差一天）>
  公历节日 > 初一显示农历月名 > 农历日名。今天与选中日区分（选中=主题色
  实心圆）。下方一卡三行：时间（可单独 ✕）、提醒（无/准时/5分/15分/30分/
  1小时/1天，可 ✕）、重复（接现有 repeatRule）。底部红色「清除」清
  日期+时间+提醒（重复保留）。
  - **「时间段」页签只是 UI 占位**：开始/结束两行 + 明示文案，数据模型仍是
    单个 due 字段，确认时按「日期」页签的值落库，未接数据。
  - 提醒偏移已加列存 DB：qd_task 新增 `reminder_offset INTEGER`（NULL 无 /
    0 准时 / 5·15·30·60·1440 分钟），`4.sqm` 迁移 schema 4→5（先生成
    `databases/4.db` 基线，verifyMigrations 随构建通过），QdTask/
    insertTask/updateTask/setTaskSchedule 全链路已带。**但通知触发未实现**
    （属第⑤步提醒），目前只是存数据、编辑行有文案提示，不会真响。

## v0.1.7（2026-11-28）：真机反馈四修（滑动显现/拖动跟手/日期页签/弹窗退出动画）

- versionCode 8 / versionName 0.1.7，产物
  `~/workspace/your_files/todo-apk/qingdan-nexio-step1-0.1.7.apk`，
  7,147,752 B，sha256 `9ae3f643a77e6c7cb30a7ad90a88938e83ddf2e5dd37b792331262609a114d91`，
  证书仍为保全密钥（7b69bf55…，apksigner 已验），可覆盖安装 0.1.6。
  debug + release 均 BUILD SUCCESSFUL。**未真机测试，四项均为手感/动画类
  修复，尤其需要用户真机复测。**
- 1. 日期面板页签（QingdanDatePanel）：「日期/时间段」内容改 AnimatedContent
  过渡（淡入淡出 220/160ms + 1/6 幅宽横向滑动，方向随页签序）；两页等高——
  「日期」页内容用 onSizeChanged 实测高度记下，「时间段」页根 Column 强制
  同高，切换不再忽高忽低。时间段仍是 UI 占位、未接数据（同 0.1.6 口径）。
- 2. 长按拖动排序跟手（QingdanSwipeRow 新 TaskReorderSession + QingdanPages）：
  废弃旧「拖动中逐步换位」机制（每事件至多交换一位、dragTranslation 经
  TasksPage 组合状态逐事件重组全页、位移补偿与坐标系换算双重扣减——三者都是
  滞后来源）。新机制：拖动全程数据顺序不变，被拖行布局固定，视觉位移 =
  手指总位移、只经 graphicsLayer 绘制期读取（visualDy），零重组；目标位由
  视觉中心越过兄弟行布局中心算出（targetIndex），兄弟行用各自 Animatable
  （160ms）动画让位一个身位；松手才 removeAt/add 改序并 reorderTasks 落库。
  与点击/竖滚/左右滑仍是同一个 awaitEachGesture 状态机互斥，未动。
- 3. 左右滑显现时机与抖动（QingdanSwipeRow）：①前景卡面是半透明粉彩
  （alpha 0.16），旧版按钮在卡下直接透出——前景 Box 加 continuousSurface
  （20dp 同形）垫一层不透明页面底色（取壳层背景渐变中段色，亮 #EFF0EE /
  暗 #131318），内容层完全不透明，按钮只随行平移被揭开；②动作层改常驻
  组合，显现只由 graphicsLayer 的 alpha/scale 驱动，位移过 10dp 阈值才开始
  显现（revealProgress 只跟位移走）；③消除抖动：旧版位移每帧重组整行
  （offset 在组合期被读 + 按钮按 >1px 增删组合）使文字反复重测重排——新版
  位移只在 offset 布局期 lambda 与 graphicsLayer 绘制期读取，拖动全程不
  重组；snapTo 每次先取消上一笔 Job，防指针事件积压回放。
- 4. 弹窗退出动画（用户澄清：不要跟手预测，但按返回要平滑动画退出）：
  根因不在 nexioui——BlurBottomSheet 本有 320ms 退出动画（show=false 时
  animationProgress 动画到 0 才摘 DialogLayout），但三个调用方都写了
  `if (!show) return`（TaskEditSheet / QingdanDateSheet / MoveToListSheet），
  dismiss 后整个 Composable 立即卸载，动画没机会跑，0.1.6 关预测返回后
  就表现为「直接消失」。修法（nexioui 零改动）：三个弹窗都改「保活卸载」——
  mounted 状态 + LaunchedEffect(show)：关闭后 delay(360ms) 才真正 return；
  期间照常以 show=false 组合，库内收起动画（320ms tween）完整播放。
  TaskEditSheet / QingdanDateSheet 的字段状态 key 从 (task?.id, show) 改为
  (task?.id, session)（session 每次打开 +1），保证退出期间字段不重置、
  下次打开仍全新初始化；MoveToListSheet 用 lastTask 快照撑住退出画面
  （关闭时 task 已被置空）。predictiveBackEnabled=false 不变：返回只触发
  onBackCompleted → onDismiss，不收集手势进度；分级返回优先级
  （弹窗 handler enabled=show，注册最晚）未动，无回归。

## v0.1.8（2026-11-28）：抖动真因重写（手势坐标系污染）+ 浮层拖拽 + 真全面屏

- versionCode 9 / versionName 0.1.8，产物
  `~/workspace/your_files/todo-apk/qingdan-nexio-step1-0.1.8.apk`，
  7,147,756 B，sha256 `85d1bc71fdf76041636a904684217b785e83ee3a468d744fc5c959c938916510`，
  证书仍为保全密钥（7b69bf55…，apksigner 已验），可覆盖安装 0.1.7。
  debug + release 均 BUILD SUCCESSFUL。**未真机测试，三项都是手感/全屏类
  修复，尤其需要用户真机复测。**
- ⚠ 过程事故：第一次 release 构建被运行时 SIGTERM 杀掉，管道里 grep 的
  退出码把失败掩盖成 exit 0，拷出一只与 0.1.7 逐字相同的假包（已删除）；
  服务重启又杀掉 maven shim（已按本文档配方重启）。重跑后以日志文件 +
  gradle 真实退出码（0）+ aapt2 versionCode=9 三重确认才是真包。教训：
  验包必须看 versionCode，不能只看 BUILD SUCCESSFUL 字样。

### ①② 抖动根因认定（逐条，带代码位置）
- **主因：手势坐标系被行自身的位移污染（负反馈环）。** 0.1.7 的
  QingdanSwipeRow 前景链是 `.offset{…}.graphicsLayer{…}.continuousSurface(…)
  .pointerInput(…)`——offset 布局偏移与 graphicsLayer 平移都位于
  pointerInput 的**外侧**。Compose 把指针事件换算到 pointerInput 所在
  节点的局部坐标系，该坐标系包含外侧元素的当前变换；而手势里用的是
  「总位移 = change.position − down.position」并把行驱动到该位移 →
  测得位移 = 手指真实位移 − 行已被驱动的位移。拖动排序（graphicsLayer
  translationY = visualDy）解出 visualDy ≈ 真实位移/2 → **不跟手**；
  逐帧变换变化又让测值来回跳 → **抖动**。左右滑（offset 驱动）同链同病，
  只是用户先注意到抖动。此认定来自修饰符链结构 + 反馈方程 + 两手势同病
  的症状吻合，可信度高，但**未在真机上加探针实测**，属推断性结论。
- 次因（滑动）：0.1.7 的 onSwipeDrag 每事件 `snapJob?.cancel()` +
  `scope.launch { snapTo }`——主线程忙时未及执行的 snap 被直接丢弃，
  位置跳变；settle/开合时 openSwipeId 回写又触发 TasksPage 整页重组
  （sections 的 filter/sort 重建 + 全部行重组），与丢位叠加。
- 次因（拖动）：0.1.7 的 dragReorder 每事件写 targetIndex（组合状态），
  TasksPage 整页重组 + 兄弟行各自 Animatable(160ms) 反复改目标追赶，
  形成上下振荡；被拖行虽走 graphicsLayer 绘制期，但帧管线被整页重组
  占满，跟手延迟雪上加霜。

### ①② 新实现机制（QingdanSwipeRow.kt 整文件重写 + TasksPage）
- **手势节点坐标恒定**：带 pointerInput 的 Box 链上只有 fillMaxWidth，
  没有任何动态变换，位置/尺寸全程静止 → change.position 永远在同一
  坐标系，总位移测量精确。动态位移全部移到手势节点的**内层** Box
  （pointerInput 下游）：滑动平移走 offset（布局期读 Animatable）、
  兄弟行让位走 graphicsLayer（绘制期读），不回污染坐标系。
- 滑动落位：手势不能在 PointerInputScope（受限挂起作用域）里直接调
  snapTo，改 Conflated Channel——手势只 trySend 最新目标位（旧值未消费
  直接被覆盖，不排队不回放），组合层 LaunchedEffect 单协程顺序 snapTo，
  最终位必达、snapTo 不互相取消。Animatable.updateBounds 预先夹紧两侧
  露宽。动作层改静态绘制（去掉 alpha/scale 显现驱动），尺寸恒定，
  显现只靠内容层平移揭开。方向判定仍在第一阶段一次性得出、不翻转。
- 拖动排序改**浮层路线**：长按拾起后被拖行在列表原位只留等高空槽
  （Spacer 高 = layoutInfo 实测 itemHeightPx，布局全程静止 →
  layoutInfo 读数恒定、行本地 Y 坐标可信）；真身由 TasksPage 根 Box 的
  页面级浮层绘制：offset 布局期读 session.pointerYPx（手指绝对 Y =
  空槽 info.offset + 行本地 Y），位移 = pointerYPx − grabOffsetYPx，
  **不经任何动画/弹簧中转**，1:1 跟随。目标位仍按指针越过兄弟行布局
  中心算（基线静止，无追赶）；兄弟行 Animatable 让位保留，但目标变化
  只来自 targetIndex 的低频翻转。松手才 removeAt/add 改序 +
  reorderTasks 落库，口径不变。互斥仍是同一 awaitEachGesture 状态机；
  material3 SwipeToDismissBox 未用。
- 已知局限（如实）：拖动中列表不自动滚动（与 0.1.6/0.1.7 相同），
  拖到可视区边缘不能把列表带下去；目标位只能落在当前可见项范围内。

### ③ 真全面屏 edge-to-edge（QingdanShell / QingdanPages / QingdanAppearance）
- 根因：QingdanActivity 早已调 enableEdgeToEdge()，但 QingdanShell 根
  Box 把 `.windowInsetsPadding(statusBars).windowInsetsPadding
  (navigationBars)` 加在**整个根容器**上——背景渐变、内容层、顶栏、
  底栏全被推离系统栏，状态栏后露的是窗口底色，故「一片空白」。
- 改法：根 Box 改回 fillMaxSize 无 insets，背景层/内容层全屏绘制，
  玻璃采样（backgroundBackdrop + contentBackdrop 合成）随之覆盖状态栏
  区域；insets 分发到避让点——顶栏 AnimatedVisibility 容器吃
  WindowInsets.statusBars（胶囊落在状态栏图标之下、标题/按钮不被压）、
  底栏容器吃 WindowInsets.navigationBars（0.1.4 底栏宽度公式在
  QingdanBottomBar 内部按可用宽计算，外层吃 insets 不影响它）；
  各页列表改用 pageContentPadding()（基础留白 PAGE_TOP/BOTTOM_PADDING
  + 运行时实测的 statusBars/navigationBars 高度），外观页与专注页、
  删除撤销条同样补回。列表本体仍全屏，滚动时内容可滑到状态栏之下。

## v0.1.9（2026-11-28）：拖动抓握点跳（A）+ 目标行「被滑开」（B）+ 触控自查（C）

- versionCode 10 / versionName 0.1.9，产物
  `~/workspace/your_files/todo-apk/qingdan-nexio-step1-0.1.9.apk`，
  7,147,756 B，sha256 `7c833665e029ed6203549ce37affd92977ca768bb02607a902e524c3d4ba8948`，
  证书仍为保全密钥（7b69bf55…，apksigner 已验），可覆盖安装 0.1.8。
  debug + release 均 BUILD SUCCESSFUL（release 以日志 + gradle 退出码 0 +
  aapt2 versionCode=10 三重确认，吸取 0.1.8 假包教训）。**未真机测试，
  手感类修复需用户复测。** 左右滑的实现机制按用户反馈（0.1.8 已修好）未动。

### A 抓握点/坐标系（用户澄清：「触控问题」就是 A 本身，无第三类 bug）
- 症状：拖任务 1 时被拖行向上偏移很大的距离、突然飘到最上面，离手指很远。
- 根因（代码位置）：0.1.8 的 QingdanPages.startReorder 把
  `pointerYPx = info.offset + grabOffsetY` 当作页面坐标喂浮层，而
  `LazyListItemInfo.offset` 是**列表内容坐标**（原点在内容区起点，
  viewportStartOffset = −顶部 contentPadding；换算到视口/页面坐标须加回
  顶部 padding）。浮层 offset 又是 TasksPage 根 Box 的页面坐标——两者差了
  整个顶部 contentPadding（pageContentPadding top = PAGE_TOP_PADDING 84dp
  + 状态栏高 ≈ 110dp），拾起瞬间浮层就画在比原行高约 110dp 处 →「飘到
  最上面」。次级问题：dragReorder 同样用 info.offset + 行本地 Y 拼指针位，
  混坐标的口径贯穿拾起与移动全程。
- 修法（全程只用一套根坐标，QingdanSwipeRow + QingdanPages）：
  - 手势节点挂 onGloballyPositioned 回填 LayoutCoordinates 到 handler；
    拖动分支用 `coords.localToRoot(change.position)` 上报**指针根 Y**，
    抓握偏移 = down 点根 Y − 节点根 Y（指针在行内的相对 Y，经根坐标之差
    算出，对祖先变换免疫）。拾起瞬间浮层顶（根）= 指针根 Y − 抓握偏移
    = 行顶根 Y，与原行严丝合缝，偏移为零，之后 1:1 贴抓握点走。
  - TasksPage 根 Box 挂 onGloballyPositioned 记 pageRootYPx；浮层 offset
    = pointerRootYPx − grabOffsetYPx − pageRootYPx。
  - layoutInfo 只保留给目标位计算，且拾起时用被拖行自身标定换算常数
    `layoutOriginRootYPx = 行顶根 Y − info.offset`，各行中心
    = 常数 + info.offset + info.size/2 与指针根 Y 同空间比较——不再假设
    两套坐标原点重合，常数把 padding/壳层偏移全部吸收。
  - 会话字段随之改名：pointerYPx → pointerRootYPx，删 itemTopPx，
    新增 layoutOriginRootYPx；onDragStart 签名改 (pointerRootY, grabOffsetY)。

### B 目标行「被判定为左右滑」（左右两排钮全露）
- 症状：拖任务 1 往下压到任务 2 的位置，任务 2 没被挤开，反而左右两排
  动作钮（左 2 右 3）全部露出来，像被滑开了一样。
- 根因（代码位置）：与滑动状态机无关——拖动中的那根手指自始至终被任务 1
  的手势节点独占，任务 2 的状态机根本收不到它。真因在 QingdanSwipeRow
  的让位平移：0.1.8 的 siblingAnim translationY 只加在**内容层**（手势
  节点内的视觉 Box）上，而两排动作钮是外层 Box 里**静态绘制**的另一层，
  没跟着平移。任务 2 被让位动画把卡片移走后，留在原地的动作钮层整层
  裸露（左右同时可见正是「卡片移开、钮层不动」的特征，与单向滑动只露
  一侧不同）。
- 修法：①两排动作钮的 Row 各加同一条 `graphicsLayer { translationY =
  siblingAnim.value }`，与卡片同步移动、始终被卡片盖住；②总闸：会话
  激活期间（reorderSession.active 且本行不是被拖行）SwipeTaskRow 收到
  dragGateClosed，手势入口（detectTaskRowGestures 开头）直接在 Initial
  pass 吞掉该手指全部事件——不进状态机、也不放行子节点 clickable；
  ③浮层自身挂 pointerInput 在 Initial pass 吞掉落在其上的全部事件，
  防第二根手指穿透到下面行；④让位判定仍只由会话按指针根 Y 与各行布局
  中心计算（见 A），不依赖目标行自身手势。

### C 触控自查（用户已澄清无独立第三类问题，以下为顺带排查结论）
- 点按开编辑：状态机第一阶段对轻点不消费任何事件（phase=3 直接返回），
  Card 的 clickable 独立成行，灵敏可靠，未发现问题，未改。
- 滑动打开时点按：TasksPage 的 onClick/onToggleDone 先判 openSwipeId，
  任意行打开时点任何行（含别行）先收起、不进编辑/不切换完成，未发现
  误触，未改。长按阈值与竖滚/点击的互斥沿用 0.1.6 的单状态机一次性
  判定（横向占优→滑、纵向占优→让列表滚、超时→拖），0.1.8 真机已验
  滑动无误触，本轮未动判定逻辑。
- 新发现并已修：拖动/滑动分支原先在指针被系统取消或节点被移除时
  （awaitPointerEvent 抛 CancellationException）不会走 onDragEnd/
  onSwipeEnd——会话残留会让列表一直禁滚、gesturing 残留会让行再也
  收不起。本轮两分支都加 try/finally：拖动 finally 必调 onDragEnd，
  滑动异常时以零速度 onSwipeEnd 落位。
- 拖动结束后紧接着的点击：拖动指针抬起时被拖行内容仍是空槽（无
  clickable）、浮层 TaskRow 的 onClick 是空实现，不会误开编辑；下一次
  点按走全新 awaitEachGesture，未发现被吞/误判，未改。

## v0.1.10（2026-11-28）：提交重放 + 空槽黑块 + 拖动全链路审计

- versionCode 11 / versionName 0.1.10，产物
  `~/workspace/your_files/todo-apk/qingdan-nexio-step1-0.1.10.apk`，
  7,147,748 B，sha256 `09ae5b7438263868d7b45ba3c6580ed4a046767ea784e57c1064680876f9c826`，
  证书仍为保全密钥（7b69bf55…，apksigner 已验，aapt2 versionCode=11 已核），
  可覆盖安装 0.1.9。debug + release 均 BUILD SUCCESSFUL（release 10m52s）。
  **未真机测试，手感类修复需用户复测。** 左右滑与拖动主体机制（0.1.8/0.1.9
  真机已验的部分）未动。

### 原定两项

1. **松手后顺序动画重放**（QingdanData.reorderTasks / TasksPage.endReorder /
   QingdanSwipeRow 让位效应）
   - 根因：提交跨两个时间点。手势侧 `session.reset()` 先落一帧——浮层撤除、
     兄弟行 siblingDisplacement 归 0 走 tween(160) 动画归位、被拖行变回真卡
     回到原位；Repo 的新顺序却要等 `io{}` 写库 + `refresh()` 回主线程才进
     组合（reorderTasks 原先纯异步），到货那帧各行布局位置变化又触发
     `Modifier.animateItem()` 把交换滑一遍。两段动画接力 = 用户看到的
     「松手后又重放一遍」。
   - 修法（三处合到同一帧）：①Repo.reorderTasks 先**同步乐观更新** `_tasks`
     的 sortOrder（按新序 index 重写），再异步落库——新顺序与 reset 落进同一
     快照批次；refresh 回来的数据与乐观值一致，无二次变化。②TasksPage 提交
     帧置 `suppressSettleAnim`：该帧所有行摘掉 animateItem（改序帧布局直达
     最终位），两帧后自动恢复（恢复时位置已定、不补播）。③兄弟行收到
     `siblingSnap` 标记，该帧让位位移 `snapTo(0)` 瞬时清零——新布局位置 =
     旧布局 + 让位位移，与清零后视觉位置严丝合缝；取消拖动（target==start）
     不置标记，仍走 tween 平滑归位。
2. **上拖时第二个位置的黑色遮罩**（QingdanSwipeRow 占位视觉层 / TasksPage 浮层）
   - 黑块真身：占位空槽的视觉层 Box 照常画 `continuousSurface(pageBase,
     20.dp)`——clip + 不透明填充，`pageBase` 深色模式 = `0xFF131318`（近黑，
     QingdanSwipeRow.kt 的 pageBase）。被挤位的任务 1 靠 graphicsLayer
     translationY 平移进任务 2 的槽位，而占位行在 LazyColumn 里的绘制顺序
     在它之后，整块不透明填充正好盖住任务 1 的卡片 → 一层「黑色遮罩」；
     松手后占位变回真卡，遮罩消失（并叠加问题 1 的重放）。
   - 次要同类项：浮层 graphicsLayer 的 `shadowElevation = 12dp` 未给 shape，
     按默认矩形轮廓投影，在卡片四周多出一圈矩形暗影、压暗底下兄弟行。
   - 修法：占位状态视觉层**不铺任何底色**（只留等高 Spacer、完全透明，
     透出页面背景），且占位时**不画两排动作钮**（否则透明后被拖行自己的钮
     会在空槽里裸露）；浮层去掉 shadowElevation，只画卡片本体
     （continuousSurface + TaskRow，与原卡同构造、同边界）。

### 全链路审计追加修复（4 项）

3. **系统取消拖动会误提交**（QingdanSwipeRow.detectTaskRowGestures 拖动分支）
   - 问题/触发：0.1.9 的 finally 无条件调 onDragEnd，来电、系统手势、
     节点被移除、指针流异常消失等取消路径，也会把半路的 targetIndex 当
     落位写库——任务被挪到用户没放定的位置。
   - 修法：拖动循环里见到抬手才置 completedNormally；handler.onDragEnd
     改带 Boolean，SwipeTaskRow 分发到 onDragEnd / 新增的 onDragCancel；
     TasksPage.cancelReorder 只撤会话不写库，兄弟行 tween 平滑归位。
4. **多指竞态覆盖/误结束会话**（TasksPage.startReorder + 行回调转发）
   - 问题/触发：一根手指先按在别的行上（在会话开始前就通过了行手势的
     总闸检查），另一根手指再长按触发拖动；先按手指的长按随后成立时，
     它的 onDragStart 会整段覆盖进行中的会话（快照/标定常数被换），它的
     move/end 还会推进/提前结束别人的会话。
   - 修法：startReorder 开头加 active 总闸（已有会话直接拒绝）；行回调
     onDragMove/onDragEnd/onDragCancel 转发前校验
     `reorderSession.draggingId == task.id`，只有属主行能推进/结束会话。
5. **提交无数据守卫**（TasksPage.endReorder）
   - 问题/触发：会话期间分组内容若被刷新换掉（快照 id 集合与当前分组对
     不上），快照下标已不可信，照旧落位会把 sort_order 按错位写库。
   - 修法：提交前校验当前分组（按 session.sectionKey 找到的 section）
     的 id 集合与 orderSnapshot 集合相等，不等则跳过写库、只撤会话。
6. **让位阈值无迟滞 + 拖动触感单薄**（TasksPage.dragReorder）
   - 问题/触发：target 由指针越过兄弟行中心即时翻转，指针停在中心附近
     ±1px 抖动就让 target 反复横跳、兄弟行 160ms 让位动画来回追赶；
     触感只有拾起时一次 LongPress，拖动过程无反馈。
   - 修法：单步变更要求指针越过边界行中心再多走 8dp 死区（死区内保持原
     target，松手按原 target 落位）；多步跳变（快速拖动一帧跨多行）直接
     放行不迟滞。target 每次变更给一个 TextHandleMove 轻触感。

### 审计过、确认无问题或属设计如此（未改）

- **变高行的让位位移**：兄弟行统一平移「被拖行高 + 间距」数学上正确——
  被让出的正是被拖行 vacated 的槽位，与兄弟行自身高度无关；目标位判定
  用各行 layoutInfo 实测中心，变高行同样正确。
- **浮层与原卡样式**：同构造（continuousSurface(pageBase) + TaskRow），
  scale 1.02 / alpha 0.97 是有意的「抬起感」差异，保留。
- **占位行残留的滑动收起动画**：拾起时 offsetX 的 150ms 收起作用在透明
  空槽上，不可见，无影响。
- **拾起触感先行**：handler 先震后调 startReorder，startReorder 极少数
  情况早退（layoutInfo 查不到/会话总闸）时多震一下，无其他后果，未改
  （改法需把触感挪进成功回调，牵动接线、收益低）。
- **点按/滑动打开时点按/长按与竖滚互斥**：沿用 0.1.9 自查结论，本轮复核
  无变化。
- **跨分组拖动**：按设计不允许（target 只在本组快照内计算）；浮层可视地
  压过相邻分组标题只是视觉，落位不受影响。
- **单任务分组**：快照只有自己，拖动天然无效果，落位走取消路径，无副作用。

### 已知未修（如实）

- **拖动中列表不自动滚动**（0.1.6 起的已知局限）：目标位只能落在当前
  可见范围内，拖到列表首/尾不能把列表带过去。未修原因：浮层路线的坐标
  基线（layoutOriginRootYPx）建立在「拖动中布局静止」上，滚动会使基线
  失效，需把目标位计算整套改成视口相对坐标并持续重标定，超出本版范围。
- **清单筛选状态下拖动的 sort_order 口径**（0.1.6 起存在）：reorderTasks
  写的是筛选子集内的序号，清掉筛选后同组内跨清单任务的次序可能交错。
  本版只改提交时机未动口径；彻底修需数据层按分组全局重排，另行排期。
- **惯性滚动未停稳即长按**：fling 残速会让 layoutInfo 基线短暂偏移；
  长按需静止约 500ms，fling 基本已衰减，影响极小，未做基线动态校正。

## v0.1.11（2026-11-28）：被挤行松手闪一帧（提交帧布局吸收）

- versionCode 12 / versionName 0.1.11，产物
  `~/workspace/your_files/todo-apk/qingdan-nexio-step1-0.1.11.apk`，
  7,147,748 B（与 0.1.10 恰好同大小，但 sha256 不同、aapt2 versionCode=12
  已核，非假包），sha256 `881f18c691f7c14721ff4525c7a2e7fc4bce0cc2a62901ebc1638cd45e2a92b6`，
  证书仍为保全密钥（7b69bf55…，apksigner 已验），可覆盖安装 0.1.10。
  debug + release 均 BUILD SUCCESSFUL（release 10m33s，gradle 真实退出码 0）。
  **未真机测试，手感类修复需用户复测。** 只改 QingdanSwipeRow.kt 一处，
  QingdanPages.kt 与数据层未动。

### 现象与帧序坐实

- 现象（真机复测 0.1.10）：拖第 2 条压向第 1 条，松手瞬间第 1 条（被挤行）
  在新位置上先向下闪一帧，然后回正。被挤的那一行闪，手拖的那一行不闪。
- 帧序：endReorder 的三笔写（suppressSettleAnim、Repo 乐观改序、
  session.reset）同批生效，提交帧重组时被挤行已按新下标组合，LazyColumn
  在该帧**布局期**就把它放到新槽位（= 旧布局 + 让位位移，animateItem 该帧
  已被摘除、布局直达）；但它的视觉平移读 siblingAnim，0.1.10 清零
  Animatable 的唯一动作是行内 LaunchedEffect 里的 snapTo——效应协程在
  提交帧的组合/布局/绘制管线**之后**才被调度，清零落到下一帧才被绘制
  读到。于是提交帧画出「新布局 + 残留让位偏移」= 向下多出一格，下一帧
  回正。suppressSettleAnim 摘掉的 animateItem 只管条目放置动画，管不到
  行自身 graphicsLayer 的偏移，故 0.1.10 没堵住这一帧。

### 改法（QingdanSwipeRow.kt）

- 清零改由**布局事件**触发，与布局换位严格同帧：每行新增
  layoutAbsorbed 标记；本行最外层 Box（链上无任何平移、positionInRoot
  是纯布局位置）挂 onGloballyPositioned，回调在布局期（本帧绘制之前）
  触发——当本行布局根 Y 较上次跳变、siblingAnim 仍带着让位值、且让位
  目标已归 0（rememberUpdatedState 的 displacement 在组合期已刷新、
  早于布局期）时，同步置 layoutAbsorbed。
- 三处读让位平移的 graphicsLayer（左钮行、右钮行、内容层）统一改读
  `if (layoutAbsorbed) 0f else siblingAnim.value`：提交帧绘制即按 0 画，
  被挤行落在新布局位置，与松手前一帧的视觉位置（旧布局 + 让位偏移）
  严丝合缝，像素级一致。
- LaunchedEffect 里的 snapTo 保留但退化为事后退休 Animatable：它早落
  （布局前 anim 已 0）或晚落（absorbed 顶着）都不影响画面；提交分支
  里也置 absorbed=true 兜底。新的让位目标出现时（下一次拖动）效应把
  absorbed 复位为 false，平移重新由 Animatable 驱动。
- 不误触发的守卫：拖动进行中列表布局静止、且被让位行目标非 0，双重
  条件挡住吸收；取消拖动时布局不跳变，不触发，仍走 tween 平滑归位。

### 接手说明

- 本版由第二位构建者接手完成：上一位已升版本号并把上述改法完整写进
  QingdanSwipeRow.kt（含文件头帧序注释），但未打包、未记本条目。接手者
  通读核对实现与接线（QingdanPages 的 siblingSnap/位移透传、提交帧摘
  animateItem 均与改法前提一致），未推倒重做，只完成构建与校验。
- 已知边界（理论推演、未真机验证）：若在让位目标刚归 0、Animatable
  尚未退休的极短窗口内发生无关的布局跳变（如立刻滚动列表），该行可能
  被提前吸收、少走一小段归位 tween——属外观细枝末节，不是本版要修的
  闪帧路径。0.1.10 的三条「已知未修」（拖动不自动滚动、筛选态 sort_order
  口径、惯性滚动基线）原样保留。

## v0.2.0（2026-11-28）：集成版——新导航 + 课表主体 + 任务↔课程联动

产物 qingdan-nexio-step1-0.2.0.apk，versionCode 13 / versionName 0.2.0，
7,213,346 B，sha256 057e9510684d750529f40723f467b311dfaec9618121ad99e8d782dafad9235c，
证书 7b69bf55…（aapt2 + apksigner 三重自验过）。未真机测试。

### 1 新导航
- 底栏 4 页签改 今日（Home）/ 清单（Album）/ 课表（GridView）/ 日程（Months），
  「我的」仍是独立圆钮；底栏宽度公式（0.1.4）与滑块逻辑未动。
- 长按页签弹玻璃二级菜单：底栏外包一层 observeTabLongPress——只在
  Initial pass 旁观指针、从不消费，超时未松手/未出 touchSlop 才按落点
  在胶囊四等分的位置回调；松手时原点击照常选中该页签，与菜单目标一致。
  再点一次已选中页签也弹同一菜单（selectTab 内处理）；首次有气泡提示，
  点「知道了」或用过一次菜单后写 app_preferences 不再出现
  （QingdanNavHint）。
- 菜单项落实：今日→开始专注（今日统计未做、未放）；清单→全部任务/
  各清单切换（带待办数与「当前」标记）/管理清单（ListsPage 降为清单页
  子页，页键 11）/列表视图（当前·置灰）/看板·四象限（即将推出·置灰）；
  课表→本周/下周（displayedWeek 提升到壳层）/添加课程；日程→回今天
  （todaySignal 计数信号）/月视图（当前·置灰）/时间线（即将推出·置灰）。
- 专注降级为覆盖页（页键 6）：今日页卡片入口 + 任务编辑面板工具栏
  「▶ 专注」入口；进入时顶/底栏淡出，分级返回可退。
- 分级返回扩展：菜单 → 专注页 → 清单过滤 → 清单管理子页 → 回今日。

### 2 课表主体
- 数据走原 CourseRepository 既有层（新增封装 QingdanScheduleRepo：
  IO 线程 load 成 StateFlow 快照；add/update/delete 在 repo 内是
  notify=false，封装层写后显式 refresh；教学周按 getLiveTeachingWeek
  预计算整窗进 @Volatile Map，组合期只读内存，窗外算术回退）。
- 课表页（QingdanSchedulePages.SchedulePage）：自绘周网格（左节次栏带
  起始时间 + 7 天列，课程块按节次跨度占高，本周不上的课淡显标「本周
  不上」占位），周切换 ‹ › + 回本周；没有照搬原 MainScheduleScreen
  （自带 onboarding/chrome、与新壳冲突），只复用数据层与视觉口径。
- 课程编辑（CourseEditSheet，BlurBottomSheet 保活同款）：课名/地点/
  教师/星期筹片/起止节次步进/起止周步进/每周·单周·双周/颜色板
  （Course.courseColors），手动录课完整可用。未接：教务导入、小部件、
  超级岛、WebDAV、手表导出（无入口，代码未删）。

### 3 联动最小闭环
- qd_task 加 course_id（schema 5→6：先 generate 出 databases/5.db 基线，
  5.sqm 单条 ALTER，verifyMigrations 随构建通过；Qingdan.sq 的
  insert/update 同步加列，Repo 加 unlinkCourse 走 clearTaskCourse）。
- 任务编辑面板加「课程」筹片行（无 + 各课程名，带课程色点）；任务卡
  meta 行加课程小标签（TaskRow/SwipeTaskRow 透传 courseName/courseColor，
  只加参数、不碰手势结构；拖动浮层里的 TaskRow 同步带上）。
- 课程详情（CourseDetailSheet）：课程信息 + 编辑/删除 + 「该课待办」区
  （TaskRow 列表，可勾完成、点开编辑）+「加待办」——截止默认下次上课
  日期、时间默认该课开始时间（QingdanScheduleRepo.nextSession 扫 370 天）。
- 今日页课程时间轴每节课挂未完成待办数徽标；日程页选中日课程行也带。
- 删课只解绑：删课回调里同时 repo.unlinkCourse（course_id 置空）。
- 未做：基础课前提醒（带待办数）——原提醒/闹钟基建挂在 MainActivity
  驱动的原应用里，新壳从零搭 AlarmManager 又无开机恢复会成半成品，
  明确留到外围件批次与提醒系统一起做。本版亦未做：按课程筛任务
  （清单页）、日程时间线视图、今日统计页。

### 4 今日页与日程页
- 今日页（QingdanTodayPage）：今日课程时间轴（时间列 + 课程卡 + 待办
  徽标，点开课程详情；时间轴区独立滚动、上限 300dp）+ 专注入口卡 +
  内嵌 TasksPage。TasksPage 只做加法参数：todayOnly（只今天到期、
  分组收成今日任务/已完成）、embedded（顶距由外层处理）、courses
  （课程标签）、modifier（根 Box 吃外部权重）；非内嵌路径行为与
  0.1.11 完全一致，滑动/拖动代码零改动。
- 日程页（原 CalendarPage 扩展）：月份格加第二颗点（橙点=有课）；
  选中日先列课程块（时间/节次/地点 + 待办数，点开详情）再列任务
  （任务行补回清单/标签/课程标签，不再是 list=null 的裸行）。

### 小优化（编辑弹窗动画帧率）排查结论
- 未改动：BlurBottomSheet 的 animationProgress 只在 graphicsLayer/
  offset 的绘制期读，弹窗内容不逐帧重组；壳层打开弹窗也不触发页面
  逐帧重组。掉帧瓶颈定位在液态玻璃本身：弹窗背景 drawBackdrop 在
  320ms 动画期间逐帧对整屏 backdrop 做模糊 + SOFT_GLASS 实时着色器
  采样（叠加顶/底栏两处玻璃同帧采样），120Hz 下 GPU 采样开销所致，
  属架构性成本。本版未做高风险改造；可对比验证：外观材质调「柔和/
  无」档时弹窗动画应明显更顺（采样成本随档位下降）。

### 已知边界
- 课表网格同一天同节次多门课并排渲染，跨度不一致时下方可能错位
  （手动录课重叠罕见，先接受）。
- 教学周窗外日期（开学前 3 周以前 / 总周数 +8 周以后）走算术回退，
  忽略教学周重组规则（手动录课场景无此类规则）。
- 课程详情里点待办打开任务编辑器后，保存返回不自动重开详情。

## v0.2.1（2026-11-28）：课表页完全照搬原版 + 二级菜单三病修复

产物 qingdan-nexio-step1-0.2.1.apk，versionCode 14 / versionName 0.2.1，
7,229,734 B，sha256 e4a6f28578c79c58820856223fa77fa8b593d2fafab691d41c595a6347887c4f，
证书 7b69bf55…（aapt2 + apksigner + gradle 真实退出码三重自验过；release dex
内 MainScheduleScreen / QingdanScheduleTab / SwitchScheduleScreen /
CourseManageScreen 类名抽查在位）。未真机测试。

### 1 课表页照搬原版 MainScheduleScreen（代价：删自绘网格）
- 0.2.0 的自绘周网格（QingdanSchedulePages.SchedulePage/DayColumn/CourseBlock/
  WeekNavButton，约 225 行）整段删除；CourseEditSheet/CourseDetailSheet 保留
  （今日/日程页的联动详情仍用它们）。
- 新增宿主文件 QingdanScheduleTab.kt：只做接线、不自绘课表 UI。
  CourseViewModel/SettingsViewModel/PageSwitchState 提升到 QingdanShell 持有
  （VM 构造时 init 已同步算好 currentWeek，pager 初始页据此定位本周）。
- 页面本体原版落实：周网格/课程块/横滑翻周（WeekPagerHost）全走原版；
  点课程 → 页面内部 selection 打开原版 CourseDetailSheet（备注保存、编辑、
  「再加一门」endAction 均为原版流）；点空白格 → 页面内部直接
  viewModel.showAddDialog；本宿主按原宿主同款接法渲染原版 AddCourseDialog
  （viewModel 状态驱动）与跳周弹窗（OverlayDialog+NumberPicker 逐项复刻）。
- 顶栏走原版 chrome：SchedulePageChrome 的周数据按原宿主公式现算
  （dayRange=(1..5)+getWeekendDaysForWeek、weekDates=datesForTeachingWeek、
  isHoliday=isWeekHoliday、isReorganized=规则非空），「更多」菜单由页面内部
  MorePopupMenus 渲染；壳层玻璃顶栏在课表页签隐藏（避免双顶栏），底栏保留
  （原版 endSpacer 175dp 已含避让）。
- chrome 回调接线：切换课表 → 壳层页键 12 全屏托管原版 SwitchScheduleScreen
  （自带返回；关闭/变更后 reloadCourses+refresh）；课程管理 → 页键 13 托管
  原版 CourseManageScreen（传壳层同一 CourseViewModel；顶栏借壳层玻璃栏放
  返回+标题，底栏隐藏）；跳周 → viewModel.showJumpWeekDialog + 本宿主弹窗。
- 长按交互：用原版 ShortcutMenu 组件 + 原宿主条目与定位公式复刻——课程菜单
  编辑/复制/删除（非本周灰卡不给菜单、自定义时间课不给复制，与原口径一致），
  空白格菜单 粘贴/添加。删除确认与粘贴范围两弹窗在 ui-shared 里是 internal，
  按原实现逐项复刻成本地 QingdanDeleteCourseDialog/QingdanPasteRangeDialog
  （nexioui 组件 + 原 i18n 文案一字不改）；粘贴落课逻辑同原宿主（冲突/超界
  toast 同原文案）。ShortcutMenuShadowPadding 也是 internal，本地按同值
  12.dp 定义。
- 数据打通：同一份 CourseRepository 存储。原版流改课 → QingdanScheduleTab
  里 LaunchedEffect(vm.courses) 刷 QingdanScheduleRepo 快照（今日/日程/
  待办数跟随）；清单侧写课（CourseEditSheet/CourseDetailSheet 的保存/删除、
  原版 AddCourseDialog 的 onDelete）→ 回调里补 courseViewModel.reloadCourses()；
  删课联动解绑在三条删除路径都接了 qingdanRepo.unlinkCourse（删整课才解绑，
  删本周不解绑）。
- 壳层二级菜单课表项改接原版：本周/下周 → schedulePageState.animateTo，
  添加课程 → courseViewModel.showAddDialog（原版弹窗）；displayedWeek 状态删除。
- 例外清单（原宿主状态机专属，未照搬，逐项说明）：
  ① 长按拖动调课（浮层卡片+跨周拖放+冲突弹窗链）未接：回调留空，原卡不
     隐藏、无落点高亮、松手无动作——长按只出快捷菜单。
  ② 粘贴飞行动画未复刻：粘贴直接写库（逻辑/校验与原宿主一致）。
  ③ 详情打开的卡片 morph 快照动画未接：onCourseClick 宿主回调留空，
     selection 内部打开详情不受影响，只是没有卡片形变过渡。
  ④ 「更多」菜单的「自定义」（课表外观开洞编辑页）未接：依赖原 App 快照
     开洞转场状态机，新壳无此宿主；点击给 toast「课表外观自定义暂未接入」，
     不静默无响应。外观参数取 AppearanceStore.cachedConfig（与原宿主
     currentAppearance 兜底同源，盘上快照同步派生）。
  ⑤ 壁纸未接：新壳无壁纸，页面走原版无壁纸渲染路径（softGlassSurface=null
     与原版无壁纸时同口径，卡片走实色/透明底）。
  ⑥ 时间轴视图未接：scheduleViewMode 用原版默认 WEEK（原版靠自定义页切换）。

### 2 二级菜单三病（根因与修法，四个页签同套菜单）
- ① 没动画：此前是裸 `if (menuTab != null)` 直出，无任何转场。修：遮罩与
  面板各包一层 AnimatedVisibility——遮罩 fadeIn 180ms/fadeOut 160ms；面板
  fadeIn 200ms + scaleIn（弹簧 dampingRatio 0.77/stiffness 420，Nexio 动效
  口径，initialScale 0.92，锚点底部中心）+ slideInVertically（同弹簧，
  8% 高度）；退出 fadeOut 140ms + scaleOut 0.95 + slideOut 5%。退场保活：
  新增 renderedMenuTab，内容按它渲染，menuTab 清空后退场动画期间菜单
  内容不消失（与 0.1.7 弹窗保活同思路）。
- ② 椭圆：GlassCapsule 默认形状是 ContinuousCapsule（胶囊，两端半圆，
  半径=min(宽,高)/2）——顶栏那种矮长条用它是对的，但菜单面板又高又宽，
  半径被顶到宽的一半，上下两端成整半圆，观感就是椭圆。修：菜单面板显式
  传 shape = ContinuousRoundedRectangle(24.dp)（圆角矩形连续曲面，与原版
  ShortcutMenu 的 20dp 圆角矩形同族）；顶栏/提示气泡仍用胶囊（矮条本该如此）。
- ③ 显示不全：两层原因——(a) 胶囊弧边把首/尾菜单项压在弧外（玻璃只在
  形状内绘制，项画在弧外区域就没底衬、像被裁掉），随 ② 一并解决；
  (b) 面板高度不设上限：清单菜单项数随清单数增长（全部任务+每清单一项+
  管理+3 个视图项），总高超过屏高时面板顶出屏幕被裁。修：面板内容限高
  （屏高 − 190dp，下限 220dp）+ 纵向滚动（verticalScroll）。
- 自查：四页签菜单共用同一渲染块，改动一处全覆盖；360dp 窄屏下菜单宽
  262dp（与底栏胶囊同宽公式未动），限高后最长的清单菜单可滚到底项。

### 相邻路径自查
- 滑动/拖动/全屏、任务页、联动数据层未动；TasksPage/TodayPage/CalendarPage
  签名未变。顶栏改动仅：课表页签隐藏、课程管理页借栏（返回+标题）、删去
  已失效的课表「+」分支（原版页自带添加路径）。分级返回新增课程管理/
  切换课表两级（在回今日之前）；切换课表页自带 handler 优先、本级兜底。
- 已知边界：课表页签内打开原版添加弹窗后切走页签，弹窗随页签卸载但
  viewModel 状态保留，回课表页会重新弹出（与原宿主弹窗跨页保留语义一致）。

## v0.2.2（2026-11-28）：二级菜单小胶囊簇 + 今日/日程融合 + 原版 JSON 导入 + 原版设置恢复

产物：qingdan-nexio-step1-0.2.2.apk，versionCode 15 / versionName 0.2.2，
7,229,730 B，sha256 835f67bca2403a68fa9d5a465fcd91020bc604ad775d51177477d6a287e598ac，
证书 7b69bf55…（保全密钥，可覆盖 0.2.1）。debug + release 均构建成功，未真机测试。

### 1 二级菜单改版（用户定稿设计：小胶囊簇）
- 0.2.1 的大面板（ContinuousRoundedRectangle 24dp + GlassCapsule）在真机上
  仍是一整块罩半屏，用户明确改设计：每项做成独立小胶囊并排成簇。本版重做：
  MenuChipsCluster + MenuChip（QingdanShell.kt）——每项一颗 GlassCapsule
  默认胶囊形（图标位未加，文字 + 可选注记），FlowRow 流式排布（间隔 8dp，
  放不下换行），整簇锚底栏上方、右端留「我的」圆钮位（end = 16+56+10dp），
  限高（屏高 − 190dp）+ 纵向滚动兜底。
- 动画：逐颗错峰弹入（间隔 26ms，fadeIn 150ms + scaleIn 弹簧 0.77/420
  initialScale 0.8 + slideInVertically 同弹簧半程），退出整簇 fadeOut 140ms
  + scaleOut 0.96；遮罩与退场保活（renderedMenuTab）沿用 0.2.1 机制。
- 置灰项（列表视图/看板/四象限）胶囊 graphicsLayer alpha 0.5、不可点，
  注记（当前/即将推出）拼在标签后。
- 360dp 自查：簇宽 = 360 − 16 − 82 = 262dp，最长标签「导入课表文件 + 原版
  JSON」单颗约 170dp 不超簇宽；清单菜单多项自动换行多行，限高内可滚。

### 2 今日/日程融合
- 今日页换原版 TodayScreen 整页托管（新宿主 QingdanTodayTab.kt）：大日期
  标题、今日助手卡（宿主注入 rememberWeather + TodayAssistantCard +
  FireworksOverlay，与原 MainActivity 同款，天气详情页未接、点开 toast）、
  上午/下午/晚间课程分组、左右滑切天（pageState 初始页 1000、共 2000 页）。
- ui-shared 的 TodayScreen 加可选参数 dayExtraContent（默认 null = 原版
  行为不变），在课程区下方（手机 LazyColumn 与平板 rail 两处）渲染宿主
  内容：当日任务区（GroupHeader + TaskRow 口径，可勾选完成/点开编辑，
  未完成在前、组内 pinned→sortOrder，末尾「＋ 添加当日任务」预置该日
  期打开编辑器）。排布原则：不改原版页面结构，任务成组接在课程分组之后。
- 日程页签取消：底栏 3 页签（今日/清单/课表）+「我的」圆钮；液态档
  tabsCount=3、selectedTab coerceAtMost(2)，非液态档 tabWidthFraction 按
  tabIcons.size 自动适配；长按观察器改三等分 coerceIn(0,2)。宽度公式
  （0.1.4）未动。
- 月历收进今日页：原版顶栏「更多-跳转日期」与二级菜单「打开月历」打开
  月历选天对话框（新 QingdanMonthPickerDialog，原日程页月历口径：周一
  起始、选中/今天态、任务点主色 + 课程点橙色），选天后相邻页 animateTo、
  长距 snapTo（与原版跳日同口径）；「回今天」走原版 scrollToTodayTrigger。
- 壳层顶栏在今日页签隐藏（原版 TodayTopBar 自带顶栏，避免双顶栏，与课
  表页同处理）；今日菜单 = 开始专注/回今天/打开月历/新建任务；日程菜单
  删除。旧 QingdanTodayPage.kt 删除；QingdanPages.kt 的 CalendarPage 删除
  （月历逻辑已迁入今日页对话框）。
- 例外：原版今日页「更多-自定义」（课表外观开洞编辑页）未接，点按 toast
  说明（与课表页同）；onCourseClick 宿主回调未传（今日页课程卡不进全屏
  详情，与原版页面默认行为一致）。

### 3 原版导出 JSON 文件导入
- 走原版现成链路，不新写解析：设置区「导入导出」（AppRoute.ImportExport）
  整页托管原版 BackupAndMigrationRoute（Android 接线与原 AppRouteContent
  相同：AndroidScheduleFileController 系统文件选择器 → ScheduleImportCodec
  .parseFullScheduleJson → ScheduleImportConfirmDialog 确认（含同名覆盖
  语义，确认框明示将新增/覆盖课表）→ applyScheduleData 写同一份
  CourseRepository）。入口两处：设置区枢纽直达 + 课表页二级菜单「导入课
  表文件」（直达 ImportExport 路由）。解析失败由原版确认流给明确错误
  提示，不静默。
- 格式注意：用户文件是「普通课表 JSON」（顶层 settings/courses），原版
  BackupCodec 会明确拒绝它并提示走课表 JSON 入口，本链路用的正是课表
  JSON 入口（ScheduleImportCodec），口径正确。
- 验收自测（临时 jvmTest 解析样本 test-fixtures/default-schedule-export
  .json，已跑通后删除测试文件）：解析成功；课表名「默认课表」；开学
  2026/08/31；总周数 20；当前周 13；节次 4/4/2；课程 20 门逐项解析出
  课程名/星期/节次/周次/教室/教师；节次时间 上午 08:00-08:45…10:45-11:30、
  下午 14:00-14:45…16:45-17:30、晚间 19:20-20:05/20:10-20:55；routines
  1 条；holiday 数据存在。自测环境注记：maven shim 随机截断大文件下载，
  junit/sqlite-driver 等测试依赖改走本地文件仓库 + 离线模式补齐（仅测试
  构建手段，不影响产物）。

### 4 原版设置恢复（追加项）
- 设置区（新 QingdanSettings.kt，页键 14，「我的」页新增「课表与提醒
  设置」入口）：底座为清单风枢纽（课表设置/导入导出/课表备份直达），
  子页栈整套托管原版 AppNavHost + AppRouteContent——路由映射与 Android
  能力注入（文件选择器/提醒控制器/备份控制器/定位权限/系统栏刷新等）
  与原 App 同一份代码。所有托管页内部走 activity 作用域 SettingsViewModel
  / CourseRepository，与课表页、今日页同一份存储；关闭设置区时壳层统一
  reloadCourses + refreshSettings + scheduleRepo.refresh 同步壳层直持实例。
- 恢复范围（即原版 SettingsScreen 全部分组）：课表设置（学期设置、节次
  与时间、节假日设置、调休重组等）、课程提醒（课前提醒/超级岛/权限与
  测试通知，真实接线）、应用偏好（显示/天气/系统栏/隐私）、导入导出、
  课表备份、WebDAV 设置、小部件介绍、AI 功能、课程管理、教务导入等
  路由均可达且真接线。
- 唯一偏离：AppRoute.Settings 绕过 AppRouteContent、直接调 SettingsRoute
  并传 showUpdateSettings=false——原版更新源指向 NexioSchedule 官方发布
  （包名/签名与本应用不同），在本应用里查更新会误导；待自有发布渠道
  再开。更新偏好子页随之不可达。
- 已知例外：① 排班模式：设置值真存储，但新壳无排班主界面消费
  ShiftModeRequest，进/出排班只投递请求并退回枢纽，不切换界面（排班 UI
  未接入）。② 课程提醒的设置与测试通知是真接线，但提醒的定时调度引擎
  挂在原 MainActivity 宿主链路上，新壳尚未接（v0.2.0 已定随外围件批次
  与提醒系统一起补）。③ 关于/赞赏/交流群等原作者页面保持原版接线可达
  （非设置功能，内容仍是原作者信息，本应用自己的「关于」在「我的」页）。

### 相邻路径自查
- 已真机确认的滑动/拖动/全屏机制未动（QingdanSwipeRow/QingdanSwipeSettings
  /TasksPage 手势链零改动）；TasksPage 签名未变（todayOnly/embedded 参数
  保留，旧今日页删除后无调用方，行为不变）。
- 分级返回新增设置区一级：子页栈非空时 AppNavHost 自带 handler 优先
  pop，栈空落回壳层关区。底栏/顶栏/提示气泡在设置区隐藏。

## v0.2.3（versionCode 16，性能优化版，2026-11-28）

产物 `qingdan-nexio-step1-0.2.3.apk`（7,246,114 B，sha256
148400a935f266981c26da210d17b12557e1b7e83350ae3cd1efd2936f7b1b79，证书
7b69bf55… 与前版一致，aapt2+apksigner 已验）。构建命令在既有配方上加
`-Pnexioui.ios=false`（不加时 nexioui 的 KMP iOS 依赖解析检查会失败，
与产物无关）。未真机测试。

### 架构改动（多项共用）
- 壳层页面结构重排：页签改保活栈（访问过的页签全部保活，闲置页
  skipDrawWhen 停绘 + Initial pass 吞指针），覆盖页（外观 5 / 专注 6 /
  清单管理 11 / 切换课表 12 / 课程管理 13 / 设置区 14 / 天气 15）独立
  一层 AnimatedContent 盖在页签栈上；覆盖页打开时下层页签栈整体视差
  −24% + 压暗（overlayProgress 驱动，layout/graphicsLayer 期读进度，
  不逐帧重组）。切页转场由壳层 Animatable 驱动（goToTab），新页整幅
  滑入、旧页视差 −24% + 独立压暗层——与原版 AppNavHost 子页转场同口径。
- QingdanAnimSettings 重写：默认样式改 slide = 原版导航基准（进场
  600ms OobeQuartOutSoftStartEasing / 退场 320ms SecondaryPageExitEasing /
  视差 0.24 / 压暗 0.42，常量在 QingdanAnimSettings 镜像，ui-shared 的
  NAV_* 是 internal 跨模块不可见）；速度档按比例缩放时长；淡入/缩放/
  无三档保留。页签栈与覆盖页共用这套口径（全局动画统一，第 6 项）。
- 玻璃冻结采样（性能①）：新增 FreezableBackdrop（QingdanGlass.kt）包装
  壳层 barBackdrop——冻结时 contentVersion 恒定且不读源版本状态，采样它
  的玻璃面（底栏/顶栏/菜单/弹窗）不再被内容层逐帧重录带着重跑模糊与
  着色器，显示冻结瞬间快照；解冻后统一重绘一次。冻结持有计数
  glassFreezeHolds：页签转场与覆盖页转场全程持有。页面本体显示不走
  这条采样链，不受影响（与原版 NavTransitionState「落定才重绘」同思路）。
- 背景层录制降半分辨率（性能②）：backgroundBackdrop 改
  rememberLayerBackdrop(recordScale = 0.5f)——纯渐变背景，采样纹理
  面积减半、肉眼无差。内容层兼作上屏显示，按 softglass 文档口径
  （「上屏层不要降」）保持 1.0，未降。

### 逐项
1. 胶囊菜单：取消逐颗错峰（删 revealed/delay 链），整簇一次性弹出
   （Animatable 弹簧 0.77/420 驱动 graphicsLayer alpha/scale）；簇在
   renderedMenuTab 保活下保持组合，关闭时高度收 0 不挡触摸，重开零
   现画。新增「按住滑动选择」（QingdanMenuSettings，app_preferences
   qingdan_menu_slide_select，默认开，外观页「快捷菜单」卡开关）：
   observeTabLongPress 扩为 observeTabMenuGesture——长按触发后继续
   跟踪同一根手指，滑动逐帧按胶囊 boundsInRoot 命中高亮（仅启用项），
   松手执行命中项、划出簇外松手取消；滑动接管后 suppressTabClick 吞
   掉随后抵达页签的 click，防重开菜单/重复切页。设置关时走原点按路径，
   观察器不产生滑动回调，底栏点击/滑块零改动。
2. 今日页标题/日期重叠已修：根因是宿主没给 TodayScreen 传
   settingsScrollBehavior（null）——原版顶栏靠它上报展开高度、内容靠
   collapsibleTopInset 让位，null 时两边都断，日期行（内容首行）被大
   标题（30sp）压住。QingdanTodayTab 改 rememberSharedScrollBehavior()
   注入，与原宿主同款。任何星期文案下两行各就其位（大标题在顶栏内、
   日期行由 inset 顶到展开高度之下）。
3. 切回今日 Pager 乱划已修：双根因——①PageSwitchState.pageCount 默认
   1，TodayScreen 首组读 currentPage 被夹成 0（假位置），且回今天信号
   todayBackSignal 一旦用过就常驻 >0，页面每次重挂载 LaunchedEffect
   都重播，jumpToPageSmoothly 据假位置借位 animateTo，position 从
   1000 向 1 长距扫过近千页；②页签切换即销毁页面必然重挂载。
   修：pageState 首组前预置 pageCount=2000（remember 块，父先于
   TodayScreen 组合）；页签保活后不再重挂载、残留信号不重播；本页
   重新成为当前页签且不在今天时直接 snapTo 今天（无动画）。取舍：
   切回 = 无条件直接落回今天（不保留上次浏览日期），显式「回今天」
   仍走原版 ≤1 页借位滑。
4. 课程详情/编辑层级：原版 sheet/弹窗状态在 MainScheduleScreen 内部，
   搬不到壳层根层；改走信号路线——MainScheduleScreen 自带
   onPopupStateChange 接到宿主，与 VM 的 showAddDialog /
   showJumpWeekDialog 及宿主的删除/粘贴确认汇总为 anyOverlayOpen，
   上报壳层后壳层在打开期间收起底栏（顶栏在课表页签本来就隐藏）。
   视觉结果与要求一致：打开时底栏不再压在详情/编辑之上。
5. 设置入口直达：删枢纽页（QingdanSettingsHub 及其卡片全删）。
   QingdanSettingsArea 进入即把 AppRoute.Settings 压成底座路由直达
   设置本体（entered/seeded 双守卫处理「首次压底座」与「底座被返回
   关掉即退出设置区」，退场动画期间不重压）；深链（课表菜单「导入
   课表文件」）改走壳层 openSettingsAt：清栈后压 Settings + 目标
   路由，返回回设置本体。导入导出/课表备份入口在设置本体里本就有，
   不丢功能。
6. 全局动画统一：见架构段——页签切页、覆盖页进出都用原版设置子页
   的转场口径（600/320ms + 曲线 + 视差 + 压暗）；设置区子页本来就是
   AppNavHost 本尊。转场全程玻璃冻结，不把全屏玻璃拖进转场逐帧采样。
7. 课表页切入闪烁已修：页签保活栈覆盖课表页——切回不重建
   MainScheduleScreen、不重跑其内部状态；CourseViewModel 本就是壳层
   持有，数据不重复加载。保活内存代价按用户口径可接受。
8. 天气已接入：今日助手卡 onOpenWeather 改开壳层覆盖页 15，托管原版
   WeatherScreen（自带动态背景），数据走原版 WeatherStore——与今日
   助手卡的 rememberWeather 同一份来源（原 MainActivity 宿主同一套
   天气栈），无需外部 API key。覆盖页带返回钮，分级返回也先关它。
9. 月历闪退已修（最高优先级）：根因（代码结构定位，无真机堆栈）——
   月历对话框原组合在今日页内部，即被 layerBackdrop 录制的壳层内容
   层之中、又嵌在 TodayScreen 自带的多层采样栈（内容层/顶栏层/菜单
   层）内；对话框的玻璃采样源是壳层 CombinedBackdrop（背景+内容），
   内容层正在录制的子树包含对话框自身，构成自引用采样，打开即崩。
   修复：对话框提升到壳层根层（与 TaskEditSheet 等已验证弹窗同级，
   QingdanMonthPickerDialog 改 public 由壳层调用）；今日页只上报
   所看日期（onDisplayedDateChange）、消费跳天请求
   （jumpToDateRequest，相邻 animateTo / 长距 snapTo）。全路径自查：
   入口①今日页顶栏「更多-跳转日期」→ chrome.onJumpToDate →
   onOpenCalendar → 壳层 monthPickerOpen；入口②壳层二级菜单「打开
   月历」→ 同一状态。选天 → todayJumpRequest → 今日页跳转；取消/
   点外关闭 → onDismiss 关壳层状态。原 openCalendarSignal 信号链删除。
10. 界面统一（三块分别）：
    ①清单侧页面：自做 GlassCapsule 标题栏已删，改原版顶栏口径——
    ProgressiveBlurTopBar（渐进模糊带）+ CollapsibleTopAppBar（无大
    标题档），覆盖清单/我的/全部清单/课程管理四处；三页 LazyColumn
    新增可选 topBarScrollBehavior 参数并 nestedScroll 接壳层共享的
    rememberSharedScrollBehavior，顶栏材质随滚动同口径变化；课程管理
    改传 contentTopPadding = 状态栏 + 80dp 对齐新顶栏高（72dp 带）。
    ②自研设置（外观页）：本来就走 AppMaterialSettings 与原版同一套
    存储/材质/开关；本版起它与覆盖页转场统一到导航口径，新增的
    「快捷菜单」卡也并入外观页。它的页内标题行保留（与原版设置子页
    的页内顶栏同性质，非浮层栏）。
    ③托管原版设置页：入口直达后底座就是原版 SettingsRoute 本体，
    其自带 chrome 与统一标准同源（子页转场即基准本身）；进入/退出
    走壳层覆盖页统一转场，下层视差压暗同口径。开关接线：外观页
    「顶栏真渐进模糊」与材质档写 AppMaterialSettings，
    CourseScheduleTheme 据此给 ProgressiveBlurTopBar 提供
    LocalUseFakeProgressiveBlur / LocalMaterialNoneEnabled——清单侧
    新顶栏与原版页顶栏读同一组 Local，改设置两侧同时生效（已代码
    核对注入点 Theme.kt:204-205）。

### 未动 / 例外
- 已真机确认的任务页滑动/拖动/全屏机制零改动（QingdanSwipeRow /
  QingdanSwipeSettings / TasksPage 手势链未动；TasksPage 仅新增可选
  参数 topBarScrollBehavior，默认 null 时行为不变）。
- 性能预期口径：页签/覆盖页转场期间壳层玻璃面（底栏、顶栏、菜单、
  壳层弹窗）零逐帧重采样（冻结快照，落定重绘一次）；背景采样纹理
  面积减半；菜单打开不再有 N 颗胶囊玻璃面错峰逐个动画；落定状态
  只有当前页一页在绘制（闲置页停绘）。内容层全分辨率逐帧录制保留
  （页面动画本体需要，未动）。内存因四页保活上升（用户已接受）。
- 天气详情页的定位权限流走原版 WeatherStore/助手卡既有链路，本页
  只托管展示；课表外观自定义、课前提醒调度引擎等既有例外不变。

## v0.2.3.1（versionCode 17，紧急热修，2026-11-28）

产物 `qingdan-nexio-step1-0.2.3.1.apk`（7,246,114 B，sha256
3b0e72df2f9744510aea1ccded368604316e3eece187754a1b625409e877f9a1，
证书 7b69bf55… 与前版一致，aapt2+apksigner 已验）。debug + release
均构建成功。**未真机测试**（本机无设备），根因为代码定位 + 用户症状
（冷启动不切页也全灭）双向印证。

### 故障与根因（v0.2.3 壳层改造引入，真机全灭）

用户反馈：除底栏外所有页面点不动、滚不动；不切页、冷启动停在初始页
也一样；页面互相叠印、切页像卡在中间态。

**元凶：覆盖页压暗层常驻吞触摸**（QingdanShell 内容层内、页签栈之上）：
该 Box 全屏常驻，绘制靠 `skipDrawWhen { overlayProgress <= 0 }` 关掉，
指针靠 `.consumeAllPointers()` **无条件**在 Initial pass 消费全部
PointerInputChange。而 skipDrawWhen（SkipDrawWhen.kt）只挡 draw、
不挡布局与 hit test——于是这层从第一帧起就以全屏尺寸参与命中测试：
页面里 clickable 的 awaitFirstDown(requireUnconsumed) 与 LazyColumn
的拖动检测（要求 Initial pass 的 down 未被消费）全部被它毒死。
底栏在内容层之外、绘制在后，故独活，与症状完全吻合。

同源隐患两处：①转场压暗层同款写法（skipDraw + 无条件消费，转场期
存在）；②保活栈闲置/离场页的 consumeAllPointers 包装——消费标记是
事件级的，同屏当前页的手势检测会被殃及。叠印/卡中间态则来自转场
Animatable 驱动（tabProgress/角色/graphicsLayer 平移压暗）在被打断
或状态残留时把两页半截状态留在屏上。

### 修法（整套回退，稳优先）

- **页签转场驱动整套拆除**：tabProgress / transitionFrom / TabRole /
  tabLayer / goToTab 内的 Animatable 协程全删。goToTab 只改 tab 与
  visitedTabs，切页即时显隐、无任何中间态，快速连点也不可能残留。
- **保活改硬隔离**：新 tabPageLayer——当前页原位；非当前页在 layout
  期整体平移到屏幕左侧外（−2 倍宽），bounds 不与任何屏幕触点相交，
  整棵子树不进入 hit path（不是「消费掉」，是根本不参与命中测试），
  叠加 skipDrawWhen 停绘防透出。页面照常用全屏约束测量组合，滚动
  位置/Pager 页码等内部状态全部保留。课表保活、今日 Pager 落点
  （pageCount 预置 + 成为当前页时 snapTo 今天）等 0.2.3 修复不依赖
  转场，原样保留。
- **压暗层改为按需存在**：删 overlayProgress 驱动与页签栈视差平移；
  压暗 Box 只在 overlayKey != -1（覆盖页真正打开）时才组合，盖下层
  并拦截触摸，关掉即整层消失，不留常驻命中面。
- **玻璃冻结置闲置**：glassFreezeHolds 再无持有者（转场/覆盖页驱动
  都已拆除），FreezableBackdrop 永不冻结，壳层玻璃回到 0.2.2 的实时
  采样口径。背景层半分辨率录制（纯绘制优化、与触摸无关）保留。
- 覆盖页 AnimatedContent 转场（QingdanAnimSettings.transition，
  0.2.2 沿用至今的那套）保留未动；其内容都是整页覆盖、进出有明确
  起止，不常驻、不与页签页同屏共存。
- 任务页滑动/拖动/全屏机制零改动（同前版口径）。

### 取舍明说

- 页签切页动画（平移/视差/压暗）**整项回退**，切页无动画（即时切换）。
  外观页里的动画样式/速度设置今后只作用于覆盖页转场，页签不再读它。
- 「转场期玻璃冻结」性能优化随驱动一并闲置，底栏/顶栏玻璃恢复逐帧
  实时采样（0.2.2 口径，当时真机可用）。

## v0.3.0（versionCode 18，2026-11-28）：搬家一次到位——清单进原宿主（评估步骤 0–5 全落地）

产物 `qingdan-nexio-step1-0.3.0.apk`，7,262,486 B，sha256 dafd9a67e7c7225e80620874c9c2a6e23b8952ef97859a51a17f9708efc0d6e5，
证书 7b69bf55…（保全密钥，与 v0.2.3.1 起一致，覆盖安装数据不丢）。**未真机测试**（代码层自查 + 双构建通过）。

### 步骤 0：点亮原宿主（沿用阶段 0+1 已落地部分）
- StatsReporter 公开入口 reportActive/reportInstallOnce 改无操作（内部实现仅留 commonTest）；MainActivity 里
  统计触发的 LaunchedEffect 已删。IosAppEntry 的两处调用随之无害。ensureDeviceId 仍被 AiClient/FeedbackClient
  用（用户主动发起的请求带 device_id，非统计上报）。
- 隐私引导：MainActivity.onCreate 在 PrivacyConsent.refresh() 前预置 setConsented()（官方 API），
  跳过原作者政策文本引导；同意状态在本 fork 只门控主界面，上报已死、无外发。
- 课前提醒引擎随原 MainActivity 初始化链生效（CourseReminderHelper.startReminderService +
  IslandNotificationHelper.init）：**用户真实课表在共享库里，课前提醒可能从此真响**，设置开关仍可控。

### 步骤 1：弹窗挂根宿主（阶段 1 已验证，本版保留）
- todayDayExtraContent 槽位链（CourseScheduleApp → State → MainContent → TodayScreen.dayExtraContent），
  QingdanHostDayTasks 在宿主 Scaffold 子树内组合 TaskEditSheet → DialogLayout(renderInRootScaffold=true)
  挂根 NexioPopupHost，盖住底栏。数据同一 QingdanRepo。

### 步骤 2：清单主 tab 接入
- 新槽位 CourseScheduleApp.qingdanTabContent: (@Composable (GlassBackdrop) -> Unit)?（参数 = 宿主
  overlayGlassBackdrop），State 同名字段，MainContent pager 页体分支 `qingdanTabIndex ->` 渲染。
- androidApp 新文件 QingdanTabContent.kt：TasksPage 原样搬入（滑动/拖动/编辑器/日期面板零改动），
  自带原版口径顶栏（ProgressiveBlurTopBar + CollapsibleTopAppBar，标题「清单」+ 加号新建）；
  TaskEditSheet 组合在页体子树内 → 同样挂根宿主弹窗层。专注入口跳 AppRoute.QingdanFocus。
- 过滤状态改由 ui-shared 的 QingdanMenuBridge.currentFilter 唯一持有（页内清除与菜单点选天然同步）；
  清单快照（id/名/未完成数）经 SideEffect 同步给菜单；跨页签请求（新建任务/管理清单）走桥的
  pending 标志，LaunchedEffect 消费清位——**序号方案在自查中被否**：页体从未组合过时序号初值
  会吞掉待处理请求，pending 标志在首次组合时也会被 LaunchedEffect 读到，不丢。
- 「管理清单」为页内全屏浮层（自带顶栏 + 返回），本页注册 NavigationBackHandlerFor 先消费返回。

### 步骤 3：底栏三页签 + 长按菜单移植
- ScheduleBottomBar：tabCount 1(排班)/3，液态与非液态两档都插入中间页签（ListView 图标 +
  CommonStr.tasks「清单」，i18n 新增 tasks/mine 两条）；圆钮图标参数化 actionIcon（默认齿轮），
  MainContent 传 Contacts 图标 + 文案「我的」，点击跳 AppRoute.QingdanMine。PublishNativeBottomBar
  同步 3 页签与标签、末位动作改跳 QingdanMine。
- 页序契约：State 新增 qingdanTabIndex（rail −1 / 手机 1）与 scheduleTabIndex（rail 1 / 手机 2）；
  mainPagerPageCount 手机 2→3；pageBehindHasWallpaper 改 `currentPage <= scheduleTabIndex`；
  forcedDark 改走 scheduleTabIndex（rail 等价、手机正确）；FAB 的 when、OverlayLayers 开洞预览
  页号、PublishNativeTopBarButtons 的 scheduleDelta（2f，手机形态）全部对齐。rail 字面分支未动。
- selectedTab 存档迁移：CourseScheduleApp 在 selectedTabState 建好后一次性迁移（app_preferences
  标志 qingdan_tab_order_v2）：存量值 1（旧义课表）→ 2（新课表位）；新装默认「课表主页」落 2。
  实际存量近乎不存在（原宿主从未作入口运行过），属防御性迁移。pendingMainTab 的
  「pending==2 → 设置」特判删除（旧页序遗留，全仓无发送方），统一按 pager 页号收口。
- 长按菜单整段移植为 ui-shared 的 QingdanTabMenu.kt：观察器挂 MainContent 底栏容器 Box
  （Initial pass 只观察不消费 + onGloballyPositioned 回报 qingdanBarOrigin）；几何换宿主公式——
  胶囊 = 宽×0.21×3（nexioui BottomBarDefaults.TabWidthFraction=0.21 与液态档同值，已核），
  「胶囊+10dp+56dp」整组居中求左缘。胶囊簇/胶囊/玻璃配方（QingdanGlassCapsule，
  ScheduleSoftGlassStyle + SOFT_GLASS_LIVE_SHADER）逐项照搬壳版，渲染点在 CourseScheduleApp
  的 Box 里（原版浮层之上、路由子页之下）；菜单项：今日（专注/回今天=scrollToTodayTrigger/
  打开月历=todayJumpToDateTrigger 走原版跳日期/新建任务走桥）、清单（桥快照）、
  课表（weekPageState.animateTo 跳周/showAddDialog/导入走 AppRoute.ImportExport）。
- 点选入口 State.handleQingdanTabClick：吞 suppress click / 再点当前页签开菜单 / 切页顺手关别页签菜单。
- 移植加固一处：settle 无条件置 suppress 是壳版原样，但松手在簇上方时 press 被取消、click
  不跟来，suppress 会残留吃下一次点按——观察器在每次新按下时清掉过期 suppress
  （click 只在松手帧派发，不会迟到下一次按下之后，清得安全）。
- 首次提示气泡一并移植（QingdanMenuPrefs 与 androidApp 的 QingdanNavHint/QingdanMenuSettings
  同存储同键，互通）。

### 步骤 4：返回链 + LAUNCHER 切换
- 分级返回（宿主底座层，注册于 QingdanTabMenuOverlay）：菜单开 → 关菜单；有路由子页时不启用
  （出栈归 AppNavHost/子页 handler）；清单过滤 → 清过滤；不在今日 → 回今日；皆无则不启用、
  放行宿主默认。弹窗/子页/课表详情等自带 handler 注册更晚、优先级更高，与壳版链等价。
  清单管理浮层的返回由页体自己的 handler 处理；编辑弹窗走 DialogLayout 自带 handler。
- Manifest：LAUNCHER 从 QingdanActivity 移到 MainActivity，并给 MainActivity 加清单图标
  （@mipmap/ic_qingdan / ic_qingdan_round，用户选定的 A2 图标不丢）；QingdanActivity 保留声明
  （仅 MAIN、无 LAUNCHER）作一版回退。aapt2 已验：launchable-activity = MainActivity。
- 新增路由 AppRoute.QingdanMine/QingdanAppearance/QingdanLists/QingdanFocus（id 为持久化契约，
  只增不改）+ AppRouteContent 四分支 + androidApp QingdanRoutes.kt（DocumentPageScaffold 原版
  顶栏包装；外观页自带页头只给不透明底）。TabletSettingsScreen 的兜底 when 补四分支进
  「全屏路由无右栏实现」组（穷举检查要求；Android 平板右栏走宿主注入的 AppRouteContent，不受影响）。

### 步骤 5：白捡功能代码层验收（原宿主原生，壳时代结构性缺失）
- 拖动调课：MainScheduleScreen 在真宿主内运行，浮动卡/交换飞行在 OverlayLayers 的
  HostedOverlay 体系内（floatingCardVisible/swapFlightVisible）——可用（待真机验）。
- 课程详情 morph：State.detailMorphStarted + 快照机制为宿主原生链——可用（待真机验）。
- 粘贴飞行动画：OverlayLayers 内粘贴飞行几何/缩放代码在位——可用（待真机验）。
- 「更多-自定义」开洞编辑页：CustomizeScheduleScreen 由 OverlayLayers 托管、showCustomizePage
  由课表页内入口置位——可用（待真机验）；**v0.2.4 原计划的「外观编辑页移植」就此作废**（原生已有）。
- 时间轴视图：ScheduleViewMode + TimelineScheduleView 在课表页 chrome 内切换——可用（待真机验）。
- 壁纸：共享壁纸层 + 课表/今日采样链为宿主原生；手机端显隐条件已按新页序修正为全程显示——可用（待真机验）。

### 死代码（本版保留、下版清理）
- QingdanShell.kt（1347 行：QingdanActivity、壳版 QingdanBottomBar、壳版 MenuChipsCluster/
  observeTabMenuGesture/MenuItem、壳的页签保活栈 tabPageLayer 与分级返回）——不再是入口、整套停用。
- QingdanTodayTab.kt（422 行；DayTasksSection 已被 QingdanHostDayTasks 复用，其余壳版今日页停用）。
- QingdanScheduleTab.kt（759 行，壳版课表托管层）、QingdanSettings.kt（壳版设置枢纽）、
  QingdanGlass.kt 的 FreezableBackdrop（0.2.3.1 起已闲置）、QingdanAnimSettings 的壳转场部分、
  壳的 QingdanMonthPickerDialog（新家用原版跳日期替代）。
- 仍在用勿删：QingdanPages/QingdanData/QingdanSwipeRow/QingdanDatePanel/TaskEditSheet/
  QingdanAppearance/QingdanSchedule（数据层与页面资产已搬进新家继续服役）。

### 构建注记
- release 第一遍因构建中途改源码（自查加固）增量状态不一致失败；源码定稿后第二遍
  BUILD SUCCESSFUL（14m43s）。教训同前：构建期间不要改源码。
- 已知例外：鸿蒙原生宿主形态（ArkUI 画底栏）下长按观察器无挂载点，二级菜单不可用
  （点选走 onMainTabSelected 原路）；Android 形态不受影响。

## v0.3.1（versionCode 19，2026-11-29）：任务编辑页三项瘦身（用户真机看 0.3.0 编辑页后提）

产物 `qingdan-nexio-step1-0.3.1.apk`，7,278,870 B，sha256 0839be81a406098999a021365b4cde28079fc3b0366aec9f54491c54754b8e07，
证书 7b69bf55…（保全密钥，覆盖安装不丢数据）；aapt2 已验 launchable-activity 仍为原版 MainActivity。
**未真机测试**（debug+release 双构建通过、verifyMigrations 通过、代码层自查）。

### 【1】去掉编辑页正文「时间」「重复」chips 行
- TaskEditSheet 滚动区删掉 CompactRow("时间") 与 CompactRow("重复") 两整行。
  日期/时间/提醒/重复的唯一入口回到顶部日期行 → QingdanDateSheet（面板内三行卡
  时间/提醒/重复齐全，onConfirm 回写 dueDate/dueTime/reminderOffset/repeatRule 不变）。
  其余行（清单归属、优先级工具栏、标签、子任务、备注）零改动。

### 【2】课程关联改小按钮 + 独立关联页（带关联类型）
- 正文课程 chips 墙删除，换一个小按钮（Months 图标 + 课表色点 + 文案，surfaceContainerHigh
  圆角 10dp）：未关联显示「关联课程」，已关联显示「课程名 · 类型」；点开新组件
  QingdanCourseLinkSheet（新文件，与日期面板同款 BlurBottomSheet：同层级、同转场、
  同 session 保活口径，顶栏 ✕ 取消 / ✓ 确认，取消不回写）。
- 关联页结构：「不关联」单选行（解绑时类型一并清）→ 选课后出现「关联类型」chips
  （笔记/作业/备忘录/提醒，单选）→ 课程列表（LazyColumn，颜色点与原 chips 同源
  course.colorRes，副行显示 教师 · 教室）。交互定版：点课程行即给类型默认落「作业」
  （最高频用途、少点一次，chips 高亮口径与默认值一致，随时可改）；✓ 时若有课无类型
  兜底 homework，不会出现「有课无类型」的半成品状态。
- 数据层：qd_task 加 `link_type`（schema 6→7：先 generate 出 databases/6.db 基线，
  6.sqm 单条 ALTER ADD COLUMN 可空 TEXT，verifyMigrations 随构建通过；生成 impl
  version=7 已核）。QdTask.linkType（String?，null 未分类）；QdLinkType 常量
  note/homework/memo/reminder + 中文 label；insert/update/restore/seed 四处写口齐补；
  clearTaskCourse 解绑时顺带清 link_type（防重关联时旧类型复活，联动仍按 course_id）。
- 卡片课程小标签：三处 TaskRow 调用点（清单页 SwipeTaskRow、拖动浮层、今日页
  DayTasksSection）改走 qdCourseChipLabel(课程名, linkType)：已分类「课程名 · 类型」，
  未分类只课程名。课程详情页「该课待办」区不带课程 chip（在课程页内），零改动。

### 【3】删编辑页底部「删除任务」按钮
- 滚动区底部红色删除块整段删除，底部只剩原有 8dp 收尾 Spacer，无空洞。
  删除路径不变：任务行左滑删除 + 4 秒撤销。TaskEditSheet 的 onDelete 参数保留
  （三处调用点签名不动，参数暂未使用），下版清理死代码时一并摘。

### 构建注记
- release 第一遍失败、第二遍成功（与 v0.3.0 同款增量状态不一致；源码未在构建间改动，
  第二遍全程 12m32s 成功）。教训重申：release 首遍失败先原样重跑再下结论。

## v0.3.2（versionCode 20，2026-11-29）：用户真机反馈十项（菜单底色/标签/清单选择与管理/去更新/键盘/编辑页布局/露钮点击/时间视图/入口迁移）

产物 `qingdan-nexio-step1-0.3.2.apk`，7,311,614 B，sha256 `9232b43573be29199a069826fba4fb1ac93fff29254bb786ba4035762b63796c`，
证书 `7b69bf55…`（与 0.3.0/0.3.1 一致，可覆盖安装），launchable-activity 仍为原版 MainActivity。
debug/release 均一次通过。未真机测试（构建侧自验：aapt2 包名/版本/入口 + apksigner 证书）。

1. **二级菜单加底色**（ui-shared QingdanTabMenu.kt）：现状玻璃胶囊 containerColor 透明度过低且
   glassEffectsOn 时 onDrawSurface 为 null（根本没底）。改：QingdanGlassCapsule 底色 alpha
   0.4→0.82（浅）/0.85（深），onDrawSurface 改为恒绘制（softglass 绘制序为 背景采样→
   onDrawSurface→内容，底色垫在文字之下、玻璃模糊保留）；胶囊簇背后另加一层
   surface alpha 0.45 的 22dp 圆角底衬（随簇缩放/淡入）。提示胶囊共用同一容器、同步生效。
2. **标签更好用**：数据层加 `QingdanRepo.createTag(name)`（颜色按现有标签数在 QdPalette 轮换，
   同步返回新标签供当场选中）+ Qingdan.sq 加 `setListSortOrder`（仅查询、无 schema 变更）。
   编辑页标签行：已有标签 chips 多选（选中高亮）、已选稳定排到行首汇总、「＋ 新建」就地输入
   当场建并自动选中（同名已有则直接选中那个，不离开编辑页；新建先落本地 extraTags 与 Repo
   refresh 合流）。清单页过滤：新增 TagFilterSheet 多选面板（每标签带当前清单作用域内任务数），
   列表头有「标签筛选 · 已选 N」入口，激活后有过滤条列出已选标签、点整条一键清；语义为
   任一命中（OR）。现状此前无标签过滤，本项为全新增。
3. **清单归属选择面板**（新文件 QingdanListPickSheet.kt）：编辑页清单行点开 BlurBottomSheet
   （与课程关联页同款保活口径），当前清单置顶+高亮+「当前」注记，每行颜色点+名称+任务数，
   一点即换即关；替掉原正文内联 FlowChips 展开块。
4. **清单切换与管理**：切换面板 QingdanListSwitchSheet（QingdanTabContent）——智能视图
   （全部任务+未完成总数）/全部清单（颜色点+名称+未完成数，当前高亮）/末尾管理入口；
   入口见第 10 项（左上角按钮为主、页内视图条为次）。顶栏标题跟随当前视图。
   管理页 ListsPage 重写：行内「编辑」按钮开 ListEditSheet（改名自绘输入/改色调色板/任务数/
   删除两段确认），长按拖动排序（本地序 + Repo.reorderLists 落库，拖中禁列表滚动、吞尾随点击）。
   **删清单的现行数据层规则（未新发明）：`qd_task.list_id` 为 ON DELETE CASCADE——删清单会
   连同其下全部任务一并删除**，删除确认文案明示这一点；旧 UI 此前只对空清单露删除且无确认。
   Repo 补 updateList 接线（updateList 查询此前已有、Repo 未接）。
5. **彻底去掉原版更新**（关掉的调用点共 5 处）：①CourseScheduleAppMainContent 移除 UpdateDialog
   组合（每日自动检查 + 读缓存弹「有新版」窗的唯一入口；注意它即使不发新请求也会读旧版缓存
   has_update/latest_tag 弹窗，故必须整段移除而非只关检查）；②MainActivity 给 CourseScheduleApp
   传 `showUpdateSettings = false`（宿主自带开关，设置页「应用更新」入口整体不渲染，平板设置同源）；
   ③SettingsSearch 摘掉「应用更新/检查更新」两条索引；④AndroidUpdateController.checkForUpdate
   恒 `(false, null)`、resolveApkUrl 恒 null（即使有残存路径走到控制器也不发请求/不给下载地址）；
   ⑤UpdateChecker.checkForUpdate 在源头短路恒 `(false, null)`（原实现改名 checkForUpdateLegacy
   保留备查），其 resolveApkUrl 首行恒 null。天气/WebDAV/教务导入等网络功能未动（不共用这条链）。
   UpdateSettingsScreen 页面本体保留（入口已隐藏+控制器已短路，纵深防御；下版死代码清理可摘）。
6. **键盘遮挡编辑面板**（nexioui BlurBottomSheet 共用容器，根因）：宿主 targetSdk 35+ 后
   adjustResize 不再缩窗，窗口/容器高度恒全屏；容器原只有卡片内侧一处 imePadding——只垫高
   卡内内容，既不抬卡片底边也不缩卡片高度，键盘弹起时面板下半截（工具栏/子任务）落在键盘
   之后。改（BlurBottomSheetContent）：组合期读 WindowInsets.ime 高度；根层全屏 Box 加
   imePadding（卡片底边落在键盘顶边）；卡片 heightIn max 改为 窗口高−键盘高（detent 展开
   范围同源收缩，内部滚动区变矮但全够得着）；卡内原 imePadding 摘除防双重内缩；键盘弹起时
   卡片的状态栏让位下移 offset 置 0（否则底边被再推回键盘后）。键盘收起全部恢复原状。
   日期面板/课程关联页/清单选择页等所有 BlurBottomSheet 同容器受益。平板版
   BlurBottomSheetTablet 是独立形态实现，本次未动（手机不走它）。
7. **编辑页属性区置顶**（TaskEditSheet）：日期行从固定区移入滚动区最顶，其下依次是优先级
   （四档 chips：无/低/中/高，点选直达，替掉原工具栏的循环胶囊与清单行右侧的优先级文字）
   与标签行（常显，不再靠工具栏 # 开关），再往下才是标题→备注→关联课程→子任务。打开面板
   不用翻即可一次设完日期/优先级/标签。底部工具栏只剩子任务开关与专注入口；
   showTags 状态与 ToolbarTextIcon 随之退休（后者留作未用警告，不影响构建）。
8. **滑动露钮点不动**（QingdanSwipeRow，根因）：两排动作钮绘制在手势节点之下，而手势节点
   fillMaxWidth 盖满整行（含露钮条），每次按下先进它的 awaitEachGesture 状态机，下层按钮的
   clickable 拿不到完整点击（此前只验了滑动、没验露钮点击，故一直没暴露）。修法不动手势层：
   行滑开落位后（isOpen && !gesturing && !占位 && 非他人拖动期），在最上层按与可见钮完全
   相同的位置/尺寸（两侧 Row，start/end 各 8dp、46dp 圆、8dp 间距）补透明命中盒，点中直接
   走原 onAction。点行本体收起、滑回收起、4 秒删除撤销、长按拖动排序均走原路径、未动。
9. **时间智能视图**（QingdanData 新增 QdTimeView；过滤值 `qdview:today|tomorrow|next7`，
   与 UUID 清单 id 不撞、不落库）：口径——今日=截止今天 + 已过期未完成（视图内已过期组排
   最前、沿用现行过期分组样式）；明日=截止明天；最近七天=[今天, 今天+7) 到期、不含过期；
   无日期任务不进时间视图；除今日的过期部分外不分完成状态（与清单视图一致）。
   TasksPage 作用域按谓词过滤、过滤条显示「视图：今日 ✕」；切换面板三行带未完成计数
   （与现有计数同口径）；编辑器 defaultListId 只认真实清单（时间视图下新建不串清单）。
10. **视图入口迁移**（第 4/9 项入口修订）：清单页顶栏左上角加视图入口按钮（ListView 图标，
    与右上角「+」对位，CollapsibleTopAppBar.startAction）→ 打开切换面板（主入口）；
    页内首行视图条保留为次入口；顶栏标题点按原本就未接面板（无此入口）。长按二级菜单
    （QingdanTabMenu 清单页签）摘掉「全部任务/各清单/管理清单」三类切换条目，只留
    新建任务 + 列表/看板/四象限三个显示模式占位（后两仍灰置「即将推出」）。
    QingdanMenuBridge.lists 快照自此无菜单消费者（TabContent 仍在写，无害，下版清理可摘）。

### 构建注记
- 中途 UpdateChecker 短路曾用「return + @Suppress 注解贴在 return 表达式上」的写法，
  破坏了 try 块内的智能转换（JsonObject? 一串报错）——教训：短路改走「恒值短函数 +
  原实现改名保留」，不要往表达式上贴注解。
- 本版改动面含 nexioui 源码（BlurBottomSheet）：复合构建直接生效，无需发版。

## v0.3.2.1（versionCode 21，2026-11-29）：热修——选择清单面板高度 + 编辑页顶部合并行

产物 `qingdan-nexio-step1-0.3.2.1.apk`，7,311,614 B（与 0.3.2 恰好同大小，
但 sha256 不同、aapt2 versionCode=21 已核，非假包），sha256
`4aa6cd4f0d257ab76b7de9b3e872501657b0291e0fe2daf82f99dd9b7d1e36bb`，
证书 `7b69bf55…`（与 0.3.0/0.3.1/0.3.2 一致，可覆盖安装），launchable-activity
仍为原版 MainActivity。debug/release 均一次通过。未真机测试（构建侧自验：
aapt2 包名/版本/入口 + apksigner 证书）。

1. **选择清单面板默认太低（QingdanListPickSheet，用户真机截图）**：
   - 根因不在面板自身：面板内容本是自然高度（一行不藏地量），但 BlurBottomSheet
     容器把卡片按「状态栏高 + 5dp」整体下移（上游半屏态底边溢出屏幕的设计，
     仅键盘弹起时归零），卡片底部约 35dp 落在屏幕之外；面板底部 padding 只有
     18dp < 下移量，最后一行被屏幕底边裁掉约半行——截图里 3 个清单只露两行半，
     必须手动滚动才顶得出来。弹层宿主是全屏约束、detent 收起态走自然测量，
     均已排除。
   - 修法（只动面板层，不碰共用容器）：①内容 Column 加 heightIn 封顶 =
     可用高度（窗口高 − 键盘高）× 0.85，少时仍是内容高度、多时封顶后超出滚动；
     ②底部 padding 改 18dp + 新增共享 helper `sheetBottomOverflow()`
     （QingdanListPickSheet.kt：键盘弹起时 0、否则 状态栏高 + 5dp，与容器下移量
     严丝合缝、与 0.3.2 的 IME 口径不冲突），最后一行永远完整落在屏幕内。
   - 同批面板同口径核查：**视图切换面板 QingdanListSwitchSheet** 与 pick 面板
     完全同构（自然高度 + verticalScroll + 底部 18dp），同病——末行「管理清单」
     同样会被裁，已同改（85% 封顶 + 底部补 overflow）。**课程关联页
     QingdanCourseLinkSheet** 是另一套策略：固定高度（未展开 = 窗口高 × 0.56、
     展开 fillMaxHeight）+ 内部 LazyColumn 滚动，不存在「默认太低」，但末尾
     spacer 只有 10dp < 下移量，滚到底时最后一行同样被裁约 25dp——高度策略
     未动，仅把末尾 spacer 改为 10dp + sheetBottomOverflow() 同口径补齐。
2. **编辑页顶部合并行（TaskEditSheet，用户纠正 0.3.2 第 7 项的布局理解）**：
   0.3.2 做成了清单/日期/优先级/标签纵向四行，用户定的口径是横向并行。改：
   固定区改为一条横向滚动条——清单选择（色点+名+▾，点开选择面板）在左，
   竖分隔后是优先级四档紧凑 chips，再竖分隔后是标签 chips（已选排前）+
   「＋ 新建」，就地新建的输入（定宽 110dp）与添加/取消也在这行内完成，
   一行放不下横向滑、不拆多行；日期行保持独立大行紧随其后（内容/行为原样，
   从滚动区移入固定区）。滚动区自此从标题开始；原优先级/标签两个 CompactRow
   及其定义一并删除。清单行原先的 fillMaxWidth 撑满改为按内容宽（横排段落）。

## v0.3.2.2（versionCode 22，2026-11-29）：热修——顶行优先级/标签各收成一个小按钮

产物 `qingdan-nexio-step1-0.3.2.2.apk`，7,311,614 B（与 0.3.2/0.3.2.1 恰好
同大小，但 sha256 不同、aapt2 versionCode=22 已核，非假包），sha256
`aea3910dca9d687dd536f8219ac7a8065f8511f3d3504fd2758f62131f6e9baa`，
证书 `7b69bf55…`（与 0.3.0–0.3.2.1 一致，可覆盖安装），launchable-activity
仍为原版 MainActivity。debug/release 均一次通过。未真机测试（构建侧自验：
aapt2 包名/版本/入口 + apksigner 证书）。

- 只动任务编辑页顶行（TaskEditSheet）+ 标签数据层补方法，其余零改动。
  用户反馈：0.3.2.1 的横向合并行虽并成一行，但优先级四档 chips 与标签
  chips 全摊开仍不好看，要求各收成一个小按钮、选项进面板。
- **顶行最终形态**：[清单选择 ▾][优先级 ▾][标签 ▾] 三个同款紧凑小按钮
  （新 helper MetaActionButton：surfaceContainerHigh 浅底 + 10dp 圆角 +
  紧凑内距；清单钮也换上同款外壳），一行放完、不再横向滚动；日期行保持
  第二行不动。SelectChip、MetaDivider 随之退休删除。
- **优先级小按钮 + 小面板**：按钮 = 色点（未设灰点）+ 文案（未设「优先级」、
  设了「低/中/高优先级」）+ ▾。点开 QingdanPrioritySheet（TaskEditSheet 内
  私有组合，与选择清单面板同款 BlurBottomSheet 口径：保活退场 + 打开快照、
  内容 85% 封顶、底部补 sheetBottomOverflow()）：四档单选行（色点 + 全称 +
  当前档高亮带「当前」注记），点任意一档即回写并关面板。
- **标签小按钮 + 标签面板**：按钮文案口径——未选「标签」；恰选 1 个显示
  该标签色点 +「#名」；选 ≥2 个显示「N 个标签」。点开新文件
  QingdanTagSheet.kt（同款 BlurBottomSheet 口径），面板内一站式：
  ①选择：点行多选/取消（淡主色底 + ✓），面板不关可连选；
  ②新建：顶部「＋ 新建标签」展开行内输入，建完当场选中（同名已有则直接
  选中那个，判定在 TaskEditSheet 的回调里，与 0.3.2 同口径）；
  ③管理：每行带「改名」「删除」——改名进本行内联编辑（输入 + 保存/取消）；
  删除进本行两段确认（红底行，文案「删除「名」？仅解除任务关联」）。
  管理入口仅当调用方传了 onRenameTag/onDeleteTag 才出现（宿主预览与已退休
  壳层没传，只保留选择/新建）。
- **数据层补方法**：Qingdan.sq 新增 updateTag（改名）与
  deleteTaskTagsByTag（按标签清关联）两条查询（无表结构变更、无迁移）；
  Repo 新增 renameTag / deleteTag——删标签走事务：先显式清 qd_task_tag
  里该标签的关联行、再删 qd_tag 本行，不单靠外键 CASCADE；任务一条不动。
- **编辑页本地即时覆盖**：TaskEditSheet 新增 onRenameTag/onDeleteTag 两个
  可选回调（QingdanTabContent 已接 Repo）；改名/删除先落本地覆盖
  （tagOverrides 按 id 存改名后对象、deletedTagIds 记删除 id、并同步摘掉
  selectedTags/extraTags），面板与顶行按钮立刻见效，不等 Repo refresh；
  effectiveTags 计算随之从内容区上移到函数级，顶行与标签面板共用同一份。
  原顶行内的就地新建输入（creatingTag/newTagName 状态）随 chips 墙一并移除，
  新建统一进标签面板。

## v0.3.3（versionCode 23，2026-11-29）：平板适配对齐——清单进 rail + 展开态二级导航 + 面板切平板容器

产物 `qingdan-nexio-step1-0.3.3.apk`，7,327,998 B，sha256
`877733bebecf35bdbd4864afdb0d36fa01ee9fbdbd8cafb8f32c1ec817b8e862`，证书
7b69bf55…（aapt2 复验 versionCode 23 / versionName 0.3.3、launchable-activity
仍为原版 MainActivity）。debug/release 均构建成功。**未真机测试**（我方无
平板/模拟器环境，平板行为只能靠用户真机验，见文末清单）。

### 1. rail 页号契约（核心）

- `CourseScheduleAppState`：`qingdanTabIndex` 由「rail -1 / 手机 1」改为恒 1，
  `scheduleTabIndex` 由「rail 1 / 手机 2」改为恒 2，rail 页数 5 → 6。
  **0/1/2（今日/清单/课表）自此在手机与平板语义完全一致**——手机存量
  selectedTab 零换算、首启默认（今日 0 / 课表 2）两边同值，这是「不影响
  手机存量用户」的根源；手机 pager 页数仍 3、底栏与长按菜单代码未动。
- rail 新页序：0 今日 / 1 清单 / 2 课表 / 3 设置 / 4 课程管理 / 5 切换课表。
  `CourseScheduleAppMainContent` 的 pager 字面分支随之 2→3（设置）、
  3→4（课程管理）、4→5（切换课表）；rail 的 showBackToNow 由写死 `1 ->`
  改走 `scheduleTabIndex ->`。
- 存量迁移：`CourseScheduleApp` 新增一次性迁移 `qingdan_rail_order_v3`，
  **仅 rail 形态执行**（组合期读 isTabletWidth()）：旧 rail 值
  1→2、2→3、3→4、4→5（0 不变）；手机形态不跑也不消费标志位，折叠屏等
  设备日后以宽屏启动时仍能补跑。0.3.0 的 v2 迁移在其之前先行，互不干扰
  （pre-0.3.0 原宿主从未作入口运行，链式误伤不存在）。顺带修
  `TabletNavSideState.pendingMainTab` 的合法范围 0..4 → 0..5。
- `TabletMainTabPages` 常驻页由写死 {0, 1} 改为入参 residentPages，
  调用点传 {0, scheduleTabIndex}（今日+课表常驻，清单按需组合，与设置同级）。

### 2. 展开态二级导航（rail 自带展开/收缩，不另做常驻栏）

- `LiquidNavigationRail` 重写条目构建：非排班条目 = 六个主页条目（清单项
  图标 ListView、文案 CommonStr.tasks()、inTopBar=true，排今日之后）；
  内部维护 RailNavModel（条目 ↔ 页号 / 二级条目的双向映射），
  TabletNavigation 只认扁平下标，翻译全在本组件内，pager 契约不感知。
- 插入条件：非排班 && 当前页是清单 && 侧栏展开（读 TabletNavSideState.expanded）
  && 桥条目非空。收起（图标轨）与顶栏胶囊形态不插入（二级条目
  inTopBar=false），图标轨不被过滤条目污染。
- 条目来源：`QingdanMenuBridge` 新增 `QingdanRailEntry`（filter/label/
  openCount/icon 语义键/sectionTitle/isManage）与 `railEntries` 快照，
  由 QingdanTabContent 的 SideEffect 与 lists 快照同处维护，与手机切换面板
  同结构同计数口径（只数未完成）：「智能视图」组 = 收集箱（按全应用既有
  约定取清单首项，即种子清单；编辑器默认清单同口径）+ 全部任务 +
  今日/明日/最近七天；「全部清单」组 = 其余清单；末尾「管理清单」
  （isManage，走桥的 requestManageLists()，由清单页体既有 LaunchedEffect
  消费）。点选普通条目直接写桥 currentFilter——与手机端同一份过滤状态。
- 高亮：清单页在场时 selectedIndex 落在当前过滤对应的二级条目上
  （filter 找不到对应条目时退回清单主条目）。注意 TabletNavItem 没有
  计数槽位，rail 行只显示图标+名称，未完成数不在 rail 行呈现（手机切换
  面板里照常有）。
- 平板不做长按二级菜单：rail 无挂载点，未自创锚点；手机端菜单零改动。

### 3. 清单页面平板形态（不做二级页、不留空占位）

- 新增 `QingdanTablet.kt`：`QingdanWidthLimited`——平板把内容收进居中
  限宽列（720dp，与原版 DocumentPageScaffold 限宽同档），手机直通不包盒。
- `QingdanTabContent`：根背景保持全幅；内层在平板套
  `LocalPageStartPadding`（宿主提供，含 rail 让位）+ 限宽，任务列表、
  顶栏、管理浮层同列对齐。手机形态不套任何新修饰符（连 startPadding
  都按 isTabletWidth 门控），与 0.3.2.2 逐像素一致。
- `pageContentPadding()`：平板横向 16 → 24dp（原版平板页 20dp 同档），
  手机不变。此函数为 TasksPage/ListsPage/MinePage 共用，今日页内嵌的
  当日任务（embedded 分支自带 PaddingValues）不受影响。
- 四路由（QingdanRoutes）：Mine/Appearance/Lists/Focus 的页体各套
  QingdanWidthLimited（Appearance 背景仍全幅、只收内容列）。
- `TabletSettingsScreen` 右栏四占位取舍：**左栏不设入口、右栏不硬塞**。
  四个清单路由都是自带完整页壳的全屏页，塞进右栏双栏既挤又与页壳冲突；
  改为把四路由加入 paneRouter 的 nativeRouteHandler 转发集（与
  WebImport/AiEduImport/License/PrivacyPolicy 同机制），右栏内任何导航
  到它们的请求都转全局路由开全屏页。Default 兜底里的空 Box 就此不可达
  （仅作未注入宿主的安全网保留），不存在点进去空白的状态。

### 4. 面板切平板容器（12 处）

- 新增 `QingdanSheet.kt`：`QingdanAdaptiveSheet` 按 isTabletWidth() 分支
  BlurBottomSheet / BlurBottomSheetTablet，两容器在清单用到的参数子集
  （show/title/dimBackground/predictiveBackEnabled/startAction/endAction）
  上对齐，且都提供 LocalSheetTopBarMaterial / LocalSheetContentBackdrop /
  LocalBlurBottomSheetContentExpanded，内容代码零改动。predictiveBackEnabled
  是手机容器独有参数，只透传手机分支（平板返回行为与原版平板编辑面板一致）。
- 替换点（12）：TaskEditSheet 本体 + QingdanPrioritySheet、QingdanTagSheet、
  QingdanDatePanel、QingdanCourseLinkSheet、QingdanListPickSheet、视图切换
  面板（QingdanTabContent）、QingdanPages 的标签筛选 / 移动到清单 /
  清单编辑、QingdanSchedulePages 的课程编辑 / 课程详情。
- 暗坑①下移补偿：`sheetBottomOverflow()` 在 isTabletWidth() 时恒返回 0
  （平板容器无整体下移），ListPick / 切换 / 优先级 / 标签四面板与
  CourseLinkSheet 尾部 spacer 自动受益，不会多出假底边距。
- 暗坑②两档高度：平板容器同样内置 detent 状态机并提供
  LocalBlurBottomSheetContentExpanded（nexioui 源码 :328 核实），
  TaskEditSheet / QingdanCourseLinkSheet 的「收起 0.56×窗口高 / 展开
  fillMaxHeight」语义原样成立，展开上限由容器封顶 80% 窗口高；
  课程编辑面板的 0.62 档同理。内容 72dp 顶距与平板容器 74dp 标题栏的
  关系同手机（76dp）口径，未动。
- 已知差异（与原版平板容器同行为，非缺陷）：平板容器无 imePadding，
  键盘弹起时居中卡片可能被键盘压住一部分——原版平板编辑面板同款，
  本版不另做处理，待真机反馈再议。

### 5. 红线自查（手机零回退）

- 页号：手机 pager 页数、页序、selectedTab 语义、默认落点全未变；
  qingdanTabIndex/scheduleTabIndex 在手机取值与 0.3.2.2 相同（1 / 2）。
- 布局：QingdanTabContent 的平板修饰符按 isTabletWidth 严格门控；
  QingdanWidthLimited 手机直通；pageContentPadding 手机仍 16dp。
- 面板：手机分支仍是原 BlurBottomSheet 同参透传（含 0.3.2 的键盘处理，
  那是 nexioui 容器内部实现，未动）。
- 手势/底栏/长按菜单：ScheduleBottomBar、QingdanTabMenu、QingdanSwipeRow
  本版零改动。

### 6. 只能靠用户真机验的平板行为（我方无平板/模拟器）

1. rail 插入清单项后六页切页/转场是否正常，旧存档首开落点（迁移逻辑）；
2. 展开侧栏里清单二级条目的分组、点选切换右侧任务列表、高亮跟随过滤；
   收起图标轨时二级条目消失、顶栏胶囊只剩主条目；
3. 清单主页在平板上的让位/限宽/顶栏对齐，管理浮层同列；
4. 12 个面板在平板上的居中悬浮形态、两档高度拖拽、键盘遮挡程度；
5. 设置双栏下从右栏内触发清单路由（如有入口）是否正确转全屏；
6. 手机形态回归：页序、面板、键盘、滑动/拖动与 0.3.2.2 一致。

## v0.3.4（versionCode 24，2026-11-29）：浮窗高度系统修复 + 视图/标签合并面板 + 删页内两行 + 下拉搜索 + 课节级关联与备注融合

产物 qingdan-nexio-step1-0.3.4.apk，7,346,414 B，
sha256 db1bcf1b228f650178b28471f2b52bc1668b9534ae81cc580b9388e249b784f9，
证书 7b69bf55…（aapt2/apksigner 复验：包名/versionCode 24/0.3.4/
launchable-activity=原版 MainActivity 均对）。**未真机测试**（我方无
真机/平板环境，以下全为代码层自查）。

### 1. 浮窗默认高度系统性修复（用户截图：编辑清单面板删除区被截）

根因三条：①手机容器把卡片整体下移 状态栏+5dp，内容底部 padding 不补
sheetBottomOverflow() 尾巴就沉出屏外；②非滚动自然高 Column 内容高于
容器上限时直接裁切且无滚动可达；③固定比例档（0.56/0.62）太低。
逐面板改前/改后（QingdanListPickSheet/QingdanTagSheet/
QingdanPrioritySheet/QingdanListSwitchSheet 在 0.3.2.1 已是好形态，
核查后未动）：
- 清单编辑 ListEditSheet：底部 padding 20dp → 18dp + sheetBottomOverflow()
  ——自然高短面板默认即完整高度，删除区不再被截（截图原 bug）。
- 移动到清单 MoveToListSheet：裸 Column 无滚动无补偿 → heightIn(max=
  85% 可用高) + verticalScroll + 底部 18dp + overflow。
- 日期面板 QingdanDateSheet：裸 Column（内容约 700dp）→ 同上 85% 上限
  + 滚动 + 底部 14dp + overflow。
- 课程详情（自研）CourseDetailSheet：固定 600dp 上限 → 85% 可用高 +
  底部 18dp + overflow。
- 课程编辑 CourseEditSheet：默认档 0.62 → 0.68，末尾留白补 overflow。
- 任务编辑 TaskEditSheet：默认档 0.56 → 0.68（两档 detent 保留）。
- 课程关联 QingdanCourseLinkSheet：默认档 0.56 → 0.68（随第 5 项重构）。
平板：sheetBottomOverflow() 恒 0、容器 80% 封顶不变；heightIn/滚动对
平板同样生效。容器 detent 机制语义未动。
新增共享口径 sheetAvailableHeight()（QingdanListPickSheet.kt）=
窗口高 − IME 底部。

### 2. 视图切换 + 标签筛选合并面板

QingdanListSwitchSheet 标题改「视图与筛选」，在管理清单行后追加标签
筛选区（标签多选行+计数原样自旧 TagFilterSheet 搬入，含清除全部）；
TasksPage 旧 TagFilterSheet 及其调用整体删除。点选语义不变：切视图/
清单关面板、标签多选不关。状态仍写 QingdanMenuBridge + 既有标签过滤
状态；平板 rail 二级导航不受影响。计数口径与旧面板一致（当前视图/
清单范围内全部任务含已完成）。

### 3. 清单页删页内两行

TasksPage 删除四件：视图条、清单过滤清除条、标签筛选入口行、已选标签
条；正文直接从分组标题开始。QingdanTabContent 顶栏左上角按钮加 8dp
小圆点指示（当前过滤≠全部任务 或 有标签选中时显示，仅点无字）。
TasksPage 签名收口：去掉 switcherLabel/onOpenSwitcher 等参数，新增
searchEnabled（仅清单主页传 true）。

### 4. 下拉搜索（仅清单主页）

LazyColumn 自身 NestedScrollConnection（searchOverscroll）：onPostScroll
在「列表到顶 + 非搜索态 + 非拖动中」累积下拉量，阈值 72dp 触发；
onPreScroll 离顶清零，onPostFling 未达阈值清零。宿主全局 overscroll
未动；拖动态 reorderSession.draggingId 非空时不触发，第一行长按拖动
自查不受影响。搜索框为页面 Box 顶部浮层（AnimatedVisibility，
expand/shrink+fade 对称动画），激活时列表 contentPadding 顶 +54dp 让位；
聚焦延迟 120ms 等动画起势。范围=全部任务全域（忽略当前过滤），匹配
标题/备注/标签名，contains 不分大小写；结果扁平列表（行样式/滑动
同款，拖动关闭），头部显示命中数，无结果空态文案。退出：取消钮/
返回键（NavigationBackHandlerFor）/清空；恢复原分组列表（不做像素级
滚动恢复）。

### 5. 课节级关联 + 备注融合（schema 7→8）

数据：新表 qd_task_session(task_id 外键 ON DELETE CASCADE, course_id,
week, day_of_week, start_section, end_section, PK(task_id, course_id,
week))；迁移 7.sqm 仅 CREATE TABLE，改 .sq 前已生成 1–7.db 基线，
verifyMigrations 构建通过。星期/节次是关联时刻快照，课程事后改节次
不漂移已关联显示。QdTask 加 sessions；loadAll 按 task 分组挂载；
saveTask 事务内先删后插（只写 courseId 一致的行）；restoreTask 补插；
unlinkCourse 事务内连课节行一并清。整课关联（无课节行）行为不变；
今日计数/课前提醒计数仍按 course 汇总，课节任务不漏计。
编辑页：QingdanCourseLinkSheet 重构为两态——选课态（课程列表）/课节态
（已选课程行+更换课程、类型 chips、课节区）。课节区列该课全部有效
周次（selectedWeeks 优先，否则起止周+isActiveInWeek 过滤），点行多选
切换，长按=以最近点选周次为锚连选锚到本行的连续周次（范围选等效），
另有全选/清空；不选=整课关联。✓ 回写三元组 (courseId, linkType,
sessions)。卡片标签三段式 qdCourseChipLabel(name, linkType, sessions)：
单节「第14周周三3-4节」、多节「N 节课」；清单页/搜索结果/拖动浮层/
今日页任务区/编辑页课程钮全部改三段式。
备注融合：桥接走 QingdanMenuBridge 新增槽位 courseSessionContent
（ui-shared 不反向依赖 androidApp）+ 请求位 sessionTaskRequest/
editTaskRequest。原版 CourseDetailSheet 的 CourseDetailCard 在备注区
下方、课程本周有效时调用槽位（onDismiss 已透传，公开签名未变，
MainScheduleScreen/TodayScreen 调用点未动）。MainActivity SideEffect
注入 QingdanSessionTasksBlock：列已关联到该课节（courseId+week 命中）
的任务（勾选切换完成、点行关面板跳清单页开编辑器），底部「＋ 新建
关联任务」关面板→置 pendingMainTab=1 切清单页→QingdanTabContent
消费请求开新建编辑器，预置课程+该周课节+linkType=作业；编辑器
onSave/onDelete/onDismiss 均清预置。跨页切换复用既有 pendingMainTab
机制（两形态清单页恒为 1）。

### 6. 红线自查

- SwipeRow 手势层、底栏、长按菜单：零改动（本版未触 QingdanSwipeRow/
  QingdanTabMenu/ScheduleBottomBar）。
- 迁移无损：7→8 仅加表；包名不变，证书一致，可覆盖安装。
- 构建过程注记：release 首轮构建中途改过 QingdanTodayTab 一行（今日
  页标签三段式），为保产物与最终源码一致又完整重跑一轮 release
  （12 个任务实际执行），交付件 sha256 与最终 release 输出一致。

## v0.3.5（versionCode 25，2026-11-29）：新增两个桌面小部件（单独清单 + 今日聚合）

- 产物 `qingdan-nexio-step1-0.3.5.apk`，7,422,966 B，sha256
  `1996ae79deb2b8ce4b374a4fe7798542eb41668d3475b591332fa0878ccfab05`
  （与 release 构建输出逐字一致），证书 `7b69bf55…`（aapt2/apksigner 复验
  versionCode 25 / versionName 0.3.5、launchable-activity 仍为原版
  MainActivity），可覆盖安装 0.3.4。debug + release 均 BUILD SUCCESSFUL；
  release dex 已验 8 个新类齐全（R8 的 com.haooz.chedule.** 整体 keep 覆盖）。
  **未真机测试**：插件添加/配置/勾选/跨天刷新与 ColorOS 桌面兼容只能用户真机验。
  原版 5 个课表小部件的注册与代码零改动；无数据迁移（只读 + 勾选写 done 两列）。

### 新增代码（包 com.haooz.chedule.qingdan.widget，androidApp 内）

- `QingdanWidgetData`：**数据直查层**。不复用 QingdanRepo（StateFlow + 主线程
  scope 是为 UI 设计的），直接 `SqliteStorage.qingdanDatabase(ctx).qingdanQueries`
  同步查同一个 nexio.db（工厂 onDataSetChanged 在 Binder 线程，同步查是标准
  做法；AndroidSqliteDriver 线程安全）。任务口径：未完成 only（已完成不上墙，
  两插件一致）；单清单排序 = 置顶 → 截止日（无日期垫底）→ 时间；今日任务
  口径同 QdTimeView.TODAY（截止今天 + 过期未完成），过期在前。今日课程走
  `CourseReminderHelper.getTodayCourses`（与原版插件同源，含调休映射）+
  `CourseTimeResolver` 解析时间。全部查询 try/catch 兜底空态，插件不许崩桌面。
- `QingdanWidgets`：共用接线。配置存独立 SharedPreferences
  `qingdan_widget_prefs`（键 `list_<appWidgetId>`，值 = 清单 id 或 `__all__`）；
  `refreshAll(ctx)` = 两 Provider 各 notifyAppWidgetViewDataChanged + 显式
  APPWIDGET_UPDATE 广播重建根视图，无实例跳过；行点击模板 PendingIntent
  （**必须 FLAG_MUTABLE**，IMMUTABLE 会把 fill-in 载荷丢光）；圆圈位图按
  清单色绘制并缓存（描边圆环 + 浅填充，整图是圆、四角透明）。
- `QingdanWidgetActionReceiver`（exported=false）：集合行点击的统一落点。
  圆圈 → 直查写 done=1 + refreshAll（任务从插件消失即反馈，不打开 App）；
  行身 → 启动 MainActivity，带 EXTRA_MAIN_TAB + 可选过滤 extra；过滤指向
  已删除的清单时先校验、回落全部任务。
- **过滤直达链**：`QingdanWidgets.EXTRA_QINGDAN_FILTER` 由 MainActivity 在
  onCreate/onNewIntent 与 EXTRA_MAIN_TAB 相邻处消费（新增私有方法
  consumeQingdanFilterExtra，读掉即清），落到 QingdanMenuBridge.currentFilter
  （FILTER_ALL → null）。这是本版对宿主的唯一改动点（非页面代码）。
- `QingdanListWidgetService / QingdanAggregateWidgetService`：RemoteViewsService
  工厂。服务 Intent 的 data Uri 按 appWidgetId 唯一，否则多实例共用一个工厂。
  聚合工厂单 ListView 四种行（段标题/课程/任务/空态）——**RemoteViewsFactory
  没有 getItemViewType**（那是 BaseAdapter 的），异构回收由宿主按 RemoteViews
  的 layoutId 区分，只需 getViewTypeCount=4。课程行状态在重查时按当前分钟算：
  已结束灰显无卡底、正在上/下一节用 widget_card_active_background 高亮、
  其余 widget_card_background 白卡；色条用课程 colorRes（结束课降 alpha）。
- `QingdanListWidgetProvider / QingdanAggregateWidgetProvider`：根视图拼装
  （标题/计数/日期周次、setRemoteAdapter、setEmptyView、模板、标题区直达）。
  配置的清单被删后回落全部任务。两 Provider 的 intent-filter 除
  APPWIDGET_UPDATE 外加 DATE_CHANGED / TIME_SET / TIMEZONE_CHANGED
  （均属隐式广播豁免名单），onReceive 里 notify + onUpdate 即时跨天重拉。
- `QingdanListWidgetConfigureActivity`：标准配置流程。先置 RESULT_CANCELED，
  选项 = 全部任务 + 全部清单（色点 + 名 + 未完成数），点选存配置 →
  Provider.updateOne 立即首刷 → RESULT_OK。主题用系统 Material Light，
  不拉 App 的 Compose 主题。

### 刷新时机（三层）

1. provider xml `updatePeriodMillis=1800000`（30 分钟）系统兜底；
2. App 内任何任务写操作后：QingdanRepo 的 `io{}` 是全部写路径的汇合点，
   在其 refresh() 之后加了一行 `QingdanWidgets.refreshAll(appContext)`
   （Repo 为此存了 appContext 字段）——只加这一处，没在各写方法散埋；
3. 插件上勾选完成后 ActionReceiver 自刷新；跨天靠日期广播（上）。

### 资源与注册

- 布局 8 个（widget_qingdan_list / aggregate / task_item / course_item /
  section_item / note_item / configure / config_item），行样式复用原版
  widget_background / widget_card_*_background 与 widget_* 颜色（含夜间变体）；
  新增颜色 qingdan_widget_overdue（过期副行红，亮 #E5484D / 暗 #FF7A7E）。
- provider xml 2 个：min 4×2（targetCell 4×2、minWidth 250dp/minHeight 110dp）、
  resizeMode 横竖、previewImage（PIL + Noto CJK 生成的示意 PNG）+ previewLayout
  双写、description 中文。Manifest 新增：2 receiver（label「清单」/「今日聚合」）、
  ActionReceiver、2 service（BIND_REMOTEVIEWS，exported=true）、配置 Activity
  （APPWIDGET_CONFIGURE，exported=true）。
- 本版未动任何页面代码：宿主侧仅 MainActivity 加 consumeQingdanFilterExtra
  与 Repo io{} 加一行刷新（见上），其余全是新增文件。

### 构建过程一处弯路（已纠正）

- 初版聚合工厂误写了 `override fun getItemViewType`（把它当 BaseAdapter），
  debug 编译报「overrides nothing」才发现该方法不存在于 RemoteViewsFactory；
  已删除，异构行靠 layoutId 区分（见上）。除此之外一次通过。

## v0.3.6（versionCode 26，2026-11-29）：细化批——子任务做全 + 文件夹两级 + 批量编辑 + 应用改名「亦尔清单」

产物 qingdan-nexio-step1-0.3.6.apk，7,455,726 B，sha256
09e7238df025b4edd3ec20f1f07de22e8741eb213df780c9e5a242715839e924，证书
7b69bf55…（保全密钥），aapt2 复验：package com.yier.qingdan.nexio /
versionCode 26 / versionName 0.3.6 / application-label「亦尔清单」/
launchable-activity 原 MainActivity。**未真机测试。**

### 数据层：迁移 8→9（无损，verifyMigrations 通过）

- 改 .sq 前先 generateCommonMainNexioDatabaseSchema 生成 8.db 基线
  （databases/ 现 1.db–8.db 齐），再写 8.sqm，三条语句：
  ① qd_task 加 parent_task_id TEXT NULL REFERENCES qd_task(id)
  ON DELETE CASCADE；② 新表 qd_folder(id, name, sort_order, created_at)；
  ③ qd_list 加 folder_id TEXT NULL REFERENCES qd_folder(id)
  ON DELETE SET NULL。
- .sq 同步：insertTask/updateTask 带 parent_task_id；updateList 带
  folder_id；新查询 setTaskParent / setTaskPriority / selectAllFolders /
  insertFolder / updateFolder / setFolderSortOrder / deleteFolder /
  clearListFolder。旧 qd_subtask（检查事项）表与数据零改动。
- Repo：QdTask 加 parentTaskId、QdList 加 folderId、新 QdFolder 类与
  folders StateFlow；restoreTask 抽出 insertFullTask（整行插回：任务行 +
  标签 + 检查事项 + 课节关联），新 restoreTasks（整棵子树、父先于子、
  单事务）；新 moveTaskInHierarchy（乐观更新 + 事务写 setTaskParent /
  setTaskList / 同级 sort_order）；批量方法 batchSetSchedule /
  batchMoveToList / batchSetPriority / batchSetDone / batchDelete
  （均单事务逐条）；文件夹 addFolder / renameFolder / deleteFolder
  （事务内先 clearListFolder 再删行）/ reorderFolders。
- 树工具（QingdanData.kt 顶层函数，全带 visited 防环兜底）：qdChildrenMap /
  qdDescendantIds / qdIsDescendant / qdSubtreeParentFirst（BFS 父先于子）。
- 插件数据层 QingdanWidgetData 只按列名取值，新列不影响，未改。

### ① 子任务做全

- 术语：qd_subtask 界面改称「检查事项」——编辑页区标题与「添加检查事项」
  占位、卡片 meta「检查事项 x/y」；「子任务」专指子级任务，卡片新增
  「子任务 x/y」（直接子任务完成比，全视图都显示）。
- 嵌套显示：TasksPage 分组行改 FlatTaskRow(task, depth)。清单类视图
  （全部任务/单清单/收集箱）为嵌套模式：根 = 父不在本作用域内的任务；
  子任务只在父行下递归展平（每级缩进 16dp），父在哪组子就跟到哪组，
  全页恰好一行；展开态 expandedIds 会话级 Set（按 task id，不落库），
  卡片尾小箭头 ▸/▾ 独立 clickable。时间视图（今日/明日/最近七天）、
  今日内嵌、搜索结果为扁平模式：子任务按自身日期/命中独立成行，
  只带计数不带箭头。完成父不连带子、反之亦然（无任何联动代码）。
- 拖成子任务：与长按拖序共用同一会话，手势层（QingdanSwipeRow 的
  detectTaskRowGestures 状态机）零改动，只加落点判定层——
  startReorder 嵌套模式下快照 = 本组显示行剔除被拖任务全部子孙
  （子孙集存 session.excludedDescendantIds，渲染同步按快照出，布局与
  下标严丝合缝）；dragReorder 每帧算浮层包围盒与各行包围盒重叠，
  ≥ 目标行高 50% 置 session.nestTargetId（目标行画 2dp 主色描边 +
  命中变化震动）；endReorder 两路：nestTarget 非空 → moveTaskInHierarchy
  挂为其末位子任务 + 清单跟随父 + 自动展开父；行间落位 → 新父级 =
  落位下方行的父级（无下方取上方行父级，只认作用域内任务），同级序
  按「落位上方同父可见兄弟个数」插入数据层完整兄弟序。原地松手
  （下标没动且未命中嵌套）纯无操作（防独子任务被误判脱离）。
  防环三重：子孙不在快照天然命不中 + endReorder 显式校验
  nestId !in descendants + 树工具 visited 兜底。完整性守卫嵌套口径：
  快照集 + 子孙集 == 当前组显示行集，不符放弃提交。
  扁平模式 endReorder 走原逻辑一字未动。
  脱离嵌套出口两个：拖到顶级行间落位即恢复顶级；编辑页隶属行「移出」
  （TaskEditSheet 新增 parentTaskId 状态——保存必须带回，漏带会静默
  丢父子关系；parentTaskName 由宿主传入，行文「子任务 · 隶属「父名」」）。
- 删除与撤销：左滑删除先 qdSubtreeParentFirst 整棵快照再删根行
  （子孙 CASCADE），撤销条文案「已删除「x」等 n 条（含子任务）」，
  撤销走 restoreTasks 整棵恢复。批量删除同口径（宿主侧快照合并去重
  后按祖先代数排成全局父先于子）。

### ② 文件夹两级

- 全部清单页（ListsPage）：localLists 恒持分组序（文件夹序在前、
  未归类垫底），组头行（文件夹名 + 「编辑」钮；未归类无钮），仅当
  存在文件夹时出现；清单行尾信息带文件夹名；长按拖序钳制在同组内
  （onDrag 按 effectiveFolderId 算组界），改归属走 ListEditSheet 新增
  「所属文件夹」chips 单选（未归类 + 各文件夹，无文件夹时整段不显）。
  新建文件夹卡在新建清单卡之后（onCreateFolder → Repo.addFolder）。
- 文件夹排序口径（与简报的字面出入，明确记录）：文件夹本身不用拖动
  排序——文件夹组是变高区块（组头 + 组内行），现有拖动数学（等高槽位）
  不成立；改在 FolderEditSheet（新文件）里用「上移/下移」按钮与相邻
  文件夹换位、即时落库。清单行的组内长按拖序保留。
- FolderEditSheet：改名（✓ 保存）+ 上移/下移 + 两段删除，删除文案
  写明「其下清单回到未归类，清单和任务不会被删除」。
- 切换面板「全部清单」组按文件夹分组平列（组标题小字，不折叠）；
  平板 rail 清单组保持平列（口径不变、清单不漏）；QingdanListPickSheet
  保持平列。覆盖安装后旧清单 folder_id 全 NULL = 全在未归类。

### ③ 批量编辑

- 入口：切换面板管理区「管理清单」行下方新增「批量编辑」行 → 关面板
  进多选（长按拖动零改动）。状态宿主 QingdanTabContent 持有：顶栏换
  批量栏（✕ 退出 / 「已选 n 条」/ 全选⇄取消全选，作用域 = TasksPage
  经 onBatchVisibleIds 回报告的当前视图可见 id）；底部动作条（92dp +
  导航栏，与单删撤销条同位置口径）：改日期（QingdanDateSheet）/
  改清单（QingdanListPickSheet，currentListId="" 无高亮）/ 优先级
  （QingdanPrioritySheet——本版由 private 改 internal 复用，current=-1
  无预选）/ 完成（batchSetDone 后留在多选）/ 删除（batchDelete +
  宿主侧撤销条整批恢复）。
- TasksPage 多选时：行点按与圆圈点按都转发 onToggleBatchSelect；
  SwipeTaskRow 新增 swipeEnabled（手势判定层加一道：phase 1 命中横滑
  时只吃事件不进状态机，轻点/竖滚不受影响）；长按拖动由 onDragStart
  转发处拦截不起会话；行渲染选中态 = 主色描边 + 右上角角标（✓）。
  子任务行按独立任务可选。切视图（currentFilter 变）LaunchedEffect
  自动退出多选；返回键退出多选；退出即清选中集。

### 改名「亦尔清单」（用户 2026-11-29 18:12 拍板并入本版）

- 落点共 3 处：① androidApp/src/main/res/values/strings.xml 的
  app_name（manifest application 的 android:label 唯一指向它，
  MainActivity 无自有 label，aapt2 复验 application-label = 亦尔清单）；
  ② QingdanPages.kt MinePage 副标题「亦尔清单 · v0.3.6」；
  ③ 同文件关于段落整段改写为 v0.3.6 口径。其余「清单（新版）」命中
  均为代码注释，未动。两个插件 label「清单」「今日聚合」是插件名，
  按简报不动；包名/应用 id/数据库/签名全不动，仍可覆盖安装。

### 构建弯路

- 首轮 debug 编译 5 处错误，全是新代码的引用口径：FolderSheet 的
  NexioTheme 包名（应为 com.haooz.nexioui.theme）、QingdanPages 缺
  horizontalScroll import、TabContent 缺 navigationBars import、
  QingdanListPickSheet 参数名是 counts 不是 taskCounts、Nexio 色板无
  onError（确认删除钮文字改 onPrimary=白）。修正后 debug 一次通过。
- release 首跑遇运行时重启、会话丢失：查产物时间戳确认磁盘上仍是
  v0.3.5 旧包后整跑重来，BUILD SUCCESSFUL（9m51s），交付包与最终
  release 输出逐字节一致（同 sha256）。

## v0.3.6.1（versionCode 27，2026-11-29）：热修——父任务看不到子任务 + 搜索结果行点不动

产物 qingdan-nexio-step1-0.3.6.1.apk，7,455,730 B，sha256
94efde9bb4038ce71553ba54113242755a57f699916090cee2f86b193761d238，证书
7b69bf55…（保全密钥），aapt2 复验：package com.yier.qingdan.nexio /
versionCode 27 / versionName 0.3.6.1 / application-label「亦尔清单」/
launchable-activity 原 MainActivity。debug + release 均 BUILD SUCCESSFUL。
**未真机测试。** 数据层零改动、无迁移；拖动/横滑手势状态机零改动
（用户已真机确认拖动没问题，本版只碰判定层入参，不碰机制）。

### Bug 1：父任务里看不到子任务（用户 22:17 真机反馈）

- (a) 编辑页（确定缺失，本版主修）：0.3.6 只做了子看父（编辑页隶属行），
  父看子没有回链。TaskEditSheet 新增参数 childTasks（直接子任务）/
  onOpenChildTask，滚动区在隶属行之后、检查事项之前加「子任务」区：
  每行 = 完成态小圆（只读指示）+ 标题（完成删除线）+ 日期摘要
  （今天/明天/M月d日）+ ›；无子任务 / 新建任务 / 宿主没接跳转时整区
  不显示。数据由宿主 QingdanTabContent 按 parentTaskId 从 Repo 全量
  快照现算（置顶 → sort_order，与列表分组同序），无新查询。
  跳转语义（防丢编辑）：点子任务行先按 ✓ 的同一逻辑保存当前编辑
  （保存构造抽成 buildCurrentTask()，✓ 与跳转共用，防口径漂移——
  parentTaskId 漏带丢关系是 0.3.6 的前车之鉴），再回调宿主
  openEditor(child)——只换 editingTask、editorOpen 不动，面板不关、
  字段状态按 task id 重新初始化，等于编辑器内直接换人。标题被清空等
  不可保存状态跳过保存直接切换（等同按 ✕，无有效内容可丢）。
  QingdanShell 的旧调用点靠默认参数编译通过、不显示该区（壳已弃用）。
- (b) 清单卡片展开链路审计（逐环核对，未发现断点，不动代码）：
  loadAll 映射 parent_task_id → QdTask.parentTaskId ✓；qdChildrenMap
  按 parentTaskId 分组 ✓；childCounts 按全量快照算、卡片「子任务 x/y」
  与箭头门槛同源 ✓；TaskRow 箭头条件 onToggleChildExpand != null &&
  childTotal > 0，分组行在 nestedMode（全部任务/单清单/收集箱，非批量）
  时传非空回调、SwipeTaskRow 原样透传 ✓；expandedIds 为 TasksPage 级
  会话 Set、箭头点击切换 ✓；flattenSection 在父展开时把子（限 scopeIds）
  递归 emit 进 section.rows、displayRows 非拖动态即 section.rows ✓。
  三种可能（箭头没出现 / 点了没反应 / 子行没渲染）逐一排除——卡片侧
  展开本就可达，用户说的「在父任务里面」对应编辑页（与「在子任务里面
  能看到隶属」严格对仗），故只修 (a)。附带口径提醒：今日页内嵌与时间
  视图是扁平模式（0.3.6 既定），那里的父卡片只有「子任务 x/y」计数、
  无箭头，子任务按自身日期独立成行，不在本版改动范围。

### Bug 2：搜索结果行不能点击、不能编辑（用户 22:17 真机反馈）

- 根因：dragGateClosed 常闭。TasksPage 搜索分支（0.3.4）给
  SwipeTaskRow 传 dragGateClosed = true（本意只是关长按拖动）。
  但该参数就是手势总闸 gesturesBlocked（0.1.9）：detectTaskRowGestures
  在 awaitEachGesture 开头若总闸为真，就在 Initial pass 把这根手指的
  全部事件 consume 并 drain 到抬手、直接 return——行内 clickable
  （整行 onClick 进编辑、圆圈 onToggleDone）是手势节点的子节点，
  down 已被消费，永远拿不到完整点击；横滑同样进不了状态机；
  0.3.2 的露钮命中层条件带 !dragGateClosed，即使滑开也点不了钮。
  与 v0.2.3 skipDrawWhen 吞触摸、v0.3.2 命中层是同一类病：总闸/
  透明层把整行触摸吃掉。
- 修法（只改 TasksPage 搜索分支一处入参，手势层零改动）：dragGateClosed
  改与分组行同式 reorderSession.active && reorderSession.draggingId
  != task.id。搜索行不可能是被拖行（拖动会话只能从分组行起，搜索
  激活条件也要求 draggingId == null），故无会话时恒 false：点行开
  编辑、点圆圈勾完成、横滑五钮 + 露钮命中层全部恢复，与普通列表行
  一致；长按仍无意义但无害（onDrag* 本就是空实现，会话起不来）。
  普通模式行为零变化（分组行入参未动）。

### 顺带

- 「我的」页副标题与关于段落版本字样同步为 v0.3.6.1（关于段落尾加
  一句热修说明）。

## v0.4.0（versionCode 28，2026-11-29）：大版本一次做全——附件 / 提醒系统 / 视图批 / 零碎批 / 进阶批

产物 qingdan-nexio-step1-0.4.0.apk，7,587,066 B，sha256
6c7fa3e91626c1922f7ae4973b6e95e50be2b74c2ab4efbed0a80066fa139225，证书
7b69bf55…（保全密钥），aapt2 复验：package com.yier.qingdan.nexio /
versionCode 28 / versionName 0.4.0 / application-label「亦尔清单」/
launchable-activity 原 MainActivity；交付文件与 release 构建输出
sha256 一致。debug + release 均 BUILD SUCCESSFUL，
:core:verifyCommonMainNexioDatabaseMigration 通过。**未真机测试**
（无真机/模拟器环境，全部代码层复验）。用户 2026-11-29 22:45 拍板：
对标盘点里没做的成批功能一次做全。

### 数据层：schema 9→10 一次无损迁移

- 先生成 9.db 基线，9.sqm 一次写齐，verifyMigrations 通过。
- qd_task 加三列：deleted_at（垃圾桶软删）、abandoned（已放弃）、
  persistent_reminder（持续提醒）。
- 新表六张：qd_attachment（附件行）、qd_task_reminder（多提醒，
  task_id 外键 CASCADE）、qd_habit + qd_habit_checkin（习惯与打卡，
  PK habit_id+epoch_day）、qd_countdown（倒数日）、qd_template
  （模板：tag_ids 逗号串、检查事项标题换行串）、qd_focus_session
  （专注记录）。
- 迁移时把旧单值 reminder_offset 非空的任务各生成一条
  qd_task_reminder（id 前缀 :legacy），旧数据无损并入多提醒。
- Repo 口径变化（重要）：deleteTask/batchDelete 改为软删
  （trashSubtree 按当前快照算整棵子树、一个事务打 deleted_at；
  方法名不变，死代码壳调用点编译不受影响）；restoreTasks 语义改
  为「清 deleted_at」（行还在库里），行真不在时才走 insertFullTask
  插回；新增 purgeTask（真删，CASCADE 连带子行 + 先删附件文件）、
  purgeAllTrashed、purgeExpiredTrash（30 天，根任务判定）。
- _tasks 流量从此不含垃圾桶任务，新增 trashedTasks/habits/
  habitCheckins/countdowns/templates/focusSessions 五条流；
  io{} 写汇合点在小部件刷新之外再加一行提醒整体重排
  （QdReminderScheduler.rescheduleAll 快照版），全部写路径自动同步
  闹钟。Repo init 时清一次孤儿附件文件（无行引用的文件 + 空目录）。
- 小部件数据层（QingdanWidgetData）三处查询补 deleted_at 为空且
  abandoned=0 过滤，与 App 内口径一致。

### 模块 1 · 附件（编辑页附件区，TaskAttachmentsSection）

- 编辑页打开瞬间定 editingId（新建任务也先有 id），附件文件按
  files/attachments/<editingId>/ 暂存，保存（✓ 或跳子任务）时经
  onSyncAttachments → Repo.syncAttachments 差异落库（删掉的行连
  文件一起删；取消保存不落库，文件成孤儿由启动清理兜底）。
- 四入口：拍照 = 系统 TakePicture 契约（不申请 CAMERA 权限）；
  相册 = PickVisualMedia；选文件 = OpenDocument(*/*)，外部 Uri 一律
  拷进私有目录再登记；录音 = 应用内 MediaRecorder（.m4a/AAC），
  点按开始/停止、带时长显示，RECORD_AUDIO 运行时申请（manifest
  已加），被拒 toast 不崩。
- 列表：图片采样解码缩略图、点开自绘 Dialog 大图；录音行点播/
  停（单 MediaPlayer 轮用）；文件行显名+大小，点开走 FileProvider
  + ACTION_VIEW（file_paths 已覆盖 files-path），无应用可开时
  toast。卡片 meta 加「📎 n」计数（TaskRow 直接读 attachments，
  SwipeRow/拖拽浮层/搜索行自动同源）。
- 删任务清文件口径：进垃圾桶保留文件；彻底删除（purge）删文件。

### 模块 2 · 提醒系统（新文件 QingdanReminders.kt + 课前钩子）

- 真触发：QdReminderScheduler 按 Repo 快照整体重排——先按登记表
  （SharedPreferences qingdan_reminder_registry，只存 requestCode
  集）取消全部旧闹钟，再注册未来的。精确闹钟：canScheduleExact
  Alarms 时 setExactAndAllowWhileIdle，否则/抛 SecurityException
  降级 setAndAllowWhileIdle（可能被 Doze 顺延）。到期基准 =
  dueDate + dueTime，无时刻取 09:00。开机/更新/改时区由
  QdTaskReminderBootReceiver 从库重读重排（manifest 已注册三枚
  Receiver）；MainActivity 冷启动也补排一次。
- 多提醒：日期面板提醒区改多选（预设 0/5/15/30/60/1440 切换 +
  已选逐条可删 + 自定义分钟数添加）；QdDateSelection 加
  reminders 字段（null = 本次不改提醒集）。**自查修正**：面板加
  remindersTouched 标记，没碰过提醒区时原样回传 initial（批量
  =null），batchSetSchedule 在 reminders==null 时连镜像列都按各
  任务原值保留——否则批量改日期会误清所选任务的提醒。
- 通知四动作：完成（直查库置 done + 取消通知与链 + 整体重排 +
  小部件刷新）/ 稍后（+10 分钟单次）/ 忽略（关通知 + 停持续链，
  其它偏移提醒保留）/ 专注（activity 动作 → MainActivity extra →
  桥 focusTaskId → 专注页领走，本轮记录挂该任务）；点通知本体
  → 清单页打开该任务编辑（EXTRA_MAIN_TAB=1 + edit extra，
  MainActivity onCreate/onNewIntent 双消费）。
- 持续提醒：编辑页日期非空时出开关行；链从到期时刻起每 10 分
  钟一跳（Receiver 续排、同 requestCode），24 小时/144 跳封顶，
  完成/忽略即停链。
- 总开关与授权：「我的」页任务提醒行（QdReminderSettings，
  app_preferences 持久化，默认开；关 = 整体重排时不注册任何任务
  闹钟，课程提醒不受影响）；开时顺带申请 POST_NOTIFICATIONS
  （13+）；未授精确闹钟时多一行「精确闹钟未授权 · 去开启」跳
  系统 ACTION_REQUEST_SCHEDULE_EXACT_ALARM 设置页。
- 课前提醒带待办数（**降级实现**）：CourseReminderHelper 的通知
  文案构造点无钩子、拼文案需改上游公共签名（红线不许），改为同
  时刻独立伴随通知——AlarmReceiver 的 TYPE_PRE_CLASS 分支在
  recordPreClassSent 后加一行调用 QingdanPreClassHook.
  notifyPendingTasks(courseId, courseName)：数该课未完成关联任务
  （整课 + 课节级同 course_id），>0 才在任务提醒频道发一条
  「《课名》有 n 个未完成待办」，点开进清单页。上游引擎只加了
  这一行加法调用，签名零改动。

### 模块 3 · 视图批（新文件 QingdanViews.kt + 7 条新路由）

- 路由：AppRoute 加 QingdanQuadrant/Kanban/Timeline/Trash/
  Habits/Templates/Stats（id + fromId），AppRouteContent 全映射，
  TabletSettingsScreen 的穷尽 when 补七个分支（与既有四路由同
  口径：全屏路由、右栏空兜底）；包装在 QingdanRoutes（同
  DocumentPageScaffold 模式）。
- 入口两处：清单二级菜单灰置的看板/四象限改真入口 + 新增时间
  线（经桥 viewRequest，TabContent 持 router 消费 navigate）；
  视图与筛选面板加「更多视图」组三行。
- 拖动实现：三页共用独立简单长按拖放（detectDragGesturesAfter
  LongPress + graphicsLayer 平移 + 各区 onGloballyPositioned 根
  坐标包围盒判落点），与列表页定版手势零关系；拖完补发的 click
  被吞。点卡 = 桥 requestEditTask + pendingMainTab=1 + popBack
  回清单页编辑（与课程详情跳编辑同路）。
- 四象限：重要 = 优先级 ≥2；紧急 = 到期时刻（无时刻按 09:00）
  在 24h 内或已过期。只显未完成未放弃。落格映射（滴答口径）：
  落重要列且原 <2 → 优先级设高(3)，已重要保持；落不重要列且
  原 ≥2 → 设低(1)；落紧急行且尚不紧急 → 日期改今天（时刻保
  留）；落不紧急行且正紧急 → 日期顺延 3 天（时刻保留）。
- 看板：按清单分列（列序同清单序），未完成在前、已完成灰显；
  跨列落点 = moveTaskToList；拖动中横滑/列内滚动锁定。
- 时间线：已过期组（最早在前）→ 今天/明天/逐日成组，只列有日
  期任务，已完成灰字显示。

### 模块 4 · 零碎批

- 垃圾桶：入口在「我的」页（带计数）。TrashPage 只列子树根
  （含子任务数/附件数/删除时间），恢复连子树（restoreTasks 清
  戳），彻底删除两段确认（purgeTask 连文件），清空垃圾桶两段
  确认；打开页面时 purgeExpiredTrash 清 30 天前的根。原 4 秒
  撤销不变（走的还是 restoreTasks，语义已对齐）。
- 已放弃：放编辑页底部工具栏（放弃/恢复两态，只改本地状态、
  ✓ 落库）——没进横滑动作池（横滑已定版、不动）。TasksPage 作
  用域：已放弃视图（qdview:abandoned，切换面板智能视图组新行
  带计数）单独成域，其余一切作用域默认排除已放弃；时间视图
  contains 同步排除；恢复 = 在已放弃视图里打开任务点「恢复
  任务」再保存，或编辑页内切回。
- 智能识别日期（新文件 QingdanDateNlp.kt）：标题下方建议条，
  认 今天/明天/后天/大后天/N天后/周X/下周X/M月D日/今晚/明晚/
  上午·下午·晚上 + N点/N点半/N点M分（时段修正 12 小时制）；
  只有时刻无日期时取今天、已过点顺延明天。点了才写 dueDate/
  dueTime，不改标题文本；与当前已设值相同时不显示。
- 按课程筛任务：视图与筛选面板加「按课程筛选」组（课程色点 +
  名 + 关联任务数，点选切换、面板不关，与视图/标签叠加）；
  TabContent 持 courseFilter 状态下传 TasksPage（courseId 匹
  配，课节级关联同 course_id 一并命中）。联动最后一项补齐。
- 任务模板：编辑页工具栏「存为模板」（仅编辑既有任务时，存标
  题/备注/优先级/标签/检查事项标题）；管理页在「我的 → 任务
  模板」：列表/删除（两段确认）/「用此模板新建」——建到第一个
  清单并直接跳清单页打开编辑（标签只保留仍存在的）。
- 数据备份（新文件 QingdanBackup.kt）：「我的」页导出/导入两
  行。导出 zip = backup.json（文件夹/清单/标签/任务全字段 +
  标签关联/检查事项/课节关联/提醒集/附件元数据/习惯/打卡/倒
  数日/模板/专注记录）+ 附件原文件（按 relPath 入包），走
  CreateDocument（文件名 yier-qingdan-backup-YYYYMMDD.zip）。
  导入走 OpenDocument + 自绘确认框（明示覆盖清单数据、课表不
  在范围）；解析成功才动数据，单事务内先显式清子表再清主表
  （新增 deleteAllTaskTags/Subtasks/TaskSessions/Attachments/
  TaskReminders/HabitCheckins 六条查询，不依赖 CASCADE 语
  义），按依赖序写回（任务按父子深度排序，父先于子；清单
  folder_id 经 updateList 补），附件目录整替，完成后 Repo.
  refresh()。口径注记：文件夹/清单/习惯/倒数日的 created_at
  领域类不携带，恢复填 0（排序只看 sort_order，无影响）；
  任务 done_at 不携带，已完成任务以 createdAt 近似。

### 模块 5 · 进阶批（新文件 QingdanExtraPages.kt，入口都在「我的」页）

- 习惯与倒数日（同一页 QingdanHabits）：习惯卡 = 色点/名/今
  日打卡钮（可取消）/连续天数（今天没打昨天打了不算断）/本周
  次数对目标；近 5 周热力点阵（行=周、列=周一至周日，今天格
  有标记点），点过去的格子补打卡/取消，未来格禁用。新建表单
  = 名称 + 目标（每天/每周 1–6 次）+ QdPalette 选色；删除两
  段确认。倒数日：条目按临近排序（每年的按下次周年、一次性
  的已过沉底），徽标「还有 n 天/就是今天/已过 n 天」；点条目
  载入表单编辑（名称/日期走 QingdanDateSheet/每年重复开
  关），删除两段确认。
- 成就值：积分 = 已完成任务 ×10 + 习惯打卡 ×5 + 专注分钟
  ×1；等级门槛 Lv1 0 / Lv2 100 / Lv3 300 / Lv4 600 / Lv5
  1000 / Lv6 1500 / Lv7 2200 / Lv8 3000 / Lv9 4000 / Lv10
  5500。展示两处：「我的」页成就卡（积分 + 等级 + 距下一级
  差额，点进统计页）与统计页明细（构成分解）。无勋章墙。
- 专注统计：FocusPage 一轮自然跑完落一条 qd_focus_session
  （开始时记 sessionStart、重置清掉不记；经通知/编辑页带任
  务 id 进来时挂任务）。统计页 = 成就明细 + 今日/本周专注时
  长 + 总次数 + 近 7 天柱状简图（今日高亮、柱顶标分钟数）。

### 红线自查

- 已定版手势状态机零改动：SwipeRow/拖拽会话一行未碰，新视
  图拖动是独立实现；二级菜单只把灰置项改真入口（ui-shared
  QingdanTabMenu 三项），底栏/宿主结构未动，新页面全走既有
  AppRoute 注册。
- material3 零新增：拍照/录音/播放/选文件全用平台 API 与
  Activity Result 契约；对话框自绘 Dialog。
- 「我的」副标题与关于段落已同步 v0.4.0。
- 构建注记：release 首轮被 OOM 杀（残留 JVM 占 2.1GB），清掉
  后 --max-workers=1 重跑成功（9m36s）；后续 release 建议直接
  --max-workers=1。

## v0.4.1（2026-11-30）：底栏页签上滑手势自定义

- versionCode 29 / versionName 0.4.1，产物
  `~/workspace/your_files/todo-apk/qingdan-nexio-step1-0.4.1.apk`，
  7,587,066 B（与 0.4.0 恰好同大小，sha256 不同、aapt2 已核
  versionCode=29，非假包），sha256
  `8d8b648669fdbb5d1000b14cfa7364bc523ed8962a59429e30072341cb498d2a`，
  证书仍为保全密钥（7b69bf55…，apksigner 已验），label「亦尔清单」、
  launchable 仍为原 MainActivity，可覆盖安装 0.4.0。debug + release
  均 BUILD SUCCESSFUL（release 12m50s，--max-workers=1）。数据层
  零改动、无迁移。**未真机测试，手势共存类改动尤其需用户复测。**
- 功能（用户 2026-11-28 提出、原定 v0.2.4 的排队项）：手机底栏三个
  页签（今日/清单/课表）各自可配一个上滑动作，设置入口在外观页
  新增「底栏手势」卡（快捷菜单卡之后）：每页签一行单选筹片
  （QingdanBarGestureSettings，androidApp），改完即时生效；配置存
  app_preferences 键 `qingdan_bar_swipe_<页签下标>`，ui-shared 侧
  QingdanBarGesturePrefs 同键现读现用（与 slide-select 的双侧互通
  同款）。默认值：清单 = 新建任务（用户原话例子），今日/课表 = 无。
- 动作池 7 个全部接上宿主现成能力（执行调用与二级菜单项逐字同款）：
  无 / 新建任务（桥 requestNewTask + 切清单页签）/ 打开搜索（桥新增
  searchPending，TasksPage 消费置 searchActive，与下拉搜索同一状态）
  / 视图与筛选（桥新增 switcherPending，清单页体消费开切换面板）/
  开始专注（router.navigate QingdanFocus）/ 新建课程
  （viewModel.showAddDialog + 切课表页签）/ 打开月历
  （todayJumpToDateTrigger + 回今日页）。
- 手势实现（新文件 ui-shared QingdanBarGesture.kt）：独立
  pointerInput 观察器，与长按观察器并列挂在底栏容器上，Initial
  pass 旁观、触发前从不消费。判定：落点按与长按观察器同一套胶囊
  几何（屏宽 ×0.21×3 居中）定页签；按下后在 longPressTimeout 内
  上滑 dy > 24dp 且 dy > 1.5×|dx|（竖直占优）即触发，置
  qingdanMenuSuppressClick 吞掉尾随 click / 液态滑块落位回调
  （两者都汇入 handleQingdanTabClick，与滑动选择松手同一机制），
  触发后消费余程位移防滑块被带走；超时未达阈值即让位给长按菜单；
  该页签配「无」时全程不介入。共存推演：点击（位移不足阈值、零
  消费）/ 长按（超时先到、观察器已让位；滑出 slop 后长按观察器
  本就退出）/ 横滑滑块（dy 占不到优）/ 竖滑（本手势）四路互不吞。
- 未做（如实）：「我的」圆钮不上滑——其点击是 ScheduleBottomBar
  内的裸 onOpenSettings 回调，没有 handleQingdanTabClick 式
  suppress 汇入口，硬拦有误触风险且圆钮是设置唯一入口；外观页
  该行以说明文字注明。平板 rail 不做（用户已拍板平板无长按菜单，
  且 rail 形态下底栏容器不组合，手势天然只在手机生效）；排班
  模式（单页签）不介入；鸿蒙宿主底栏（ArkUI 绘制）无挂载点，
  与二级菜单同样的既有限制。
- 红线自查：QingdanSwipeRow / 列表手势状态机一行未碰；底栏点击、
  长按菜单、滑块拖动的既有代码零改动（只在容器修饰符链尾部并列
  多挂一个观察器）；二级菜单本体未动；「我的」副标题与关于段落
  已同步 v0.4.1。

## v0.4.2（2026-11-30，用户 13:52 反馈：自研页顶部重叠 + 设置两套割裂）

**产物**：`~/workspace/your_files/todo-apk/qingdan-nexio-step1-0.4.2.apk`，7,587,066 B，
sha256 `635571d4026d3e35d32f8de93e7e3c2b7d332b08a85e925b1dda7b3dd347517d`（与 release 输出逐字节一致）。
vc30 / versionName 0.4.2；aapt2：包名 `com.yier.qingdan.nexio`、label「亦尔清单」、launchable =
原版 MainActivity；apksigner 证书 `7b69bf55…`。**代码验证，未真机测试。**

### ① 顶部重叠根因（问题 1+3）
- `DocumentPageScaffold` 的 `CollapsibleTopAppBar` 是**悬浮层**（状态栏 + CollapsedHeight 52dp +
  可展开大标题），内容必须三件套让位（见 `PageTopSpacing.kt` 注释口径）：静态 top padding =
  状态栏（Scaffold inner paddingValues）+ 52dp + `pageTopExtra`（有小标题：手机 0/平板 12；无：手机 12/平板 24）
  + `.collapsibleTopInset(scrollBehavior)`（大标题展开量，随滚动收起）+ nestedScroll。
  标准范例：LicenseScreen / ChangelogScreen / SettingsScreen / PreferenceSettingsScreen。
- 坏页（垃圾桶/习惯/统计/模板、四象限/看板/时间线）：v0.4.0 只给了 `contentPadding top = 8.dp`，
  且路由把 scrollBehavior 直接丢弃（`{ _, _ -> }`）→ 大标题直接压住首卡（用户截图）。
- 半坏页（我的/全部清单/专注）：PAGE_TOP_PADDING=84dp 魔数（旧壳估算），不跟标题折叠联动。
- **统一骨架（新文件 `QingdanDocScaffold.kt`）**：`qingdanDocScroll(behavior)`（overScroll +
  scrollEndHaptic + collapsibleTopInset + nestedScroll）、`qingdanDocPadding(hasSmallTitle)`
  （start/end 手机 16/平板 20、top = 状态栏 + 52 + pageTopExtra、bottom 60）、
  `qingdanDocTopPadding(hasSmallTitle)`（固定列用）。状态栏高度读法与 MinePage 旧实现一致
  （WindowInsets.statusBars + density）。
- 逐页套用：习惯（hasSmallTitle=true，分组标题改原版 SmallTitle）、垃圾桶、模板、统计（false）、
  时间线（LazyColumn 版）、四象限/看板（Column 根 + collapsibleTopInset + docTopPadding，
  拖拽根坐标测量不受影响——inset 只在布局期下移内容）、全部清单（新参 `docSkeleton`，路由=true；
  TabContent 内嵌浮层版保持旧行为）、我的（docSkeleton=true）、专注（docSkeleton=true）、
  清单设置（新页，true）。卡片底色：ExtraPages 全部 `CardDefaults.defaultColors(scheme.surfaceContainerHigh,…)`
  → `defaultColors()`（surfaceContainer，与原版设置页同口径；统计页成就大卡保留 primary 染色）。

### ② 设置融合（问题 2）
- **重复盘点**：原版 `PreferenceSettingsScreen` 已有且与我们**同键同存储**的项——主题模式
  （`app_theme_prefs` theme_mode + 自动切深色）、莫奈取色（KEY_MONET_COLOR）、材质等级
  （AppMaterialSettings KEY_APP_MATERIAL + 真正渐进式模糊）、触感反馈（KEY_HAPTIC_FEEDBACK）。
  QingdanAppearance 全部是重复 UI（值本来就共享）→ **整页删除**（QingdanAppearance.kt 删，
  路由 `QingdanAppearance` → `QingdanSettings`（id qingdan_settings）；平板 TabletSettingsScreen
  两处 when 分支同步；旧 id fromId 返回 null 走文件既有兜底；死壳 QingdanShell 的 AppearancePage
  调用点改 Box 占位保编译）。
- **我们独有项的新家 = 新页「清单设置」**（`QingdanListSettings.kt`，全用原版组件渲染：
  SmallTitle + Card + SwitchPreference/CheckboxPreference/OverlayDropdownMenu + 文档骨架）：
  任务提醒开关（+精确闹钟授权行，权限逻辑从 QingdanMineRoute 原样搬来）、任务滑动操作
  （右滑/左滑各四动作多选，读写 QingdanSwipeSettings）、底栏手势（三页签下拉，
  读写 QingdanBarGestureSettings）、快捷菜单·按住滑动选择（QingdanMenuSettings）。
  页尾注：主题/材质/莫奈/触感去原版「偏好设置」。
- **入口**：①原版 SettingsScreen（ui-shared）在「功能」组后注入一行「清单设置」
  （ListView 图标 + 紫色 accent，`!isShiftMode` 才显示；selected 态走 selectedRoute；
  **SettingsSearch 索引未动**——注入行不进索引，原索引不受影响）；②「我的」页：外观行改跳
  `AppRoute.PreferenceSettings`（文案「原版偏好 · 材质/主题/莫奈取色」），其后新增「清单设置」行。
  「我的」页原提醒开关行随之移除（提醒设置归口新页，MinePage 提醒行本就是回调非空才渲染）。
  ⚠️ 平板：TabletSettingsScreen 自带左栏，不经过 SettingsScreen 注入点 → 平板设置左栏没有
  「清单设置」行，走「我的」页行进全局路由（平板 when 已含 QingdanSettings 全屏分支）。
- **动画设置（QingdanAnimSettings）是僵尸设置**：0.3.0 搬家后消费者只剩死壳转场与启动预载，
  活宿主无任何读取 → 不注入新页（注入了也是假设置），随外观页一并下线；对象与存储键保留无害。
- 红线：原版设置项行为/存储键零改动（SettingsScreen 只加一行 + 一个图标 import）；
  数据层零改动无迁移；定版手势零改动；「我的」副标题/关于段落同步 0.4.2 与融合口径。

### 建议验收（真机）
1. 逐个开自研页（习惯/统计/垃圾桶/模板/四象限/看板/时间线/全部清单/专注/清单设置）：
   大标题不压首卡、滚动时标题正常折叠。
2. 主题模式只在「偏好设置」一处可改，改完清单页/今日页全局跟随。
3. 「清单设置」两个入口都能进（设置主页一行 + 「我的」页一行）；提醒开关/滑动/底栏手势改完即时生效。
4. 平板：设置页左栏无「清单设置」行属预期，走「我的」页。

## v0.4.3（2026-11-30，死代码清理版：只做减法、行为零变化）

**产物**：`~/workspace/your_files/todo-apk/qingdan-nexio-step1-0.4.3.apk`，7,488,714 B，
sha256 `f345b422cbe44f1806bdd365d95d84153bd70205f8bdd4c2087959ff3122f263`（与 release 输出逐字节一致）。
vc31 / versionName 0.4.3；aapt2：包名 `com.yier.qingdan.nexio`、label「亦尔清单」、launchable =
原版 MainActivity、Manifest 中已无 QingdanActivity；apksigner 证书 `7b69bf55…` 不变。
debug + release 均 BUILD SUCCESSFUL。**未真机测试**（本版行为零变化，验收=装上后各页能开、数据都在）。
体积对比 0.4.2（7,587,066 B）：−98,352 B（约 −1.3%；删的多为壳 UI 代码，R8 本就摇掉不少）。

### 删除清单（每项删前全仓 grep 核实：androidApp/src + ui-shared/src + core/src +
desktopApp/src + Manifest + res，含字符串/Manifest 引用）

整文件删除（6 个，共 3,005 行）：
- `QingdanShell.kt`（1,357 行）：QingdanActivity + QingdanApp 壳（底栏/二级菜单壳版/
  转场/月历根层调用）。引用核实：QingdanActivity 仅 Manifest 声明 + 注释；QingdanApp 仅
  注释提及；壳内符号（MenuChipsCluster/QingdanBottomBar 等）全 private 或仅壳内互引。
- `QingdanScheduleTab.kt`（759 行）：壳版课表页 QingdanScheduleTab，仅 QingdanShell:429 调用。
- `QingdanSchedulePages.kt`（543 行）：壳版 CourseEditSheet/CourseDetailSheet（qingdan 包），
  仅 QingdanShell:941/977 调用（ui-shared 的同名 CourseDetailSheet 是另一个包的原版组件，未动）。
- `QingdanAnimSettings.kt`（138 行）：僵尸动画设置（0.4.2 已下线其 UI）。读者仅壳
  （NAV_DIM/transition）；NexioApplication 的 `QingdanAnimSettings.load()` 调用 + 注释
  一并摘除（2 行）——加载的是无人读取的状态，摘除行为中性。
- `QingdanGlass.kt`（128 行）：GlassCapsule + FreezableBackdrop，仅 QingdanShell:236/744/1121
  使用（ui-shared 的 QingdanGlassCapsule 是独立移植版，未动）。
- `QingdanSettings.kt`（80 行）：壳版设置区 QingdanSettingsArea，仅 QingdanShell:525 调用。

文件内删除：
- `QingdanTodayTab.kt`（425 行）→ 改名 `QingdanDayTasks.kt`（96 行，净 −329）：删壳版
  QingdanTodayTab 与 QingdanMonthPickerDialog（仅壳调用）；**保留 DayTasksSection 本体
  一字未改**——它被活代码 QingdanHostPreview.QingdanHostDayTasks（MainActivity 今日页
  注入件）复用，是本文件里唯一的活符号，险些误删，记录在此。
- `QingdanSchedule.kt`（−12 行）：删 QingdanNavHint 对象 + 随之无用的 AppStorage import。
  引用核实：仅壳调用 seen()/markSeen()；同键 `qingdan_nav_menu_hint_seen` 在 ui-shared
  QingdanTabMenu 里有独立实现（KEY_HINT_SEEN）自读自写，删 androidApp 侧对象不影响活宿主。
  同文件的 QingdanScheduleRepo 被 MainActivity:619 使用，保留。
- `QingdanData.kt`（−7 行）：删 qdIsDescendant——全仓字面引用只有声明本身（防环实际
  走 qdDescendantIds，0.3.6 落地时这个便捷封装从未被调用）。
- `TaskEditSheet.kt`（−1 行）：删残参 `onDelete: (QdTask) -> Unit`（0.3.1 删编辑页
  删除钮后保留至今，函数体内从未调用——grep 仅声明行命中，1001/1008 行是另一个
  onDeleteTag）。两个活调用点的实参一并摘除：QingdanTabContent（−5 行）、
  QingdanHostPreview（−4 行）；两处 lambda 都是从未被调用的死实参，摘除行为中性。
- `AndroidManifest.xml`（−17 行）：摘 QingdanActivity 的 <activity> 声明（0.3.0 注释
  「保留一版作回退、下版清理」的兑现）。核实：其 intent-filter 只有 MAIN、无 LAUNCHER
  （LAUNCHER 在 MainActivity 上，aapt2 复验一致）、不是任何 intent/深链的目标、
  全仓无 ComponentName/字符串引用。

合计源码净删约 3,382 行。

### 第 4 项全量扫描结论（脚本按字面量统计零外部引用，逐个人工核实）

以下「零字面引用」均为误报或同文件内使用，**保留未删**：
- Manifest 字符串引用的活类：QdTaskReminderReceiver / QdReminderActionReceiver /
  QdTaskReminderBootReceiver（Manifest:214/221/230）、QingdanListWidgetConfigureActivity
  （Manifest:360）——按类名字符串挂载，字面量扫描看不见。
- 同文件内被调用：QdTaskNotifications（提醒文件内 4 处）、qdSessionSummary /
  qdWeekdayLabel（QingdanData 内互调）、remindersSummary（日期面板内）、CheckCircle
  （QingdanPages 内 TaskRow 用）、QingdanScheduleState（Repo 的 StateFlow 类型）、
  QingdanTabletContentMaxWidth（QingdanWidthLimited 同文件用）、QingdanGlassCapsule
  （ui-shared 菜单同文件用）、QdWidgetList（QingdanWidgetData.lists() 返回类型）。
- 类型名不字面出现的活类型：QdSubtask——QdTask.subtasks 字段与 Repo.setSubtaskDone
  的参数类型，调用方靠类型推断不写类型名，删了会断活代码。

### 红线自查
功能代码一行未改（DayTasksSection 本体、清单核心、提醒、附件、小部件、宿主、数据层
均只删死引用）；数据层零改动无迁移；包名/证书不变；「我的」副标题与关于段落已同步
v0.4.3（关于段落改写为清理版口径）。构建警告仅 QingdanPages 既有风格警告
（不必要的 !! / 恒假条件），与本次删除无关，未顺手改。

## v0.4.4（2026-11-30，补完批：六项）

**产物**：`~/workspace/your_files/todo-apk/qingdan-nexio-step1-0.4.4.apk`，7,521,482 B，
sha256 `7c4b19cdc222a251952840525feed5eeb3550a185d37d1236b8f05187c25e9aa`（与 release 输出逐字节一致）。
vc32 / versionName 0.4.4；aapt2：包名 `com.yier.qingdan.nexio`、label「亦尔清单」、launchable =
原版 MainActivity；apksigner 证书 `7b69bf55…` 不变。debug + release 均 BUILD SUCCESSFUL；
`:core:verifyCommonMainNexioDatabaseMigration` 显式执行通过。**未真机测试。**

**迁移 10→11（本版唯一迁移）**：先 `generateCommonMainNexioDatabaseSchema` 落 `databases/10.db`
基线再改 .sq；`10.sqm` 只有两条 `ALTER TABLE qd_list ADD COLUMN`（icon TEXT / bg_color INTEGER，
均可空）。艾宾浩斯阶段编码进 repeat_rule 字符串，未动 schema。

**① 重复规则补全（新文件 QingdanRepeat.kt）**。⚠️ 先纠正一个长期误解：此前 repeatRule
只存不用——`Repo.setTaskDone` 只翻 done、从不生成下一期（基础重复也一样！）。本版把整条
链补齐：`QdRepeat.spawnNextOccurrence(q, taskId)` 按 id 现读现写（继承标题/备注/清单/时间/
优先级/提醒集/标签/课节/父级；检查事项重置未完成；附件不复制防共享路径），四个完成入口
共用：Repo.setTaskDone（事务内）、Repo.batchSetDone、通知 ACTION_DONE、小部件
QingdanWidgetData.setTaskDone。生成后摘掉已完成实例的规则防重复生成。新编码（全在
repeat_rule 字符串）：lunar-monthly / lunar-yearly（ChineseCalendar 正午取时，与日期面板
lunarInfo 同口径）、ebbinghaus:<阶段>（间隔 1/2/4/7/15/30，完成 +1 段、末段封顶）、
custom:<N>:<d|w|m>:<星期集>（每周以 due 所在周为第 0 周、候选须落在第 k·N 周）。
固定周期口径：从 due 起步进到严格晚于完成当天（过期补完跳过错过的期）。顺手给
REPEAT_OPTIONS 补了「每年」（yearly，旧数据本无此值）。日期面板重复区新增农历每月/
农历每年/艾宾浩斯/自定义… 四钮 + QingdanCustomRepeatSheet 小面板；文案统一走
QdRepeat.label（面板/编辑回显）与 QdRepeat.shortLabel（卡片 meta）。

**② 分组 × 排序（新文件 QingdanViewSettings.kt）**：全局设置对象（app_preferences
qingdan_group_mode / qingdan_sort_mode / qingdan_tag_logic，NexioApplication.load 注册）。
分组 none/date（默认，旧分桶逐字保留）/priority/list/tag；已完成恒为最后一组；
todayOnly（今日内嵌）不走分组。⚠️ 按标签分组是「划分」不是多归属：多标签任务只进
全部标签 Repo 序里的首个标签组、无标签进末尾组——多归属会破坏全页恰好一行与拖动
快照不变量。排序 manual（默认）/due/priority/created/title，sortForSection 分发、
置顶恒最前。子任务跟随不变（rootsOf/flattenSection 作用域是整页 visible）。
⚠️ 非手动排序停拖的门在 TasksPage 行 onDragStart lambda（与 batchMode 同一道门：
不起会话即无浮层无让位），**绝不能用 dragGateClosed**——那是手势总闸、会连点按
一起吞（0.3.6.1 教训）；QingdanSwipeRow.kt 本版零改动。UI 在切换面板「分组与排序」
区（两排 SwitcherChip 单选 + 非手动时一行停用说明）。

**③ 标签且/或**：TasksPage 标签过滤按 QingdanViewSettings.tagLogic 分发（or 默认=
旧行为 / and = tagFilter.all）；面板标签区标题行右侧小钮切换、底部提示文案随动。
组合语义：视图作用域 AND 课程 AND（标签组内 OR 或 AND），顶栏圆点口径不变。

**④ 备注 Markdown（新文件 QingdanMarkdown.kt）**：手写行级解析 + AnnotatedString
行内渲染（标题/粗斜体/行内代码/列表/任务行/引用/分割线；链接只着色下划线、
不可点）。不引库不碰 material3。编辑页备注区加「编辑/预览」切换钮，编辑态
BasicTextField 原样。qdStripMarkdown 供分享图片剥标记（卡片本就不显示备注正文，
无摘要可改——与立项时的设想不同，已在交付报告注明）。

**⑤ 任务分享（新文件 QingdanShare.kt）**：编辑页工具栏「分享」钮 → QingdanShareSheet
（优先级面板同款）二选一。分享内容 = buildCurrentTask() 当前编辑态（检查事项完成态
按标题回填）。文本走 ACTION_SEND text/plain；图片走 Canvas + StaticLayout 手绘
（不用离屏 Compose 捕获），PNG 落 cacheDir/share/（file_paths.xml 已有 cache-path
share/），FileProvider 分享，失败 runCatching 回落文本。

**⑥ 清单图标与背景**：QdList 加 icon/bgColor（loadAll/updateList/备份导出导入同步，
旧备份缺字段按空导入）。ListEditSheet 加图标排（QD_LIST_ICON_CHOICES 18 个 emoji +
无图标）与背景色行（QdPalette + 无背景，与清单自身颜色分开两套状态）；内容变高后
补了 85% 上限 + 滚动（同 ListPickSheet 口径）。展示：全部清单页行首图标代颜色点、
切换面板 SwitcherRow 加 icon 参数、顶栏标题前缀图标；背景 = TabContent 清单页
Box 内 TasksPage 之后垫 260dp 竖向渐变（alpha 亮 0.20 / 暗 0.16，NexioTheme.isDark），
仅 currentList 有 bgColor 时绘制，旧清单零变化。平板 rail 清单行未加图标（无计数槽
同理，行在 rail 二级导航走宿主组件，本版未动）。

**构建插曲**：①首轮 QdList 改动有一处 edit 报成功但实际没落盘（old_text 与文件实
际内容差一行注释），编译期才暴露——改数据类后先 grep 复核再编译。②AppStorage 的
edit 是 lambda 式 `edit { putString(...) }`，不是 SharedPreferences.Editor 链式。
③QingdanViewSettings 的 update* 方法名不能叫 set*——与 by mutableStateOf 属性的
JVM setter 撞签名。④Array.getOrElse 在本工程 Kotlin 版本要 ExperimentalStdlibApi
opt-in，改用 getOrNull ?:。

## v0.4.5（2026-11-30，切页流畅度修复 + 流体云信息行补教室）

**产物**：`~/workspace/your_files/todo-apk/qingdan-nexio-step1-0.4.5.apk`，7,521,482 B，
sha256 `aad57f496e30b28a3ef39c495e1c8f0f6c8d9b3e952030bb6e8061fa3b1cb181`（与 release 输出逐字节一致）。
vc33 / versionName 0.4.5；aapt2：包名 `com.yier.qingdan.nexio`、label「亦尔清单」、launchable =
原版 MainActivity；apksigner 证书 `7b69bf55…` 不变。debug + release 均 BUILD SUCCESSFUL；
`:core:verifyCommonMainNexioDatabaseMigration` 显式执行通过（本版无迁移，schema 仍 11）。
**未真机测试。**

**① 切页位移/掉帧修复（本版主菜）**。真机录屏实证：左右切页滑到一半内容横跳一格，
无材质下依旧 → 玻璃采样不是主因。调查结论（切页掉帧调查报告）：宿主手机端自绘
HorizontalPageSwitch 窗口 = 锚点 ±1，动画过半翻号时窗口增减页面 → 中途整页入组 +
排布变化；叠加清单页管线裸算 + TabContent SideEffect 全量计数同帧重跑。
- **三页常驻**：改动只在调用点（`CourseScheduleAppMainContent.kt` 手机分支）——
  `navBarStyle != "rail"` 时传 `beyondPageCount = mainPagerPageCount - 1`（手机恒 3 页
  → beyond 2，窗口恒 {0,1,2}），三页全程常驻组合、Layout 按绝对页序固定排布
  （place 坐标本就用绝对页号），过半翻号时窗口集合不变、不再增减页。rail 回退路径
  保持 beyond=1；平板 VerticalPager 与 TabletMainTabPages 零改动；排班模式页数 1、
  beyond 归 0 无影响。HorizontalPageSwitch 本体零改动（其他调用方：课表周翻页、
  今日日翻页、AppRoutes 等的窗口策略不受影响）。远端页（距锚点 2）首次入窗走既有
  StagedPageMount 分帧组合（DayColumn 消费 LocalPageMountStage），启动组装被摊开。
  底栏点击/滑块/长按菜单/上滑手势零改动；位移仍走既有 graphicsLayer 绘制期平移，
  未引入任何常驻触摸层（v0.2.3.1 教训）。
  ⚠️ 内存预期：此前停在课表时今日页被摘除、停在今日时课表在窗内但清单恒在窗内；
  本版三页恒常驻，多保留约一页的组合与列表状态（量级同当年 keep-alive 评估的
  ~10MB 级），换切页全程零组装。今日页常驻有平板宿主先例（TabletMainTabPages
  常驻今日+课表），其页内时钟与宿主 appMinuteClock 本就共用。
- **管线缓存化（QingdanPages.kt TasksPage）**：listScoped / visible / active / done /
  sections 全部 remember 包裹，计算逻辑逐字搬运、零改写。键 = 全部真实依赖：
  listScoped(tasks, listFilter, courseFilter, today)、visible(listScoped, tagFilter,
  tagLogic, todayOnly, today)、sections(todayOnly, active, done, lists, tags,
  groupMode, sortMode, expandedIds, childrenMap, scopeIds, nestedMode, listFilter,
  today)。groupMode/sortMode/tagLogic 先读成本地值（QingdanViewSettings 是
  mutableStateOf 全局对象，读值既订阅变化又作键；sortForSection 内部仍直读
  sortMode，靠键失效保证新鲜）。flattenSection/rootsOf 仍是本地函数、调用时读
  当前捕获值，键齐则结果与裸算恒一致。连带收益：LaunchedEffect(visible) 的批量
  可见 id 回报不再每次重组重复触发（visible 实例稳定后只在真变化时触发，值不变）。
- **TabContent 计数下沉（QingdanTabContent.kt）**：菜单桥快照（lists 计数 + rail
  条目构建，含 (清单数+4) 趟 tasks.count 全量扫描）从 SideEffect 改为
  remember(tasks, lists[, bridgeToday]) 计算 + LaunchedEffect(快照) 写桥；跨零点
  靠 bridgeToday 作键在本页下次重组时刷新时间视图计数。KDoc 与 import 同步清理。
- **@Stable 未加（如实说明）**：QingdanRepo 是持 Context + 多个 MutableStateFlow
  的普通 class，标 @Stable 等于向编译器承诺「参数不变则输出不变」，其内部流的
  变化对 Compose 不可见，承诺不成立；且页体另有 `courses: List<Course>`（接口
  List 本就不稳定）等参数，单给 Repo 加标也换不来页体可跳过。故不加——本版的
  收益来自 remember 切断「重组 → 全量重算」，页体被重组调用时只剩接线级开销。
- 自查验收：切页路径上「过半翻窗增减页」已消除（窗口恒定）、「重组即全量重算」
  已消除（管线与计数全缓存）；分组/排序/筛选/嵌套/搜索/拖动逻辑与 0.4.4 逐项
  一致（代码逐字搬运 + 编译通过），QingdanSwipeRow.kt 本版零改动。

**② 流体云信息行补教室（CourseReminderHelper.kt）**：课中实况 API 36 路此前
`expandedText`（infoLine + 教室）先被 setStyle(BigTextStyle) 设置、随即被
setStyle(progressStyle) 覆盖，教室从未上卡。本版新增 liveInfoLine：教室折进
最终生效的 contentText ——「17:30下课 · 还剩62分钟 · 弘毅楼207」（教室仍走
shortClassroom 精简口径）。截断策略：整行上限 56 字，超长只截教室段尾部加
「…」，时间与剩余分钟永不截；教室段预算 < 2 字时整段不拼（只留 infoLine）。
低版本 NotificationCompat 降级分支保持原样（仍用 expandedText 两行）。
进度分段/配色本版未做（ColorOS 模板支持未验）。

**③ 例行**：「我的」副标题与关于段落同步 v0.4.5（QingdanPages.kt 两处）；
无数据迁移；手势状态机零改动。

## v0.4.6（2026-11-30，子任务展开/收起动画）

**产物**：`~/workspace/your_files/todo-apk/qingdan-nexio-step1-0.4.6.apk`，7,521,482 B，
sha256 `dd3e3847d528e8c3e761b101f2ca606ff9487cb1a1133b330871f61b8a0d06ba`（与 release 输出逐字节一致）。
vc34 / versionName 0.4.6；aapt2：包名 `com.yier.qingdan.nexio`、label「亦尔清单」、launchable =
原版 MainActivity；apksigner 证书 `7b69bf55…` 不变。debug + release 均 BUILD SUCCESSFUL；
`:core:verifyCommonMainNexioDatabaseMigration` 显式执行通过（本版无迁移，schema 仍 11）。
dex 烟检含 childExpandArrow / QdRow*Spec。**未真机测试。**

**唯一改动文件**：QingdanPages.kt（+ build.gradle.kts 版本号）。用户反馈：点父任务箭头
展开子任务是瞬间出现/消失、太生硬。根因：行上原本挂的默认 `Modifier.animateItem()`
在 0.3.6 加缩进包装 Box 后落到了内层 SwipeTaskRow 上，而 animateItem 必须挂在
LazyColumn 条目根节点才驱动条目增删动画——包装之后展开动画实际失效，只剩瞬间切换。

- **方案（行级动画路线，未动结构）**：animateItem 移回条目根（缩进包装 Box），给显式
  规格（文件级 `QdRowPlacementSpec` / `QdRowFadeSpec`）：placement =
  spring(dampingRatio 0.77, stiffness 420, IntOffset.VisibilityThreshold)——与
  QingdanTabMenu 弹窗同款弹簧，展开时下方行滑开让位、落位轻微回弹，收起反向滑回；
  fade = spring(dampingRatio 1, stiffness 420)——alpha 不过冲（过冲被图层截断且尾端
  在 0 附近回摆发虚），子行淡入/淡出。效果是逐行淡入 + 整块下方行平滑位移，视觉上
  即「高度渐展」；未走「整块容器 clip 揭开」路线：那要把子行从展平序列里拆成容器
  子组合，会动 0.3.6「全页每任务恰一行」的展平/拖动下标不变量，不值当。
- **不变量自查**：displayRows/sections/keys/expandedIds 逻辑零改动，行集与顺序与
  0.4.5 逐项一致；动画只在布局/绘制阶段（animateItem 的 alpha + placement 平移），
  不增删组合。淡出中的行由 LazyColumn 内部暂留一帧级时长（约弹簧收敛期）完成淡出，
  不属于数据行集、不参与下标数学。已知瞬态：收起淡出未结束的约 200ms 内点中正在
  淡出的子行，仍会打开其编辑器（任务本身存在，无数据风险），属 animateItem 通行行为。
- **与拖动共存**：摘除条件与 0.1.10 原口径同表达式同位置语义——被拖行
  （isDragging）与提交帧（suppressSettleAnim）不挂 animateItem，只是由内层行改挂
  条目根。拖动会话期间行集不增删（displayRows 走快照、顺序恒定），placement 无从
  触发；落点成子任务时 expandedIds 的新增发生在提交帧（动画已摘除），恢复后行已
  就位、不补播淡入。QingdanSwipeRow.kt 本版零改动（手势状态机未碰；其 modifier
  入参改传空 Modifier，动画职责移交条目根，注释已同步）。
- **箭头旋转**：TaskRow 尾部箭头改单字形「▸」+ animateFloatAsState 旋转
  （展开 90° 指下，同款 0.77/420 弹簧，label childExpandArrow），不再瞬间换 ▾/▸
  字形。TaskRow 其他调用方（搜索扁平行、今日内嵌、拖动浮层）不传 onToggleChildExpand
  时箭头不画，零影响；时间视图/搜索扁平模式无展开概念，未误伤。
- **例行**：「我的」副标题与关于段落同步 v0.4.6；无数据迁移。

## v0.4.7（2026-11-30，语音添加 + 通知栏快捷添加 + 分组标题同步动画）

**产物**：`~/workspace/your_files/todo-apk/qingdan-nexio-step1-0.4.7.apk`，7,538,566 B，
sha256 `bca9efe6e49debe5041e399476115955c53aac0873ae7610a24b3ea63ff09e33`（与 release 输出逐字节一致）。
vc35 / versionName 0.4.7；aapt2：包名 `com.yier.qingdan.nexio`、label「亦尔清单」、launchable =
原版 MainActivity、二进制 Manifest 含磁贴 service/QS_TILE/<queries>；apksigner 证书 `7b69bf55…`
不变；dex 烟检含 QdSpeechContract / QingdanQuickAddTileService / qd_quick_add_v1。
debug + release 均 BUILD SUCCESSFUL；`:core:verifyCommonMainNexioDatabaseMigration` 显式执行
通过（本版无迁移，schema 仍 11）。**未真机测试。** 构建注记：首次 release 在 R8 阶段被
运行时 OOM 杀（残留 JVM 占内存），清掉残留进程后 `--max-workers=1` 重跑成功（同 0.4.0 教训）。

**① 语音添加**（新文件 QingdanVoice.kt：QdSpeech + QdSpeechContract + qdMergeSpeechTitle）
- 机制：系统语音识别 RecognizerIntent.ACTION_RECOGNIZE_SPEECH，识别界面/引擎都是
  系统的，app 只收文本——**不申请 RECORD_AUDIO**（附件录音的 MediaRecorder 路径
  原样未动）。语言 zh-CN、EXTRA_PROMPT「说出要添加的任务，比如：明天下午三点交报告」。
  Manifest 加 `<queries>`（RECOGNIZE_SPEECH）供 Android 11+ 包可见性查询；
  无识别服务时入口先查 isAvailable → toast「本机没有可用的语音识别服务」，不硬调不崩。
- 入口①编辑面板：标题行改 Row（输入框 weight 1f + 右侧 36dp 麦克风钮，
  NexioIcons.Mic 主题色，多行时钉首行）。结果并入规则（qdMergeSpeechTitle）：
  标题空直接填；非空追加末尾——中文直接续写，仅衔接处两侧都是 ASCII 字母/数字
  时补一个空格防英文粘连。标题是编辑器既有状态，填入后「智能识别日期」建议条
  按新标题自动重算（remember(title) 驱动）：已验解析器对「明天下午三点交报告」
  覆盖完整（相对日 明天 + 时段 下午 + 时刻 三点→15:00），建议条照常接住。
- 入口②长按菜单：清单页签（menuTab=1）菜单在「新建任务」后加「语音新建」
  （QingdanTabMenu.kt）。桥最小新增（QingdanMenuBridge，既有语义未动）：
  voiceNewTaskPending + requestVoiceNewTask()；newTaskPrefillTitle +
  requestNewTaskWithTitle(title) 作 newTaskPending 的可选伴随载荷。清单页体
  消费 voiceNewTaskPending → 调起识别 → 结果走 requestNewTaskWithTitle →
  既有 newTaskPending 消费路径读走预填（presetTitle 本地状态，与课节预置同
  口径：只对这一次新建生效，onDismiss/onSave 清）→ TaskEditSheet 新参数
  presetTitle 作初始标题。取消/无结果：契约返回 null，静默回原界面、不开编辑器。

**② 通知栏快捷添加**（新文件 QingdanQuickAdd.kt + QingdanQuickAddTileService.kt
+ drawable ic_qd_add.xml 粗加号单色矢量）
- 磁贴：TileService，label「添加任务」、图标 ic_qd_add、ACTIVE_TILE；
  onClick 走 QdQuickAdd.openIntent（MainActivity + EXTRA_MAIN_TAB=1 +
  EXTRA_QD_QUICK_ADD=new）；API ≥34 用 startActivityAndCollapse(PendingIntent)
  （targetSdk 37 必须），低版本回退 Intent 版；锁屏时 unlockAndRun 先解锁再拉起。
  磁贴须用户在快捷面板编辑模式手动添加（系统规则），清单设置页有提示文案。
- 常驻通知：清单设置页新组「快捷添加」加开关（QdQuickAddSettings，键
  qingdan_quick_add_notif_enabled，**默认关**，NexioApplication 已 load）。
  开后 QdQuickAdd.sync 发通知：独立 channel qd_quick_add_v1（IMPORTANCE_MIN、
  无角标）、独立 id（"qd-notif|quickadd".hashCode()）、独立 requestCode 段
  （4701/4702/4703）——与任务提醒的 channel/id/code 严格隔离。标题「亦尔清单」、
  正文「点此快速添加任务」、ongoing、点整条 = MODE_NEW 直达新建；动作按钮
  「语音添加」= MODE_VOICE 直达 app 后走语音新建全流程。关开关即 cancel。
- 落点消费：MainActivity 新增 consumeQingdanQuickAddExtra（onCreate/onNewIntent
  都调，读掉即清）：MODE_NEW → bridge.requestNewTask()；MODE_VOICE →
  bridge.requestVoiceNewTask()；页签切换由 intent 自带的 EXTRA_MAIN_TAB=1 走
  既有路径。冷启动（桥标志在页体首次组合时被 LaunchedEffect 读到）与后台
  唤起（onNewIntent）落点一致，都是清单页 + 编辑器/识别。
- 恢复口径：sync 的调用点 = 开关切换时 + QdTaskReminderBootReceiver 四个
  既有动作（开机/更新/改时间/改时区）+ MainActivity onCreate 的 IO 块与
  onResume——被划掉/被系统清掉后，下次打开 app 即补发；权限未授予时 notify
  被系统静默丢弃（runCatching 兜底），设置页开开关时顺手申请 POST_NOTIFICATIONS，
  授权回调里补 sync 一次。ongoing 通知在多数系统上本就划不掉，补发是兜底。

**③ 分组标题同步动画（追加项，修 v0.4.6 真机反馈）**（QingdanPages.kt）
- 现象：展开/收起子任务时下方分组标题（「已过期」等）滞后闪现、无动画。
  根因如定位：0.4.6 只给任务行条目根挂 animateItem，分组标题是独立
  item(key="header-…") 没挂，行增删时标题瞬移。
- 改法：标题 item 内 GroupHeader 外包一层条目根 Box，挂与任务行同款
  animateItem（fadeIn/fadeOut = QdRowFadeSpec、placement = QdRowPlacementSpec），
  与行同步滑移。摘除条件与行同口径成对出现：reorderSession.active（拖动
  会话中）|| suppressSettleAnim（提交帧）时不挂——拖动时分组结构不变、
  标题不该被 placement 带着飘。GroupHeader 本体 wrap-content，外包布局中性。
- 同一 LazyColumn 其他 item 排查结论：分组分支空状态 item —— 仅在
  visible.isEmpty() 时作为唯一 item 出现，与行/标题从不共存，出现消失是
  整页内容切换而非位移，不挂；搜索分支计数 item —— 恒在第 0 位，下方行
  增删推不动它，不挂；搜索空状态 item —— 同分组空状态，不挂；搜索结果行
  —— 扁平模式无展开/无标题，且结果集随输入逐字替换，给它挂 fade/placement
  会让每次按键都播动画，故不挂（其删行时下方行仍瞬移，属已知保留项，
  与本次「标题与行不同步」的缺陷类无关）。QingdanSwipeRow.kt 本版零改动。

**④ 例行**：「我的」副标题与关于段落同步 v0.4.7；无数据迁移；手势状态机零改动。

---

## v0.5.0（versionCode 36）—— 风格包总开关一期 + 两项真机反馈修复

产物 `qingdan-nexio-step1-0.5.0.apk`，7,554,950 B，sha256 `faebcc59553e97513eb5fc7cf5c967de62eee1aac2845043b84b0137be19c3e6`，证书 `7b69bf55…` 复验一致；debug + release 均 BUILD SUCCESSFUL（release 中途两次遇运行时重启，靠盘上增量状态续跑完成；dex 字符串验过新代码在包内）。无数据迁移（schema 仍 11）。未真机测试。

### ① 风格包框架
- 新对象 `AppStyleSettings`（ui-shared `ui.utils`，键 `app_style_pack` 存 app_preferences，值 glass/minimal/md）：风格五件套的打包点——色板/形状/图标/动效读它与 nexioui 新增的 `LocalNexioMinimalStyle`；材质档由它联动锁定：进极简把 `AppMaterialSettings` 内存档位压 NONE（不落盘、不污染用户玻璃档选择），出极简按落盘值恢复。`NexioApplication` 在 `AppMaterialSettings.load()` 之后调 `AppStyleSettings.load()`（顺序反了锁不住）。
- 总开关在原版 `PreferenceSettingsScreen` 第一张卡首行（OverlayDropdownMenu「界面风格」：玻璃/极简/MD（即将推出，enabled=false）），遵循 v0.4.2 设置融合，不新开自研页。极简下：莫奈开关置灰 + summary「极简风格下不生效」、checked 显示关（偏好值不动）；材质下拉整单置灰 + summary「极简风格下锁定为无材质」；`effectiveMaterialLevel` 兜底 NONE 防本页 LaunchedEffect 把锁定顶回去。文案进 `PreferenceStr`（L 双语）。
- 动效总闸：`expect fun platformAnimatorDurationScale()`（Theme.kt 声明；Android actual = `ValueAnimator.areAnimatorsEnabled()`，iOS/JVM 恒 1），经 `LocalNexioMotionScale`（nexioui 新增 local，与 `LocalNexioMinimalStyle` 同文件 `StylePackLocals.kt`）在 CourseScheduleTheme 下发。

### ② 极简色板与框架控件分支（nexioui，全部以 LocalNexioMinimalStyle 门控，玻璃零变化）
- 色板：`NexioColorScheme.kt` 追加 `NexioMinimalLightColorScheme`（纯白底/纯黑字，dividerLine=#E3E3E3 弱线、outline=#000 强线、error=#D71921）与 `NexioMinimalDarkColorScheme`（纯黑底/纯白字，弱线 #2A2A2A=规格下限、强线 #E8E8E8、error=#E5484D；ink2/ink3 浅 #595959/#8A8A8A、深 #A6A6A6/#737373）。`rememberAppThemeColors` 极简分支优先于莫奈与默认色板、只跟随深浅（风格与深浅正交），同时关掉 isDynamicColor。
- Card：极简下圆角封顶 4dp、面色强制页面底色、1dp outline 强线描边（各页卡片自动线框化）。
- ProgressiveBlurTopBar：极简早分支——纯色条（scheme.surface）+ 底部 1dp dividerLine，总高口径与玻璃版一致。
- BlurBottomSheet（手机）：底色→页面纯色、顶角 36→8dp、边光 shader 换顶部 1dp 强线、scrim 浅 32%/深 60%；拖动柄 24×3dp 直角短线 ink3 色。BlurBottomSheetTablet：底色纯色、圆角 4dp + 整圈 1dp 强线、scrim 同口径。
- BottomBar（非液态那支；极简材质锁 NONE 恒走它）：容器色→页面纯色、胶囊与圆钮描 1dp 强线、图标单色 ink；选中指示短线见 ④ 场景 4。手势层/滑块几何/热区零改动。

### ③ 清单侧极简（androidApp，新文件 QingdanStyle.kt：qdMinimal/qdMotionScale/rememberQdMinimalPalette/QdPriorityShape）
- 任务行（QingdanPages.TaskRow 极简分支 MinimalTaskRow）：去卡改行 + 底 1dp 弱线（左缩进 36dp 对齐标题起点）；标题 15sp（高优先 SemiBold 代色）；元数据 ≤3 项 12sp ink2（逾期日期用 accent 红，白名单内）；课程/标签只以 5dp 色点 + 描边小框出现（§3.12 配额）；置顶 = 4dp ink2 方标；优先级 = QdPriorityShape 形态编码（高实心/中空心/低虚线 ink3，§3.6）；勾选圈 MinimalCheckCircle 视觉 18dp/1dp ink2，热区保持 24dp。GroupHeader 极简分支：去胶囊，12sp ink2 + 字距 0.08em + 上 24dp 留白。TasksPage 极简下行距 0（spacingPx 同步归 0 保让位数学）、DayTasksSection 行距 0。
- 编辑面板（TaskEditSheet）：MetaActionButton 描边化（透明底+1dp 弱线+4dp 角）、DividerLine 换 1dp token 弱线、标题底线（常态弱线/聚焦强线，onFocusChanged 驱动）、NLP 建议条描边化、备注编辑/预览切换描边+选中反色、优先级钮色点换形态、优先级面板选项行线框化（当前项强线+形态编码）。清单选择面板等其余浮窗靠 nexioui 弹层分支 + scheme 自动跟随。
- SwipeTaskRow 仅视觉层：极简下行底衬 = 页面纯色（代 continuousSurface）、嵌套/批量描边角 20→4dp、SwipeActionButton 收敛为 ink 实心圆+白图标（删除独用 accent 红）。手势状态机/pointerInput 链/位移结构零改动。拖动浮层底衬换纯色 + 1dp 强线 4dp 角。
- QingdanTabContent：清单背景洗色（0.4.4 bg_color 渐变）在极简下关闭（§3.12 配额）。ListsPage 图标收进 1dp 弱线方框、色点缩 5dp（卡片本体靠 nexioui Card 分支线框化）。课表页本版只走极简色板 + 材质锁（网格线框化属二期）。

### ④ 描绘动效（仅极简生效，MotionTokens = LocalNexioMotionScale 总闸，关则 snap 瞬时）
- 场景 1 完成（MinimalTaskRow 单条 Animatable 450ms 线性分段，规格 §2.5 序列）：0–220ms 一笔画勾（MinimalCheckCircle 两段折线按程长分配）、170–430ms 删除线画过标题（drawWithContent，落定后由文本自带 LineThrough 在 ≥0.99 时接管）、330–450ms 填充翻转（ink 实心、勾反色）。状态先行（Repo 已落库），取消完成反向 150ms。
- 场景 2 子任务展开连接线（TasksPage 条目根 drawWithContent，在缩进 padding 之前的坐标系）：竖线 x = (depth−1)×16+12dp（父圈中心），横 tick 在子行中高；每父任务一条 Animatable（展开时建、收起时摘），总时长 240+40×(后代行数−1)ms，子行按同父序号错峰读局部进度。与 v0.4.6 animateItem 的分工：animateItem 仍管行集增删的淡入/placement（布局层，两风格共用）；连接线是内容描绘层、不驱动布局，不叠位移。拖动会话中恒满格。**已知偏差**：收起时连接线不做规格的 180ms 自下而上收回（行集由 animateItem 淡出，线随行消失）；展开箭头旋转用独立 200ms tween，未与线生长共用进度。
- 场景 4 底栏指示线（nexioui BottomBar 绘制层）：1.5dp×24dp 强线贴胶囊内侧上沿，Animatable 按 currentIndex 滑移，长度 sin 曲线中途拉长（24dp→页签距×0.85），260ms easeInOutCubic（CubicBezierEasing(0.65,0,0.35,1)）。
- 场景 6 新建入场框（MinimalTaskRow）：TasksPage 以「上一组合帧 id 集 + createdAt 5 秒内」判定 freshIds（首帧只建基线不播），经 SwipeTaskRow.freshEntry 透传；行内 frameAnim 沿周长描 1dp 强线一圈 280ms、末 20% 淡出，只播一次。**已知偏差**：文字未做规格的「框闭合后淡入」分段（文字随行 animateItem 淡入），框线淡出后底边归于行自带 hairline 分隔线。

### ⑤ 问题一（追加）：清单页时底栏丢材质背景
根因：宿主底栏采 `chromeBackdrop = mainContentBackdrop`（壁纸 + 各页内容层组合）；原版每页有自己的 LayerBackdrop 并挂 `pageContentLayer` 记录，**清单页从来没有**——玻璃档下底栏切到清单页采不到任何像素、材质渲染为空；无材质档底栏走实色填充不依赖采样，反而正常（与 v0.4.5「清单页底为不透明 surface」的旧结论不矛盾：页面底一直在，缺的是录进采样层）。
修法（与原版页同款）：State 加 `qingdanContentBackdrop`；CourseScheduleApp 创建并加入 mainContentBackdrop 组合；MainContent 清单分支挂 `.then(pageContentLayer(qingdanContentBackdrop))`（NONE 档自动空转）。滚动跟录：QingdanMenuBridge 加 `listScrollInProgress`，TasksPage 新增 `onListScrollInProgress` 回调（LaunchedEffect(listState.isScrollInProgress) 外报，TabContent 写桥），`liquidGlassMustRecord` 与 `chromeBarMustRecord` 各加一读项，与今日页 todayListScrollInProgress 同款。

### ⑥ 问题二（追加）：二级菜单触发时机混乱
根因有三：
(a) 单击触发是设计内行为（再点当前页签开菜单），但玻璃底栏有**回声交付**：液态/柔光底栏靠 snapshotFlow 同步内部 currentIndex 回调 onTabSelected，一次点选切页先后收到两记同下标交付，第二记在 selectedTab 已更新后到达，被误读成「再点当前页签」→ 切页即弹菜单（NONE 档单交付故不显）。
(b) 长按不可靠之一：滑动选择开时，单纯长按原地松手被 settleQingdanSlide 判「划出簇外」直接关掉刚开的菜单（一闪而过）。
(c) 长按不可靠之二：滑动选择关时 settle 提前返回、不置 suppress，长按别的页签后尾随 click 立即切页并关菜单。
修法：
- 新增设置「单击页签打开快捷菜单」（清单设置 → 快捷菜单组，键 `qingdan_menu_tap_open`，默认关；QingdanMenuSettings.tapOpenMenu + QingdanListSettings 开关 + ui-shared QingdanMenuPrefs.tapOpen 现读现用）。关时 handleQingdanTabClick 对当前页签再点直接返回，长按为唯一触发；开时恢复旧行为（summary 已轻提示玻璃下偶有误弹）。
- 回声去重（与设置无关、恒生效）：handleQingdanTabClick 切页交付落记 (下标, TimeSource.Monotonic 时刻)，400ms 内同下标再交付按回声吞掉。真人再点是新按下、间隔远大于回声的一两帧；已知边界：切页后 400ms 内真人极速再点同页签（且开了单击触发）会被吞一次。
- 长按松手结算改「投入判定」：手指滑出底栏上沿 8dp 以上或曾命中任一胶囊才算投入滑动选择，松手按旧规结算（命中执行/未命中取消）；未投入的原地长按松手 = 菜单保持打开 + 置 suppress 吞尾随 click（滑动选择关时同款，不再被尾随 click 切页关菜单）。
- 首次提示气泡文案改为「长按页签，有快捷菜单」。平板 rail 无长按菜单口径不变；未引入任何常驻触摸层（观察器仍是既有两层 Initial pass 旁观）；上滑手势与滑块拖动切页行为不变。

### ⑦ 自查
- 手势红线：QingdanSwipeRow 手势链、底栏两观察器的判定窗口/消费口径、拖动会话数学均未动（只动绘制与结算分支）；热区：勾选圈 24dp、露钮 46dp、底栏几何全保持。
- MD 档：normalize 回落玻璃，落盘 md 也不会卡在未实现风格。
- 「我的」副标题与关于段落同步 v0.5.0（关于段落已换成本版风格包说明）。


## v0.5.1（2026-11-30，任务时间段 + 专注白噪音）

**产物**：`~/workspace/your_files/todo-apk/qingdan-nexio-step1-0.5.1.apk`，7,554,946 B，
sha256 `362fe74e5da7acacb776ad42628f99238b58320ed12705ef556082c6fc5dad75`（与 release 输出逐字节一致）。
vc37 / versionName 0.5.1；aapt2：包名 `com.yier.qingdan.nexio`、label「亦尔清单」、launchable =
原版 MainActivity；apksigner 证书 `7b69bf55…` 不变；dex 烟检含 QdNoisePlayer /
QdFocusNoiseSettings / QdNoiseKind / qdRangeFullLabel / qdRangeTimeLabel / start_date。
debug + release 均 BUILD SUCCESSFUL；`:core:verifyCommonMainNexioDatabaseMigration`
通过（迁移 11→12）。**未真机测试。** 构建插曲：首轮 debug 编译失败——
QdFocusNoiseSettings.setKind 与 by mutableStateOf 属性的 JVM setter 撞签名
（同 0.4.4 插曲③），改名 updateKind 后通过；release 中途被误杀一次、重跑成功。

**① 任务时间段**
- **数据**：迁移 11→12（先 generateCommonMainNexioDatabaseSchema 落基线
  `databases/11.db`，再写 `11.sqm` 两条 ALTER）：qd_task 加 `start_date` /
  `start_time`，类型与 due 同口径（INTEGER epoch day / 当天分钟数；任务书
  写的「字符串字段惯例」与现库实际不符，按 due 的 INTEGER 口径走）。
  两列为空 = 单点任务，旧任务行为不变。insertTask / updateTask 带上两列；
  另加 `setTaskStart` 查询给「只改起点」的路径用（日期面板确认
  applyDateSelection、重复生成、备份导入），不动 setTaskSchedule 既有签名。
  QdTask 加 startDate / startTimeMinutes（带默认值，全部构造点均命名参数、
  无位置错位风险）；loadAll / saveTask / insertFullTask / 种子数据全同步。
- **编辑（QingdanDatePanel）**：原「时间段」占位页签做实。QdDateSelection
  加 startDate / startTimeMinutes（默认 null，旧调用点零改动）。页签内：
  「时间段」开关行（开启时默认把开始日期预填为结束日期）、开始日期/开始
  时间/结束日期/结束时间四行（结束两行与「日期」页签共用同一对
  selDate/selTime，改哪边都同步）、页签内一只 MonthCalendar 按
  rangeCalTarget 编开始或结束、时间选择器按 timePickerTarget 写回两端。
  等高机制由写死 height 改 heightIn(min=日期页高)，内容更高可长高、外层
  可滚动。校验 qdRangeError 在 ✓ 时拦截：缺开始/结束日期、或开始不早于
  结束（缺时刻按全天边界：开始 00:00、结束 23:59）→ 不确认、自动跳回
  时间段页签亮红字。「清除时间段」只清起点两列、结束保留退回单点；
  「日期」页签的「清除」与编辑页日期行「清除」连段一并清（结束没了段
  不成立）。PlaceholderRow 占位组件随之删除。批量改日期（batchSetSchedule）
  不动各任务起点（批量口径：只改结束；若把结束改到起点之前，段在数据层
  保留、展示 helper 照常渲染，属已知边角）。
- **展示**：QingdanData 加 qdRangeTimeLabel（同日 →「14:00–16:00」，单边
  缺时刻降级「14:00 起」/「至 16:00」，双边无时刻返回 null）与
  qdRangeFullLabel（跨天 →「11月30日 14:00 – 12月2日 16:00」，一次替代
  日期+时刻两条目）。接入三处卡片 meta：玻璃 TaskRow、极简
  MinimalTaskRow、QingdanViews 视图卡；今日页 DayTasksSection 复用
  TaskRow 自动跟随。编辑页日期行有段时整行显示区间（同日紧凑式）。
  时间线/四象限紧急判定仍以 due 为准，未动。
- **提醒/重复**：提醒基准仍是 due，偏移语义未动（调度器只读 due 两列）。
  QdRepeat.spawnNextOccurrence：起点按 due 的平移天数整体平移
  （ChronoUnit.DAYS.between(旧 due, 新 due)），时刻不变、段长不变；
  due 为空无从算平移量时不带段。
- **备份**：导出加 startDate / startTime；导入按 isNull 读取，旧备份
  无字段 → 空（单点），新备份回环完整。

**② 专注白噪音**（新文件 QingdanNoise.kt）
- 种类 QdNoiseKind：无 / 白噪音 / 粉红噪音 / 雨声。QdNoisePlayer 程序
  合成 PCM（22050Hz 单声道 16bit）：白 = 均匀随机（增益 0.30）；粉红 =
  Paul Kellet 三节一阶低通滤波组；雨 = 两级一阶低通（α 0.16/0.10）压
  高频 + 慢调制增益（3 整周期主涨落 + 23 整周期细碎起伏，均为缓冲整
  周期、循环接缝增益连续）。缓冲白/粉红 4 秒、雨声 12 秒，AudioTrack
  MODE_STATIC + setLoopPoints 无限循环；USAGE_MEDIA，音量跟随系统媒体
  音量；不带音频资源、不联网、不申请权限。
- 绑定（QingdanPages.FocusPage）：player 以 remember 持有；
  LaunchedEffect(running, noiseKind)——跑动且 kind≠无 → start（同种
  续播/异种重建），跑动且选「无」→ stop，未跑动 → pause（停在原处，
  继续从原处接）；LaunchedEffect(finished) 完成即 stop；模式切换与
  重置钮显式 stop；DisposableEffect onDispose stop，离开页面不残留。
  切声音即时生效（跑动中改 kind 触发 effect 重建缓冲）。落库口径未动
  （仍整轮完成才 recordFocusSession）。
- 持久化 QdFocusNoiseSettings：键 `qingdan_focus_noise` 存
  app_preferences，NexioApplication 已 load，默认「无」；专注页计时圆
  下方加「环境音」四档胶囊单选行（与模式钮同款样式）。已知：专注页
  Column 非滚动结构，本版内容变高约 90dp，小屏机型上可能顶到页面
  底部边距，真机留意。

**③ 例行**：「我的」副标题与关于段落同步 v0.5.1；手势状态机
（QingdanSwipeRow / 底栏两观察器 / 拖动会话）零改动；未引入新
material3 组件（时间选择器沿用面板既有 material3 TimePicker）。


## v0.5.2（2026-11-30，极简顶栏遮挡回归修复）

**产物**：`~/workspace/your_files/todo-apk/qingdan-nexio-step1-0.5.2.apk`，7,554,950 B，
sha256 `e0d14c378ca9f23e63047958465241f872db5a12d27cb0ec1b789c70a383e947`。
vc38 / versionName 0.5.2；aapt2：包名 `com.yier.qingdan.nexio`、label「亦尔清单」、
launchable = 原版 MainActivity；apksigner 证书 `7b69bf55…` 不变。debug + release
均 BUILD SUCCESSFUL（release 首跑中途遇运行时重启被 SIGTERM、/tmp 日志同灭，
清残留后重跑成功）。无数据迁移（schema 仍 12）。**未真机测试。**

**根因**（用户真机截图：极简 + 课表页，顶栏面板变高、盖住网格第一行；其他页顶部同样）：
`ProgressiveBlurTopBar` 的 `totalHeight` 是**糊带高**，设计上比栏内容多一截
「淡出尾巴」——默认带 72dp 对折叠栏 52dp（尾 20dp）；课表页显式传 120dp 对
内容（状态栏+52+星期行 40=92dp，尾 28dp）；DocumentPageScaffold 带头部组件时
144dp 对内容约 92dp。页面让位一律按**栏内容高**算（`scheduleContentTopPadding`
注释「糊带只是装饰」，内容顶 = 星期行底 + 2dp = 状态栏+94dp；scaffold 页
`collapsibleTopInset` 按 `currentHeightPx` 在 layout 期补齐大标题高），内容顶
有意压在带底之上、躲在尾巴下面。玻璃各路径（真渐进 edgeFade / 假渐进淡出 /
渐变遮罩 0.98→0）带底都是渐隐，尾巴盖住的内容仍可见，一直没事。v0.5.0 极简
分支把整带画成 100% 不透明 surface + 在带底画 hairline：尾巴成实心板——课表页
盖网格顶 26dp（内容顶 状态栏+94 对带底 状态栏+120）；其他页折叠/滚动时盖内容
顶最多 20dp；大标题展开时（内容高 状态栏+52+标题高 > 带 72）hairline 落在
标题区中间。BUILD-NOTES 0.5.0 节写的「总高口径与玻璃版一致」只对带高成立，
**绘制口径**不一致才是回归点。

**修法**（只动 nexioui `ProgressiveBlurTopBar` 极简分支一处，玻璃分支零改动）：
实心填充只画到栏内容实测高——`onSizeChanged` 记 content 高（px 状态），填充盒
用 `Modifier.layout` 在 layout 期读状态定高（与 DayOfWeekRow /
collapsibleTopInset 同款，不进组合、随折叠动画逐帧跟），hairline 落在填充底边
= 栏的真实下边界，与玻璃的视觉边界（淡出起始处）对齐；首帧未量到按带高兜底。
外层报告尺寸用不绘制的 Spacer（height = totalHeight）撑住，保持
max(带高, 内容高) 与玻璃同口径，chromeBlocked 等按外层尺寸命中的浮层不变。
未逐页改 padding；手势/底栏/采样层（含 0.5.0 清单页记录层）未动。

**高度自查（手机、状态栏 S、折叠高 52、大标题高 T≈40）**：
- 课表页：内容高 S+92、内容顶 S+94 → 填充止于 S+92，网格零遮挡（修前盖 26dp）。
- 今日/清单页：带 S+72、内容高 S+52（无大标题）~ S+52+T（展开），页面让位
  = 内容高 + extra（collapsibleTopInset 逐帧补齐）→ 填充 = 内容高，恒零遮挡。
- 设置系（DocumentPageScaffold / QingdanDocScaffold）：带 S+72（带头部组件
  S+144），内容顶 = S+52 + pageTopExtra + 折叠补齐 = 内容高 + extra → 同上。
- 玻璃风格：分支未动，行为与 v0.4.7 口径一致。

**例行**：「我的」副标题与关于段落同步 v0.5.2（关于段落改记本版修复）。

## v0.5.3（2026-11-30，极简清单页顶部留白 + 回到今天钮白胶囊修复）

**产物**：`~/workspace/your_files/todo-apk/qingdan-nexio-step1-0.5.3.apk`，7,554,950 B，
sha256 `8cdb57bf94c641b4dc77f40cfe7a058379b24de39f3706f0c34bec7ba676f18d`。
vc39 / versionName 0.5.3；aapt2：包名 `com.yier.qingdan.nexio`、label「亦尔清单」、
launchable = 原版 MainActivity；apksigner 证书 `7b69bf55…` 不变。debug + release
均 BUILD SUCCESSFUL（release 中途因并入第二项修复停过一次，改完从当前源码整包
重跑；dex 与 0.5.2 两份均不同，确认新代码入包）。无数据迁移（schema 仍 12）。
**未真机测试。**

**修复一 · 清单页顶部留白**（用户真机截图：极简深色、清单页，hairline 到首个
分组标题之间空了几十 dp）：
- 根因：清单主页（TasksPage 非内嵌）与全部清单浮层（ListsPage docSkeleton=false）
  的内容顶不读顶栏实测高，用的是 0.1.8 旧壳时代写死的魔数
  `PAGE_TOP_PADDING = 84.dp`（`pageContentPadding()`）。本页顶栏
  CollapsibleTopAppBar(showLargeTitle=false) 内容高只有 S+52 → 多让
  **84 − 52 = 32dp**。玻璃下糊带 S+72 向下渐隐、内容顶 S+84 只在带底下方
  12dp 且首项是实心胶囊分组标题，读不出空；极简下顶栏实心填充止于 S+52 +
  hairline 硬边界（0.5.2 修），32dp 纯底色裸露，再叠极简分组标题自带的
  24dp 顶距，首行字落到 S+108，hairline 之下共 **56dp** 无墨区——即截图。
  （与最初假设的差异：页面不是读了顶栏外层带高，而是压根不读、写死魔数；
  魔数甚至比带高还大 12dp。）
- 修法（QingdanPages.kt 一处收口）：新增风格感知基准 `pageTopBase()`——
  玻璃返回 84 原值（零回退）；极简返回 CollapsedHeight(52) + 12 = 64。
  12 的来历：与玻璃下「首项在带底下方 12dp」的视觉留白等效，且与设置系
  scaffold 卡片口径 pageTopExtra(手机)=12 一致；极简首行字位
  S+52+12+24=S+88 ≈ 玻璃胶囊字位 S+84+5=S+89，几乎重合。
  `pageContentPadding()` 与 TasksPage 搜索浮层（同锚 PAGE_TOP_PADDING）
  一起改用该基准，搜索时「浮层贴内容顶、列表再让 54dp」的相对几何两风格
  一致。全部清单浮层共用 pageContentPadding，同口径自动跟随。
- 未动：顶栏组件（0.5.2 的课表遮挡修复保全，课表填充止点仍为内容高）、
  玻璃的一切数值、手势/底栏/采样层。FocusPage 死分支（路由恒传
  docSkeleton=true）仍直用 PAGE_TOP_PADDING 常量，不在收口函数内，保持原样。

**修复二 · 课表页「回到今天」悬浮钮极简深色白胶囊**（用户真机截图：第 15 周、
极简深色，钮成发光纯白胶囊、字看不见）：
- 根因：`BackToNowFloatingButton` 的设计假设 primary 是饱和品牌色——填充取
  primary（玻璃 fill / 无材质实色 / 阴影色全是它）、文字写死 Color.White。
  极简把材质锁 NONE：`glassEffectsEnabled()=false`、`solidSurfaceAlpha→1`，
  填充遂走 onDrawSurface 的 primary 实色；而极简深色板 primary = 纯白
  （NexioMinimalDarkColorScheme）→ 白底 + 白字 + 白色光晕阴影（alpha .4
  模糊）= 发光白胶囊。极简浅色 primary=纯黑，是黑底白字，对比尚可但不合
  极简规矩，一并收口。
- 修法（与底栏换皮同规矩，只加极简分支、玻璃零改动）：填充换
  `surface`（深 #000 / 浅 #FFF）、加 1dp 强线 `outline`（深 #E8E8E8 /
  浅 #000）描边、字色换 `onSurface`（深白 / 浅黑）、drawBehind 阴影在
  极简下整段跳过、玻璃 shader 显式以 `!minimal` 关死（不只依赖材质锁）。
- 同页同款扫描：`CrossWeekDropHint`（跨周拖拽提示胶囊，CourseScheduleApp
  OverlayLayers）与本钮同一套柔光 + primary 填充 + 白字 → 同病，同口径
  一起修（surface + 强线 + onSurface）。顺带 `EdgeAutoPageIndicator` 箭头：
  色带是 primary 34% 半透明、不构成实色同病，但箭头写死白色在极简浅色
  下压黑带对比不足 → 极简下箭头改 onSurface（深色仍白、浅色转黑）。
  同模式第三处 LiquidGlassBottomBar 是底栏本体、0.5.0 已单独换皮，不在
  本次范围。本钮的平板 rail 调用点（LiquidNavigationRail）共用同一组件，
  自动受益。

**高度口径对照（手机、状态栏 S、栏内容高 52）**：
- 今日：内容顶 = S+52 + collapsibleTopInset（折叠时 0）+ 首项内距 8。
- 清单：玻璃 S+84（不变）；极简 S+52+12=S+64（修前 S+84，多让 32dp）。
- 课表：内容顶 = 星期行底 + 2 = S+94（栏内容 S+92），不变。
- 设置系 scaffold：S+52 + pageTopExtra(0/12) + collapsibleTopInset，不变。

**例行**：「我的」副标题与关于段落同步 v0.5.3（关于改记本版两项修复）。

## v0.5.4（2026-12-01，极简风格包二期首批：课表线框化 + 点阵/像素字 + 线框圆角设置）

**产物**：`~/workspace/your_files/todo-apk/qingdan-nexio-step1-0.5.4.apk`，7,571,334 B，
sha256 `7cbdc2264ebc119faba76df088d986bf8b83c59964bc48d2ad827ce15b9b0d72`（与 release 输出逐字节一致）。
vc40 / versionName 0.5.4；aapt2：包名 `com.yier.qingdan.nexio`、label「亦尔清单」、launchable =
原版 MainActivity；apksigner 证书 `7b69bf55…` 不变；dex 烟检含 DotMatrixText / PixelText /
minimal_corner_tier / rasterizeGlyphDots。debug + release 均 BUILD SUCCESSFUL；
**无数据迁移**（schema 仍 12）。**未真机测试。** 构建插曲：首轮 release 被 OOM 杀
（daemon 消失），清残留 JVM 后 `--max-workers=1` 重跑成功；debug 首轮一处编译错
（CourseCard 的 clipPath 是 drawscope 扩展函数、需显式 import），修后通过。
全部内容以 LocalNexioMinimalStyle / AppStyleSettings 门控，玻璃分支逐像素不变。

**① 课表页线框化**（用户点名：课表主题默认「跟随」，极简下课表也应黑白线框）
- **优先判定**：线框与否只看风格包——风格包 = 极简 ⇒ 课表走线框，与课表自有
  外观值（AppearanceConfig 的卡片着色/不透明度/圆角等）无关，那些值继续管玻璃
  包下的课表；课表主题 ThemeMode（跟随壁纸/跟随应用/浅/深）只决定深浅强制，
  经主题色流入极简色板，不单独触发也不豁免线框。即「风格包优先、课表主题的
  跟随项照常跟随深浅」。
- 周网格（MainScheduleScreen.WeekGridPage 的 Row drawBehind）：极简下网格线恒显
  （不读 showWeekGridLines 开关、不走显隐动画，progress 强制 1）、线色 =
  色板 dividerLine（1dp 弱线）全 alpha；竖线贯通全高（不再绕分界带分段）；
  今天列（当前周页、todayLocalDate 的 isoDayNumber 在 dayRange 中的列）左右
  两边以 outline 强线同宽框出。星期行（ScheduleTopBar.DayOfWeekRow）：今天
  列头改反色块（onSurface 底 + background 字），不用主题色。
- 课程块（CourseCard）：极简强制平涂路径（layeredSurface && !minimal）；
  圆角 = 圆角令牌（不再吃 cardCornerRadius/平板 1.3×）；填充 = 页面底色，
  活动课（本周 && 非放假 && 非停课）叠 8% 课程色极弱底、非活动课纯底色；
  drawWithContent 按卡形 outline 描 1dp outline 框线 + 左侧 3dp 色条
  （clipPath 裁进卡形，圆角档下不溢出；活动课 = 课程色，非活动课 = ink3）；
  文字两级墨：课名 onSurface（非活动课降 onSurfaceVariantSummary）、
  教室/教师 onSurfaceVariant（非活动课降 onSurfaceVariantActions）——
  非本周弱化走文字降级不走彩色；标记（调课/休课/补班）保留语义改单色：
  底 = 墨 14%（补班式）/黑白 8–10%，字 = 墨（补班式全墨、其余 55%），
  courseTint 在极简下传 onSurface 实现；多课圆点、自定义时刻片本就吃
  textColor 自动单色。正在上课的 2dp 主题色描边保留（极简色板 primary
  即墨色，读作强框）。手势链（courseCardGesture）未动。
- 今日页时间轴（TodayTimelineView.TodayTimelineCard）：内容 Row 抽成
  cardContent lambda，玻璃走原 BlurCard 不变；极简走线框 Box：页面底 +
  1dp outline 框（圆角令牌）、左色条由 4dp 胶囊改 3dp 方条；文字本来就是
  墨/次级墨未改。今日列表模式行无大色块、只吃色板，不在本项范围。

**② 大标题圆点点阵字**（nexioui 新组件 dotmatrix/DotMatrixText）
- 路线：逐字平台栅格化采样——expect/actual（Android = android.graphics
  Paint/Bitmap；Skiko = org.jetbrains.skia，尽力而为、Android 产物不编译它）。
  网格 16 行；全角 16 列、半角（ASCII）8 列、字间 1 格；字号以高 ×1.05 画入
  (cols×rows)×4 超采样位图，每格 4×4 子格平均 alpha 覆盖率 > 0.30 判亮；
  半角字形以 textScaleX 压进格宽。绘制：总高 = 字号 ×1.2（与默认行高比
  一致，替换 Text 后折叠距离基本不变），点半径 = 格 ×0.36，颜色取调用方
  传入的内容色。缓存：字形格按 (字符, 列, 行, 粗体) 全局 HashMap 缓存，
  只算一次；组件层 remember(text, bold) 持整串格阵。
- 容纳规则：总宽超可用宽先等比缩格，缩到 55% 仍放不下、或文本含代理对
  字符（emoji 等无法点阵化）→ 整体退回普通 Text 单行省略。清单标题带
  emoji 图标前缀时即走此退回。
- 落点：CollapsibleTopAppBar 大标题层（极简下恒点阵，覆盖今日页
  CourseScheduleChrome、DocumentPageScaffold 全部页面——设置系/我的/
  习惯/统计等自研页）；另加 opt-in 参数 dotMatrixSmallTitle（缺省 false）：
  课表顶栏（第N周，只有小标题）与清单主页/全部清单页顶栏开启；批量模式
  顶栏（已选 N 条，临时状态栏）未开启。折叠小标题其余页面保持普通字体。
  只换绘制：外层 Box 的 alpha/位移/模糊与 Column 的 onSizeChanged 高度
  联动原样，scrollBehavior 不动。

**③ 数字像素字（方点）**（同文件 PixelText）
- 内嵌 5×7 手工字模常量表（0-9 与 `: . - / % +`、空格），不走平台栅格化：
  逐字查表画方格（格内缩 8% 留缝），每字 advance 6 格，总高 = 字号。
  逐秒变化的字符串重绘只是查表，尺寸恒定、无闪烁。缓存按字模常量本身，
  无需运行时缓存。
- 落点：节次列 SectionItem 节次号（15sp；自定义中文节次名无字模、保留
  普通字体）与起止时刻（10sp）、SpecialTimeLabel 时刻；时间轴 TimelineAxis
  整点时刻（8sp——像素字模比比例字体宽，36dp 轴列里 9.5sp 放不下「08:00」，
  取 8sp 约 33dp 右对齐）；专注页计时（42sp，宽约 174dp 在 230dp 圆内）；
  统计页成就值数字（26sp，「分」单位普通字体并排）、专注次数（纯数字值
  判定 all isDigit 才像素化，「25 分钟」类混合串保持普通字体）、近 7 天
  柱顶分钟数（数字像素 + 「分」普通字）。第N周数字走第二项圆点点阵。

**④ 极简线框圆角设置**
- 存储：AppStyleSettings 加 cornerTier（键 `minimal_corner_tier`，与
  app_style_pack 同 app_preferences 文件，load() 一并载入），四档
  square/slight/round/large = 0/4/8/16dp，cornerDpOf 是唯一数值定义处；
  缺省 slight 4dp = 0.5.0 写死刻度，升级无感。
- 下发：Theme 的 CompositionLocalProvider 加 LocalNexioMinimalCorner
  （nexioui StylePackLocals 新增，缺省 4.dp）；清单侧 QingdanStyle 加
  qdMinimalCorner() 直读 AppStyleSettings。
- 设置行：原版 PreferenceSettingsScreen 第一卡「界面风格」行正下方新增
  「线框圆角」OverlayDropdownMenu（四档、即时生效 + 落盘 + FeatureLog），
  非极简时 enabled=false + summary「仅极简风格下生效」（同莫奈置灰先例），
  未开自研页。
- 管辖清单（极简下读令牌）：nexioui Card 圆角上限（minOf(调用方, 令牌))、
  BlurBottomSheet 顶角（令牌 ×2、上限 32dp；缺省档 = 8dp 与 0.5.0 一致）、
  BlurBottomSheetTablet 浮窗圆角与描边、底栏胶囊 + 圆钮形状与描边
  （capsuleShape lambda 极简下换 ContinuousRoundedRectangle(令牌)——
  **注意：缺省档下底栏由全胶囊变 4dp 圆角矩形，这是任务书点名的管辖
  范围，非回归**）、底栏选中药丸裁剪（CapsuleSliderPill）、课表课程块
  圆角与卡内标记/时刻小片、今日时间轴卡、BackToNowFloatingButton 与
  CrossWeekDropHint 形状（buttonShapeBlock/hintShapeBlock 的 remember
  改以形状为键，否则切档不刷新）、清单侧编辑面板描边 chips / NLP 建议条 /
  备注编辑-预览钮 / MetaActionButton / 优先级选项行 / 任务行标签 chips /
  拖拽浮层框 / 清单图标方框（TaskEditSheet 8 处 + QingdanPages 4 处
  RoundedCornerShape(4.dp) → qdMinimalCorner()，均在极简分支内）。
- 例外：勾选圈、颜色点（课程色条端点/清单色点/多课圆点）恒全圆（功能
  形态）；任务行本身无框不受影响；专注计时圆环是进度环非容器，不受管辖。

**红线自查**：QingdanSwipeRow、底栏观察器、拖动会话、顶栏高度口径
（v0.5.2/v0.5.3）、采样层均未动；热区未缩（点阵/像素字只换绘制，布局
盒不变）；清单代码未引入 material3 组件（点阵组件在 nexioui 内，其
fallback 用的是 nexioui 既有 material3 Text 依赖，与顶栏同源）。
**未真机测试**——验收点：课表线框观感（网格贯通/今天列强线/课程块色条）、
点阵大标题可辨认度与第N周数字、清单长名标题的缩放/退回、专注计时像素
数字逐秒跳动稳定性、四档圆角切换即时生效（尤其底栏与回到今天钮形状）。

## v0.5.5（2026-12-01，极简修复与补完批：性能 + 导航圆角 + 节次时间缩放 + 弹层描边 + 线图标 + 二级菜单/弹出面极简 + 圆角管辖修正）

versionCode 41 / versionName 0.5.5。产物 qingdan-nexio-step1-0.5.5.apk
（7,587,718 B，sha256 412a429cd1dce06c35519029acf841df021df67342a5de0bdf1e1c3580e50ad4，
证书 7b69bf55… 与历版一致，包名/数据库未动、无数据迁移；新设置走
app_preferences 与 AppearanceConfig JSON 快照加键）。用户真机反馈 v0.5.4
共八件，全部仅极简分支/新设置生效，玻璃逐像素不变。**未真机测试。**

- **一、性能（极简进页掉帧，尤其「我的」）**。根因证据链：①宿主
  AppNavHost.PageLayer 进页转场用 Modifier.layout 平移 600ms、无图层，
  非图层子树逐帧重录绘制；玻璃路径下 DocumentPageScaffold 的内容包在
  layerBackdrop 录制层里（mustRecord 只在顶栏 heightOffset 变化时重录，
  转场期间静止 = 每帧只贴图），极简因材质锁 NONE 走 isNoneTier 的裸
  fillMaxSize 分支、**没有录制层**，整页逐帧重绘。②重绘树里最贵的是
  0.5.4 新增的 DotMatrixText（Canvas 逐点 drawCircle 上百个抗锯齿圆，
  格阵虽有全局缓存但绘制不缓存）与 PixelText（每字约 15 个方格、节次列
  整页数十串）；「我的」页大标题正是点阵字且进页顶栏展开动画最长。
  修法：(a) nexioui dotmatrix 新增 expect/actual 离屏渲染
  renderDotMatrixBitmap/renderPixelBitmap（Android 用原生 Canvas 画进
  Bitmap、Skiko 用 Surface），common 层按 (文本, 量化格尺寸, 颜色,
  粗体) 缓存（LinkedHashMap 上限 64、FIFO 淘汰）——**格尺寸量化到
  0.5px 阶梯**是关键：顶栏折叠动画字号是连续值，不量化缓存逐帧击穿；
  绘制时 drawImage 按精确尺寸缩放贴图（≤0.5px 缩放差不可见），渲染
  失败回落逐点绘制。(b) DocumentPageScaffold 内容 Box 在极简分支加
  视觉中性的 Modifier.graphicsLayer() 录制层（严格按
  LocalNexioMinimalStyle 门控，玻璃含其无材质档均不动），转场只搬运
  图层。修后进「我的」/顶栏折叠路径上不再有逐帧栅格化与大块 Canvas
  循环：点阵/像素字每帧 = 一次贴图，与玻璃 Text 字形图集同量级。
- **二、导航栏圆角独立设置**。AppStyleSettings 新增档位键
  `minimal_nav_corner`（app_preferences，load 一并载入），六档：跟随
  线框圆角（默认 NAV_FOLLOW，升级零变化）/ 直角 / 微圆 / 圆润 / 大圆 /
  全圆 NAV_CAPSULE。Theme 下发 LocalNexioMinimalNavCorner（nexioui
  StylePackLocals 新增，缺省 4dp）：跟随档解析为与线框圆角同值、全圆
  档下发哨兵 NexioNavCornerCapsule = (-1).dp。管辖只有底栏：nexioui
  BottomBar 的 capsuleShape（胶囊容器 + 「我的」圆钮的形状与描边）+
  两处容器高亮裁剪 + 页签格裁剪、CapsuleSliderPill 选中药丸裁剪改读
  导航令牌；卡片/弹层/回到今天钮/长按菜单簇仍归线框圆角。设置行在
  偏好设置「线框圆角」行正下方（OverlayDropdownMenu 同款、非极简置灰
  +「仅极简风格下生效」）。平板 rail 不在管辖内（其形状体系独立）。
- **三、节次时间缩放（用户纠正：不要三档，做滑杆进「自定义」面板）**。
  存储跟随面板既有体系：AppearanceStyle/AppearanceConfig 新增
  `sectionTimeScale`（JSON 键 = 字段名，codec 三处同步登记，老数据缺
  键 = 1f；旧 1.5.2 迁移专用 CombinationStyle 不动）。全链路镜像
  cardTextScale 打通：codec → AppearanceStore get/save →
  ScheduleCombination + fromCombination → CourseScheduleAppState 两处
  → OverlayLayers 落盘 copy → MainScheduleScreen WeekPageConfig →
  SectionColumn。面板里在「卡片文字缩放比例」正下方加同款 SliderItem
  「节次时间缩放」（SchedStr.sectionTimeScale），同区间 80%~150%
  （CardTextScaleRange）、整数百分比量化、草稿归一化同步钳制。管辖：
  节次列每节起止时刻（极简 PixelText 与玻璃 Text 都吃 10sp × scale），
  节次号不吃；特殊时间带时刻同列同类、一并吃。**重叠核查结论**：不是
  盒间重叠——SectionItem 是 Column 直叠，PixelText 行高恰等于字号且
  5×7 字模数字笔画占满首尾行，两行间距 0px、观感粘连（玻璃 Text 有
  行高内边距故不显）。修法：极简分支两行时刻之间补 2dp Spacer（特殊
  时间带同修）；150% 上限总高 = 节次号 15 + 时刻 15 + 行距 2 + 时刻
  15 = 47dp < 默认节槽 54dp，不溢出相邻节次（上限取与卡片文字缩放
  相同的 150% 即此版式预算）。玻璃行距未动。
- **四、底部弹层补左右描边**。收口在 nexioui BlurBottomSheet 极简分支
  既有 drawWithContent：顶线之外补左右各 1dp 强线（outline 色）全高，
  成「⊓」形；底边贴屏不画。侧线画在卡片 Box 实际左右沿（该 Box 已按
  sheetMaxWidth/安全区定位），不满宽弹层跟随卡片边缘。全部走该容器的
  弹层（任务编辑/日期/各选择面板等）统一受益；平板弹层（已有全框）与
  玻璃分支不动。
- **五、极简线图标集**。nexioui 新增 `icon/MinimalIcons`（与 NexioIcons
  并列）：定版语言 = 24 视口、统一 1.8 线宽、Square 端点 + Round 转角、
  无填充（唯一例外：语义实心小点——更多竖点/今日点/雪点）、路径以黑
  著录、颜色由调用点 tint（currentColor）决定、选中态不换造型（靠宿主
  既有指示机制）。已覆盖：底栏 今日（日历+今日点）/清单（方点列表）/
  课表（网格日历）/我的（人像）/排班（同课表）；课表顶栏 切换课表
  （双向箭头）/跳周（双三角）/外观（滑杆）；⋮ 菜单触发（竖三点）与菜单
  项（跳周/课程管理→导出托盘/外观）；清单顶栏 视图切换/新建（十字）/
  全部清单返回（折线箭头）；编辑弹层 关闭/确认/麦克风/关联课程（课表
  网格）/子任务切换；滑动露钮五件（完成勾/置顶/取消置顶/改日期/移动
  到清单/删除垃圾桶，白描边绘于既有 ink 圆上）；任务行置顶小标记；
  天气全套线版（ui-shared MinimalWeatherIcons：晴/月/多云昼夜/阴/雨
  2·3·4 滴/雪 2·3·4 点/雷/雾/霾/沙尘/雨夹雪/冰雹冻雨，与 weatherIconRes
  同一关键词级联同顺序，课表天气条 + 今日卡三处消费点切换）。未覆盖：
  优先级标记（已是 QdPriorityShape 形态编码——实心/空心/虚线方，非图标
  范畴，豁免）；编辑弹层日期行圆圈标记（自绘圆环 composable、本就是
  线框语言，非图标字体）；设置系列表行（QingdanListSettings/偏好行经
  查无图标，纯文字+开关，不适用）；ShortcutMenu 条目图标（由课程卡等
  调用点传入，本版只收口其面板本体，条目图标未逐个换）；平板 rail
  图标（与底栏同源但属平板独立形态，未在本批范围）。
- **六、长按二级菜单极简化**。QingdanTabMenu 三处收口：QingdanGlassCapsule
  加极简分支（实色 surface + 1dp outline 描边 + 线框圆角令牌形状，不走
  drawBackdrop；首次提示气泡共用同容器一并受益）；簇底衬极简改实色
  surface + 描边 + 令牌圆角（玻璃的 surface@0.45 口径不动）；chip 高亮
  极简改反色块（onSurface 底 + surface 字、注记 70% surface）+ 令牌圆角
  （玻璃的 primary@25% + 胶囊不动）。**令牌判定**：用线框圆角令牌而非
  导航栏令牌——簇是浮层面板（弹层家族），导航令牌只管底栏本体。弹入
  spring、滑选、回声去重、单击开关、投入判定等行为逻辑零改动。
- **七、课程卡片圆角回归面板值（v0.5.4 管辖越界修正）**。0.5.4 把课程
  块圆角收进全局线框圆角令牌、盖掉了「自定义」面板的 cardCornerRadius
  （出厂 10dp），本版修正：CourseCard 的 cornerRadius 改回与风格无关的
  面板值路径（平板 ×1.3 保留），卡内标记/时刻小片三处圆角回归固定
  4dp（0.5.4 之前口径），minimalCornerRadius 参数与令牌 import 一并
  摘除。**修正后的令牌管辖清单**：线框圆角令牌管辖 nexioui Card、
  BlurBottomSheet/平板弹层、弹层家族（见第八件）、QingdanTabMenu 簇、
  BackToNowFloatingButton、CrossWeekDropHint、今日时间轴卡、清单编辑
  面板 chips 等清单侧线框件；底栏改归导航栏圆角令牌（二）；**不再
  管辖课程块与其卡内小片**。边界：TodayTimelineCard 保留令牌——它从
  未被面板滑杆管辖（玻璃走 BlurCard 缺省），其线框形是 0.5.4 随令牌
  新建的，摘除等于回退该形态；如用户要求再摘。
- **八、弹出面极简收口（共享组件层）**。盘点后四个共享实现全部加极简
  分支（实色 surface + 1dp 强线 + 线框圆角令牌 + 去阴影/去玻璃装饰，
  弹出/消失动画保留）：(1) nexioui DropdownPopupLayout（ListPopupLayout
  的 DropdownPopupPanel/材质层）——覆盖全部 OverlayDropdownMenu（设置
  下拉含本版新增两行）与 OverlayPopup；极简下底色换 MaterialTheme
  surface、圆角 25dp→令牌、材质层加 border、外投射阴影关闭。(2)
  nexioui OverlayDialog（DialogContentLayout）——圆角 42dp→令牌、底色
  实色 surface、加描边。(3) ui.basic LiquidGlassDropdownMenu——课表/
  今日页右上角 ⋮ 菜单本体（用户点名）：containerColor 极简固定实色
  surface、panelShape 换令牌圆角、drawBehind 阴影关闭、材质层加描边
  跟随形变轮廓、菜单项高亮裁剪 17dp→令牌；形变/滑选/预测返回不动。
  (4) ui.basic ShortcutMenu（课程卡长按快捷菜单）——同口径四改（底色/
  形状/内容裁剪/条目高亮形状 + 去阴影 + 描边）。另 QingdanTabMenu 见
  第六件、底部弹层见第四件。未收口：无（全应用弹出面已盘点完毕；
  ShortcutMenu 的条目图标属第五件未覆盖项，见上）。

**红线自查**：手势状态机（QingdanSwipeRow 状态机本体、底栏观察器、拖动
会话、courseCardGesture）未动（SwipeRow 只换极简分支内的图标 when 映射）；
顶栏高度口径（v0.5.2/v0.5.3）未动；采样层未动（DocumentPageScaffold 的
graphicsLayer 只加在极简分支、玻璃采样路径原样）；热区未缩（图标只换
绘制内容、布局盒不变）；清单代码未引入 material3 组件；课表手势/翻周
未动；玻璃风格所有分支均走原路径。
**构建注记**：中途一次运行时重启打断 debug 构建（/tmp 日志丢失、增量
状态完好，重跑即续）；编译错共三轮已清（path 的 block 命名参数、Dp
import、FloatArray/vararg、关于文案替换残段）。
**未真机测试**——建议验收点：极简进「我的」/设置子页是否顺滑、顶栏折叠
时点阵标题无闪烁；导航栏圆角六档（尤其全圆恢复胶囊、跟随档与线框圆角
联动）；节次时间缩放 80%/150% 两端与两行时刻间距；编辑弹层左右白边；
线图标逐个辨认（底栏四枚、天气雨雪强度、滑动露钮）；长按菜单簇描边与
反色高亮；课程卡片圆角滑杆在极简下恢复生效；⋮ 菜单/设置下拉/长按快捷
菜单/居中弹窗的极简描边与无阴影。

## v0.5.6（2026-12-01，改名「有事」+ fufu 头像图标 + 平板清单二级导航向右展开 + 编辑页常驻底栏 + 二级菜单「废一次」根因修复）

versionCode 42 / versionName 0.5.6，无数据迁移，证书 7b69bf55… 不变。
产物 qingdan-nexio-step1-0.5.6.apk，7,463,790 B，sha256 3073463c…fc985。
aapt2 复验：包名 com.yier.qingdan.nexio、application-label「有事」、
launchable-activity = 原版 MainActivity。

**一、改名「亦尔清单」→「有事」**（用户拍板：应用已含课表/专注/习惯）。
改：strings.xml app_name；「我的」页副标题与关于文案（同步 0.5.6）；
QingdanQuickAdd 常驻通知标题；QS 磁贴 contentDescription；提醒通知渠道
描述；QingdanShare 分享图品牌字。保留不动：小部件 label「清单」/
「今日聚合」（功能名）、「我的」页头用户名「亦尔」、全部 qingdan 代码
标识/包名/数据库/内部 key。交付前全仓 grep「亦尔清单」仅剩关于文案里
「品牌名由『亦尔清单』改为『有事』」的历史表述一处（有意保留）。

**二、启动器图标换 fufu 头像**：源图 avatars/avatar-1795676305719698882
-0.webp（1600²），头部裁切框 (191,350,1441,1600)。legacy ic_qingdan 五档
= 裁切满幅；adaptive 前景 ic_qingdan_fg 五档 = 裁切缩到 62% 居中、背景
色 ic_qingdan_bg 改 #FDFDFD（采样纸白）。Manifest 核查：LAUNCHER 入口
仅原版 MainActivity 一个（自带 ic_qingdan/round）；本版顺带把
application 级 icon/roundIcon 由 nexio_schedule 一并统一到 ic_qingdan
（设置页等系统表面不再露原版图标；ImportAlias 无自有图标、随之统一）。
遮罩模拟（圆/方圆/圆角/水滴）脸部完整。预览：icon-options/
fufu-icon-preview-192.png、fufu-icon-mask-sheet.png。旧 A2 图标源图保留
在 icon-options/ 不再引用。

**三、平板清单二级导航改向右展开（flyout）**：新文件 ui-shared
QingdanRailFlyout.kt（QingdanRailFlyoutPanel）；LiquidNavigationRail
撤掉 rail 内二级条目（rail 回到恒定 6 主项）。触发与 v0.3.3 同语义：
非排班 && 当前页=清单 && rail 展开态 && 非 topBarMode && 条目非空。
点选即收起（桌面 flyout 惯例，flyoutDismissed 闩锁；触发条件转假自动
复位）；已在清单页时再点 rail 清单项可重开。面板贴 rail 右沿 +10dp，
宽 min(264dp, 剩余−22dp)，纵向占可用高、内滚；不推挤宿主内容（浮层
覆盖）。条目数据同 QingdanMenuBridge（智能视图组含收集箱/全部任务/
今日/明日/最近七天 + 全部清单 + 管理清单），选中高亮口径同 rail 行
（极简=反色块、玻璃=primary 14% 洗色）；表面：玻璃走 QingdanGlassCapsule
配方、极简走实色+1dp 描边+线框圆角令牌。**计数结论：能带**——
QingdanRailEntry.openCount 本就由桥填充（只是旧 rail 行没有计数槽），
flyout 自绘行直接显示未完成计数（管理清单行除外）。

**四、任务编辑页底部按钮排改常驻底栏**（TaskEditSheet 内部排布，
容器高度/IME 口径零改动）。现状核查：工具栏行结构上已在滚动区之外
（根 Column 固定行），真病灶是几何——手机容器 BlurBottomSheet 在键盘
收起时把整卡下移「状态栏高+5dp」让底角溢出屏幕，工具栏贴内容列底边
正落进溢出区（浮窗态看不见）；键盘弹起时容器撤下移+根层 imePadding
抬卡，但内容列固定高 0.68×窗口高与卡片 IME 上限高（窗口−键盘）打架，
工具栏被裁一半。改法：①工具栏上方补 DividerLine（玻璃既有 0.5dp 淡
线/极简 1dp 弱线，与本页其他分隔同款）；②底部让位 footerBottomInset：
手机分支 = 键盘收起时「状态栏高+5dp」（与容器下移量同值、同切换条件
imeBottom>0 时归零——此时卡底已贴键盘顶边，底栏正落键盘上沿），不另
起口径；③平板容器 BlurBottomSheetTablet 无下移、无任何 IME 处理——
底栏不做让位，改由编辑内容列在平板分支独吃一份 imePadding（不与任
何既有处理叠加），键盘弹起时底栏随列内抬升。显隐与键盘/焦点/滚动
状态完全脱钩：打开弹层即在、键盘收起也在。按钮集合/文案/行为/各自
出现条件不变（存为模板·放弃恢复仍以 isEdit 为界、专注仍以
onStartFocus!=null 为界、分享恒在——均为「与编辑状态无关」的条件，
予以保留并在此区分说明）；滚动列尾 8dp 是原有内容收尾留白，非按钮
摘走后的空白尾巴。

**五、底栏二级菜单「消一次、废一次」根因修复**（用户真机报：长按呼
出后点空白/按返回关闭，下一次长按必废、第三次恢复）。根因不在开关
状态：三条关闭路径（点选/scrim/返回）调的是同一个 closeQingdanMenu，
suppress 与 400ms 回声去重经核查均与此症无关（suppress 在观察器每次
按下时先清、且不参与长按判定）。真凶是长按观察器（QingdanTabMenu.kt
qingdanTabMenuGesture）收尾的「排空其余手指」循环无条件盲等下一记
「无按压事件」：单指长按的松手事件已被上方跟踪循环消费，排空只能靠
下一次按压的事件喂满才退出——下一次按压全程被困在排空里、长按判定
根本没跑；第三次按压才重新被观察。点选关闭后用户多半顺手点按底栏
先把排空喂满，故不显症；点空白/返回关闭后直接重试必中（v0.5.0
「长按不是每次都能触发」投诉的残留根源之一）。修法：跟踪循环记录
退出帧 event.changes 是否还有按压（anyPressedAtExit），仅多指确有
余指未抬时才进排空，单指会话直接跳过；判定窗口/touchSlop/超时/
suppress/回声去重口径一律不动。单击打开模式（tapOpen）核查：开菜单
走 handleQingdanTabClick、不经观察器，无同病（其按压观察器视角同样
会被旧排空吞掉，但不影响点开；本修复一并消除）。顺带发现：
QingdanBarGesture.kt 上滑观察器有同款盲等排空（症状将是上滑手势偶
发废一次），本版按任务书范围未动，留待后续。

**红线自查**：手势状态机本体未动（QingdanSwipeRow 状态机、拖动会话、
courseCardGesture 零改动；长按观察器只改收尾排空的进入条件，判定窗
口与 v0.5.0 修复二的 settle/suppress 逻辑原样；底栏观察器的回声去重
未动）；顶栏高度口径（v0.5.2/v0.5.3）未动；采样层/录制层未动（平板
玻璃进清单闪退仍等用户 dropbox 日志，本版未凭猜改动）；热区未缩；
清单侧未引入 material3 组件；包名/数据库/签名不变；无数据迁移。
**构建注记**：五件分两轮 release（首轮四件、中途追加第四/五件后全量
重跑），最终包为第二轮产物，aapt2/apksigner 复验如上。
**未真机测试**——建议验收点：平板两风格下 flyout 的展开/滚动/点选
收起/再点重开/计数显示，手机端 rail 无变化；编辑页底栏在浮窗/展开/
键盘起落四态常驻可见、键盘弹起时贴键盘上沿（手机+平板各验一遍）；
二级菜单以点空白、返回、点选、按住滑选四种方式关闭后，下一次长按
必定呼出（连做三轮）；桌面图标与设置页图标均为 fufu 头像、应用名
「有事」；覆盖安装后数据原样。
## v0.5.7（2026-12-01，备注 Markdown 增强 + 编辑页综合工具栏瘦身 + 上滑观察器排空同款修复 + 手账本图标）

versionCode 43 / versionName 0.5.7，无数据迁移（引用只需附件 id、备注
仍是纯文本列，schema 保持 v12），证书 7b69bf55… 不变。
产物 qingdan-nexio-step1-0.5.7.apk， B，sha256 。
aapt2 复验：包名 com.yier.qingdan.nexio、application-label「有事」、
launchable-activity = 原版 MainActivity。施工依据：
research_notes/qingdan-markdown-v057-spec.md（不接第三方 Markdown 库，
扩展既有手写解析器）+ research_notes/qingdan-editor-toolbar-design.md
（综合一木/滴答的编辑页定稿，施工中两度修订并入）。

**一、备注状态迁 TextFieldValue（QingdanNoteEditing.kt 新文件 + TaskEditSheet）**：
备注由 String 升级 TextFieldValue（拿到选区/光标），接 onTextLayout 存
TextLayoutResult + onGloballyPositioned 存坐标（工具栏变换与拖拽定点的
地基）。存盘口径不变：buildCurrentTask 仍写 noteField.text.trim() 的
纯文本，打开旧任务→不改动→保存，备注文本逐字不变（构造上无损：
TextFieldValue 只是编辑期载体，落库路径与旧版同一行代码）。工具栏
变换全是纯函数（qdWrap/qdInsertLink/qdToggleLines/qdCycleHeading/
qdWrapCodeBlock/qdInsertTable/qdInsertDivider/qdInsertAttachmentRef）。

**二、语法补全与渲染（QingdanMarkdown.kt 重写）**：新增块级围栏代码块
（等宽、横向滚动、内容原样）、表格（表头行 + 对齐分隔行判定、单元格
竖线分隔、横向滚动）、附件引用行（在全部块规则之前判定）；标题扩到
6 级（19/17/15/14/13.5/13sp）；连续引用合并一块（左竖线）；列表缩进
3 级（每 2 空格一级、上限 2）。行内顺序：行内代码 → 行内附件标记 →
加粗 → 删除线（变体色）→ 高亮（玻璃 primary 35% / 极简墨底）→ 斜体 →
<u>下划线</u> → Markdown 链接 → 裸 URL。链接改可点（v0.4.4 遗留关闭）：
LinkAnnotation.Url + TextLinkStyles，仅 http/https/mailto 放行点击，
其余协议只着色不挂链接；裸 URL 自动链接并做尾部标点/括号配平裁剪。
qdStripMarkdown 同步扩展（围栏内容保留、附件行→[附件：名]、表格行以
双空格拼、剥 ~~/==/<u>），分享图等纯文本出口不漏符号。

**三、附件内嵌正文**：引用语法 ![显示名](qdatt:<附件id>) 独占一行。
预览按 id 在任务附件表分发：图片全宽内嵌（采样解码、点击全屏预览）、
音频出可 seek 播放条、其余出文件卡（点击系统打开）；查无此 id 降级
「附件不可用」占位、原文不改。附件区原私有 MediaPlayer 抽成共享
QdAudioPlayer（QingdanAudioPlayer.kt 新文件），附件行与内嵌播放条共用
同一实例、互斥同步（playingId/进度同源）；弹层关闭 release。备份往返
不回退：QingdanBackup.kt 未动，导入按原 id 回插附件（其:330 既有行为），
备注文本原样携带引用，导入后引用仍有效（代码级核实，未真机验）。

**四、插入通道**：点按插入——附件面板行「插入正文」钮，插到光标处、
自动独占一行、插后光标落引用行末；预览态点插入先切编辑态再插。附件
行副行在备注已含该 qdatt:<id> 时追加「· 已插入正文」。拖拽插入
（QingdanNoteDrag.kt 新文件，自研窗口内拖拽）：附件行长按起拖
（detectDragGesturesAfterLongPress，与行内既有长按菜单共存核查：行
点击有 250ms 拖拽结束守卫防误触）、浮层 chip 跟手、拖中锁滚动 +
备注区 48dp 边缘带自动滚动、备注框热点高亮（1.5dp 描边）、松手以
TextLayoutResult.getOffsetForPosition 定点后吸附行末插入；拖出备注区
松手 = 不插入。修订后拖拽源为附件面板内的行（见五），机制不变。

**五、编辑页瘦身 + 综合工具栏（设计稿定稿，两度修订并入）**：正文
滚动区只剩标题行（+麦克风）与备注区，固定区只留顶部属性行 + 日期行。
撤出正文共 7 块：备注头行（整行删，编辑/预览切换移入工具栏）、关联
课程行、子任务隶属行、子任务列表区、持续提醒行、附件区、检查事项区。
停靠区（滚动列之下、常驻底栏之上，键盘弹起整卡上抬时落在键盘上方）：
①统一工具栏——左固定段不滚动：曲别针（角标 = 附件数）→ 检查事项
（角标 = 未完成数，全完成回落总数）→ 子任务（新钮，角标 = 子任务数；
无子任务且本任务非子级时整钮隐藏）→ 课程（新钮，已关联亮课程色点 +
选中态，直开既有课程关联面板；无课程数据时隐藏）；右段可横滚 =
Markdown 格式钮组 15 枚文字 chip（原规格 16 钮的「附件」并入曲别针，
余 15 钮行为不变）；最右固定编辑/预览切换。②三面板在工具栏上方互斥
展开（非模态、与备注同屏）：附件（≤300dp，TaskAttachmentsSection 整
体搬入：四添加入口 + 列表的预览/播放/删除/插入正文/拖拽都在面板内）、
检查事项（≤260dp，原正文区块整段搬入，增删改不变）、子任务
（≤260dp，隶属行 + 子任务列表整段搬入，点子任务先存后跳的既有逻辑
不变）。曲别针/子任务图标是图标集没有的，本地按线语言画了描边矢量
（QdPaperclipIcon / QdSubtaskIcon，24 视口、线宽 1.8），两风格共用。
v0.5.6 常驻底栏只剩存为模板/放弃/分享/专注（原检查事项开关移出），
常驻与底部让位口径未动。原 QdAttachPickSheet 随点按通道改道面板后
退休删除。

**六、持续提醒搬家（正文行 → 日期面板）**：正文整行删除，改入
QingdanDateSheet「日期」页签的提醒展开区最底部（预设 chips/已选
列表/自定义分钟行之后，发丝线分隔）：开关行「持续提醒／到期后每
10 分钟重复，直到完成或忽略（最长 24 小时）」，整行可点切换、胶囊
与原行同款（开 = primary「已开」）；未选日期置灰 + 副文案换「先选择
日期后可用」、不可点。数据经 QdDateSelection 新增末位可空字段
persistentReminder 传递（默认 null，旧调用点零改动）：面板侧
selPersistent + persistentTouched 与多提醒同款 touched 纪律——没碰过
开关确认时原样回传 initial，批量改日期（initial = null）不会误翻
各任务的持续开关；TaskEditSheet 确认回调?.let 才写本地状态；
QingdanData.applyDateSelection / batchSetSchedule 均以
selection.persistentReminder!= null 为闸、经既有
setTaskPersistentReminder 查询写回。清除同步：编辑页日期行「清除」与
日期面板「清除」都连带关掉它（面板侧 touched 置真保证写回）。编辑页
留痕仅一处：日期行摘要在提醒摘要之后追加「· 持续提醒」。

**七、上滑观察器排空同款修复（QingdanBarGesture.kt）**：按 v0.5.6 第
五件同款修法——跟踪循环记录退出帧是否还有按压（anyPressedAtExit），
仅多指确有余指未抬时才进排空循环，单指会话跳过；判定窗口/阈值/
suppress 口径一律不动。

**八、启动器图标换「手账本」**（用户选定 D 案）：源图 icon-options/
media-generation-youshi-icon-d-planner-0-…webp（1600²，fufu 趴在打开的
手账上：左页课表格、右页清单勾选）。内容 bbox x 26..1561 / y 285..1580，
方形裁切取全幅（人物+手账整体入框、不只裁头部）。legacy ic_qingdan
五档 = 全幅；adaptive 前景 ic_qingdan_fg 五档 = 作品缩到 62% 居中、
背景 ic_qingdan_bg 沿用 #FDFDFD 纸白（与源图白底同口径，v0.5.6 工艺）；
adaptive XML 与 application 级图标引用不变、与 launcher 一致。遮罩
模拟（圆/方圆/圆角/水滴）人物与手账均未被裁断。预览：icon-options/
planner-icon-preview-192.png、planner-icon-mask-sheet.png。

**红线自查**：手势状态机本体未动（QingdanSwipeRow/拖动会话/
courseCardGesture 零改动；底栏观察器仅 QingdanBarGesture 按第七项
点名改排空进入条件，判定窗口/阈值不动；QingdanTabMenu 未再动）；
顶栏高度口径（v0.5.2/v0.5.3）未动；采样层/录制层未动；热区未缩
（工具栏钮 32dp 与原 chip 同高、面板行沿用原行热区）；清单侧未引入
material3 组件；未接任何第三方 Markdown 库；包名/数据库/签名不变；
无数据迁移。
**未真机测试**——建议验收点：存量旧任务备注打开→不改→保存文本不变；
打开含附件/检查事项/子任务/已关联课程的旧任务，四钮角标/色点正确、
各一次点按打开对应面板/关联页，子任务面板里点子任务能先存后跳；
正文只剩标题+备注两块、七块撤出无残影；工具栏左段四钮不随右段横滚
滑动、键盘弹起时工具栏贴键盘上方、预览态格式钮组为空但切换钮仍在
最右；格式钮 15 枚逐个验有选区/无选区两态；新语法（删除线/高亮/
下划线/代码块/表格/6 级标题/引用合并/列表缩进）玻璃与极简两风格
预览；链接点击（含 file:// 只着色不跳转、裸 URL）；点按插入三类
附件各一次、光标落点正确；内嵌图片点击全屏、内嵌音频可 seek 且与
附件面板行播放互斥；删掉被引用附件后预览降级占位；备份导出→导入
后引用仍可渲染；附件面板内拖拽插入（含边缘自动滚动、拖出松手不
插入、短点附件行仍是原行为）；持续提醒——日期面板提醒展开区底部
开关可开可关、未选日期置灰、编辑页日期行出现「· 持续提醒」、日期
行清除与面板清除都连带关掉、批量改日期不碰提醒区时各任务持续开关
不变；分享文本出现 [附件：名] 而非原始语法；桌面图标为手账本新图。
**构建注记**：三轮 debug（规格主体 / 收纳修订 / 设计稿定稿）均
BUILD SUCCESSFUL 后才跑 release；release 首跑被运行时重启打断于
R8 中段（无产物），增量重跑 17m11s 成功，最终包为重跑产物，
aapt2/apksigner 复验如上，dex 冒烟核查新代码标记（qdatt: /
QdAudioPlayer / QdPaperclip / QdSubtask / 中文文案串）均在包内。

---

## v0.6.0（versionCode 44）— 全量备份 + 编辑页五项（原 0.5.8 范围，从未发布）+ 教务地基与成绩查询 + 课节截止默认

构建环境备注（定版）：本版冷全量编译曾长期卡死，根因不在内存而在
`TaskEditSheet.kt` 的 DFA（数据流分析）病理：编辑页声明区有 32 处
`remember(task?.id, session)`，同一作用域内反复对 `task` 做 safe-call
作 remember 键，FIR 的 LogicSystem 含义图随语句数超线性膨胀，编译线
程在 `FirDataFlowAnalyzer.exitSafeCall → LogicSystem.addImplication`
处实质停滞（历代版本靠增量编译从未冷解析此文件，故未暴露；二分实
验室定位：截断至声明区 415 行可过、441 行卡死，键提升后全过）。
修复（行为等价）：声明区前提升 `val taskId = task?.id`，32 处键统一
改 `remember(taskId, session)`（remember 键按 equals 比较，恒等）。
冷编译随之恢复正常：实验室直编全集 121 源 ~3.5 分钟过，Gradle
`:androidApp:compileReleaseKotlin` 3m24s 过。构建配方 = 标准配方
（JDK 21）+ `gradle.properties` 增 `kotlin.daemon.jvmargs=-Xmx4096m
-XX:-UseGCOverheadLimit`（已留在工程里）+ 两步走（先 compileReleaseKotlin
再 assembleRelease，避内存峰叠加）；release 全程 13m11s BUILD SUCCESSFUL。
冷编译顺带揪出 5 处增量编译掩盖的存量/新增错误，一并修复：①
QingdanRoutes 习惯/模板路由缺失的 `repo.habits/countdowns/templates`
收集行（旧清理误删，按原意补回）；② TaskEditSheet 撤销/重做图标的
矢量 PathBuilder 方法名随 Compose 版本改为 `quadTo`；③
QdSessionDueSettings 的 `setMode()` 与属性 setter JVM 签名冲突，改名
`applyMode`；④ QingdanSessionDue 把 `dateForTeachingWeekDay` 的
kotlinx.datetime.LocalDate 显式转 java.time.LocalDate；⑤
QingdanBackupV2 一处 `emptyList()` 显式标 `emptyList<String>()`；
⑥ EduPages 路由函数补 @Composable 并改用 AppRouter 的
popBack()/navigate()，字段下划线色改用色板既有 `dividerLine`。

### A. 备份线（规格 research_notes/qingdan-backend-backup-v058-spec.md）
- 新增 `QingdanBackupV2.kt`：统一全量备份 zip v2——`manifest.json`（导入
  预览只读它）+ pretty `backup.json`（2 空格缩进；每个 epoch 时间字段旁
  双写人话日期如 `dueDateText`，恢复只读数字）+ `备份说明.md`（任务按清单
  分组带勾选与备注全文、课表按星期铺开）+ `attachments/` 原文件；
  文件名 `youshi-backup-yyyyMMdd-HHmm.zip`。
- 范围：清单 qd_* 全量 + 课表（复用原版 `BackupTransfer` 序列化/解析闸门）
  + 设置**白名单**（`app_preferences`/`app_theme_prefs`/`holiday_settings`
  及分课表 `holiday_settings_<hex>`）；`webdav_config`、教务相关凭据永不
  进包（白名单制，非黑名单）。恢复侧同样过白名单闸。
- 导入：先 inspect 预览 → 校验全过（信封 + 课表段过原版解析闸 + 附件完整性
  与 zip-slip 路径检查，附件先落 `attachments.tmp`）→ **强制给当前数据拍
  快照**（留 3 份，恢复快照本身时跳过）→ 课表 → 清单 → 附件改名换入 →
  设置 → `reloadAfterRestore`（设置单例重载 + 提醒全量重排）。v1 旧包仍可
  导入（导入前同样强制快照，预览标注不含课表/设置）。
- 新增 `QingdanDataPage.kt`「数据管理」页（路由 `qingdan_data`，设置首页与
  「我的」各一个入口）：数据概览 / 导出（另存为 + 系统分享）/ 导入预览 /
  自动备份（默认关；SAF 选目录后开启；启动时距上次 ≥24h 触发；留最近 7 份
  轮转；手动导出不参与轮转）/ 快照列表与回滚 / 存储清理（缓存、孤儿附件、
  清空垃圾桶两段确认）。`AndroidBackupFileController` 增
  `isTreeAuthorized`/`saveBackupZip`/`listBackupZips`/`deleteBackupZip`；
  `MainActivity` 启动调用 `checkAutoBackupOnStartup`。
- 无 schema 迁移（仅给 Qingdan.sq 加附件聚合查询）。

### B. 编辑线五项（TaskEditSheet / QingdanNoteEditing / QingdanSheet / nexioui BlurBottomSheet）
1. 格式收进「A̲」钮：默认工具栏只剩功能段 + A̲；点开整行切换为 15 枚格式
   chip 的格式态，再点返回；格式逻辑不变，格式态仅编辑态出现。
2. 编辑/预览切换撤出工具栏 → 备注区右上角 22dp 紧凑小钮，两态可达，
   首行文字让位不重叠。
3. 键盘掉帧根因修复：IME 动画期 `onGloballyPositioned` 逐帧回调把坐标写进
   Compose 快照状态（mutableStateOf），每次写都使读该状态的重组失效、整页
   逐帧重排。修法：四个坐标持有者（noteLayout/noteCoords/sheetRoot/
   scrollCoords）改普通引用持有类 `QdRef`（只在手势/拖拽回调里读，不参与
   组合）；本版另把附件行 `rowCoords` 同样改 QdRef（同类隐患收口）。
4. 撤销/重做：`QdNoteHistory`（备注 TextFieldValue 历史，打字/格式/插入
   引用统一走 `applyNoteEdit` 入栈，上限 50），A̲ 后两钮、无历史置灰；
   成对符号格式钮改切换语义（`qdToggleWrap`：已包裹再点剥掉——加粗/斜体/
   删除线/高亮/下划线/行内代码六种）。
5. 浮窗⇄整页双态 + 滴答式头部：nexioui `BlurBottomSheet` 增 opt-in
   `expandedControl`（默认 null，其他弹层零影响）；空白处手势
   `qdDualStateGesture`（Initial 侧只观察不消费，44dp 阈值、纵向主导 1.5×、
   退出帧手指排空纪律），命中三区：头部固定列、工具栏行、内容下方空区
   （仅滚到顶时收）。头部取消 ✕/✓：左=清单选择（整页态最左加 ←），右=
   优先级小旗 + ···；原顶部属性行撤销，标签进工具栏功能段首位；··· 滴答式
   面板：大钮排（置顶/分享/放弃/删除——软删 + 4 秒撤销）+ 列表（添加子
   任务/关联课程/开始专注/存为模板/保存并新建/创建副本）；v0.5.6 常驻底栏
   撤销。所有退出路径（←/系统返回/scrim）= 保存并关闭；新建空标题静默
   不创建；显式丢弃只剩「放弃任务」。工具栏功能段最终顺序：标签→曲别针
   →检查事项→子任务→课程→A̲→撤销→重做。

### C. 教务地基 + 成绩查询（规格 linyi-qiangzhi-integration-spec.md + 抓包定版）
- 新增 `EduCredentials.kt`：学号/正方密码/WebVPN 密码以 Android Keystore
  AES-GCM 加密存**独立** SharedPreferences（`edu_secure_credentials`，
  不复用 edu_import_prefs）；自动登录开关；清除凭据连带销毁密钥别名。
  备份只读 pref 表白名单命名空间 + qd 段 + 课表段 + 附件目录，本存储与
  成绩缓存文件（filesDir/edu_grades_cache.json）天然不在包内；凭据不打日志。
- 新增 `EduSession.kt`：OkHttp 与 WebView CookieManager 双向同步 Cookie
  （与原版导入共用同一会话，不动导入链路）；响应先分类——JSON 才当数据，
  HTML 按特征判过期分层（login_slogin/yhm → 正方层；跳出 /jwglxt/ 改写
  路径且含登录表单 → WebVPN 层），治「HTTP 200 + 登录页」伪装过期。
  成绩接口定版：POST `cjcx/cjcx_cxXsgrcj.html?doType=query&gnmkdm=N305005`，
  xnm/xqm（3/12）/kcbj + queryModel 分页，**showCount=100 翻页取全**（对照
  totalResult 收齐，实测一学年 29 条）；个人字段（xh/xm/bj/sfzh）解析时
  丢弃，不进模型/缓存。
- 新增 `EduLogin.kt`：WebView 自动登录——先 WebVPN 后正方；字段多策略
  定位（name/id/type/文案模式）；分级：L0 无验证码全自动、L1 出现验证码
  时展开 WebView 只让用户补那一步、L2 密码错误/超时回退手动 WebView；
  每段自动提交最多 1 次（防锁号），成功以原生探活复核为准。另有手动
  教务 WebView（EduWebSheet）作 L2 与「打开原页面」通道。
- 新增 `EduPages.kt`：教务 hub（路由 `qingdan_edu`；入口在「我的」页与
  设置首页，均在数据管理旁）——会话状态卡 + 账号入口 + 模块注册表
  `EDU_MODULES`（成绩查询实装；考试信息/空闲教室/体测成绩灰置「即将
  推出」占位，后续加注册项+页面即可）；教务账号页（`qingdan_edu_account`）；
  成绩页（`qingdan_edu_grades`）：筛选三件（学年 全部+2013–2030、学期
  全部/1/2、课程标记 全部+主修/辅修/微专业/二学位/非学位/二学位转一专，
  kcbj 取值按文字原样传——联调点），按学期分组，统计只做门数与学分求和
  （绩点只展示系统返回值 jd，绝不自算），成绩原样直显，不合格标红、
  补考/重修及格标蓝（ksxzmc 优先、缺失回落 ksxz——联调点）；四态分离：
  未登录/会话失效（引导或自动登录）、真无成绩、网络失败、正常（有缓存时
  失效/断网降级为缓存 + 横幅标注，不混空态）；最近一次全量结果本地缓存
  供离线查看并标注同步时间。
- 待真机联调清单：WebVPN 登录页 DOM 与落地 URL、正方验证码元素特征、
  登录错误文案、kcbj 实际取值（文字 vs 代码）、xnm/xqm 传空查全部的
  行为、ksxzmc/ksxz 字段口径、会话有效期与 UA 绑定、原生 OkHttp 通道
  是否被网关要求页面上下文（被拒则切 WebView 内 JS fetch 兜底）。
- 红线：未动课表导入既有链路与行为；无 schema 迁移；手势状态机与采样层
  零改动（点名处除外）；清单侧未引入 material3 组件。

### D. 课节关联截止默认（0.6.0 追加）
- 新增 `QingdanSessionDue.kt`：设置对象 `QdSessionDueSettings`（键
  `qingdan_session_due_mode` 存 app_preferences，取值 start/none，
  **默认 start**）+ 换算助手 `qdSessionStartDateTime`（日期走原版
  `CourseRepository.dateForTeachingWeekDay` 含教学周重组；时刻优先课程
  自定义开始时间，否则取课节快照节次在该课表作息中的开始时刻）。
- 「清单设置」页新增「课程关联」组：单选下拉「关联单节课程时，截止
  默认为」——课程开始时间 / 不自动设置（默认选中前者），原版
  OverlayDropdownMenu 组件；NexioApplication 与备份恢复后各 load() 一次。
- 生效点：①课程详情页「新建关联任务」预填（QingdanTabContent 消费
  sessionTaskRequest 时算好 presetDueDate/presetDueTime 透传编辑器）；
  ②编辑页关联面板确认（TaskEditSheet 关联 onConfirm，恰单节时写入）。
- 不覆盖规则：编辑器 `dueManuallyTouched` 标记——日期面板确认 / NLP
  点选 / 清除日期任一发生即置位，已有任务带截止打开亦视为已设；另有
  `autoDue` 记录自动写入值，换绑另一节课时仅当当前截止仍等于自动值
  才跟随更新；已设时间段（startDate 非空）时不介入。整课关联（无课节
  或多节）不适用，维持原口径。

## v0.6.1（versionCode 45）— 编辑页五修 + 极简三修

产物 `qingdan-nexio-step1-0.6.1.apk`，7,584,918 B，sha256
`d46f180d89da4b799e5df5830ce3e2aae72f622b7898292990ff5325c569e76a`，证书
`7b69bf55…a0d8` 复验一致；aapt2 复验包名 `com.yier.qingdan.nexio`、应用名
「有事」、versionCode 45 / versionName 0.6.1。debug 与 release
（R8 + shrinkResources）均 BUILD SUCCESSFUL，dex 内已验到本版新增文案
（「已添加子任务」「先给任务起个标题」「待办 /」「已全部完成」「0 项」）。

本版只做界面：八项全部来自用户真机反馈，无数据迁移（schema 保持 v12），
证书 7b69bf55… 不变，可直接覆盖安装 v0.6.0。施工范围两侧：编辑页
`TaskEditSheet.kt`（主战场）与极简深色共享层（`nexioui` 的
Dropdown / Switch + `ui-shared` 的设置页 + 清单页当日任务区）。

### A. 编辑页 ··· 面板补开合动画（①）
- 旧实现 `if (showMoreMenu) { … }` 裸切：面板零帧出现/消失，没有任何
  方向感。改为两段 `AnimatedVisibility`：全屏收起层 `fadeIn(150)/fadeOut(130)`；
  面板本体 `fadeIn(160) + scaleIn(180, initialScale = 0.86f, transformOrigin = (1f, 0f))`，
  退场 `fadeOut(130) + scaleOut(140, targetScale = 0.9f)`——从右上角
  （··· 钮下方）向外展开，与滴答的菜单动效同向。
- 语义不变：点面板外空白、点条目、执行动作仍是立刻把 `showMoreMenu`
  置 false，只是卸载交给动画收尾。

### B. 「添加子任务」点按无反应（②）
- 根因：菜单项只做 `showMoreMenu = false; openPanel = 3`，而子任务面板
  对**普通顶级任务**没有任何可填内容——它只有「隶属某父任务」行与
  「子任务回链」列表，两者都要求本任务已是子级或已有子任务。用户点完
  只见一块 260dp 的空白面板，观感就是「点了没反应」。
- 修法（三处）：
  1. 编辑页新增 `onCreateChildTask` 回调（宿主接 `repo.saveTask`），
     新建 `createChildTask(title)`：编辑态以当前任务为父直接落一条子
     任务；新建态先按保存口径把父任务落库再挂子任务（否则子任务会挂
     在只有本地 id、库里不存在的父上，重启变孤儿）。子任务只继承
     清单与父子关系，不继承检查事项与附件（后者按任务 id 隔离目录）。
  2. 子任务面板顶部加「添加子任务」输入框 + 「添加」胶囊，落点直达；
     敲完自动清空，面板内的回链列表随即多出一行。
  3. 工具栏子任务钮与 ··· 菜单项改为「宿主接了回调 / 本任务是子级 /
     已有子任务」三者任一即出现——否则顶级空任务根本没有进子任务面板
     的路，而「给任务加子任务」正是本版要修的那件事。
- 真机补修（见「真机验证补记」）：输入框加 `ImeAction.Done` +「回车即
  提交」；「添加」胶囊命中区由 24dp 高提到 36dp；提交后主动
  `clearFocus()` 收键盘，面板高度立刻回稳，不用手动 BACK 再点第二下。

### C. 打开 ··· 后底部工具栏脱锚浮空（③）
- 根因（真机复现后修正，见「真机验证补记」）：编辑页内容 lambda 的根 `Box`
  只声明 `fillMaxWidth()`，高度全靠内容撑；而 ··· 浮层的全屏收起层是
  `fillMaxSize()` 子项，按传入的最大约束铺满，反向把根 Box 撑到弹层满高
  ——内容列仍是浮窗的 68% 高度，工具栏留在 68% 处、下方空一大片。
  **但这条只解释「开 ··· 时跳一下」，真正的「工具栏根本没有」是第二条
  根因：容器把整卡下移了「状态栏高 + 5dp」（`BlurBottomSheet.kt` 的
  `sheetOffsetDpValue`），别处靠内容自己 `padding(bottom = 18.dp +
  sheetBottomOverflow())` 补回来，而编辑页是定高列、没有这层补偿，最后
  一行正好落到屏幕下沿之外。**
- 修法：根 Box 自己定高（浮窗 `windowHeight * 0.68f` / 整页
  `fillMaxHeight()`）+ 补平板 IME 口径；内容列改 `fillMaxSize()` 并加
  `padding(bottom = sheetBottomOverflow() + 20.dp)`（20dp 是给手势返回横条
  留的呼吸，免得工具钮和系统横条抢触摸）。

### D. 工具栏改常驻、显隐加动画（④）
- 打开的面板从 `when(openPanel)` 裸切改为 `AnimatedVisibility` +
  `expandVertically(190ms, expandFrom = Bottom)` / `shrinkVertically(170ms,
  shrinkTowards = Bottom)` + 120ms 淡入淡出：面板从工具栏上沿向上长出来、
  收起时向下收回，工具栏本身位置不动。
- 退场期间 `openPanel` 已是 0，若直接按它取内容就只能缩一个空盒子；
  故新增 `lastPanel` 记住最后打开的一档，`panelToShow = if (openPanel != 0)
  openPanel else lastPanel`——开着立刻按新档渲染（不隔帧），收起时撑住
  退场内容。三个面板分支末尾的 `DividerLine()` 保持原位。

### E. 双态手势反向滑被吞 + 返回箭头显隐动画（⑤）
- 根因有三重，逐条拆：
  1. `pointerInput(expanded)` 以 expanded 为键——`onExpand()` 一触发，
     `fullPageControl.value` 翻转、容器回写 expanded，键随之变化，
     **手势协程连同正在跟踪的手指一起重启**，反向滑落在重启后的空观察器上。
     改为 `pointerInput(Unit)`，档位改读 `expandedState.value`（悬空读取
     不订阅，不引起重启）。
  2. `requestFullPage` 有 600ms 时间防抖，翻转后立刻滑回来会被整段丢弃。
     删除该防抖，只保留「目标态与当前一致则返回」；同一次按压不二次
     触发已由手势观察器的 fired 闩锁保证，不需要时间窗口。
  3. 触发后 `if (fired) continue` 仍持续消费事件到抬手，且 `canCollapse()`
     读滚动位置，常因惯性非 0 而使反向条件恒假。排空逻辑维持 v0.5.6
     口径（仅当退出时仍有手指按着才排空）。
- 配套：头部 ← 由「条件挂载」改为常驻槽位 + 宽度（0↔54dp，220ms）
  与透明度（0↔1，160ms）双补间，清单胶囊的起始内距同步补间，两态
  切换不再有整枚钮凭空出现/消失与右侧跳位。

### F. 极简深色 · 下拉弹窗看不清字（⑥）
- 根因：面板底色在共享层按风格分叉，极简分支读的是 **M3 的
  `MaterialTheme.colorScheme.surface`**，而 app 层极简用的是 Nexio 色板
  （`NexioTheme.colorScheme.background`）——两套色源不一致，深色下
  面板白底与浅色文字撞车；设置页又把 `DropdownDefaults.dropdownColors`
  的容器色显式压成 `Color.Transparent`，条目行完全透明，进一步放大问题。
- 修法两处：
  1. `ListPopupLayout.kt` 极简分支改读 `NexioTheme.colorScheme.background`，
     描边色同步走 Nexio 色板（玻璃分支逐像素不变）。
  2. `PreferenceSettingsScreen.kt` 的共享 `liquidGlassDropdownColors`：
     极简时改用 `surfaceContainerHigh` 实色底 + 选中态用极简强调色
     （`error` 红），玻璃时仍是透明容器 + 玻璃背板。
- 影响面：面板底色是共享层一处收口，全 app 十余个 `OverlayDropdownMenu`
  （设置、清单设置、备份、课程、节假日、AI、OOBE 等）一并生效。

### G. 开关开/关对比太弱（⑦）
- 根因：`SwitchDefaults.colors()` 的未选中轨道是 `0x40FFFFFF`（深色仅
  25% 白）/`0x29000000`（浅色 16% 黑），压在极简纯黑/纯白底上几乎与
  背景同色；thumb 恒为纯白，选中时轨道又是纯白 primary——开着的开关
  看着像一个空胶囊。
- 修法（只动极简分支，玻璃原样）：未选中轨道改实色灰阶
  （深色 `#3D3D3D` / 浅色 `#B0B0B0`），禁用态同步提亮，选中态 thumb
  改用 `onPrimary`（极简深色 primary 是纯白，thumb 转黑，与轨道形成
  清楚的内外对比）。

### H. 今日页「当日任务」区重设计（⑧）
- 根因：标题行复用清单页的 `GroupHeader`，它自带「上 24dp / 下 8dp」
  内边距且极简/玻璃两分支的行高不同，被塞进 `CenterVertically` 的 Row
  后，Row 高度由标题撑开、12sp 的「N 项」按行高中线对齐——视觉上计数
  浮在标题上方，且 24dp 留白把整行推得比相邻区块更松。
- 修法：改为自绘标题行（24dp 上留白移到 Row 外层，两段文字各自
  `Modifier.alignByBaseline()`——12sp 与 11.5sp 行高不同，靠
  CenterVertically 对齐仍会让计数偏高/偏矮，基线才是排版意义上的
  「同一行」），
  计数改成「3 待办 / 5 项」（全完成时「5 项 · 已全部完成」，空日只报
  「0 项」——空日说「已全部完成」是撒谎）并降一级色阶（极简 ink3 /
  玻璃 onSurfaceVariantActions）；「＋ 添加当日任务」在极简下加上分隔线与更像行内的排布，
  玻璃仍是胶囊底。

### 红线自查
- 无数据迁移：schema 保持 v12，未新增/改动表；证书指纹未变
  （7b69bf55…），`versionCode` 45 > 44，可覆盖安装保数据。
- 未动课表导入链路与教务模块；未改双态 detent 状态机本体（只在编辑页
  手势观察器与容器同步层），未改备注历史/撤销重做口径。
- 共享层两处（`ListPopupLayout.kt` / `Switch.kt`）都以
  `LocalNexioMinimalStyle` 分支隔离，玻璃风格零改动。
- 新增依赖：无。

### 真机验证补记（一加 PKR110，1264×2780，极简深色）
初版交付后用户真机反馈「编辑页还是没有常驻工具栏，点 ··· 后下面工具栏
还是会闪现」，遂接真机（`adb` + `screencap` + `uiautomator dump` + 逐行
亮度带定位）复现、定位、复修，结论如下。

1. **③ 才是工具栏消失的主因**：修复前工具栏行落在 y≈2647-2758（贴屏幕
   最底、被手势返回条压住），开 ··· 时整卡上移 730px。补上
   `sheetBottomOverflow()` 让位后，关菜单 / 开菜单 / 整页三种状态实测
   一致：卡片顶边 1048（整页 158），工具栏三条带 2541/2579/2685 恒定。
2. **② 的「点按无反应」有一半是输入法造成的假阳性**：微信输入法（wetype）
   对 `adb input text` 走组词/候选流程，串停留在 composing 态、Compose 的
   `BasicTextField.onValueChange` 收不到；换 Gboard 后一次点中即落库。真实
   人手输入不受影响。仍按健壮性加了回车提交与更大的命中区。
3. 实测通过项：①（开合有缩放回落）、②（DB `parent_task_id` 正确、列表
   出现「· 子任务 0/N」、面板出现回链行、工具栏钮出红点）、③④（三态工具
   栏不动）、⑤（快速上滑展开 / 快速下滑收回、不再被吞；整页 ← 渐显）、
   ⑥（极简深色下拉为纯黑底白字，玻璃下深灰底亦可读）、⑦（开态白轨道+
   深色 thumb、关态深灰轨道）、⑧（标题与计数同基线）。
4. 「我的」页版本号原为硬编码「v0.6.0」，顺手改为 `BuildConfig.VERSION_NAME`
   （`QingdanPages.kt`），「关于」页长文案同步补「⑤编辑页体验收口」一段。
5. 测试期间写入的临时子任务已全部清除并回推设备库（`integrity_check` = ok），
   用户原有数据与「给花浇水」的父子关系完好。

### 未真机测试 —— 建议验收点
1. 编辑页点 ···：面板从右上展开、收起有回落（①）；底部工具栏全程不动（③④）。
2. 顶级新任务点 ··· →「添加子任务」→ 面板里敲标题 →「添加」或直接按回车，
   退出后主列表出现该子任务，父任务点开子任务回链可见（②）；新建未保存的
   任务里添加子任务，父任务应先落库再挂子（②边缘）。
3. 浮窗态向上滑到整页、立刻向下滑回，能正常收回（⑤）；来回快速滑两次
   不再被吞（⑤）；整页态头部 ← 渐显、浮窗态渐隐（⑤）。
4. 极简深色：设置 →「界面风格」下拉，弹窗底为实色深底、文字清楚（⑥）；
   设置页任一开关，开/关两态一眼可辨（⑦）。
5. 今日页「当日任务」：标题与「N 待办 / N 项」同一基线；全部完成时文案
   变为「已全部完成」（⑧）。玻璃风格下同样检查三条（不应有回归）。

### 真机验证补记（二）：··· 面板跨次打开残留（v0.6.1 收尾补修）

用户第二轮真机反馈：「点击编辑页面三个点，然后返回，或者点击编辑页面外面，
那么这个三个点不会收起，再次点击任务进入编辑页面还是更多面板保持展开。」
两处独立根因，均已复修（截图逐条比对通过）。

1. **状态跨次存活（主因）**：`showMoreMenu` 原为 `remember { mutableStateOf(false) }`，
   无键。而本函数在 `show = false` 时并不立即卸载——它靠 `mounted` 保活
   360ms 只为播完容器退出动画（见函数顶部注释），这段时间里所有
   `remember(taskId, session)` 之外的状态都不会被重置；更关键的是 Compose
   在同一宿主位置复用了这份 `remember`，于是「开着 ··· 直接关页」→ 再进
   同一个任务，面板仍是展开态。修法：改 `remember(session)`，`session`
   每次 `show` 变 true 时 +1，等于「每次进来都是收起态」，与其余字段
   同一口径（`TaskEditSheet.kt:280`）。
2. **返回键不先收面板**：容器 `BlurBottomSheet` 自己注册了返回处理器
   （`onDismissRequest` = 保存并关闭），编辑页不拦就整体关页。补
   `NavigationBackHandlerFor(enabled = showMoreMenu, onBackCompleted = { showMoreMenu = false })`，
   注册点刻意放在内容 lambda 内（容器 handler 先注册，同一事件里后注册者
   优先，见 `BlurBottomSheet.kt` 的 `backState.handler` 位置），于是返回
   与侧滑先收面板、再按才关页（`TaskEditSheet.kt` 内容 lambda 末尾）。
3. 顺带落实语义：点面板外空白（全屏 scrim）本来就是 `showMoreMenu = false`，
   逐条实测「开面板 → 点编辑页外部区域」= 面板收起且编辑页关闭、
   再次进入为收起态；「开面板 → 返回」= 只收面板、编辑页留下。


---

## v0.6.3（versionCode 46）— 教务改套自带网页外壳（手动登录 + 考试信息 / 成绩读取）+ 洗澡（趣智校园）全量移植

产物 `qingdan-nexio-step1-0.6.3.apk`，7,634,070 B，sha256
`27545c8fbcc67af27b970e5616051283c650dbae982b7c020b3ed42f30338ec9`，证书
`7b69bf55…a0d8` 复验一致；
aapt2 复验包名 `com.yier.qingdan.nexio`、应用名「有事」、versionCode 46 / versionName 0.6.3。

本版**无数据迁移**（schema 保持 v12），可直接覆盖安装 v0.6.1。两件事：

1. **教务**从「自绘页面 + OkHttp 直连」整体改为「套自带导入系统的网页外壳 + 用户在网页里手动登录」。
2. **洗澡**（趣智校园，临沂大学浴室热水）从零接入：账户、余额、水表绑定、扫码/蓝牙开关阀、结算。

### A. 教务：为什么必须放弃 OkHttp 直连

v0.6.0 的实现（`EduSession` 用 OkHttp 打 `sdp.lyu.edu.cn/https/webvpn…/jwglxt/…`，
`EduLoginSheet` 用 WebView 自动填表登录）在真机上一路走不通。逐条实测到的根因：

1. **移动 UA 直接被打死**。`https://sdp.lyu.edu.cn/` 在 WebView 默认 UA 下返回
   「500 抱歉，服务器出错了！」并把地址改写成 `/http/webvpn8028e2…/`；
   而 `Emulation.setUserAgentOverride` 换成桌面 UA（Windows Chrome 120）后，
   同一地址立刻出现**统一身份认证平台**登录表单（`#username` / `#password` /
   `#captcha` / `#rememberMe` + CAS 隐藏域 `execution`、`pwdEncryptSalt` 等）。
   深信服网关对移动 UA 走的是另一套（失败的）分支——这是「标识不对」的真正含义。
2. **登录根本不是正方本地登录**。`jwglxt/xtgl/login_slogin.html` 会自动跳
   `authserver.lyu.edu.cn/authserver/login?service=http%3A%2F%2Fjwgl.lyu.edu.cn%2Fsso%2Fjziotlogin`，
   即学校 SSO。原方案假设的「正方登录页 DOM + yhm/password 选择器」从未存在过。
3. **登录带图形验证码**，且网关风控会记住会话归属的工作站。自动填表 + 自动提交
   既有锁号风险（原实现靠「每段最多提交一次」规避），又必然撞验证码。
   期间还实测到 CAS 的「应用没有权限 … 您的身份验证尝试不受信任，并且未经当前
   工作站的授权」——清 Cookie、清缓存、强刷都无效，只能换设备/换通道重新登录。

结论：**得当用户本人手动登录**，且**必须桌面 UA**。这正好就是自带导入课表
系统（`WebViewScreen` + `AndroidWebHost` + 页面内适配脚本）已经在用的通道。

### B. 改法：复用自带导入的网页外壳

- 新增 `androidApp/src/main/java/com/haooz/chedule/qingdan/EduWebCenter.kt`（656 行）：
  `EduWebCenterPage(module, onBack)` 直接调用自带的 `WebViewScreen(...)`，与课表导入
  **共用同一个 `AndroidWebHost` 与同一份 CookieManager**（登录态跨页保留），
  只是不加载适配脚本，改为页面内同步 XHR 取数。
- `enum class EduWebModule`：`EXAMS`（考试信息）、`GRADES`（成绩查询），各自带
  `entryUrl`（`JW_LOGIN_DIRECT = …/jwglxt/xtgl/login_slogin.html`，已登录时会直接
  落到正方首页）、`relPath`（正方 V9 接口）、`actionText`。
- 取数（`eduFetchJs`）：同步 `XMLHttpRequest`（阻塞 JS 线程、不卡 Compose 主线程，
  一次 `evaluateJavascript` 就带回结果）；`jwBase()` 先从 `location.href` 推断
  `/jwglxt/` 前缀，退而从页面里 `a[href*='/jwglxt/']` 推导；按 `currentTermsJson()`
  生成学期序列（当年 + 上一学年 × 第一/第二学期）逐个 POST；先按 JSON 取
  `items`，失败再用 `DOMParser` 把 `table tr` 的单元格读成 `cells[]` 兜底。
  接口：成绩 `cjcx/cjcx_cxXsgrcj.html?doType=query&gnmkdm=N305005`，
  考试 `kwgl/kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358105`。
- 解析（`EduWebPayload.decode`）：WebView 回传的是「JSON 编码过的字符串」，先
  `JSONArray("[${raw}]").getString(0)` 剥一层再 `JSONObject`；失败态把 `stage`
  翻成人话（`no-jwglxt-base` → 「当前页面不在教务系统内（还停在 WebVPN 或登录页），
  请先完成登录再读取」）。字段按候选键容错取（课程名 `kcmc/kcbmc/…`、时间
  `kssj/kssjms/ksrq/…`、地点 `cdmc/kscdmc/jsmc/…`、座位 `zwh/…`），JSON 与 HTML
  两种形态共用一个映射层。
- **离线可看**：`EduRowCache` 每次成功读取写 `filesDir/edu_web_cache_{module}.json`
  （行 + `fetched_at`），进页面先端缓存；头部显示「共 N 条 · 上次同步 MM-dd HH:mm」。
  每次读取另把原文写 `filesDir/edu_web_{module}_raw.txt`，便于 `adb run-as` 拉回定位
  字段变更。
- 旧实现删除：`EduPages.kt` 由 954 行缩到 309 行，只留 hub（四模块网格）+ 会话管理页
  （「退出教务登录」= 清 Cookie、「清理旧的已保存账号」= 清 Keystore 里 v0.6.0 遗留的
  学号/密码）；`EduLogin.kt` 406 → 111 行，只留 `EduWebSheet`（手动网页登录小窗），
  自动填表状态机、`EDU_PROBE_JS`、`EduLoginOutcome` 全部删除。**账号密码不再经过本 App。**
- `WebViewScreen` 新增可选参数 `initialDesktopMode: Boolean? = null`
  （`mutableStateOf(initialDesktopMode ?: isTablet)`），教务页传 `true`；
  页面底部原有的「手机版 / 桌面版」切换按钮保留，可手动切回。
- 路由：`AppRoute.QingdanEduExams`（新增）、`AppRoute.QingdanShower`（新增），
  均在 `AppRouteContent.kt` 分派、`TabletSettingsScreen` 平板全屏白名单登记。

### C. 洗澡（趣智校园）全量移植

- 供应商确认：临沂大学浴室热水由**趣智校园**提供（深圳市凯路创新科技有限公司）；
  计费 **0.05 元/升、每次预扣 10 元**，热水时段 06:30–08:00 / 11:30–14:00 / 17:30–23:00。
- 移植来源：MIT 许可的 youwu（梧州学院「有梧」，`f3ngka0/youwu`）与其上游 LinYu
  （`yehu-imei/linyu`），版权与许可见工程根 `THIRD-PARTY-NOTICES.md`。
  `ShowerApi.kt` 与上游逐行 diff **只差包名**。
- `shower/ShowerApi.kt`：`https://v3-api.china-qzxy.cn`；短信 `secret = md5(前3+后4+"klcx")`、
  密码登录 `md5(pwd).takeLast(10).uppercase()`、携带 `loginCode/userId/accountId/projectId`
  与 `Config-Project` 头；`/order/tcpDevice/query/rateOrder/using` 的 `errorCode == 307`
  视为「设备在用」而不是失败；401/403 或文案含 登录/token/认证/过期 → `ShowerSessionExpired`。
  **控制请求 `retryOnConnectionFailure(false)`**：取 rate、上传结算都是一次性交易。
- `shower/ble/`（510+158+126+118+85+43+132 行）逐字移植：服务 FF00 / 通知 FF01 /
  写 FF02；命令 0x23 查询、0x21 开阀、0x22 关阀、0x85 采集、0x86 回写；
  20 字节分片、**逐片等 `onCharacteristicWrite` 回执**、片间 20ms；
  **先 `drainIncoming()` 清残留帧再 write**（设备会主动推上一笔的 0x22+0x85，
  先写会把旧帧当成本次应答，服务端报 170 签名错误）；MAC 服务端要无冒号、
  `BluetoothAdapter.getRemoteDevice` 要带冒号，`normalizeMac()` 归一。
  `BleConnectResult.NoService`（连上了但没有 FF00/FF01/FF02）单独成态，上层据此
  撤销「需要蓝牙」标记——它表示「这压根不是水控表」，不能和连接失败混为一谈。
- `shower/ble/ShowerBleController.kt`：`open()` 四态 `Opened / Resumed / Recovered /
  Unconfirmed`（写 rate 成功但读不到应答 = Unconfirmed，**不是失败**，要交给
  `awaitOpening` 在 5 秒内确认，关机前不得当成功）；state 3/6 先结算再返回提示；
  `close()` 必须**断连重连再查询采集**（原连接上采集会产生无效账单），重连失败重试一次；
  `settle()` = 采集 → 上传 → AES 解密 `clData` → 取 `-` 后 hex → `BleFrame.fromHex` → 回写。
- `shower/ShowerStore.kt`（127 行，本机重写）：凭据走 `ShowerCrypto`（Android Keystore
  AES-GCM，别名 `youshi_shower_accounts_aes`，**不进备份包**）；另存设备列表、选中设备、
  未结算交易 `pending`、控制归属 `control_phone`、蓝牙会话 `ble_session`。
- `shower/ShowerController.kt`（499 行，本机把上游 ViewModel 逻辑抽成普通状态机）：
  登录/短信/绑定/选设备/扫码/开阀/关阀/刷新；`startWater()` 与 `stopWater()` 严格照抄
  上游顺序（pending → unknown → confirming），取消≠成功；无本机会话时走
  「云端兜底关水」（`query` → owner 校验 → `stop` → 800ms × 5 轮询确认）。
- `shower/ShowerPage.kt`（487 行）：`DocumentPageScaffold` + `QingdanWidthLimited`，
  四张卡——登录 / 账户（余额 + 刷新 + 退出）/ 水表（列表选择、手动输编号绑定、附近扫描、
  移除）/ 用水（状态 + 蓝牙开水·关水）；开阀前 `Dialog` 二次确认并写明
  「0.05 元/升，预扣 10 元」；权限链照抄上游（BLUETOOTH_CONNECT → 蓝牙未开则
  `ACTION_REQUEST_ENABLE` → 执行；扫描需 BLUETOOTH_SCAN+CONNECT，Android ≤11 走
  ACCESS_FINE_LOCATION）；离开页面 `stopScan()` + `disconnectBle()`。
- **未移植**：双账户切换、账户备注、桌面小组件（本工程无小组件体系）、
  `ServiceOperationGate` 后台服务编排。其余控制链路全量。
- 入口：「我的 → 洗澡（趣智校园 · 余额与用水状态）」。

### 红线自查

- 包名 `com.yier.qingdan.nexio`、数据库 schema v12、备份包结构：均未动。
- 签名仍是包内 `signing/qingdan-debug.keystore`（`7b69bf55…a0d8`），可覆盖安装。
- 未碰手势状态机（v0.1.11 定版）与采样层；顶栏高度口径未动。
- qingdan 包内未引入 material3（洗澡页与教务页都只用 nexioui 组件 + Canvas 自绘）。
- 用户凭据：教务账号密码**根本不落盘**（网页里手动登录，Cookie 由系统 WebView 持有）；
  洗澡凭据 Keystore 加密、不进备份包。

### 未真机测试 —— 建议验收点

1. 教务：进「我的 → 教务服务 → 考试信息」，网页里手动登录（桌面版、验证码人工输入），
   点「读取考试信息」；再回 hub 点「成绩查询」读一次；断网后重进两页应能看到上次缓存。
2. 洗澡：登录（短信验证码 / 密码两种）、绑水表（扫码或手输编号）、余额刷新；
   到浴室开阀 → 出水 → 关阀，检查账单金额与服务端一致；中途杀进程再进应提示
   「上次开水结果待确认」。
3. 「我的」页版本号应显示 v0.6.3。

---

## v0.6.4（versionCode 47）— 成绩本地化 + 学业分析

产物 `qingdan-nexio-step1-0.6.4.apk`，7,650,454 B，sha256
`075f94928520ae3da6d6d0f57bcefb74ace3aab2e49f93ad1064c973d6a9aa73`，证书
`7b69bf55…a0d8` 复验一致；aapt2 复验 versionCode 47 / versionName 0.6.4、应用名「有事」。

用户早前拍板：「先做成绩本地化 + 分析」——把成绩从「每次进网页看」变成「读进本地、
离线可见、可算」。v0.6.3 只解决了「能读到」，本版解决「读回来之后」。

### A. 存储：schema 12 → 13

新增两张表（`core/src/commonMain/sqldelight/.../Qingdan.sq` + 迁移 `12.sqm`，
迁移由 SQLDelight 的 `NexioDatabase.Schema` 自动执行）：

- `qd_edu_grade`：逐课明细。`id = xnm|xqm|课程号|考试性质|考核方式`（同一门课的正考与
  补考是两行）；列含 credit / gpa / score（数值，解析不出为 NULL）/ score_text（原始
  「优秀/合格」等）/ nature / teacher / exam_mode / retake / updated_at。
- `qd_edu_grade_snapshot`：每次同步**追加一行**聚合（fetched_at / grade_count / credits /
  weighted_gpa / weighted_score），保留最近 24 条，供学期趋势与「这次比上次掉了多少」。

两条设计取舍：
1. **明细整体覆盖**：每次同步成功就 `deleteAllEduGrades` 再整批写。正方接口没有稳定的
   增量游标，逐条 diff 反而容易留下「接口已删、本地还挂」的幽灵行。
2. **快照只追加**：明细行不留历史，趋势靠快照；这样库体积不会随同步次数膨胀。

个人字段（学号/姓名/班级/身份证）在 `EduSession.parseItems` 阶段就被丢弃，库里没有，
所以备份包里那一段即便明文也不含个人信息。

### B. 仓储与备份

- 新增 `androidApp/.../qingdan/EduGradeRepo.kt`（385 行）：`saveGrades / loadGrades /
  gradeCount / recordSnapshot / snapshots / clear / normalizeNature`，事务口径与
  `QingdanData.kt` 一致（`database.transaction { }`）。
- **成绩进备份包**（用户明确要求）：`QingdanBackupV2` 在 qingdan 段里写 `edu`
  子对象（`{grades:[...], snapshots:[...]}`），导入时在清单恢复之后调
  `EduGradeRepo.importJson`（先清空再写）。老备份包没有 `edu` 段 → 跳过，不动现有成绩。

### C. 分析口径（纯函数 `EduGradeAnalysis`）

- **学分加权 GPA / 加权均分**：Σ(值 × 学分) / Σ学分。
- **挂科照常计入学分与均分**——否则「挂了一门 GPA 反而更高」，与教务口径不符。
- **同一门课多次考试取最高分**参与聚合（补考通过不把均分拉低两次），明细列表仍全量展示。
- **不做班级/专业排名**：正方开放接口里没有这个数据，硬做就是假数据。
- 目标反推：`需要学分 ≈ 当前学分 × (目标 − 当前GPA) / (4.0 − 目标)`，即「剩余课程全拿
  满绩点还需要修多少学分」；已达标显示达标。
- 学分构成把正方零散的性质字段压成 必修 / 选修 / 通识 / 实践 / 未标注 五类。

### D. 页面

- 成绩模块进入时**先读本地库**（明细 + 分析 + 上次同步时间），再回落旧的页面级缓存
  `EduRowCache`；断网、会话过期都能看。
- 同步成功后：`parseItems` → 落库 → 记快照 → 重算分析 → **行文本改由本地模型生成**
  （`gradesToRows`），网页通道与本地展示永远是同一口径。
- 分析卡（`EduAnalysisCard`）放在结果列表顶部：四宫格（加权 GPA / 加权均分 / 总学分 /
  门数）+ 目标反推一句话 + 挂科与补考/重修提示；其下是「学期走势」（按学期加权 GPA 条形，
  只在该模块多于一个学期时出现）与「学分构成」（学分占比条形）。
- **取数口径**：成绩按「学年 × 学期」穷举扫（当前学年往前推 5 个学年 = 10 个学期），
  考试仍按「本学期 + 相邻学期」查（考试表按学期组织，历史考试没有查询价值）。
  实现细节见 v0.6.5。

### 红线自查

- schema 12 → 13 有迁移（本版唯一一次数据迁移），迁移只新建两张表，不动既有表；
  备份包结构向后兼容（老包无 `edu` 段则跳过）。
- 包名、证书（`7b69bf55…a0d8`）、qingdan 不引 material3 三条照旧。
- 用户凭据仍不落盘；成绩属于学业数据，按用户要求进备份包。

### 未真机测试 —— 建议验收点

1. 装 v0.6.4 后进「教务服务 → 成绩查询」，先不登录：应显示上一次同步的分析与明细
   （升级前从没同步过则为空）。
2. 登录后点「读取成绩」：应读全所有学期（不是只读最近两学期），列表按学期倒序分组，
   顶部出现加权 GPA / 加权均分 / 总学分 / 门数、目标反推、学期走势、学分构成。
3. 到「数据管理」导出一次备份，解压 zip 看 `backup.json` 的 `qingdan.edu` 是否有
   `grades` 数组；换机导入后成绩应回来（老包导入则应保持不动）。


---

## v0.6.5（versionCode 48）— 成绩扫全学期（v0.6.4 的取数修正）

产物 `qingdan-nexio-step1-0.6.5.apk`，7,650,454 B，sha256
`fd0e4eea80723a03e90d6bdc174481d98c4fa665bd50241f5762f57db24ba38f`，证书
`7b69bf55…a0d8`；aapt2 复验 versionCode 48 / versionName 0.6.5。

v0.6.4 里我用了一条**在临沂这台部署上不成立**的假设：正方 `cjcx` 查询在
`xnm/xqm` 为空时返回全部学期。用户第一次真机同步就反馈「只能拿到最近一个学期」。
真相是：空参只给当前学期，要历史学期必须把 `xnm`（学年起始年）/`xqm`
（3=第一学期、12=第二学期）都显式传进去。

改法（`EduWebCenter.kt` 的 `allTermsJson()` + `eduFetchJs`）：

- 从当前学年往前推 **5 个学年 × 2 学期 = 10 段**，逐段同源 XHR 查；专升本、延毕都在
  覆盖范围内，多余学年只会回空列表。
- **早停**：从最新往旧扫，连着 4 个学期没数据就认定已到入学之前，直接 break——正常
  大二学生的实际请求数是 4~6 次，不是 10 次。**学期必须严格从新到旧排**（同一学年里
  第二学期 12 比第一学期 3 新）：第一版按 `(startYear-4)..startYear` 从旧往新生成，
  前 4 个空学期立刻触发早停，一个真实学期都没扫到，真机报 `no-items(244B)`。
- **两个显示口径的坑**（都在真机上抓到并修了）：
  - 正方的 `xqmmc` 给的是代码（3 / 12 / 16），原样拼出来是「2025 学年 · 第 3 学期」这种
    鬼话；改为 `xqm` 数值映射（3→第一学期、12→第二学期、16→第三学期）+ `xnm` 学年段。
  - `xnm` / `xqm` 在库里是文本，`ORDER BY xnm DESC, xqm DESC` 会把 "3" 排到 "12" 前面；
    改成 `CAST(xnm AS INTEGER) DESC, CAST(xqm AS INTEGER) DESC`，学期走势也从 `termKey`
    文本排序改成两个整数比。
- 每段结果打上 `__term` 标签（解析侧仍会读每条的 `xnmmc/xqmmc` 兜底），跨学期去重靠
  `id = xnm|xqm|课程号|考试性质|考核方式`，同一门课不会重复入库。

考试模块仍是「本学期 + 相邻学期」，不动。

**真机实测（一加 PKR110，2026-12-03 18:26）**：登录后点「重新读取」，拿回 **29 条**、
两个学期（2025-2026 第二学期 18 门 / 第一学期 11 门），落库后 `qd_edu_grade` 29 行、
`schema user_version = 13`、快照 1 条（29 门 / 58.0 学分 / 2.589）。分析卡：加权 GPA 2.59、
加权均分 74.7、总学分 58.0、门数 29、挂科 1 门（高等数学Ⅰ（下）36 分）；学分构成 必修 50 /
选修 5.5 / 实践 2.5。重进页面走本地库，离线可见，学期走势倒序正确。

## v0.6.8（versionCode 51）— 学业分析：课程级数据 + 外语主修 + 树状课程地图 + 教务自动登录

产物 `qingdan-nexio-step1-0.6.8.apk`，7,748,862 B，sha256
`c2df52c7e40c4b296a5819f60f679565acd76091c92bc9edfd17440790cefc24`，证书
`7b69bf55…a0d8`；aapt2 复验 versionCode 51 / versionName 0.6.8 / label「有事」。
**无数据迁移**，schema 仍 v13；只有新增的本地偏好 `edu_academic_prefs`
（`foreign_language`，明文，非敏感）。

### A. 课程明细终于能取到（「学业分析没有详情」的根因）

v0.6.7 只解析了页面 HTML 里的**学分树**，课程名、学分、成绩全都没有，界面自然是空的。
课程明细根本不在 HTML 里，而是**点模块时那两个 POST**：

- `jwglxt/xsxy/xsxyqk_cxJxzxjhxfyqKcxx.html?gnmkdm=N105515`（主修）
- `jwglxt/xsxy/xsxyqk_cxJxzxjhxfyqFKcxx.html?gnmkdm=N105515`（辅修/选修线）

表单：`xfyqjd_id=<节点id>&xh_id=<学号>&cjlrxn=<学年>&cjlrxq=3&bkcjlrxn=<学年>&bkcjlrxq=3&xscjcxkz=0&cjcxkzzt=0&cjztkz=0&cjzt=`，
每门课 17 个字段（`KCMC/KCH/XF/XDZT/JYXDXNMC/JYXDXQM/CJ/MAXCJ/JD/KCXZMC/KCLBMC/XSXXXX/SFJHKC…`）。
`JYXDXNMC + JYXDXQM` 是**计划学期**，未修的课也有——所以能提前看到「以后哪学期开什么」，
这正是用户要「提前看有什么课程」的基础。

真机上踩了三个坑，都在 `EduAcademic.kt` / `EduSession.kt` 里修掉了：

1. **节点 id 带 `li` 前缀**。页面里是 `id="li108031…"`，接口要裸 id；`fetchModuleCourses`
   里 `val jd = nodeId.removePrefix("li")`，不然返回空数组（第一版就是这样，抓了 0 门）。
2. **移动 UA 会被 WebVPN 顶掉**。`EduSession` 原来用 `WebSettings.getDefaultUserAgent()`，
   对 `dl.google.com` 没问题，但对 `sdp.lyu.edu.cn` 会 500/返回空壳；改成固定桌面 UA
   （`chrome/126`），请求和 WebView 一致。
3. **旧缓存的 studentId 是空**。`parseStudentId` 早先用 `name="xh_id"` 在前，实际页面是
   `type="hidden" name="xh_id" value="202516060315" id="xh_id"`；改成按整段 `<input>` 取 value，
   新装之后 `fetchCourses` 还会回退一次重抓页面补学号。

另外把请求收窄到**只对叶子节点**发：父节点（如「通识教育课程」）的接口会把整棵子树的课
一次吐回来，既浪费请求数又会重复入库。`val parentIds = modules.mapNotNull { it.parentId }.toSet()`。

真机实测：`fetchCourses: nodes=26 courses=148`，界面脚注「课程 148 门」，和教务页面统计对得上。

### B. 「毕业进度 0/0」与缺口虚高（v0.6.7 遗留）

- **0/0**：`analyze` 找根节点用的是 `parentId.isNullOrBlank()`，但解析器把根节点的 `parentId`
  解析成了残留字符串 `"li"`，根为空 → 顶层模块为空 → 要求 0 学分、进度 0%。改成
  「parentId 为空、等于 `"li"`、或父节点根本不在集合里」三种都认。
- **必修 137 + 选修 15 ≠ 总缺口 122**：叶子求和把「外语四条线」「工业自动化/智能感知两条线」
  这类二选一重复计入。按总缺口等比缩放，两块加起来永远等于总数（真机 111.8 + 14.7 = 126.5）。
- **根节点显示 `51 / 0`**：根节点自己的 `required` 是 0，`ModuleBlock` 新增
  `overrideEarned/overrideRequired`，根节点直接用总已获/总要求。
- 三枚 StatPill 在窄屏挤压换行，换成 `FlowRow`。

### C. 外语主修（这一版的主功能）

培养方案把「英语普通 / 日语 / 俄语 / 西班牙语」四条线**各列 9 学分**，实际只走一条；
之前四条线都按未修算缺口，等于凭空多出 27 学分压力。

- 选择器在「毕业进度」下面：四个 chip，选完写 `edu_academic_prefs/foreign_language`，
  默认英语，重进页面保留。
- `EduAcademic.excludedModules(data, language)`：把**没选的语种模块及其子节点**全部剔除，
  缺口、提示、课程地图都按剔除后的集合算。
- `EduAcademic.applyLanguage(data, language)`：把「大学外语类」这一支的已获学分换成所选语言
  那一支的学分，并把差额**沿父链逐级扣掉**（否则总分里还混着英语的 4.5 分）。
  真机：英语 → 51 / 173（还差 122）；切日语 → 46.5 / 173（还差 126.5，因为英语那 4.5 不再算数）。
- 课程地图里被剔除的语种课程直接不出现：148 门 → 136 门（减掉英/俄/西各 4 门）。
- 说明：本页的 GPA 仍用教务给的加权 GPA，不随语种切换重算。

### D. 课程地图改成树 + 搜索/筛选/排序 + 详情

原来的「课程地图」是把所有 `required > 0` 的模块平铺，父子分不清（用户原话：
「通识教育课程是最父级，为什么还要获取它的课程」）。

- 递归建树：`kids = modules.groupBy { it.parentId }`，根 = 父不在集合里的节点；按
  `expandedModules` 逐层展开，子级缩进 16dp、进度条 0.6 宽，父级 12sp/子级 13sp。
  叶子模块才列课程；父模块点开只展开子模块（显示「展开看下面的子模块」）。
- 课程行：课名 + 状态色块 + 19sp 分数 + `/100` + 6dp 进度条 + 副行「学分 · 学期 · 性质」。
  点开是 `CourseDetailDialog`：课程号、学分、性质、类别、学时、计划学期、实际修读、
  绩点、是否计划内（真机验过「自动控制原理A / BK19022 / 4 学分 / 2026-2027 第 2 学期」）。
- 搜索：`BasicTextField` 按课名或课程号过滤（跨模块），命中显示「N 门匹配」，空则
  「没有匹配的课程」；状态筛选（全部/未修/在读/通过/未通过）+ 排序（按学期/学分/名称/状态）。

### E. 教务自动登录（用户第二次要求「可以加回来」）

`EduAutoLogin.kt`：隐藏 WebView 走与手动完全一致的网页链路（桌面 UA）：

- 每 900ms 探测页面：已经进了 `jwglxt` → Success；出现「学号 + 密码」输入框 → 用原生
  `value` setter 填值并派发 input/change（React 受控输入只认这个），然后点「CAS登录」；
  出现「统一身份认证登录」→ 点它。
- 超时 75s，失败原因分「未配置账号」「页面没出现输入框」「登录后仍在登录页」。
- 开关与账号密码在「教务服务 → 会话」里：`Switch` + 学号 + 教务密码，密码存
  EncryptedSharedPreferences（`EduCredentials`），和成绩查询共用。
- 进「教务服务」页时若开关打开且已配账号，先探会话，无效才自动登录。
- **未做真机端到端验证**：设备上没有已保存的凭据（`edu_secure_credentials.xml` 是空的），
  需要用户先保存一次账号密码，或直接用手动登录入口。

### F. 手动登录入口

「教务服务」首卡新增「手动登录」一行 → `EduLoginPage`（`WebViewScreen` + 桌面 UA 默认开），
在网页里自己走 CAS；点右上「我已登录」会 `EduSession.probe` 探一下，Valid 就回退并提示。

### 红线自查

- 没动课表导入链路、没动手势/采样层、没动清单侧（本版只碰教务相关文件）。
- 没有 schema 迁移；`edu_academic_prefs` 是新增独立 SharedPreferences，不影响既有偏好。
- 网络只经 `EduSession`（Cookie 桥 + 桌面 UA），没有新增第三方域名。
- 版本号/签名不变：`7b69bf55…a0d8`，可与 0.6.5 覆盖安装。

### 已真机验证（一加 PKR110，2026-12-03 22:5x）

- 学业分析：51 / 173 → 切换日语 46.5 / 173；课程 136 门；树状展开到
  「大学外语类 → 大学外语Ⅳ(日语)」；课程详情弹窗数据完整。
- 搜索框输入 `BK129` 出现「没有匹配的课程」（文案正确、输入法与焦点正常）。
- 自动登录/手动登录只验到「入口打开、网页能加载」，登录动作未跑（需用户输入密码）。

## v0.6.9（versionCode 52）— 备注预览 + Markdown 勾选 + 学业分析入备份 + 第一批性能优化

产物 `qingdan-nexio-step1-0.6.9.apk`，7,759,845 B，sha256
`a1ab050a34dba4a5993be1005c6978ebc02c852248e566168f684becaab71466`，证书
`7b69bf55…a0d8`（与 v0.6.8 同一把，可覆盖安装）；aapt2 复验 versionCode 52 /
versionName 0.6.9 / label「有事」。**无数据迁移**，schema 仍 v13。

### A. 备注：既有任务默认进预览

打开已有任务（备注非空）时 `notePreview` 默认 true，直接看渲染结果；新任务仍从编辑态开始。
预览正文字号统一 15sp（与编辑态对齐）。（`TaskEditSheet.notePreview`）

### B. Markdown 待办项在预览态可点勾选

预览里的 `- [ ] / - [x]` 渲染成真复选框（方框 22dp、整块命中区 40dp），点击经
`TaskEditSheet.toggleNoteTask` 回写对应行并走 `applyNoteEdit` 进撤销历史（`QingdanMarkdown`）。

### C. 学业分析纳入备份

`EduAcademic.exportBackup / importBackup`：把 `academic + courses` 落到 `qingdan.edu` 段；
导出时 `academic.remove("studentId")`——学号只是抓课程明细的请求参数，恢复后由
`fetchCourses` 回退重抓，不把学号带进备份包（`QingdanBackupV2` 第 737 / 1019 行调用）。

### D. 编辑页弹窗下移补间

`BlurBottomSheet` 收键盘时由硬切改写为 160ms `tween` 位移，缓解收起键盘那一下的跳变。

### E. 第一批性能优化（不改行为）

- 数据模型：`QdList / QdFolder / QdTag / QdSubtask / QdTaskSession / QdAttachment / QdHabit /
  QdCountdown / QdTemplate / QdFocusSession / QdTask` 等 11 个数据类加 `@Immutable`；
- 极简色板：`rememberQdMinimalPalette()` 改为按当前色板 `remember`，同色板不再反复构造；
- 学业分析：`analyze / excludedModules / shownModules / visibleCourses / directions` 全部
  `remember(data | language | courses)` 缓存；
- 列表：时间线 / 看板 / 四象限 / 当日任务的过滤、分组、排序 `remember`；
- Markdown：解析按输入缓存；日期格式串提为常量。

### 构建 / 签名说明（本机环境，非业务代码）

- 仓库已迁到 `~/Projects/youshi-build`；`keystore.properties` 的 `RELEASE_STORE_FILE` 原指向
  `~/Downloads/youshi/signing/…`（迁移后失效，Gradle 判为无签名 → 出 unsigned）。已改指
  `~/Projects/youshi/signing/qingdan-debug.keystore`。本次用 `apksigner` 对 unsigned APK
  手工签名，证书 SHA-256 `7b69bf55…a0d8` 与历史一致；后续 `assembleRelease` 会走 Gradle 签名。
- 依赖下载：本地 maven shim 的 central/google 上游原走 repo1/dl.google（国际线路
  2.5–8s/artifact、大量 SSL 重试），已切阿里云镜像（0.47s/artifact）。属本机工具（gitignore），
  不进仓库。

### 未真机验证（设备未连接）

本版仅完成构建 / 签名级验证；`adb devices` 为空。装机后需回归：

1. 已有任务有备注 → 默认进预览、字号 15sp；
2. 预览态点 Markdown `- [ ]` 勾选 → 回写 + 可撤销；
3. 备份导出/导入含学业分析，且导出包内无学号；
4. 编辑页收键盘不再顿一下；
5. 列表滑动 / 看板 / 时间线功能与改动前一致（性能优化不应改变行为）。

## v0.6.10（versionCode 53）— 修「键盘收起后工具栏两段下落 / 掉出屏幕再闪回」

产物 `androidApp-release.apk`，7,750,642 B，覆盖安装 v0.6.9 保数据（证书 7b69bf55… 不变）。
只动两处 + 版本号，无数据迁移（schema 保持 v13）。

### 根因（真机录屏逐帧定位）

用 `screenrecord` 60fps + 逐帧检测工具栏（8 个图标所在行）的 y 坐标：

- 修复前：工具栏随键盘从 y≈1586 平滑下落到 2632，随后**向上回弹约 157px**
  （正好 = 状态栏高 + 5dp = sheetOffset），再落到 2633 → 用户说的「两段」。
- 只改卡片下移量（半修）后：工具栏落到底后**在 f60–f69 约 160ms 整排掉出屏幕**，
  末帧才闪回 2633。
- 真因不是单一「下移量」：是**卡片下移量**（`BlurBottomSheet` 的 `offset`，原为独立
  160ms 补间）与**内容底部让位** `sheetBottomOverflow()`（原为 `ime>0 ? 0 : 状态栏+5dp`
  的硬切换）**错帧**。二者在工具栏位置上本应相抵；硬切换在 ime==0 那一帧才补 full，
  于是工具栏先被顶出屏幕、末帧再跳回。

### 改法

1. `nexioui/…/blurbottomsheet/BlurBottomSheet.kt`：卡片下移量改为随键盘 inset 连续缩放
   `sheetOffset × (1 − ime/imeMax)`（`imeMax` 取本会话见过的最大键盘高度、只在变大时更新），
   与根层 `imePadding`（逐帧跟随 `WindowInsets.ime`）同一条动画时间轴，不再独立补间。
2. `qingdan/QingdanListPickSheet.kt` 的 `sheetBottomOverflow()`：同样改为连续缩放
   `full × (1 − ime/imeMax)`，与卡片下移量始终相抵，工具栏只随键盘升降。
3. `androidApp/build.gradle.kts`：versionCode 52→53、versionName 0.6.9→0.6.10。

### 验证（真机 PKR110，极简深色，Gboard，`screenrecord` 60fps 逐帧）

工具栏 **1586 → … → 2632 单调下落，掉出屏幕帧 = 0、向上回弹 = 0**；用户肉眼确认「修好了」。
本版**未处理**编辑页打字掉帧（见 HANDOFF §4.B / 下一条待办）。

### 附：数据修复

测试期误把测试文本写入「模电作业」备注，已按原始两行恢复（61 字，`integrity_check = ok`）。

## v0.6.11（versionCode 54）— Markdown 待办勾选双向修复 + 复选框几何

产物 `androidApp-release.apk`，覆盖 v0.6.10 保数据（证书 7b69bf55… 不变），schema v13。

### A. Markdown 待办「只能勾不能取消」（根因 + 改法）

- 根因：`TaskEditSheet.toggleNoteTask` 回写用的正则把 `]` 与正文之间的空格用
  `[ \t]*` 吃掉且未回填。写回后行变成 `- [x]P44…`（`]` 后无空格），而解析器的
  `TASK_LINE = ^[-*+]\s+\[( |x|X)]\s+(.*)$` 要求 `]\s+` → 该行不再被识别为待办，
  退化成普通项目符号 → 复选框消失、无法再取消。
- 改法：正则改 `^([ \t]*[-*+]\s+\[)([ xX])(])([ \t]*)(.*)$`，回写保留 `]` 与正文
  之间的空格（`sep = groupValues[4].ifEmpty { " " }`）。
- 真机往返验证：预览点第 1 条 → 关闭保存 → 库中 `- [x] …`（保留空格、仍为待办）；
  再点同一处 → `- [ ] …`。勾/取消双向均通。

### B. 待办复选框大小 / 位置

- 旧版复选框外套 40dp 命中盒：把正文右挤约 20dp、并把单行任务行撑到 40dp 高，
  与普通项目符号（`•` 宽 22dp）对不齐。
- 改为 22dp 宽槽（与项目符号同宽）、19dp 方框（圆角 5dp）、勾 12dp，正文去掉
  额外 top 让位。**需真机视觉确认**。

### C. 编辑页「打开/收起流畅度不如课程详情」（已排查，本轮未改）

- 客观（120Hz 屏）：编辑页打开约 11–14ms/帧（~90fps），Android 判 janky 3%，
  GPU 仅 5ms；课程详情内容轻、能跑满 120fps。差异来自「又高又重的内容在滑动
  期间每帧 UI 开销 ~6ms」。
- 试过「缩短动画 480→360ms + withFrameNanos」，实测反而更差（janky 7.7%、
  99th 32ms），已回退。
- 正解是「滑入期只渲染轻量、落位后再挂重内容」（复刻 CourseDetailSheet 的
  错峰浮现思路），需把编辑页 ~2600 行正文抽成独立 composable，风险较大，
  留待单独一轮。

## v0.6.12（versionCode 55）— 清单/学业接入 MCP 工具

在既有本地 MCP 服务（`127.0.0.1:26611/mcp`）上新增两类工具，课表工具不变。

清单（读+写；写走「先预览再 confirm」，写后可用 `undo_last_change` 撤销）：
- `qd_lists` 列清单及待办/总数
- `qd_tasks` 查任务（清单/截止日期/完成态/关键词）
- `qd_task` 单条详情（含备注、子任务）
- `qd_add_task` / `qd_update_task` / `qd_set_done` / `qd_move_task` / `qd_delete_task`

学业（只读）：
- `edu_grades` 成绩明细；`edu_analysis` GPA/加权均分/学分/模块进度；`edu_courses` 学分树课程明细

实现要点：
- 新增 `mcp/McpQingdanTools.kt`：直接调 SQLDelight 查询同步落库；撤销用「各操作各自的逆操作」
  （而非整表删/插——后者会因 FK 级联把子任务/标签/提醒一起删掉，撤销反丢数据）。
- 新增 `mcp/McpAcademicTools.kt`：`EduGradeRepo` / `EduGradeAnalysis` / `EduAcademic` 只读。
- 新增 `mcp/McpUndo.kt`：课表/清单写操作共用的「最后撤销」注册表；`undo_last_change` 两者都生效。
- `McpLocalServer`：`start(context)` 注入 `applicationContext`；`callTool` 先分发 `qd_*`/`edu_*`
  （不认领则回落课表）；补全套 JSON schema。`McpToolCatalog` 新增 11 条描述；`McpForegroundService`
  启动传 `this`。
- 复用既有查询 `setTaskDeletedAt`（软删）；无需改 schema。

状态：**编译 + `assembleRelease` 通过；因设备中途断连，尚未装机真机验证**（工具调用待测）。

## v0.6.13（versionCode 56）— IA Step 1：我的页入口带状态

按 `docs/信息架构设计规范.md` §7 第一步（小改，不动物理结构）：
- 「习惯与倒数日」行 → 迷你卡：今日完成 X/Y + 近 7 天热力条 + 最近两个倒数/纪念日（N天后）。
- 「洗澡」行 → 显示本机可判断的状态：未登录 / 已绑定 N 台水表 / 用水进行中·待结算（余额是实时查询、
  不缓存，刻意不展示）。
- 「教务服务」行 → 显示「已同步 MM-dd HH:mm」或「未登录」（来自 `EduGradeRepo.snapshots().fetchedAt`）。
- `MineNavRow` 增加可选状态点（`statusColor`）；点按仍跳原页面。

实现：`QingdanPages.kt` 新增 `MineHabitCard` / `buildMineHabitCard` / `HabitMineCard`，`MinePage` 新增
`habitCard/showerStatus/showerActive/eduStatus/eduSynced` 可空参数（不传回退原静态文案）；`QingdanRoutes.kt`
的 `QingdanMineRoute` 计算并传入；`QingdanExtraPages` 的 `qdCountdownDays` 由 private 改 internal 复用。

状态：编译 + `assembleRelease` 通过；**设备断连，未装机验证**。

## v0.6.14（versionCode 57）— 洗澡桌面小组件 + 习惯页「添加」可见修复

### A. 洗澡桌面小组件（IA 快捷入口）
- 新增 `qingdan/widget/ShowerWidgetProvider.kt` + `res/layout/widget_shower.xml` + `res/xml/appwidget_shower.xml`
  + `res/drawable/widget_shower_bg.xml`，manifest 注册。
- 显示：余额（先显示缓存、后台 `ShowerApi().balance` 刷新）+ 用水/登录状态（本地 `ShowerStore`：
  未登录 / 用水进行中·待结算 / 已绑定 N 台·空闲 / 未绑定）。
- 点按任意处 → 经 `EXTRA_OPEN_SHOWER` 深链进洗澡页（MainActivity onCreate/onNewIntent 消费
  → `pendingRoute = AppRoute.QingdanShower`）。
- 开/关水是 BLE（需靠近水表），小组件不直接开阀；一按进洗澡页就地操作。
- 验证：Provider 已在 `dumpsys package` 注册；桌面添加为手势操作，待用户手动添加确认。

### B. 习惯页「添加」按钮看不到（布局 bug）修复
- 根因：「目标」行（每天 + 每周1..6次）与「颜色 + 添加」行都是单行不滚动，横向溢出把习惯的
  「添加」按钮挤出屏幕右侧（真机 dump 里习惯表单没有"添加"节点）。
- 修法：两行改为 `horizontalScroll` 可横滚；颜色色块放进 `weight(1f)` 可滚区域、「添加」按钮固定可见。
- 验证：真机 dump 习惯表单「添加」位于 [1011,1140]（屏内），倒数日表单「添加」[1011,1882] 正常。

## v0.6.15（versionCode 58）— IA Step 2：首页组件（可显隐 + 排序）

- 新增 `QdHomeCards`（AppStorage 存 order + enabled；`revision` 自增供首页订阅）。
- 今日页注入区 `QingdanHostDayTasks` 改为按配置顺序/显隐渲染四张卡：当日任务 / 习惯打卡 /
  倒数纪念日 / 今日专注（`HomeCard` + 各自行渲染）。
- 新增管理页 `QingdanHomeCardsPage`（显示/隐藏 + 上移/下移，写盘即时生效）；路由
  `AppRoute.QingdanHomeCards` + `AppRouteContent`/`TabletSettingsScreen` 分支；「我的」页加「首页组件」入口。
- 验证：管理页开关/排序持久化通过；今日页卡片渲染正常（用户确认在顶部）。
- **设计偏差（用户反馈）**：管理入口单独放「我的」不合理，应并入既有「界面管理」页（右上角更多→课表管理）。
  该页在共享层 `ui-shared`（`CustomizeScheduleScreen`），清单/首页管理在 app 层，需加"注入槽"再二改整合——
  列为下一步。

## v0.6.16（versionCode 59）— IA 二改：管理并进「界面管理」注入槽

用户反馈：首页管理不该单独开页/单入口，应并入既有「界面管理」（更多→课表管理）。

- `ui-shared` 给 `CustomizeScheduleScreen` 加 `extraSections: (@Composable () -> Unit)?` 注入槽，
  在定制 sheet 底部渲染；`CourseScheduleAppState` 加 `customizeExtraSections` 槽，
  `CourseScheduleApp` 增参并赋值，`CourseScheduleAppOverlayLayers` 传入。
- app 层新增 `QingdanCustomizeSection`：首页组件「显示/排序」内联控件 + 「清单管理」入口；
  `MainActivity` 通过 `customizeExtraSections` 注入（用 `LocalAppRouter` 取 router）。
- 撤掉「我的 → 首页组件」单独入口（管理回到首页→更多→课表管理→界面管理）。
- 状态：编译 + `assembleRelease` 通过；**设备 USB 反复断连，未装机验证**。

## v0.6.17（versionCode 60）— 外观设置：当前页设置按预览页隔离

- 「课表外观」菜单/页名文案 → **「外观设置」**（ChromeStr / SchedStr）。
- 底部「自定义」→ **「当前页设置」**（SchedStr.customize 文案）；面板内容按顶部预览页隔离：
  预览「今日」→ 首页组件（`QingdanCustomizeSection` 注入）；预览「课程表」→ 现有课程卡片设置。
  （`CustomizeScheduleScreen`：`previewPage != 1 && extraSections != null` 时渲染注入区，否则课程设置。）
- 首页组件区重做：去掉误加的「清单管理」链接，改为清爽列表行（行高48/分隔线/胶囊"显示·隐藏"开关/上下移）。
- 验证（真机）：今日预览→面板显示首页组件四卡开关；课程表预览→面板显示课程卡片高度/圆角/对齐。按页隔离成立。
- 未完成（下一增量）：顶部**新增「清单」预览页** + 清单页个性化（要连清单预览渲染一起做）。

## v0.6.18（versionCode 61）— 首页组件区改用设置页同款控件

用户反馈：上一版首页组件区手搓样式，和其他设置页风格完全不一致（像硬搬旧页面）。
- `QingdanCustomizeSection` 重写：用全站设置页同款 `SmallTitle` 分组 + `Card` 容器 +
  `SwitchPreference` 行（显示/隐藏），排序单独一组（Card 内行 + ↑↓）。
- 验证：真机 dump 结构正常（首页组件 SmallTitle + 四条 SwitchPreference），风格与清单设置页一致。

## v0.6.19（versionCode 62）— 首页加洗澡/学业卡 + 课表设置外观/功能分组 + 贴边修复

- 首页组件新增两张卡：**洗澡**（ShowerStore 本地状态，点进洗澡页）、**学业管理**（成绩 GPA/学分摘要，点进学业分析）。
- `QdHomeCards` 显隐存储改为「记录隐藏集合」（新卡默认显示；兼容旧 enabled 存储迁移一次）。
- `QingdanHostPreview` 重写注入区：六类卡（当日任务/习惯/倒数/专注/洗澡/学业），`HomeCard` 支持点击。
- 课表「当前页设置」内容加「外观 / 功能」分组标题，分开视觉项与功能项。
- `QingdanCustomizeSection` 外补 `padding(horizontal=16dp)`，与设置页留边一致。
- 验证：编译/出包通过；今日页为原版自绘 Canvas，uiautomator 读不到卡片文本（需肉眼确认）。

## v0.6.20（versionCode 63）— 底栏分「外观组 | 功能组」

- `CustomizeScheduleScreen` 底部工具栏：壁纸、效果 归「外观组」；当前页设置 归「功能组」，两组之间加分隔线。
- （后续：外观/功能彻底分模块、效果页按页隔离、多页设置独立+一键跟随同步，仍待做。）

## v0.6.21（versionCode 64）— 修首页「洗澡/学业管理」卡点不开

- 根因：卡片的 onClick 走注入块里的 Compose `router.navigate`，在该上下文未生效。
- 改法：改用 **Intent 深链**（与桌面小组件同款）——`startActivity(MainActivity + extra)`，
  由 MainActivity 消费 extra 走 `pendingRoute`：
  - `extra_open_shower` → `AppRoute.QingdanShower`（已有）
  - `extra_open_academic` → `AppRoute.QingdanEduAcademic`（本次新增）
- 验证：`am start --ez extra_open_academic true` 成功打开学业分析页（毕业进度/GPA）；洗澡同机制。
- 同时**回退**了上一轮未接切换 UI 的外观/功能 mode 拆分（避免功能项消失）。

## v0.6.22（versionCode 65）— 当前页设置：外观/功能分开（可切换、按页隔离）

- `CustomizeSheetContent` 增 `mode`（0=外观 1=功能），把课表项分成两组：
  外观=卡片高度/圆角/内容对齐/文字颜色/文字缩放/节次时间缩放；
  功能=显示教室/教师/视图方式(课表/今日)/周次网格线/分界带。
- `CustomizeScheduleScreen` 面板顶部加「外观 | 功能」切换条（`SettingsTabBar`），按当前预览页渲染：
  课表 → 对应组；今日 → 功能=首页组件(注入)，外观=空提示。
- 验证（真机）：课表「当前页设置」外观 tab 显示卡片高度/圆角；功能 tab 显示 显示教师/课表视图/今日页视图。
- 待做：多页设置独立+一键跟随同步、效果页按页隔离、顶部清单预览页+清单个性化。

## v0.6.23（versionCode 66）— 预览加「清单」页 + 清单个性化设置区

- 外观设置预览切换从「今日/课程表」两档 → **三档「今日/课程表/清单」**；切清单即把底层 pager
  切到清单 tab（预览真实清单页）。`OverlayLayers` 的 previewPage/onPreviewPageChange 三向映射。
- `extraSections` 槽改为按预览页传参 `(Int)->Unit`：今日→首页组件，清单→清单个性化。
- 新增 `QdListStyle`（AppStorage 持久化）+ `QingdanListCustomizeSection`：任务行显示（标签/优先级/
  子任务进度/截止日期）、完成与隐藏（已完成折叠）。用设置页同款 SmallTitle/Card/SwitchPreference。
- 验证（真机）：三档切换、清单预览、清单页「当前页设置→功能」显示清单个性化开关。
- **待做**：这些清单设置项**应用到实际清单列表渲染**；多页独立+一键跟随同步；效果随页不同。

## v0.6.24（versionCode 67）— 外观/功能按标签全量分开（清单/今日不再空）

- 扩展区槽改为 `(预览页, 标签0外观/1功能)`：`extraSections(page, tab)`。
- 清单页设置：外观=布局（圆角卡片/紧凑行高）+ 视觉（标签彩色/过期高亮/圆形勾选）；
  功能=任务行显示（标签/优先级/子任务进度/截止日期）+ 完成与隐藏（已完成折叠）。
- 今日页设置：功能=首页组件；外观=说明（卡片样式随全局主题）。
- 验证：编译/出包通过；设备 USB 反复断连，本轮未装机验证（上轮已验清单预览+设置区）。

## v0.6.25（versionCode 68）— 平板闪退定位：玻璃材质 → 默认无材质

- 现象：平板上进「清单」必崩；tombstone 为 **RenderThread 栈溢出**（hwui `RenderNode::prepareTreeImpl` 自引用死循环）。
- 定位：真机实测——玻璃档（柔光/液态/磨砂）在平板宽布局下渲染成环 → 崩；**无材质 / 极简档不崩**。
- 处理：默认材质 `BEST`→`NONE`（`AppMaterialSettings` 初始值 + load 缺省），全新/未设置设备默认无材质，规避崩溃。
- 遗留：① 无材质在平板仍较卡（性能/适配问题）；② 用户手动选玻璃档仍会崩 → 需在平板禁用玻璃或修渲染环；
  ③ 平板二级菜单（清单侧栏等）适配不佳。均为平板适配专项，后续处理。

## v0.6.26（versionCode 69）— 启动后台块兜底（修小米/iQOO 打开闪退候选）

- 现象：小米、iQOO 上「打开就闪退」，一加/平板正常。
- 排查：`MainActivity.onCreate` 的后台块（课程提醒前台服务 / 灵动岛 init / 任务提醒重排 / 快捷添加通知 /
  自动备份）原先是 `CoroutineScope(IO).launch { ... }` **裸跑无兜底**；这些步骤多与通知/灵动岛相关，
  小米(vivo 类似)的灵动岛/原子通知差异会让其中一步抛异常 → 协程未捕获 → 进程崩。
- 处理：这五步逐一包 `runCatching`，任一步在特定 ROM 失败不再拖垮启动。
- 叠加 0.6.25 的「默认无材质」（规避平板/部分 ROM 玻璃渲染闪退），作为闪退双保险。
- 待验证：需在小米/iQOO 真机装 0.6.26 确认；若仍崩需接真机抓崩溃栈（CrashLogHelper 会写 files/crash_logs）。

## v0.6.27（versionCode 70）— 崩溃根因收敛：默认风格改「极简」

- 真机日志确认（vivo V2005A/Android13、一加平板）：均为**原生 RenderThread 栈溢出**
  （hwui `RenderNode::prepareTreeImpl` 自引用死循环），非 Java 异常，runCatching 拦不住；
  即使「默认无材质」仍崩 → 说明还有不受材质开关控制、由**玻璃风格包**驱动的 `drawBackdrop` 图层路径成环。
- 关键对照：一加手机=极简风格 → 正常；vivo/小米/平板=玻璃风格（默认）→ 崩。
- 处理：**界面风格默认从「玻璃」改为「极简」**（`AppStyleSettings` 初始值 + load 缺省）。极简强制锁无材质、
  且玻璃 `drawBackdrop` 分支改走实色，规避该渲染环。
- 待真机验证：vivo 设备中途掉线，未完成装机验证；已在 dist 备 0.6.27。

## v0.6.28（versionCode 71）— 闪退兜底：一次性把存量「玻璃」迁移为「极简」

- 实证：vivo(V2005A/Android13) 真机 tombstone = RenderThread `RenderNode::prepareTreeImpl` 自引用栈溢出；
  `pm clear`（全新默认极简）后**不再崩**，`-r` 保留旧数据则崩 → 存量外观状态（玻璃渲染路径）触发渲染环。
- 处理：`NexioApplication` 启动加**一次性迁移**（键 `style_minimal_migrated_v1`）：把 `app_style_pack`
  重置为 `minimal` 并 apply（极简→锁无材质，不走玻璃 drawBackdrop）。老用户升级即回安全基线，免清数据。
- 验证：vivo 装 0.6.28 全新状态启动正常（MainActivity resumed，无 SIGSEGV）。
- 说明：这是**规避**（玻璃渲染管线的渲染环是底层 softglass/hwui 兼容问题，需单独深修）；玻璃档在该批设备上暂不可用。

## v0.6.29（versionCode 72）— 玻璃渲染环「重入保护」根治尝试（待真机验证）

- 根因（softglass）：`LayerBackdropNode` 把内容录进 `backdrop.graphicsLayer`；若被录内容里又有元素
  对同一 backdrop 调 `drawBackdrop → drawLayer(该层)`，则 `graphicsLayer` 含自身 → RenderNode 自引用
  → prepareTreeImpl 无限递归 → RenderThread 爆栈（新 hwui 容忍、vivo/平板不容忍）。
- 修法：`LayerBackdrop` 加 `isRecordingContent` 标志，`LayerBackdropNode` 录制期间置位（try/finally），
  `LayerBackdrop.drawBackdrop` 在录制期间直接 return（内部元素不采样自身层，只画底色）→ 打断环。
- 同时把默认风格/材质恢复为「玻璃/BEST」，移除 v0.6.28 的强制极简迁移（既然要真修玻璃）。
- **状态：未真机验证**（vivo 拒绝 ADB 安装 `INSTALL_FAILED_ABORTED`，平板未接）。需装 0.6.29 在 vivo/平板
  打开玻璃并进清单确认不再崩。若仍崩则需继续排。

## v0.6.30（versionCode 73）— 安全版（默认极简+迁移），保留玻璃重入保护

- 0.6.29 的"重入保护"在 vivo 真机实测**仍崩**（SIGSEGV），说明真正的环是结构性的：玻璃件嵌套在
  它自己采样的 backdrop 图层里（图层含消费它的节点 → 采样自身 → RenderNode 自引用）。
- 本版把默认风格/材质退回「极简/NONE」并恢复一次性迁移，保证升级/新装不崩；softglass 重入保护保留（无害）。
- 验证：vivo 装 0.6.30 启动稳定（SIGSEGV=0，MainActivity resumed）。
- 玻璃真修：需重构 backdrop 合成（只录背景、玻璃件不进录制区），作为独立专项，后续做。

## v0.6.31（versionCode 74）— 玻璃渲染环根治（A 结构 + B 兜底），vivo 实测不崩

- 根因（交叉验证）：`CourseScheduleAppMainContent.kt:874` 把**整页（含清单页顶栏）**包进 `pageContentLayer(qingdanContentBackdrop)`；
  清单页顶栏 `ProgressiveBlurTopBar` 采的 `overlayGlassBackdrop` 组合层包含 `qingdanContentBackdrop` 本身 → 顶栏玻璃在自身录制区内采样自身层 → RenderNode 自引用 → RenderThread 爆栈。
- A（根治）：去掉 874 整页录制包裹；`qingdanTabContent` 槽改 `(GlassBackdrop, Modifier)`，把「内容区录制修饰符」下沉到 `QingdanTabContent`，
  只把**背景衬底 + TasksPage 内容区**包进 `layerBackdrop(qingdanContentBackdrop)`，**顶栏回到录制层外**；底栏采样区仍正对内容区（不回退 0.5.0 材质修复）。
- B（兜底）：softglass `LayerBackdrop` 加 `isDrawingContentLayer`，覆盖 `LayerBackdropNode.draw()` 里 `contentOnlyCapture` 的 `drawLayer(graphicsLayer)` 直绘路径；
  `LayerBackdrop.drawBackdrop` 在 `isRecordingContent || isDrawingContentLayer` 时跳过自绘。
- 默认风格/材质恢复「玻璃/BEST」，移除 0.6.28 的强制极简迁移（环已根治，玻璃恢复默认）。
- 实测（vivo V2005A/Android13，pm clear 全新玻璃）：启动、进清单、横滑切页、切今日/课表/我的 —— **pid 不变、总 SIGSEGV=0**（此前玻璃必崩）。
- 遗留：rail 三页（设置/课管/切课表 1410/1453/1470）为同型「整页录制 + pane 采 chromeBackdrop」，平板专属，需平板真机验证后按 A 原则处理；本次未改（避免无验证改坏平板）。

## v0.6.32（versionCode 75）— 上游 cherry-pick 第1批（🟢四项评估/落地）

- [落地] NexioUI 5979984 Switch.kt：release 点击路径在 callback 后 `change.consume()`，防外层 clickable/toggleable 同帧再触发（开关翻两次/点了没反应）。SwitchPreference 内部用该 Switch，一并覆盖。
- [不可照搬] NexioUI 661ea48 TabletNavigation：仅 +1 行 `dragSelectState.contentBoundsInRoot = bounds`，但该字段+`containsMenu` 命中机制属后续下拉重构（上游 DropdownPanelDragSelect/ListPopupLayout），本基线无此机制；平板专属，待平板排查。
- [N/A] NexioSchedule 2012f5d9：改 CourseReminderScreen 的权限 pending 流程，本基线该文件无 pendingPermissionAction/requestNotificationPermission，代码路径不存在；双击意图已由上面 Switch.consume 覆盖。
- [部分已覆盖] NexioSchedule 33bcf713 回弹重采：MainScheduleScreen/TodayScreen 已读 `overScrollState.offset`（等价覆盖）；CourseScheduleApp app 级 mustRecord 用的是上游 scrolledge `.edge.overScrollPx`，本基线未移植 scrolledge，暂不改。
- 实测 vivo(V2005A)：启动+今日/清单/课表越界回弹滚动 → pid 稳定、SIGSEGV=0、MainActivity 正常。开关单点因 vivo 玻璃页 dump 不稳未能机上量化（建议人工单击确认）。

## v0.6.33（versionCode 76）— 校园页签骨架 + 「我的」入口迁移（P0 施工）

- 页序契约变更：今日 0 / 清单 1 / **校园 2** / 课表 3（手机 4 页；平板 rail 7 项，
  课表 3、设置 4、课程管理 5、切换课表 6）。
- 存量迁移 v4（守卫位 `qingdan_campus_order_v4`）：旧 2→3、3→4、4→5、5→6，手机与 rail 共用一张表。
  新增 `hadLegacyOrderFlags` 前置判定（读 v2/v3 守卫位）：**全新安装跳过 v2/v3/v4 全部换算**，
  否则会把新默认值（课表 3）再顺延成设置 4。v3 同时加了老用户前置条件。
- 底栏：4 格等宽（0.21×4），移除「我的」56dp 圆钮；「我的」改为今日页顶栏 `startAction` 头像入口
  （手机与 rail 同一位置，走既有 `AppRoute.QingdanMine`，页面本体不改）。平板 rail 顶部未单独悬漂头像
  （侧栏内容自 statusBar+2dp 起排，无可放位置；改由页顶栏同一入口承担）——见汇报「出入」。
- 校园页（`androidApp/.../campus/CampusScreen.kt`，经 `campusTabContent` 槽注入，与 `qingdanTabContent` 同构）：
  学习组（成绩/考试/空闲教室灰/体测灰/学业分析/抢课灰）、生活组（洗澡 + `EmptyState` 占位电费/座位/洗衣）、
  账号与实验组（会话管理/实验室）。全部复用 `Card`/`SmallTitle`/`ArrowPreference`/`EmptyState`，页面**不判风格**。
- 新增统一空态 `ui-shared/.../ui/components/EmptyState.kt`（双风格由 `Card` 内部形态分支承担）。
- NexioUI 补 `MinimalIcons.Campus`（极简线框教学楼图标）；玻璃用 `NexioIcons.ContactsBook`。
- 「我的」页移除「教务服务」「洗澡」两行，避免与校园页双入口（页面与参数保留）。
- 玻璃采样：校园页新增 `campusContentBackdrop`，内容区录制下沉到页体（沿用 0.6.31 的 A 结论，不做整页录制）。
- **真机回归：未验**（本机构建时 adb 无设备，vivo/USB 均未识别；SIGSEGV、四页签切换、入口跳转均未机上确认）。
- 底栏手势/长按胶囊几何同步改 4 格（`QingdanBarGesture.kt`、`QingdanTabMenu.kt` 的 0.21×3 → 0.21×4，
  并去 gap/圆钮偏移）；校园页签不弹二级菜单（点击与长按两条路径都拦）。
- APK：`dist/qingdan-nexio-step1-0.6.33.apk` sha256 `5792576f…23fb5d`，签名与前版同证书（`7b69bf55…`）。

## v0.7.0（versionCode 78）— 校园页定稿 + 工具面板 + 六步向导 + 账号归位

- 校园页（`androidApp/.../campus/CampusScreen.kt` 重写）：文字印章式校名 + 英文小字 →
  学习/生活 `SegmentedControl`（选中块滑动过渡走组件自带）→ 英雄卡组（`HorizontalPager`
  + 圆点，自动轮播读 `app_preferences/campus_hero_autoplay`，默认关）→ 模块瓷砖网格。
  英雄卡本期每段只注册 1 张真实数据卡（学习=教务状态、生活=洗澡），考试卡与电费双卡留注册位。
- `CampusModuleCard` 定型为大图标块（40dp 圆角淡彩底 + 22dp 图标）+ 名称 + 用途副标题 + 角标；
  双风格在组件内部分支（玻璃=14dp 圆角+surfaceContainerHigh，极简=线框圆角+surface+1dp outline）。
  教务 hub 同步改用该组件（行为不变），原私有 `EduModuleCard` 删除。
- 常用工具面板（`ui-shared/.../ui/components/CampusToolsPanel.kt` 新增）：底栏上方居中小把手，
  点按/上滑展开；双列瓷砖；编辑模式增减与上移下移；配置键 `campus_tool_panel_enabled` /
  `campus_tool_items`；下压/点外/返回可关。**平板 rail 形态本轮不做**（代码里显式跳过）。
- 账号归位：`MinePage` 设置区恢复「教务服务」单一入口（其内含会话管理与实验室）；
  新增「空调账号（openid）」预留行（P2 再实装）；校园页不再出现账号类条目。
- 六步初始化向导（`androidApp/.../campus/CampusSetupWizard.kt` 新增 + `AppRoute.CampusWizard`）：
  欢迎/协议（复用 `PrivacyConsent`）→ 教务登录 → 课表确认 → 生活服务 → 个性化（风格/材质/两开关）
  → 完成。进度落 `campus_setup`（step/done/seen_version），可续跑；`isDue = !done || seen<78`，
  冷启动且无深链时进入；设置页外观区有「重新运行初始化向导」。
- 设置新增：英雄卡自动轮播开关、常用工具面板开关（`PreferenceSettingsScreen` 外观区）。
- **闪退修复**（用户实测反馈「打开就闪退」）：崩溃栈
  `IllegalArgumentException: Can't represent a width of 1264 and height of 2147483521 in Constraints`
  → `nexioui/CollapsibleTopInset.collapsibleTopInset` 被向导页调用，而该页内容在 `verticalScroll`
  下拿到无限高约束，内部 `constraints.copy()` 溢出。修法：向导页不挂折叠顶栏联动（它不需要），
  改为纯 `verticalScroll + padding`。
- **真机已验证**（OnePlus PKR110 / Android 17，覆盖安装 code 78）：
  冷启动 pid 稳定、`logcat -b crash` FATAL=0；底栏四页签（今日/清单/校园/课程表）存在且切换有效
  （清单/课程表/校园两两像素差 57–70%）；校园页正常渲染；英雄卡点击进入对应页、返回回到校园；
  底栏小把手下压可拉起「常用工具」面板（无障碍树实证条目：成绩查询/洗澡/新建任务/宿舍电费/空闲教室/快递）；
  我的页含「教务服务」与「空调账号（openid）」预留行、已无「洗澡」行。
- **仍未验**：向导六步全流程（只在机上看到第 5 步，未走完）、学习/生活分段切换（点按命中区未定位到，
  且该设备主界面不暴露 content 无障碍节点）、双风格并排截图（未能可靠切换风格）、设置里两个开关。
- APK：`dist/qingdan-nexio-step1-0.7.0.apk` sha256 `6e235f45…`，签名同前版证书。

### 设计定版（记录用，本轮不写代码）
- **电费详情页（P1/P2）**：SchedR 电费页式 —— 主数字英雄卡（一页只许一个主数字、大字号等宽、
  单位小字、低量语义色胶囊、底部「更新于 HH:mm + 刷新」）+ 自绘趋势图（低段转红、充值点标记、
  按日均消耗推算「还能用 X 天」）；绑房走级联选择（校区→楼栋→楼层→房间逐级列表）。
- **空闲教室（后续）**：顶部筛选胶囊 + 底部筛选弹层、按楼栋懒加载、刷新保留旧结果只挂顶部
  「正在刷新」、骨架屏只在真无数据时出现。

## v0.7.1（versionCode 79）— 用户验收修复（部分交付）

- **教务英雄卡 GPA**：卡面主数字改 `EduAcademic.loadCached(context)?.summary?.gpa`，与「学业分析」页
  同一份落盘数据、同一 `toString()` 口径（逐字一致）；无缓存时显示「点刷新同步学业数据」，不再只剩登录态。
- **返回优先级**（真机已验证）：新增 `CampusOverlayState.toolsPanelOpen` 桥，全局返回处理器
  （`QingdanTabMenu`）在其为真时整体让位，面板自己的 handler 先关面板。四页签逐个实测：
  开面板→按返回→回到**同一页签**（前后差 ≤0.18%，仅时钟/探头噪声），页签不变。
- **分段切换过渡**：`AnimatedContent` 淡入 + 依方向 1/18 屏宽横移 + 0.985→1 落定，200ms，
  时长乘 `LocalNexioMotionScale`（减动效→0 即时）；瓷砖错峰收敛到 40ms/180ms/12dp。
- **把手/面板动效**（重写，transform/alpha 驱动）：`CampusMotion` 命名弹簧 token
  （展开 damping 0.72/stiffness 320；收起 180ms tween；瓷砖 46ms 步长）；
  面板以底部为锚点 scaleY 0.55→1 / scaleX 0.72→1 长出，遮罩淡入，瓷砖错峰带轻过冲；
  把手冷启「探头」一次（会话内不重复）+ 拖动跟手 + 按位移拉伸（≤1.28）。
- **洗澡英雄卡余额**：主数字改 `ShowerApi().balance(auth)`（进页面拉一次，IO 线程），
  副行显示水表状态（空闲/绑定台数/用水进行中）；未登录或失败降级为状态文案。
- **初始化向导暂缓**：移除冷启动自动弹出（`MainActivity` 触发块注释掉），只保留设置里的
  「重新运行初始化向导」入口；流程与动画不再投入，等重做规格。
- **未做（明确）**：电费双模块（含四粒度图/本地采样/多设备/卡组与图形配置）、昵称与头像编辑。
- 验证：真机（OnePlus PKR110/A17）覆盖安装 code 79 → 冷启动不弹向导、`FATAL=0`、pid 稳定；
  面板开/关、四页签返回优先级、面板内容（含统一后的「余额与用水」副标题）均已实测。
  未验：GPA 卡面文字读取（该 build 主界面不暴露无障碍节点、无 OCR）、动效观感（无法读图）、
  分段切换（仍未定位到命中区）。
- APK：`dist/qingdan-nexio-step1-0.7.1.apk` sha256 `8964c0a2…`。

### v0.7.1 补：英雄卡大数字规格（SchedR 口径）
- `CampusStatusCard` 新增英雄数字位：`heroValue / heroPrefix / heroUnit / heroSize`，等宽数字
  （`TextStyle(fontFeatureSettings="tnum")`），换值沿用 `Text` 自带的换字过渡（不跳变）。
- 实际字号：**教务 GPA 48sp Semibold**（半宽卡；全宽 62sp 的等比缩小）、**洗澡余额 40sp**（串更长）、
  前缀 `¥` 15sp、状态副行 12sp、细节 11sp、卡名 12sp、图标 16dp。
- 层级：大数字 > 状态副行 > 细节；「已登录/上次同步」降为副行小字。
- 真机覆盖安装（code 79）：校园页与上一版同页像素差 23.3%（卡片版式改变），pid 稳定、FATAL=0。

---

## v0.7.2（versionCode 80）— 电费双模块接线 + 仓库公开 + 向导锁死热修

### 电费双模块（按两阶段实测链路实装，不重探接口）
- **宿舍电费（电精灵）**：`DormPower.kt` 数据层 + `DormPowerScreen.kt` 页面。
  `GET /?id=57` 建会话 → `POST /selectarea` → `POST /getB` 三级级联（`bID`→`fID`→`rID1`）
  → `POST /login` 绑房取 `href` → `GET /selectmeter` 抓 `comAddress`
  → **`POST /phonejcbd` 解绑**（不解绑后续 500）→ 新会话 → `POST /selectmeter` → `GET /meter_main`
  → `POST /electricbill`（当月空串判空）→ `POST /electricdetail`（form-urlencoded）。
  内存 CookieJar + 异常自动重建会话，`Mutex` 串行化。
- **空调电费（管理源）**：`AcPower.kt` + `AcPowerScreen.kt`。openid 走 **Android Keystore AES-GCM**
  （`ac_power_secure`），登录 `openid + md5(openid)`，token 快过期/30002 自动重登；
  设备列表、`details`、`state`、时/日/月/年四粒度、充值记录；年粒度由月求和。
- **通用图表**：`ui-shared/.../ui/components/charts/TrendChart.kt`（Canvas 手绘，平滑/折线/柱状，
  token 配色，双风格自动跟随）。
- **路由与入口**：`AppRoute.DormPower / AcPower` + `AppRouteContent` 分发 + 校园页生活段瓷砖可点。

### 仓库公开发布（gumhgf/youshi）
- README 重写为「有事」自身（功能/截图占位/构建/结构/参考来源/致谢/许可证）、docs 索引页、
  `docs/picture/app-icon.png`（应用本体启动图标 `ic_qingdan`，非上游素材）。
- 内部交接/评估/日志类文件从**全部历史**抹除（`filter-branch` + `gc`），提交信息中性化；
  公开仓库不含 `docs/internal/`、`dist/`、`tools/`、签名材料。

### 向导锁死热修（用户真机反馈「打开就闪退 / 进不去首页」）
- 现象 A（旧机 0.6.31 覆盖升级 0.7.2）：**整窗空白、无任何可点元素**，`logcat -b crash` 无栈。
- 现象 B（另一台）：`Fatal signal 11 (SIGSEGV) ... RenderThread` 反复重启。
- 根因 B：校园页内容区又挂了 `pageContentLayer(campusContentBackdrop)`（整块录制），
  玻璃卡片采样的组合层含该录制层 → RenderNode 自引用 → RenderThread 爆栈。与 v0.6.31 同类。
- 修法 B：校园页内容区**不再录制**（按今日页口径传 `Modifier`）。实测该机 SIGSEGV 归零、pid 稳定。
- 修法 A：`needsOnboarding()` 直接 `false` —— **启动永不进向导**，向导仅保留设置入口。
  另把 `PrivacyConsent.CURRENT_VERSION` 4→3，已落盘 3/4 的安装升级即视为已同意（不清数据自救）。
- 诊断埋点：未捕获异常写 `filesDir/last_crash.txt`。

---

## v0.7.3（未发版，滚动提交）— 电费收尾与校园页细节

| 提交 | 内容 |
|---|---|
| `3f1badc` | 删「我的」页遗留的空调账号占位行（改到电费页内录入） |
| `2c9a0a2` | 电费卡注册进生活段轮播：绑定/录 openid 后出现，按紧急度（折元后从低到高）排序，只显真实缓存 |
| `8e58725` | 设置页：电费卡显示四档 + 缓存时长四档（1/5/15/30 分钟，默认 5） |
| `952b8da` | 详情页折线标注具体数值（峰值+末点，Compose 叠加层，跨平台） |
| `98ec7d1` | 宿舍英雄卡迷你折线（本地按天余额样本，≥2 天才画） |
| `2f64df4` | 空调英雄卡折线改用**真实日用量序列**（`/devices/daily/consume/history` 落缓存），不需要本地积累 |
| `736ef34` | 启动不再自动进入向导（锁死护栏） |
| `95adc4b` | 校园页内容区不再挂录制层（SIGSEGV 根因） |
| `5eef3e8` | 崩溃现场落盘 `last_crash.txt` |
| `6315eb3` | 英雄卡迷你图可配：类型（平滑/折线/柱状/不显示）+ 数据源（每日用电量/余额采样） |
| `b383105` | 卡组固定 200dp（首次尝试，**未生效**） |
| `ec9a7c8` | 绑房/录 openid 后卡片立即出现（绑定态每帧现读，不再 `remember`） |
| `9171c9f` | 卡片铺满卡组高度、卡上加小刷新（与页内共用同一份缓存）、空调任意粒度都预取日用量 |
| `853042b` | 四项电费/图形设置改用 `OverlayDropdownMenu` 弹出选项（不再点按循环） |
| `eaf2b45` | 卡组改 `requiredHeight(190dp)` 钉死 + 卡片 `fillMaxSize`（**未真机验**） |
| `01d9aa0` | 宿舍电费页改用 `DocumentPageScaffold` + `qingdanDocScroll`，与成绩页/空调页同一页架与顶栏 |
| `6a4b2f5` | 电价解析补 `ref(parseFloat('0.54'))` 形式，修复详情页「电价 —」 |
| `5e057eb` | 平板 rail 三页（设置/课程管理/切换课表）不再整页录制，消除 pane 采样层自引用隐患 |
| `57cb142` | 工具面板把手改裸条（无背景/无按压变色）、遮罩点按静默关闭 |
| `dc547c6` | 空调 openid 支持粘贴整条微信链接自动提取、校验登录成功才写 Keystore、回显末四位 |
| `9517128` | 抽出 `CampusRegistry` 单一数据源，学习/生活两段瓷砖改为注册表驱动渲染 |
| `3e86e13` | 工具面板改吃 `CampusRegistry`（删掉自带 9 条目录），编辑页重做：模块卡+分区+上移下移+增删+迷你预览 |
| `809ea48` | 电费进页面先判缓存新鲜度（四档时长，默认 5 分钟），新鲜不请求、手动刷新绕缓存、失败保留旧值 |
| `99a8911` | 校园身份头加临沂大学校徽（官网原图裁切，全彩/极简单色线双版，配置切换） |
| `36280dd` | 抽出 `security/KeystoreAes(alias)`，洗澡/空调两份逐字节相同的 AES-GCM 薄壳化（各留独立密钥别名） |
| `d365ab2` | 数字格式化收口 `PowerFormat`（宿舍 money/twoDecimal/oneDecimal 与校园 fmt2 原本四套） |
| `cc79b78` | 三个课程小组件共用的 `remainingMinutes`/`rowCount` 收进 `WidgetShared`（逐字节搬移） |
| `40f4f65` | `applyWidgetMode`(×3)/`createColorBarBitmap`(×3) 收进 `WidgetShared`（逐字节搬移，观感零变化） |

> 瘦身四笔（`36280dd`/`d365ab2`/`cc79b78`/`40f4f65`）是「不改功能/外观/操作」的结构性复用，均整段搬移、
> 逐字节相同；审计与可继续清单见 `default-workspace/code-slimming-audit.md`。debug 自验 `BUILD SUCCESSFUL`。
> 构建插曲：`ui-shared/build` 残留「搬家前旧路径」产物曾致 `mergeLibDexDebug` 失败，清 `ui-shared/build`+`androidApp/build`
> 后 `--no-build-cache` 重编通过（与源码无关）。

### 真机实测记录
- 宿舍链路端到端跑通（OnePlus，A1栋/3层/315）：页面显示余额 **13.92 元**、累计 **2881.33 kWh**、
  当月 10 天 **66.72 kWh**、日明细图上标 **8.6 / 7.1**；与接口直连值（19.77 元 / 2870.49 kWh）
  按 0.54 元/度换算自洽。
- 已知缺陷：宿舍页「电价」显示 `—`（`price` 字段解析未命中，待修）。
- 未验：卡组切页时下方圆点/瓷砖是否零位移（设备多次掉线，像素比对未完成）、四项设置的实际切换效果。

### 待办（下一批）
- 宿舍页「电价」解析修复；
- 卡组高度钉死后的**像素级复测**（要求下方 0% 变化）；
- 洗澡卡「直接开水」按钮；
- 设计批剩余：三页视觉重排、校园身份头校徽（全彩/极简单色）、openid 链接自动提取、模块注册表单一数据源、
  工具面板修缮、代码瘦身审计；
- 昵称/头像三处同步、平板侧栏三页录制层隐患、历史安装包存档；
- 向导完成页崩溃定行（需设备 + `last_crash.txt`）与品牌替换。

---

## v0.8.0 · 快递模块（节点 1：骨架与数据层）

按《快递模块派活单》与调研报告 §3 落地，**一期全量、不分期**，十个节点逐个提交。

### 节点 1 交付内容

**数据层（schema 13→14，无损迁移）**
- 新增 `core/.../db/Express.sq` 三表：`express_pickup`（取件码）、`express_parcel`（平台包裹缓存）、
  `express_tracked`（跟踪单）；配套 12 条查询。
- 迁移 `13.sqm` 与 `.sq` DDL 逐字一致，`verifyCommonMainNexioDatabaseMigration` **通过**。
- **方言是 SQLite 3.18**，不支持 `ON CONFLICT ... DO UPDATE`（3.24 才有）——已改为
  「先 UPDATE，返回 0 行再 INSERT」，并在 `.sq` 注释里写明原因，避免后人踩回去。
- **备份排除**：备份侧是显式列举表白名单（`QingdanBackupV2` 逐表 select），
  新表天然不进包；`.sq` 文件头也写明口径，防止以后被改成通配。
- **`note` 列**（手动备注）与 **`deleted` 软删列**（tombstone）按节点 0 确认的方案落地：
  扫描合并时 UPDATE 分支不碰 `picked` / `deleted`，同 id 命中 tombstone 直接跳过、不复活。

**数据模型与仓库（`androidApp/.../express/`）**
- `ExpressModels.kt`：`ExpressSource` / `ExpressPlatform`（仅顺丰·淘宝·京东·拼多多，**无如意邻里**）/
  `ExpressParcelStatus` / `ExpressPickup` / `ExpressParcel`；
  含 `dedupeKeyOf()`（**无运单号也稳定**，修掉「码上取按运单号去重丢顺丰件」的缺陷）
  与 `smsDedupeKeyOf()`（`code|station|天数`）。
- `ExpressRepository.kt`：待取/已取查询与计数、扫描合并、手动添加、标已取/撤销、
  软删、过期清理（未取 14 天移出 / 已取 30 天删除）、包裹 upsert（3.18 两步法）、
  按平台清理（错误隔离）、跟踪单增删。

**导航与骨架**
- 新路由 `AppRoute.Express`（id `express`），`AppRouteContent` 分发；
  **二级界面自带底栏三页签**：身份码 / 包裹 / 我的（`ExpressScreen.kt`），
  默认落包裹页，切换用交叉淡入 + 轻微横移（乘 `LocalNexioMotionScale`，减动效即时）；
  **模块内返回直接退出整个模块**（`NavigationBackHandlerFor` → `onExit`）。
- 三页骨架：`ExpressCodePage` / `ExpressParcelPage`（运单卡 + 三分段 + 真实空态）/ `ExpressMinePage`（四平台卡 + 设置占位）。
  均复用 `DocumentPageScaffold` + `qingdanDocScroll` + `Card` + `SegmentedControl` + `EmptyState`，
  **不写死颜色、不自判风格**。

**注册表接入（单一数据源）**
- `CampusRegistry` 的 `express` 条目从「即将推出」改为真路由 `AppRoute.Express`，
  副标题改为「待取件与取件码」——**校园瓷砖、快捷工具面板可添加列表同时生效**（同一份注册表）。

### 验证
- `:core:verifyCommonMainNexioDatabaseMigration` **通过**（13.sqm 与最新 schema 一致）。
- `:androidApp:assembleRelease` **通过**。
- **真机未验**（adb 无设备）：导航切换、返回退模块、三页空态、覆盖安装后旧数据完整都没在机上点过。

### 施工中踩的坑（记录备查）
1. `ON CONFLICT DO UPDATE` 在 3.18 方言下直接编译失败 → 改两步法。
2. `rememberLayerBackdrop` 的实际包名是 `softglass.backdrop.backdrops`（不是 `softglass.backdrop`）。
3. 扩展图标（`BankCards`/`FileDownloads`/`Contacts`）必须逐个 `import ...icon.extended.X`，
   只 import `NexioIcons` 不够。
4. 新增 `AppRoute` 成员会让平板设置右栏的 `when` 不再穷尽，必须同步补分支。

### 节点 2 · 短信取件码 + 手动添加

**解析器（纯 Kotlin，放 `core` 便于单测）**
- `core/.../express/SmsPickupParser.kt`：按「码上取」**行为口径重写**（未复制源码）——
  500 字上限、验证码词过滤（验证码/校验码/验证如下/动态码）、三条正则按序
  （引导词式 → 柜机分段 `d-d-d` → 字母前缀）、无引导词且无 `-` 一律丢弃（防订单号误报）、
  14 家公司关键词、驿站正则、`code|station|天数` 去重键。
- `smsDedupeKeyOf` / `dedupeKeyOf` 一并下沉到 `core`，`androidApp` 侧改引用。
- **13 条单测全绿**（`core:jvmTest`）：菜鸟/丰巢/妈妈驿站正向、换行不影响、验证码不误报、
  超长丢弃、纯数字订单号不误报、重复扫描同 id、跨天算新记录、摘要截断 120 字、
  无运单号顺丰件不撞键。

**权限与降级**
- `AndroidManifest` 声明 `READ_SMS` 并写明用途注释（只读 body/date、不上传、不进备份）。
- `SmsReader`：只投影 `body` + `date`（不读发件人/联系人）；**已读未读都扫**
  （取件短信常被通知栏预览后仍未读，只扫已读会漏——与码上取不同，注释里写明是有意为之）。
- `ExpressPrefs`：短信开关默认**关**、扫描范围 1/3/7 默认 3、超期移出默认开、提醒默认关；
  全部走 `app_preferences`，不新建独立 prefs 体系。
- 开关流程：打开 → 申请 `READ_SMS` → 授权则记开并扫一次；**拒绝则开关回弹关闭 + 说明**，不重复弹窗。

**包裹页（真实数据）**
- 三分段（待取 N / 运输中 / 已签收 N）+ 分组列表；待取为空给分态空态（已开短信 vs 未开短信文案不同）。
- `ExpressPickupCard`：左图标块 → 中列（驿站/公司/备注 + 短信摘要 2 行省略）→ 右**取件码 24sp 等宽粗体**
  （全页最大，点击数复制；短信摘要点击复制全文）；卡内「已取 / 删除」小动作。
- 添加对话框与删除确认都用 `Dialog { Card { … } }`（与电费页同款，**没用 material3 AlertDialog**）：
  粘贴解析（命中预填，未命中提示手填）、取件码必填、公司/驿站/备注可选。
- 删除走 `softDelete`（tombstone），删除后不会被扫描复活；撤销（在已签收段点「已取」）可回待取。

**验证**
- `:core:jvmTest --tests "com.haooz.express.*"` → 13 PASSED。
- `:androidApp:assembleRelease` → SUCCESSFUL。
- **真机未验**（adb 无设备）：权限全流程（开→授权→出码 / 拒→降级 / 关→停扫 / 系统撤权）、
  手动添加、粘贴解析、复制、标已取/撤销/删除、tombstone 不复活。

### 施工中又踩的坑
- 我两次写出 `Modifier.androidx.compose.foundation.let { }` 这类非法链式（想调扩展函数却写成了包名），
  编译期直接报错，已改回正常 `Modifier.clickable/background` + 补 import。
- 建议：新增页面时优先 `Dialog { Card { } }`（项目既有样式），不要用 material3 的 `AlertDialog`
  ——那会带来一套不同的圆角与按钮风格。

### 上游跟进 · 趣智校园 6.5.31 蓝牙协议（对齐 youwu 2.0.1）

**这是破坏性变更**：我们原来的洗澡开阀/结算在官方 6.5.31 之后**会全部失效**。

上游 `f3ngka0/youwu`（MIT，洗澡实现来源）在 **2.0.1**（2026-12-14）发布
「fix QZXY 6.5.31 Bluetooth protocol」，本次逐项跟进：

| 项 | 旧 | 新 |
|---|---|---|
| 签名外层密钥 | `&key=sign-kailu-855c74a88b8b494187c99b08b8c9a744` | **`&key=sign-quzhi-d773120e929945b0d1c111e2d6bcf4c3`**（对应官方 `JniUtils.signParams1`） |
| 客户端版本 | `6.5.28` | **`6.5.31`**（登录/发码/鉴权都带） |
| 会话密钥字段 | `loginCode` | **优先 `v3LoginCode`**，取不到再回落 `loginCode` |
| 取费率接口 | `/order/downRate/bluetooth/rateOrder` | **`/order/bluetooth/app/downRate/rateOrder`** |
| 结算上传接口 | `/order/upload/bluetooth/data` | **`/order/bluetooth/app/upload/data`** |
| 结算失败上报 | `/order/upload/bluetooth/fail` | **`/order/bluetooth/muti/upload/fail`** |
| 结算 `xfData` 形态 | 纯 hex（payload） | **带 `#` 前缀的完整线上帧文本**（不含 `\n`），且与签名大小写一致 |
| 取率下发的帧 | 纯载荷，由客户端封装 | 新版**直接给完整线上帧**，必须原样写入（`BleFrame.isWireFrame` 判定） |
| 采集命令字 | `0x85` | 兼容 **`0xFB`**（部分新表） |
| 回写命令字 | `0x86` | 兼容 **`0xFA`** |

**实现要点**
- `BleFrame` 新增 `isWireFrame` / `wireFrameText` / `frameTextForPayload`（逐字对齐上游）。
- `BleController` 的帧通道从 `Pair<Int, ByteArray>` 改为 `IncomingFrame(cmd, payload, rawWire)`——
  **必须保留原始线上帧**，新版结算要把 `#...` 原样上传。
- 新增 `sendWireAndAwait(wire, replyCmds)`：支持「原样写线上帧 + 等多命令字应答」；
  旧的 `sendAndAwait` 改为它的薄封装，调用点不动。
- `collect()` 返回 `BleCollectedData(payload, rawFrameText)`，`settle()` 把 `rawFrameText` 透传给 `bleUpload`。
- `writeRate`：`isWireFrame(downData)` 为真则直写，否则走旧的封装路径（兼容旧固件）。

**验证**
- `:androidApp:assembleRelease` → SUCCESSFUL。
- **未验**：真机开阀/结算全链路。签名是不是真的对（要和官方 native 库对拍）**只能靠真机**——
  连上表、开阀、看服务端是否报 170 签名错误，是唯一判据。
- 备注：本想在 `androidApp` 写签名回归单测，但该模块**未启用 host test**
  （`withHostTest {}` 未配），测试跑不起来；为不留死文件已删除，签名口径改由「真机 + 与上游逐字对齐」保证。


---

## v0.8.0 · 洗澡模块重构（三页签二级界面 + 账单/趋势/倒计时）

按「与快递同构的二级界面」重做洗澡，并补齐 LinYu 的账单/趋势/倒计时能力。
**共 8 个提交**（`dc37fea` → `32e3035`）。

### 1. 导航：`ModuleTabScaffold` 抽到组件层（`dc37fea`）
- 新增 `ui-shared/.../ui/components/ModuleTabScaffold.kt`：模块内三页签 + 返回即退出 + 切换动画（乘 `LocalNexioMotionScale`）。
- 快递 `ExpressScreen` 改用它（去掉自写壳）；洗澡复用同一套——**底栏只保留一份实现**（内部是 `nexioui.BottomBar`）。
- 统一语义：进入模块底栏切为模块页签，退出恢复；**模块内按返回直接退出整个模块**。

### 2. 倒计时与已用时长（`4a4f64c`）
- 解析 `/order/tcpDevice/query/downRateResult`：`orderNo` / `autoDisConTime` / `state` / `result` / 预扣 / 费率（`ShowerDownRateResult`）。
- `ShowerStore` 加 `autoDiscon_<sn>`（**存截止时间戳**，重启可恢复）与 `startedAt_<sn>`。
- `ShowerController` 加 `autoDisconSec` / `elapsedSec` / `tick()`；开阀成功后查一次云端倒计时；关水清零。
- 页面每秒 tick（只读本地时间戳，不发请求）；用水卡显示「自动关停剩余 mm:ss · 已用 mm:ss」，剩 60s 内标红。
- **已知**：BLE 的 rateOrder 响应**不含** `autoDisConTime`，只能查云端；取不到保持未知不编造。

### 3. 状态层：常用设备 / 绑定寝室 / 待对账（`97fb5fc`）
- `ShowerStore`：`favorites`（含上移下移）、`boundRoom`、`pendingSettlements`。
- `ShowerRoomKey`（新）：照 LinYu 的 `roomKey`（剥前后缀）+ `inSameRoom`（**唯一判据**，`endsWith("-key")` 防 `-1320` 误匹配）+ `distinctRoomKeys`。
- 绑定寝室只提供「选择附近」，**没有手输框**（手输的值没和设备名核对过，筛不出来时无法区分输错还是真没设备）。
- `ShowerController`：`toggleFavorite` / `moveFavorite` / `bindRoom` / `visibleDevices`。

### 4. 账单接口 + 消费趋势计算（`da80ac8`）
- `ShowerApi.billList`（`/order/query/account/bill/list`，兼容「外层包一层」与扁平两种结构）+ `billDetail`。
- `ShowerBill`：`orderId`（7 位序号）与 `orderNo`（20 位订单号）**分开**；`consumeMoney` 是**字符串**。
- `SpendingAnalytics`（纯 Kotlin）：7 天 / 本月，按日聚合，**`generateSequence` 补齐空日期**（否则折线有假空隙）。
- `ShowerController.loadBills()`：先缓存后并发（chunked 3）。

### 5. 日期解析对齐 LinYu（`72eab77`）
- 三种格式：`yyyy-MM-dd HH:mm:ss` / `yyyy-MM-ddTHH:mm:ss` / `yyyy-MM-dd HH:mm:ss.SSS`。
- `uuuu` + `ResolverStyle.STRICT`：**非法日期必须解析失败**（宽松模式会把 02-30 静默修成 03-02，金额落错日期）。
- 另兼容纯日期（我们自己的兜底）。

### 6. 三页签界面（`3d6e9ec`）
- `ShowerModuleScreen`：`ModuleTabScaffold`（用水 / 账单 / 我的）+ 开阀确认弹窗 + 权限链 + tick。
- `ShowerWaterTab`：设备卡（状态+倒计时）/主按钮/绑定寝室/附近设备。
- `ShowerBillTab`：余额卡 + 消费趋势（**复用 `TrendChart`**）+ 账单列表。
- `ShowerMineTab`：账号登录/退出 + 水表管理 + 扫描。
- 路由 `QingdanShowerRoute` 改指向新界面；**旧 `ShowerPage.kt` 暂留**（未删除，便于回退对照）。

### 7. 余额只查钱包（`a6cb6d3`）
- 去掉先探一卡通（`/settlement/campus/userInfo`）的请求——临大没有一卡通，那次每次都白打。

### 8. 倒计时提醒 + 后台用水监控（`32e3035`）
- `ShowerWaterService`：用水期间保活的前台服务（`FOREGROUND_SERVICE_SPECIAL_USE`，常驻低优先级通知）。
- `ShowerNotifier`：倒计时归零发高优先级提醒（只发一次）。
- `ShowerNotifyPrefs`：倒计时提醒**默认开**；后台监控**默认关**（常驻通知是打扰）。
- 我的页新增两个 `SwitchPreference`。

### 未验证（如实）
- **真机全部未验**：三页签切换、账单真实数据、趋势图、绑定寝室筛选、常用设备排序、倒计时、通知、前台服务。
- 账单 `consumeDate` 的真实格式只有 LinYu 的样本作依据，没实测样本。
- 待对账（`pendingSettlements`）目前只有存储，**对账逻辑（用真账单回填）还没接**。

---

## v0.8.0 · 快递模块平台移植（四平台 adapter + 登录 + 身份码 + 包裹聚合）

按用户明确授权（2026-12）**直接移植** [njpemo/mashangqu](https://github.com/njpemo/mashangqu)
（MIT，README 另有禁商用条款，已在 `THIRD-PARTY-NOTICES.md` 如实记录两处口径矛盾）。

### 移植范围与改动口径
| 项 | 处理 |
|---|---|
| 四平台 adapter | 照搬（顺丰 611 / 淘宝 476+388+135+148 / 京东 570+103 / 拼多多 692+422+119 行） |
| 包名 | `com.aggapp.*` → `com.haooz.chedule.express.platform.*` |
| 依赖注入 | **去掉** `javax.inject`（本项目无 Hilt/Dagger），改构造器直传 |
| 如意邻里（RYLL） | **整体删除**（临大无此驿站系统）：枚举、adapter、client 全不留 |
| RYLL 的 zxing PIN 解码 | 一并删（唯一用处） |
| 文件头 | 保留 MIT 版权与出处（`njpemo/mashangqu`） |

### 新增文件（`androidApp/.../express/platform/`）
- `api/`：`PlatformAdapter` 契约、`AppLog`、`NetDebug`
- `model/`：`Platform`（四平台）/`Credential`/`IdentityCode`/`ExpressItem`/`ExpressDetail`/`PickupCode`/`PlatformError`、`AggFormats`
- `sf/`：`SfAdapter`（MIMP 短信登录 + 极验 + **身份码静态段本地公式**）、`SfMimpClient`、`SfSigner`、`SfCrypto`
- `taobao/`：`TaobaoAdapter`（协议短信登录 + 多账号 + 风控页 + mtop H5 签名）、`TaobaoLoginClient`、`TaobaoMtopClient`、`MtH5Signer`、`TaobaoHttp`
- `jd/`：`JdAdapter`（短信 + Jcap 滑块 + 身份码）、`JcapCodec`（XXTEA 变体）
- `pdd/`：`PddAdapter`、`PddQrClient`（扫码/二次验证）、`PddAntiContent`（隐藏 WebView 生成 anti-content）
- `ExpressCredentialStore`：**Keystore AES-GCM**（别名 `youshi_express_platform_aes`），不进备份、不写日志
- `ExpressSessionRepository`：凭据/登录态 StateFlow、启动恢复、**串行错峰探活**（200ms 间隔、10 分钟节流）

### 资产
- `assets/pdd/module_fbeZ.js` + `module_8oxB.js`（逆向产物，`assets/pdd/README.md` 写明来源/授权/风险）
- `assets/sf_geetest.html`（极验 v4 本地滑块页）

### 界面
- **自绘 CODE128**（`core/Code128.kt`，零依赖）：107 行标准模式表，自动切 B/C 码集；
  **期望值由 `python-barcode` 独立实现逐位比对生成**，12 条单测全绿
- `ExpressBarcode`：Canvas 画条，**固定黑白**（扫码对比度不随主题变）
- `ExpressCodePage`：四平台身份码（条码 + 码文本 + 有效期），分类型错误（需重登/需激活）
- `ExpressMinePage`：四平台登录卡 + 短信读取开关
- 登录弹窗四个：`SfLoginDialog`（极验→发码→登录）、`JdLoginDialog`（滑块截 vt→发码→登录，含手动 Cookie 兜底）、
  `TbLoginDialog`（Done/多账号选择/风控页 WebView 收尾）、`PddLoginDialog`（WebView + 轮询 `PDDAccessToken`）
- `ExpressWebSheet`：通用全屏 WebView（JS 桥 + 页面 URL 回调 + assets 映射 + 极验 JSONP 原生代理）
- `ExpressController.refreshParcels`：逐平台拉**第 1 页**（失败隔离），写 `express_parcel`，UI 从库读

### 与上游的**有意差异**
1. **拼多多用 WebView 登录**，不是 App 内渲染二维码——那需要 QR 编码器（本项目零依赖，CODE128 是自写的）。
   代价：不能"存到相册用拼多多扫"，只能在 WebView 里扫码/登录。
2. **京东只有身份码**（上游列表本来就返回空，注释写「待逆向」），没有包裹列表。
3. 去掉 RYLL 后 `Platform` 只有四个成员，`AggFormats` 里的 RYLL 字母映射也不存在。

### 验证
- `:core:jvmTest`（CODE128 12 条 + 短信解析 13 条）**全绿**
- `:androidApp:assembleRelease` **成功**，APK 7.9 MB
- **真机全部未验**（`adb` 无设备）：四平台登录（滑块/风控/扫码）、身份码真实取码、平台包裹列表

### 已知缺口
- 拼多多二次验证（54002 短信/答题）**未接 UI**（adapter 有 `vcPreCk/obtainCaptcha/userVerify/challenge*`，界面只做了 WebView 兜底）
- 淘宝风控页收尾依赖页面 URL 判断（跳到淘宝首页），不如上游的网络探针精确
- 京东滑块 WebView 未做上游那套「去 `; wv` UA 标记 + 软件渲染 + 显形 CSS」workaround，
  **可能白屏**——真机若白屏需补

## v0.8.0 · 上游 v2.0.3-1212 差异核对（只核对，不合代码）

对照包：`/tmp/nxup/NexioSchedule-1.7.4-1122`（判定为本 fork 的基线）与
`/tmp/nxup/NexioSchedule-2.0.3-1212`。用 `.kt` 逐字节相同数判定基线：1.7.4-1122 相同 705/772，
2.0.3-1212 只剩 333/815，故上游 1.7.4→2.0.3 的改动面按「本地是否已被改造」归类。
统计：上游 1.7.4→2.0.3 新增 115 个文件、改动 450 个、删除 81 个；本地相对 1.7.4 改动 76 个文件、
本地独有 220 个文件；**双方都改过** 62 个（ui-shared 36 / androidApp 18 / core 7 / 根 1）。

### 红线（不合，明确记下）

- **存储层重构**：上游删 `SqliteStorage/AndroidSqlBackend/LegacyStorageMigration/LegacyEntityMigration`，
  新 `AndroidSqlStorage.kt` + `SqlNamespaceStorage` 门面；本地 `SqliteStorage` 承载
  Keystore/清单多命名空间与旧 prefs 迁移，课程表、清单、快递三天并行改过。**不合**。
- **schema 与 `meta` 表**：上游 `2.sqm` 是 `DROP TABLE meta;` + 清 `course_schedule_prefs` 残留键，
  本地 `2.sqm` 已是「建 qd_list / qd_tag / qd_task / qd_task_tag / qd_subtask」（本地 schema 已到 15，
  上游只到 3）。**`4.sqm..14.sqm` 本地自建，与上游表结构不可合并**。
- **应用内更新入口**：上游新增 `StoreOpener.kt`（厂商商店协议）并重做更新页；本地
  `UpdateChecker.checkForUpdate` 已整体短路（v0.3.2 fork 定制，恒无更新）、设置页已隐藏入口。**不合**。
- **`qd_exam`**：上游**没有** qingdan 包与任何 `qd_*` 表（`core/.../db/` 只有 `1.sqm/2.sqm/Schedule.sq`）；
  本地 `Qingdan.sq` + `14.sqm` 自建。**不合**。
- **数据层**：`displayText` 上游签名扩成 5 种语言（zh/en/zhTw/zhHk/ja），本地 19 处 2 参数调用；
  `Course` 的 `parseHmToMinutes` 上游改 `parseHmMinutes`（本地 `Course.kt` 改了 45 行，`parseHmToMinutes`
  仍是本地私有名）；`CourseRepository` 上游重写 1063 行（CourseTimeResolver / ScheduleWeekContent）。
  这些属于数据层语义变更，**本轮不动**。

### 可融合候选（仅列出，不施工）

- 上游新增日程模块（`AgendaItem/AgendaRepeat/AgendaRepository/AgendaCodec/AgendaCalendarBridge` 等 10 个
  新文件）在本地**完全不存在**，但会牵动 `FullBackupRestore` / `BackupCodec` / `ScheduleBackup`（本地 0 改动，
  可跟），且需要系统日历权限链——**跨多页，非本轮范围**。
- 上游 2.0.3 的 `CourseDetailSheet` 已删除改 `CourseInfoCard` + 展开浮层；本地 `CourseDetailSheet` 仍承担
  备注/课节待办槽位（`QingdanMenuBridge.courseSessionContent`），**替换成本高，不合**。
- 上游 `OverlayDropdownMenu`/`LiquidGlassDropdownMenu` 已删除改 `nexioui` 的 `OptionDropdownMenu`；
  本地 `OverlayDropdownMenu` 有 17 处引用、且共享组件库版本停在 0.1.2（无 `OptionDropdownMenu`），**不合**。
- 上游 `CourseReminderHelper.getTodayCourses()` 等去掉 `context` 参数（`ScheduleWeekContent` 新架构）；
  本地签名带 `context`，**不宜跟**。
- 上游小组件 `WidgetShared` 抽取与本地 0.8.0 的 `WidgetShared` 重构**同名不同源**，两边都改过的
  4 个 WidgetProvider 会冲突，**不合**。

### 与本地「已做/已超」

- 本地已具备而 2.0.3 才新增或仍在做的：拖拽调课（本地 `onCourseDrag` 已有，2.0.3 才在周视图/时间轴补齐）、
  课程卡玻璃/极简双风格、考试模块（上游无）、清单/快递/洗澡/电费/校园四个本地独有模块。
- 上游 2.0.3 的 `HolidayCountdown.kt` 被删（`HolidayBlocks.kt` 取代），本地仍引用 `HolidayCountdown`（4 个文件），
  **不能删**。

### 结论

上游 2.0.3 与本 fork 已实质分叉（同一基线之上双方各改 76 / 501 个文件，重叠 62 个），
本轮**不合并任何上游代码**；后续若 cherry-pick，优先考虑「日程重复规则 + 全量备份带日程」（需新增日历权限链）与
「添加课程星期多选/滑选」（纯 UI，风险低）。

### 补查：上游已发 v2.0.5-1222（2026-12-22，GitHub/Gitee 均查过）

- 来源：`https://api.github.com/repos/HaoZai000/NexioSchedule/releases` 最新一条
  `tag v2.0.2-1122 / name Nexio课程表v2.0.5-1222`（发布 2026-12-22T09:23Z），
  源码 zip 已解到 `/tmp/nxup/NexioSchedule-2.0.5-1222`（commit `645baab`）。
  Gitee 镜像 `com_haooz_account/hyper_schedule` 停在 v1.1.0-0704，**不是主发布渠道**，只看 GitHub。
- 相对 2.0.3：新增 63 文件、改 194、删 11；与本地都改过的文件 43 个（2.0.3 时 62 个）。
- 2.0.5 的主要内容：**校园生活页**（今日/课程表顶部下拉进入：学校登录、考试安排、成绩查询、
  课表更新、学分查询）、**考试安排进今日与课程表**（`AgendaItem.exam: ExamInfo`，课表卡挂
  `ExamTicket` 票签）、**CalDAV 日历导入 + 定时同步**、全新材质 + 全局融球动效、
  今日简报卡（农历/节气/假期）、加号卡片可拖拽加课、材质档位按设备能力降级、
  备份导出精简兼容旧格式、统一空态（`PageEmptyState`）。
- 对红线的复核（相对 2.0.3 **没变**）：
  - 存储层仍是 `AndroidSqlStorage` + `SqlNamespaceStorage`，**未动**（`storage/` 两版逐字节相同）；
  - schema 仍是 3（`1.sqm/2.sqm/Schedule.sq`，**2.0.3→2.0.5 无变更**），`meta` 表照样不存在；
  - 应用内更新仍在（`StoreOpener.kt` 保留，`UpdateChecker` 改了 185 行，本地仍整体短路）；
  - `qd_exam` / `Qingdan.sq` 依旧不存在；上游考试走 `AgendaItem.exam` 的日程模型，与本地
    「考试独立实体 + qd_exam + 课表占格桥」是**两套数据模型**，不能直接换。
- 上游删了我们仍在用的东西（**不合，只能对照**）：`TransitionLayerSnapshot.kt`（本地 10 个文件引用）、
  `IcsCodec.kt`、`ClassDndToggleReceiver.kt`、`AiEduPreviewHolder/AiEduUrlHolder`。
- 结论：**仍不合并**。2.0.5 的「校园生活页」与本 fork 的 `CampusScreen` / 考试模块在功能定位上重叠但实现完全不同
  （上游是功能包 CampusPack + 日程模型，本地是 `CampusRegistry` + `qd_*` 表 + 教务缓存），
  后续若要吸收，只能挑**不碰数据层**的纯 UI 项（如 `PageEmptyState` 空态、`ExamTicket` 票签样式、
  课表卡时间徽标自适应）对本地应用，本轮未做。

## 2026-12-22 上游 2.0.5 纯 UI 项移植（PR 分支 `pr/upstream-2.0.5-ui-port`）

按「只吸收不碰数据层的纯 UI 项」原则，从上游 `v2.0.5-1222`（commit `645baab`）挑了三项已落地，
每项独立 commit、每项都过 `:androidApp:compileReleaseKotlin`（本机 JDK 21 / gradle 9.5.1，配方见上）：

1. **材质档位按设备能力分档降级**（`feat(material)`）——跟上游同名改动：
   - `AppMaterialSettings` 拆出 `isFrostedCapable()` / `isGlassCapable()` / `isCardGlassAvailable()` /
     `isLevelCapable()` / `isMaterialSelectable()`；`normalize` 从「缺模糊一票否决无材质」改成
     按档降级（缺 AGSL 着色 → 清透磨砂，连模糊都没有才无材质）。
   - `chromeGlassStyle` 改为委派 `NexioMaterial.chromeGlassStyle`（本地 nexioui 已有同实现），
     删掉本地重复配方；`level` 改 `private set`，存盘 / 载入 / 平台锁定统一 `syncGlassConsumers()`
     同步 nexioui 门面，`Theme.kt` 不再另写一遍。
   - 偏好设置页、引导页的档位项按 `isLevelCapable` 置灰；外观页卡片模糊 / 折射 / 边厚按
     `isCardGlassAvailable` 置灰并给「当前系统版本卡片不支持玻璃」（新增 `SchedStr.cardGlassUnsupported`）。
   - 本地 softglass 0.1.4 / nexioui 0.1.2 的 `GlassMaterialLevel.FROSTED`、`NexioMaterial.chromeGlassStyle`、
     `isSoftGlassShaderAvailable` 均已存在，无需动库。
2. **统一整页空态 `PageEmptyState`**（`feat(ui)`）：
   - 新增 `ui-shared/.../components/PageEmptyState.kt`（`PageEmptyState` + 列表内 `LazyPageEmptyState`）：
     图标 + 标题 + 说明 + 可选动作；视觉中心按窗口高度 0.46 定锚，大标题首次量出后不再受折叠滚动影响。
   - `DocumentPageScaffold` 补 `DocumentPageLayout` / `LocalDocumentPageLayout` 并挂页面根坐标（上游同名结构）。
   - 接入 4 处：课程管理空态、反馈历史空态、节假日年度空卡、考试页空态。文案沿用既有 `SwitchStr` / `FeedbackStr` / 本地新写一句。
3. **考试占格用票签 `ExamTicket`**（`feat(exam)`）：
   - 新增 `components/ExamTicket.kt`（上游原实现：圆角票面左右挖缺口、字作蒙版 SrcOut 扣掉、
     `TextAutoSize.StepBased` 自适应字号，缺口透出卡片底色）。
   - 本地考试占格卡左上角标签由「圆角红底字」换成票签，窄卡（高度 < 96dp）自动紧凑档；
     文案用新增的 `SchedStr.examLabel()`（本地无 `CampusStr`，不把整份上游 i18n 拉进来）。

### 明确未在本 PR 做（风险 / 体量原因）

- **日程 + `ExamInfo` 模型 / 校园功能包**：与本地「独立 `qd_exam` 表 + 课表占格桥」是两套模型，
  换模型会丢本地考试数据（座位 / 来源三态 / 提醒 / 占格开关），不做。
- **CalDAV 日历导入**：上游 `CalDavClient/CalDavImport/IcsParser` + 939 行屏 + 路由 + i18n 整条链，
  依赖 `HttpService.requestEx`（本地无，需给 4 个平台实现补）、`CampusCourseDiff/writeScheduleCourses`
  （本地无校园包）、`OptionDropdownMenu`（本地 `OverlayDropdownMenu` 17 处引用，nexioui 0.1.2 无此控件）、
  `parseHmMinutes`、`scrollEdge` 等；需单独立项。
- **今日简报卡（农历 / 节气 / 假期）**：`ChineseCalendar` + `DailyBriefing` + `TodayBriefing*.kt` 五个文件
  共约 4000 行，且依赖上游 `kotlinx-datetime 0.8` 的 `.number`（本地钉 0.6.2，有 `DateExt` 兼容层）与
  `AgendaItem`（简报里读日程），需单独立项。
- **全新材质 + 全局融球动效**：依赖 softglass 0.1.11 / nexioui 0.1.13，本地复合构建是 0.1.4 / 0.1.2，
  超出本仓库能改的范围。
- **拖加号卡片加课 / 周视图午休晚休越界 / 课程卡时间徽标自适应**：都落在 `DayColumn` / `CourseCard`
  （本地与 1.7.4 已各改 112+ 行）与 `MainScheduleScreen`（本地改 140 行，上游 881 行差），
  上游 2.0.5 的卡面胶囊显隐还依赖 `contentHeight` 透传和 `PendingSlotDraft` 新结构，冲突大、需专门 PR。
- **备份导出精简 + 旧格式兼容**：本地 `BackupCodec` / `ScheduleCodec` / `BackupTransfer` 与 1.7.4 逐字相同
  可以跟，但改的是**数据层**（写侧去掉 `current_week` / 自定义课节次、读侧 `BackupLegacyCompat` 归一化、
  恢复走 `rows.replaceAll` 直接落表，且本地行表还有 `importAll` + 导入标记语义要一起改），
  牵动 `BackupMaterializationTest` / `FullBackupRoundTripTest` / `BackupScopeTest` 与真实备份夹具，
  按「PR 只动界面与交互」的原则留待单独 PR。

### CI 现状备注（与本 PR 无关）

`checkKmpPurity` 在本地 HEAD 已有 6 处存量报错（`ui-shared/.../PowerCardPrefs.kt` 5 处
`System.currentTimeMillis` / `String.format`、`components/charts/TrendChart.kt` 1 处 `String.format`），
来自 `dc23a1f` 及更早提交，非本 PR 引入；本 PR 未新增 KMP 不纯 API。
