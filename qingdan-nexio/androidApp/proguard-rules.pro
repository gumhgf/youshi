# R8 优化配置
# ============================================================
# 这是唯一生效的规则文件。
#
# 排查最终生效规则：app/build/outputs/mapping/release/configuration.txt
# 它按来源文件分段列出合并后的规则、各 AAR 自带规则、aapt 自动生成的清单组件规则。

# --- R8 全局优化开关 ------------------------------------------
-allowaccessmodification
-optimizationpasses 3

# --- 崩溃栈可读性：只停止改名，压缩与优化照常 ------------------
# -dontobfuscate 只禁止重命名，R8 的 tree-shaking / 内联 / 类合并全部保留
#想恢复混淆：把下面 -dontobfuscate 一行注释掉即可。
-dontobfuscate
# 保留真实文件名 + 行号，配合未混淆的类名，崩溃栈可直接读。
-keepattributes SourceFile,LineNumberTable

# --- Gson 序列化 ----------------------------------------------
# Signature：TypeToken 靠它保留泛型签名，缺了会丢类型
# *Annotation*：@SerializedName 靠它保留运行期注解
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.haooz.chedule.campus.power.AcDashboardCache { *; }
-keep class com.haooz.chedule.campus.power.AcDevice { *; }
-keep class com.haooz.chedule.campus.power.AcDeviceDetails { *; }
-keep class com.haooz.chedule.campus.power.AcState { *; }
-keep class com.haooz.chedule.campus.power.AcUsagePoint { *; }
-keep class com.haooz.chedule.campus.power.AcRecharge { *; }
-keep class com.haooz.chedule.campus.power.AcRechargePage { *; }
-keep enum com.haooz.chedule.campus.power.AcGranularity { *; }
-keep class com.haooz.chedule.campus.power.DormDashboard { *; }
-keep class com.haooz.chedule.campus.power.DormMeterReading { *; }
-keep class com.haooz.chedule.campus.power.DormMonthBill { *; }
-keep class com.haooz.chedule.campus.power.DormDailyUsage { *; }

# Gson 反射读写的数据类，字段名不可被混淆
-keep class com.haooz.chedule.data.Course { <fields>; }
-keep class com.haooz.chedule.data.TimeConfig { <fields>; }
# 搭配外观快照与特殊时段块（嵌套在 TimeConfig 内）
-keep class com.haooz.chedule.data.CombinationStyle { <fields>; }
-keep class com.haooz.chedule.data.SpecialBlock { <fields>; }
-keep class com.haooz.chedule.data.SpecialItem { <fields>; }
# Gson 枚举按 name() 写入 / valueOf() 读回
-keep class com.haooz.chedule.data.CardContentAlignment { <fields>; }
-keep class com.haooz.chedule.data.CardTextColor { <fields>; }
-keep class com.haooz.chedule.data.CardRefractionLevel { <fields>; }

# 以下三类不需要自己写规则，对应 AAR 已内置 consumer rules，重复声明只会额外
# 禁止重命名、削弱优化（已用真机验证）：
#   - gson:          -keep,allowobfuscation class * extends com.google.gson.reflect.TypeToken
#   - lifecycle:     -keepclassmembers,allowobfuscation class * extends AndroidViewModel
#                    { <init>(android.app.Application); }
#   - AGP 默认:      -keepclassmembers enum * { values(); valueOf(); }
#   - AGP 默认:      -keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }

# --- Kotlin ---------------------------------------------------
# Kotlin when 映射枚举，保留其字段（Kotlin 2.4 仍会生成 $WhenMappings）
-keepclassmembers class **$WhenMappings { <fields>; }

# --- Shizuku（确需 keep：走反射调用）---------------------------
# ShizukuManager 用 Class.forName("rikka.shizuku.Shizuku")
#   .getDeclaredMethod("newProcess", ...) 反射调用，R8 无法解析该方法名
-keep class rikka.shizuku.** { *; }
-keep class rikka.sui.** { *; }
-dontwarn rikka.shizuku.**
-dontwarn rikka.sui.**
# PrivilegedServiceImpl 通过 ComponentName(name) 绑定到 Shizuku 进程，
# IPrivilegedService.Stub 的 Binder 协议依赖类名
-keep class com.haooz.chedule.shizuku.** { *; }

# --- 超级岛通知 ---
# isIslandSupported() 反射调用 android.os.SystemProperties；
# sendIslandNotification() 构建 miui.focus.param 焦点通知 extras
-keep class com.haooz.chedule.reminder.IslandNotificationHelper { *; }
-keep class com.haooz.chedule.reminder.IslandExpandReceiver { *; }

