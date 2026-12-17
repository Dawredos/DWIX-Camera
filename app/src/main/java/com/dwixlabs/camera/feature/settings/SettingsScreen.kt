package com.dwixlabs.camera.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import com.dwixlabs.camera.core.design.StudioEmerald
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dwixlabs.camera.BuildConfig
import com.dwixlabs.camera.core.design.StudioAmber
import com.dwixlabs.camera.core.design.StudioStatusChip
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import com.dwixlabs.camera.domain.model.CameraAspectRatio
import com.dwixlabs.camera.domain.model.CameraFilterPreset
import com.dwixlabs.camera.domain.model.CameraLensFacing
import com.dwixlabs.camera.domain.model.CameraTimer
import com.dwixlabs.camera.domain.model.OperatingMode
import com.dwixlabs.camera.domain.model.PhotoResolutionOption
import com.dwixlabs.camera.domain.model.VideoFrameRate
import com.dwixlabs.camera.domain.model.VideoQualityOption
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenPermissions: () -> Unit,
    onOpenDeviceConnectivity: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val cam = uiState.cameraSettings
    val companion = uiState.companionSettings

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "DWIX Camera • Dwix Labs",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item {
            SettingsSectionCard(title = "Camera Settings") {
                Text("Default Camera", style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    CameraLensFacing.entries.forEachIndexed { index, lens ->
                        SegmentedButton(
                            selected = cam.defaultLensFacing == lens,
                            onClick = { viewModel.setDefaultLens(lens) },
                            shape = SegmentedButtonDefaults.itemShape(index, CameraLensFacing.entries.size),
                        ) {
                            Text(lens.label)
                        }
                    }
                }

                Text("Aspect Ratio", style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    CameraAspectRatio.entries.forEachIndexed { index, ratio ->
                        SegmentedButton(
                            selected = cam.aspectRatio == ratio,
                            onClick = { viewModel.setAspectRatio(ratio) },
                            shape = SegmentedButtonDefaults.itemShape(index, CameraAspectRatio.entries.size),
                        ) {
                            Text(ratio.label)
                        }
                    }
                }

                Text("Timer", style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    CameraTimer.entries.forEachIndexed { index, timer ->
                        SegmentedButton(
                            selected = cam.timer == timer,
                            onClick = { viewModel.setTimer(timer) },
                            shape = SegmentedButtonDefaults.itemShape(index, CameraTimer.entries.size),
                        ) {
                            Text(timer.label)
                        }
                    }
                }

                SettingsSwitchRow(
                    title = "Grid Lines",
                    subtitle = "3x3 rule-of-thirds overlay in viewfinder",
                    checked = cam.gridLinesEnabled,
                    onCheckedChange = viewModel::setGridLines,
                )
                SettingsSwitchRow(
                    title = "Shutter Sound",
                    subtitle = "Play shutter feedback when hardware permits",
                    checked = cam.shutterSoundEnabled,
                    onCheckedChange = viewModel::setShutterSound,
                )
                SettingsSwitchRow(
                    title = "Stabilization",
                    subtitle = "Use camera stabilization where hardware supports",
                    checked = cam.stabilizationEnabled,
                    onCheckedChange = viewModel::setStabilization,
                )
                Text(
                    text = "Save location: ${cam.saveLocationLabel}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SettingsSectionCard(title = "Photo, Video Quality & Filters") {
                Text("Photo Resolution", style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    PhotoResolutionOption.entries.forEachIndexed { index, res ->
                        SegmentedButton(
                            selected = cam.photoResolution == res,
                            onClick = { viewModel.setPhotoResolution(res) },
                            shape = SegmentedButtonDefaults.itemShape(index, PhotoResolutionOption.entries.size),
                        ) {
                            Text(res.label, maxLines = 1)
                        }
                    }
                }

                Text("Video Resolution", style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    VideoQualityOption.entries.forEachIndexed { index, quality ->
                        SegmentedButton(
                            selected = cam.videoQuality == quality,
                            onClick = { viewModel.setVideoQuality(quality) },
                            shape = SegmentedButtonDefaults.itemShape(index, VideoQualityOption.entries.size),
                        ) {
                            Text(quality.name)
                        }
                    }
                }

                Text("Video Frame Rate", style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    VideoFrameRate.entries.forEachIndexed { index, fps ->
                        SegmentedButton(
                            selected = cam.videoFrameRate == fps,
                            onClick = { viewModel.setVideoFrameRate(fps) },
                            shape = SegmentedButtonDefaults.itemShape(index, VideoFrameRate.entries.size),
                        ) {
                            Text(fps.label)
                        }
                    }
                }

                Text("Default Filter (${cam.defaultFilter.label})", style = MaterialTheme.typography.labelLarge)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(CameraFilterPreset.entries.size) { idx ->
                        val preset = CameraFilterPreset.entries[idx]
                        androidx.compose.material3.FilterChip(
                            selected = cam.defaultFilter == preset,
                            onClick = { viewModel.setDefaultFilter(preset) },
                            label = { Text(preset.label) },
                        )
                    }
                }
            }
        }

        item {
            SettingsSectionCard(title = "Storage") {
                val summary = uiState.storageSummary
                if (summary != null) {
                    Text(
                        text = "Available: ${formatGb(summary.availableBytes)} of ${formatGb(summary.totalBytes)}",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                } else {
                    Text("Inspecting device storage...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        item {
            NavigationSettingsCard(
                icon = Icons.Outlined.Hub,
                title = "Device Connectivity (IoT Companion)",
                subtitle = "Operating mode: ${companion.operatingMode.label} • Pair with DWIX Remote Controller (Phases 4–8)",
                onClick = onOpenDeviceConnectivity,
            )
        }

        item {
            NavigationSettingsCard(
                icon = Icons.Outlined.Security,
                title = "Permissions & Services",
                subtitle = "Review independent permission & service states",
                onClick = onOpenPermissions,
            )
        }

        item {
            SettingsSectionCard(title = "About DWIX Camera") {
                Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = "Dwix Labs • Shared DWIX Remote Protocol v${BuildConfig.PROTOCOL_VERSION}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceConnectivityScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val companion = uiState.companionSettings

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Device Connectivity") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SettingsSectionCard(title = "DWIX Remote Companion Status") {
                    StudioStatusChip(
                        label = "IoT Companion Active",
                        color = StudioEmerald,
                    )
                    Text(
                        text = "Pairing, status sync, remote camera/microphone, and remote gallery with DWIX Remote Controller using Protocol v${BuildConfig.PROTOCOL_VERSION}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                SettingsSectionCard(title = "Operating Mode") {
                    OperatingMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = companion.operatingMode == mode,
                                onClick = { viewModel.setOperatingMode(mode) },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.label, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = mode.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item {
                val context = LocalContext.current
                SettingsSectionCard(title = "Pemantauan Berkelanjutan (Baby Monitor)") {
                    SettingsSwitchRow(
                        title = "Mode Pemantauan Berkelanjutan",
                        subtitle = "Kamera & mic tetap siaga di background selama Settings ini dibuka untuk menyalakannya, " +
                            "jadi Controller bisa langsung live kapan pun tanpa HP ini perlu dibuka ulang. " +
                            "Selama mode ini aktif, notifikasi permanen \"Pemantauan Berkelanjutan Aktif\" akan selalu " +
                            "tampil di HP ini — tidak bisa disembunyikan, dan hanya bisa dimatikan dari HP ini sendiri " +
                            "(Settings ini atau tombol di notifikasinya), bukan dari Controller.",
                        checked = companion.continuousMonitoringEnabled,
                        onCheckedChange = viewModel::setContinuousMonitoringEnabled,
                    )
                    if (companion.continuousMonitoringEnabled) {
                        val isIgnoringOptimizations = remember {
                            val pm = context.getSystemService(PowerManager::class.java)
                            pm?.isIgnoringBatteryOptimizations(context.packageName) ?: true
                        }
                        if (!isIgnoringOptimizations) {
                            Text(
                                text = "Android bisa mematikan mode ini secara diam-diam saat HP lama tidak disentuh. " +
                                    "Kecualikan aplikasi ini dari optimasi baterai supaya tetap siaga.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            FilledTonalButton(
                                onClick = {
                                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                        Intent(
                                            AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                            Uri.parse("package:${context.packageName}"),
                                        )
                                    } else {
                                        Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                    }
                                    runCatching { context.startActivity(intent) }
                                },
                            ) {
                                Text("Kecualikan dari Optimasi Baterai")
                            }
                            Text(
                                text = "Khusus Samsung: ini TIDAK menonaktifkan \"Sleeping apps\" / \"Put unused apps to sleep\" " +
                                    "miliknya sendiri. Matikan juga itu untuk aplikasi ini lewat Settings > Apps > DWIX Camera > Battery, " +
                                    "atau Device Care > Battery — tidak ada cara mengaturnya dari dalam aplikasi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                SettingsSectionCard(title = "Synchronization & Privacy") {
                    SettingsSwitchRow(
                        title = "Pause All Synchronization",
                        subtitle = "Stops background IoT sync while keeping the camera usable",
                        checked = companion.syncPaused,
                        onCheckedChange = viewModel::setSyncPaused,
                    )
                    SettingsSwitchRow(
                        title = "Wi-Fi Only Media Sync",
                        subtitle = "Restrict authorized remote gallery uploads to Wi-Fi",
                        checked = companion.wifiOnlyMediaSync,
                        onCheckedChange = viewModel::setWifiOnlyMediaSync,
                    )
                }
            }

            item {
                NavigationSettingsCard(
                    icon = Icons.Outlined.Security,
                    title = "Manage Companion Permissions",
                    subtitle = "Inspect Camera, Microphone, Location, Notification Access, and Foreground Service",
                    onClick = onOpenPermissions,
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
private fun NavigationSettingsCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = null, tint = StudioAmber)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun formatGb(bytes: Long): String {
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f GB", gb)
}
