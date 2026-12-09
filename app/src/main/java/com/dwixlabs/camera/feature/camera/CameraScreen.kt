package com.dwixlabs.camera.feature.camera

import android.Manifest
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.os.Build
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Exposure
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.GridOff
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Highlight
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dwixlabs.camera.core.camera.CameraCapabilityInspector
import com.dwixlabs.camera.core.camera.ImageFilterProcessor
import com.dwixlabs.camera.core.design.StudioAmber
import com.dwixlabs.camera.core.design.StudioCoral
import com.dwixlabs.camera.domain.model.CameraCaptureMode
import com.dwixlabs.camera.domain.model.CameraFilterPreset
import com.dwixlabs.camera.domain.model.CameraLensFacing
import com.dwixlabs.camera.domain.model.FlashMode
import com.dwixlabs.camera.domain.model.PermissionCategory
import com.dwixlabs.camera.domain.model.VideoQualityOption
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.TimeUnit

@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    onOpenGallery: () -> Unit,
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.onPermissionResult(PermissionCategory.CAMERA)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.onPermissionResult(PermissionCategory.MICROPHONE)
    }

    LaunchedEffect(uiState.statusBanner) {
        val msg = uiState.statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.dismissBanner()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (!uiState.hasCameraPermission) {
            CameraPermissionPrompt(
                onRequestCamera = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                onOpenPermissions = onOpenPermissions,
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            CameraXViewfinderContent(
                uiState = uiState,
                viewModel = viewModel,
                onOpenGallery = onOpenGallery,
                onRequestMic = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp),
        )
    }
}

