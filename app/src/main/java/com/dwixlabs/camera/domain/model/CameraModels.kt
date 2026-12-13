package com.dwixlabs.camera.domain.model

enum class CameraLensFacing(val label: String) {
    REAR("Rear"),
    FRONT("Front"),
}

enum class FlashMode(val label: String) {
    OFF("Off"),
    AUTO("Auto"),
    ON("On"),
    TORCH("Torch"),
}

enum class CameraAspectRatio(val label: String, val ratioFloat: Float) {
    RATIO_1_1("1:1", 1f),
    RATIO_4_5("4:5", 4f / 5f),
    RATIO_4_3("4:3", 3f / 4f),
    RATIO_16_9("9:16", 9f / 16f), // nama enum dipertahankan agar nilai DataStore lama tetap valid
}

enum class CameraTimer(val seconds: Int, val label: String) {
    OFF(0, "Off"),
    THREE_SEC(3, "3s"),
    TEN_SEC(10, "10s"),
}

enum class CameraCaptureMode(val label: String) {
    PHOTO("Photo"),
    PORTRAIT("Portrait"),
    SQUARE("Square"),
    NIGHT("Night"),
    VIDEO("Video"),
}

enum class PhotoResolutionOption(val label: String, val maxLongEdgePx: Int?) {
    MAX("Max Sensor", null),
    BALANCED_12MP("12 MP (4000px)", 4000),
    COMPACT_5MP("5 MP (2560px)", 2560),
}

enum class VideoQualityOption(val label: String) {
    SD("480p SD"),
    HD("720p HD"),
    FHD("1080p FHD"),
    UHD("4K UHD"),
}

enum class VideoFrameRate(val fps: Int, val label: String) {
    FPS_30(30, "30 fps"),
    FPS_60(60, "60 fps"),
}

enum class CameraFilterPreset(val label: String) {
    NATURAL("Natural"),
    WARM("Warm"),
    COOL("Cool"),
    VINTAGE("Vintage"),
    BLACK_AND_WHITE("B&W"),
    CINEMATIC("Cinematic"),
    RETRO("Retro"),
    SOFT("Soft"),
    VIVID("Vivid"),
    PORTRAIT_TONE("Portrait"),
}

data class FilterAdjustments(
    val brightness: Float = 0f,     // -1f..1f
    val contrast: Float = 0f,       // -1f..1f
    val saturation: Float = 0f,     // -1f..1f
    val temperature: Float = 0f,    // -1f..1f (cool..warm)
    val sharpness: Float = 0f,      // 0f..1f
    val vignette: Float = 0f,       // 0f..1f
    val highlights: Float = 0f,     // -1f..1f
    val shadows: Float = 0f,        // -1f..1f
) {
    val isNeutral: Boolean
        get() = brightness == 0f && contrast == 0f && saturation == 0f &&
            temperature == 0f && sharpness == 0f && vignette == 0f &&
            highlights == 0f && shadows == 0f
}

data class CameraCapabilities(
    val hasFrontCamera: Boolean = false,
    val hasRearCamera: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val minZoomRatio: Float = 1f,
    val maxZoomRatio: Float = 1f,
    val exposureRange: IntRange = 0..0,
    val exposureStepEv: Float = 0f,
    val supportsPortraitExtension: Boolean = false,
    val supportsNightExtension: Boolean = false,
    val supportedVideoQualities: List<VideoQualityOption> = listOf(VideoQualityOption.HD, VideoQualityOption.FHD),
)

data class CameraSettings(
    val defaultLensFacing: CameraLensFacing = CameraLensFacing.REAR,
    val flashMode: FlashMode = FlashMode.OFF,
    val aspectRatio: CameraAspectRatio = CameraAspectRatio.RATIO_4_3,
    val timer: CameraTimer = CameraTimer.OFF,
    val gridLinesEnabled: Boolean = true,
    val shutterSoundEnabled: Boolean = true,
    val stabilizationEnabled: Boolean = true,
    val photoResolution: PhotoResolutionOption = PhotoResolutionOption.MAX,
    val videoQuality: VideoQualityOption = VideoQualityOption.FHD,
    val videoFrameRate: VideoFrameRate = VideoFrameRate.FPS_30,
    val defaultFilter: CameraFilterPreset = CameraFilterPreset.NATURAL,
    val saveLocationLabel: String = "MediaStore (DCIM/DWIXCamera)",
)
