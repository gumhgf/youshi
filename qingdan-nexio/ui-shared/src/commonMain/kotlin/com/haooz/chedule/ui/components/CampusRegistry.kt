// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.ui.components

import androidx.compose.ui.graphics.vector.ImageVector
import com.haooz.chedule.ui.navigation.AppRoute

/**
 * 模块注册表（0.7.3）：**单一数据源**。
 *
 * 校园页瓷砖、生活段英雄卡、常用工具面板三处都从这张表取，避免「瓷砖有、面板没有、
 * 卡片又一套」的三份清单各自漂移。新增模块 = 在这里加一行。
 *
 * @param id 稳定标识（持久化用，不要改）。
 * @param title 名称。
 * @param subtitle 一行用途。
 * @param icon 线框图标。
 * @param section 0=学习 1=生活（账号类不在校园页出现）。
 * @param route 点击去向；null 表示未上线（占位）。
 * @param badge 角标；null 不画。
 * @param inToolPanel 是否出现在常用工具面板的「可添加」列表。
 */
data class CampusModule(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val section: Int,
    val route: AppRoute? = null,
    val badge: String? = null,
    val inToolPanel: Boolean = true,
    /** 无路由但有动作（如新建任务走桥接请求）：同样算可用，别灰着点不了。 */
    val hasAction: Boolean = false,
) {
    val available: Boolean get() = route != null || hasAction
}

object CampusRegistry {
    const val SECTION_STUDY = 0
    const val SECTION_LIFE = 1

    val modules: List<CampusModule> = listOf(
        // ── 学习 ──
        CampusModule("grades", "成绩查询", "成绩、学分与绩点", com.haooz.nexioui.icon.MinimalIcons.Grades, SECTION_STUDY, AppRoute.QingdanEduGrades),
        CampusModule("exams", "考试", "考试安排与考场", com.haooz.nexioui.icon.MinimalIcons.Exam, SECTION_STUDY, AppRoute.QingdanExam),
        CampusModule("academic", "学业分析", "毕业学分与缺口", com.haooz.nexioui.icon.MinimalIcons.Grades, SECTION_STUDY, AppRoute.QingdanEduAcademic),
        CampusModule("classroom", "空闲教室", "查找空教室", com.haooz.nexioui.icon.MinimalIcons.Today, SECTION_STUDY, null, badge = "即将推出"),
        CampusModule("fitness", "体测成绩", "体测成绩记录", com.haooz.nexioui.icon.MinimalIcons.Exam, SECTION_STUDY, null, badge = "即将推出"),
        CampusModule("grab_course", "抢课", "选课与抢课", com.haooz.nexioui.icon.MinimalIcons.Add, SECTION_STUDY, null, badge = "即将推出"),

        // ── 生活 ──
        CampusModule("shower", "洗澡", "余额与用水", com.haooz.nexioui.icon.MinimalIcons.Water, SECTION_LIFE, AppRoute.QingdanShower),
        CampusModule("dorm_power", "宿舍电费", "余额与用量", com.haooz.nexioui.icon.MinimalIcons.Customize, SECTION_LIFE, AppRoute.DormPower),
        CampusModule("ac_power", "空调电费", "余额与用量", com.haooz.nexioui.icon.MinimalIcons.Customize, SECTION_LIFE, AppRoute.AcPower),
        CampusModule("express", "快递", "待取件与取件码", com.haooz.nexioui.icon.MinimalIcons.MoveToList, SECTION_LIFE, AppRoute.Express),
        CampusModule("library_seat", "图书馆座位", "座位预约", com.haooz.nexioui.icon.MinimalIcons.Tasks, SECTION_LIFE, null, badge = "即将推出"),
        CampusModule("laundry", "洗衣", "洗衣机状态", com.haooz.nexioui.icon.MinimalIcons.More, SECTION_LIFE, null, badge = "即将推出"),

        // ── 工具面板专用（不在瓷砖网格里）──
        CampusModule("new_task", "新建任务", "直接记一条待办", com.haooz.nexioui.icon.MinimalIcons.Add, -1, hasAction = true),
        CampusModule("add_course", "新建课程", "打开添加课程", com.haooz.nexioui.icon.MinimalIcons.Schedule, -1, hasAction = true),
    )

    fun byId(id: String): CampusModule? = modules.firstOrNull { it.id == id }

    fun ofSection(section: Int): List<CampusModule> = modules.filter { it.section == section }

    /** 工具面板「可添加」全集。 */
    fun toolCandidates(): List<CampusModule> = modules.filter { it.inToolPanel }
}
