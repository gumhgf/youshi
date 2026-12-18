// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

/**
 * CODE128 条码编码器（纯 Kotlin，零依赖）。
 *
 * 为什么不引 zxing：本项目只用到 CODE128 这一种码型（各平台身份码全是 ASCII），
 * 自己算模块序列 + Canvas 直接画，省掉两个依赖（zxing core + zxing-android-embedded）。
 *
 * 支持 **Code Set B**（ASCII 32..126，覆盖全部身份码字符）与 **Code Set C**（数字对）：
 * 编码器自动选择——连续 4 位以上数字（偶数）切到 C 更紧凑，其余用 B。
 *
 * 编码结构：`START_B` + 数据符号 + 校验和 + `STOP`。
 * 校验和 = (startValue + Σ i×value_i) mod 103（i 从 1 起）；STOP 固定 106 + 终止条 2 模块。
 *
 * 每个符号是 6 个元素（条、空交替），宽度和固定为 11 模块；STOP 是 7 元素（13 模块）。
 * 返回值是「模块宽度」的布尔序列（true = 黑条），由调用方按像素缩放绘制。
 */
object Code128 {

    /** Code Set B 的起始符号值。 */
    private const val START_B = 104
    /** Code Set C 的起始符号值。 */
    private const val START_C = 105
    /** 校验符号之后的终止符号值。 */
    private const val STOP = 106
    /** 从 B 切到 C。 */
    private const val CODE_C = 99
    /** 从 C 切回 B。 */
    private const val CODE_B = 100
    /** 从 B 切到 A（用不到，但表里有）。 */
    private const val CODE_A = 101

