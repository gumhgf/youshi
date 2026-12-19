// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Keystore AES-GCM 加解密的**唯一实现**。
 *
 * 之前教务凭据、洗澡账号、空调 openid 各自抄了一份逐字节相同的实现，只有密钥别名不同。
 * 这里按别名参数化：`KeystoreAes("youshi_shower_accounts_aes")`。
 *
 * 格式：`Base64(iv(12) + cipherBody)`，GCM tag 128 bit。别名不同则密钥相互独立，
 * 清理某一边不会波及另一边（与原实现口径一致）。
 */
class KeystoreAes(private val keyAlias: String) {

    /**
     * 缓存的 SecretKey（0.8.x 性能）：`secretKey()` 每次都要 load KeyStore + getEntry，
     * 在进入洗澡页这类路径上会被连续调好几次（auth / balance / bleSession），
     * 主线程同步做下来就是掉帧。SecretKey 实例本身线程安全、且同一别名不会变，
     * 缓存一份即可；密钥被系统清掉时下一次加解密失败会抛异常，调用方按既有口径处理。
     */
    @Volatile
    private var cachedKey: SecretKey? = null

    private fun secretKey(): SecretKey {
        cachedKey?.let { return it }
        synchronized(this) {
            cachedKey?.let { return it }
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry)?.let {
                cachedKey = it.secretKey
                return it.secretKey
            }
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            generator.init(
                KeyGenParameterSpec.Builder(
                    keyAlias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            return generator.generateKey().also { cachedKey = it }
        }
    }

    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv + body, Base64.NO_WRAP)
    }

    fun decrypt(encoded: String): String? = runCatching {
        val raw = Base64.decode(encoded, Base64.NO_WRAP)
        if (raw.size <= 12) return@runCatching null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, raw.copyOfRange(0, 12)))
        String(cipher.doFinal(raw.copyOfRange(12, raw.size)), Charsets.UTF_8)
    }.getOrNull()
}
