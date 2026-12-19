package com.haooz.chedule.campus

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.haooz.chedule.campus.power.AcGranularity
import com.haooz.chedule.campus.power.AcPowerApi
import com.haooz.chedule.campus.power.AcPowerStore
import com.haooz.chedule.campus.power.DormPowerRepository
import com.haooz.chedule.campus.power.DormPowerStore
import com.haooz.chedule.data.storage.AppStorage
import com.haooz.chedule.profile.UserProfile
import com.haooz.chedule.qingdan.EduAcademic
import com.haooz.chedule.qingdan.EduCredentials
import com.haooz.chedule.qingdan.EduGradeRepo
import com.haooz.chedule.shower.ShowerApi
import com.haooz.chedule.shower.ShowerStore
import com.haooz.chedule.ui.components.CachedPower
import com.haooz.chedule.ui.components.PowerCache
import com.haooz.chedule.ui.components.PowerCardPrefs
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal enum class CampusService { Shower, Dorm, Ac }

internal data class CampusDashboardSnapshot(
    val hasSavedEduAccount: Boolean = false,
    val gpa: Double? = null,
    val gradeCount: Int? = null,
    val credits: Double? = null,
    val passed: Int? = null,
    val inProgress: Int? = null,
    val eduUpdatedAt: Long = 0,
    val showerConnected: Boolean = false,
    val showerUsing: Boolean = false,
    val showerDevices: Int = 0,
    val dormBound: Boolean = false,
    val acBound: Boolean = false,
    val dorm: CachedPower? = null,
    val ac: CachedPower? = null,
    val dormSeries: List<Float> = emptyList(),
    val acSeries: List<Float> = emptyList(),
    val powerMode: String = PowerCardPrefs.MODE_BOTH,
    val ttlMinutes: Int = 5,
    val chartKind: String = "smooth",
    val chartSource: String = "usage",
)