    /**
     * CODE128 图案表（bar-space 交替宽度）。
     * 下标即符号值 0..105（106 为 STOP，单独放在 [STOP_PATTERN]）。
     */
    private val PATTERNS: Array<IntArray> = arrayOf(
        intArrayOf(2, 1, 2, 2, 2, 2), intArrayOf(2, 2, 2, 1, 2, 2), intArrayOf(2, 2, 2, 2, 2, 1),
        intArrayOf(1, 2, 1, 2, 2, 3), intArrayOf(1, 2, 1, 3, 2, 2), intArrayOf(1, 3, 1, 2, 2, 2),
        intArrayOf(1, 2, 2, 2, 1, 3), intArrayOf(1, 2, 2, 3, 1, 2), intArrayOf(1, 3, 2, 2, 1, 2),
        intArrayOf(2, 2, 1, 2, 1, 3), intArrayOf(2, 2, 1, 3, 1, 2), intArrayOf(2, 3, 1, 2, 1, 2),
        intArrayOf(1, 1, 2, 2, 3, 2), intArrayOf(1, 2, 2, 1, 3, 2), intArrayOf(1, 2, 2, 2, 3, 1),
        intArrayOf(1, 1, 3, 2, 2, 2), intArrayOf(1, 2, 3, 1, 2, 2), intArrayOf(1, 2, 3, 2, 2, 1),
        intArrayOf(2, 2, 3, 2, 1, 1), intArrayOf(2, 2, 1, 1, 3, 2), intArrayOf(2, 2, 1, 2, 3, 1),
        intArrayOf(2, 1, 3, 2, 1, 2), intArrayOf(2, 2, 3, 1, 1, 2), intArrayOf(3, 1, 2, 1, 3, 1),
        intArrayOf(3, 1, 1, 2, 2, 2), intArrayOf(3, 2, 1, 1, 2, 2), intArrayOf(3, 2, 1, 2, 2, 1),
        intArrayOf(3, 1, 2, 2, 1, 2), intArrayOf(3, 2, 2, 1, 1, 2), intArrayOf(3, 2, 2, 2, 1, 1),
        intArrayOf(2, 1, 2, 1, 2, 3), intArrayOf(2, 1, 2, 3, 2, 1), intArrayOf(2, 3, 2, 1, 2, 1),
        intArrayOf(1, 1, 1, 3, 2, 3), intArrayOf(1, 3, 1, 1, 2, 3), intArrayOf(1, 3, 1, 3, 2, 1),
        intArrayOf(1, 1, 2, 3, 1, 3), intArrayOf(1, 3, 2, 1, 1, 3), intArrayOf(1, 3, 2, 3, 1, 1),
        intArrayOf(2, 1, 1, 3, 1, 3), intArrayOf(2, 3, 1, 1, 1, 3), intArrayOf(2, 3, 1, 3, 1, 1),
        intArrayOf(1, 1, 2, 1, 3, 3), intArrayOf(1, 1, 2, 3, 3, 1), intArrayOf(1, 3, 2, 1, 3, 1),
        intArrayOf(1, 1, 3, 1, 2, 3), intArrayOf(1, 1, 3, 3, 2, 1), intArrayOf(1, 3, 3, 1, 2, 1),
        intArrayOf(3, 1, 3, 1, 2, 1), intArrayOf(2, 1, 1, 3, 3, 1), intArrayOf(2, 3, 1, 1, 3, 1),
        intArrayOf(2, 1, 3, 1, 1, 3), intArrayOf(2, 1, 3, 3, 1, 1), intArrayOf(2, 1, 3, 1, 3, 1),
        intArrayOf(3, 1, 1, 1, 2, 3), intArrayOf(3, 1, 1, 3, 2, 1), intArrayOf(3, 3, 1, 1, 2, 1),
        intArrayOf(3, 1, 2, 1, 1, 3), intArrayOf(3, 1, 2, 3, 1, 1), intArrayOf(3, 3, 2, 1, 1, 1),
        intArrayOf(3, 1, 4, 1, 1, 1), intArrayOf(2, 2, 1, 4, 1, 1), intArrayOf(4, 3, 1, 1, 1, 1),
        intArrayOf(1, 1, 1, 2, 2, 4), intArrayOf(1, 1, 1, 4, 2, 2), intArrayOf(1, 2, 1, 1, 2, 4),
        intArrayOf(1, 2, 1, 4, 2, 1), intArrayOf(1, 4, 1, 1, 2, 2), intArrayOf(1, 4, 1, 2, 2, 1),
        intArrayOf(1, 1, 2, 2, 1, 4), intArrayOf(1, 1, 2, 4, 1, 2), intArrayOf(1, 2, 2, 1, 1, 4),
        intArrayOf(1, 2, 2, 4, 1, 1), intArrayOf(1, 4, 2, 1, 1, 2), intArrayOf(1, 4, 2, 2, 1, 1),
        intArrayOf(2, 4, 1, 2, 1, 1), intArrayOf(2, 2, 1, 1, 1, 4), intArrayOf(4, 1, 3, 1, 1, 1),
        intArrayOf(2, 4, 1, 1, 1, 2), intArrayOf(1, 3, 4, 1, 1, 1), intArrayOf(1, 1, 1, 2, 4, 2),
        intArrayOf(1, 2, 1, 1, 4, 2), intArrayOf(1, 2, 1, 2, 4, 1), intArrayOf(1, 1, 4, 2, 1, 2),
        intArrayOf(1, 2, 4, 1, 1, 2), intArrayOf(1, 2, 4, 2, 1, 1), intArrayOf(4, 1, 1, 2, 1, 2),
        intArrayOf(4, 2, 1, 1, 1, 2), intArrayOf(4, 2, 1, 2, 1, 1), intArrayOf(2, 1, 2, 1, 4, 1),
        intArrayOf(2, 1, 4, 1, 2, 1), intArrayOf(4, 1, 2, 1, 2, 1), intArrayOf(1, 1, 1, 1, 4, 3),
        intArrayOf(1, 1, 1, 3, 4, 1), intArrayOf(1, 3, 1, 1, 4, 1), intArrayOf(1, 1, 4, 1, 1, 3),
        intArrayOf(1, 1, 4, 3, 1, 1), intArrayOf(4, 1, 1, 1, 1, 3), intArrayOf(4, 1, 1, 3, 1, 1),
        intArrayOf(1, 1, 3, 1, 4, 1), intArrayOf(1, 1, 4, 1, 3, 1), intArrayOf(3, 1, 1, 1, 4, 1),
        intArrayOf(4, 1, 1, 1, 3, 1), intArrayOf(2, 1, 1, 4, 1, 2), intArrayOf(2, 1, 1, 2, 1, 4),
        intArrayOf(2, 1, 1, 2, 3, 2), intArrayOf(2, 3, 3, 1, 1, 1, 2),
    )

