package com.dwixlabs.camera

import android.app.Application
import com.dwixlabs.camera.core.pairing.PairingStore
import com.dwixlabs.camera.data.repository.AgentCompanionRepository
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class DwixCameraApplication : Application() {

    @Inject
    lateinit var pairingStore: PairingStore

    // Lazy: aplikasi yang belum dipasangkan tidak perlu membangun grafik koneksi sama sekali.
    @Inject
    lateinit var companionRepository: dagger.Lazy<AgentCompanionRepository>

    override fun onCreate() {
        super.onCreate()
        // Setelah proses dimatikan sistem, sambungkan lagi ke relay hanya jika memang sudah dipasangkan.
        if (pairingStore.current.isPaired) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                runCatching { companionRepository.get().ensureConnected() }
            }
        }
    }
}
