// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 短信取件码解析器单测。
 *
 * ⚠ 所有样本都是**构造文本**，不使用真实短信（真实短信不进仓库，这是红线）。
 */
class SmsPickupParserTest {

    private val day = 86_400_000L
    private val base = 1_700_000_000_000L

    // ── 正向：能出码 ────────────────────────────────────────────

    @Test
    fun `菜鸟驿站引导词取件码`() {
        val r = SmsPickupParser.parse(
            "【菜鸟驿站】您的圆通快递已到菜鸟驿站（临大东门），取件码 8-3-1024，请及时领取。",
            base,
        )
        assertNotNull(r)
        assertEquals("8-3-1024", r.code)
        assertEquals("圆通速递", r.carrier)
        assertEquals("菜鸟驿站", r.station)
    }

    @Test
    fun `丰巢柜机分段码`() {
        val r = SmsPickupParser.parse(
            "【丰巢】您的包裹已放入丰巢智能柜，取件码 6-2-8831，请于24小时内取出。",
            base,
        )
        assertNotNull(r)
        assertEquals("6-2-8831", r.code)
        assertEquals("丰巢", r.carrier)
    }

    @Test
    fun `妈妈驿站`() {
        val r = SmsPickupParser.parse(
            "您的申通快递已到妈妈驿站，提货码 A-12-3456，营业时间 8:00-21:00。",
            base,
        )
        assertNotNull(r)
        assertEquals("A-12-3456", r.code)
        assertEquals("申通快递", r.carrier)
    }

    @Test
    fun `无引导词但带横线的分段码也认`() {
        val r = SmsPickupParser.parse("包裹已到达，取件 6-2-8831 请尽快领取。", base)
        // 无引导词分支只认带 - 的形态，这条属于柜机分段
        assertNotNull(r)
        assertEquals("6-2-8831", r.code)
    }

    @Test
    fun `换行符不影响识别`() {
        val r = SmsPickupParser.parse("【菜鸟驿站】您的包裹已到。\n取件码\n8-3-1024\n请及时领取。", base)
        assertNotNull(r)
        assertEquals("8-3-1024", r.code)
    }

    // ── 反向：不该出码 ──────────────────────────────────────────

    @Test
    fun `登录验证码短信不误报`() {
        assertNull(
            SmsPickupParser.parse("您的验证码为 123456，5 分钟内有效。", base),
        )
        assertNull(
            SmsPickupParser.parse("取件码 8888 是您的登录验证码，请勿泄露。", base),
        )
    }

    @Test
    fun `超长营销短信丢弃`() {
        val long = "取件码 8-3-1024 " + "广告".repeat(300)
        assertTrue(long.length > SmsPickupParser.MAX_BODY_LENGTH)
        assertNull(SmsPickupParser.parse(long, base))
    }

    @Test
    fun `纯数字订单号不误报`() {
        // 无引导词、无横线 → 丢弃（避免把订单号/金额当取件码）
        assertNull(SmsPickupParser.parse("您的订单 202311150001 已发货。", base))
    }

    @Test
    fun `空正文返回 null`() {
        assertNull(SmsPickupParser.parse("", base))
        assertNull(SmsPickupParser.parse("   \n  ", base))
    }

    // ── 去重键 ──────────────────────────────────────────────────

    @Test
    fun `同一短信重复扫描得到同一个 id`() {
        val body = "【菜鸟驿站】取件码 8-3-1024，请及时领取。"
        val a = SmsPickupParser.parse(body, base)
        val b = SmsPickupParser.parse(body, base)
        assertNotNull(a)
        assertNotNull(b)
        assertEquals(a.dedupeId, b.dedupeId)
    }

    @Test
    fun `隔天的同一个码是不同记录`() {
        val body = "【菜鸟驿站】取件码 8-3-1024，请及时领取。"
        val a = SmsPickupParser.parse(body, base)!!
        val b = SmsPickupParser.parse(body, base + day)!!
        assertTrue(a.dedupeId != b.dedupeId, "跨天应视为新记录")
    }

    @Test
    fun `短信摘要截断到 120 字`() {
        val body = "【菜鸟驿站】取件码 8-3-1024。" + "说明".repeat(80)
        val r = SmsPickupParser.parse(body, base)
        assertNotNull(r)
        assertEquals(120, r.excerpt.length)
    }

    // ── 平台包裹去重键 ──────────────────────────────────────────

    @Test
    fun `有运单号按运单号去重`() {
        assertEquals(
            "SF|SF1234567890",
            dedupeKeyOf("SF", "SF1234567890", "8-3-1024", "菜鸟驿站"),
        )
    }

    @Test
    fun `无运单号的顺丰件不会撞键`() {
        // 顺丰校园待取列表不回运单号：两个件码/驿站不同 → 键必须不同（不许被合并丢掉）
        val a = dedupeKeyOf("SF", null, "8-3-1024", "菜鸟驿站")
        val b = dedupeKeyOf("SF", null, "6-2-8831", "丰巢智能柜")
        assertTrue(a != b, "无运单号的件必须按 码|驿站 区分，否则会被错误去重丢掉")
    }

    @Test
    fun `全空退化键不崩且不互相覆盖`() {
        // 旧实现退化成 "SF|unknown"，同平台多个这种包裹会互相覆盖；现在用独立标记
        assertEquals("SF|bare", dedupeKeyOf("SF", null, null, ""))
        assertEquals(dedupeKeyOf("SF", null, null, ""), dedupeKeyOf("SF", null, null, ""))
    }

    @Test
    fun `有 itemId 时优先用 itemId 兜底`() {
        // 同平台两条既无单号也无码的包裹：id 不同 → 键不同（不会被合并掉）
        val a = dedupeKeyOf("TAOBAO", null, null, "菜鸟驿站", itemId = "111")
        val b = dedupeKeyOf("TAOBAO", null, null, "菜鸟驿站", itemId = "222")
        assertTrue(a != b, "同平台无单号无码的包裹必须按 id 区分")
    }
}