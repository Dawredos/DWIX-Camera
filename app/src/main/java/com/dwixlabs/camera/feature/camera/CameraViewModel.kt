package com.dwixlabs.camera.feature.camera

import android.content.Context
import android.media.MediaActionSound
import android.net.Uri
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dwixlabs.camera.core.camera.CameraMediaSaver
import com.dwixlabs.camera.domain.model.CameraAspectRatio
import com.dwixlabs.camera.domain.model.CameraCapabilities
import com.dwixlabs.camera.domain.model.CameraLook
import com.dwixlabs.camera.domain.model.CameraCaptureMode
import com.dwixlabs.camera.domain.model.CameraFilterPreset
import com.dwixlabs.camera.domain.model.CameraLensFacing
import com.dwixlabs.camera.domain.model.CameraSettings
import com.dwixlabs.camera.domain.model.CameraTimer
import com.dwixlabs.camera.domain.model.FilterAdjustments
import com.dwixlabs.camera.domain.model.FlashMode
import com.dwixlabs.camera.domain.model.PermissionCategory
import com.dwixlabs.camera.domain.model.PermissionGrantState
import com.dwixlabs.camera.domain.repository.CameraSettingsRepository
import com.dwixlabs.camera.domain.repository.PermissionStateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CameraUiState(
    val hasCameraPermission: Boolean = false,
    val hasMicrophonePermission: Boolean = false,
    val activeLens: CameraLensFacing = CameraLensFacing.REAR,
    val captureMode: CameraCaptureMode = CameraCaptureMode.PHOTO,
    val settings: CameraSettings = CameraSettings(),
    val capabilities: CameraCapabilities = CameraCapabilities(),
    val selectedFilter: CameraFilterPreset = CameraFilterPreset.NATURAL,
    val adjustments: FilterAdjustments = FilterAdjustments(),
    val showFiltersPanel: Boolean = false,
    val showAdjustmentsPanel: Boolean = false,
    val showExposurePanel: Boolean = false,
    val currentZoomRatio: Float = 1f,
    val exposureIndex: Int = 0,
    val countdownSecondsLeft: Int = 0,
    val isCapturingPhoto: Boolean = false,
    val isRecordingVideo: Boolean = false,
    val recordingSeconds: Long = 0L,
    val lastCapturedUri: Uri? = null,
    val statusBanner: String? = null,
) {
    val availableModes: List<CameraCaptureMode>
        get() = buildList {
            add(CameraCaptureMode.PHOTO)
            if (capabilities.supportsPortraitExtension) add(CameraCaptureMode.PORTRAIT)
            add(CameraCaptureMode.SQUARE)
            if (capabilities.supportsNightExtension) add(CameraCaptureMode.NIGHT)
            add(CameraCaptureMode.VIDEO)
        }
}

