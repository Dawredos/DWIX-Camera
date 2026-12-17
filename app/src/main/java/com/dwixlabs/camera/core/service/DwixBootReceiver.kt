package com.dwixlabs.camera.core.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dwixlabs.camera.core.datastore.CameraPreferencesDataStore
import com.dwixlabs.camera.core.pairing.PairingStore
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Menyalakan lagi koneksi ke Controller setelah HP restart (atau aplikasi di-update),
 * sehingga perangkat IoT tetap bisa dikontrol tanpa membuka aplikasi lebih dulu.
 * Hanya aktif bila sudah pairing dan "Stay connected in background" menyala.
 */
@AndroidEntryPoint
class DwixBootReceiver : BroadcastReceiver() {

    @Inject lateinit var pairingStore: PairingStore
    @Inject lateinit var preferencesDataStore: CameraPreferencesDataStore

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in RESTART_ACTIONS) return
        LinkServiceController.sync(context, pairingStore.current)

        // "Pemantauan Berkelanjutan" (mode STANDBY) TIDAK otomatis bertahan lewat restart HP —
        // foreground service-nya ikut mati saat sistem reboot. Tanpa baris ini, toggle di Settings
        // akan tetap terlihat "ON" padahal servicenya sudah tidak berjalan, dan permintaan dari
        // Controller akan gagal diam-diam sampai pemilik HP ini membuka app lagi secara manual.
        // Menyalakan foreground service tipe kamera/mic dari sini diperbolehkan karena BOOT_COMPLETED
        // termasuk pengecualian resmi Android untuk larangan start service dari background.
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val standbyEnabled = preferencesDataStore.companionSettings.first().continuousMonitoringEnabled
                if (standbyEnabled && pairingStore.current.isPaired) {
                    DwixAgentForegroundService.start(context, "STANDBY")
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        val RESTART_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON",
        )
    }
}
