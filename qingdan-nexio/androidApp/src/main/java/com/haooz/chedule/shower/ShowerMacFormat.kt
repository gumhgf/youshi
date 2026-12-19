// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.shower

/**
 * 蓝牙水表的「空口广播地址 ↔ 服务端台账 MAC」换算。
 *
 * 学习自 LinYu（MIT）的 `MacFormat`，口径一致。**为什么需要**：
 *
 * `/device/info/mac` 是拿 MAC 当**字符串**查台账，而手机扫到的地址与台账里存的
 * 不一定是同一个。实测差异只在**首字节最高两位**：
 *
 * | 来源 | 值 |
 * |---|---|
 * | 安卓 `BluetoothDevice.address`（空口广播地址） | `C0:15:83:04:D3:00` |
 * | 服务端台账 `macAddress` | `00:15:83:04:D3:00` |
 *
 * 蓝牙规范要求随机静态地址最高两位必须是 `1`，按规范实现的设备会把**真实公开 MAC**
 * 置上这两位当广播地址。于是：
 * - **查台账**：广播地址 → 清掉最高两位
 * - **连蓝牙**：台账 MAC → 置上最高两位
 *
 * 两个方向都只是首字节最高两位的差异，其余 40 位相同。
 *
 * ⚠️ **不是万能公式**：只有「由真实 MAC 派生广播地址」的设备能换算。完全随机静态地址
 * 或私有地址（RPA/NRPA）换不出来——那种情况只能连上设备后读协议帧自报的 MAC。
 * 所以这里只用来**增加候选**：原样永远排第一，换算结果排后面。
 */
object ShowerMacFormat {

    /** 规范化：12 位十六进制、无分隔、大写。不是 MAC 返回 null。 */
    fun normalize(mac: String): String? {
        val hex = mac.filter { it.isLetterOrDigit() }
        if (hex.length != 12) return null
        if (!hex.all { it.isDigit() || it.uppercaseChar() in 'A'..'F' }) return null
        return hex.uppercase()
    }

    /**
     * 查设备信息时依次尝试的候选，**第一个永远是原样**。
     *
     * 顺序不能倒：台账里存的就是广播地址的设备必须第 1 次命中，否则每次扫描都多一倍请求。
     */
    fun lookupVariants(mac: String): List<String> {
        val canon = normalize(mac) ?: return listOf(mac)
        val out = mutableListOf(mac)
        publicAddressOf(canon)?.let { derived ->
            // 小写无分隔——官方客户端实测用这一种写法，服务端认
            if (derived.lowercase() != mac) out.add(derived.lowercase())
        }
        return out
    }

    /** 广播地址 → 台账 MAC（清掉首字节最高两位）。本来就是公开地址时返回 null。 */
    fun publicAddressOf(mac: String): String? {
        val canon = normalize(mac) ?: return null
        val first = canon.substring(0, 2).toIntOrNull(16) ?: return null
        if (first and 0xC0 == 0) return null
        return (first and 0x3F).toString(16).uppercase().padStart(2, '0') + canon.substring(2)
    }

    /**
     * 台账 MAC → 蓝牙连接地址（首字节最高两位置 1，无分隔大写）。
     *
     * 推不出来（说明本来就是广播地址）时返回规范化后的输入——对正常学校是恒等变换。
     */
    fun connectAddressFor(ledgerMac: String): String {
        val canon = normalize(ledgerMac) ?: return ledgerMac
        val first = canon.substring(0, 2).toIntOrNull(16) ?: return ledgerMac
        if (first and 0xC0 != 0) return canon
        return (first or 0xC0).toString(16).uppercase().padStart(2, '0') + canon.substring(2)
    }
}