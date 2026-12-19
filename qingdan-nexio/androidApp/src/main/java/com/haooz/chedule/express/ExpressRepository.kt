// Copyright (C) 2026 Haooz · AGPL-3.0-only

package com.haooz.chedule.express

import android.content.Context
import com.haooz.chedule.data.storage.SqliteStorage

/**
 * 快递模块的数据仓库（schema 14 的三张 express_* 表）。
 *
 * 口径（与调研报告 §3.3.2 一致）：
 * - 三张表**不进备份包**（备份侧是显式列举表白名单，这里不做任何导出）；
 * - 取件码删除走**软删**（`deleted = 1`），扫描合并时同 id 命中已删记录直接跳过，不复活；
 * - 短信扫描合并**不回退已取状态**（UPDATE 分支不碰 picked/picked_at）；
 * - 方言是 SQLite 3.18：没有 `ON CONFLICT DO UPDATE`，统一「先 UPDATE，返回 0 行再 INSERT」。
 *
 * 平台凭据**不在这里**——它们只经 Keystore 加密后存独立 prefs，退出即删。
 */
class ExpressRepository(context: Context) {

    private val db = SqliteStorage.qingdanDatabase(context.applicationContext)
    private val q = db.expressQueries

    // ── 取件码：读 ────────────────────────────────────────────────

    /** 待取（未删未取），按收到时间倒序。 */
    fun pending(): List<ExpressPickup> =
        q.selectPendingPickups().executeAsList().map(::toPickup)

    /** 已取（未删），按取出时间倒序；撤销就从这里回去。 */
    fun picked(): List<ExpressPickup> =
        q.selectPickedPickups().executeAsList().map(::toPickup)

    fun pendingCount(): Long = q.countPendingPickups().executeAsOne()

    fun findById(id: String): ExpressPickup? =
        q.selectPickupById(id).executeAsOneOrNull()?.let(::toPickup)

    // ── 取件码：写 ────────────────────────────────────────────────

    /**
     * 扫描合并一条短信识别结果。
     *
     * @return true = 写入了（新增或更新）；false = 命中已软删的 tombstone，跳过（不复活）。
     */
    fun mergeScanned(
        id: String,
        code: String,
        carrier: String,
        station: String,
        smsExcerpt: String?,
        receivedAt: Long,
    ): Boolean {
        val now = System.currentTimeMillis()
        // 同 upsertParcel：查-改-插三步要原子，否则并发扫描会主键冲突
        return db.transactionWithResult {
            val existing = q.selectPickupById(id).executeAsOneOrNull()
            if (existing != null) {
                if (existing.deleted != 0L) return@transactionWithResult false // tombstone：删过的不要被扫回来
                q.updatePickupFromScan(
                    carrier = carrier,
                    station = station,
                    sms_excerpt = smsExcerpt,
                    updated_at = now,
                    id = id,
                )
                return@transactionWithResult true
            }
            q.insertPickupFromScan(
                id = id,
                code = code,
                carrier = carrier,
                station = station,
                source = ExpressSource.SMS.name,
                sms_excerpt = smsExcerpt,
                received_at = receivedAt,
                created_at = now,
                updated_at = now,
            )
            true
        }
    }

    /** 手动添加 / 粘贴解析：直接落库（不受扫描去重影响）。 */
    fun addManual(
        code: String,
        carrier: String,
        station: String,
        note: String?,
        receivedAt: Long = System.currentTimeMillis(),
    ): String {
        val id = "manual|" + java.util.UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        q.insertPickup(
            id = id,
            code = code,
            carrier = carrier,
            station = station,
            source = ExpressSource.MANUAL.name,
            note = note,
            received_at = receivedAt,
            created_at = now,
            updated_at = now,
        )
        return id
    }

    fun markPicked(id: String) {
        val now = System.currentTimeMillis()
        q.markPicked(picked_at = now, updated_at = now, id = id)
    }

    fun markUnpicked(id: String) {
        q.markUnpicked(updated_at = System.currentTimeMillis(), id = id)
    }

    /** 软删：保留行做 tombstone，避免被下一次短信扫描复活。 */
    fun softDelete(id: String) {
        q.softDeletePickup(updated_at = System.currentTimeMillis(), id = id)
    }

