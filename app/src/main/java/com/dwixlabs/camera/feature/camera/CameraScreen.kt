package com.dwixlabs.camera.feature.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dwixlabs.camera.R
import com.dwixlabs.camera.core.camera.CameraCapabilityInspector
import com.dwixlabs.camera.core.camera.CuteLookEngine
import com.dwixlabs.camera.core.camera.ImageFilterProcessor
import com.dwixlabs.camera.core.design.cute.CandyButton
import com.dwixlabs.camera.core.design.cute.CuteBrushes
import com.dwixlabs.camera.core.design.cute.CuteCameraTheme
import com.dwixlabs.camera.core.design.cute.CuteColors
import com.dwixlabs.camera.core.design.cute.GlassSurface
import com.dwixlabs.camera.core.design.cute.bouncyClick
import com.dwixlabs.camera.domain.model.CameraCaptureMode
import com.dwixlabs.camera.domain.model.CameraFilterPreset
import com.dwixlabs.camera.domain.model.CameraLensFacing
import com.dwixlabs.camera.domain.model.FlashMode
import com.dwixlabs.camera.domain.model.PermissionCategory
import com.dwixlabs.camera.domain.model.VideoQualityOption
import com.dwixlabs.camera.feature.camera.look.rememberCameraLookState
import com.dwixlabs.camera.feature.camera.ui.AspectRatioMenu
import com.dwixlabs.camera.feature.camera.ui.CuteFlipButton
import com.dwixlabs.camera.feature.camera.ui.CuteGalleryButton
import com.dwixlabs.camera.feature.camera.ui.CuteLookDrawer
import com.dwixlabs.camera.feature.camera.ui.CuteModeSelector
import com.dwixlabs.camera.feature.camera.ui.CuteShutterButton
import com.dwixlabs.camera.feature.camera.ui.CuteTopBar
import com.dwixlabs.camera.feature.camera.ui.CuteZoomPill
import com.dwixlabs.camera.feature.camera.ui.LookEffectOverlay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Layar kamera bertema "Soft Candy" + liquid glass.
 *
 * Logika CameraX (bind use case, zoom, exposure, flash, capture) TIDAK diubah dari versi sebelumnya;
 * yang diganti hanya lapisan UI + penambahan filter/efek "cute" (lihat feature/camera/ui & look).
 */
