package com.dwixlabs.camera

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.dwixlabs.camera.core.pairing.PairingStore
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
    lateinit var pairingStore: PairingStore

    // Lazy: aplikasi yang belum dipasangkan tidak perlu membangun grafik koneksi sama sekali.
    @Inject
    lateinit var companionRepository: dagger.Lazy<AgentCompanionRepository>

    // Tanpa ini, WorkManager memakai factory bawaan yang TIDAK BISA membuat LinkHeartbeatWorker
    // (dia @HiltWorker, butuh PairingStore dari Hilt) -> heartbeat cadangan 15 menit gagal diam-diam
    // setiap kali dijadwalkan, dan satu-satunya jaring pengaman yang tersisa adalah alarm 2-5 detik
    // yang mudah ikut terhapus saat HP melakukan "force stop ringan" vendor.
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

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
