package com.haooz.chedule.ui.navigation

/**
 * 应用内子页路由表（单宿主 + 显式路由；iOS 无 Activity，导航状态不能活在 Android back stack 里）。
 *
 * ⚠ [id] 是持久化契约（`rememberSaveable` 进程/配置重建用）：已发布路由的 id 不要改，否则多任务切换回来会落回首页；改 id 必须写迁移。
 *
 * ⚠ 主界面（今日 / 课表）不在此处：它是常驻底座、不参与 save/restore，在此加路由会让非 saveable
 * 状态（`remember { mutableStateOf }`）丢失。要加主 tab 改 `CourseScheduleApp` 的 pager。
 * 例外是 [Settings]（2026-10 起）：它是二级页而不是主 tab，页内状态全是临时 UI 态，出栈销毁无妨。
 */
sealed interface AppRoute {

    /** 持久化标识。已发布的 id 不要改（见接口 KDoc）。 */
    val id: String

    /** 设置（原主 pager 第三页，现为二级页）。 */
    data object Settings : AppRoute {
        override val id: String get() = "settings"
    }

    /** 课程表。 */
    data object ScheduleSettings : AppRoute {
        override val id: String get() = "schedule_settings"
    }

    /** 天气详情页（今日卡天气行的入口）。 */
    data object Weather : AppRoute {
        override val id: String get() = "weather"
    }

    /** 关于页。 */
    data object About : AppRoute {
        override val id: String get() = "about"
    }

    /** 更新日志。 */
    data object Changelog : AppRoute {
        override val id: String get() = "changelog"
    }

    /** 开源协议全文。 */
    data object License : AppRoute {
        override val id: String get() = "license"
    }

    /** 隐私政策全文。 */
    data object PrivacyPolicy : AppRoute {
        override val id: String get() = "privacy_policy"
    }

    /** 应用个性化。 */
    data object PreferenceSettings : AppRoute {
        override val id: String get() = "preference_settings"
    }

    /** 更新。 */
    data object UpdateSettings : AppRoute {
        override val id: String get() = "update_settings"
    }

    /** 更新设置（更新通道 / 下载源）。 */
    data object UpdatePreferences : AppRoute {
        override val id: String get() = "update_preferences"
    }

    /** 问题反馈（「问题反馈」）。 */
    data object Communication : AppRoute {
        override val id: String get() = "communication"
    }


    /** 捐赠支持（「捐赠支持」）。 */
    data object AppreciateAuthor : AppRoute {
        override val id: String get() = "appreciate_author"
    }

    /** 备份与同步。 */
    data object ScheduleBackup : AppRoute {
        override val id: String get() = "schedule_backup"
    }

    /** 导入导出（顶部胶囊切换）。 */
    data object ImportExport : AppRoute {
        override val id: String get() = "import_export"
    }

    /** AI 文本导入（「AI 文本导入」）。 */
    data object AiImport : AppRoute {
        override val id: String get() = "ai_import"
    }

    /**
     * AI 教务导入（模型自己读页面、打接口、写适配脚本）。
     *
     * 与 [AiImport] 不是一回事：那个是「你把 AI 的输出粘进来，本地解析」，
     * 这个是「模型在教务网页里现场做适配」。
     */
    data object AiEduImport : AppRoute {
        override val id: String get() = "ai_edu_import"
    }

    /** AI 教务导入第一步：输入教务网址（平板内嵌右栏；确定后跳全屏 [AiEduImport]）。 */
    data object AiEduUrlEntry : AppRoute {
        override val id: String get() = "ai_edu_url_entry"
    }

    /** AI 教务导入历史：AI 写过的每一版脚本。 */
    data object AiEduImportHistory : AppRoute {
        override val id: String get() = "ai_edu_import_history"
    }

    /** AI 教务导入的课程预览：确认后写入课表（草稿经 `AiEduPreviewHolder` 传入）。 */
    data object AiEduPreview : AppRoute {
        override val id: String get() = "ai_edu_preview"
    }

    /** 桌面小部件引导（「桌面小部件」）。 */
    data object WidgetIntro : AppRoute {
        override val id: String get() = "widget_intro"
    }

    /** AI 功能（「AI 功能」）。 */
    data object AiFeatures : AppRoute {
        override val id: String get() = "ai_features"
    }

    /** MCP 服务（「AI 功能」页顶部的入口）：把课表以只读工具暴露给手机上的 AI 助手。 */
    data object McpService : AppRoute {
        override val id: String get() = "mcp_service"
    }

    /** 课程提醒（「课程提醒」）。 */
    data object CourseReminder : AppRoute {
        override val id: String get() = "course_reminder"
    }

    /** 节假日与调休（「节假日与调休」）。 */
    data object HolidaySettings : AppRoute {
        override val id: String get() = "holiday_settings"
    }

    /** WebDAV 云同步。 */
    data object WebDavSettings : AppRoute {
        override val id: String get() = "webdav_settings"
    }

    /** 上课时间（「上课时间」）。 */
    data object CourseTimeSettings : AppRoute {
        override val id: String get() = "course_time_settings"
    }