@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    onOpenGallery: () -> Unit,
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CuteCameraTheme {
        LightStatusBarIconsEffect()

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
                .background(CuteBrushes.Screen),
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
                    .padding(bottom = 120.dp, start = 24.dp, end = 24.dp),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = CircleShape,
                    containerColor = CuteColors.Berry,
                    contentColor = Color.White,
                    actionColor = CuteColors.SparkleYellow,
                )
            }
        }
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

    // ---- state UI "cute" (filter + efek aktif, bertahan saat rotasi)
    val lookState = rememberCameraLookState()
    val look = lookState.look
    var ratioMenuOpen by remember { mutableStateOf(false) }
    val drawerOpen = uiState.showFiltersPanel

    // cincin fokus hilang sendiri
    LaunchedEffect(focusTapOffset) {
        if (focusTapOffset != null) {
            delay(1_100L)
            focusTapOffset = null
        }
    }

    // Matrix preview = preset lama + adjustments + cute filter (sama persis dengan yang di-bake ke JPEG)
    val liveFilterColorMatrix = remember(
        uiState.selectedFilter,
        uiState.adjustments,
        look.filter,
        look.filterIntensity,
    ) {
        ImageFilterProcessor.buildAndroidColorMatrix(
            preset = uiState.selectedFilter,
            adjustments = uiState.adjustments,
            extraColorMatrix = CuteLookEngine.colorMatrixOrNull(look),
        )
    }
    val previewIsNeutral = uiState.selectedFilter == CameraFilterPreset.NATURAL &&
        uiState.adjustments.isNeutral && !look.hasFilter

    val frameShape = RoundedCornerShape(32.dp)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp)
            .padding(top = 8.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ===== Bar atas (floating glass pill)
        CuteTopBar(
            flashMode = uiState.settings.flashMode,
            hasFlashUnit = uiState.capabilities.hasFlashUnit,
            onFlash = viewModel::cycleFlashMode,
            timer = uiState.settings.timer,
            onTimer = viewModel::cycleTimer,
            aspectRatio = uiState.settings.aspectRatio,
            ratioMenuOpen = ratioMenuOpen,
            onAspectRatio = { ratioMenuOpen = !ratioMenuOpen },
            gridEnabled = uiState.settings.gridLinesEnabled,
            onGrid = viewModel::toggleGridLines,
            lookMenuOpen = drawerOpen,
            lookActive = !look.isNeutral || !uiState.adjustments.isNeutral,
            onLookMenu = {
                ratioMenuOpen = false
                viewModel.toggleFiltersPanel()
            },
        )

        // ===== Viewfinder membulat
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(uiState.settings.aspectRatio.ratioFloat)
                    .shadow(
                        elevation = 20.dp,
                        shape = frameShape,
                        ambientColor = CuteColors.HotPink.copy(alpha = 0.25f),
                        spotColor = CuteColors.HotPink.copy(alpha = 0.35f),
                    )
                    .clip(frameShape)
                    .background(CuteColors.BlushMid)
                    .border(2.dp, CuteBrushes.GlassRim, frameShape),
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
                                    ratioMenuOpen = false
                                    v.performClick()
                                }
                                true
                            }
                            previewViewRef = this
                        }
                    },
                    update = { view ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            view.setRenderEffect(
                                if (previewIsNeutral) null else RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(liveFilterColorMatrix)),
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // efek overlay (sparkle / blush / hearts / polaroid / soft vignette)
                LookEffectOverlay(look = look, modifier = Modifier.fillMaxSize())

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

                focusTapOffset?.let { tap -> FocusRing(center = tap, modifier = Modifier.fillMaxSize()) }

                CountdownBubble(
                    seconds = uiState.countdownSecondsLeft,
                    modifier = Modifier.align(Alignment.Center),
                )

                if (uiState.isRecordingVideo) {
                    RecordingPill(
                        seconds = uiState.recordingSeconds,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 14.dp),
                    )
                }

                // chip indikator filter/efek aktif
                ActiveLookChip(
                    visible = !look.isNeutral && !drawerOpen && !ratioMenuOpen,
                    summary = look.summary,
                    onClick = viewModel::toggleFiltersPanel,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                )

                // popup rasio
                AspectRatioMenu(
                    visible = ratioMenuOpen,
                    selected = uiState.settings.aspectRatio,
                    onSelect = {
                        viewModel.setAspectRatio(it)
                        ratioMenuOpen = false
                    },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp),
                )

                // zoom
                val zoomMax = uiState.capabilities.maxZoomRatio.coerceAtMost(8f)
                if (zoomMax > uiState.capabilities.minZoomRatio && !drawerOpen) {
                    CuteZoomPill(
                        zoom = uiState.currentZoomRatio,
                        range = uiState.capabilities.minZoomRatio..zoomMax,
                        onZoomChange = viewModel::setZoomRatio,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 24.dp, vertical = 14.dp)
                            .widthIn(max = 320.dp),
                    )
                }

                // drawer Efek & Filter (liquid glass)
                CuteLookDrawer(
                    visible = drawerOpen,
                    lookState = lookState,
                    adjustments = uiState.adjustments,
                    onAdjustmentsChange = viewModel::updateAdjustments,
                    exposureIndex = uiState.exposureIndex,
                    exposureRange = uiState.capabilities.exposureRange,
                    exposureStepEv = uiState.capabilities.exposureStepEv,
                    onExposureChange = viewModel::setExposureIndex,
                    onResetAll = {
                        lookState.reset()
                        viewModel.resetAdjustments()
                    },
                    onClose = viewModel::toggleFiltersPanel,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(10.dp),
                )
            }
        }

        // ===== Kontrol bawah
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (uiState.captureMode == CameraCaptureMode.VIDEO && !uiState.hasMicrophonePermission) {
                MicOffChip(onRequestMic = onRequestMic)
            }

            CuteModeSelector(
                modes = uiState.availableModes,
                selected = uiState.captureMode,
                enabled = !uiState.isRecordingVideo,
                onSelect = viewModel::selectMode,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CuteGalleryButton(
                    hasNewCapture = uiState.lastCapturedUri != null,
                    onClick = onOpenGallery,
                )

                CuteShutterButton(
                    isVideoMode = uiState.captureMode == CameraCaptureMode.VIDEO,
                    isRecording = uiState.isRecordingVideo,
                    isBusy = uiState.isCapturingPhoto,
                    onClick = {
                        viewModel.onShutterPressed(
                            context = context,
                            imageCapture = imageCaptureRef,
                            videoCapture = videoCaptureRef,
                            lookProvider = { lookState.look },
                        )
                    },
                )

                val canSwitchLens = uiState.capabilities.hasFrontCamera && uiState.capabilities.hasRearCamera
                CuteFlipButton(
                    enabled = canSwitchLens && !uiState.isRecordingVideo,
                    onClick = viewModel::toggleLens,
                )
            }
        }
    }
}

// ------------------------------------------------------------------ overlay kecil

