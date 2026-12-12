package dev.karasawaumi.dontforget.delivery

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.karasawaumi.dontforget.DontForgetApp
import dev.karasawaumi.dontforget.MainActivity
import dev.karasawaumi.dontforget.R
import dev.karasawaumi.dontforget.data.Handling

private const val EXTRA_RECORD_ID = "recordId"
private const val EXTRA_HANDLING = "handling"

/** 通知的发送和通知上的操作。后续各票的真实触发都通过这里发出通知。 */
object AppNotifications {
    /** 白天使用的通知渠道。 */
    const val DAY_CHANNEL = "day"

    /**
     * 夜间使用的渠道（规格文档第 7.3 节和第 12.3 节）：只轻震一下，不响铃、不亮屏。
     * 渠道的重要性在创建之后不能修改，所以必须与白天的渠道分开。
     */
    const val NIGHT_CHANNEL = "night"

    /** 常驻通知使用的渠道，重要性最低：不发出声音，状态栏上不显示图标。 */
    const val LISTENER_CHANNEL = "listener"

    /** 创建通知渠道。 */
    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(DAY_CHANNEL, "清单提醒", NotificationManager.IMPORTANCE_DEFAULT),
        )
        // 重要性保持“默认”：重要性“低”的渠道在模拟器上没有产生震动。
        // 响铃由渠道的铃声决定，这里不设铃声，所以只震动。
        val night = NotificationChannel(NIGHT_CHANNEL, "清单提醒（夜间）", NotificationManager.IMPORTANCE_DEFAULT)
        // 不设铃声，所以不会响。震动指定为短促的一下。屏幕是否会被点亮取决于机型，需要在真机上确认。
        night.setSound(null, null)
        night.enableVibration(true)
        night.vibrationPattern = longArrayOf(0, 200)
        manager.createNotificationChannel(night)
        manager.createNotificationChannel(
            NotificationChannel(LISTENER_CHANNEL, "后台监听", NotificationManager.IMPORTANCE_MIN),
        )
    }

    /** 前台服务显示的常驻通知，说明应用正在后台监听什么。 */
    fun listenerNotification(context: Context): Notification =
        NotificationCompat.Builder(context, LISTENER_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Dont Forget 正在后台监听")
            .setContentText("监听手机解锁和熄屏，用来判断起床、睡前等情境")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()

    /** 是否允许这个应用发送通知。 */
    fun areEnabled(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /**
     * 发出一条清单提醒。recordId 是这条提醒在提醒记录表中的编号，也用作通知的编号。
     * 点击通知正文进入对应的清单页，三个按钮交给 ReminderActionReceiver 处理。
     * night 为 true 表示当前是夜间时段，使用夜间渠道。
     */
    fun show(context: Context, recordId: Long, contextId: String, title: String, reason: String, night: Boolean) {
        if (!areEnabled(context)) return

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val contentIntent = PendingIntent.getActivity(
            context,
            recordId.toInt(),
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_CONTEXT_ID, contextId)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            flags,
        )
        // 通知上的按钮用小图标占位，这个版本的 Material3 不带图标库。
        fun action(handling: Handling): NotificationCompat.Action {
            val intent = Intent(context, ReminderActionReceiver::class.java)
                .putExtra(EXTRA_RECORD_ID, recordId)
                .putExtra(EXTRA_HANDLING, handling.name)
            val pending = PendingIntent.getBroadcast(
                context,
                (recordId * 4 + handling.ordinal).toInt(),
                intent,
                flags,
            )
            return NotificationCompat.Action.Builder(0, handling.label, pending).build()
        }

        val notification = NotificationCompat.Builder(context, if (night) NIGHT_CHANNEL else DAY_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText("触发原因：$reason")
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .addAction(action(Handling.DONE))
            .addAction(action(Handling.SKIP))
            .addAction(action(Handling.SHOULD_NOT_REMIND))
            .build()
        NotificationManagerCompat.from(context).notify(recordId.toInt(), notification)
    }

    /** 让一条提醒的通知消失。 */
    fun cancel(context: Context, recordId: Long) {
        NotificationManagerCompat.from(context).cancel(recordId.toInt())
    }
}

/** 接收通知上三个按钮的点击：结束这一轮，并让通知消失。 */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val recordId = intent.getLongExtra(EXTRA_RECORD_ID, -1)
        val handling = intent.getStringExtra(EXTRA_HANDLING)
            ?.let { name -> Handling.entries.firstOrNull { it.name == name } }
        if (recordId < 0 || handling == null) return
        // 处理结果要写入数据库，等写入完成后广播才算结束。
        val pending = goAsync()
        (context.applicationContext as DontForgetApp).reminderRepository.handle(recordId, handling) {
            AppNotifications.cancel(context, recordId)
            pending.finish()
        }
    }
}
