
package com.dwixlabs.camera.feature.connectivity

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dwixlabs.camera.BuildConfig
import com.dwixlabs.camera.core.design.StudioAmber
import com.dwixlabs.camera.core.design.StudioCoral
import com.dwixlabs.camera.core.design.StudioEmerald
import com.dwixlabs.camera.core.design.StudioStatusChip
import com.dwixlabs.camera.domain.model.OperatingMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceConnectivityScreen(
    viewModel: DeviceConnectivityViewModel,
    onBack: () -> Unit,
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current

    val pairing = uiState.pairing
    var deviceName by remember(pairing?.deviceName) {
        mutableStateOf(pairing?.deviceName.orEmpty())
    }
    var relayUrl by remember(pairing?.relayUrl) {
        mutableStateOf(pairing?.relayUrl.orEmpty())
    }
    var excludedPkgInput by remember { mutableStateOf("") }
    var showUnpairDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.feedback) {
        val msg = uiState.feedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearFeedback()
    }

    if (showUnpairDialog) {
        AlertDialog(
            onDismissRequest = { showUnpairDialog = false },
            title = { Text("Unpair from Controller?") },
            text = {
                Text(
                    "The Controller will lose access immediately. " +
                        "You can pair again with a new code."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUnpairDialog = false
                        viewModel.unpair()
                    },
                ) {
                    Text("Unpair")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnpairDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Device Connectivity") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back"
                        )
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
                ConnectivityCard(title = "Controller Link") {
                    val chipColor = when {
                        pairing == null || !pairing.isRelayConfigured -> StudioCoral
                        pairing.isPaired -> StudioEmerald
                        else -> StudioAmber
                    }

                    val chipLabel = when {
                        pairing == null || !pairing.isRelayConfigured ->
                            "Relay not set"

                        pairing.isPaired && uiState.controllerOnline ->
                            "Paired • Controller online"

                        pairing.isPaired ->
                            "Paired • waiting for Controller"

                        pairing.hasActiveCode() ->
                            "Waiting for Controller to enter the code"

                        else -> "Not paired"
                    }

                    StudioStatusChip(
                        label = chipLabel,
                        color = chipColor
                    )

                    Text(
                        text = "Socket: ${uiState.socketState.name} • Protocol v${BuildConfig.PROTOCOL_VERSION} • No account, no key pair",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (pairing != null) {
                        Text(
                            "Device: ${pairing.deviceName}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "Device ID: ${pairing.deviceId}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            item {
                ConnectivityCard(title = "Pair with DWIX Remote Controller") {
                    if (pairing?.isBuiltIn == true) {
                        Text(
                            text = "This build is pre-paired with DWIX Remote Controller. It connects automatically: no code, QR, or login.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        if (pairing?.hasActiveCode() == true) {
                            Text(
                                text = pairing.activeCode.orEmpty(),
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontFamily = FontFamily.Monospace
                                ),
                                color = StudioAmber,
                            )

                            Text(
                                text = "Enter this code in DWIX Remote Controller within 5 minutes. It works once.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            OutlinedButton(
                                onClick = viewModel::cancelPairing
                            ) {
                                Text("Cancel Code")
                            }
                        } else {
                            Text(
                                text = if (pairing?.isPaired == true) {
                                    "Connected automatically on every start. Generate a code to add another Controller."
                                } else {
                                    "Generate a code, then type it into DWIX Remote Controller. No login needed."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = viewModel::generatePairingCode,
                                enabled = pairing?.isRelayConfigured == true,
                            ) {
                                Text(
                                    if (pairing?.isPaired == true) {
                                        "Add Controller"
                                    } else {
                                        "Generate Code"
                                    }
                                )
                            }

                            if (pairing?.isRelayConfigured == true) {
                                FilledTonalButton(
                                    onClick = {
                                        clipboard.setText(
                                            AnnotatedString(viewModel.pairingLink())
                                        )
                                        viewModel.onPairingLinkCopied()
                                    },
                                ) {
                                    Text("Copy Link")
                                }
                            }
                        }

                        if (pairing?.isPaired == true) {
                            OutlinedButton(
                                onClick = { showUnpairDialog = true },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                            ) {
                                Text("Unpair")
                            }
                        }
                    }

                    OutlinedTextField(
                        value = deviceName,
                        onValueChange = { deviceName = it },
                        label = {
                            Text("Device name shown on Controller")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    FilledTonalButton(
                        onClick = { viewModel.renameDevice(deviceName) }
                    ) {
                        Text("Save Name")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                "Stay connected in background",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "Keeps one idle connection so the Controller can reach this phone. Turn off to connect only while the app is open.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Switch(
                            checked = pairing?.keepConnected ?: true,
                            onCheckedChange = viewModel::setKeepConnected,
                        )
                    }

                    if (pairing?.isPaired == true && pairing.keepConnected) {
                        BackgroundReliabilityRow()
                        CompanionAssociationRow()
                    }
                }
            }

            item {
                ConnectivityCard(title = "Advanced: Relay Address") {
                    Text(
                        text = "Your DWIX relay (Cloudflare Worker). Use the same address in DWIX Remote Controller.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = relayUrl,
                        onValueChange = { relayUrl = it },
                        label = { Text("https://your-relay.workers.dev") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    FilledTonalButton(
                        onClick = { viewModel.saveRelayUrl(relayUrl) }
                    ) {
                        Text("Save Relay")
                    }
                }
            }

            if (pairing?.isPaired == true) {
                item {
                    ConnectivityCard(
                        title = "Sync Diagnostics (Status & Location)"
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = viewModel::syncTelemetryNow
                            ) {
                                Text("Sync Status")
                            }

                            FilledTonalButton(
                                onClick = viewModel::syncLocationNow
                            ) {
                                Text("Sync Location")
                            }
                        }

                        uiState.lastTelemetry?.let { t ->
                            Text(
                                text = "Last Telemetry: ${t.batteryPercent}% • ${t.networkType} • Temp ${t.batteryTempCelsius ?: "--"}°C",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }

                        uiState.lastLocation?.let { loc ->
                            Text(
                                text = "Last Location: ${loc.latitude}, ${loc.longitude} (±${loc.accuracyMeters}m)",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }

                item {
                    ConnectivityCard(
                        title = "Active Remote WebRTC Session"
                    ) {
                        Text(
                            uiState.activeMediaSession.statusNote,
                            style = MaterialTheme.typography.bodyMedium
                        )

                        if (uiState.activeMediaSession.isActive) {
                            Button(
                                onClick = viewModel::stopActiveWebRtcSession,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error
                                ),
                            ) {
                                Text("Stop Remote Stream")
                            }
                        }
                    }
                }
            }

            item {
                val context = LocalContext.current

                ConnectivityCard(
                    title = "Pemantauan Berkelanjutan (Baby Monitor)"
                ) {
                    Text(
                        text = "Saat aktif, kamera dan mikrofon tetap siaga di background sehingga Controller dapat meminta live view tanpa harus membuka aplikasi ini terlebih dahulu. Notifikasi permanen akan selalu tampil selama fitur ini aktif.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                "Mode Pemantauan Berkelanjutan",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Kamera dan mikrofon tetap siaga di background. Mode ini hanya dapat dimatikan dari HP ini sendiri melalui Settings atau tombol pada notifikasi, bukan dari Controller.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Switch(
                            checked = uiState.companionSettings.continuousMonitoringEnabled,
                            onCheckedChange = viewModel::setContinuousMonitoringEnabled,
                        )
                    }

                    if (uiState.companionSettings.continuousMonitoringEnabled) {
                        StudioStatusChip(
                            label = "Active — notification visible on this phone",
                            color = StudioAmber
                        )

                        val isIgnoringOptimizations = remember {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                context.getSystemService(PowerManager::class.java)
                                    ?.isIgnoringBatteryOptimizations(context.packageName)
                                    ?: true
                            } else {
                                true
                            }
                        }

                        if (!isIgnoringOptimizations) {
                            Text(
                                text = "Android bisa menghentikan aktivitas background ketika HP lama tidak digunakan. Kecualikan aplikasi ini dari optimasi baterai agar pemantauan lebih dapat diandalkan.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )

                            FilledTonalButton(
                                onClick = {
                                    val intent = Intent(
                                        AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                    runCatching {
                                        context.startActivity(intent)
                                    }
                                },
                            ) {
                                Text("Kecualikan dari Optimasi Baterai")
                            }

                            Text(
                                text = "Khusus Samsung: pengecualian ini tidak otomatis menonaktifkan Sleeping apps atau Put unused apps to sleep. Periksa Settings > Apps > DWIX Camera > Battery atau Device Care > Battery secara manual.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                ConnectivityCard(title = "Operating Mode & Privacy") {
                    OperatingMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = uiState.companionSettings.operatingMode == mode,
                                onClick = {
                                    viewModel.setOperatingMode(mode)
                                },
                            )

                            Column(
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    mode.label,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    mode.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Pause All Synchronization",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Switch(
                            checked = uiState.companionSettings.syncPaused,
                            onCheckedChange = viewModel::setSyncPaused,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Wi-Fi Only Media Sync",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Switch(
                            checked = uiState.companionSettings.wifiOnlyMediaSync,
                            onCheckedChange = viewModel::setWifiOnlyMediaSync,
                        )
                    }
                }
            }

            item {
                ConnectivityCard(title = "Excluded Notification Apps") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = excludedPkgInput,
                            onValueChange = { excludedPkgInput = it },
                            label = {
                                Text("Package name (e.g., com.bank.app)")
                            },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )

                        FilledTonalButton(
                            onClick = {
                                viewModel.excludeNotificationPackage(
                                    excludedPkgInput
                                )
                                excludedPkgInput = ""
                            },
                        ) {
                            Text("Exclude")
                        }
                    }

                    uiState.excludedApps.forEach { excluded ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                excluded.packageName,
                                style = MaterialTheme.typography.bodyMedium
                            )

                            IconButton(
                                onClick = {
                                    viewModel.includeNotificationPackage(
                                        excluded.packageName
                                    )
                                }
                            ) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = "Remove exclusion"
                                )
                            }
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onOpenPermissions,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Outlined.Security,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Text("Review All Permissions & Services")
                }
            }
        }
    }
}

@Composable
private fun ConnectivityCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge
            )
            content()
        }
    }
}