@Composable
private fun CameraXViewfinderContent(
    uiState: CameraUiState,
    viewModel: CameraViewModel,
    onOpenGallery: () -> Unit,
    onRequestMic: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCaptureRef by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }

    val cameraProviderFuture = remember(context) { ProcessCameraProvider.getInstance(context) }

    DisposableEffect(
        lifecycleOwner,
        uiState.activeLens,
        uiState.captureMode,
        uiState.settings.videoQuality,
        previewViewRef,
    ) {
        val previewView = previewViewRef
        var providerRef: ProcessCameraProvider? = null
        if (previewView != null) {
            val executor = ContextCompat.getMainExecutor(context)
            cameraProviderFuture.addListener(
                {
                    scope.launch {
                        runCatching {
                            val provider = cameraProviderFuture.get()
                            providerRef = provider
                            val baseSelector = if (uiState.activeLens == CameraLensFacing.FRONT) {
                                CameraSelector.DEFAULT_FRONT_CAMERA
                            } else {
                                CameraSelector.DEFAULT_BACK_CAMERA
                            }

                            val selector = resolveExtensionSelector(
                                context = context,
                                provider = provider,
                                baseSelector = baseSelector,
                                mode = uiState.captureMode,
                            )

                            val preview = Preview.Builder().build().apply {
                                surfaceProvider = previewView.surfaceProvider
                            }

                            val imageCapture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                .setFlashMode(mapFlashMode(uiState.settings.flashMode))
                                .build()

                            val targetQuality = when (uiState.settings.videoQuality) {
                                VideoQualityOption.SD -> Quality.SD
                                VideoQualityOption.HD -> Quality.HD
                                VideoQualityOption.FHD -> Quality.FHD
                                VideoQualityOption.UHD -> Quality.UHD
                            }
                            val recorder = Recorder.Builder()
                                .setQualitySelector(
                                    QualitySelector.from(targetQuality, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)),
                                )
                                .build()
                            val videoCapture = VideoCapture.withOutput(recorder)

                            provider.unbindAll()
                            val camera = if (uiState.captureMode == CameraCaptureMode.VIDEO) {
                                provider.bindToLifecycle(lifecycleOwner, selector, preview, videoCapture)
                            } else {
                                provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                            }
                            boundCamera = camera
                            imageCaptureRef = imageCapture
                            videoCaptureRef = videoCapture
                            viewModel.onCapabilitiesUpdated(
                                CameraCapabilityInspector.inspect(context, provider, camera.cameraInfo, baseSelector),
                            )
                        }
                    }
                },
                executor,
            )
        }
        onDispose {
            providerRef?.unbindAll()
            boundCamera = null
        }
    }

    LaunchedEffect(boundCamera, uiState.currentZoomRatio) {
        boundCamera?.cameraControl?.setZoomRatio(uiState.currentZoomRatio)
    }

    LaunchedEffect(boundCamera, uiState.exposureIndex) {
        val range = uiState.capabilities.exposureRange
        if (range.first < range.last) {
            boundCamera?.cameraControl?.setExposureCompensationIndex(
                uiState.exposureIndex.coerceIn(range),
            )
        }
    }

    LaunchedEffect(boundCamera, uiState.settings.flashMode, uiState.capabilities.hasFlashUnit) {
        imageCaptureRef?.flashMode = mapFlashMode(uiState.settings.flashMode)
        if (uiState.capabilities.hasFlashUnit) {
            boundCamera?.cameraControl?.enableTorch(uiState.settings.flashMode == FlashMode.TORCH)
        }
    }

    val liveFilterColorMatrix = remember(uiState.selectedFilter, uiState.adjustments) {
        ImageFilterProcessor.buildAndroidColorMatrix(uiState.selectedFilter, uiState.adjustments)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Top minimal control strip
        Surface(
            color = Color.Black.copy(alpha = 0.58f),
            shape = MaterialTheme.shapes.large,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = viewModel::cycleFlashMode,
                    enabled = uiState.capabilities.hasFlashUnit,
                ) {
                    Icon(
                        imageVector = when (uiState.settings.flashMode) {
                            FlashMode.OFF -> Icons.Outlined.FlashOff
                            FlashMode.AUTO -> Icons.Outlined.FlashAuto
                            FlashMode.ON -> Icons.Outlined.FlashOn
                            FlashMode.TORCH -> Icons.Outlined.Highlight
                        },
                        contentDescription = "Flash",
                        tint = if (uiState.settings.flashMode == FlashMode.OFF) Color.White else StudioAmber,
                    )
                }

                IconButton(onClick = viewModel::cycleAspectRatio) {
                    Icon(Icons.Outlined.AspectRatio, contentDescription = "Aspect ratio", tint = Color.White)
                }

                IconButton(onClick = viewModel::cycleTimer) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Timer,
                            contentDescription = "Timer",
                            tint = if (uiState.settings.timer.seconds > 0) StudioAmber else Color.White,
                        )
                        if (uiState.settings.timer.seconds > 0) {
                            Text(uiState.settings.timer.label, style = MaterialTheme.typography.labelSmall, color = StudioAmber)
                        }
                    }
                }

                IconButton(onClick = viewModel::toggleGridLines) {
                    Icon(
                        imageVector = if (uiState.settings.gridLinesEnabled) Icons.Outlined.GridOn else Icons.Outlined.GridOff,
                        contentDescription = "Grid",
                        tint = if (uiState.settings.gridLinesEnabled) StudioAmber else Color.White,
                    )
                }

                IconButton(onClick = viewModel::toggleFiltersPanel) {
                    Icon(
                        Icons.Outlined.AutoFixHigh,
                        contentDescription = "Filters",
                        tint = if (uiState.showFiltersPanel || uiState.selectedFilter != CameraFilterPreset.NATURAL) StudioAmber else Color.White,
                    )
                }

                IconButton(onClick = viewModel::toggleAdjustmentsPanel) {
                    Icon(
                        Icons.Outlined.Tune,
                        contentDescription = "Adjustments",
                        tint = if (uiState.showAdjustmentsPanel || !uiState.adjustments.isNeutral) StudioAmber else Color.White,
                    )
                }

                IconButton(onClick = viewModel::toggleExposurePanel) {
                    Icon(
                        Icons.Outlined.Exposure,
                        contentDescription = "Exposure",
                        tint = if (uiState.showExposurePanel) StudioAmber else Color.White,
                    )
                }
            }
        }

        // Viewfinder
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(uiState.settings.aspectRatio.ratioFloat)
                    .clip(MaterialTheme.shapes.large)
                    .background(Color(0xFF0E0E11)),
            ) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            setOnTouchListener { v, event ->
                                if (event.action == MotionEvent.ACTION_UP) {
                                    val point = meteringPointFactory.createPoint(event.x, event.y)
                                    val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                        .build()
                                    boundCamera?.cameraControl?.startFocusAndMetering(action)
                                    focusTapOffset = Offset(event.x, event.y)
                                    v.performClick()
                                }
                                true
                            }
                            previewViewRef = this
                        }
                    },
                    update = { view ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val isNeutral = uiState.selectedFilter == CameraFilterPreset.NATURAL && uiState.adjustments.isNeutral
                            view.setRenderEffect(
                                if (isNeutral) null else RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(liveFilterColorMatrix)),
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                if (uiState.adjustments.vignette > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = (uiState.adjustments.vignette * 0.35f).coerceIn(0f, 0.45f))),
                    )
                }

                if (uiState.settings.gridLinesEnabled) {
                    RuleOfThirdsGrid(modifier = Modifier.fillMaxSize())
                }

                focusTapOffset?.let { tap ->
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            color = StudioAmber,
                            radius = 34f,
                            center = tap,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f),
                        )
                    }
                }

                if (uiState.countdownSecondsLeft > 0) {
                    Text(
                        text = uiState.countdownSecondsLeft.toString(),
                        style = MaterialTheme.typography.displayLarge,
                        color = StudioAmber,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                if (uiState.isRecordingVideo) {
                    Surface(
                        color = StudioCoral,
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp),
                    ) {
                        Text(
                            text = String.format(
                                Locale.US,
                                "REC %02d:%02d",
                                uiState.recordingSeconds / 60,
                                uiState.recordingSeconds % 60,
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        // Dynamic bottom panels
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (uiState.captureMode == CameraCaptureMode.VIDEO && !uiState.hasMicrophonePermission) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Microphone off (video-only recording)",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = onRequestMic) {
                            Text("Enable Mic")
                        }
                    }
                }
            }

            if (uiState.showFiltersPanel) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(CameraFilterPreset.entries) { filter ->
                        FilterChip(
                            selected = uiState.selectedFilter == filter,
                            onClick = { viewModel.selectFilter(filter) },
                            label = { Text(filter.label) },
                        )
                    }
                }
            }

            if (uiState.showAdjustmentsPanel) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.78f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Image Adjustments", style = MaterialTheme.typography.labelLarge, color = Color.White)
                            TextButton(onClick = viewModel::resetAdjustments) { Text("Reset") }
                        }
                        AdjustmentSlider("Brightness", uiState.adjustments.brightness, -1f..1f) { v ->
                            viewModel.updateAdjustments { it.copy(brightness = v) }
                        }
                        AdjustmentSlider("Contrast", uiState.adjustments.contrast, -1f..1f) { v ->
                            viewModel.updateAdjustments { it.copy(contrast = v) }
                        }
                        AdjustmentSlider("Saturation", uiState.adjustments.saturation, -1f..1f) { v ->
                            viewModel.updateAdjustments { it.copy(saturation = v) }
                        }
                        AdjustmentSlider("Temperature", uiState.adjustments.temperature, -1f..1f) { v ->
                            viewModel.updateAdjustments { it.copy(temperature = v) }
                        }
                        AdjustmentSlider("Sharpness", uiState.adjustments.sharpness, 0f..1f) { v ->
                            viewModel.updateAdjustments { it.copy(sharpness = v) }
                        }
                        AdjustmentSlider("Vignette", uiState.adjustments.vignette, 0f..1f) { v ->
                            viewModel.updateAdjustments { it.copy(vignette = v) }
                        }
                        AdjustmentSlider("Highlights", uiState.adjustments.highlights, -1f..1f) { v ->
                            viewModel.updateAdjustments { it.copy(highlights = v) }
                        }
                        AdjustmentSlider("Shadows", uiState.adjustments.shadows, -1f..1f) { v ->
                            viewModel.updateAdjustments { it.copy(shadows = v) }
                        }
                    }
                }
            }

            if (uiState.showExposurePanel && uiState.capabilities.exposureRange.first < uiState.capabilities.exposureRange.last) {
                val range = uiState.capabilities.exposureRange
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("EV", style = MaterialTheme.typography.labelSmall, color = StudioAmber)
                    Slider(
                        value = uiState.exposureIndex.toFloat(),
                        onValueChange = { viewModel.setExposureIndex(it.toInt()) },
                        valueRange = range.first.toFloat()..range.last.toFloat(),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = String.format(Locale.US, "%+.1f", uiState.exposureIndex * uiState.capabilities.exposureStepEv),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }

            if (uiState.capabilities.maxZoomRatio > uiState.capabilities.minZoomRatio) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1fx", uiState.currentZoomRatio),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                    Slider(
                        value = uiState.currentZoomRatio,
                        onValueChange = viewModel::setZoomRatio,
                        valueRange = uiState.capabilities.minZoomRatio..uiState.capabilities.maxZoomRatio.coerceAtMost(8f),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                items(uiState.availableModes) { mode ->
                    FilterChip(
                        selected = uiState.captureMode == mode,
                        onClick = { viewModel.selectMode(mode) },
                        label = { Text(mode.label) },
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp, horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = onOpenGallery,
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = "Open Gallery")
                    }
                }

                val shutterAccent = if (uiState.captureMode == CameraCaptureMode.VIDEO) StudioCoral else StudioAmber
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .border(3.dp, Color.White, CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(if (uiState.isRecordingVideo) Color.Red else shutterAccent)
                        .clickable {
                            viewModel.onShutterPressed(context, imageCaptureRef, videoCaptureRef)
                        },
                ) {
                    if (uiState.isCapturingPhoto) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = Color.Black,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }

                val canSwitchLens = uiState.capabilities.hasFrontCamera && uiState.capabilities.hasRearCamera
                Surface(
                    onClick = { if (canSwitchLens && !uiState.isRecordingVideo) viewModel.toggleLens() },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Outlined.Cameraswitch,
                            contentDescription = "Switch camera",
                            tint = if (canSwitchLens) Color.White else Color.Gray,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdjustmentSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.weight(0.32f),
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(0.68f),
        )
    }
}