internal class CampusDashboardState(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    var snapshot by mutableStateOf(CampusDashboardSnapshot())
        private set
    var loading by mutableStateOf(true)
        private set
    var loadFailed by mutableStateOf(false)
        private set
    var refreshing by mutableStateOf(emptySet<CampusService>())
        private set
    var failed by mutableStateOf(emptySet<CampusService>())
        private set
    var showerAmount by mutableStateOf<String?>(null)
        private set
    var showerUpdatedAt by mutableStateOf(0L)
        private set
    private var showerAccount: String? = null
    private val reloadMutex = Mutex()

    fun reload(refreshShower: Boolean = false) {
        scope.launch {
            reloadMutex.withLock {
                try {
                    val next = withContext(Dispatchers.IO) { readSnapshot() }
                    snapshot = next
                    loadFailed = false
                    if (refreshShower && next.showerConnected && ShowerStore(context).shouldRefreshBalance()) {
                        refresh(CampusService.Shower)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    loadFailed = true
                } finally {
                    loading = false
                }
            }
        }
    }

    fun refresh(service: CampusService) {
        if (service in refreshing) return
        refreshing = refreshing + service
        failed = failed - service
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    when (service) {
                        CampusService.Shower -> {
                            val store = ShowerStore(context)
                            val auth = store.auth() ?: error("请先登录洗澡账号")
                            store.markBalanceAttempt()
                            val balance = ShowerApi().balance(auth)
                            store.saveBalance(auth, balance)
                            withContext(Dispatchers.Main) {
                                if (auth.phone == showerAccount && store.auth()?.accountId == auth.accountId) {
                                    showerAmount = balance.amount
                                    showerUpdatedAt = System.currentTimeMillis()
                                }
                            }
                        }
                        CampusService.Dorm -> {
                            val dashboard = DormPowerRepository(context).refresh(YearMonth.now().toString())
                            val balance = dashboard.reading.balanceYuan ?: error("未返回余额")
                            PowerCache.writeDorm(balance)
                            PowerCache.writeDormSeries(dashboard.daily.takeLast(14).mapNotNull { it.usedKwh?.toFloat() })
                        }
                        CampusService.Ac -> {
                            val store = AcPowerStore(context)
                            val api = AcPowerApi(store)
                            val device = store.selectedDeviceId().ifBlank {
                                api.devices().firstOrNull()?.deviceId.orEmpty()
                            }
                            check(device.isNotBlank()) { "未找到绑定设备" }
                            val current = api.state(device)
                            PowerCache.writeAc(current.remainKwh)
                            try {
                                val daily = api.usage(AcGranularity.Day, device)
                                PowerCache.writeAcSeries(daily.takeLast(14).map { it.value.toFloat() })
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                Unit
                            }
                        }
                    }
                }
                reload()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = failed + service
            } finally {
                refreshing = refreshing - service
            }
        }
    }

    private suspend fun readSnapshot(): CampusDashboardSnapshot {
        val academic = EduAcademic.loadCached(context)
        val latest = EduGradeRepo.snapshots(context).maxByOrNull { it.fetchedAt }
        val shower = ShowerStore(context)
        val account = shower.auth()?.phone
        val cachedBalance = shower.cachedBalance()
        val balanceAt = shower.balanceUpdatedAt()
        withContext(Dispatchers.Main) {
            if (account != showerAccount) {
                showerAccount = account
                showerAmount = null
                showerUpdatedAt = 0L
                failed = failed - CampusService.Shower
            }
            showerAmount = cachedBalance?.amount
            showerUpdatedAt = balanceAt
        }
        val dorm = DormPowerStore(context)
        val source = PowerCardPrefs.heroSource()
        return CampusDashboardSnapshot(
            hasSavedEduAccount = !EduCredentials.studentId(context).isNullOrBlank(),
            gpa = academic?.summary?.gpa,
            gradeCount = latest?.gradeCount,
            credits = latest?.credits,
            passed = academic?.summary?.passed,
            inProgress = academic?.summary?.inProgress,
            eduUpdatedAt = maxOf(academic?.savedAt ?: 0L, latest?.fetchedAt ?: 0L),
            showerConnected = account != null,
            // 0.8.x 修 stale：只认蓝牙会话（真在用水）；pending 只是「命令已发待核对」的落盘标记，
            // 进程被杀后会残留，不能当「正在用水」
            showerUsing = shower.usingWater(),
            showerDevices = if (account != null) shower.devices().size else 0,
            dormBound = dorm.loadConfig() != null,
            acBound = AcPowerStore(context).hasOpenid(),
            dorm = PowerCache.readDorm(),
            ac = PowerCache.readAc(),
            dormSeries = if (source == "balance") {
                dorm.samples().takeLast(14).map { it.balanceYuan.toFloat() }
            } else PowerCache.readDormSeries(),
            acSeries = PowerCache.readAcSeries(),
            powerMode = PowerCardPrefs.mode(),
            ttlMinutes = PowerCardPrefs.ttlMinutes(),
            chartKind = PowerCardPrefs.heroChart(),
            chartSource = source,
        )
    }
}

@Composable
internal fun rememberCampusDashboardState(visible: Boolean, lifeVisible: Boolean): CampusDashboardState {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val state = remember(context, scope) { CampusDashboardState(context, scope) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(visible, lifeVisible) {
        if (visible) {
            UserProfile.load(context)
            state.reload(refreshShower = lifeVisible)
        }
    }
    DisposableEffect(lifecycle, visible) {
        val observer = LifecycleEventObserver { _, event ->
            if (visible && event == Lifecycle.Event.ON_RESUME) state.reload()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(state) {
        val stores = listOf("power_card_prefs", "power_cache").map { AppStorage.store(it) }
        val subscriptions = stores.map { store -> store to store.registerListener { state.reload() } }
        onDispose { subscriptions.forEach { (store, subscription) -> store.unregisterListener(subscription) } }
    }
    DisposableEffect(context, state) {
        val preferences = context.getSharedPreferences("shower_account", Context.MODE_PRIVATE)
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> state.reload() }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return state
}
