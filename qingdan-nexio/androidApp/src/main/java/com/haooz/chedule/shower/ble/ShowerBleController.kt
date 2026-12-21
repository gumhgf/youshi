package com.haooz.chedule.shower.ble

import android.content.Context
import com.haooz.chedule.shower.ShowerApi
import com.haooz.chedule.shower.ShowerAuth
import com.haooz.chedule.shower.ShowerDevice
import com.haooz.chedule.shower.ShowerSessionExpired
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

/** Local transaction details are persisted before the command that may open the valve. */
data class BleSession(val sn: String, val mac: String, val consumeDate: String, val orderNo: String, val accountPhone: String = "") {
    fun json() = JSONObject().put("sn", sn).put("mac", mac).put("consumeDate", consumeDate).put("orderNo", orderNo).put("accountPhone", accountPhone)
    companion object { fun from(json: JSONObject) = BleSession(json.getString("sn"), json.getString("mac"),
        json.optString("consumeDate"), json.optString("orderNo"), json.optString("accountPhone")) }
}

sealed interface BleOpenResult {
    data class Opened(
        val session: BleSession,
        /** 本次开水顺带结算掉了上一笔遗留用水。 */
        val settledPrevious: Boolean = false,
    ) : BleOpenResult
    data class Resumed(val session: BleSession) : BleOpenResult
    data class Recovered(val message: String) : BleOpenResult
    data class Unconfirmed(val message: String) : BleOpenResult
    data class Failed(val message: String) : BleOpenResult
}

sealed interface BleInspection {
    data object Running : BleInspection
    data object Settled : BleInspection
    data class Pending(val message: String) : BleInspection
}

/** Based on LinYu's MIT-licensed FF00/FF01/FF02 protocol implementation. */
class ShowerBleController(context: Context, private val api: ShowerApi) {
    private val ble = BleController(context)
    fun disconnect() = ble.disconnect()
    val isBluetoothOn get() = ble.isBluetoothOn

    private suspend fun connect(mac: String): String? = when (val result = ble.connect(mac)) {
        BleConnectResult.Ready -> null
        BleConnectResult.NoService -> "设备没有蓝牙水控服务，请检查绑定的设备"
        is BleConnectResult.Failed -> result.reason
    }

    suspend fun open(device: ShowerDevice, auth: ShowerAuth, previous: BleSession?,
        onPrepared: (BleSession) -> Unit): BleOpenResult {
        require(previous == null || previous.accountPhone.isBlank() || previous.accountPhone == auth.phone) { "请使用开水时的账户" }
        if (!device.controlMac.matches(Regex("[0-9A-F]{12}"))) return BleOpenResult.Failed("设备蓝牙地址无效，请重新绑定")
        connect(device.controlMac)?.let { return BleOpenResult.Failed(it) }
        var state = ble.query() ?: run {
            ble.disconnect()
            return BleOpenResult.Failed("设备未响应，请靠近热水器重试")
        }

        // ── 自愈：设备非空闲时按上游口径处理 ────────────────────────────────
        // state 0=空闲；3/6=有未结算的遗留数据；其它=仍在用水。
        var settledPrevious = false
        if (state.state != 0) {
            if (state.state != 3 && state.state != 6) {
                // 设备还在用水：先关阀，再重连结算上一笔，然后继续本次开水。
                // 不这么做的话用户只能等别人结算完，设备会一直卡在「正在使用中」。
                if (!ble.closeValve()) {
                    ble.disconnect()
                    return BleOpenResult.Failed("未能关闭上一笔用水，请靠近热水器重试")
                }
                // ⚠️ 必须重连后再采集（旧连接上采集会产生无效账单）。
                reconnect(device.controlMac)?.let {
                    return BleOpenResult.Failed("已关闭上一笔用水，但重连结算失败，请重试")
                }
                state = ble.query() ?: run {
                    ble.disconnect()
                    return BleOpenResult.Failed("已关闭上一笔用水，但设备未响应，请重试")
                }
                if (state.state != 0 && state.state != 3 && state.state != 6) {
                    ble.disconnect()
                    return BleOpenResult.Failed("设备仍在用水，请靠近热水器重试")
                }
            }
            if (state.state == 3 || state.state == 6) {
                // 有遗留数据：重连 → 采集 → 上传结算 → 写回，然后刷新到空闲再开水。
                reconnect(device.controlMac)?.let {
                    return BleOpenResult.Failed("重连结算失败，请重试")
                }
                state = ble.query() ?: run {
                    ble.disconnect()
                    return BleOpenResult.Failed("设备未响应，请重试")
                }
                val settleError = settle(state, auth)
                if (settleError != null) {
                    ble.disconnect()
                    return BleOpenResult.Failed(settleError)
                }
                settledPrevious = true
                state = refreshIdleState(device.controlMac) ?: run {
                    ble.disconnect()
                    return BleOpenResult.Recovered("上一笔用水已结算，请靠近后重试开水")
                }
            } else {
                // 关阀后状态已正常（0）：本次开水顺带结算掉了上一笔。
                settledPrevious = true
            }
        }

        if (previous != null) {
            ble.disconnect()
            return BleOpenResult.Failed("上次开水结果待确认，请先刷新状态")
        }
        val rate = try { withContext(Dispatchers.IO) { api.bleRate(auth, device, state) } }
            catch (e: CancellationException) { throw e }
            catch (e: ShowerSessionExpired) { throw e }
            catch (e: Exception) { return BleOpenResult.Failed(e.message ?: "获取蓝牙费率失败") }
        val session = BleSession(device.sn, device.controlMac, rate.consumeDate, rate.orderNo, auth.phone)
        onPrepared(session)
        // From here on a timeout is unknown, never a safe retry.
        return if (ble.writeRate(rate.data)) BleOpenResult.Opened(session, settledPrevious = settledPrevious)
        else BleOpenResult.Unconfirmed("开水指令已发送，但设备未确认。请核对水流后刷新状态")
    }

