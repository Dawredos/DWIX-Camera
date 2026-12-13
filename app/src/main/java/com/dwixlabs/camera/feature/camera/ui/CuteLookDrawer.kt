package com.dwixlabs.camera.feature.camera.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dwixlabs.camera.core.camera.CuteLookEngine
import com.dwixlabs.camera.core.camera.LookEffectPainter
import com.dwixlabs.camera.core.design.cute.CuteColors
import com.dwixlabs.camera.core.design.cute.GlassChip
import com.dwixlabs.camera.core.design.cute.GlassIconButton
import com.dwixlabs.camera.core.design.cute.GlassSurface
import com.dwixlabs.camera.core.design.cute.ThinGlassSlider
import com.dwixlabs.camera.core.design.cute.bouncyClick
import com.dwixlabs.camera.domain.model.CuteEffect
import com.dwixlabs.camera.domain.model.CuteFilter
import com.dwixlabs.camera.domain.model.FilterAdjustments
import com.dwixlabs.camera.feature.camera.look.CameraLookState
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix

private enum class DrawerTab(val label: String) {
    FILTERS("Filters"),
    EFFECTS("Effects"),
    TUNE("Tune"),
}

/**
 * Drawer kaca bawah: tab Filters / Effects / Tune.
 * Muncul dengan slide + pantulan ringan, thumbnail digambar live memakai engine yang sama dengan hasil foto.
 */
@Composable
fun CuteLookDrawer(
    visible: Boolean,
    lookState: CameraLookState,
    adjustments: FilterAdjustments,
    onAdjustmentsChange: ((FilterAdjustments) -> FilterAdjustments) -> Unit,
    exposureIndex: Int,
    exposureRange: IntRange,
    exposureStepEv: Float,
    onExposureChange: (Int) -> Unit,
    onResetAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically(
            animationSpec = spring<IntOffset>(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
            initialOffsetY = { it },
        ) + fadeIn(tween(160)),
        exit = slideOutVertically(
            animationSpec = tween(220),
            targetOffsetY = { it },
        ) + fadeOut(tween(160)),
    ) {
        var tabIndex by rememberSaveable { mutableIntStateOf(0) }
        val tab = DrawerTab.entries[tabIndex]
        val look = lookState.look
        val anythingActive = !look.isNeutral || !adjustments.isNeutral

        GlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(30.dp),
            tintAlpha = 0.52f,
            elevation = 18.dp,
        ) {
            Column(
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // ---- header: tab + reset + tutup
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        DrawerTab.entries.forEachIndexed { index, t ->
                            GlassChip(
                                label = t.label,
                                selected = index == tabIndex,
                                onClick = { tabIndex = index },
                                showDot = when (t) {
                                    DrawerTab.FILTERS -> look.hasFilter
                                    DrawerTab.EFFECTS -> look.hasEffect
                                    DrawerTab.TUNE -> !adjustments.isNeutral
                                },
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = anythingActive,
                        enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                        exit = scaleOut() + fadeOut(),
                    ) {
                        GlassIconButton(
                            icon = Icons.Rounded.RestartAlt,
                            contentDescription = "Reset filters and effects",
                            onClick = onResetAll,
                            size = 38.dp,
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                    GlassIconButton(
                        icon = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Close menu",
                        onClick = onClose,
                        size = 38.dp,
                    )
                }

                // ---- isi tab
                when (tab) {
                    DrawerTab.FILTERS -> {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                        ) {
                            items(CuteFilter.entries) { filter ->
                                LookThumb(
                                    label = filter.label,
                                    selected = look.filter == filter,
                                    onClick = { lookState.selectFilter(filter) },
                                ) {
                                    ThumbScene(filter = filter, effect = null, modifier = Modifier.fillMaxSize())
                                    if (filter == CuteFilter.ORIGINAL) NoneBadge()
                                }
                            }
                        }
                        IntensityRow(
                            value = look.filterIntensity,
                            enabled = look.filter != CuteFilter.ORIGINAL,
                            onChange = lookState::setFilterIntensity,
                        )
                    }

                    DrawerTab.EFFECTS -> {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                        ) {
                            items(CuteEffect.entries) { effect ->
                                LookThumb(
                                    label = effect.label,
                                    selected = look.effect == effect,
                                    onClick = { lookState.selectEffect(effect) },
                                ) {
                                    ThumbScene(filter = null, effect = effect, modifier = Modifier.fillMaxSize())
                                    if (effect == CuteEffect.NONE) NoneBadge()
                                }
                            }
                        }
                        IntensityRow(
                            value = look.effectIntensity,
                            enabled = look.effect.hasIntensity,
                            onChange = lookState::setEffectIntensity,
                        )
                    }

                    DrawerTab.TUNE -> TunePanel(
                        adjustments = adjustments,
                        onAdjustmentsChange = onAdjustmentsChange,
                        exposureIndex = exposureIndex,
                        exposureRange = exposureRange,
                        exposureStepEv = exposureStepEv,
                        onExposureChange = onExposureChange,
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ thumbnails

@Composable
private fun LookThumb(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val ring by animateColorAsState(
        targetValue = if (selected) CuteColors.HotPink else Color.White.copy(alpha = 0.75f),
        label = "thumbRing",
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.07f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "thumbScale",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) CuteColors.HotPink else CuteColors.Berry,
        label = "thumbText",
    )
    val shape = RoundedCornerShape(20.dp)

    Column(
        modifier = Modifier
            .width(72.dp)
            .bouncyClick(pressedScale = 0.92f, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .border(if (selected) 2.5.dp else 1.dp, ring, shape),
                content = content,
            )
            // indikator aktif
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(20.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, Color.White, CircleShape)
                        .background(CuteColors.HotPink),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(12.dp))
                }
            }
        }
        Text(
            text = label,
            color = textColor,
            fontSize = 10.5.sp,
            lineHeight = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            minLines = 2,
            maxLines = 2,
        )
    }
}

