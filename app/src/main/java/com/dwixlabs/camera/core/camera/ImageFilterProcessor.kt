package com.dwixlabs.camera.core.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.dwixlabs.camera.domain.model.CameraFilterPreset
import com.dwixlabs.camera.domain.model.FilterAdjustments
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix

/**
 * Shared real-time preview and capture post-processing engine.
 * Guarantees that filters and adjustments visible in the viewfinder are actually baked into saved JPEGs.
 */
object ImageFilterProcessor {

    fun buildComposeColorMatrix(
        preset: CameraFilterPreset,
        adjustments: FilterAdjustments,
    ): ComposeColorMatrix {
        val matrix = buildAndroidColorMatrix(preset, adjustments)
        return ComposeColorMatrix(matrix.array)
    }

    fun buildAndroidColorMatrix(
        preset: CameraFilterPreset,
        adjustments: FilterAdjustments,
        extraColorMatrix: ColorMatrix? = null,
    ): ColorMatrix {
        val result = ColorMatrix()

        // 1. Preset tonal look
        when (preset) {
            CameraFilterPreset.NATURAL -> Unit
            CameraFilterPreset.WARM -> {
                result.postConcat(temperatureMatrix(0.28f))
                result.postConcat(saturationMatrix(1.08f))
            }
            CameraFilterPreset.COOL -> {
                result.postConcat(temperatureMatrix(-0.28f))
                result.postConcat(saturationMatrix(1.04f))
            }
            CameraFilterPreset.VINTAGE -> {
                result.postConcat(saturationMatrix(0.68f))
                result.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.08f, 0.08f, 0.02f, 0f, 8f,
                            0.04f, 1.00f, 0.04f, 0f, 4f,
                            0.02f, 0.06f, 0.84f, 0f, -6f,
                            0f, 0f, 0f, 1f, 0f,
                        ),
                    ),
                )
            }
            CameraFilterPreset.BLACK_AND_WHITE -> {
                result.postConcat(saturationMatrix(0f))
                result.postConcat(contrastMatrix(1.14f))
            }
            CameraFilterPreset.CINEMATIC -> {
                result.postConcat(contrastMatrix(1.16f))
                result.postConcat(saturationMatrix(0.88f))
                result.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.04f, 0f, 0f, 0f, 4f,
                            0f, 1.02f, 0f, 0f, 0f,
                            0f, 0f, 1.08f, 0f, -4f,
                            0f, 0f, 0f, 1f, 0f,
                        ),
                    ),
                )
            }
            CameraFilterPreset.RETRO -> {
                result.postConcat(saturationMatrix(0.75f))
                result.postConcat(temperatureMatrix(0.18f))
                result.postConcat(contrastMatrix(0.92f))
            }
            CameraFilterPreset.SOFT -> {
                result.postConcat(contrastMatrix(0.88f))
                result.postConcat(brightnessMatrix(12f))
                result.postConcat(saturationMatrix(0.92f))
            }
            CameraFilterPreset.VIVID -> {
                result.postConcat(saturationMatrix(1.38f))
                result.postConcat(contrastMatrix(1.10f))
            }
            CameraFilterPreset.PORTRAIT_TONE -> {
                result.postConcat(temperatureMatrix(0.12f))
                result.postConcat(contrastMatrix(0.96f))
                result.postConcat(brightnessMatrix(8f))
            }
        }

        // 2. Fine-tune adjustments
        if (adjustments.saturation != 0f) {
            result.postConcat(saturationMatrix((1f + adjustments.saturation).coerceIn(0f, 2f)))
        }
        if (adjustments.contrast != 0f) {
            result.postConcat(contrastMatrix((1f + adjustments.contrast * 0.6f).coerceIn(0.4f, 1.8f)))
        }
        if (adjustments.brightness != 0f || adjustments.highlights != 0f || adjustments.shadows != 0f) {
            val offset = (adjustments.brightness * 65f) + (adjustments.shadows * 22f) + (adjustments.highlights * 18f)
            result.postConcat(brightnessMatrix(offset))
        }
        if (adjustments.temperature != 0f) {
            result.postConcat(temperatureMatrix(adjustments.temperature * 0.45f))
        }

        // 3. Cute filter (CuteLookEngine), digabung ke matrix yang sama -> tanpa pass tambahan
        extraColorMatrix?.let { result.postConcat(it) }

        return result
    }

    fun applyToBitmap(
        source: Bitmap,
        preset: CameraFilterPreset,
        adjustments: FilterAdjustments,
        extraColorMatrix: ColorMatrix? = null,
    ): Bitmap {
        if (preset == CameraFilterPreset.NATURAL && adjustments.isNeutral && extraColorMatrix == null) {
            return source
        }
        val output = Bitmap.createBitmap(
            source.width,
            source.height,
            source.config ?: Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(buildAndroidColorMatrix(preset, adjustments, extraColorMatrix))
        }
        canvas.drawBitmap(source, 0f, 0f, paint)

        val vignetteAmount = adjustments.vignette.coerceIn(0f, 1f)
        if (vignetteAmount > 0.01f) {
            val cx = output.width / 2f
            val cy = output.height / 2f
            val radius = maxOf(cx, cy) * 1.25f
            val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx,
                    cy,
                    radius,
                    intArrayOf(0x00000000, android.graphics.Color.argb((vignetteAmount * 195).toInt(), 0, 0, 0)),
                    floatArrayOf(0.45f, 1.0f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, output.width.toFloat(), output.height.toFloat(), vignettePaint)
        }

        return if (adjustments.sharpness > 0.05f) {
            applyFastUnsharp(output, adjustments.sharpness.coerceIn(0f, 1f))
        } else {
            output
        }
    }

    private fun applyFastUnsharp(bitmap: Bitmap, amount: Float): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 3 || h < 3) return bitmap
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = pixels.copyOf()
        val strength = amount * 0.7f
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = pixels[idx]
                val n = pixels[idx - w]
                val s = pixels[idx + w]
                val l = pixels[idx - 1]
                val r = pixels[idx + 1]

                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF

                val avgR = (((n shr 16) and 0xFF) + ((s shr 16) and 0xFF) + ((l shr 16) and 0xFF) + ((r shr 16) and 0xFF)) shr 2
                val avgG = (((n shr 8) and 0xFF) + ((s shr 8) and 0xFF) + ((l shr 8) and 0xFF) + ((r shr 8) and 0xFF)) shr 2
                val avgB = ((n and 0xFF) + (s and 0xFF) + (l and 0xFF) + (r and 0xFF)) shr 2

                val nr = (cr + ((cr - avgR) * strength)).toInt().coerceIn(0, 255)
                val ng = (cg + ((cg - avgG) * strength)).toInt().coerceIn(0, 255)
                val nb = (cb + ((cb - avgB) * strength)).toInt().coerceIn(0, 255)

                out[idx] = (c and -0x1000000) or (nr shl 16) or (ng shl 8) or nb
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun saturationMatrix(sat: Float): ColorMatrix = ColorMatrix().apply { setSaturation(sat) }

    private fun contrastMatrix(contrast: Float): ColorMatrix {
        val translate = (-0.5f * contrast + 0.5f) * 255f
        return ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
    }

    private fun brightnessMatrix(offset: Float): ColorMatrix = ColorMatrix(
        floatArrayOf(
            1f, 0f, 0f, 0f, offset,
            0f, 1f, 0f, 0f, offset,
            0f, 0f, 1f, 0f, offset,
            0f, 0f, 0f, 1f, 0f,
        ),
    )

    private fun temperatureMatrix(temp: Float): ColorMatrix {
        val rGain = (1f + temp * 0.25f).coerceIn(0.6f, 1.4f)
        val bGain = (1f - temp * 0.25f).coerceIn(0.6f, 1.4f)
        return ColorMatrix(
            floatArrayOf(
                rGain, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, bGain, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
    }
}
