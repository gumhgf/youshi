// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.shower

/**
 * 寝室键提取与筛选（0.8.0）。
 *
 * 参考 [LinYu](https://github.com/yehu-imei/linyu) 的 `DeviceInfo.roomKey / inSameRoom`
 * （MIT），按同样的口径重写——它的注释里有三条被真机验证过的设计理由，这里一并保留：
 *
 * 1. **只提供「选择附近」，没有手输框**：手输的字符串没和设备名核对过，筛不出来时分不清
 *    是"输错"还是"这层真没设备"（静默失败）。选择附近列出来的每条都是扫描到的真实寝室，
 *    存下来的值必然能匹配上。
 * 2. **存键不存设备名**：同一间寝室的热水表叫 `热水表-…-320房`、洗手台叫
 *    `洗手台54-…-320洗手台`，存完整名会让同一间寝室出现两种绑定值。
 * 3. **筛选判据只有 [inSameRoom] 一处**：以前首页筛原始名、小组件存格式化名，两份对不上，
 *    App 里筛干净了桌面还冒出别寝室设备。规则只能有一处。
 *
 * 例：`热水表-龙川北苑-3号楼南-3层-320房` → `龙川北苑-3号楼南-3层-320`
 */
object ShowerRoomKey {

    /** 开头剥掉的设备类型词。 */
    private val ROOM_PREFIX = Regex(
        "^(热水[器表变]|洗手台\\d*|直饮(?:开水|冷水|热水|温水)|开水机?|冷水|温水|平衡|直饮水?机?)[- ]*"
    )

    /** 结尾剥掉的设备类型词（`…-320洗手台` / `…-320热水表`）。 */
    private val ROOM_SUFFIX = Regex(
        "[- ]*(?:热水器|热水表|洗手台|卫生间|洗漱台|浴室|淋浴间|淋浴" +
            "|饮水机|直饮水|开水机|开水器|水龙头|水房)$"
    )

    /**
     * 「寝室关键词」——判断两台设备在不在同一间寝室就比这个。
     *
     * 取不出关键词（名字里只有类型词之类）时返回 null，调用方应**放行**
     * （宁可多显示几台，也不因为怪名字把用户设备全藏了）。
     */
    fun roomKey(name: String): String? {
        var s = ROOM_PREFIX.replace(name, "")
        s = ROOM_SUFFIX.replace(s, "")
        s = s.removeSuffix("房")
        s = s.trim(' ', '\u3000', '-', '_').lowercase()
        s = Regex("[-_\\s\u3000]+").replace(s, "-")
        return s.ifEmpty { null }
    }

    /**
     * 寝室筛选的**唯一判据**：这台设备在不在 [boundKey] 代表的那间寝室里。
     *
     * 两个条件：
     * - 相等：绑定值就是「选择附近」存下来的完整键
     * - 以 `-键` 结尾：兼容老版本存下来的短值（`320房` / `320`）。
     *   加那个 `-` 是为了不误伤——`…-1320` 不以 `-320` 结尾，`contains` 会误匹配。
     *
     * 取不出关键词时放行。
     */
    fun inSameRoom(boundKey: String, deviceName: String): Boolean {
        val bound = boundKey.trim()
        if (bound.isEmpty()) return true
        val key = roomKey(bound) ?: return true
        val device = roomKey(deviceName) ?: return true
        return device == key || device.endsWith("-$key")
    }

    /** 从设备列表里取出**去重后的寝室键**（选择附近弹窗的列表）。 */
    fun distinctRoomKeys(deviceNames: List<String>): List<String> {
        val seen = linkedSetOf<String>()
        deviceNames.forEach { n -> roomKey(n)?.let { seen.add(it) } }
        return seen.toList()
    }
}