package com.dwixlabs.camera.feature.camera.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.dwixlabs.camera.core.camera.LookEffectPainter
import com.dwixlabs.camera.domain.model.CameraLook
import com.dwixlabs.camera.domain.model.CuteEffect

private val CuteEffect.isAnimated: Boolean
    get() = this == CuteEffect.SPARKLE || this == CuteEffect.HEARTS

/**
 * Overlay efek di atas preview. Memakai [LookEffectPainter] yang sama dengan proses simpan foto.
 * Clock animasi HANYA berjalan untuk Sparkle/Hearts; efek lain digambar statis (nol frame loop).
 */
@Composable
fun LookEffectOverlay(look: CameraLook, modifier: Modifier = Modifier) {
    if (!look.hasEffect) return
    if (look.effect.isAnimated) {
        AnimatedLookEffect(look, modifier)
    } else {
        StaticLookEffect(look, modifier)
    }
}

@Composable
private fun StaticLookEffect(look: CameraLook, modifier: Modifier) {
    val painter = remember { LookEffectPainter() }
    Canvas(modifier) {
        drawIntoCanvas {
            painter.draw(it.nativeCanvas, size.width, size.height, look.effect, look.effectIntensity, 0.25f)
        }
    }
}

@Composable
private fun AnimatedLookEffect(look: CameraLook, modifier: Modifier) {
    val painter = remember { LookEffectPainter() }
    val transition = rememberInfiniteTransition(label = "lookEffect")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart),
        label = "lookEffectPhase",
    )
    Canvas(modifier) {
        // `phase` dibaca di fase draw -> hanya redraw, tanpa recomposition.
        drawIntoCanvas {
            painter.draw(it.nativeCanvas, size.width, size.height, look.effect, look.effectIntensity, phase)
        }
    }
}
