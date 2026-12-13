package com.dwixlabs.camera.core.camera

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.dwixlabs.camera.domain.model.CuteEffect
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Menggambar efek overlay (sparkle, blush, hearts, polaroid, vignette) ke [Canvas] native.
 *
 * Dipakai di dua tempat dengan kode yang SAMA supaya preview == hasil foto:
 *  - preview live (Compose Canvas -> nativeCanvas), dan thumbnail menu
 *  - bake ke bitmap JPEG saat shutter ([CuteLookEngine.applyEffect])
 *
 * Ringan: semua bentuk (bintang, hati, glow) dibuat sekali dalam koordinat unit lalu
 * di-scale lewat canvas, jadi tidak ada alokasi per-frame.
 */
class LookEffectPainter {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    // --- bentuk unit (radius ~1) ---
    private val star = Path().apply {
        moveTo(0f, -1f)
        quadTo(0f, 0f, 1f, 0f)
        quadTo(0f, 0f, 0f, 1f)
        quadTo(0f, 0f, -1f, 0f)
        quadTo(0f, 0f, 0f, -1f)
        close()
    }
    private val heart = Path().apply {
        moveTo(0f, 0.9f)
        cubicTo(-1.5f, -0.1f, -0.7f, -1.2f, 0f, -0.45f)
        cubicTo(0.7f, -1.2f, 1.5f, -0.1f, 0f, 0.9f)
        close()
    }

    // --- shader unit (center 0,0 radius 1) ---
    private val glowWhite = unitGlow(0xFFFFFFFF.toInt(), floatArrayOf(0f, 1f), intArrayOf(255, 0))
    private val glowBlush = unitGlow(0xFFFF6F91.toInt(), floatArrayOf(0f, 0.55f, 1f), intArrayOf(255, 130, 0))

