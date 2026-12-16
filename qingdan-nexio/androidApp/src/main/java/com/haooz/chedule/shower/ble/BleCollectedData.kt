// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.shower.ble

/**
 * 采集到的消费数据。
 *
 * 为什么带两样：
 * - [payload] 给本地校验用（长度 ≥42、首字节 0x80）；
 * - [rawFrameText] 是**原始线上帧文本**（`#...` 不含换行），新版结算接口
 *   `/order/bluetooth/app/upload/data` 的 `xfData` 必须用它，且上传值与签名的大小写
 *   要一致——直接传纯 hex 会被判「签名错误」。
 *
 * 无原始帧（旧固件/测试）时 [rawFrameText] 为 null，调用方回退到
 * [BleFrame.frameTextForPayload] 重新构造。
 */
data class BleCollectedData(
    val payload: ByteArray,
    val rawFrameText: String? = null,
) {
    // ByteArray 的 equals/hashCode 是引用语义，data class 要手动给值语义
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BleCollectedData) return false
        return payload.contentEquals(other.payload) && rawFrameText == other.rawFrameText
    }

    override fun hashCode(): Int = 31 * payload.contentHashCode() + (rawFrameText?.hashCode() ?: 0)
}
