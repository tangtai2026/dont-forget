package dev.karasawaumi.dontforget.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** 两个地点的编号。 */
object PlaceIds {
    const val HOME = "home"
    const val OFFICE = "office"
}

/**
 * 一个地点：以经纬度表示的位置和它的范围半径。
 * lat 和 lon 还没有记录时为空。
 */
@Entity(tableName = "place")
data class PlaceEntity(
    @PrimaryKey val placeId: String,
    val lat: Double?,
    val lon: Double?,
    /** 范围半径，单位是米。 */
    val radiusMeters: Int = DEFAULT_RADIUS_METERS,
    /** 这个地点的 WiFi 名称。还没有记录时为空，这时该地点只使用位置判断。 */
    val wifiSsid: String? = null,
) {
    companion object {
        /** 规格文档第 10 节：范围半径默认 200 米。 */
        const val DEFAULT_RADIUS_METERS = 200
    }
}

@Dao
interface PlaceDao {

    @Query("SELECT * FROM place")
    fun observeAll(): Flow<List<PlaceEntity>>

    @Query("SELECT * FROM place WHERE placeId = :placeId")
    suspend fun get(placeId: String): PlaceEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDefault(place: PlaceEntity)

    /** 写入一个地点，编号相同时替换已有的数据。 */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(place: PlaceEntity)
}
