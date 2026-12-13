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

    fun encrypt(plain: String): String = aes.encrypt(plain)

    fun decrypt(encoded: String): String? = aes.decrypt(encoded)
}