    /** 课程管理（「课程管理」）。 */
    data object CourseManage : AppRoute {
        override val id: String get() = "course_manage"
    }

    /**
     * 教务系统导入 —— 学校/适配器选择。页面本体见 `ui/screens/EducationalImportScreen.kt`。
     */
    data object EducationalImport : AppRoute {
        override val id: String get() = "educational_import"
    }

    /**
     * 教务导入的网页导入页：选完学校/适配器后从右侧推入（独立一层，返回先回选择页）。
     * 选中项经 `EduImportSelection` 传递：路由只有稳定 id，没有参数通道。
     */
    data object WebImport : AppRoute {
        override val id: String get() = "web_import"
    }

    /** 应用内反馈（提交 Bug / 功能建议，替代原来的腾讯文档外链）。 */
    data object Feedback : AppRoute {
        override val id: String get() = "feedback"
    }

    /** 我的反馈（按 device_id + 可选邮箱查历史提交与状态时间线）。 */
    data object FeedbackHistory : AppRoute {
        override val id: String get() = "feedback_history"
    }

    /** 开发进度（后端维护的 roadmap，App 只读）。 */
    data object FeedbackRoadmap : AppRoute {
        override val id: String get() = "feedback_roadmap"
    }

    // ── 清单 fork（0.3.0 搬家）新增路由：清单自有页面进原宿主路由栈 ──────────
    // id 是持久化契约（栈的 save/restore 靠它还原），只能新增、永不改旧值。

    /** 清单「我的」页（底栏圆钮入口）。 */
    data object QingdanMine : AppRoute {
        override val id: String get() = "qingdan_mine"
    }

    /**
     * 清单设置页（0.4.2 设置融合，取代自研外观页 QingdanAppearance）：
     * 收纳清单独有设置（任务提醒/滑动操作/底栏手势/快捷菜单），入口在
     * 设置主页与「我的」页。旧 id "qingdan_appearance" 就此退役——栈恢复
     * 遇到它时 fromId 返回 null 由调用方兜底（外观页本就只从「我的」页
     * 一级进入，栈里至多是顶层一帧）。
     */
    data object QingdanSettings : AppRoute {
        override val id: String get() = "qingdan_settings"
    }

    /** 全部清单管理页（独立入口；页签内也有同页浮层）。 */
    data object QingdanLists : AppRoute {
        override val id: String get() = "qingdan_lists"
    }

    /** 专注计时页（动作入口，不占页签）。 */
    data object QingdanFocus : AppRoute {
        override val id: String get() = "qingdan_focus"
    }

    // ── 清单 fork（0.4.0）新增路由：视图页与工具页 ──────────────

    /** 四象限视图（重要 × 紧急，拖动落格自动改属性）。 */
    data object QingdanQuadrant : AppRoute {
        override val id: String get() = "qingdan_quadrant"
    }

    /** 看板视图（按清单分列，跨列拖动改归属）。 */
    data object QingdanKanban : AppRoute {
        override val id: String get() = "qingdan_kanban"
    }

    /** 时间线视图（按日期纵轴）。 */
    data object QingdanTimeline : AppRoute {
        override val id: String get() = "qingdan_timeline"
    }

    /** 垃圾桶（软删任务的恢复/彻底删除）。 */
    data object QingdanTrash : AppRoute {
        override val id: String get() = "qingdan_trash"
    }

    /** 习惯与倒数日。 */
    data object QingdanHabits : AppRoute {
        override val id: String get() = "qingdan_habits"
    }

    /** 任务模板管理。 */
    data object QingdanTemplates : AppRoute {
        override val id: String get() = "qingdan_templates"
    }

    /** 专注统计与成就值。 */
    data object QingdanStats : AppRoute {
        override val id: String get() = "qingdan_stats"
    }

    /** 数据管理（0.5.8）：全量备份/导入恢复/自动备份/快照回滚/存储清理收口页。 */
    data object QingdanData : AppRoute {
        override val id: String get() = "qingdan_data"
    }

    /** 教务服务 hub（0.6.0，临沂大学正方）：模块注册表入口区，后续模块在此扩展。 */
    data object QingdanEdu : AppRoute {
        override val id: String get() = "qingdan_edu"
    }

    /** 成绩查询（0.6.0）：正方 cjcx_cxXsgrcj 取全分页 + 筛选 + 学期分组。 */
    data object QingdanEduGrades : AppRoute {
        override val id: String get() = "qingdan_edu_grades"
    }

    /** 教务账号（0.6.0）：本机 Keystore 加密保存 + 自动登录开关。 */
    data object QingdanEduAccount : AppRoute {
        override val id: String get() = "qingdan_edu_account"
    }

    /** 考试信息（0.6.2）：套用自带导入网页外壳，页面内同源取数 + 原生渲染。 */
    data object QingdanEduExams : AppRoute {
        override val id: String get() = "qingdan_edu_exams"
    }

    /** 考试（0.8.x 派活清单 §四）：考试大本营（独立实体：教务同步/手动/AI 三类来源）。 */
    data object QingdanExam : AppRoute {
        override val id: String get() = "qingdan_exam"
    }

