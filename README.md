<div align="center">

<img src="docs/picture/app-icon.png" width="120" alt="有事" />

# 有事

**本地优先的清单 + 课表 + 校园生活应用**

清单、课表、校园三块在一个应用里打通；数据默认只存在本机。

[![License](https://img.shields.io/badge/license-AGPL--3.0--only-blue?style=flat-square)](qingdan-nexio/LICENSE)
[![Platform](https://img.shields.io/badge/platform-Android%2026%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](README.md#构建方法)
[![Version](https://img.shields.io/badge/version-0.7.2-informational?style=flat-square)](qingdan-nexio/BUILD-NOTES.md)
[![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](README.md#项目结构)

</div>

---

## 这是什么

「有事」是一个 Android 端的个人效率应用：以**清单/任务**为主入口，配一张可逐项调外观的**课表**，再加一个把校园服务（教务、洗澡、宿舍电费、空调电费）收在一处的**校园页**。设计与实现基于开源项目 [NexioSchedule](https://github.com/HaoZai000/NexioSchedule) 二次开发。

## 功能

| 模块 | 能力 |
|---|---|
| **清单与任务** | 任务/子任务、标签、优先级、清单分组、看板/四象限/时间线视图、习惯与打卡、专注计时、提醒、回收站、全量备份与导入恢复 |
| **课表** | 周视图与时间轴双视图、单双周/调课/特殊课程、周次跳转、课程提醒、课表导入（文件/分享/教务） |
| **校园页** | 学习/生活两段：教务入口聚合、洗澡、宿舍电费、空调电费；身份头 + 模块瓷砖 |
| **教务** | 临沂大学正方教务：网页登录（手动/自动）、成绩查询、考试信息、学业分析、教务实验室 |
| **电费与洗澡** | 宿舍电费（电精灵免登录链路：楼栋→楼层→房间级联、表号直查余额/月账单/日明细）；空调电费（管理源 openid：剩余电量、时/日/月/年用量、充值记录）；洗澡（趣智校园：余额与用水状态、BLE 开关水）。**以上均为临沂大学专用适配，其他学校不一定可用。** |
| **双风格外观** | 「玻璃」与「极简线框」两套风格包，圆角/材质/导航栏圆角多档可调；另有动态取色 |

> 电费与部分校园功能仍在完善中，界面与数据口径可能调整。

## 界面截图

<!--
截图占位：后续补图时，把图片放到 docs/picture/screenshots/ 下，然后在下面按此格式逐张替换。

| 今日 | 清单 |
|---|---|
| ![今日](docs/picture/screenshots/today.png) | ![清单](docs/picture/screenshots/tasks.png) |

截图规范（本项目约定）：只放应用内截图或已脱敏的示意，不放手机相册里的原始截图；不含个人信息、账号、余额等真实数据。
-->

_截图待补。_

## 构建方法

### 环境要求

| 项 | 版本/说明 |
|---|---|
| JDK | **21**（`JAVA_HOME` 指向 JDK 21） |
| Android SDK | `ANDROID_HOME` 指向 SDK；`compileSdk = 37`、`minSdk = 26` |
| Gradle | 仓库自带 wrapper（Gradle 9.5.1） |
| 操作系统 | 本机构建在 Linux 上验证；Android Studio 直接打开根目录亦可 |

### 关键前提：本仓库是「源码复合构建」

根目录 `settings.gradle.kts` 把两个库以 **includedBuild** 方式引入，而不是从 Maven 拉二进制：

```
youshi-build/
├── nexioui/        # UI 组件库（NexioUI，本仓库内源码）
├── softglass/      # 玻璃/背景采样库（SoftGlass，本仓库内源码）
└── qingdan-nexio/  # 应用本体（androidApp / ui-shared / core / desktopApp / iosApp / harmonyApp）
```

因此**必须整体克隆**，只拷 `qingdan-nexio/` 会因找不到 `../nexioui`、`../softglass` 而失败。

### 命令

```bash
# 在仓库根目录
./gradlew :androidApp:assembleRelease        # 产物: qingdan-nexio/androidApp/build/outputs/apk/release/
./gradlew :androidApp:assembleDebug
./gradlew :core:test                          # 单元测试
```

### 本地构建注意事项

1. **签名**：release 走 `keystore.properties`（键：`RELEASE_STORE_FILE` / `RELEASE_STORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD`）。文件不存在时会回落到 debug 签名（仅用于自己装机，不能分发）。**该文件与其指向的 keystore 都不入库**。
2. **`local.properties`**：写 `sdk.dir=...`，不入库。
3. **首次构建**需要联网拉依赖（Kotlin/Compose/AndroidX）；国内网络下建议配好 Gradle 镜像。
4. **内存**：全量 release（含 R8）在 16 GB 机器上加 `--max-workers=1 -Xmx1200m` 更稳，否则可能遇到 Gradle daemon 因内存被杀。
5. **`assembleRelease` 会顺带跑 lintVital 与 R8**，耗时约 3–6 分钟；日常验证用 `assembleDebug` 更快。
6. **鸿蒙/iOS 目标默认不参与**：`ohos/`、`harmonyApp/`、`iosApp/` 需要各自的工具链，普通 Android 构建不会触碰它们。

## 项目结构

| 目录 | 作用 |
|---|---|
| `qingdan-nexio/androidApp/` | Android 宿主：Activity、路由装配、校园/教务/电费页面、桌面小组件 |
| `qingdan-nexio/ui-shared/` | 跨端共享 UI：页面、组件、主题、导航、OOBE 向导 |
| `qingdan-nexio/core/` | 数据层：SQLDelight 数据库、存储、平台能力抽象 |
| `qingdan-nexio/desktopApp/`、`iosApp/`、`harmonyApp/`、`ohos/` | 其它平台目标（非默认构建） |
| `nexioui/` | NexioUI 组件库（源码）：Card、BottomBar、SegmentedControl、BottomSheet 等 |
| `softglass/` | SoftGlass 材质库（源码）：LayerBackdrop 采样、玻璃绘制 |
| `qingdan-nexio/docs/` | 构建产物站点（`vercel.json` 部署的隐私政策/许可证页面）与设计文档 |
| `docs/` | 项目文档与规范（见 [docs/README.md](docs/README.md)） |
| `dist/` | 本地交付的安装包（**不入库**） |

## 参考与灵感来源

本项目的界面与交互不是凭空设计的，下面这些是**实际参考过**的对象，逐个说明谁是谁、参考了什么：

| 来源 | 是什么 | 参考了什么 |
|---|---|---|
| **[NexioSchedule](https://github.com/HaoZai000/NexioSchedule)**（作者 HaoZai000） | 开源课表应用，本项目的**二次开发底子** | 整个应用骨架（模块划分、设置体系、主题与导航）、课表与清单的绝大部分实现；本项目在其之上做命名、清单体系重构与校园模块新增 |
| **SchedR** | 一款校园服务类应用（校园页 / 面板 / 电费页的设计语言参考） | 校园页的「服务即模块 + 状态卡 + 卡片网格」结构、英雄卡组的组织方式、电费详情页的信息层级（主数字英雄卡 → 图表 → 记录）、常用工具面板的瓷砖与动效取向、初始化向导的分步与状态小结写法 |
| **NexioUI**（仓库内 `nexioui/`） | 本项目使用的 Compose 组件库（随源码提供） | 卡片、底栏、分段控件、底部弹层、设置行、开关等组件与动效规格；外观组件来源 |
| **SoftGlass**（仓库内 `softglass/`） | 本项目使用的玻璃/背景采样库（随源码提供） | 模糊、折射、边光与背景采样层（`LayerBackdrop`）的实现；外观组件来源 |

> 说明：上述参考均指**设计与交互口径**的借鉴，代码层面除 NexioSchedule / NexioUI / SoftGlass 三处有实际源码沿用（并按 AGPL-3.0-only 发布）外，其余仅为产品形态参考，未拷贝其代码或素材。

## 致谢与上游

本项目是**基于上游开源项目的二次开发**，不是从零开始：

- [NexioSchedule](https://github.com/HaoZai000/NexioSchedule) —— 应用骨架、课表、清单与设置体系的来源，原作者 **HaoZai000**。
- **NexioUI** —— 仓库内 `nexioui/` 即其源码，组件与动效的主要来源。
- **SoftGlass** —— 仓库内 `softglass/` 即其源码，玻璃/模糊/采样层能力来源。

上游的原 `README`、`LICENSE` 与版权声明均被保留（见 `qingdan-nexio/README.md`、`qingdan-nexio/LICENSE`）。本仓库在此基础上做的修改同样按 AGPL-3.0-only 发布。

校园模块中的教务、洗澡、电费接入属于本项目自行开发，与学校、趣智校园、管理源等第三方无隶属关系；接口使用请自行确认合规与授权。

## 许可证

- 本项目以 **AGPL-3.0-only** 发布，全文见 [`qingdan-nexio/LICENSE`](qingdan-nexio/LICENSE)。
- 第三方组件与素材的声明见 [`qingdan-nexio/THIRD-PARTY-NOTICES.md`](qingdan-nexio/THIRD-PARTY-NOTICES.md)。
- 历史与构建记录见 [`qingdan-nexio/BUILD-NOTES.md`](qingdan-nexio/BUILD-NOTES.md)。