    /** Read-only confirmation: do not send another rate or settle a bill while waiting. */
    suspend fun confirmRunning(session: BleSession, auth: ShowerAuth): Boolean {
        require(session.accountPhone.isBlank() || session.accountPhone == auth.phone) { "请使用开水时的账户" }
        if (connect(session.mac) != null) return false
        val state = ble.query(timeoutMs = 1_000) ?: return false
        return state.state != 0 && state.state != 3 && state.state != 6
    }

    suspend fun inspect(session: BleSession, auth: ShowerAuth): BleInspection {
        require(session.accountPhone.isBlank() || session.accountPhone == auth.phone) { "请使用开水时的账户" }
        connect(session.mac)?.let { return BleInspection.Pending(it) }
        val state = ble.query() ?: return BleInspection.Pending("设备未响应，请靠近后重试")
        return when (state.state) {
            0 -> BleInspection.Settled
            3, 6 -> {
                val error = settle(state, auth)
                if (error == null) BleInspection.Settled else BleInspection.Pending(error)
            }
            else -> BleInspection.Running
        }
    }

    suspend fun close(session: BleSession, auth: ShowerAuth): BleInspection {
        require(session.accountPhone.isBlank() || session.accountPhone == auth.phone) { "请使用开水时的账户" }
        connect(session.mac)?.let { return BleInspection.Pending(it) }
        val before = ble.query() ?: return BleInspection.Pending("设备未响应，未发送关水指令")
        if (before.state == 0) return BleInspection.Settled
        if (before.state == 3 || before.state == 6) {
            val error = settle(before, auth)
            return if (error == null) BleInspection.Settled else BleInspection.Pending(error)
        }
        if (!ble.closeValve()) return BleInspection.Pending("关水未确认，请检查水流并重试")
        // LinYu observed that collecting on the original connection can produce an invalid bill.
        ble.disconnect()
        var error = connect(session.mac)
        if (error != null) { delay(500); error = connect(session.mac) }
        if (error != null) return BleInspection.Pending("水已关闭，但结算未完成；靠近设备后点击重试")
        val after = ble.query() ?: return BleInspection.Pending("水已关闭，但结算状态未确认")
        val settleError = settle(after, auth)
        if (settleError != null) {
            runCatching { withContext(Dispatchers.IO) { api.bleFail(auth, session.consumeDate) } }
            return BleInspection.Pending("水已关闭，但结算未完成：$settleError")
        }
        return BleInspection.Settled
    }

    /**
     * 断开后重连（300ms 间隔，失败再试一次 500ms）。
     *
     * ⚠️ **结算前必须先重连**：上游注释记录过「在原连接上采集会产生无效账单」，
     * 设备在旧连接上已推过上一笔的帧，直接采集会串账。这条是真机验证过的结论。
     *
     * @return null = 重连成功；非 null = 失败原因
     */
    private suspend fun reconnect(mac: String): String? {
        ble.disconnect()
        pause(300L)
        var error = connect(mac)
        if (error != null) {
            pause(500L)
            error = connect(mac)
        }
        return error
    }

    /**
     * 结算后刷新到空闲态：先等 250ms 直接查，查不到就重连再查。
     * 拿不到空闲态返回 null（调用方据此给「已结算、请重试」而不是「成功」）。
     */
    private suspend fun refreshIdleState(mac: String): DeviceQueryState? {
        pause(250L)
        ble.query()?.takeIf { it.state == 0 }?.let { return it }
        if (reconnect(mac) != null) return null
        return ble.query()?.takeIf { it.state == 0 }
    }

    private suspend fun pause(ms: Long) {
        withContext(Dispatchers.IO) { delay(ms) }
    }

    private suspend fun settle(state: DeviceQueryState, auth: ShowerAuth): String? {
        val collected = ble.collect()?.takeIf { it.payload.isNotEmpty() }
            ?: return "未能读取设备消费数据"
        val upload = try {
            withContext(Dispatchers.IO) {
                // 新版结算接口的 xfData 要原始线上帧文本（#...），不是纯 hex
                api.bleUpload(auth, state, collected.payload, collected.rawFrameText)
            }
        }
            catch (e: CancellationException) { throw e }
            catch (e: ShowerSessionExpired) { throw e }
            catch (e: Exception) { return e.message ?: "结算上传失败" }
        // 新版 /order/bluetooth/app/upload/data 直接返回完整线上帧 HEX（与 downData 同格式）；
        // 若不是线上帧，再按旧版 AES Base64 (`<前缀>-<dataHex>`) 兼容解密。
        val back = BleFrame.fromHex(upload.clData)?.takeIf(BleFrame::isWireFrame)
            ?: KlcxkjCrypto.decryptByAes(upload.clData)
                ?.substringAfter('-', "")
                ?.let(BleFrame::fromHex)
                ?.takeIf { it.isNotEmpty() }
            ?: return "结算已上传，但写回数据无效，请重试"
        return if (ble.writeBack(back)) null else "结算已上传，但设备写回失败，请重试"
    }
}