@HiltViewModel
class CameraViewModel @Inject constructor(
    private val cameraSettingsRepository: CameraSettingsRepository,
    private val permissionStateRepository: PermissionStateRepository,
    private val cameraMediaSaver: CameraMediaSaver,
) : ViewModel() {

    private data class EphemeralState(
        val activeLensOverride: CameraLensFacing? = null,
        val captureMode: CameraCaptureMode = CameraCaptureMode.PHOTO,
        val capabilities: CameraCapabilities = CameraCapabilities(),
        val selectedFilterOverride: CameraFilterPreset? = null,
        val adjustments: FilterAdjustments = FilterAdjustments(),
        val showFiltersPanel: Boolean = false,
        val showAdjustmentsPanel: Boolean = false,
        val showExposurePanel: Boolean = false,
        val currentZoomRatio: Float = 1f,
        val exposureIndex: Int = 0,
        val countdownSecondsLeft: Int = 0,
        val isCapturingPhoto: Boolean = false,
        val isRecordingVideo: Boolean = false,
        val recordingSeconds: Long = 0L,
        val lastCapturedUri: Uri? = null,
        val statusBanner: String? = null,
    )

    private val ephemeral = MutableStateFlow(EphemeralState())
    private var activeRecording: Recording? = null
    private var timerJob: Job? = null
    private var recordClockJob: Job? = null
    private val shutterSound by lazy { MediaActionSound() }

    val uiState: StateFlow<CameraUiState> = combine(
        cameraSettingsRepository.cameraSettings,
        permissionStateRepository.observePermissionItems(),
        ephemeral,
    ) { settings, permItems, state ->
        val cameraGranted = permItems
            .firstOrNull { it.category == PermissionCategory.CAMERA }
            ?.grantState == PermissionGrantState.GRANTED
        val micGranted = permItems
            .firstOrNull { it.category == PermissionCategory.MICROPHONE }
            ?.grantState == PermissionGrantState.GRANTED

        val allowedModes = buildList {
            add(CameraCaptureMode.PHOTO)
            if (state.capabilities.supportsPortraitExtension) add(CameraCaptureMode.PORTRAIT)
            add(CameraCaptureMode.SQUARE)
            if (state.capabilities.supportsNightExtension) add(CameraCaptureMode.NIGHT)
            add(CameraCaptureMode.VIDEO)
        }
        val safeMode = if (state.captureMode in allowedModes) state.captureMode else CameraCaptureMode.PHOTO

        CameraUiState(
            hasCameraPermission = cameraGranted,
            hasMicrophonePermission = micGranted,
            activeLens = state.activeLensOverride ?: settings.defaultLensFacing,
            captureMode = safeMode,
            settings = settings,
            capabilities = state.capabilities,
            selectedFilter = state.selectedFilterOverride ?: settings.defaultFilter,
            adjustments = state.adjustments,
            showFiltersPanel = state.showFiltersPanel,
            showAdjustmentsPanel = state.showAdjustmentsPanel,
            showExposurePanel = state.showExposurePanel,
            currentZoomRatio = state.currentZoomRatio,
            exposureIndex = state.exposureIndex,
            countdownSecondsLeft = state.countdownSecondsLeft,
            isCapturingPhoto = state.isCapturingPhoto,
            isRecordingVideo = state.isRecordingVideo,
            recordingSeconds = state.recordingSeconds,
            lastCapturedUri = state.lastCapturedUri,
            statusBanner = state.statusBanner,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CameraUiState(),
    )

    fun onPermissionResult(category: PermissionCategory) {
        viewModelScope.launch {
            permissionStateRepository.markPermissionRequested(category)
        }
    }

    fun onCapabilitiesUpdated(capabilities: CameraCapabilities) {
        ephemeral.update {
            it.copy(
                capabilities = capabilities,
                currentZoomRatio = it.currentZoomRatio.coerceIn(
                    capabilities.minZoomRatio,
                    capabilities.maxZoomRatio,
                ),
            )
        }
    }

    fun toggleLens() {
        if (uiState.value.isRecordingVideo) return
        val next = if (uiState.value.activeLens == CameraLensFacing.REAR) {
            CameraLensFacing.FRONT
        } else {
            CameraLensFacing.REAR
        }
        ephemeral.update { it.copy(activeLensOverride = next, currentZoomRatio = 1f, exposureIndex = 0) }
    }

    fun selectMode(mode: CameraCaptureMode) {
        if (uiState.value.isRecordingVideo) return
        val previousMode = uiState.value.captureMode
        ephemeral.update { it.copy(captureMode = mode) }
        val settings = uiState.value.settings
        if (mode == CameraCaptureMode.SQUARE) {
            viewModelScope.launch { cameraSettingsRepository.setAspectRatio(CameraAspectRatio.RATIO_1_1) }
        } else if (previousMode == CameraCaptureMode.SQUARE && settings.aspectRatio == CameraAspectRatio.RATIO_1_1) {
            // Keluar dari mode kotak: kembalikan rasio, kalau tidak foto/video tetap 1:1.
            viewModelScope.launch { cameraSettingsRepository.setAspectRatio(CameraAspectRatio.RATIO_4_3) }
        }
    }

    fun cycleFlashMode() {
        val next = when (uiState.value.settings.flashMode) {
            FlashMode.OFF -> FlashMode.AUTO
            FlashMode.AUTO -> FlashMode.ON
            FlashMode.ON -> FlashMode.TORCH
            FlashMode.TORCH -> FlashMode.OFF
        }
        viewModelScope.launch { cameraSettingsRepository.setFlashMode(next) }
    }

    fun setAspectRatio(ratio: CameraAspectRatio) {
        viewModelScope.launch { cameraSettingsRepository.setAspectRatio(ratio) }
    }

    fun cycleAspectRatio() {
        val all = CameraAspectRatio.entries
        val next = all[(all.indexOf(uiState.value.settings.aspectRatio) + 1) % all.size]
        viewModelScope.launch { cameraSettingsRepository.setAspectRatio(next) }
    }

    fun cycleTimer() {
        val all = CameraTimer.entries
        val next = all[(all.indexOf(uiState.value.settings.timer) + 1) % all.size]
        viewModelScope.launch { cameraSettingsRepository.setTimer(next) }
    }

    fun toggleGridLines() {
        viewModelScope.launch {
            cameraSettingsRepository.setGridLinesEnabled(!uiState.value.settings.gridLinesEnabled)
        }
    }

    fun toggleExposurePanel() {
        ephemeral.update {
            it.copy(
                showExposurePanel = !it.showExposurePanel,
                showFiltersPanel = false,
                showAdjustmentsPanel = false,
            )
        }
    }

    fun toggleFiltersPanel() {
        ephemeral.update {
            it.copy(
                showFiltersPanel = !it.showFiltersPanel,
                showAdjustmentsPanel = false,
                showExposurePanel = false,
            )
        }
    }

    fun toggleAdjustmentsPanel() {
        ephemeral.update {
            it.copy(
                showAdjustmentsPanel = !it.showAdjustmentsPanel,
                showFiltersPanel = false,
                showExposurePanel = false,
            )
        }
    }

    fun selectFilter(filter: CameraFilterPreset) {
        ephemeral.update { it.copy(selectedFilterOverride = filter) }
    }

    fun updateAdjustments(transform: (FilterAdjustments) -> FilterAdjustments) {
        ephemeral.update { it.copy(adjustments = transform(it.adjustments)) }
    }

    fun resetAdjustments() {
        ephemeral.update { it.copy(adjustments = FilterAdjustments(), selectedFilterOverride = CameraFilterPreset.NATURAL) }
    }

    fun setZoomRatio(ratio: Float) {
        ephemeral.update { it.copy(currentZoomRatio = ratio) }
    }

    fun setExposureIndex(index: Int) {
        ephemeral.update { it.copy(exposureIndex = index) }
    }

    fun onShutterPressed(
        context: Context,
        imageCapture: ImageCapture?,
        videoCapture: VideoCapture<Recorder>?,
        // Dibaca saat foto benar-benar diambil (termasuk setelah hitung mundur timer).
        lookProvider: () -> CameraLook = { CameraLook.None },
    ) {
        val state = uiState.value
        if (state.captureMode == CameraCaptureMode.VIDEO) {
            toggleVideoRecording(context, videoCapture)
            return
        }

        if (state.isCapturingPhoto || state.countdownSecondsLeft > 0) return
        val captureUseCase = imageCapture ?: return
        val timerSec = state.settings.timer.seconds

        if (timerSec > 0) {
            timerJob?.cancel()
            timerJob = viewModelScope.launch {
                for (sec in timerSec downTo 1) {
                    ephemeral.update { it.copy(countdownSecondsLeft = sec) }
                    delay(1_000L)
                }
                ephemeral.update { it.copy(countdownSecondsLeft = 0) }
                executePhotoCapture(context, captureUseCase, lookProvider())
            }
        } else {
            executePhotoCapture(context, captureUseCase, lookProvider())
        }
    }

    private fun executePhotoCapture(context: Context, imageCapture: ImageCapture, look: CameraLook) {
        val state = uiState.value
        ephemeral.update { it.copy(isCapturingPhoto = true) }

        if (state.settings.shutterSoundEnabled) {
            runCatching { shutterSound.play(MediaActionSound.SHUTTER_CLICK) }
        }

        imageCapture.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    viewModelScope.launch {
                        val result = cameraMediaSaver.saveCapturedPhoto(
                            context = context,
                            imageProxy = image,
                            aspectRatio = state.settings.aspectRatio,
                            resolution = state.settings.photoResolution,
                            filter = state.selectedFilter,
                            adjustments = state.adjustments,
                            mirrorHorizontally = state.activeLens == CameraLensFacing.FRONT,
                            look = look,
                        )
                        image.close()
                        result.fold(
                            onSuccess = { uri ->
                                ephemeral.update {
                                    it.copy(
                                        isCapturingPhoto = false,
                                        lastCapturedUri = uri,
                                        statusBanner = "Photo saved to DCIM/DWIXCamera",
                                    )
                                }
                            },
                            onFailure = { error ->
                                ephemeral.update {
                                    it.copy(
                                        isCapturingPhoto = false,
                                        statusBanner = error.message ?: "Failed to save photo",
                                    )
                                }
                            },
                        )
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    ephemeral.update {
                        it.copy(
                            isCapturingPhoto = false,
                            statusBanner = exception.message ?: "Photo capture failed",
                        )
                    }
                }
            },
        )
    }

    @Suppress("MissingPermission")
    private fun toggleVideoRecording(
        context: Context,
        videoCapture: VideoCapture<Recorder>?,
    ) {
        val currentRecording = activeRecording
        if (currentRecording != null) {
            currentRecording.stop()
            activeRecording = null
            recordClockJob?.cancel()
            ephemeral.update { it.copy(isRecordingVideo = false, recordingSeconds = 0L) }
            return
        }

        val capture = videoCapture ?: return
        val outputOptions = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        )
            .setContentValues(cameraMediaSaver.buildVideoContentValues())
            .build()

        var pending = capture.output.prepareRecording(context, outputOptions)
        if (uiState.value.hasMicrophonePermission) {
            pending = pending.withAudioEnabled()
        }

        if (uiState.value.settings.shutterSoundEnabled) {
            runCatching { shutterSound.play(MediaActionSound.START_VIDEO_RECORDING) }
        }

        activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    ephemeral.update { it.copy(isRecordingVideo = true, recordingSeconds = 0L) }
                    recordClockJob?.cancel()
                    recordClockJob = viewModelScope.launch {
                        while (true) {
                            delay(1_000L)
                            ephemeral.update { it.copy(recordingSeconds = it.recordingSeconds + 1L) }
                        }
                    }
                }
                is VideoRecordEvent.Finalize -> {
                    recordClockJob?.cancel()
                    activeRecording = null
                    if (uiState.value.settings.shutterSoundEnabled) {
                        runCatching { shutterSound.play(MediaActionSound.STOP_VIDEO_RECORDING) }
                    }
                    if (!event.hasError()) {
                        ephemeral.update {
                            it.copy(
                                isRecordingVideo = false,
                                recordingSeconds = 0L,
                                lastCapturedUri = event.outputResults.outputUri,
                                statusBanner = "Video saved to DCIM/DWIXCamera",
                            )
                        }
                    } else {
                        ephemeral.update {
                            it.copy(
                                isRecordingVideo = false,
                                recordingSeconds = 0L,
                                statusBanner = "Video recording error: ${event.cause?.message ?: event.error}",
                            )
                        }
                    }
                }
            }
        }
    }

    fun dismissBanner() {
        ephemeral.update { it.copy(statusBanner = null) }
    }

    override fun onCleared() {
        super.onCleared()
        activeRecording?.stop()
        timerJob?.cancel()
        recordClockJob?.cancel()
        runCatching { shutterSound.release() }
    }
}
