// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.shower

import android.content.Context

/**
 * `/device/info/mac` 的短 TTL 缓存（学习自 LinYu 的 `DeviceInfoCache`，MIT）。
 *
 * ## 为什么需要
 *
 * 【公共澡堂】场景里扫描结果可能几十上百台设备，每台都会被查一次设备信息；
 * 查询是同步打网络 → 5 秒内能发出上百次请求，而**绝大多数返回 null**（不是本校区的表）。
 * 设备信息（deviceId / snCode / MAC / 类型）基本静态，加一层缓存能把重复请求清零。
 *
 * TTL 60 秒：覆盖一次扫描 + 一次开阀，又不至于让改名之类的变更长期不生效。
 */
object ShowerDeviceInfoCache {

    private const val TTL_MS = 60_000L
    private const val MAX_ENTRIES = 64

    private data class Entry(val at: Long, val owner: String, val device: ShowerDevice)

    private val map = LinkedHashMap<String, Entry>()

    @Synchronized
    private fun cached(mac: String, owner: String): ShowerDevice? {
        val e = map[mac] ?: return null
        if (e.owner != owner || System.currentTimeMillis() - e.at > TTL_MS) {
            map.remove(mac)
            return null
        }
        return e.device
    }

    @Synchronized
    private fun store(mac: String, owner: String, device: ShowerDevice) {
        if (map.size >= MAX_ENTRIES) {
            map.keys.firstOrNull()?.let { map.remove(it) }
        }
        map[mac] = Entry(System.currentTimeMillis(), owner, device)
    }

    /**
     * 查设备信息（命中缓存不打网络）。
     *
     * 按 [ShowerMacFormat.lookupVariants] 依次尝试候选 MAC：
     * 我们手上只有安卓扫描到的**空口广播地址**，而台账里存的是设备**真实 MAC**——
     * 两者对部分设备差首字节最高两位。按原样查会稳定拿到 `data=null`：
     * 那既不是网络错也不是报错，用户看到的是**点了设备什么都没发生**
     * （拿不到 snCode → 弹不出详情 → 走不到开阀）。
     *
     * 第一个候选永远是原样，对本来就查得到的学校**零额外开销**。
     *
     * @return 查到的设备；服务端说「没有这台设备」或明确报错时返回 null
     *         （调用方据此给出可读提示，不静默失败）
     */
    suspend fun load(api: ShowerApi, auth: ShowerAuth, mac: String, force: Boolean = false): ShowerDevice? {
        if (mac.isBlank()) return null
        if (!force) cached(mac, auth.userId)?.let { return it }
        // api.device 是同步网络调用：切 IO（本方法本身是 suspend）
        for (candidate in ShowerMacFormat.lookupVariants(mac)) {
            val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { api.device(auth, candidate) }.getOrNull()
            } ?: continue
            store(mac, auth.userId, found)
            return found
        }
        return null
    }

    /** 清空（退出登录 / 换账号时调用，避免读到上一任账号的设备）。 */
    @Synchronized
    fun clear() = map.clear()
}

/** 供 [ShowerController] 在需要时顺手清缓存。 */
internal fun clearShowerDeviceCache() = ShowerDeviceInfoCache.clear()

@Suppress("unused")
private fun unusedContextHint(context: Context) = Unit