package dev.karasawaumi.dontforget.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import dev.karasawaumi.dontforget.logic.CalendarEvent
import dev.karasawaumi.dontforget.logic.dayStart
import dev.karasawaumi.dontforget.logic.sortEvents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

/** 读取系统日历。没有读取日历的权限时无法读取，调用方要先检查 hasPermission。 */
class CalendarRepository(private val context: Context) {

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    /** 今天的全部日程，按时间先后排列。没有权限或读取失败时返回空列表。 */
    suspend fun todayEvents(): List<CalendarEvent> {
        val now = System.currentTimeMillis()
        val start = dayStart(now)
        val end = Calendar.getInstance().apply { timeInMillis = start; add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
        return eventsBetween(start, end)
    }

    /** 开始时间在 start 到 end 之间的日程，按时间先后排列。没有权限或读取失败时返回空列表。 */
    suspend fun eventsBetween(start: Long, end: Long): List<CalendarEvent> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyList()
        try {
            context.contentResolver.query(
                CalendarContract.Instances.CONTENT_URI.buildUpon()
                    .appendPath(start.toString())
                    .appendPath(end.toString())
                    .build(),
                arrayOf(
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.ALL_DAY,
                ),
                "${CalendarContract.Instances.BEGIN} >= ? AND ${CalendarContract.Instances.BEGIN} < ?",
                arrayOf(start.toString(), end.toString()),
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { cursor ->
                sortEvents(buildList {
                    while (cursor.moveToNext()) {
                        add(
                            CalendarEvent(
                                title = cursor.getString(0) ?: "",
                                begin = cursor.getLong(1),
                                end = cursor.getLong(2),
                                allDay = cursor.getInt(3) == 1,
                            ),
                        )
                    }
                })
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }
}
