package com.dwixlabs.camera.core.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Alarm sistem yang menyalakan lagi [DwixLinkService] bila ia ikut mati (mis. aplikasi digeser dari recent apps
 * di HP yang mematikan service-nya). Alarm juga berjalan berkala sebagai "detak jantung" penjaga koneksi.
 */
object LinkRestartScheduler {
    private const val REQUEST_CODE = 4402
    const val HEARTBEAT_MS = 15 * 60_000L

    fun schedule(context: Context, delayMs: Long) {
        val app = context.applicationContext
        val alarmManager = app.getSystemService(AlarmManager::class.java) ?: return
        val triggerAt = System.currentTimeMillis() + delayMs
        runCatching {
            val canBeExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            if (canBeExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending(app))
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending(app))
            }
        }
    }

    fun cancel(context: Context) {
        val app = context.applicationContext
        runCatching { app.getSystemService(AlarmManager::class.java)?.cancel(pending(app)) }
    }

    private fun pending(app: Context): PendingIntent = PendingIntent.getBroadcast(
        app,
        REQUEST_CODE,
        Intent(app, DwixRestartReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
