package com.haooz.chedule.qingdan

import androidx.compose.runtime.mutableStateOf
import com.haooz.chedule.data.storage.AppStorage

/**
 * 「首页组件」的显示开关与顺序（IA Step 2）。
 *
 * 首页（今日页注入区）按这里配置的「顺序 + 启用集合」渲染卡片；被隐藏的组件仍可从
 * 「我的」页的完整功能入口进入（兜底）。配置存 AppStorage 的独立命名空间。
 *
 * 显隐采用「**记录隐藏集合**」而非启用集合：这样以后新增卡片默认就是显示的，
 * 不会因为用户早先保存过配置而被默认为隐藏。
 *
 * [revision] 是内存里的自增信号：写配置后 +1，首页组合期读它即可感知变化并重组。
 */
object QdHomeCards {

    data class Card(val id: String, val label: String, val desc: String)

    /**
     * 全部组件。顺序即默认顺序：
     * - 当日任务固定在最前（用户要求「当日任务在小部件上方」）；
     * - 洗澡/学业/快递/最近考试/习惯打卡五块是「瓷砖」，合并成一张 2×2 网格，
     *   网格里的先后与显隐就按这里的顺序走（以前这五块写死在网格里，设置改不动）。
     */
    val ALL: List<Card> = listOf(
        Card("tasks", "当日任务", "看/加/勾今天到期的任务"),
        Card("shower", "洗澡", "趣智校园余额/用水状态，点进洗澡"),
        Card("academic", "学业管理", "GPA/学分进度，点进学业分析"),
        Card("express", "待取快递", "待取件数与驿站，点进快递"),
        Card("exams", "最近考试", "下一场考试的倒计时，考试周置顶"),
        Card("habits", "习惯打卡", "今日完成度 + 近 7 天"),
        Card("countdowns", "倒数纪念日", "最近几个日子还有几天"),
        Card("focus", "今日专注", "今天的专注时长"),
    )

    private val ids = ALL.map { it.id }
    private const val NS = "qingdan_home_cards"
    private const val K_ORDER = "order"
    private const val K_DISABLED = "disabled"
    private const val K_ENABLED_LEGACY = "enabled"

    /** 写后自增，供首页订阅。 */
    val revision = mutableStateOf(0)

    fun label(id: String): String = ALL.firstOrNull { it.id == id }?.label ?: id

    fun desc(id: String): String = ALL.firstOrNull { it.id == id }?.desc ?: ""

    /** 全部卡片的顺序（归一化：缺的补到末尾，脏 id 丢掉）。 */
    fun order(): List<String> {
        val raw = AppStorage.store(NS).getString(K_ORDER, "")
        val parsed = raw.split(",").map { it.trim() }.filter { it in ids }
        return (parsed + ids).distinct()
    }

    /** 隐藏集合；兼容旧版「enabled 集合」存储（迁移一次）。 */
    private fun disabled(): Set<String> {
        val store = AppStorage.store(NS)
        val raw = store.getString(K_DISABLED, "")
        if (raw.isNotBlank()) return raw.split(",").map { it.trim() }.filter { it in ids }.toSet()
        // 迁移旧版 enabled 集合：enabled 之外的即隐藏
        val legacy = store.getString(K_ENABLED_LEGACY, "")
        if (legacy.isNotBlank()) {
            val en = legacy.split(",").map { it.trim() }.filter { it in ids }.toSet()
            val dis = ids.toSet() - en
            store.edit { putString(K_DISABLED, dis.joinToString(",")) }
            return dis
        }
        return emptySet()
    }

    /** 启用的卡片集合（= 全部 - 隐藏）。 */
    fun enabled(): Set<String> = ids.toSet() - disabled()

    fun setOrder(list: List<String>) {
        AppStorage.store(NS).edit { putString(K_ORDER, list.joinToString(",")) }
        revision.value++
    }

    fun setEnabled(set: Set<String>) {
        val dis = ids.toSet() - set
        AppStorage.store(NS).edit { putString(K_DISABLED, dis.joinToString(",")) }
        revision.value++
    }
}
