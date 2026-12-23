package com.dwixlabs.camera.core.service

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.dwixlabs.camera.core.pairing.PairingStore
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * Cadangan untuk [LinkRestartScheduler]. AlarmManager bisa ikut dibatalkan oleh sebagian HP (mis.
 * MIUI/ColorOS/One UI) saat aplikasi digeser dari recent apps atau kena "force stop ringan" milik
 * vendor; WorkManager dijadwalkan lewat sistem Jobscheduler/WorkManager sendiri dan jauh lebih
 * tahan terhadap itu, walau intervalnya minimal 15 menit (batas sistem Android, bukan pilihan kami).
 *
 * Tugasnya ringan: cuma memastikan [DwixLinkService] menyala kalau memang seharusnya menyala.
 * Bukan pengganti alarm 2-5 detik untuk reaksi cepat, melainkan jaring pengaman kalau alarm itu
 * gagal terjadwal/dibatalkan.
 */
@HiltWorker
class LinkHeartbeatWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val pairingStore: PairingStore,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        runCatching { LinkServiceController.sync(applicationContext, pairingStore.current) }
        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "dwix_link_heartbeat"

        /** Aman dipanggil berulang: WorkManager tidak menduplikasi job dengan policy UPDATE. */
        fun ensureScheduled(context: Context) {
            val request = PeriodicWorkRequestBuilder<LinkHeartbeatWorker>(15, TimeUnit.MINUTES)
                .setInputData(workDataOf())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
