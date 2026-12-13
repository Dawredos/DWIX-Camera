package com.dwixlabs.camera.core.design.cute

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * ---------------------------------------------------------------------------
 * LIQUID GLASS (ringan & aman di semua versi Android)
 *
 * Preview kamera adalah TextureView/Surface yang tidak bisa di-"backdrop blur"
 * oleh Compose tanpa biaya GPU besar (dan tidak ada backdrop-blur resmi di
 * Compose). Jadi efek kaca dibangun dari lapisan murah:
 *   1. bayangan berlapis berwarna pink (ambient lebar + kontak tipis)
 *   2. isi semi-transparan gradasi putih-pink (frosted tint)
 *   3. gloss setengah atas + sheen diagonal (kesan kaca cembung)
 *   4. rim specular tipis (border gradasi putih -> lilac -> putih)
 * Tidak ada RenderEffect/blur per-frame -> aman untuk API 26+ dan hemat baterai.
 * ---------------------------------------------------------------------------
 */
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(28.dp),
    tintAlpha: Float = 0.46f,
    glow: Color = CuteColors.HotPink,
    elevation: Dp = 14.dp,
): Modifier = this
    .shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor = glow.copy(alpha = 0.22f),
        spotColor = glow.copy(alpha = 0.38f),
    )
    .shadow(
        elevation = 3.dp,
        shape = shape,
        clip = false,
        ambientColor = CuteColors.Berry.copy(alpha = 0.10f),
        spotColor = CuteColors.Berry.copy(alpha = 0.16f),
    )
    .clip(shape)
    .background(
        Brush.verticalGradient(
            listOf(
                CuteColors.GlassPink.copy(alpha = (tintAlpha + 0.16f).coerceAtMost(0.95f)),
                Color.White.copy(alpha = (tintAlpha - 0.10f).coerceAtLeast(0.08f)),
            ),
        ),
    )
    .drawWithCache {
        val gloss = Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.50f), Color.Transparent),
            startY = 0f,
            endY = size.height * 0.5f,
        )
        val sheen = Brush.linearGradient(
            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent),
            start = Offset(0f, size.height),
            end = Offset(size.width, 0f),
        )
        onDrawBehind {
            drawRect(gloss, size = Size(size.width, size.height * 0.5f))
            drawRect(sheen)
        }
    }
    .border(1.dp, CuteBrushes.GlassRim, shape)

/** Press state kenyal: mengecil saat ditekan lalu memantul kembali (spring). */
fun Modifier.bouncyClick(
    enabled: Boolean = true,
    pressedScale: Float = 0.90f,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "bouncyPress",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
        )
}

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    tintAlpha: Float = 0.46f,
    elevation: Dp = 14.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier.liquidGlass(shape, tintAlpha, elevation = elevation), content = content)
}

/** Tombol ikon kaca berdiri sendiri (galeri, ganti kamera, tutup drawer). */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    shape: Shape = CircleShape,
    tint: Color = CuteColors.Berry,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .size(size)
            .bouncyClick(enabled = enabled, onClick = onClick)
            .liquidGlass(shape = shape, elevation = 10.dp)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
            modifier = Modifier.size(size * 0.46f),
        )
    }
}

/**
 * Tombol toggle di dalam bar kaca: transparan saat mati, "candy" gradasi saat aktif.
 * Konten menerima warna yang sudah beranimasi (berry -> putih).
 */
@Composable
fun CandyToggleButton(
    onClick: () -> Unit,
    active: Boolean,
    description: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.(contentColor: Color) -> Unit,
) {
    val contentColor by animateColorAsState(
        targetValue = when {
            !enabled -> CuteColors.Berry.copy(alpha = 0.3f)
            active -> Color.White
            else -> CuteColors.Berry
        },
        label = "candyContent",
    )
    Row(
        modifier = modifier
            .heightIn(min = 42.dp)
            .widthIn(min = 42.dp)
            .bouncyClick(enabled = enabled, onClick = onClick)
            .clip(CircleShape)
            .then(if (active) Modifier.background(CuteBrushes.Candy) else Modifier)
            .padding(horizontal = 9.dp)
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content(contentColor)
    }
}

