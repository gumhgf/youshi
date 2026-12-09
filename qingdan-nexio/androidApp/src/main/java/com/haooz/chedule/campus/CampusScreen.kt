// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.campus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.chedule.ui.components.EmptyState
import com.haooz.chedule.ui.components.text.miuix.Text
import com.haooz.chedule.ui.navigation.AppRoute
import com.haooz.chedule.ui.navigation.LocalAppRouter
import com.haooz.chedule.ui.utils.AppStyleSettings
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop

/**
 * 校园页（0.6.33 骨架）。
 *
 * 只做「入口聚合 + 占位」，不搬任何现有实现：
 * - 学习组：成绩 / 考试 / 空闲教室 / 体测 / 学业分析走既有教务路由，抢课占位；
 * - 生活组：洗澡走既有路由，电费/座位/洗衣占位；
 * - 账号与实验组：会话管理、教务实验室走既有路由。
 *
 * 风格约定（照组件库盘点 checklist）：页面**不判断**玻璃/极简，也不手搓配色与圆角；
 * 一律由 [Card] / [SmallTitle] / [ArrowPreference] / [EmptyState] 内部各自分支。
 * 玻璃采样：内容区录制由宿主通过 [contentRecordModifier] 注入（与清单页同款，
 * 见 0.6.31 的自引用修复——不在页内新建采样层）。
 *
 * @param hostBackdrop 宿主采样层，预留给页内浮层（本期无浮层，占位保留）。
 * @param contentRecordModifier 内容区录制修饰符；无材质档下宿主传 [Modifier]。
 */
@Composable
fun CampusScreen(
    @Suppress("UNUSED_PARAMETER") hostBackdrop: GlassBackdrop,
    contentRecordModifier: Modifier = Modifier,
) {
    val router = LocalAppRouter.current
    val scheme = NexioTheme.colorScheme

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(contentRecordModifier)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.Top,
        ) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "校园",
                color = scheme.onSurface,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))

            // ── 学习 ───────────────────────────────────────────────────────
            SmallTitle("学习")
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(0.dp),
                colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
            ) {
                ArrowPreference(
                    title = "成绩查询",
                    summary = "按学期查看成绩、学分与绩点",
                    onClick = { router.navigate(AppRoute.QingdanEduGrades) },
                )
                ArrowPreference(
                    title = "考试信息",
                    summary = "考试安排与考场",
                    onClick = { router.navigate(AppRoute.QingdanEduExams) },
                )
                ArrowPreference(
                    title = "空闲教室",
                    summary = "空闲教室查询（即将推出）",
                    enabled = false,
                )
                ArrowPreference(
                    title = "体测成绩",
                    summary = "体质测试成绩（即将推出）",
                    enabled = false,
                )
                ArrowPreference(
                    title = "学业分析",
                    summary = "毕业学分进度、缺口预测",
                    onClick = { router.navigate(AppRoute.QingdanEduAcademic) },
                )
                ArrowPreference(
                    title = "抢课",
                    summary = "选课与抢课（即将推出）",
                    enabled = false,
                )
            }

            // ── 生活 ───────────────────────────────────────────────────────
            Spacer(Modifier.height(8.dp))
            SmallTitle("生活")
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(0.dp),
                colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
            ) {
                ArrowPreference(
                    title = "洗澡",
                    summary = "趣智校园 · 余额与用水状态（只读）",
                    onClick = { router.navigate(AppRoute.QingdanShower) },
                )
            }
            Spacer(Modifier.height(10.dp))
            EmptyState(
                title = "即将推出",
                description = "宿舍电费 · 空调电费 · 图书馆座位 · 洗衣",
            )

            // ── 账号与实验 ──────────────────────────────────────────────────
            Spacer(Modifier.height(8.dp))
            SmallTitle("账号与实验")
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(0.dp),
                colors = CardDefaults.defaultColors(scheme.surfaceContainerHigh, scheme.onSurface),
            ) {
                ArrowPreference(
                    title = "教务会话管理",
                    summary = "退出登录 / 清理旧的已保存账号",
                    onClick = { router.navigate(AppRoute.QingdanEduAccount) },
                )
                ArrowPreference(
                    title = "教务实验室",
                    summary = "抓取教务页面结构，用于分析教务全部功能",
                    onClick = { router.navigate(AppRoute.QingdanEduLab) },
                )
            }

            // 底栏浮起，留出滚动余量
            Spacer(Modifier.height(96.dp))
        }
    }
}