    // --- cache yang bergantung ukuran ---
    private var vignetteShader: Shader? = null
    private var vignetteW = -1f
    private var vignetteH = -1f
    private val polaroidPath = Path()
    private val inner = RectF()

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        effect: CuteEffect,
        intensity: Float,
        phase: Float,
    ) {
        val i = intensity.coerceIn(0f, 1f)
        when (effect) {
            CuteEffect.NONE -> Unit
            CuteEffect.SPARKLE -> drawSparkles(canvas, width, height, i, phase)
            CuteEffect.BLUSH -> drawBlush(canvas, width, height, i)
            CuteEffect.HEARTS -> drawHearts(canvas, width, height, i, phase)
            CuteEffect.POLAROID -> drawPolaroid(canvas, width, height)
            CuteEffect.SOFT_VIGNETTE -> drawSoftVignette(canvas, width, height, i)
        }
    }

    // ---------------------------------------------------------------- sparkle

    private class Spark(val x: Float, val y: Float, val size: Float, val offset: Float, val rot: Float, val warm: Boolean)

    private val sparks = listOf(
        Spark(0.14f, 0.12f, 0.050f, 0.00f, 0f, true),
        Spark(0.84f, 0.10f, 0.036f, 0.30f, 12f, false),
        Spark(0.90f, 0.31f, 0.060f, 0.55f, 0f, true),
        Spark(0.08f, 0.38f, 0.034f, 0.80f, 8f, false),
        Spark(0.22f, 0.72f, 0.044f, 0.15f, 0f, true),
        Spark(0.87f, 0.64f, 0.032f, 0.65f, 14f, false),
        Spark(0.70f, 0.86f, 0.056f, 0.40f, 0f, true),
        Spark(0.12f, 0.91f, 0.030f, 0.90f, 6f, false),
        Spark(0.50f, 0.06f, 0.026f, 0.70f, 0f, false),
    )

    private fun drawSparkles(canvas: Canvas, w: Float, h: Float, i: Float, phase: Float) {
        val u = min(w, h)
        for (s in sparks) {
            val tw = 0.5f + 0.5f * sin((2.0 * PI * (phase + s.offset)).toFloat())
            val alpha = (0.35f + 0.65f * tw) * (0.35f + 0.65f * i)
            val r = u * s.size * (0.65f + 0.7f * i) * (0.85f + 0.3f * tw)

            canvas.save()
            canvas.translate(s.x * w, s.y * h)
            canvas.scale(r * 2.4f, r * 2.4f)
            fill.shader = glowWhite
            fill.alpha = (alpha * 120f).toInt()
            canvas.drawCircle(0f, 0f, 1f, fill)
            canvas.restore()

            canvas.save()
            canvas.translate(s.x * w, s.y * h)
            canvas.rotate(s.rot)
            canvas.scale(r, r)
            fill.shader = null
            fill.color = if (s.warm) 0xFFFFE27A.toInt() else 0xFFFFFFFF.toInt()
            fill.alpha = (alpha * 255f).toInt()
            canvas.drawPath(star, fill)
            canvas.restore()
        }
        fill.shader = null
    }

    // ----------------------------------------------------------------- blush

    private fun drawBlush(canvas: Canvas, w: Float, h: Float, i: Float) {
        // Posisi pipi statis (cocok untuk selfie kamera depan). Face tracking = pengembangan lanjut.
        val u = min(w, h)
        val rx = w * 0.13f
        val ry = rx * 0.62f
        val cheekX = floatArrayOf(0.30f, 0.70f)
        val cy = h * 0.57f

        for (cx in cheekX) {
            canvas.save()
            canvas.translate(cx * w, cy)
            canvas.scale(rx, ry)
            fill.shader = glowBlush
            fill.alpha = (255f * (0.18f + 0.5f * i)).toInt()
            canvas.drawCircle(0f, 0f, 1f, fill)
            canvas.restore()
        }
        fill.shader = null

        stroke.color = 0xFFFF7FA3.toInt()
        stroke.alpha = (210f * (0.4f + 0.6f * i)).toInt()
        stroke.strokeWidth = u * 0.0045f
        for (cx in cheekX) {
            for (j in -1..1) {
                val x = cx * w + j * rx * 0.28f
                canvas.drawLine(x - rx * 0.07f, cy + ry * 0.22f, x + rx * 0.07f, cy - ry * 0.22f, stroke)
            }
        }
    }

    // ---------------------------------------------------------------- hearts

    private class Heart(val x: Float, val y: Float, val size: Float, val rot: Float, val color: Int, val offset: Float)

    private val hearts = listOf(
        Heart(0.12f, 0.16f, 0.045f, -14f, 0xFFFF4F8B.toInt(), 0.00f),
        Heart(0.86f, 0.12f, 0.032f, 12f, 0xFFFF8FAE.toInt(), 0.25f),
        Heart(0.92f, 0.36f, 0.050f, 18f, 0xFFFFC2D4.toInt(), 0.50f),
        Heart(0.07f, 0.47f, 0.030f, -20f, 0xFFFFFFFF.toInt(), 0.75f),
        Heart(0.16f, 0.79f, 0.050f, 10f, 0xFFFF8FAE.toInt(), 0.10f),
        Heart(0.88f, 0.70f, 0.036f, -12f, 0xFFFF4F8B.toInt(), 0.60f),
        Heart(0.74f, 0.91f, 0.050f, 16f, 0xFFFFC2D4.toInt(), 0.35f),
        Heart(0.40f, 0.94f, 0.028f, -8f, 0xFFFFFFFF.toInt(), 0.85f),
    )

    private fun drawHearts(canvas: Canvas, w: Float, h: Float, i: Float, phase: Float) {
        val u = min(w, h)
        val baseAlpha = (0.45f + 0.55f * i) * 0.92f
        for (ht in hearts) {
            val bob = sin((2.0 * PI * (phase + ht.offset)).toFloat()) * u * 0.012f
            val s = u * ht.size * (0.7f + 0.5f * i)
            canvas.save()
            canvas.translate(ht.x * w, ht.y * h + bob)
            canvas.rotate(ht.rot)
            canvas.scale(s, s)
            fill.shader = null
            fill.color = ht.color
            fill.alpha = (baseAlpha * 255f).toInt()
            canvas.drawPath(heart, fill)
            // kilau kecil
            fill.color = 0xFFFFFFFF.toInt()
            fill.alpha = (baseAlpha * 190f).toInt()
            canvas.drawCircle(-0.42f, -0.28f, 0.13f, fill)
            canvas.restore()
        }
    }

    // --------------------------------------------------------------- polaroid

    private fun drawPolaroid(canvas: Canvas, w: Float, h: Float) {
        val side = w * 0.05f
        val bottom = w * 0.18f
        val radius = w * 0.012f
        inner.set(side, side, w - side, h - bottom)

        polaroidPath.reset()
        polaroidPath.fillType = Path.FillType.EVEN_ODD
        polaroidPath.addRect(0f, 0f, w, h, Path.Direction.CW)
        polaroidPath.addRoundRect(inner, radius, radius, Path.Direction.CCW)

        fill.shader = null
        fill.color = 0xFFFFFAF6.toInt()
        fill.alpha = 255
        canvas.drawPath(polaroidPath, fill)

        stroke.color = 0xFF7A2E55.toInt()
        stroke.alpha = 28
        stroke.strokeWidth = w * 0.003f
        canvas.drawRoundRect(inner, radius, radius, stroke)

        // hati kecil di strip bawah
        canvas.save()
        canvas.translate(w / 2f, h - bottom / 2f)
        canvas.scale(bottom * 0.15f, bottom * 0.15f)
        fill.color = 0xFFFF7FA3.toInt()
        fill.alpha = 255
        canvas.drawPath(heart, fill)
        canvas.restore()
    }

    // ---------------------------------------------------------- soft vignette

    private fun drawSoftVignette(canvas: Canvas, w: Float, h: Float, i: Float) {
        if (vignetteShader == null || vignetteW != w || vignetteH != h) {
            vignetteShader = RadialGradient(
                w / 2f,
                h / 2f,
                hypot(w, h) / 2f,
                intArrayOf(0x00FFB3C8, 0xFFFFB3C8.toInt()),
                floatArrayOf(0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
            vignetteW = w
            vignetteH = h
        }
        fill.shader = vignetteShader
        fill.alpha = (255f * (0.25f + 0.55f * i)).toInt()
        canvas.drawRect(0f, 0f, w, h, fill)
        fill.shader = null
    }

    private fun unitGlow(rgb: Int, stops: FloatArray, alphas: IntArray): RadialGradient {
        val colors = IntArray(alphas.size) { idx ->
            (alphas[idx] shl 24) or (rgb and 0x00FFFFFF)
        }
        return RadialGradient(0f, 0f, 1f, colors, stops, Shader.TileMode.CLAMP)
    }
}
