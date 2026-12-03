package com.haooz.chedule.qingdan

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 教务凭据存储（0.6.0，学校定制·地基）：学号 / 正方密码 / WebVPN 密码
 * 只存本机，Android Keystore 的 AES-GCM 密钥加密后落一个**独立的
 * SharedPreferences 文件**（`edu_secure_credentials`）。
 *
 * 与备份的衔接（红线）：统一备份只读 pref 表白名单命名空间 + qd 段 +
 * 课表段，本文件既不是 pref 命名空间、也不在附件目录，天然不在包内；
 * `edu_import_prefs`（原版导入偏好）同样被白名单排除。凭据绝不打日志、
 * 绝不出现在除登录提交以外的任何网络请求中。
 */
object EduCredentials {
    private const val PREFS_NAME = "edu_secure_credentials"
    private const val KEY_ALIAS = "youshi_edu_credentials_aes"
    private const val K_STUDENT_ID = "student_id"
    private const val K_ZF_PASSWORD = "zf_password"
    private const val K_VPN_PASSWORD = "vpn_password"
    private const val K_AUTO_LOGIN = "auto_login_enabled"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ── Keystore AES-GCM ──────────────────────────────────────

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let {
            return it.secretKey
        }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore",
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val packed = cipher.iv + body
        return Base64.encodeToString(packed, Base64.NO_WRAP)
    }

    private fun decrypt(packed64: String): String? = runCatching {
        val packed = Base64.decode(packed64, Base64.NO_WRAP)
        if (packed.size <= 12) return null
        val iv = packed.copyOfRange(0, 12)
        val body = packed.copyOfRange(12, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(body), Charsets.UTF_8)
    }.getOrNull()

    // ── 对外 API ─────────────────────────────────────────────

    fun hasCredentials(context: Context): Boolean =
        !prefs(context).getString(K_STUDENT_ID, null).isNullOrEmpty()

    fun studentId(context: Context): String? =
        prefs(context).getString(K_STUDENT_ID, null)?.let { decrypt(it) }

    fun zhengfangPassword(context: Context): String? =
        prefs(context).getString(K_ZF_PASSWORD, null)?.let { decrypt(it) }

    /** WebVPN 密码未单独填时回落到正方密码（多数学校同口令）。 */
    fun webvpnPassword(context: Context): String? =
        prefs(context).getString(K_VPN_PASSWORD, null)?.let { decrypt(it) }
            ?: zhengfangPassword(context)

    fun save(
        context: Context,
        studentId: String,
        zhengfangPassword: String,
        webvpnPassword: String,
    ) {
        prefs(context).edit()
            .putString(K_STUDENT_ID, encrypt(studentId.trim()))
            .putString(K_ZF_PASSWORD, encrypt(zhengfangPassword))
            .apply {
                if (webvpnPassword.isEmpty()) remove(K_VPN_PASSWORD)
                else putString(K_VPN_PASSWORD, encrypt(webvpnPassword))
            }
            .apply()
    }

    fun autoLoginEnabled(context: Context): Boolean =
        prefs(context).getBoolean(K_AUTO_LOGIN, false)

    fun setAutoLoginEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(K_AUTO_LOGIN, enabled).apply()
    }

    /** 清除已保存的教务账号：密文与 Keystore 密钥别名一并销毁，不可恢复。 */
    fun clearAll(context: Context) {
        prefs(context).edit().clear().apply()
        runCatching {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
        }
    }
}