    /**
     * 编码为模块序列（true = 黑条）。
     *
     * 码集切换规则（与 CODE128 标准及参考实现一致）：
     * - 起始：开头连续数字 ≥4 位用 **C**（更紧凑），否则用 **B**；
     * - 在 **B** 里：看当前位置起连续数字 ≥4 位 → 切 **C**；
     * - 在 **C** 里：遇到非数字 → 切回 **B**；若 C 的缓冲区还留了 1 个数字，先把它按 B 编完再切；
     * - 结束时 C 缓冲区剩 1 个数字 → 切 B 编完。
     *
     * @param content 待编码文本；只接受 ASCII 32..126（超出抛 [IllegalArgumentException]）
     * @return 模块序列，长度 = 11×(符号数) + 13（STOP）
     */
    fun encode(content: String): BooleanArray {
        require(content.isNotEmpty()) { "CODE128 内容不能为空" }
        content.forEach { c ->
            require(c.code in 32..126) { "CODE128 只支持 ASCII 32..126，遇到 '${c}'" }
        }
        val symbols = ArrayList<Int>(content.length + 3)
        var inC = leadingDigits(content) >= 4
        symbols += if (inC) START_C else START_B
        val buf = StringBuilder()
        var i = 0
        while (i < content.length) {
            val ch = content[i]
            if (inC) {
                if (ch.isDigit()) {
                    buf.append(ch)
                    i++
                    if (buf.length == 2) {
                        symbols += buf.toString().toInt()
                        buf.clear()
                    }
                    continue
                }
                // C → B：先把缓冲区里那 1 个数字按 B 编掉，再切
                if (buf.isNotEmpty()) {
                    symbols += CODE_B
                    symbols += buf.first().code - 32
                    buf.clear()
                } else {
                    symbols += CODE_B
                }
                inC = false
                continue
            }
            // B 模式
            if (leadingDigits(content, i) >= 4) {
                symbols += CODE_C
                inC = true
                continue
            }
            symbols += ch.code - 32
            i++
        }
        // 结束时 C 模式还剩 1 个数字（如 "12345"）：切 B 编完
        if (inC && buf.isNotEmpty()) {
            symbols += CODE_B
            symbols += buf.first().code - 32
        }
        // 校验和 = (start + Σ i×value_i) mod 103
        var sum = symbols[0]
        for (k in 1 until symbols.size) sum += k * symbols[k]
        symbols += sum % 103
        symbols += STOP

        val out = ArrayList<Boolean>(symbols.size * 11 + 13)
        for (value in symbols) {
            val pattern = PATTERNS[value]
            var isBar = true
            for (w in pattern) {
                repeat(w) { out += isBar }
                isBar = !isBar
            }
        }
        return out.toBooleanArray()
    }

    /** 从 [from] 起连续数字的个数（最多数到 4 即可判断是否切 C）。 */
    private fun leadingDigits(s: String, from: Int = 0): Int {
        var n = 0
        var i = from
        while (i < s.length && s[i].isDigit() && n < 4) {
            n++
            i++
        }
        return n
    }

    /** 编码的模块总宽度。 */
    fun width(content: String): Int = encode(content).size
}