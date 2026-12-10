package com.dwixlabs.camera.core.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dwixlabs.camera.core.pairing.PairingStore
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class DwixBootReceiver : BroadcastReceiver() {

    @Inject lateinit var pairingStore: PairingStore

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        LinkServiceController.sync(context, pairingStore.current)
    }
}
