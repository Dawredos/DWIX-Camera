package com.dwixlabs.camera.core.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.dwixlabs.camera.core.pairing.PairingState

/** Satu-satunya pintu untuk menyalakan/mematikan [DwixLinkService] sesuai status pairing. */
object LinkServiceController {
    fun sync(context: Context, state: PairingState) {
        val app = context.applicationContext
        runCatching {
            val intent = Intent(app, DwixLinkService::class.java)
            if (state.isPaired && state.keepConnected && state.isRelayConfigured) {
                ContextCompat.startForegroundService(app, intent)
                LinkRestartScheduler.schedule(app, LinkRestartScheduler.HEARTBEAT_MS)
                // Cadangan: jalan lewat WorkManager tiap 15 menit kalau alarm di atas sempat
                // dibatalkan sistem/OEM. Tidak menggantikan alarm, hanya jaring pengaman.
                LinkHeartbeatWorker.ensureScheduled(app)
            } else {
                LinkRestartScheduler.cancel(app)
                LinkHeartbeatWorker.cancel(app)
                app.stopService(intent)
            }
        }
    }
}