    /** 教务实验室（0.6.6）：抓取教务页面结构/接口清单，用于把功能逐个本机化。 */
    data object QingdanEduLab : AppRoute {
        override val id: String get() = "qingdan_edu_lab"
    }

    /** 手动登录（0.6.8）：把教务网页原样打开，由用户自己在里面走一遍登录。 */
    data object QingdanEduLogin : AppRoute {
        override val id: String get() = "qingdan_edu_login"
    }

    /** 学业分析（0.6.7）：学业情况查询的学分树 → 毕业进度与缺口预测。 */
    data object QingdanEduAcademic : AppRoute {
        override val id: String get() = "qingdan_edu_academic"
    }

    /** 宿舍电费（0.7.2）：电精灵免登录链路，级联选房 + 表号直查。 */
    data object DormPower : AppRoute {
        override val id: String get() = "dorm_power"
    }

    /** 快递模块（0.8.0）：二级界面，自带底栏三页签（身份码 / 包裹 / 我的）。 */
    data object Express : AppRoute {
        override val id: String get() = "express"
    }

    /** 空调电费（0.7.2）：管理源 openid 链路，多设备 + 四粒度用量。 */
    data object AcPower : AppRoute {
        override val id: String get() = "ac_power"
    }

    /** 洗澡（0.6.3）：趣智校园账号的余额 / 设备 / 用水状态（只读，不开关阀）。 */
    data object QingdanShower : AppRoute {
        override val id: String get() = "qingdan_shower"
    }

    /** 首页组件（IA Step 2）：选择显示/隐藏 + 排序，持久化。 */
    data object QingdanHomeCards : AppRoute {
        override val id: String get() = "qingdan_home_cards"
    }

    /** 六步初始化向导（Android 专有页面，入口：冷启动与设置页「重新运行」）。 */
    data object CampusWizard : AppRoute {
        override val id: String get() = "campus_wizard"
    }

    /** 编辑资料（昵称 + 头像）：入口在「我的」页身份卡。 */
    data object ProfileEdit : AppRoute {
        override val id: String get() = "profile_edit"
    }

    companion object {
        /** 按 [id] 还原路由；未知 id 返回 null（版本回退/脏数据时由调用方兜底）。 */
        fun fromId(id: String): AppRoute? = when (id) {
            Settings.id -> Settings
            ScheduleSettings.id -> ScheduleSettings
            Weather.id -> Weather
            About.id -> About
            Changelog.id -> Changelog
            License.id -> License
            PrivacyPolicy.id -> PrivacyPolicy
            PreferenceSettings.id -> PreferenceSettings
            UpdateSettings.id -> UpdateSettings
            UpdatePreferences.id -> UpdatePreferences
            Communication.id -> Communication
            AppreciateAuthor.id -> AppreciateAuthor
            ScheduleBackup.id -> ScheduleBackup
            ImportExport.id -> ImportExport
            AiImport.id -> AiImport
            AiEduImport.id -> AiEduImport
            AiEduUrlEntry.id -> AiEduUrlEntry
            AiEduImportHistory.id -> AiEduImportHistory
            AiEduPreview.id -> AiEduPreview
            WidgetIntro.id -> WidgetIntro
            AiFeatures.id -> AiFeatures
            McpService.id -> McpService
            CourseReminder.id -> CourseReminder
            HolidaySettings.id -> HolidaySettings
            WebDavSettings.id -> WebDavSettings
            CourseTimeSettings.id -> CourseTimeSettings
            CourseManage.id -> CourseManage
            EducationalImport.id -> EducationalImport
            WebImport.id -> WebImport
            Feedback.id -> Feedback
            FeedbackHistory.id -> FeedbackHistory
            FeedbackRoadmap.id -> FeedbackRoadmap
            QingdanMine.id -> QingdanMine
            QingdanSettings.id -> QingdanSettings
            QingdanLists.id -> QingdanLists
            QingdanFocus.id -> QingdanFocus
            QingdanQuadrant.id -> QingdanQuadrant
            QingdanKanban.id -> QingdanKanban
            QingdanTimeline.id -> QingdanTimeline
            QingdanTrash.id -> QingdanTrash
            QingdanHabits.id -> QingdanHabits
            QingdanTemplates.id -> QingdanTemplates
            QingdanStats.id -> QingdanStats
            QingdanData.id -> QingdanData
            QingdanEdu.id -> QingdanEdu
            QingdanEduGrades.id -> QingdanEduGrades
            QingdanEduAccount.id -> QingdanEduAccount
            QingdanEduExams.id -> QingdanEduExams
            QingdanExam.id -> QingdanExam
            QingdanEduLab.id -> QingdanEduLab
            QingdanEduAcademic.id -> QingdanEduAcademic
            QingdanEduLogin.id -> QingdanEduLogin
            QingdanShower.id -> QingdanShower
            DormPower.id -> DormPower
            AcPower.id -> AcPower
            Express.id -> Express
            QingdanHomeCards.id -> QingdanHomeCards
            CampusWizard.id -> CampusWizard
            ProfileEdit.id -> ProfileEdit
            else -> null
        }
    }
}
