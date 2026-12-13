package dev.karasawaumi.dontforget.logic

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityRecognitionResult
import com.google.android.gms.location.DetectedActivity
import dev.karasawaumi.dontforget.DontForgetApp
import dev.karasawaumi.dontforget.checklist.ContextIds
import dev.karasawaumi.dontforget.data.AppDatabase
import dev.karasawaumi.dontforget.data.EventKind
import dev.karasawaumi.dontforget.data.EventRecordEntity
import dev.karasawaumi.dontforget.data.SettingsEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** 是否有身体活动权限。没有它就无法判断手机是否静置。 */
internal fun hasActivityRecognitionPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

/**
 * 睡前信号的跟踪：熄屏之后开始计时，手机持续静置达到静置防抖时长时交给 TriggerHandler 判断。
 * 期间如果手机移动了，从移动的时候重新计时。
 * 状态只保存在内存里，进程被结束后正在计时的这一轮直接作废。
 */
class BedtimeSignals(
    private val context: Context,
    private val database: AppDatabase,
    private val triggerHandler: TriggerHandler,
    private val scope: CoroutineScope,
) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    /** 当前这一轮从什么时刻开始静置。为空表示没有在计时。 */
    @Volatile
    private var stillSince: Long? = null

    /** 当前这一轮的静置防抖时长，单位是分钟。 */
    @Volatile
    private var debounceMinutes = 0

    /** 每次熄屏和点亮屏幕时加一。异步处理完成后据此判断自己是否已经过时。 */
    @Volatile
    private var generation = 0

    /** 屏幕熄灭了。夜间时段内开始为睡前情境计时。 */
    fun onScreenOff() {
        val mine = ++generation
        scope.launch {
            if (mine != generation) return@launch
            val now = System.currentTimeMillis()
            val settings = database.settingsDao().getSettings() ?: SettingsEntity()
            database.eventRecordDao().insert(
                EventRecordEntity(
                    at = now,
                    kind = EventKind.SCREEN_OFF,
                    contextId = ContextIds.BEDTIME,
                    contextTitle = "睡前",
                    result = "收到信号",
                    reason = "手机熄屏",
                ),
            )
            val start = nightStart(now, settings.bedtimePrepMinutes)
            val inNight = JudgmentRules.isNight(
                now = now,
                nightStart = start,
                wakeEarliestMinutes = settings.wakeEarliestMinutes,
                events = database.eventRecordDao().since(start),
            )
            // 入睡截止时间是否已过由计时结束时的判断决定，这样放弃的这一轮也会留下记录。
            if (inNight && mine == generation) {
                startCounting(now, settings.stillnessDebounceMinutes)
            }
        }
    }

    /** 屏幕点亮了。睡前情境要求熄屏并静置，所以这一轮作废。 */
    fun onScreenOn() {
        generation++
        stopCounting()
    }

    private fun startCounting(since: Long, minutes: Int) {
        stillSince = since
        debounceMinutes = minutes
        val pending = stillnessAlarm()
        if (canScheduleExact(alarmManager)) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, since + minutes * 60_000L, pending)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, since + minutes * 60_000L, pending)
        }
        requestActivityUpdates()
    }

    /** 能判断手机是否静置时，订阅身体活动的变化，用来知道手机有没有移动。 */
    private fun requestActivityUpdates() {
        // 设备上没有可用的 Google Play 服务时不订阅：请求不会成功，还会让系统提示用户去启用它。
        if (!canDetectStillness(context)) return
        val updates = PendingIntent.getBroadcast(
            context,
            REQUEST_ACTIVITY_UPDATES,
            Intent(context, ActivityUpdateReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // 设备上没有能识别身体活动的服务时，这个请求不会成功，只按熄屏的时间计时。
        ActivityRecognition.getClient(context).requestActivityUpdates(UPDATE_INTERVAL_MS, updates)
    }

    private fun stopActivityUpdates() {
        val updates = PendingIntent.getBroadcast(
            context,
            REQUEST_ACTIVITY_UPDATES,
            Intent(context, ActivityUpdateReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        ActivityRecognition.getClient(context).removeActivityUpdates(updates)
    }

    /** 收到一次身体活动。手机在移动时，从现在重新计时。 */
    fun onActivity(result: ActivityRecognitionResult) {
        val since = stillSince ?: return
        val activity = result.mostProbableActivity
        val now = System.currentTimeMillis()
        // 刚熄屏时收到的可能是熄屏之前的结果，不算移动。
        if (now - since < IGNORE_ACTIVITY_MS) return
        val still = activity.type == DetectedActivity.STILL || activity.type == DetectedActivity.UNKNOWN
        if (still || activity.confidence < MIN_CONFIDENCE) return
        startCounting(now, debounceMinutes)
    }

    /** 静置计时到了，交给判断。 */
    fun onStillnessTimer() {
        val since = stillSince ?: return
        stopCounting()
        triggerHandler.onStillness(since, debounceMinutes)
    }

    private fun stopCounting() {
        stillSince = null
        alarmManager.cancel(stillnessAlarm())
        stopActivityUpdates()
    }

    private fun stillnessAlarm(): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_STILLNESS_ALARM,
        Intent(context, StillnessAlarmReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        val REQUEST_STILLNESS_ALARM = 2001
        val REQUEST_ACTIVITY_UPDATES = 2002

        /** 身体活动更新的间隔。 */
        const val UPDATE_INTERVAL_MS = 30_000L

        /** 熄屏之后这么久之内收到的身体活动可能是熄屏之前的结果。 */
        const val IGNORE_ACTIVITY_MS = 60_000L

        /** 识别结果的置信度达到这个值才认为手机在移动。 */
        const val MIN_CONFIDENCE = 50
    }
}

/** 静置计时到了。 */
class StillnessAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        (context.applicationContext as DontForgetApp).bedtimeSignals.onStillnessTimer()
    }
}

/** 身体活动有更新。 */
class ActivityUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = ActivityRecognitionResult.extractResult(intent) ?: return
        (context.applicationContext as DontForgetApp).bedtimeSignals.onActivity(result)
    }
}
