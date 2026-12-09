package com.dwixlabs.camera.core.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dwixlabs.camera.core.datastore.CameraPreferencesDataStore
import com.dwixlabs.camera.core.work.AgentWorkScheduler
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class DwixBootReceiver : BroadcastReceiver() {

    @Inject lateinit var preferencesDataStore: CameraPreferencesDataStore
    @Inject lateinit var workScheduler: AgentWorkScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                val companion = preferencesDataStore.companionSettings.first()
                if (!companion.syncPaused) {
                    workScheduler.schedulePeriodicSync(
                        mode = companion.operatingMode,
                        wifiOnlyMedia = companion.wifiOnlyMediaSync,
                    )
                }
            }
            pendingResult.finish()
        }
    }
}