private suspend fun resolveExtensionSelector(
    context: android.content.Context,
    provider: ProcessCameraProvider,
    baseSelector: CameraSelector,
    mode: CameraCaptureMode,
): CameraSelector {
    val extMode = when (mode) {
        CameraCaptureMode.PORTRAIT -> ExtensionMode.BOKEH
        CameraCaptureMode.NIGHT -> ExtensionMode.NIGHT
        else -> return baseSelector
    }
    return runCatching {
        val future = ExtensionsManager.getInstanceAsync(context, provider)
        val manager = kotlinx.coroutines.suspendCancellableCoroutine<ExtensionsManager> { cont ->
            future.addListener(
                { if (cont.isActive) cont.resumeWith(Result.success(future.get())) },
                ContextCompat.getMainExecutor(context),
            )
        }
        if (manager.isExtensionAvailable(baseSelector, extMode)) {
            manager.getExtensionEnabledCameraSelector(baseSelector, extMode)
        } else {
            baseSelector
        }
    }.getOrDefault(baseSelector)
}

private fun mapFlashMode(mode: FlashMode): Int = when (mode) {
    FlashMode.OFF, FlashMode.TORCH -> ImageCapture.FLASH_MODE_OFF
    FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
    FlashMode.ON -> ImageCapture.FLASH_MODE_ON
}

@Composable
private fun RuleOfThirdsGrid(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val lineColor = Color.White.copy(alpha = 0.28f)
        val wThird = size.width / 3f
        val hThird = size.height / 3f
        for (i in 1..2) {
            drawLine(lineColor, Offset(wThird * i, 0f), Offset(wThird * i, size.height), strokeWidth = 1.5f)
            drawLine(lineColor, Offset(0f, hThird * i), Offset(size.width, hThird * i), strokeWidth = 1.5f)
        }
    }
}

@Composable
private fun CameraPermissionPrompt(
    onRequestCamera: () -> Unit,
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.padding(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.CameraAlt,
                contentDescription = null,
                tint = StudioAmber,
                modifier = Modifier.size(40.dp),
            )
            Text("Camera Permission Required", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "DWIX Camera needs Android Camera access to open the live viewfinder. Optional IoT permissions remain disabled unless you explicitly enable them.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(onClick = onRequestCamera, modifier = Modifier.fillMaxWidth()) {
                Text("Grant Camera Access")
            }
            TextButton(onClick = onOpenPermissions) {
                Text("Review All Permissions & Services")
            }
        }
    }
}
