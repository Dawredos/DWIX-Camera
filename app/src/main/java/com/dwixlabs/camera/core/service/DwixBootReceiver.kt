package com.dwixlabs.camera.core.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dwixlabs.camera.core.pairing.PairingStore
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Menyalakan lagi koneksi ke Controller setelah HP restart (atau aplikasi di-update),
 * sehingga perangkat IoT tetap bisa dikontrol tanpa membuka aplikasi lebih dulu.
 * Hanya aktif bila sudah pairing dan "Stay connected in background" menyala.
 */
@AndroidEntryPoint
class DwixBootReceiver : BroadcastReceiver() {

    @Inject lateinit var pairingStore: PairingStore

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in RESTART_ACTIONS) return
        LinkServiceController.sync(context, pairingStore.current)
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
