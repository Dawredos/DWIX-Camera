package com.dwixlabs.camera.core.camera

import android.content.Context
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.core.content.ContextCompat
import com.dwixlabs.camera.domain.model.CameraCapabilities
import com.dwixlabs.camera.domain.model.VideoQualityOption
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

object CameraCapabilityInspector {

    suspend fun inspect(
        context: Context,
        provider: ProcessCameraProvider,
        activeCameraInfo: CameraInfo,
        selector: CameraSelector,
    ): CameraCapabilities {
        val hasRear = runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)
        val hasFront = runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)
        val zoom = activeCameraInfo.zoomState.value
        val exposure = activeCameraInfo.exposureState

        val supportedQualities = QualitySelector.getSupportedQualities(activeCameraInfo).mapNotNull { quality ->
            when (quality) {
                Quality.SD -> VideoQualityOption.SD
                Quality.HD -> VideoQualityOption.HD
                Quality.FHD -> VideoQualityOption.FHD
                Quality.UHD -> VideoQualityOption.UHD
                else -> null
            }
        }.ifEmpty { listOf(VideoQualityOption.HD, VideoQualityOption.FHD) }

        val extensionsManager = runCatching { getExtensionsManager(context, provider) }.getOrNull()
        val supportsPortrait = extensionsManager?.isExtensionAvailable(selector, ExtensionMode.BOKEH) ?: false
        val supportsNight = extensionsManager?.isExtensionAvailable(selector, ExtensionMode.NIGHT) ?: false

        return CameraCapabilities(
            hasFrontCamera = hasFront,
            hasRearCamera = hasRear,
            hasFlashUnit = activeCameraInfo.hasFlashUnit(),
            minZoomRatio = zoom?.minZoomRatio ?: 1f,
            maxZoomRatio = zoom?.maxZoomRatio ?: 1f,
            exposureRange = exposure.exposureCompensationRange.lower..exposure.exposureCompensationRange.upper,
            exposureStepEv = exposure.exposureCompensationStep.toFloat(),
            supportsPortraitExtension = supportsPortrait,
            supportsNightExtension = supportsNight,
            supportedVideoQualities = supportedQualities,
        )
    }

    private suspend fun getExtensionsManager(
        context: Context,
        provider: ProcessCameraProvider,
    ): ExtensionsManager = suspendCancellableCoroutine { cont ->
        val future = ExtensionsManager.getInstanceAsync(context, provider)
        future.addListener(
            {
                if (cont.isActive) {
                    cont.resume(future.get())
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }
}
