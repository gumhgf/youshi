// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * CODE128 编码器单测。
 *
 * 期望值不是手算的——是用 `python-barcode`（独立实现）对同样的输入生成的，
 * 逐位比对通过；用例覆盖：纯字母、纯数字（切 C）、数字字母混排（C↔B 切换）、
 * 奇数位数字（末尾切回 B）、真实身份码样例。
 */
class Code128Test {

    private fun bits(s: String): String = Code128.encode(s).joinToString("") { if (it) "1" else "0" }

    @Test
    fun `纯字母用 B 码集`() {
        assertEquals(
            "1101001000010100011000100010110001001110011011001110010110010111001100011101011",
            bits("AB12"),
        )
    }

    @Test
    fun `纯数字自动切 C 码集`() {
        assertEquals(
            "110100111001011001110010001011000100100111101100011101011",
            bits("1234"),
        )
    }

    @Test
    fun `字母数字混排切换 C`() {
        assertEquals(
            "110100100001011011100010110001000101110111101011001110010001011000101100111001100011101011",
            bits("JD1234"),
        )
    }

    @Test
    fun `带连字符用 B 码集`() {
        assertEquals(
            "11010010000100101100001001000011010000101100100110111001001110011011001110010111001001101100011101011",
            bits("abc-12"),
        )
    }

    @Test
    fun `顺丰身份码样例`() {
        assertEquals(
            "11010011100101110011001001100100011001000100110111000101011110111010011100110101000110001000100011011011101000101110111101110011010011011101110110001000101011000111011011001100100001011001100011101011",
            bits("150610521ACS2853414300"),
        )
    }

    @Test
    fun `淘宝身份码数字段`() {
        assertEquals(
            "11010011100111001101001111000101011001001000110110110001011001110010001011000110001011101100011101011",
            bits("286209301234"),
        )
    }

    @Test
    fun `数字夹字母再回数字`() {
        assertEquals(
            "11010010000101000110001011101111010110011100100010110001011110111010001011000110000101001100011101011",
            bits("A1234B"),
        )
    }

    @Test
    fun `奇数位数字末尾切回 B`() {
        assertEquals(
            "1101001110010110011100100010110001011110111011011100100111010110001100011101011",
            bits("12345"),
        )
    }

    @Test
    fun `空内容抛异常`() {
        assertFailsWith<IllegalArgumentException> { Code128.encode("") }
    }

    @Test
    fun `非 ASCII 抛异常`() {
        assertFailsWith<IllegalArgumentException> { Code128.encode("取件码") }
    }

    @Test
    fun `模块总宽 = 11×(符号数-1) + 13`() {
        // "AB12" → START_B + A + B + 1 + 2 + 校验 + STOP = 7 个符号；
        // STOP 占 13 模块、其余每个占 11 → 6×11 + 13 = 79
        assertEquals(79, Code128.encode("AB12").size)
        assertEquals(57, Code128.encode("1234").size)
    }

    @Test
    fun `同一内容编码稳定`() {
        val a = Code128.encode("150610521ACS2853414300").toList()
        val b = Code128.encode("150610521ACS2853414300").toList()
        assertEquals(a, b)
    }
}