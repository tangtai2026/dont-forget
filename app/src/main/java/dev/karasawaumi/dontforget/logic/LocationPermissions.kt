package dev.karasawaumi.dontforget.logic

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability

/** 是否有前台位置权限。地理围栏和位置更新都需要它。 */
internal fun hasForegroundLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** 是否有后台位置权限。没有它时用户不在应用内就无法判断位置转移。 */
internal fun hasBackgroundLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

/** 设备上是否有可用的 Google Play 服务。身体活动识别和地理围栏由它提供。 */
internal fun hasPlayServices(context: Context): Boolean =
    GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS

/** 能否判断手机是否静置：需要身体活动权限，并且设备上有可用的 Google Play 服务。 */
internal fun canDetectStillness(context: Context): Boolean =
    hasActivityRecognitionPermission(context) && hasPlayServices(context)
