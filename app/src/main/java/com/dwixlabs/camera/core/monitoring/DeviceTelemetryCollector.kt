package com.dwixlabs.camera.core.monitoring

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import com.dwixlabs.camera.core.network.protocol.DeviceStatusSyncDto
import com.dwixlabs.camera.domain.model.OperatingMode
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeviceTelemetryCollector @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun collect(
        deviceId: String,
        monitoringMode: OperatingMode,
        online: Boolean,
        agentServiceStatus: String,
    ): DeviceStatusSyncDto {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val chargingSource = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "WIRELESS"
            else -> null
        }
        val rawTemp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val tempCelsius = if (rawTemp != Int.MIN_VALUE) rawTemp / 10f else null

        val stat = StatFs(Environment.getDataDirectory().path)
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val wifiConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val networkType = when {
            caps == null -> "NONE"
            wifiConnected -> "WIFI"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
            else -> "UNKNOWN"
        }

        return DeviceStatusSyncDto(
            deviceId = deviceId,
            online = online,
            monitoringMode = monitoringMode.name,
            batteryPercent = batteryPct,
            isCharging = isCharging,
            chargingSource = chargingSource,
            batteryTempCelsius = tempCelsius,
            networkType = networkType,
            wifiConnected = wifiConnected,
            storageTotalBytes = stat.totalBytes,
            storageAvailableBytes = stat.availableBytes,
            uptimeMillis = SystemClock.elapsedRealtime(),
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            agentServiceStatus = agentServiceStatus,
            lastSyncAt = System.currentTimeMillis(),
        )
    }
}
