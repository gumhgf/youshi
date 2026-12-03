package com.haooz.chedule.ui.activities.classschedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.chedule.data.model.Course
import com.haooz.chedule.data.model.SpecialBlock
import com.haooz.chedule.ui.components.text.LocalTextMotionInstant
import com.haooz.chedule.ui.components.text.material.Text as Text
import com.haooz.chedule.ui.theme.scheduleAccentColor
import com.haooz.nexioui.dotmatrix.PixelText
import com.haooz.nexioui.theme.LocalNexioMinimalStyle
import com.haooz.nexioui.theme.NexioTheme

/** 左侧时间列宽度。横带需要留出同样宽度才能与 [DayColumn] 逐列对齐。 */
@Composable
fun scheduleSectionColumnWidth(isTablet: Boolean): Dp = if (isTablet) 56.dp else 36.dp

/**
 * 课表左侧节次时间列。
 *
 * [currentSectionProvider] 以 lambda 传入，让「当前节次」在列内订阅，避免整页网格重组；
 * [grid] 由页面层共享，独立使用时可留空自算。
 */
@Composable
fun SectionColumn(
    totalSections: Int = 11,
    morningSections: Int = 4,
    afternoonSections: Int = 4,
    eveningSections: Int = 3,
    sectionTimes: Map<Int, String> = Course.defaultSectionTimes,
    sectionNames: Map<Int, String> = emptyMap(),
    specialBlocks: List<SpecialBlock> = emptyList(),
    grid: SpecialGridLayout? = null,
    cardHeightPerSection: Float = 54f,
    showBreakDividers: Boolean = true,
    currentSectionProvider: (() -> Int)? = null,
    isTablet: Boolean = false,
    /** 节次列时刻缩放（0.5.5，「自定义」面板滑杆）：只缩放起止时刻字号，节次号不吃。 */
    sectionTimeScale: Float = 1f,
    modifier: Modifier = Modifier,
) {
    val currentSection = currentSectionProvider?.invoke() ?: -1
    val timePairs = remember(sectionTimes, totalSections) {
        (1..totalSections).map { section ->
            val raw = sectionTimes[section] ?: Course.defaultSectionTimes[section] ?: ""
            val parts = raw.split("-")
            (parts.firstOrNull() ?: "") to (parts.lastOrNull() ?: "")
        }
    }

    val effectiveGrid = grid ?: remember(
        totalSections, morningSections, afternoonSections, eveningSections,
        specialBlocks, sectionTimes, cardHeightPerSection, showBreakDividers,
    ) {
        computeSpecialGridLayout(
            morningSections = morningSections,
            afternoonSections = afternoonSections,
            eveningSections = eveningSections,
            specialBlocks = specialBlocks,
            sectionTimes = sectionTimes,
            cardHeightPerSection = cardHeightPerSection,
            dividerGap = if (showBreakDividers) 24 else 0,
        )
    }

    val sectionWidth = scheduleSectionColumnWidth(isTablet)

    // 时间列是静态标签：整列关掉文字动效机器，省下 节次数×3 个动画循环
    CompositionLocalProvider(LocalTextMotionInstant provides true) {
        Box(
            modifier = modifier
                .width(sectionWidth)
                .height(effectiveGrid.totalHeight.toInt().dp)
        ) {
            for (section in 1..totalSections) {
                SectionItem(
                    section = section,
                    timePairs = timePairs,
                    grid = effectiveGrid,
                    cardHeightPerSection = cardHeightPerSection,
                    currentSection = currentSection,
                    sectionNames = sectionNames,
                    sectionTimeScale = sectionTimeScale,
                )
            }
            effectiveGrid.specialBands.forEach { band ->
                SpecialTimeLabel(
                    startTime = band.startTime,
                    endTime = band.endTime,
                    top = band.top,
                    height = band.height,
                    sectionWidth = sectionWidth,
                    sectionTimeScale = sectionTimeScale,
                )
            }
        }
    }
}

