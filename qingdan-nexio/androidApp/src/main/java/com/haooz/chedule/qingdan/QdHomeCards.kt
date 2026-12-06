package com.haooz.chedule.qingdan

import androidx.compose.runtime.mutableStateOf
import com.haooz.chedule.data.storage.AppStorage

/**
 * 「首页组件」的显示开关与顺序（IA Step 2）。
 *
 * 首页（今日页注入区）按这里配置的「顺序 + 启用集合」渲染卡片；被隐藏的组件仍可从
 * 「我的」页的完整功能入口进入（兜底，见 MinePage）。配置存 AppStorage 的独立命名空间。
 *
 * [revision] 是内存里的自增信号：写配置后 +1，首页组合期读它即可感知变化并重组
 * （AppStorage 本身不是 Compose 可观察的）。
 */
object QdHomeCards {

    data class Card(val id: String, val label: String, val desc: String)

    val ALL: List<Card> = listOf(
        Card("tasks", "当日任务", "看/加/勾今天到期的任务"),
        Card("habits", "习惯打卡", "今日完成度 + 近 7 天"),
        Card("countdowns", "倒数纪念日", "最近几个日子还有几天"),
        Card("focus", "今日专注", "今天的专注时长"),
    )

    private val ids = ALL.map { it.id }
    private const val NS = "qingdan_home_cards"
    private const val K_ORDER = "order"
    private const val K_ENABLED = "enabled"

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

    /** 启用的卡片集合；从未配置过 → 默认全开。 */
    fun enabled(): Set<String> {
        val raw = AppStorage.store(NS).getString(K_ENABLED, "")
        if (raw.isBlank()) return ids.toSet()
        return raw.split(",").map { it.trim() }.filter { it in ids }.toSet()
    }

    fun setOrder(list: List<String>) {
        AppStorage.store(NS).edit { putString(K_ORDER, list.joinToString(",")) }
        revision.value++
    }

    fun setEnabled(set: Set<String>) {
        AppStorage.store(NS).edit { putString(K_ENABLED, set.joinToString(",")) }
        revision.value++
    }
}
