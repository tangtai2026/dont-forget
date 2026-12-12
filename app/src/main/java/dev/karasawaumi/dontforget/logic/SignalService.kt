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
 * 在后台长期监听手机解锁。
 * 解锁的广播只能在代码中注册接收，应用进程必须一直运行才能收到，所以用一个前台服务保持运行。
 * 应用启动时自动开启；被系统结束后系统会重新启动它。
 */
class SignalService : Service() {

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_USER_PRESENT) unlock()
        }
    }

    override fun onCreate() {
        super.onCreate()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            AppNotifications.listenerNotification(this),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
        // 这个广播由系统界面发出，不是来自系统进程，所以必须按“对外公开”注册才能收到。
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(Intent.ACTION_USER_PRESENT),
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    private fun unlock() {
        (applicationContext as DontForgetApp).triggerHandler.onUnlock()
    }

    /** 进程被结束后让系统重新启动服务，重新开始监听。 */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        unregisterReceiver(receiver)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIFICATION_ID = 1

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
