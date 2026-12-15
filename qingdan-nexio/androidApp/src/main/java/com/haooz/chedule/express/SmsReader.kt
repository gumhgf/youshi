// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat

/**
 * 本机短信读取（仅取件码）。
 *
 * 口径（调研报告 §3.3.3 / §3.3.4）：
 * - 只投影 `body` 与 `date` 两列——**不读发件人号码、不读联系人**；
 * - 已读+未读都扫（取件短信常被通知栏预览后仍未读，只扫已读会漏；与码上取不同，这是有意为之）；
 * - 只在 IO 线程调用，调用方负责切线程；
 * - 报文原文只在本机内存里过一遍解析器，落库的只有截断 120 字的摘要与取件码。
 */
object SmsReader {

    /** 读短信权限当前是否已授予。 */
    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * 扫最近 [days] 天的收件箱并解析出取件码。
     *
     * @param days 扫描范围（设置项：1 / 3 / 7，默认 3）
     * @return 解析成功的记录（可能为空）；无权限/查询失败返回空列表，不抛异常。
     */
    fun scan(context: Context, days: Int = 3): List<SmsPickupParseResult> {
        if (!hasPermission(context)) return emptyList()
        val since = System.currentTimeMillis() - days.coerceIn(1, 7) * 86_400_000L
        val out = mutableListOf<SmsPickupParseResult>()
        runCatching {
            val cursor = context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms.BODY, Telephony.Sms.DATE),
                "${Telephony.Sms.DATE} >= ?",
                arrayOf(since.toString()),
                "${Telephony.Sms.DATE} DESC",
            ) ?: return emptyList()
            cursor.use { c ->
                val bodyIdx = c.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = c.getColumnIndex(Telephony.Sms.DATE)
                if (bodyIdx < 0 || dateIdx < 0) return@use
                while (c.moveToNext()) {
                    val body = c.getString(bodyIdx) ?: continue
                    val date = c.getLong(dateIdx)
                    SmsPickupParser.parse(body, date)?.let { out += it }
                }
            }
        }
        return out
    }

    /**
     * 把扫描结果合并进仓库。
     *
     * @return 本次**新增**的条数（已存在或被 tombstone 挡住的都不算新增），
     *         供「只有新取件码才通知」的口径使用。
     */
    fun mergeInto(repo: ExpressRepository, results: List<SmsPickupParseResult>): Int {
        var added = 0
        results.forEach { r ->
            val existed = repo.findById(r.dedupeId) != null
            val wrote = repo.mergeScanned(
                id = r.dedupeId,
                code = r.code,
                carrier = r.carrier,
                station = r.station,
                smsExcerpt = r.excerpt,
                receivedAt = r.receivedAt,
            )
            if (wrote && !existed) added++
        }
        return added
    }
}