package com.dwixlabs.camera.feature.camera.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dwixlabs.camera.core.design.cute.CuteBrushes
import com.dwixlabs.camera.core.design.cute.CuteColors
import com.dwixlabs.camera.core.design.cute.GlassChip
import com.dwixlabs.camera.core.design.cute.GlassIconButton
import com.dwixlabs.camera.core.design.cute.GlassSurface
import com.dwixlabs.camera.core.design.cute.ThinGlassSlider
import com.dwixlabs.camera.domain.model.CameraCaptureMode
import java.util.Locale

@Composable
fun CuteModeSelector(
    modes: List<CameraCaptureMode>,
    selected: CameraCaptureMode,
    enabled: Boolean,
    onSelect: (CameraCaptureMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassSurface(modifier = modifier, shape = CircleShape, tintAlpha = 0.36f, elevation = 8.dp) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 5.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            modes.forEach { mode ->
                GlassChip(
                    label = mode.label,
                    selected = mode == selected,
                    onClick = { if (enabled) onSelect(mode) },
                )
            }
        }
    }
}

/**
 * Shutter: cincin kaca + inti candy dengan hati kecil & kilau kuning.
 * Saat merekam video inti berubah jadi kotak membulat (morph via spring).
 */
@Composable
fun CuteShutterButton(
    isVideoMode: Boolean,
    isRecording: Boolean,
    isBusy: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "shutterScale",
    )
    val innerCorner by animateDpAsState(
        targetValue = if (isRecording) 16.dp else 34.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "shutterCorner",
    )
    val innerSize by animateDpAsState(
        targetValue = if (isRecording) 40.dp else 68.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "shutterSize",
    )
    val innerBrush = if (isVideoMode) CuteBrushes.Dreamy else CuteBrushes.Candy

    Box(
        modifier = modifier
            .size(90.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                contentDescription = when {
                    isRecording -> "Stop recording"
                    isVideoMode -> "Start recording"
                    else -> "Take photo"
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // cincin kaca
        GlassSurface(
            modifier = Modifier.size(90.dp),
            shape = CircleShape,
            tintAlpha = 0.55f,
            elevation = 16.dp,
        ) {}

        // inti candy
        Box(
            modifier = Modifier
                .size(innerSize)
                .clip(RoundedCornerShape(innerCorner))
                .background(innerBrush),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isBusy -> CircularProgressIndicator(
                    strokeWidth = 2.5.dp,
                    color = Color.White,
                    modifier = Modifier.size(28.dp),
                )
                isRecording -> Unit
                else -> Icon(
                    imageVector = if (isVideoMode) Icons.Rounded.Videocam else Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.95f),
                    modifier = Modifier.size(28.dp),
                )
            }
        }

        // kilau kecil di pojok kanan atas
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = CuteColors.SparkleYellow,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-1).dp, y = 3.dp)
                .size(20.dp),
        )
    }
}

@Composable
fun CuteGalleryButton(
    hasNewCapture: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        GlassIconButton(
            icon = Icons.Rounded.PhotoLibrary,
            contentDescription = "Open gallery",
            onClick = onClick,
            size = 56.dp,
            shape = RoundedCornerShape(20.dp),
        )
        if (hasNewCapture) {
            // hati kecil = ada foto baru
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = null,
                tint = CuteColors.HotPink,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp)
                    .size(18.dp),
            )
        }
    }
}

@Composable
fun CuteFlipButton(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassIconButton(
        icon = Icons.Rounded.Cameraswitch,
        contentDescription = "Switch camera",
        onClick = onClick,
        modifier = modifier,
        size = 56.dp,
        enabled = enabled,
    )
}

/** Pill zoom kaca di dasar viewfinder. */
@Composable
fun CuteZoomPill(
    zoom: Float,
    range: ClosedFloatingPointRange<Float>,
    onZoomChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassSurface(modifier = modifier, shape = CircleShape, tintAlpha = 0.50f, elevation = 10.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = String.format(Locale.US, "%.1fx", zoom),
                style = MaterialTheme.typography.labelLarge,
                color = CuteColors.Berry,
            )
            ThinGlassSlider(
                value = zoom,
                onValueChange = onZoomChange,
                valueRange = range,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