@Composable
private fun SectionItem(
    section: Int,
    timePairs: List<Pair<String, String>>,
    grid: SpecialGridLayout,
    cardHeightPerSection: Float,
    currentSection: Int,
    sectionNames: Map<Int, String>,
    sectionTimeScale: Float = 1f,
) {
    val (startTime, endTime) = timePairs[section - 1]
    val isCurrent = section == currentSection
    val highlightColor = scheduleAccentColor()
    val onSurfaceColor = NexioTheme.colorScheme.onSurface
    val onSurfaceVariantColor = NexioTheme.colorScheme.onSurfaceVariantActions
    val baseBody2 = NexioTheme.textStyles.body2
    val baseFootnote2 = NexioTheme.textStyles.footnote2

    val customName = sectionNames[section]
    val sectionStyle = remember(isCurrent, baseBody2) {
        baseBody2.copy(fontWeight = if (isCurrent) FontWeight.Medium else FontWeight.Normal)
    }
    // 自定义名称用小号 Medium，避免超出列宽
    val nameStyle = if (customName != null) {
        sectionStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium)
    } else {
        sectionStyle
    }
    // 0.5.5：时刻字号 = 基准 10sp × 用户缩放（「自定义」面板「节次时间
    // 缩放」80%~150%）；节次号字号（15sp 像素字 / nameStyle）不吃缩放。
    val timeStyle = remember(baseFootnote2, sectionTimeScale) {
        baseFootnote2.copy(fontSize = 10.sp * sectionTimeScale)
    }
    val timeFontSize = 10.sp * sectionTimeScale

    // 极简（0.5.4）：节次号与起止时刻走方点像素字（5×7 字模）；自定义
    // 中文节次名（如「早读」）没有字模，保留普通字体。颜色口径不变。
    val minimalSection = LocalNexioMinimalStyle.current
    val numberColor = if (isCurrent) highlightColor else onSurfaceColor
    val timeColor = if (isCurrent) highlightColor else onSurfaceVariantColor
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(cardHeightPerSection.dp)
            .offset(y = (grid.sectionTop[section] ?: 0f).toInt().dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (minimalSection && customName == null) {
            PixelText(text = section.toString(), color = numberColor, fontSize = 15.sp)
        } else {
            Text(
                text = customName ?: section.toString(),
                style = nameStyle,
                color = numberColor,
                textAlign = TextAlign.Center,
            )
        }
        if (minimalSection) {
            PixelText(text = startTime, color = timeColor, fontSize = timeFontSize)
            // 0.5.5 重叠修复：PixelText 行高恰等于字号（7 格字模上下两行
            // 数字笔画占满首尾行），两行直叠时间距为 0、观感挤压粘连
            // （用户截图）；补 2dp 行距。150% 上限时总高 = 节次号 15 +
            // 时刻 15 + 行距 2 + 时刻 15 = 47dp，仍小于默认节槽 54dp，
            // 不溢出相邻节次。玻璃 Text 自带行高内边距、无此问题，不加。
            Spacer(Modifier.height(2.dp))
            PixelText(text = endTime, color = timeColor, fontSize = timeFontSize)
        } else {
            Text(
                text = startTime,
                style = timeStyle,
                color = timeColor,
                textAlign = TextAlign.Center,
            )
            Text(
                text = endTime,
                style = timeStyle,
                color = timeColor,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SpecialTimeLabel(
    startTime: String,
    endTime: String,
    top: Float,
    height: Float,
    sectionWidth: Dp,
    sectionTimeScale: Float = 1f,
) {
    val baseFootnote2 = NexioTheme.textStyles.footnote2
    // 特殊时间带与节次列同列同类文字，一并吃「节次时间缩放」（0.5.5）。
    val timeStyle = remember(baseFootnote2, sectionTimeScale) {
        baseFootnote2.copy(fontSize = 10.sp * sectionTimeScale)
    }
    val timeFontSize = 10.sp * sectionTimeScale
    val timeColor = NexioTheme.colorScheme.onSurfaceVariantActions
    Box(
        modifier = Modifier
            .width(sectionWidth)
            .height(height.dp)
            .offset(y = top.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (LocalNexioMinimalStyle.current) {
                PixelText(text = startTime, color = timeColor, fontSize = timeFontSize)
                Spacer(Modifier.height(2.dp))
                PixelText(text = endTime, color = timeColor, fontSize = timeFontSize)
            } else {
                Text(text = startTime, style = timeStyle, color = timeColor, textAlign = TextAlign.Center)
                Text(text = endTime, style = timeStyle, color = timeColor, textAlign = TextAlign.Center)
            }
        }
    }
}
