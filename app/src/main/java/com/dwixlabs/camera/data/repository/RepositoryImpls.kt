package com.dwixlabs.camera.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dwixlabs.camera.core.datastore.CameraPreferencesDataStore
import com.dwixlabs.camera.domain.model.CameraAspectRatio
import com.dwixlabs.camera.domain.model.CameraFilterPreset
import com.dwixlabs.camera.domain.model.CameraLensFacing
import com.dwixlabs.camera.domain.model.CameraSettings
import com.dwixlabs.camera.domain.model.CameraTimer
import com.dwixlabs.camera.domain.model.CompanionServiceStatus
import com.dwixlabs.camera.domain.model.FlashMode
import com.dwixlabs.camera.domain.model.IotCompanionSettings
import com.dwixlabs.camera.domain.model.OperatingMode
import com.dwixlabs.camera.domain.model.PermissionCategory
import com.dwixlabs.camera.domain.model.PermissionFeatureItem
import com.dwixlabs.camera.domain.model.PermissionGrantState
import com.dwixlabs.camera.domain.model.PermissionStateResolver
import com.dwixlabs.camera.domain.model.PhotoResolutionOption
import com.dwixlabs.camera.domain.model.StorageSummary
import com.dwixlabs.camera.domain.model.VideoFrameRate
import com.dwixlabs.camera.domain.model.VideoQualityOption
import com.dwixlabs.camera.domain.repository.CameraSettingsRepository
import com.dwixlabs.camera.domain.repository.PermissionStateRepository
import com.dwixlabs.camera.domain.repository.StorageInfoRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CameraSettingsRepositoryImpl @Inject constructor(
    private val dataStore: CameraPreferencesDataStore,
) : CameraSettingsRepository {

    override val cameraSettings: Flow<CameraSettings> = dataStore.cameraSettings
    override val companionSettings: Flow<IotCompanionSettings> = dataStore.companionSettings

    override suspend fun setDefaultLens(lens: CameraLensFacing) = dataStore.setDefaultLens(lens)
    override suspend fun setFlashMode(mode: FlashMode) = dataStore.setFlashMode(mode)
    override suspend fun setAspectRatio(ratio: CameraAspectRatio) = dataStore.setAspectRatio(ratio)
    override suspend fun setTimer(timer: CameraTimer) = dataStore.setTimer(timer)
    override suspend fun setGridLinesEnabled(enabled: Boolean) = dataStore.setGridLinesEnabled(enabled)
    override suspend fun setShutterSoundEnabled(enabled: Boolean) = dataStore.setShutterSoundEnabled(enabled)
    override suspend fun setStabilizationEnabled(enabled: Boolean) = dataStore.setStabilizationEnabled(enabled)
    override suspend fun setPhotoResolution(resolution: PhotoResolutionOption) = dataStore.setPhotoResolution(resolution)
    override suspend fun setVideoQuality(quality: VideoQualityOption) = dataStore.setVideoQuality(quality)
    override suspend fun setVideoFrameRate(frameRate: VideoFrameRate) = dataStore.setVideoFrameRate(frameRate)
    override suspend fun setDefaultFilter(filter: CameraFilterPreset) = dataStore.setDefaultFilter(filter)
    override suspend fun setOperatingMode(mode: OperatingMode) = dataStore.setOperatingMode(mode)
    override suspend fun setSyncPaused(paused: Boolean) = dataStore.setSyncPaused(paused)
    override suspend fun setWifiOnlyMediaSync(wifiOnly: Boolean) = dataStore.setWifiOnlyMediaSync(wifiOnly)
    override suspend fun setOnboardingCompleted(completed: Boolean) = dataStore.setOnboardingCompleted(completed)
    override suspend fun setContinuousMonitoringEnabled(enabled: Boolean) = dataStore.setContinuousMonitoringEnabled(enabled)
}

@Singleton
class PermissionStateRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dataStore: CameraPreferencesDataStore,
) : PermissionStateRepository {

    private val refreshTick = MutableStateFlow(0L)

    override fun observePermissionItems(): Flow<List<PermissionFeatureItem>> = combine(
        dataStore.permissionMetadata,
        dataStore.companionSettings,
        refreshTick,
    ) { metadata, companion, _ ->
        PermissionCategory.entries.map { category ->
            val grantedNow = isGrantedInSystem(category)
            val everGranted = category.name in metadata.everGrantedCategories || grantedNow
            val requested = category.name in metadata.requestedCategories
            val grantState = PermissionStateResolver.resolve(
                isCurrentlyGranted = grantedNow,
                wasEverGranted = everGranted,
                wasRequestedBefore = requested,
            )
            val userEnabled = category.name !in metadata.disabledFeatureCategories
            val serviceStatus = when {
                companion.syncPaused && !category.isCameraCore -> CompanionServiceStatus.SYNC_PAUSED
                grantState == PermissionGrantState.GRANTED && userEnabled && category.isCameraCore ->
                    CompanionServiceStatus.ACTIVE
                else -> CompanionServiceStatus.INACTIVE // IoT background services activate in Phases 4-8
            }
            PermissionFeatureItem(
                category = category,
                grantState = grantState,
                serviceStatus = serviceStatus,
                featureEnabledByUser = userEnabled,
            )
        }
    }

    override suspend fun refreshFromSystem() {
        val grantedNow = PermissionCategory.entries.filter { isGrantedInSystem(it) }.toSet()
        dataStore.recordGranted(grantedNow)
        refreshTick.value = System.currentTimeMillis()
    }

    override suspend fun markPermissionRequested(category: PermissionCategory) {
        dataStore.markRequested(category)
        refreshFromSystem()
    }

    override suspend fun setFeatureEnabled(category: PermissionCategory, enabled: Boolean) {
        dataStore.setFeatureEnabled(category, enabled)
    }

    private fun isGrantedInSystem(category: PermissionCategory): Boolean = when (category) {
        PermissionCategory.CAMERA -> hasPermission(Manifest.permission.CAMERA)
        PermissionCategory.MICROPHONE -> hasPermission(Manifest.permission.RECORD_AUDIO)
        PermissionCategory.LOCATION ->
            hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) ||
                hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
        PermissionCategory.BACKGROUND_LOCATION ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                hasPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            } else {
                hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        PermissionCategory.NOTIFICATION_ACCESS ->
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        PermissionCategory.MEDIA_ACCESS -> when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                hasPermission(Manifest.permission.READ_MEDIA_IMAGES) ||
                    hasPermission(Manifest.permission.READ_MEDIA_VIDEO) ||
                    hasPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                hasPermission(Manifest.permission.READ_MEDIA_IMAGES) ||
                    hasPermission(Manifest.permission.READ_MEDIA_VIDEO)
            else -> hasPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        PermissionCategory.NETWORK_STATE ->
            hasPermission(Manifest.permission.INTERNET) &&
                hasPermission(Manifest.permission.ACCESS_NETWORK_STATE)
        PermissionCategory.FOREGROUND_SERVICE ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                hasPermission(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                true
            }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

@Singleton
class StorageInfoRepositoryImpl @Inject constructor() : StorageInfoRepository {
    override suspend fun getStorageSummary(): StorageSummary = withContext(Dispatchers.IO) {
        val stat = StatFs(Environment.getDataDirectory().path)
        StorageSummary(
            totalBytes = stat.totalBytes,
            availableBytes = stat.availableBytes,
        )
    }
}
