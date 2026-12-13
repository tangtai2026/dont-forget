package dev.karasawaumi.dontforget.logic

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import dev.karasawaumi.dontforget.checklist.ContextIds
import dev.karasawaumi.dontforget.data.AppDatabase
import dev.karasawaumi.dontforget.data.ContextSettingEntity
import dev.karasawaumi.dontforget.data.EventKind
import dev.karasawaumi.dontforget.data.EventRecordEntity
import dev.karasawaumi.dontforget.data.PlaceEntity
import dev.karasawaumi.dontforget.data.PlaceIds
import dev.karasawaumi.dontforget.data.PlaceRepository
import dev.karasawaumi.dontforget.data.SettingsEntity
import dev.karasawaumi.dontforget.data.SettingsRepository
import dev.karasawaumi.dontforget.data.appliesOn
import dev.karasawaumi.dontforget.delivery.ReminderRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * 根据位置维护“在家”“外出”“在公司”的状态。离开家时提醒出门清单，回到家并持续达到回家清单等待时长时提醒回家清单，
 * 到达公司时提醒到公司清单，离开公司时提醒下班清单（规格文档第 3.2 节的 T2 到 T5）。
 *
 * 以家和公司为中心注册地理围栏，离开或进入时收到事件；之后的一段时间内接着接收位置更新，
 * 读数持续达到位置防抖时长才确认发生了转移（规格文档第 4.2 节）。公司还没有记录位置时只判断家。
 * 应用启动时先做一次起点判断，只确定状态，不触发清单。
 * 计时中的读数只保存在内存里，进程被结束后由下一次起点判断重新确定状态。
 */