# --- 教务导入 ---
# AndroidBridge 的 @JavascriptInterface 方法由 WebView 按方法名反射调用
# （AGP 默认规则已覆盖 @JavascriptInterface；这里保留是为了同时固定其内部
#   JsonModel 嵌套类的字段名，Gson 靠字段名反序列化）
-keep class com.haooz.chedule.ui.web.AndroidBridge { *; }
-keep class com.haooz.chedule.ui.web.AndroidBridge$* { <fields>; }
# 这些类通过 Gson 反射解析，字段名不可被混淆
-keep class com.haooz.chedule.data.school.SchoolIndexData { <fields>; }
-keep class com.haooz.chedule.data.school.SchoolData { <fields>; }
-keep class com.haooz.chedule.data.school.AdapterData { <fields>; }

# --- WakeUp / 星链 口令导入（课表导入页）---
# 这些类实际位于 ui.utils 包（ScheduleImport.kt），不在 data 包；
# 之前规则误写成 com.haooz.chedule.data.* 一条都没匹配上，
# R8 把 WakeUpHeadlessBridge 的嵌套 Gson 模型（ImportCourseJson/ConfigJson/
# TimeSlotJson）整个删除，release 导入必挂（debug 不受影响）。
# WakeUpHeadlessBridge：无界面 WebView 的 @JavascriptInterface，按方法名反射
-keep class com.haooz.chedule.ui.utils.WakeUpHeadlessBridge { *; }
# 嵌套 Gson 模型：字段名无 @SerializedName，必须 keep 字段
-keep class com.haooz.chedule.ui.utils.WakeUpHeadlessBridge$* { <fields>; }
# 星链 HTTP 响应等 Gson 模型（含 @SerializedName，仍 keep 字段更稳）
-keep class com.haooz.chedule.ui.utils.ThirdPartyShareImporter$* { <fields>; }
-keep class com.haooz.chedule.ui.utils.ThirdPartyCourse { <fields>; }
-keep class com.haooz.chedule.ui.utils.ThirdPartySharePayload { <fields>; }
-keep class com.haooz.chedule.ui.utils.ThirdPartyTimeSlot { <fields>; }

# ============================================================
# 【0.1.1 热修】启动闪退：R8 把存储层类合并/消除导致启动链断裂
# 现象：0.1.0 release 点开瞬间闪退、主页不可见；同代码 debug（无 R8）结构完整。
# 静态证据（0.1.0 release dex / usage.txt）：
#   - AndroidSqlBackend 整类被 R8 水平合并进无关的第三方类
#     com.xiaomi.xms.wearable.t.f（带 $r8$classId 的合成合并类），类名在 dex 中消失；
#   - SqliteStorage 被改成 abstract + 静态成员，store()/courseRows()/
#     qingdanDatabase() 等公开方法被消除（靠内联改写调用点）；
#   - NexioDatabase 接口的 getQingdanQueries()/getScheduleQueries() 被删除。
# 而 Application.onCreate 同步链（LegacyStorageMigration → AppStorage →
# SqliteStorage → AndroidSqlBackend → SqlDriverBackend 开库）正好全程依赖这层，
# 任一处改写不一致就是 NoClassDefFoundError/AbstractMethodError 级别的秒崩。
# 处理：第一方代码与玻璃/UI 库整体 keep，禁止 R8 对其裁剪/合并/消除；
# 第三方库（Compose、SQLDelight 运行时等）照常压缩。APK 会变大，0.1.1 以能打开优先。
-keep class com.haooz.chedule.** { *; }
-keep class com.haooz.softglass.** { *; }
-keep class com.haooz.nexioui.** { *; }
# ============================================================

# ============================================================
# 已删除的死规则（匹配不到任何类，删除后 APK 字节数不变，仅作记录避免被"补"回来）：
#   -keep class org.eclipse.jgit.**              JGit 已不在依赖里，代码 0 引用
#   -keep class com.googlecode.javaewah.**       同上
#   -dontwarn java.lang.management.**
#   -dontwarn javax.management.**                这三条原本只为 JGit 的 JDK 可选依赖
#   -dontwarn org.ietf.jgss.**
#   -keep class com.xzakota.hyper.notification.** 超级岛已改自建 miui.focus.param extras
#   -dontwarn com.xzakota.hyper.notification.**
# ============================================================
