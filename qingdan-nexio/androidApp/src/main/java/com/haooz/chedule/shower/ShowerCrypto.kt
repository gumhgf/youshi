package com.haooz.chedule.shower

import com.haooz.chedule.security.KeystoreAes

/**
 * 洗澡账号的本地加密（0.6.2，校园服务）。
 *
 * 实现已统一到 [KeystoreAes]；这里只保留**独立的密钥别名**——
 * 教务与洗澡是两套账号，任何一边清理都不应波及另一边。
 */
internal object ShowerCrypto {
    private val aes = KeystoreAes("youshi_shower_accounts_aes")

    /**
     * 解密结果缓存（0.8.x 性能）：同一个密文反复解密（auth / balance / bleSession 在进入
     * 洗澡页时会被调多次）每次都要走 Keystore，主线程同步做会掉帧。
     * 以密文本身为 key（密文变了自然换 key），只保留最近几条，不会无界增长。
     */
    private val cache = object : LinkedHashMap<String, String?>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String?>?): Boolean =
            size > 16
    }

    fun encrypt(plain: String): String = aes.encrypt(plain)

    fun decrypt(encoded: String): String? {
        synchronized(cache) { cache[encoded]?.let { return it } }
        val plain = aes.decrypt(encoded)
        synchronized(cache) { cache[encoded] = plain }
        return plain
    }
}
