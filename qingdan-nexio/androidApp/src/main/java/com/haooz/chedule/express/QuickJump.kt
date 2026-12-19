// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * 其他平台订单页快捷跳转（0.8.x）。
 *
 * **入口表依据**：参考 [Haven-Lv/QuickJump](https://github.com/Haven-Lv/QuickJump)
 * 的公开入口清单（**无许可证**，按施工纪律**只取协议事实，不复制其代码**）。
 *
 * 每个入口一条**回退链**（与 QuickJump 同一思路，自己实现）：
 * 1. 深链拉起目标 App 的订单页（多级参数降级，如淘宝 taobao→tbopen）；
 * 2. 深链都失败 → 直接拉起该 App 首页；
 * 3. 还失败 → 网页兜底（在浏览器打开）；
 * 4. 全失败 → 提示「未安装」。
 */
object QuickJump {

    /** 跳转链中的一条：目标包名 + 依次尝试的 URI。 */
    data class Chain(val pkg: String, val uris: List<String>)

    /** 一个跳转入口。 */
    data class Entry(
        val id: String,
        val name: String,
        val chains: List<Chain>,
        val openAppPkgs: List<String> = emptyList(),
        val webUri: String? = null,
    )

    /** 首批六个（用户定的）：抖音、小红书、快手、哔哩哔哩、得物、唯品会。 */
    val entries: List<Entry> = listOf(
        Entry(
            id = "douyin",
            name = "抖音",
            chains = listOf(
                Chain(
                    "com.ss.android.ugc.aweme",
                    listOf("snssdk1128://ecom_order_list", "snssdk1128://wallet"),
                ),
                Chain(
                    "com.ss.android.ugc.aweme.lite",
                    listOf("snssdk2329://ecom_order_list", "snssdk2329://wallet"),
                ),
            ),
            openAppPkgs = listOf("com.ss.android.ugc.aweme", "com.ss.android.ugc.aweme.lite"),
        ),
        Entry(
            id = "xhs",
            name = "小红书",
            chains = listOf(
                Chain("com.xingin.xhs", listOf("xhsdiscover://rn/lancer-order/order/list")),
            ),
            openAppPkgs = listOf("com.xingin.xhs"),
            webUri = "https://www.xiaohongshu.com/",
        ),
        Entry(
            id = "ks",
            name = "快手",
            chains = listOf(
                Chain(
                    "com.smile.gifmaker",
                    listOf(
                        "kwai://webview?url=https%3A%2F%2Fapp.kwaixiaodian.com%2Fpage%2Fkwaishop-trade-order-list-app%3FlayoutType%3D4%26hyId%3DkwaishopOrder",
                        "kwai://merchanthome",
                        "kwai://mywallet",
                        "kwai://",
                    ),
                ),
                Chain(
                    "com.kuaishou.nebula",
                    listOf(
                        "ksnebula://webview?url=https%3A%2F%2Fapp.kwaixiaodian.com%2Fpage%2Fkwaishop-trade-order-list-app%3FlayoutType%3D4%26hyId%3DkwaishopOrder",
                        "ksnebula://merchanthome",
                        "ksnebula://mywallet",
                        "ksnebula://",
                    ),
                ),
            ),
            openAppPkgs = listOf("com.smile.gifmaker", "com.kuaishou.nebula"),
            webUri = "https://app.kwaixiaodian.com/page/kwaishop-trade-order-list-app?layoutType=4&hyId=kwaishopOrder",
        ),
        Entry(
            id = "bili",
            name = "哔哩哔哩",
            chains = listOf(
                Chain("tv.danmaku.bili", listOf("bilibili://mall/order/list", "bilibili://")),
            ),
            openAppPkgs = listOf("tv.danmaku.bili"),
            webUri = "https://mall.bilibili.com/neul/index.html?page=box_me&noTitleBar=1",
        ),
        Entry(
            id = "dewu",
            name = "得物",
            chains = listOf(
                Chain("com.shizhuang.duapp", listOf("dewuapp://m.dewu.com/router/order/buyer/orderList?tabId=0")),
            ),
            openAppPkgs = listOf("com.shizhuang.duapp"),
            webUri = "https://m.dewu.com/",
        ),
        Entry(
            id = "vip",
            name = "唯品会",
            chains = listOf(
                Chain("com.achievo.vipshop", listOf("vipshop://showOrderList")),
            ),
            openAppPkgs = listOf("com.achievo.vipshop"),
            webUri = "https://m.vip.com/",
        ),
    )

    /**
     * 执行跳转（多级回退）。
     *
     * @return 是否成功拉起某一步（true = 已跳走；false = 全失败，调用方提示）
     */
    fun open(context: Context, entry: Entry, onFailed: () -> Unit) {
        // 1) 深链：包名 + URI 逐条试
        for (chain in entry.chains) {
            for (uri in chain.uris) {
                if (tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(chain.pkg))) return
            }
        }
        // 2) 拉起 App 首页
        for (pkg in entry.openAppPkgs) {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null && tryStart(context, launch)) return
        }
        // 3) 网页兜底
        entry.webUri?.let { uri ->
            val web = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
            if (tryStart(context, web)) return
        }
        onFailed()
    }

    private fun tryStart(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    } catch (_: Exception) {
        false
    }
}