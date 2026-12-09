package com.dwixlabs.camera.core.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dwixlabs.camera.core.datastore.CameraPreferencesDataStore
import com.dwixlabs.camera.data.repository.AgentCompanionRepository
import com.dwixlabs.camera.domain.model.OperatingMode
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * WorkManager worker for deferred and periodic IoT companion sync.
 * Respects Android Doze Mode and does NOT guarantee exact execution intervals.
 */
@HiltWorker
class AgentSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val companionRepository: AgentCompanionRepository,
    private val preferencesDataStore: CameraPreferencesDataStore,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val companion = preferencesDataStore.companionSettings.first()
        if (companion.syncPaused) return Result.success()

        val binding = companionRepository.getActiveBinding() ?: return Result.success()
        if (!binding.isPaired || binding.isRevoked) return Result.success()

        companionRepository.syncTelemetryNow()
        companionRepository.syncAuthorizedGalleryNow()
        return Result.success()
    }
}

@Singleton
class AgentWorkScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun schedulePeriodicSync(mode: OperatingMode, wifiOnlyMedia: Boolean) {
        val repeatMinutes = when (mode) {
            OperatingMode.POWER_SAVING -> 60L
            OperatingMode.BALANCED -> 30L
            OperatingMode.REAL_TIME -> 15L // Minimum allowed by Android WorkManager
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnlyMedia) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(mode == OperatingMode.POWER_SAVING)
            .build()

        val request = PeriodicWorkRequestBuilder<AgentSyncWorker>(repeatMinutes, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun cancelPeriodicSync() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    companion object {
        private const val WORK_NAME = "dwix_camera_companion_periodic_sync"
    }
}