/** Chip pilihan (mode, rasio, tab). */
@Composable
fun GlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDot: Boolean = false,
) {
    val textColor by animateColorAsState(
        targetValue = if (selected) Color.White else CuteColors.Berry,
        label = "chipText",
    )
    Row(
        modifier = modifier
            .bouncyClick(pressedScale = 0.92f, onClick = onClick)
            .clip(CircleShape)
            .background(if (selected) CuteBrushes.Candy else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.38f))))
            .border(1.dp, Color.White.copy(alpha = if (selected) 0.75f else 0.6f), CircleShape)
            .padding(horizontal = 13.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = label,
            color = textColor,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
        if (showDot) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (selected) Color.White else CuteColors.HotPink),
            )
        }
    }
}

/** Tombol utama bergradasi candy (mis. "Grant Camera Access"). */
@Composable
fun CandyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .bouncyClick(pressedScale = 0.95f, onClick = onClick)
            .shadow(10.dp, CircleShape, ambientColor = CuteColors.HotPink.copy(alpha = 0.3f), spotColor = CuteColors.HotPink.copy(alpha = 0.45f))
            .clip(CircleShape)
            .background(CuteBrushes.Candy)
            .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * Slider tipis minimalis (track 4dp, thumb putih berlingkar pink).
 * Dibuat custom agar tidak bergantung pada API Slider M3 yang berubah antar versi.
 */
@Composable
fun ThinGlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    enabled: Boolean = true,
) {
    val density = LocalDensity.current
    val thumbRadiusPx = with(density) { 9.dp.toPx() }
    var widthPx by remember { mutableFloatStateOf(1f) }
    var dragging by remember { mutableStateOf(false) }
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestRange by rememberUpdatedState(valueRange)
    val thumbScale by animateFloatAsState(
        targetValue = if (dragging) 1.3f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "sliderThumb",
    )
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it != 0f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    fun emit(x: Float) {
        val usable = (widthPx - 2f * thumbRadiusPx).coerceAtLeast(1f)
        val f = ((x - thumbRadiusPx) / usable).coerceIn(0f, 1f)
        val r = latestRange
        latestOnChange(r.start + f * (r.endInclusive - r.start))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(valueRange), valueRange)
                if (enabled) {
                    setProgress { target ->
                        latestOnChange(target.coerceIn(latestRange))
                        true
                    }
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { emit(it.x) }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragging = true
                        emit(it.x)
                    },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        emit(change.position.x)
                    },
                )
            },
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .alpha(if (enabled) 1f else 0.4f),
        ) {
            val cy = size.height / 2f
            val track = 4.dp.toPx()
            val startX = thumbRadiusPx
            val endX = size.width - thumbRadiusPx
            val x = startX + (endX - startX) * fraction

            drawLine(
                color = CuteColors.BerryMuted.copy(alpha = 0.24f),
                start = Offset(startX, cy),
                end = Offset(endX, cy),
                strokeWidth = track,
                cap = StrokeCap.Round,
            )
            if (x > startX) {
                drawLine(
                    brush = CuteBrushes.Candy,
                    start = Offset(startX, cy),
                    end = Offset(x, cy),
                    strokeWidth = track,
                    cap = StrokeCap.Round,
                )
            }
            val r = thumbRadiusPx * 0.85f * thumbScale
            drawCircle(CuteColors.HotPink.copy(alpha = 0.22f), radius = r + 3.dp.toPx(), center = Offset(x, cy))
            drawCircle(Color.White, radius = r, center = Offset(x, cy))
            drawCircle(CuteColors.HotPink, radius = r, center = Offset(x, cy), style = Stroke(width = 2.dp.toPx()))
        }
    }
}
