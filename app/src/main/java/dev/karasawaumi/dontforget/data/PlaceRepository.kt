package dev.karasawaumi.dontforget.data

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** 地点的读取、修改、初始化，以及获取手机的当前位置。 */
class PlaceRepository(
    database: AppDatabase,
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val dao = database.placeDao()

    /** 地点编号到该地点的对应关系。 */
    fun observePlaces(): Flow<Map<String, PlaceEntity>> =
        dao.observeAll().map { list -> list.associateBy { it.placeId } }

    /** 修改一个地点。transform 收到它当前的数据，返回修改后的数据。 */
    fun update(placeId: String, transform: (PlaceEntity) -> PlaceEntity) {
        scope.launch { dao.upsert(transform(get(placeId))) }
    }

    suspend fun get(placeId: String): PlaceEntity =
        dao.get(placeId) ?: PlaceEntity(placeId, lat = null, lon = null)

    /** 表中还没有某个地点时，写入默认的一行（位置为空，半径 200 米）。 */
    fun initialize() {
        scope.launch {
            dao.insertDefault(get(PlaceIds.HOME))
            dao.insertDefault(get(PlaceIds.OFFICE))
        }
    }

    /**
     * 手机的当前位置。一分钟之内取得的位置直接使用；否则向定位模块请求一次，最多等待 15 秒。
     * 取不到时返回 null，调用方不要保存。
     */
    suspend fun currentLocation(): Location? {
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val now = SystemClock.elapsedRealtimeNanos()
        val recent = manager.allProviders.mapNotNull { provider ->
            try {
                if (manager.isProviderEnabled(provider)) manager.getLastKnownLocation(provider) else null
            } catch (_: SecurityException) {
                null
            }
        }.filter { it.elapsedRealtimeNanos > 0 && now - it.elapsedRealtimeNanos < RECENT_NANOS }
            .maxByOrNull { it.elapsedRealtimeNanos }
        if (recent != null) return recent

        val gpsEnabled = try {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        } catch (_: Exception) {
            false
        }
        if (!gpsEnabled) return null
        return withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                val signal = android.os.CancellationSignal()
                LocationManagerCompat.getCurrentLocation(
                    manager,
                    LocationManager.GPS_PROVIDER,
                    signal,
                    context.mainExecutor,
                ) { location ->
                    if (continuation.isActive) continuation.resume(location)
                }
                continuation.invokeOnCancellation { signal.cancel() }
            }
        }
    }

    /**
     * 当前连接的 WiFi 的名称。没有连接 WiFi、读取名称需要的权限或定位没有具备时返回 null，调用方不要保存。
     */
    fun currentWifiSsid(): String? {
        val manager = context.getSystemService(android.net.wifi.WifiManager::class.java) ?: return null
        val ssid = try {
            manager.connectionInfo?.ssid
        } catch (_: SecurityException) {
            null
        } ?: return null
        // 连接时名称带一对双引号；没有连接时是 <unknown ssid>。
        return ssid.removeSurrounding("\"").takeIf { it.isNotBlank() && !it.startsWith("<") }
    }

    private companion object {
        val RECENT_NANOS = 60L * 1_000_000_000
        const val REQUEST_TIMEOUT_MS = 15_000L
    }
}
