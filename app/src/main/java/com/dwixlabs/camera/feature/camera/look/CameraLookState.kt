package com.dwixlabs.camera.feature.camera.look

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.dwixlabs.camera.domain.model.CameraLook
import com.dwixlabs.camera.domain.model.CuteEffect
import com.dwixlabs.camera.domain.model.CuteFilter

/**
 * State filter + efek aktif. Hanya state UI (tidak ke DataStore) dan bertahan saat rotasi
 * lewat [rememberCameraLookState]. Sengaja bukan bagian CameraViewModel agar ViewModel
 * lama tidak membengkak; cukup di-pass ke shutter lewat `lookProvider`.
 */
@Stable
class CameraLookState(initial: CameraLook = CameraLook.None) {

    var look: CameraLook by mutableStateOf(initial)
        private set

    fun selectFilter(filter: CuteFilter) {
        val keep = look.filterIntensity
        look = look.copy(
            filter = filter,
            filterIntensity = if (keep < 0.05f) CameraLook.DEFAULT_INTENSITY else keep,
        )
    }

    fun selectEffect(effect: CuteEffect) {
        val keep = look.effectIntensity
        look = look.copy(
            effect = effect,
            effectIntensity = if (keep < 0.05f) CameraLook.DEFAULT_INTENSITY else keep,
        )
    }

    fun setFilterIntensity(value: Float) {
        look = look.copy(filterIntensity = value.coerceIn(0f, 1f))
    }

    fun setEffectIntensity(value: Float) {
        look = look.copy(effectIntensity = value.coerceIn(0f, 1f))
    }

    fun reset() {
        look = CameraLook.None
    }

    companion object {
        val Saver: Saver<CameraLookState, Any> = listSaver<CameraLookState, Any>(
            save = { s ->
                listOf(s.look.filter.ordinal, s.look.filterIntensity, s.look.effect.ordinal, s.look.effectIntensity)
            },
            restore = { v ->
                CameraLookState(
                    CameraLook(
                        filter = CuteFilter.entries[v[0] as Int],
                        filterIntensity = v[1] as Float,
                        effect = CuteEffect.entries[v[2] as Int],
                        effectIntensity = v[3] as Float,
                    ),
                )
            },
        )
    }
}

@Composable
fun rememberCameraLookState(): CameraLookState =
    rememberSaveable(saver = CameraLookState.Saver) { CameraLookState() }