@Composable
private fun BoxScope.NoneBadge() {
    Box(
        modifier = Modifier
            .align(Alignment.Center)
            .size(26.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.85f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Block, contentDescription = null, tint = CuteColors.BerryMuted, modifier = Modifier.size(16.dp))
    }
}

/**
 * Adegan mini (langit, bukit, wajah peach) yang dilewatkan lewat ColorMatrix filter
 * dan overlay efek asli -> thumbnail selalu akurat dengan hasil sebenarnya.
 */
@Composable
private fun ThumbScene(
    filter: CuteFilter?,
    effect: CuteEffect?,
    modifier: Modifier = Modifier,
) {
    val colorFilter = remember(filter) {
        if (filter == null || filter == CuteFilter.ORIGINAL) {
            null
        } else {
            ColorFilter.colorMatrix(ComposeColorMatrix(CuteLookEngine.filterMatrix(filter, 1f).array))
        }
    }
    val painter = remember { LookEffectPainter() }

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFA9D8FF), Color(0xFFFFEFD2))),
            colorFilter = colorFilter,
        )
        // bukit
        drawOval(Color(0xFF8ED08E), topLeft = Offset(-0.3f * w, 0.72f * h), size = Size(1.0f * w, 0.55f * h), colorFilter = colorFilter)
        drawOval(Color(0xFF63B97A), topLeft = Offset(0.3f * w, 0.78f * h), size = Size(1.0f * w, 0.5f * h), colorFilter = colorFilter)
        // wajah
        drawCircle(Color(0xFFFFD9C7), radius = 0.27f * w, center = Offset(0.5f * w, 0.52f * h), colorFilter = colorFilter)
        drawCircle(Color(0xFF5A3A4A), radius = 0.028f * w, center = Offset(0.42f * w, 0.50f * h), colorFilter = colorFilter)
        drawCircle(Color(0xFF5A3A4A), radius = 0.028f * w, center = Offset(0.58f * w, 0.50f * h), colorFilter = colorFilter)
        drawArc(
            color = Color(0xFF5A3A4A),
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(0.43f * w, 0.52f * h),
            size = Size(0.14f * w, 0.10f * h),
            style = Stroke(width = 0.012f * w),
            colorFilter = colorFilter,
        )
        if (effect != null && effect != CuteEffect.NONE) {
            drawIntoCanvas { painter.draw(it.nativeCanvas, size.width, size.height, effect, 0.85f, 0.25f) }
        }
    }
}

// ------------------------------------------------------------------- sliders

@Composable
private fun IntensityRow(
    value: Float,
    enabled: Boolean,
    onChange: (Float) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Intensity",
            style = MaterialTheme.typography.labelMedium,
            color = CuteColors.Berry,
            modifier = Modifier.width(62.dp),
        )
        ThinGlassSlider(
            value = value,
            onValueChange = onChange,
            enabled = enabled,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "${(value * 100f).roundToInt()}%",
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) CuteColors.HotPink else CuteColors.BerryMuted,
            modifier = Modifier.width(38.dp),
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun TunePanel(
    adjustments: FilterAdjustments,
    onAdjustmentsChange: ((FilterAdjustments) -> FilterAdjustments) -> Unit,
    exposureIndex: Int,
    exposureRange: IntRange,
    exposureStepEv: Float,
    onExposureChange: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 168.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (exposureRange.first < exposureRange.last) {
            TuneRow(
                label = "Light (EV)",
                value = exposureIndex.toFloat(),
                range = exposureRange.first.toFloat()..exposureRange.last.toFloat(),
                valueText = String.format(Locale.US, "%+.1f", exposureIndex * exposureStepEv),
            ) { onExposureChange(it.roundToInt()) }
        }
        TuneRow("Brightness", adjustments.brightness, -1f..1f) { v -> onAdjustmentsChange { it.copy(brightness = v) } }
        TuneRow("Contrast", adjustments.contrast, -1f..1f) { v -> onAdjustmentsChange { it.copy(contrast = v) } }
        TuneRow("Saturation", adjustments.saturation, -1f..1f) { v -> onAdjustmentsChange { it.copy(saturation = v) } }
        TuneRow("Warmth", adjustments.temperature, -1f..1f) { v -> onAdjustmentsChange { it.copy(temperature = v) } }
        TuneRow("Sharpness", adjustments.sharpness, 0f..1f) { v -> onAdjustmentsChange { it.copy(sharpness = v) } }
        TuneRow("Vignette", adjustments.vignette, 0f..1f) { v -> onAdjustmentsChange { it.copy(vignette = v) } }
        TuneRow("Highlights", adjustments.highlights, -1f..1f) { v -> onAdjustmentsChange { it.copy(highlights = v) } }
        TuneRow("Shadows", adjustments.shadows, -1f..1f) { v -> onAdjustmentsChange { it.copy(shadows = v) } }
        Spacer(Modifier.size(2.dp))
    }
}

@Composable
private fun TuneRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String = String.format(Locale.US, "%+d", (value * 100f).roundToInt()),
    onChange: (Float) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = CuteColors.Berry,
            modifier = Modifier.width(76.dp),
            maxLines = 1,
        )
        ThinGlassSlider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelMedium,
            color = CuteColors.BerryMuted,
            modifier = Modifier.width(38.dp),
            textAlign = TextAlign.End,
        )
    }
}
