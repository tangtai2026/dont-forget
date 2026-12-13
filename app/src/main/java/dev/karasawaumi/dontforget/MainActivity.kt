package dev.karasawaumi.dontforget

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.karasawaumi.dontforget.logic.SignalService
import dev.karasawaumi.dontforget.logic.hasBackgroundLocationPermission
import dev.karasawaumi.dontforget.logic.hasForegroundLocationPermission
import dev.karasawaumi.dontforget.ui.ChecklistScreen
import dev.karasawaumi.dontforget.ui.HomeScreen
import dev.karasawaumi.dontforget.ui.JudgmentScreen
import dev.karasawaumi.dontforget.ui.SettingsScreen
import dev.karasawaumi.dontforget.ui.theme.DontForgetTheme

class MainActivity : ComponentActivity() {
    companion object {
        /** 点击通知正文时，通知带着要打开的情境编号。 */
        const val EXTRA_CONTEXT_ID = "contextId"
    }

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** 用户在首页点了“授权”之后申请身体活动权限。拿到权限后，睡前改为按熄屏和静置判断。 */
    private val requestActivityPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) (applicationContext as DontForgetApp).onStillnessAvailabilityChanged()
        }

    /**
     * 用户在首页点了位置的“授权”之后申请位置权限。系统要求先有前台位置权限才能申请后台位置权限，
     * 所以分两步：先申请精确定位和粗略定位，再申请后台位置。
     */
    private val requestForegroundLocation =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onLocationPermissionResult() }

    private val requestBackgroundLocation =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { onLocationPermissionResult() }

    /** 用户在首页点了日历的“授权”之后申请读取日历的权限。 */
    private val requestCalendarPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // 拿到日历权限后马上检查一次，不用等下一次定时检查。
            (applicationContext as DontForgetApp).tripChecker.check()
        }

    private fun requestLocationPermission() {
        if (!hasForegroundLocationPermission(this)) {
            requestForegroundLocation.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        } else if (!hasBackgroundLocationPermission(this)) {
            requestBackgroundLocation.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
    }

    /** 让监听服务按“位置”类型重新运行，并重新注册地理围栏。 */
    private fun onLocationPermissionResult() {
        SignalService.start(this)
        (applicationContext as DontForgetApp).placeMonitor.onPermissionChanged()
    }
    /** 通知要求打开的情境编号，进入界面后取出一次。 */
    private val requestedContextId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestedContextId.value = intent.getStringExtra(EXTRA_CONTEXT_ID)
        setContent {
            DontForgetTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    // 当前打开的情境编号，为空时显示首页。
                    var openedContextId by rememberSaveable {
                        mutableStateOf(requestedContextId.value)
                    }
                    // 是否显示设置页。设置页和清单页不会同时打开。
                    var showSettings by rememberSaveable { mutableStateOf(false) }
                    // 是否显示判断记录页。
                    var showJudgments by rememberSaveable { mutableStateOf(false) }
                    val contexts by (applicationContext as DontForgetApp).checklistRepository.observeContexts()
                        .collectAsStateWithLifecycle(initialValue = emptyList())
                    val opened = contexts.firstOrNull { it.contextId == openedContextId }

                    // 应用在前台时点击通知正文，不会再创建界面，由这里打开清单。
                    if (requestedContextId.value != null) {
                        LaunchedEffect(requestedContextId.value) {
                            openedContextId = requestedContextId.value
                            showSettings = false
                            showJudgments = false
                            requestedContextId.value = null
                        }
                    }

                    // 还没有通知权限时申请一次。之后每次打开应用，首页会提示未授权。
                    LaunchedEffect(Unit) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }

                    BackHandler(enabled = opened != null || showSettings || showJudgments) {
                        openedContextId = null
                        showSettings = false
                        showJudgments = false
                    }

                    when {
                        opened != null -> ChecklistScreen(
                            contextId = opened.contextId,
                            title = opened.title,
                            onBack = { openedContextId = null },
                        )

                        showSettings -> SettingsScreen(onBack = { showSettings = false })

                        showJudgments -> JudgmentScreen(onBack = { showJudgments = false })

                        else -> HomeScreen(
                            onOpenChecklist = { openedContextId = it },
                            onOpenSettings = { showSettings = true },
                            onOpenJudgments = { showJudgments = true },
                            onRequestActivityPermission = {
                                requestActivityPermission.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                            },
                            onRequestLocationPermission = { requestLocationPermission() },
                            onRequestCalendarPermission = {
                                requestCalendarPermission.launch(Manifest.permission.READ_CALENDAR)
                            },
                            // 没有通知权限时，只能由用户在系统设置里打开。
                            onOpenNotificationSettings = {
                                startActivity(
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedContextId.value = intent.getStringExtra(EXTRA_CONTEXT_ID)
    }
}