@Composable
private fun ActiveLookChip(
    visible: Boolean,
    summary: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
        exit = scaleOut() + fadeOut(),
    ) {
        GlassSurface(
            modifier = Modifier.bouncyClick(onClick = onClick),
            shape = CircleShape,
            tintAlpha = 0.52f,
            elevation = 8.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CuteColors.HotPink, modifier = Modifier.size(14.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelMedium,
                    color = CuteColors.Berry,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun MicOffChip(onRequestMic: () -> Unit) {
    GlassSurface(shape = CircleShape, tintAlpha = 0.46f, elevation = 8.dp) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.MicOff, contentDescription = null, tint = CuteColors.BerryMuted, modifier = Modifier.size(16.dp))
            Text("Video without sound", style = MaterialTheme.typography.bodyMedium, color = CuteColors.Berry)
            TextButton(onClick = onRequestMic) {
                Text("Enable mic", color = CuteColors.HotPink, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun CountdownBubble(seconds: Int, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = seconds > 0,
        modifier = modifier,
        enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
        exit = scaleOut() + fadeOut(),
    ) {
        GlassSurface(modifier = Modifier.size(116.dp), shape = CircleShape, tintAlpha = 0.5f, elevation = 18.dp) {
            AnimatedContent(
                targetState = seconds,
                transitionSpec = {
                    (scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy), initialScale = 0.5f) + fadeIn()) togetherWith
                        (scaleOut(targetScale = 1.4f) + fadeOut())
                },
                modifier = Modifier.align(Alignment.Center),
                label = "countdown",
            ) { value ->
                Text(
                    text = value.toString(),
                    fontSize = 58.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = CuteColors.HotPink,
                )
            }
        }
    }
}

@Composable
private fun RecordingPill(seconds: Long, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(CuteBrushes.Candy)
            .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
        Text(
            text = String.format(Locale.US, "REC %02d:%02d", seconds / 60, seconds % 60),
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
        )
    }
}

/** Cincin fokus pink yang "pop" dengan pantulan lalu hilang. */
@Composable
private fun FocusRing(center: Offset, modifier: Modifier = Modifier) {
    val scale = remember(center) { Animatable(1.55f) }
    LaunchedEffect(center) {
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
    }
    Canvas(modifier) {
        val s = scale.value
        drawCircle(Color.White.copy(alpha = 0.9f), radius = 38f * s, center = center, style = Stroke(width = 6f))
        drawCircle(CuteColors.HotPink, radius = 38f * s, center = center, style = Stroke(width = 3f))
        drawCircle(CuteColors.HotPink, radius = 5f, center = center)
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
        val lineColor = Color.White.copy(alpha = 0.45f)
        val wThird = size.width / 3f
        val hThird = size.height / 3f
        for (i in 1..2) {
            drawLine(lineColor, Offset(wThird * i, 0f), Offset(wThird * i, size.height), strokeWidth = 1.5f)
            drawLine(lineColor, Offset(0f, hThird * i), Offset(size.width, hThird * i), strokeWidth = 1.5f)
        }
        // titik temu berwarna pink = kesan "stiker" lucu
        for (i in 1..2) for (j in 1..2) {
            drawCircle(CuteColors.HotPink.copy(alpha = 0.75f), radius = 4.5f, center = Offset(wThird * i, hThird * j))
        }
    }
}

/** Ikon status bar jadi gelap selama layar kamera (latar pastel), dikembalikan saat keluar. */
@Composable
private fun LightStatusBarIconsEffect() {
    val view = LocalView.current
    if (view.isInEditMode) return
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previous = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = true
        onDispose {
            if (previous != null) controller?.isAppearanceLightStatusBars = previous
        }
    }
}

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Composable
private fun CameraPermissionPrompt(
    onRequestCamera: () -> Unit,
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassSurface(
        modifier = modifier.padding(24.dp),
        shape = RoundedCornerShape(32.dp),
        tintAlpha = 0.6f,
        elevation = 20.dp,
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.dwix_logo),
                contentDescription = "Camera",
                modifier = Modifier.size(92.dp),
            )
            Text("Camera permission needed", style = MaterialTheme.typography.titleLarge, color = CuteColors.Berry)
            Text(
                text = "Camera needs Android Camera access to open the live viewfinder. Optional IoT permissions remain disabled unless you explicitly enable them.",
                style = MaterialTheme.typography.bodyMedium,
                color = CuteColors.BerryMuted,
            )
            CandyButton(text = "Grant camera access", onClick = onRequestCamera, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = onOpenPermissions) {
                Text("Review all permissions & services", color = CuteColors.HotPink)
            }
        }
    }
}
