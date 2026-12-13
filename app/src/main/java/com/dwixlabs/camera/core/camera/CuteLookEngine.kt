package com.dwixlabs.camera.core.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import com.dwixlabs.camera.domain.model.CameraLook
import com.dwixlabs.camera.domain.model.CuteFilter

/**
 * Mesin filter warna "cute" + efek overlay.
 *
 * Filter = ColorMatrix yang di-lerp dari identity -> target sesuai intensitas, lalu
 * disambung ke matrix lama lewat parameter `extraColorMatrix` di [ImageFilterProcessor]
 * (satu pass tambahan nol: preview & simpan foto memakai matrix gabungan yang sama).
 */
object CuteLookEngine {

    private val IDENTITY = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )

    /** null kalau filter tidak mengubah apa pun (hemat satu pass di preview & capture). */
    fun colorMatrixOrNull(look: CameraLook): ColorMatrix? =
        if (look.hasFilter) filterMatrix(look.filter, look.filterIntensity) else null

    fun filterMatrix(filter: CuteFilter, intensity: Float): ColorMatrix {
        val t = intensity.coerceIn(0f, 1f)
        return ColorMatrix(lerp(IDENTITY, target(filter).array, t))
    }

    /**
     * Gambar efek overlay ke bitmap. Mengembalikan instance yang sama jika tidak ada efek
     * atau bitmap sudah mutable (digambar in-place, tanpa alokasi 12 MP tambahan).
     */
    fun applyEffect(source: Bitmap, look: CameraLook): Bitmap {
        if (!look.hasEffect) return source
        val target = if (source.isMutable) source else source.copy(Bitmap.Config.ARGB_8888, true) ?: return source
        LookEffectPainter().draw(
            canvas = Canvas(target),
            width = target.width.toFloat(),
            height = target.height.toFloat(),
            effect = look.effect,
            intensity = look.effectIntensity,
            phase = 0.25f, // frame diam saat foto diambil
        )
        return target
    }

    internal fun lerp(a: FloatArray, b: FloatArray, t: Float): FloatArray =
        FloatArray(a.size) { a[it] + (b[it] - a[it]) * t }

    // ------------------------------------------------------------ target matrices

    private fun target(filter: CuteFilter): ColorMatrix = ColorMatrix().apply {
        when (filter) {
            CuteFilter.ORIGINAL -> Unit
            CuteFilter.SOFT_PINK_GLOW -> {
                postConcat(contrast(0.90f))
                postConcat(brightness(14f))
                postConcat(tint(1.05f, 0.97f, 1.02f, 6f, 0f, 4f))
                postConcat(saturation(1.08f))
            }
            CuteFilter.PEACH_CREAM -> {
                postConcat(contrast(0.94f))
                postConcat(brightness(10f))
                postConcat(tint(1.07f, 1.01f, 0.90f, 8f, 3f, -2f))
                postConcat(saturation(1.05f))
            }
            CuteFilter.Y2K_CANDY -> {
                postConcat(saturation(1.45f))
                postConcat(contrast(1.10f))
                postConcat(tint(1.06f, 0.94f, 1.12f, 4f, 0f, 8f))
            }
            CuteFilter.RETRO_FILM -> {
                postConcat(saturation(0.78f))
                postConcat(contrast(1.06f))
                postConcat(tint(1.06f, 1.00f, 0.88f, 10f, 6f, 2f))
                postConcat(tint(0.92f, 0.92f, 0.92f, 14f, 14f, 14f)) // faded blacks
            }
            CuteFilter.DREAMY_LAVENDER -> {
                postConcat(saturation(0.92f))
                postConcat(contrast(0.88f))
                postConcat(brightness(12f))
                postConcat(tint(0.99f, 0.96f, 1.08f, 6f, 2f, 12f))
            }
        }
    }

    private fun saturation(s: Float) = ColorMatrix().apply { setSaturation(s) }

    private fun contrast(c: Float): ColorMatrix {
        val t = (1f - c) * 127.5f
        return ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
    }

    private fun brightness(offset: Float) = tint(1f, 1f, 1f, offset, offset, offset)

    private fun tint(r: Float, g: Float, b: Float, ro: Float, go: Float, bo: Float) = ColorMatrix(
        floatArrayOf(
            r, 0f, 0f, 0f, ro,
            0f, g, 0f, 0f, go,
            0f, 0f, b, 0f, bo,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
}
