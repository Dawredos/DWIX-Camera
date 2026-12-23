package com.dwixlabs.camera.core.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dwixlabs.camera.core.pairing.PairingStore
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Dipicu [LinkRestartScheduler]: menyalakan ulang service koneksi lalu menjadwalkan detak berikutnya. */
@AndroidEntryPoint
class DwixRestartReceiver : BroadcastReceiver() {

    @Inject lateinit var pairingStore: PairingStore

    override fun onReceive(context: Context, intent: Intent) {
        val state = pairingStore.current
        LinkServiceController.sync(context, state)
        if (state.isPaired && state.keepConnected && state.isRelayConfigured) {
            LinkRestartScheduler.schedule(context, LinkRestartScheduler.HEARTBEAT_MS)
        }
    }
}
