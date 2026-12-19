// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express.platform

import android.content.Context
import com.haooz.chedule.express.platform.model.Credential
import com.haooz.chedule.express.platform.model.Platform
import com.haooz.chedule.security.KeystoreAes
import org.json.JSONObject

/**
 * 平台凭据存储（0.8.x）。
 *
 * 口径：
 * - **只经 [KeystoreAes] 加密**后存独立 prefs（`express_platform_credentials`），
 *   Android Keystore AES-GCM，别名 `youshi_express_platform_aes`；
 * - **不进备份包**（备份侧是显式表/键白名单，这个 prefs 不在其中）；
 * - **不写日志**（token/Cookie 只在内存里过一遍）；
 * - 退出登录立即删（[clear]）。
 *
 * 与 mashangqu 的 CredentialStore 同思路，换成我们的 Keystore 实现——
 * 本项目不引 androidx.security:security-crypto。
 */
class ExpressCredentialStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val aes = KeystoreAes(KEY_ALIAS)

    fun save(cred: Credential) {
        val json = JSONObject().apply {
            put("platform", cred.platform.name)
            put("token", cred.token)
            put("capturedAt", cred.capturedAt)
            val extra = JSONObject()
            cred.extra.forEach { (k, v) -> extra.put(k, v) }
            put("extra", extra)
        }
        prefs.edit().putString(cred.platform.name, aes.encrypt(json.toString())).apply()
    }

    /**
     * 读取凭据。
     *
     * 解密失败（Keystore 密钥被清、系统恢复备份后密钥不匹配等）会返回 null 并**清掉该条**：
     * 留着一条解不开的密文没有意义，留着还会让"我明明登录过"反复出现。
     * 调用方据此把该平台当未登录，用户重新登录即可。
     */
    fun load(platform: Platform): Credential? = runCatching {
        val raw = prefs.getString(platform.name, null) ?: return null
        val plain = aes.decrypt(raw)
        if (plain == null) {
            // 密钥失效：清掉坏数据，避免每次启动都重试
            prefs.edit().remove(platform.name).apply()
            return null
        }
        val json = JSONObject(plain)
        val extraJson = json.optJSONObject("extra") ?: JSONObject()
        val extra = buildMap { for (k in extraJson.keys()) put(k, extraJson.optString(k)) }
        Credential(
            platform = platform,
            token = json.optString("token"),
            extra = extra,
            capturedAt = json.optLong("capturedAt"),
        )
    }.getOrNull()

    fun clear(platform: Platform) {
        prefs.edit().remove(platform.name).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS = "express_platform_credentials"
        private const val KEY_ALIAS = "youshi_express_platform_aes"
    }
}