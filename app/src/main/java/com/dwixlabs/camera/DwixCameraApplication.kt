package com.dwixlabs.camera

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.dwixlabs.camera.data.repository.AgentCompanionRepository
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class DwixCameraApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var companionRepository: AgentCompanionRepository

    override fun onCreate() {
        super.onCreate()
        // Setelah proses app dimatikan sistem, sambungkan lagi ke gateway agar command tetap diterima.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                companionRepository.refreshPairingState()
                companionRepository.ensureConnected()
            }
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