class PlaceMonitor(
    private val context: Context,
    private val database: AppDatabase,
    private val placeRepository: PlaceRepository,
    private val settingsRepository: SettingsRepository,
    private val reminderRepository: ReminderRepository,
    private val scope: CoroutineScope,
) {
    private val manager = context.getSystemService(LocationManager::class.java)

    /** 读写状态和计时都串行进行，避免两次读数同时处理。 */
    private val mutex = Mutex()

    /** 做过起点判断之后才有跟踪器，之前收到的读数一律忽略。 */
    private var tracker: PlaceTracker? = null

    private var started = false

    /** 设备上无法使用地理围栏时，改为一直接收低频率的位置更新。 */
    private var polling = false

    private var geofenceUnavailable = false

    private var updatesRequested = false

    private var windowJob: Job? = null

    /** 最近一次定位与家的距离，单位是米。 */
    private var lastDistanceMeters: Double? = null

    private val listener = LocationListener { location -> onLocation(location) }

    /** 已确认的 WiFi 连接状态：是否连着家里的 WiFi、公司的 WiFi。没有记录 WiFi 的地点始终为 false。 */
    private var wifiHome = false

    private var wifiOffice = false

    private val wifiReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = onWifiChanged()
    }

    /** 监听服务启动后调用。 */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            ContextCompat.registerReceiver(
                context,
                wifiReceiver,
                IntentFilter(WifiManager.NETWORK_STATE_CHANGED_ACTION),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        // 启动时已经连着家里或公司的 WiFi 的话，直接算作已确认，不触发任何清单。
        scope.launch {
            val home = placeRepository.get(PlaceIds.HOME).wifiSsid
            val office = placeRepository.get(PlaceIds.OFFICE).wifiSsid
            val ssid = currentWifi()
            mutex.withLock {
                wifiHome = home != null && ssid == home
                wifiOffice = office != null && ssid == office
            }
        }
        scope.launch { determineStartState() }
        scope.launch {
            placeRepository.observePlaces().collect { places ->
                val home = places[PlaceIds.HOME]
                if (home?.lat == null || home?.lon == null) {
                    // 还没有记录家的位置，无法判断。
                    mutex.withLock { tracker = null }
                } else {
                    // 注册地理围栏单独进行，不耽误确定状态。
                    scope.launch { registerGeofence(home, places[PlaceIds.OFFICE]) }
                    // 之前因为不知道家的位置而无法确定状态时，现在重新确定。
                    mutex.withLock { if (tracker?.state == PlaceState.UNKNOWN) determineStartStateLocked() }
                }
            }
        }
    }

    /** 用户授权了位置权限之后调用：重新注册地理围栏，之前无法确定的状态也重新确定。 */
    fun onPermissionChanged() {
        if (!started) return
        scope.launch {
            val home = placeRepository.get(PlaceIds.HOME)
            if (home.lat != null && home.lon != null) {
                scope.launch { registerGeofence(home, placeRepository.get(PlaceIds.OFFICE)) }
            }
            mutex.withLock { if (tracker?.state == PlaceState.UNKNOWN) determineStartStateLocked() }
        }
    }

    /** 监听服务已经不在运行，停止接收位置更新。 */
    fun onServiceStopped() {
        windowJob?.cancel()
        windowJob = null
        removeUpdates()
        try {
            context.unregisterReceiver(wifiReceiver)
        } catch (_: IllegalArgumentException) {
            // 还没有注册成功。
        }
    }

    /** 当前连接的 WiFi 名称。读取名称需要位置权限和已开启的定位，不具备时返回 null。 */
    private fun currentWifi(): String? = placeRepository.currentWifiSsid()

    /**
     * WiFi 的连接状态变了。等够 WiFi 防抖时长后状态仍然如此才确认（规格文档第 4.2 节），
     * 确认后送出一次读数：连上家里或公司的 WiFi 算位于对应的范围之内，断开家里 WiFi 算离开了家。
     */
    private fun onWifiChanged() {
        scope.launch {
            val settings = settingsRepository.currentSettings()
            val home = placeRepository.get(PlaceIds.HOME).wifiSsid
            val office = placeRepository.get(PlaceIds.OFFICE).wifiSsid
            val ssid = currentWifi()
            val homeTarget = home != null && ssid == home
            val officeTarget = office != null && ssid == office
            val wasHome = mutex.withLock { wifiHome }
            val wasOffice = mutex.withLock { wifiOffice }
            val changedHome = homeTarget != wasHome
            val changedOffice = officeTarget != wasOffice
            if (!changedHome && !changedOffice) return@launch
            if (settings.wifiDebounceSeconds > 0) delay(settings.wifiDebounceSeconds * 1000L)
            // 防抖时长过了，再读一次：期间又变了就不算。
            val now = currentWifi()
            val homeNow = home != null && now == home
            val officeNow = office != null && now == office
            if (homeNow != homeTarget || officeNow != officeTarget) return@launch
            mutex.withLock {
                wifiHome = homeNow
                wifiOffice = officeNow
            }
            // 只有三种情况算证据（规格文档第 4.1 节）：连上家里或公司的 WiFi，以及从在家状态下断开家里 WiFi。
            if (!(homeNow && changedHome) && !(officeNow && changedOffice) && !(changedHome && !homeNow && wasHome)) return@launch
            onReading(source = PlaceTracker.Source.WIFI) {                PlaceReading(System.currentTimeMillis(), insideHome = homeNow, insideOffice = officeNow)
            }
        }
    }

    /** 起点判断（规格文档第 3.3 节第 1 条）：根据当前位置确定状态，不触发任何清单。 */
    private suspend fun determineStartState() = mutex.withLock { determineStartStateLocked() }

    /** 调用方必须已经持有 mutex。 */
    private suspend fun determineStartStateLocked() {
        val home = placeRepository.get(PlaceIds.HOME)
        if (home.lat == null || home.lon == null) {
            tracker = PlaceTracker(PlaceState.UNKNOWN)
            stopWindowLocked()
            if (polling) requestUpdates(POLL_INTERVAL_MS)
            return
        }
        val location = try {
            freshLocation(REQUEST_TIMEOUT_MS)
        } catch (_: SecurityException) {
            null
        }
        val reading = location?.let { readingOf(it.time, it.latitude, it.longitude) }?.let { WifiRules.combine(it, wifiHome, wifiOffice) }
        val state = PlaceRules.initialState(reading?.insideHome, reading?.insideOffice)
        tracker = PlaceTracker(state)
        stopWindowLocked()
        if (polling) requestUpdates(POLL_INTERVAL_MS)
        // 状态与之前记录的相同时不写新的记录：最近一次“在家”的记录是一轮出门的起点，不能因为应用重启而重置。
        if (database.eventRecordDao().lastPlaceState()?.result == state.label) return
        writeState(
            at = System.currentTimeMillis(),
            state = state,
            reason = "应用启动时根据当前位置确定：" + when (state) {
                PlaceState.AT_HOME -> "在家"
                PlaceState.AT_OFFICE -> "在公司"
                PlaceState.OUT -> "在家和公司以外"
                PlaceState.UNKNOWN -> "无法确定位置"
            },
        )
    }

    /** 把一次定位换算成读数。公司还没有记录位置时，视为不在公司的范围之内。同时记下与家的距离。 */
    private suspend fun readingOf(at: Long, latitude: Double, longitude: Double): PlaceReading {
        val home = placeRepository.get(PlaceIds.HOME)
        val office = placeRepository.get(PlaceIds.OFFICE)
        lastDistanceMeters = if (home.lat != null && home.lon != null) {
            PlaceRules.distanceMeters(latitude, longitude, home.lat, home.lon)
        } else {
            null
        }
        return PlaceReading(
            at = at,
            insideHome = PlaceRules.isInside(latitude, longitude, home.lat, home.lon, home.radiusMeters) == true,
            insideOffice = PlaceRules.isInside(latitude, longitude, office.lat, office.lon, office.radiusMeters) == true,
        )
    }

    /** 收到一次定位。太旧的定位不代表当前位置，不用。 */
    private fun onLocation(location: Location) {
        scope.launch {
            val now = System.currentTimeMillis()
            if (now - location.time > STALE_MS) return@launch
            onReading { readingOf(location.time, location.latitude, location.longitude) }
        }
    }

    /**
     * 收到地理围栏事件。事件本身算作一次读数，之后由位置更新确认它持续了多久。
     * 事件只说明一个地点的进出，另一个地点按当前状态推断：只有处于对应的状态时才认为在它的范围之内。
     */
    fun onGeofenceTransition(inside: Boolean, office: Boolean = false) {
        scope.launch {
            onReading {
                val state = tracker?.state
                if (office) {
                    PlaceReading(System.currentTimeMillis(), insideHome = state == PlaceState.AT_HOME, insideOffice = inside)
                } else {
                    PlaceReading(System.currentTimeMillis(), insideHome = inside, insideOffice = state == PlaceState.AT_OFFICE)
                }
            }
        }
    }

    /**
     * 处理一次读数。[locate] 收到家当前的数据，返回读数；无法得到读数时返回 null。
     * 位置的读数与已确认的 WiFi 连接状态合在一起；WiFi 的读数在防抖用完之后才送进来，不再等待位置防抖时长。
     */
    private suspend fun onReading(
        source: PlaceTracker.Source = PlaceTracker.Source.LOCATION,
        locate: suspend () -> PlaceReading?,
    ) = mutex.withLock {
        val t = tracker ?: return@withLock
        val reading = try {
            if (source == PlaceTracker.Source.LOCATION) locate()?.let { WifiRules.combine(it, wifiHome, wifiOffice) } else locate()
        } catch (_: SecurityException) {
            null
        } ?: return@withLock
        val settings = settingsRepository.currentSettings()
        val debounceMs = if (source == PlaceTracker.Source.WIFI) 0L else settings.locationDebounceMinutes * 60_000L
        val minutes = settings.locationDebounceMinutes
        val waitMs = settings.homeArrivalWaitMinutes * 60_000L
        val transition = t.onReading(reading, debounceMs, waitMs, source)
        if (transition == null) {
            // 读数与状态不一致，开始计时。回到家时要等到回家清单等待时长用完。
            val holdMs = if (reading.insideHome) PlaceRules.arriveWaitMs(debounceMs, waitMs) else debounceMs
            if (t.pending != null) openWindow(holdMs) else stopWindowLocked()
            return@withLock
        }
        stopWindowLocked()
        val distance = lastDistanceMeters?.let { PlaceRules.distanceText(it) }
        val byWifi = transition.source == PlaceTracker.Source.WIFI
        val stateReason = when {
            transition.from == PlaceState.UNKNOWN -> "位置恢复确定：" + when (transition.to) {
                PlaceState.AT_HOME -> "在家"
                PlaceState.AT_OFFICE -> "在公司"
                else -> "在家和公司以外"
            }
            transition.to == PlaceState.OUT -> when {
                byWifi -> WifiRules.leaveHomeReason(settings.wifiDebounceSeconds)
                transition.from == PlaceState.AT_HOME -> "离开家的范围，并在家以外持续了 $minutes 分钟" + (distance?.let { "（$it）" } ?: "")
                else -> "离开公司的范围，并在公司的范围之外持续了 $minutes 分钟"
            }
            transition.to == PlaceState.AT_HOME ->
                if (byWifi) "连上家里 WiFi，并在家持续了 ${settings.homeArrivalWaitMinutes} 分钟"
                else "进入家的范围，并在家持续了 ${settings.homeArrivalWaitMinutes} 分钟"
            transition.to == PlaceState.AT_OFFICE && byWifi -> "连上公司 WiFi"
            else -> "进入公司的范围，并在公司的范围之内持续了 $minutes 分钟"
        }
        // 先取这一轮的起点，再写入转移的记录，否则取到的是下面刚写入的记录。
        val previous = database.eventRecordDao().lastPlaceState()
        val homeSince = previous?.takeIf { it.result == PlaceState.AT_HOME.label }?.at
        val outSince = database.eventRecordDao().firstAwayFromHome()?.at
        writeState(transition.at, transition.to, stateReason)
        if (transition.leavesHome) leaveHome(transition.at, settings, distance, homeSince, byWifi)
        if (transition.arrivesHome) arriveHome(transition.at, settings, outSince, byWifi)
        if (transition.arrivesOffice) arriveOffice(transition.at, settings, outSince, byWifi)
        if (transition.leavesOffice) leaveOffice(transition.at, settings)
    }

    /** 从外出到达公司（规格文档第 3.2 节的 T3）。到公司清单没有兜底，也不受时间限制。 */
    private suspend fun arriveOffice(now: Long, settings: SettingsEntity, outSince: Long?, byWifi: Boolean) {
        val title = database.contextDao().get(ContextIds.ARRIVE_OFFICE)?.title ?: ContextIds.ARRIVE_OFFICE
        val setting = database.settingsDao().getContextSetting(ContextIds.ARRIVE_OFFICE)
            ?: ContextSettingEntity(ContextIds.ARRIVE_OFFICE, ContextSettingEntity.defaultWeekDays(ContextIds.ARRIVE_OFFICE))
        val minutes = settings.locationDebounceMinutes
        val reason = if (byWifi) {
            WifiRules.ARRIVE_OFFICE_REASON
        } else {
            PlaceRules.ARRIVE_OFFICE_REASON + "，并在公司的范围之内持续了 $minutes 分钟"
        }
        val decision = PlaceRules.decideArriveOffice(
            now = now,
            outSince = outSince,
            enabled = setting.enabled,
            appliesToday = setting.appliesOn(todayIndex()),
            events = database.eventRecordDao().since(outSince ?: 0L),
            reason = reason,
        )
        when (decision) {
            is Decision.Remind -> {
                database.eventRecordDao().insert(
                    EventRecordEntity(
                        at = now,
                        kind = EventKind.JUDGMENT,
                        contextId = ContextIds.ARRIVE_OFFICE,
                        contextTitle = title,
                        result = JudgmentRules.RESULT_REMINDED,
                        reason = decision.reason,
                    ),
                )
                reminderRepository.remind(ContextIds.ARRIVE_OFFICE, title, decision.reason)
            }

            is Decision.Skip -> writeSkip(now, ContextIds.ARRIVE_OFFICE, title, decision.reason)
        }
    }

    /** 离开公司（规格文档第 3.2 节的 T4、第 3.3 节第 6 条）。午休时段内离开不提醒下班清单。 */
    private suspend fun leaveOffice(now: Long, settings: SettingsEntity) {
        val title = database.contextDao().get(ContextIds.LEAVE_OFFICE)?.title ?: ContextIds.LEAVE_OFFICE
        val setting = database.settingsDao().getContextSetting(ContextIds.LEAVE_OFFICE)
            ?: ContextSettingEntity(ContextIds.LEAVE_OFFICE, ContextSettingEntity.defaultWeekDays(ContextIds.LEAVE_OFFICE))
        val minutes = settings.locationDebounceMinutes
        val decision = PlaceRules.decideLeaveOffice(
            now = now,
            dayStart = dayStart(now),
            inLunch = PlaceRules.isLunchTime(minutesOfDay(now), settings.lunchStartMinutes, settings.lunchEndMinutes),
            enabled = setting.enabled,
            appliesToday = setting.appliesOn(todayIndex()),
            events = database.eventRecordDao().since(dayStart(now)),
            reason = PlaceRules.LEAVE_OFFICE_REASON + "，离开公司的范围，并在公司的范围之外持续了 $minutes 分钟",
        )
        when (decision) {
            is Decision.Remind -> {
                database.eventRecordDao().insert(
                    EventRecordEntity(
                        at = now,
                        kind = EventKind.JUDGMENT,
                        contextId = ContextIds.LEAVE_OFFICE,
                        contextTitle = title,
                        result = JudgmentRules.RESULT_REMINDED,
                        reason = decision.reason,
                    ),
                )
                reminderRepository.remind(ContextIds.LEAVE_OFFICE, title, decision.reason)
            }

            is Decision.Skip -> writeSkip(now, ContextIds.LEAVE_OFFICE, title, decision.reason)
        }
    }

    /** 从外出回到家（规格文档第 3.2 节的 T5、第 3.3 节第 7 条）。回家清单不受时间限制。 */
    private suspend fun arriveHome(now: Long, settings: SettingsEntity, outSince: Long?, byWifi: Boolean) {
        val title = database.contextDao().get(ContextIds.ARRIVE_HOME)?.title ?: ContextIds.ARRIVE_HOME
        val setting = database.settingsDao().getContextSetting(ContextIds.ARRIVE_HOME)
            ?: ContextSettingEntity(ContextIds.ARRIVE_HOME, ContextSettingEntity.defaultWeekDays(ContextIds.ARRIVE_HOME))
        val reason = if (byWifi) {
            WifiRules.arriveHomeReason(settings.homeArrivalWaitMinutes)
        } else {
            PlaceRules.ARRIVE_HOME_REASON + "，并在家持续了 ${settings.homeArrivalWaitMinutes} 分钟"
        }
        val decision = PlaceRules.decideArriveHome(
            now = now,
            outSince = outSince,
            enabled = setting.enabled,
            appliesToday = setting.appliesOn(todayIndex()),
            events = database.eventRecordDao().since(outSince ?: 0L),
            reason = reason,
        )
        when (decision) {
            is Decision.Remind -> {
                database.eventRecordDao().insert(
                    EventRecordEntity(
                        at = now,
                        kind = EventKind.JUDGMENT,
                        contextId = ContextIds.ARRIVE_HOME,
                        contextTitle = title,
                        result = JudgmentRules.RESULT_REMINDED,
                        reason = decision.reason,
                    ),
                )
                reminderRepository.remind(ContextIds.ARRIVE_HOME, title, decision.reason)
            }

            is Decision.Skip -> database.eventRecordDao().insert(
                EventRecordEntity(
                    at = now,
                    kind = EventKind.PLACE_STATE,
                    contextId = ContextIds.ARRIVE_HOME,
                    contextTitle = title,
                    result = "不提醒",
                    reason = decision.reason,
                ),
            )
        }
    }

    private suspend fun leaveHome(now: Long, settings: SettingsEntity, distance: String?, homeSince: Long?, byWifi: Boolean) {
        val title = database.contextDao().get(ContextIds.LEAVE_HOME)?.title ?: ContextIds.LEAVE_HOME
        val setting = database.settingsDao().getContextSetting(ContextIds.LEAVE_HOME)
            ?: ContextSettingEntity(ContextIds.LEAVE_HOME, ContextSettingEntity.defaultWeekDays(ContextIds.LEAVE_HOME))
        val dayStart = dayStart(now)
        val reason = if (byWifi) {
            WifiRules.leaveHomeReason(settings.wifiDebounceSeconds)
        } else {
            PlaceRules.LEAVE_HOME_REASON + (distance?.let { "，手机在家以外$it" } ?: "")
        }
        val decision = PlaceRules.decideLeaveHome(
            now = now,
            dayStart = dayStart,
            homeSince = homeSince,
            enabled = setting.enabled,
            appliesToday = setting.appliesOn(todayIndex()),
            events = database.eventRecordDao().since(dayStart),
            reason = reason,
        )
        when (decision) {
            is Decision.Remind -> {
                database.eventRecordDao().insert(
                    EventRecordEntity(
                        at = now,
                        kind = EventKind.JUDGMENT,
                        contextId = ContextIds.LEAVE_HOME,
                        contextTitle = title,
                        result = JudgmentRules.RESULT_REMINDED,
                        reason = decision.reason,
                    ),
                )
                reminderRepository.remind(ContextIds.LEAVE_HOME, title, decision.reason)
            }

            is Decision.Skip -> writeSkip(now, ContextIds.LEAVE_HOME, title, decision.reason)
        }
    }

    /** 记录一次不提醒的判断。 */
    private suspend fun writeSkip(at: Long, contextId: String, title: String, reason: String) {
        database.eventRecordDao().insert(
            EventRecordEntity(
                at = at,
                kind = EventKind.PLACE_STATE,
                contextId = contextId,
                contextTitle = title,
                result = "不提醒",
                reason = reason,
            ),
        )
    }

    private suspend fun writeState(at: Long, state: PlaceState, reason: String) {
        database.eventRecordDao().insert(
            EventRecordEntity(
                at = at,
                kind = EventKind.PLACE_STATE,
                contextId = ContextIds.LEAVE_HOME,
                contextTitle = "位置状态",
                result = state.label,
                reason = reason,
            ),
        )
    }

    // ---------- 地理围栏和位置更新 ----------

    /**
     * 以家和公司为中心注册地理围栏。无法注册时改为一直接收低频率的位置更新。
     * 公司还没有记录位置时只注册家的围栏。
     */
    private suspend fun registerGeofence(home: PlaceEntity, office: PlaceEntity?) {
        if (geofenceUnavailable) {
            startPolling()
            return
        }
        if (!hasForegroundLocationPermission(context)) return
        // 设备上没有可用的 Google Play 服务时没有地理围栏。不向它注册，否则系统会提示用户去启用它。
        if (!hasPlayServices(context)) {
            geofenceUnavailable = true
            startPolling()
            return
        }
        val pending = geofenceIntent()
        fun geofence(id: String, place: PlaceEntity) = Geofence.Builder()
            .setRequestId(id)
            .setCircularRegion(place.lat!!, place.lon!!, place.radiusMeters.toFloat())
            .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT)
            // 必须写明有效期，否则 Android 14 及以上不接受没有有效期的围栏。重启后围栏会消失，应用启动时重新注册。
            .setExpirationDuration(TimeUnit.DAYS.toMillis(30))
            .build()
        val builder = GeofencingRequest.Builder().setInitialTrigger(0).addGeofence(geofence(GEOFENCE_HOME, home))
        if (office != null && office.lat != null && office.lon != null) builder.addGeofence(geofence(GEOFENCE_OFFICE, office))
        val request = builder.build()
        // 设备上没有可用的定位服务时这个请求可能一直没有结果，所以最多等这么久。
        val ok = withTimeoutOrNull(GEOFENCE_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                try {
                    LocationServices.getGeofencingClient(context).addGeofences(request, pending)
                        .addOnCompleteListener(context.mainExecutor) { task ->
                            if (continuation.isActive) continuation.resume(task.isSuccessful)
                        }
                } catch (_: RuntimeException) {
                    if (continuation.isActive) continuation.resume(false)
                }
            }
        } ?: false
        if (!ok) {
            geofenceUnavailable = true
            startPolling()
        }
    }

    /** 设备上没有地理围栏可用（例如没有谷歌移动服务）时，一直以低频率接收位置更新。 */
    private fun startPolling() {
        if (polling) return
        polling = true
        if (tracker != null) requestUpdates(POLL_INTERVAL_MS)
    }

    /** 打开确认窗口：接收位置更新，到时间还没有新读数时主动定位一次。调用方必须已经持有 mutex。 */
    private fun openWindow(debounceMs: Long) {
        if (!polling) requestUpdates(0L)
        windowJob?.cancel()
        windowJob = scope.launch {
            delay(debounceMs + CHECK_DELAY_MS)
            deliver(freshLocation(REQUEST_TIMEOUT_MS))
        }
        scope.launch {
            delay(debounceMs + WINDOW_EXTRA_MS)
            stopWindow()
        }
    }

    /** 确认窗口结束时关闭。仍然没有确认的读数保留计时，下一次读数到达时再判断。 */
    private suspend fun stopWindow() = mutex.withLock {
        windowJob?.cancel()
        windowJob = null
        if (!polling) removeUpdates()
    }

    /** 调用方必须已经持有 mutex。 */
    private fun stopWindowLocked() {
        windowJob?.cancel()
        windowJob = null
        if (!polling) removeUpdates()
    }

    /** 把一次定位作为读数交给跟踪器。 */
    private fun deliver(location: Location?) {
        if (location != null) onLocation(location)
    }

    private fun requestUpdates(intervalMs: Long) {
        if (!hasForegroundLocationPermission(context)) return
        if (updatesRequested) return
        var requested = false
        for (provider in PROVIDERS) {
            try {
                if (manager.isProviderEnabled(provider)) {
                    manager.requestLocationUpdates(provider, intervalMs, 0f, listener, Looper.getMainLooper())
                    requested = true
                }
            } catch (_: SecurityException) {
            }
        }
        updatesRequested = requested
    }

    private fun removeUpdates() {
        if (!updatesRequested) return
        manager.removeUpdates(listener)
        updatesRequested = false
    }

    /** 向定位模块要一个新的位置，每个可用的定位来源最多等待 timeoutMs。 */
    private suspend fun freshLocation(timeoutMs: Long): Location? = coroutineScope<Location?> {
        if (!hasForegroundLocationPermission(context)) return@coroutineScope null
        PROVIDERS.map { provider ->
            async {
                try {
                    if (!manager.isProviderEnabled(provider)) return@async null
                    withTimeoutOrNull(timeoutMs) {
                        suspendCancellableCoroutine<Location?> { continuation ->
                            val signal = android.os.CancellationSignal()
                            LocationManagerCompat.getCurrentLocation(
                                manager,
                                provider,
                                signal,
                                context.mainExecutor,
                            ) { location ->
                                if (continuation.isActive) continuation.resume(location)
                            }
                            continuation.invokeOnCancellation { signal.cancel() }
                        }
                    }
                } catch (_: SecurityException) {
                    null
                }
            }
        }.awaitAll().filterNotNull().maxByOrNull { it.time }
    }

    private fun geofenceIntent() = android.app.PendingIntent.getBroadcast(
        context,
        REQUEST_GEOFENCE,
        Intent(context, GeofenceReceiver::class.java),
        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_MUTABLE,
    )

    companion object {
        /** 家和公司的地理围栏的编号，事件里用它区分是哪个地点。 */
        const val GEOFENCE_HOME = "home"
        const val GEOFENCE_OFFICE = "office"
        const val REQUEST_GEOFENCE = 3001

        /** 等待注册地理围栏的时间。 */
        const val GEOFENCE_TIMEOUT_MS = 10_000L

        /** 起点判断和确认读数时等待定位的时间。 */
        const val REQUEST_TIMEOUT_MS = 15_000L

        /** 超过这么久的定位不作为当前位置。 */
        const val STALE_MS = 60_000L

        /** 没有地理围栏时接收位置更新的间隔。 */
        const val POLL_INTERVAL_MS = 60_000L

        /** 读数持续了这么久之后还没有确认时，主动定位一次。 */
        const val CHECK_DELAY_MS = 2_000L

        /** 确认窗口比防抖时长多开这么久。 */
        const val WINDOW_EXTRA_MS = 60_000L

        val PROVIDERS = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    }
}

/** 收到进入或离开家、公司的范围的事件。 */
class GeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = try {
            GeofencingEvent.fromIntent(intent)
        } catch (_: RuntimeException) {
            null
        } ?: return
        if (event.hasError()) return
        val inside = when (event.geofenceTransition) {
            Geofence.GEOFENCE_TRANSITION_ENTER -> true
            Geofence.GEOFENCE_TRANSITION_EXIT -> false
            else -> return
        }
        val monitor = (context.applicationContext as dev.karasawaumi.dontforget.DontForgetApp).placeMonitor
        event.triggeringGeofences?.forEach { geofence ->
            monitor.onGeofenceTransition(inside, office = geofence.requestId == PlaceMonitor.GEOFENCE_OFFICE)
        }
    }
}
