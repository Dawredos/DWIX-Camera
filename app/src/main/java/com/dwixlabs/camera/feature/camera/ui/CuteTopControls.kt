package com.dwixlabs.camera.feature.camera.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.GridOff
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.dp
import com.dwixlabs.camera.core.design.cute.CandyToggleButton
import com.dwixlabs.camera.core.design.cute.GlassChip
import com.dwixlabs.camera.core.design.cute.GlassSurface
import com.dwixlabs.camera.domain.model.CameraAspectRatio
import com.dwixlabs.camera.domain.model.CameraTimer
import com.dwixlabs.camera.domain.model.FlashMode

/**
 * Bar atas: satu pill kaca melayang berisi Flash/Sparkle light, Timer, Rasio, Grid, dan
 * tombol pembuka menu Filters & Effects.
 */
@Composable
fun CuteTopBar(
    flashMode: FlashMode,
    hasFlashUnit: Boolean,
    onFlash: () -> Unit,
    timer: CameraTimer,
    onTimer: () -> Unit,
    aspectRatio: CameraAspectRatio,
    ratioMenuOpen: Boolean,
    onAspectRatio: () -> Unit,
    gridEnabled: Boolean,
    onGrid: () -> Unit,
    lookMenuOpen: Boolean,
    lookActive: Boolean,
    onLookMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = CircleShape,
        tintAlpha = 0.50f,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Flash -> Auto -> On -> "Sparkle light" (torch)
            CandyToggleButton(
                onClick = onFlash,
                active = flashMode != FlashMode.OFF,
                enabled = hasFlashUnit,
                description = "Flash: ${flashMode.label}",
            ) { color ->
                Icon(
                    imageVector = when (flashMode) {
                        FlashMode.OFF -> Icons.Rounded.FlashOff
                        FlashMode.AUTO -> Icons.Rounded.FlashAuto
                        FlashMode.ON -> Icons.Rounded.FlashOn
                        FlashMode.TORCH -> Icons.Rounded.AutoAwesome
                    },
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(22.dp),
                )
            }

            CandyToggleButton(
                onClick = onTimer,
                active = timer.seconds > 0,
                description = "Timer: ${timer.label}",
            ) { color ->
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                if (timer.seconds > 0) {
                    Text(timer.label, style = MaterialTheme.typography.labelMedium, color = color)
                }
            }

            CandyToggleButton(
                onClick = onAspectRatio,
                active = ratioMenuOpen,
                description = "Aspect ratio: ${aspectRatio.label}",
            ) { color ->
                Icon(Icons.Rounded.AspectRatio, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                Text(aspectRatio.label, style = MaterialTheme.typography.labelMedium, color = color)
            }

            CandyToggleButton(
                onClick = onGrid,
                active = gridEnabled,
                description = if (gridEnabled) "Grid on" else "Grid off",
            ) { color ->
                Icon(
                    imageVector = if (gridEnabled) Icons.Rounded.GridOn else Icons.Rounded.GridOff,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(22.dp),
                )
            }

            // Pembuka menu Efek & Filter — selalu candy supaya mudah ditemukan; "aktif" = menu terbuka / ada look.
            CandyToggleButton(
                onClick = onLookMenu,
                active = lookMenuOpen || lookActive,
                description = "Filters and effects",
            ) { color ->
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                Text("Looks", style = MaterialTheme.typography.labelMedium, color = color)
            }
        }
    }
}

/** Popup rasio (1:1, 4:5, 4:3, 9:16) — muncul dengan pantulan ringan dari bawah bar. */
@Composable
fun AspectRatioMenu(
    visible: Boolean,
    selected: CameraAspectRatio,
    onSelect: (CameraAspectRatio) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
            scaleIn(
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                initialScale = 0.85f,
                transformOrigin = TransformOrigin(0.5f, 0f),
            ),
        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
            scaleOut(targetScale = 0.9f, transformOrigin = TransformOrigin(0.5f, 0f)),
    ) {
        GlassSurface(shape = CircleShape, tintAlpha = 0.50f, elevation = 12.dp) {
            Row(
                modifier = Modifier.padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CameraAspectRatio.entries.forEach { ratio ->
                    GlassChip(
                        label = ratio.label,
                        selected = ratio == selected,
                        onClick = { onSelect(ratio) },
                    )
                }
            }
        }
    }
}
