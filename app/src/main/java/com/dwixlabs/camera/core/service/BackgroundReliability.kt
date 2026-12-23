package com.dwixlabs.camera.core.service

import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/** Bantuan agar service latar belakang tidak dimatikan sistem/pabrikan HP. */
object BackgroundReliability {

    fun isIgnoringBatteryOptimizations(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(context.packageName) ?: true

    /** Dialog sistem "Izinkan berjalan di latar belakang?". */
    fun requestIgnoreIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData(Uri.parse("package:${context.packageName}"))

    /**
     * Android 12+ (S) perlu persetujuan eksplisit user untuk alarm presisi ("Alarms & reminders").
     * Tanpa ini, [LinkRestartScheduler] jatuh ke alarm tidak-presisi yang bisa ditunda sistem
     * berjam-jam saat layar mati, sehingga service yang mati tidak segera nyala lagi.
     */
    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() ?: true
    }

    /** Dialog sistem "Izinkan alarm & pengingat presisi" (Settings > Apps > Alarms & reminders). */
    fun requestExactAlarmIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
            .setData(Uri.parse("package:${context.packageName}"))

    /** Cadangan: halaman info aplikasi (tempat pengaturan autostart/baterai di banyak HP). */
    fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.parse("package:${context.packageName}"))

    private val AUTOSTART_SCREENS = listOf(
        "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
        "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity",
        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
        "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
        "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.samsung.android.lool" to "com.samsung.android.sm.ui.battery.BatteryActivity",
        "com.oneplus.security" to "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
        "com.asus.mobilemanager" to "com.asus.mobilemanager.powersaver.PowerSaverSettings",
    )

    /**
     * Membuka halaman "Autostart / App launch" milik pabrikan bila ada (Xiaomi, Oppo/Realme, Vivo, Huawei, Samsung, dll).
     * Mengembalikan false bila tidak ada yang cocok; pemanggil lalu membuka info aplikasi biasa.
     */
    fun openOemAutostartSettings(context: Context): Boolean {
        for ((pkg, cls) in AUTOSTART_SCREENS) {
            val intent = Intent().setComponent(ComponentName(pkg, cls)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val opened = runCatching { context.startActivity(intent) }.isSuccess
            if (opened) return true
        }
        return false
    }
}
