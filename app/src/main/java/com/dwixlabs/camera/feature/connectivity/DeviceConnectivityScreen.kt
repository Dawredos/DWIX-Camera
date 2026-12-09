package com.dwixlabs.camera.feature.connectivity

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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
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

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var controllerCode by remember { mutableStateOf("") }
    var customName by remember { mutableStateOf("") }
    var excludedPkgInput by remember { mutableStateOf("") }

    LaunchedEffect(uiState.feedback) {
        val msg = uiState.feedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearFeedback()
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
                ConnectivityCard(title = "Companion Identity & Status") {
                    val binding = uiState.binding
                    val chipColor = when {
                        binding?.isRevoked == true -> StudioCoral
                        binding?.isPaired == true -> StudioEmerald
                        else -> StudioAmber
                    }
                    val chipLabel = when {
                        binding == null -> "Not Signed In"
                        binding.isRevoked -> "Revoked"
                        binding.isPaired -> "Paired (${if (binding.isLocalOnly) "Local" else "Cloud"})"
                        else -> "Signed In (Unpaired)"
                    }
                    StudioStatusChip(label = chipLabel, color = chipColor)
                    Text(
                        text = "Keystore EC Key: ${uiState.keyFingerprint} • Socket: ${uiState.socketState.name} • Protocol v${BuildConfig.PROTOCOL_VERSION}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (binding != null) {
                        Text("Account: ${binding.email}", style = MaterialTheme.typography.bodyMedium)
                        Text("Device ID: ${binding.deviceId}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (uiState.binding == null) {
                item {
                    ConnectivityCard(title = "Sign In to DWIX Account") {
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Operator Email") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password (8+ chars)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = { viewModel.signIn(email, password) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Link Operator Account")
                        }
                    }
                }
            } else {
                item {
                    ConnectivityCard(title = "Pair with DWIX Remote Controller") {
                        uiState.binding?.activePairingCode?.let { code ->
                            Text(
                                text = "Agent Pairing Code: $code",
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace),
                                color = StudioAmber,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = viewModel::generatePairingCode) {
                                Text("Generate Code")
                            }
                            OutlinedButton(onClick = viewModel::signOut) {
                                Text("Sign Out")
                            }
                        }

                        OutlinedTextField(
                            value = controllerCode,
                            onValueChange = { controllerCode = it.uppercase() },
                            label = { Text("Or Enter Controller Code (XXXX-XXXX)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = customName,
                            onValueChange = { customName = it },
                            label = { Text("Custom Device Name (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.claimPairingCode(controllerCode, customName) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Pair Device")
                            }
                            if (uiState.binding?.isPaired == true) {
                                OutlinedButton(
                                    onClick = viewModel::revokeDevice,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                ) {
                                    Text("Revoke")
                                }
                            }
                        }
                    }
                }

                item {
                    ConnectivityCard(title = "Sync Diagnostics (Status, Location & Gallery)") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = viewModel::syncTelemetryNow) {
                                Text("Sync Status")
                            }
                            FilledTonalButton(onClick = viewModel::syncLocationNow) {
                                Text("Sync Location")
                            }
                        }
                        FilledTonalButton(onClick = viewModel::syncAuthorizedGalleryNow) {
                            Text("Sync Authorized Albums")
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
                    ConnectivityCard(title = "Active Remote WebRTC Session") {
                        Text(uiState.activeMediaSession.statusNote, style = MaterialTheme.typography.bodyMedium)
                        if (uiState.activeMediaSession.isActive) {
                            Button(
                                onClick = viewModel::stopActiveWebRtcSession,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            ) {
                                Text("Stop Remote Stream")
                            }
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
                                onClick = { viewModel.setOperatingMode(mode) },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.label, style = MaterialTheme.typography.titleMedium)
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
                        Text("Pause All Synchronization", style = MaterialTheme.typography.titleMedium)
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
                        Text("Wi-Fi Only Media Sync", style = MaterialTheme.typography.titleMedium)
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
                            label = { Text("Package name (e.g., com.bank.app)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalButton(
                            onClick = {
                                viewModel.excludeNotificationPackage(excludedPkgInput)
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
                            Text(excluded.packageName, style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { viewModel.includeNotificationPackage(excluded.packageName) }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Remove exclusion")
                            }
                        }
                    }
                }
            }

            item {
                OutlinedButton(onClick = onOpenPermissions, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Security, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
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
