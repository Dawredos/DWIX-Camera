package com.dwixlabs.camera.feature.connectivity

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dwixlabs.camera.core.database.AgentCommandDao
import com.dwixlabs.camera.core.database.AgentCommandEntity
import com.dwixlabs.camera.core.database.ExcludedNotificationAppDao
import com.dwixlabs.camera.core.database.ExcludedNotificationAppEntity
import com.dwixlabs.camera.core.network.AgentSocketState
import com.dwixlabs.camera.core.network.protocol.DeviceStatusSyncDto
import com.dwixlabs.camera.core.network.protocol.LocationUpdateDto
import com.dwixlabs.camera.core.pairing.PairingState
import com.dwixlabs.camera.core.service.DwixAgentForegroundService
import com.dwixlabs.camera.core.webrtc.ActiveAgentMediaSession
import com.dwixlabs.camera.core.webrtc.AgentWebRtcManager
import com.dwixlabs.camera.data.repository.AgentCompanionRepository
import com.dwixlabs.camera.domain.model.IotCompanionSettings
import com.dwixlabs.camera.domain.model.OperatingMode
import com.dwixlabs.camera.domain.repository.CameraSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DeviceConnectivityUiState(
    val pairing: PairingState? = null,
    val companionSettings: IotCompanionSettings = IotCompanionSettings(),
    val socketState: AgentSocketState = AgentSocketState.UNCONFIGURED,
    val controllerOnline: Boolean = false,
    val lastTelemetry: DeviceStatusSyncDto? = null,
    val lastLocation: LocationUpdateDto? = null,
    val activeMediaSession: ActiveAgentMediaSession = ActiveAgentMediaSession(),
    val excludedApps: List<ExcludedNotificationAppEntity> = emptyList(),
    val recentCommands: List<AgentCommandEntity> = emptyList(),
    val feedback: String? = null,
)

@HiltViewModel
class DeviceConnectivityViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val companionRepository: AgentCompanionRepository,
    private val cameraSettingsRepository: CameraSettingsRepository,
    private val webRtcManager: AgentWebRtcManager,
    private val excludedAppDao: ExcludedNotificationAppDao,
    commandDao: AgentCommandDao,
) : ViewModel() {

    private val feedbackFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<DeviceConnectivityUiState> = combine(
        companionRepository.pairingState,
        cameraSettingsRepository.companionSettings,
        companionRepository.socketState,
        companionRepository.controllerOnline,
        companionRepository.lastTelemetry,
        companionRepository.lastLocation,
        webRtcManager.activeSession,
        excludedAppDao.observeAll(),
        commandDao.observeRecent(),
        feedbackFlow,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        DeviceConnectivityUiState(
            pairing = values[0] as PairingState,
            companionSettings = values[1] as IotCompanionSettings,
            socketState = values[2] as AgentSocketState,
            controllerOnline = values[3] as Boolean,
            lastTelemetry = values[4] as DeviceStatusSyncDto?,
            lastLocation = values[5] as LocationUpdateDto?,
            activeMediaSession = values[6] as ActiveAgentMediaSession,
            excludedApps = values[7] as List<ExcludedNotificationAppEntity>,
            recentCommands = values[8] as List<AgentCommandEntity>,
            feedback = values[9] as String?,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DeviceConnectivityUiState(),
    )

    fun generatePairingCode() {
        viewModelScope.launch {
            companionRepository.startPairing().fold(
                onSuccess = { s -> feedbackFlow.value = "Code ${s.activeCode} ready (valid 5 min)." },
                onFailure = { feedbackFlow.value = it.message },
            )
        }
    }

    fun cancelPairing() {
        companionRepository.cancelPairing()
    }

    fun pairingLink(): String = companionRepository.pairingLink()

    fun onPairingLinkCopied() {
        feedbackFlow.value = "Pairing link copied. Treat it like a password."
    }

    fun unpair() {
        viewModelScope.launch {
            companionRepository.unpair()
            feedbackFlow.value = "Unpaired. The old Controller can no longer connect."
        }
    }

    fun saveRelayUrl(url: String) {
        companionRepository.setRelayUrl(url).fold(
            onSuccess = { feedbackFlow.value = "Relay address saved." },
            onFailure = { feedbackFlow.value = it.message },
        )
    }

    fun renameDevice(name: String) {
        companionRepository.renameDevice(name)
        feedbackFlow.value = "Device name updated."
    }

    fun setKeepConnected(enabled: Boolean) {
        companionRepository.setKeepConnected(enabled)
    }

    fun setOperatingMode(mode: OperatingMode) {
        viewModelScope.launch { cameraSettingsRepository.setOperatingMode(mode) }
    }

    /**
     * Harus dipanggil dari UI yang sedang foreground. Android melarang menyalakan foreground
     * service tipe kamera/mikrofon dari background, jadi service standby dinyalakan di sini.
     */
    fun setContinuousMonitoringEnabled(enabled: Boolean) {
        viewModelScope.launch {
            cameraSettingsRepository.setContinuousMonitoringEnabled(enabled)
            if (enabled) {
                DwixAgentForegroundService.start(context, "STANDBY")
            } else {
                DwixAgentForegroundService.stop(context)
            }
        }
    }

    fun setSyncPaused(paused: Boolean) {
        viewModelScope.launch { cameraSettingsRepository.setSyncPaused(paused) }
    }

    fun setWifiOnlyMediaSync(wifiOnly: Boolean) {
        viewModelScope.launch {
            cameraSettingsRepository.setWifiOnlyMediaSync(wifiOnly)
        }
    }

    fun setContinuousMonitoringEnabled(enabled: Boolean) {
        viewModelScope.launch {
            cameraSettingsRepository.setContinuousMonitoringEnabled(enabled)
            feedbackFlow.value = if (enabled) {
                "Continuous monitoring is ON. A permanent notification will stay visible on this phone while it's active."
            } else {
                "Continuous monitoring turned off."
            }
        }
    }

    fun syncTelemetryNow() {
        viewModelScope.launch {
            companionRepository.syncTelemetryNow().fold(
                onSuccess = { feedbackFlow.value = "Telemetry synced (Battery ${it.batteryPercent}%)." },
                onFailure = { feedbackFlow.value = it.message },
            )
        }
    }

    fun syncLocationNow() {
        viewModelScope.launch {
            companionRepository.syncLocationNow().fold(
                onSuccess = { feedbackFlow.value = "Location fix synced (${it.latitude}, ${it.longitude})." },
                onFailure = { feedbackFlow.value = it.message },
            )
        }
    }

    fun excludeNotificationPackage(packageName: String) {
        val clean = packageName.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            excludedAppDao.exclude(ExcludedNotificationAppEntity(clean, clean))
            feedbackFlow.value = "Excluded $clean from notification sync."
        }
    }

    fun includeNotificationPackage(packageName: String) {
        viewModelScope.launch {
            excludedAppDao.include(packageName)
        }
    }

    fun stopActiveWebRtcSession() {
        webRtcManager.stopSession("OWNER_STOPPED")
        feedbackFlow.value = "Remote media session stopped."
    }

    fun clearFeedback() {
        feedbackFlow.value = null
    }
}
