package com.dwixlabs.camera.domain.repository

import com.dwixlabs.camera.domain.model.CameraAspectRatio
import com.dwixlabs.camera.domain.model.CameraFilterPreset
import com.dwixlabs.camera.domain.model.CameraLensFacing
import com.dwixlabs.camera.domain.model.CameraSettings
import com.dwixlabs.camera.domain.model.CameraTimer
import com.dwixlabs.camera.domain.model.FlashMode
import com.dwixlabs.camera.domain.model.IotCompanionSettings
import com.dwixlabs.camera.domain.model.OperatingMode
import com.dwixlabs.camera.domain.model.PermissionCategory
import com.dwixlabs.camera.domain.model.PermissionFeatureItem
import com.dwixlabs.camera.domain.model.PhotoResolutionOption
import com.dwixlabs.camera.domain.model.StorageSummary
import com.dwixlabs.camera.domain.model.VideoFrameRate
import com.dwixlabs.camera.domain.model.VideoQualityOption
import kotlinx.coroutines.flow.Flow

interface CameraSettingsRepository {
    val cameraSettings: Flow<CameraSettings>
    val companionSettings: Flow<IotCompanionSettings>
    suspend fun setDefaultLens(lens: CameraLensFacing)
    suspend fun setFlashMode(mode: FlashMode)
    suspend fun setAspectRatio(ratio: CameraAspectRatio)
    suspend fun setTimer(timer: CameraTimer)
    suspend fun setGridLinesEnabled(enabled: Boolean)
    suspend fun setShutterSoundEnabled(enabled: Boolean)
    suspend fun setStabilizationEnabled(enabled: Boolean)
    suspend fun setPhotoResolution(resolution: PhotoResolutionOption)
    suspend fun setVideoQuality(quality: VideoQualityOption)
    suspend fun setVideoFrameRate(frameRate: VideoFrameRate)
    suspend fun setDefaultFilter(filter: CameraFilterPreset)
    suspend fun setOperatingMode(mode: OperatingMode)
    suspend fun setSyncPaused(paused: Boolean)
    suspend fun setWifiOnlyMediaSync(wifiOnly: Boolean)
    suspend fun setOnboardingCompleted(completed: Boolean)
    suspend fun setContinuousMonitoringEnabled(enabled: Boolean)
}

interface PermissionStateRepository {
    fun observePermissionItems(): Flow<List<PermissionFeatureItem>>
    suspend fun refreshFromSystem()
    suspend fun markPermissionRequested(category: PermissionCategory)
    suspend fun setFeatureEnabled(category: PermissionCategory, enabled: Boolean)
}

interface StorageInfoRepository {
    suspend fun getStorageSummary(): StorageSummary
}
