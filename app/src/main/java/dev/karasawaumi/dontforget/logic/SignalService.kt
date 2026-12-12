package dev.karasawaumi.dontforget.logic

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.karasawaumi.dontforget.DontForgetApp
import dev.karasawaumi.dontforget.delivery.AppNotifications

/**
 * 在后台长期监听手机解锁和熄屏。
 * 这些广播只能在代码中注册接收，应用进程必须一直运行才能收到，所以用一个前台服务保持运行。
 * 应用启动时自动开启；被系统结束后系统会重新启动它。
 */
class SignalService : Service() {

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val app = applicationContext as DontForgetApp
            when (intent.action) {
                Intent.ACTION_USER_PRESENT -> app.triggerHandler.onUnlock()
                Intent.ACTION_SCREEN_OFF -> app.bedtimeSignals.onScreenOff()
                Intent.ACTION_SCREEN_ON -> app.bedtimeSignals.onScreenOn()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        // 解锁的广播由系统界面发出，不是来自系统进程，所以必须按“对外公开”注册才能收到。
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(Intent.ACTION_USER_PRESENT),
            ContextCompat.RECEIVER_EXPORTED,
        )
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            },
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    /** 进程被结束后让系统重新启动服务，重新开始监听。用户授权位置权限后界面会再调用一次，这里重新应用服务类型。 */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundService()
        (applicationContext as DontForgetApp).placeMonitor.start()
        return START_STICKY
    }

    private fun startForegroundService() {
        val notification = AppNotifications.listenerNotification(this)
        // 有位置权限时同时按“位置”类型运行，这样在后台也能接收位置更新。
        val locationType = if (hasForegroundLocationPermission(this)) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or locationType,
            )
        } catch (_: Exception) {
            // 系统不允许按“位置”类型运行时（例如进程是在后台被重新启动的），只保留监听解锁和熄屏的类型。
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        }
    }

    override fun onDestroy() {
        unregisterReceiver(receiver)
        (applicationContext as DontForgetApp).placeMonitor.onServiceStopped()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        /**
         * 提醒通知的编号是提醒记录的编号，从 1 开始递增，所以常驻通知用一个很大的编号，
         * 两者不会相同（相同时会互相覆盖）。
         */
        private const val NOTIFICATION_ID = Int.MAX_VALUE

        /**
         * 让监听服务保持运行。系统不允许从后台启动前台服务时（例如进程是被闹钟唤醒的）这次会失败，
         * 下次用户打开应用时会再启动。
         */
        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, SignalService::class.java))
            } catch (_: IllegalStateException) {
            }
        }
    }
}