    /**
     * 过期清理（设置里「超期自动移出待取」关闭时不要调用）：
     * - 未取且收到超过 [pendingDays] 天 → 标已取并移出待取（驿站超期退回的现实口径）；
     * - 已取超过 [pickedDays] 天 → 真删。
     */
    fun expireStale(pendingDays: Int = 14, pickedDays: Int = 30) {
        val now = System.currentTimeMillis()
        val dayMs = 86_400_000L
        q.expireStalePickups(
            picked_at = now,
            updated_at = now,
            received_at = now - pendingDays * dayMs,
        )
        q.purgeOldPickedPickups(picked_at = now - pickedDays * dayMs)
    }

    /** 清空（设置里的「清空快递记录」）：只清本地记录，不动平台凭据。 */
    fun clearPickups() = q.clearAllPickups()

    // ── 平台包裹 ─────────────────────────────────────────────────

    fun parcels(status: ExpressParcelStatus? = null): List<ExpressParcel> =
        (if (status == null) q.selectAllParcels() else q.selectParcelsByStatus(status.name))
            .executeAsList()
            .map(::toParcel)

    fun waitingCount(): Long = q.countWaitingParcels().executeAsOne()

    /**
     * 写入/更新一条平台包裹。
     *
     * SQLite 3.18 没有 `ON CONFLICT DO UPDATE`（3.24 才有），所以是「先 UPDATE，0 行再 INSERT」。
     * **必须包在事务里**：两个线程同时 UPDATE 到 0 行、又同时 INSERT 时，后一个会因主键冲突抛异常
     * （冒烟时表现为刷新偶发崩溃）。事务让这两步原子化。
     */
    fun upsertParcel(p: ExpressParcel) {
        db.transaction {
            val updated = q.updateParcel(
                pickup_code = p.pickupCode,
                station = p.station,
                status = p.status.name,
                carrier = p.carrier,
                goods_name = p.goodsName,
                arrived_at = p.arrivedAt,
                raw_updated_at = p.rawUpdatedAt,
                dedupe_key = p.dedupeKey,
            ).value
            if (updated == 0L) {
                q.insertParcel(
                    dedupe_key = p.dedupeKey,
                    platform = p.platform,
                    tracking_no = p.trackingNo,
                    pickup_code = p.pickupCode,
                    station = p.station,
                    status = p.status.name,
                    carrier = p.carrier,
                    goods_name = p.goodsName,
                    arrived_at = p.arrivedAt,
                    raw_updated_at = p.rawUpdatedAt,
                )
            }
        }
    }

    fun deleteParcel(dedupeKey: String) = q.deleteParcel(dedupeKey)

    /** 单平台失效时只清该平台缓存，其余平台照常可用（错误隔离）。 */
    fun deletePlatform(platform: String) = q.deleteParcelsByPlatform(platform)

    fun clearParcels() = q.clearAllParcels()

    // ── 跟踪单 ───────────────────────────────────────────────────

    fun tracked(): List<String> = q.selectTracked().executeAsList().map { it.tracking_no }

    fun track(trackingNo: String, platform: String = "") {
        q.upsertTracked(tracking_no = trackingNo, platform = platform, added_at = System.currentTimeMillis())
    }

    fun untrack(trackingNo: String) = q.deleteTracked(trackingNo)

    fun clearTracked() = q.clearAllTracked()

    // ── 映射 ────────────────────────────────────────────────────

    private fun toPickup(r: com.haooz.chedule.data.db.Express_pickup): ExpressPickup = ExpressPickup(
        id = r.id,
        code = r.code,
        carrier = r.carrier,
        station = r.station,
        source = runCatching { ExpressSource.valueOf(r.source) }.getOrDefault(ExpressSource.MANUAL),
        smsExcerpt = r.sms_excerpt,
        note = r.note,
        receivedAt = r.received_at,
        picked = r.picked != 0L,
        pickedAt = r.picked_at,
    )

    private fun toParcel(r: com.haooz.chedule.data.db.Express_parcel): ExpressParcel = ExpressParcel(
        dedupeKey = r.dedupe_key,
        platform = r.platform,
        trackingNo = r.tracking_no,
        pickupCode = r.pickup_code,
        station = r.station,
        status = runCatching { ExpressParcelStatus.valueOf(r.status) }
            .getOrDefault(ExpressParcelStatus.UNKNOWN),
        carrier = r.carrier,
        goodsName = r.goods_name,
        arrivedAt = r.arrived_at,
        rawUpdatedAt = r.raw_updated_at,
    )
}