package com.haooz.chedule.mcp

/**
 * 全局「最近一次修改」的撤销动作注册表。
 *
 * 课表工具与清单工具各自执行写操作后，都把逆操作登记到这里；MCP 的
 * `undo_last_change` 只认「最后一次写入」——不管它来自课表还是清单。
 */
object McpUndo {
    @Volatile
    var last: (() -> String)? = null

    fun undo(): String? {
        val action = last ?: return null
        val result = action()
        last = null
        return result
    }
}
