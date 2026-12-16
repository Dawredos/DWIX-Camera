package com.dwixlabs.camera.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dwixlabs.camera.core.service.DwixAgentForegroundService
import com.dwixlabs.camera.domain.model.CameraAspectRatio
import com.dwixlabs.camera.domain.model.CameraFilterPreset
import com.dwixlabs.camera.domain.model.CameraLensFacing
import com.dwixlabs.camera.domain.model.CameraSettings
import com.dwixlabs.camera.domain.model.CameraTimer
import com.dwixlabs.camera.domain.model.IotCompanionSettings
import com.dwixlabs.camera.domain.model.OperatingMode
import com.dwixlabs.camera.domain.model.PhotoResolutionOption
import com.dwixlabs.camera.domain.model.StorageSummary
import com.dwixlabs.camera.domain.model.VideoFrameRate
import com.dwixlabs.camera.domain.model.VideoQualityOption
import com.dwixlabs.camera.domain.repository.CameraSettingsRepository
import com.dwixlabs.camera.domain.repository.StorageInfoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val cameraSettings: CameraSettings = CameraSettings(),
    val companionSettings: IotCompanionSettings = IotCompanionSettings(),
    val storageSummary: StorageSummary? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val cameraSettingsRepository: CameraSettingsRepository,
    private val storageInfoRepository: StorageInfoRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val storageFlow = MutableStateFlow<StorageSummary?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        cameraSettingsRepository.cameraSettings,
        cameraSettingsRepository.companionSettings,
        storageFlow,
    ) { camera, companion, storage ->
        SettingsUiState(
            cameraSettings = camera,
            companionSettings = companion,
            storageSummary = storage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

    init {
        refreshStorage()
    }

    fun refreshStorage() {
        viewModelScope.launch {
            storageFlow.value = storageInfoRepository.getStorageSummary()
        }
    }

    fun setDefaultLens(lens: CameraLensFacing) {
        viewModelScope.launch { cameraSettingsRepository.setDefaultLens(lens) }
    }

    fun setAspectRatio(ratio: CameraAspectRatio) {
        viewModelScope.launch { cameraSettingsRepository.setAspectRatio(ratio) }
    }

    fun setTimer(timer: CameraTimer) {
        viewModelScope.launch { cameraSettingsRepository.setTimer(timer) }
    }

    fun setGridLines(enabled: Boolean) {
        viewModelScope.launch { cameraSettingsRepository.setGridLinesEnabled(enabled) }
    }

    fun setShutterSound(enabled: Boolean) {
        viewModelScope.launch { cameraSettingsRepository.setShutterSoundEnabled(enabled) }
    }

    fun setStabilization(enabled: Boolean) {
        viewModelScope.launch { cameraSettingsRepository.setStabilizationEnabled(enabled) }
    }

    fun setPhotoResolution(resolution: PhotoResolutionOption) {
        viewModelScope.launch { cameraSettingsRepository.setPhotoResolution(resolution) }
    }

    fun setVideoQuality(quality: VideoQualityOption) {
        viewModelScope.launch { cameraSettingsRepository.setVideoQuality(quality) }
    }

    fun setVideoFrameRate(frameRate: VideoFrameRate) {
        viewModelScope.launch { cameraSettingsRepository.setVideoFrameRate(frameRate) }
    }

    fun setDefaultFilter(filter: CameraFilterPreset) {
        viewModelScope.launch { cameraSettingsRepository.setDefaultFilter(filter) }
    }

    fun setOperatingMode(mode: OperatingMode) {
        viewModelScope.launch { cameraSettingsRepository.setOperatingMode(mode) }
    }

    fun setSyncPaused(paused: Boolean) {
        viewModelScope.launch { cameraSettingsRepository.setSyncPaused(paused) }
    }

    fun setWifiOnlyMediaSync(wifiOnly: Boolean) {
        viewModelScope.launch { cameraSettingsRepository.setWifiOnlyMediaSync(wifiOnly) }
    }

    /**
     * Toggle ini HARUS dipanggil dari UI yang sedang foreground (di sini, Settings screen).
     * Android melarang menyalakan foreground service tipe kamera/mikrofon dari background,
     * jadi service standby-nya dinyalakan langsung di sini, saat app masih foreground,
     * bukan dinyalakan nanti dari request Controller.
     */
    fun setContinuousMonitoringEnabled(enabled: Boolean) {
        viewModelScope.launch {
            cameraSettingsRepository.setContinuousMonitoringEnabled(enabled)
            if (enabled) {
                DwixAgentForegroundService.start(context, "STANDBY")
            } else {
                DwixAgentForegroundService.stop(context)
            }
        }
    }
}
