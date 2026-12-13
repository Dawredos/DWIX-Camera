package com.dwixlabs.camera.domain.model

/**
 * "Cute look" = lapisan filter warna + efek overlay di atas pipeline kamera yang sudah ada.
 *
 * Sengaja dipisah dari [CameraFilterPreset] / [FilterAdjustments] supaya preset lama,
 * halaman Settings, dan unit test lama tidak terpengaruh.
 */
enum class CuteFilter(val label: String) {
    ORIGINAL("Original"),
    SOFT_PINK_GLOW("Soft Pink Glow"),
    PEACH_CREAM("Peach Cream"),
    Y2K_CANDY("Y2K Candy"),
    RETRO_FILM("Retro Film"),
    DREAMY_LAVENDER("Dreamy Lavender"),
}

enum class CuteEffect(val label: String, val hasIntensity: Boolean) {
    NONE("None", false),
    SPARKLE("Sparkle", true),
    BLUSH("Blush Cheeks", true),
    HEARTS("Cute Hearts", true),
    POLAROID("Polaroid", false),
    SOFT_VIGNETTE("Soft Vignette", true),
}

/** Satu filter + satu efek aktif, masing-masing punya intensitas 0f..1f. */
data class CameraLook(
    val filter: CuteFilter = CuteFilter.ORIGINAL,
    val filterIntensity: Float = DEFAULT_INTENSITY,
    val effect: CuteEffect = CuteEffect.NONE,
    val effectIntensity: Float = DEFAULT_INTENSITY,
) {
    val hasFilter: Boolean
        get() = filter != CuteFilter.ORIGINAL && filterIntensity > 0.01f

    val hasEffect: Boolean
        get() = effect != CuteEffect.NONE

    val isNeutral: Boolean
        get() = !hasFilter && !hasEffect

    /** Label ringkas untuk chip indikator, mis. "Soft Pink Glow · Sparkle". */
    val summary: String
        get() = listOfNotNull(
            filter.label.takeIf { hasFilter },
            effect.label.takeIf { hasEffect },
        ).joinToString(" · ")

    companion object {
        const val DEFAULT_INTENSITY = 0.7f
        val None = CameraLook()
    }
}
