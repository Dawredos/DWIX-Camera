package com.dwixlabs.camera.feature.connectivity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dwixlabs.camera.core.database.AgentCommandDao
import com.dwixlabs.camera.core.database.AgentCommandEntity
import com.dwixlabs.camera.core.database.ExcludedNotificationAppDao
import com.dwixlabs.camera.core.database.ExcludedNotificationAppEntity
import com.dwixlabs.camera.core.network.AgentSocketState
import com.dwixlabs.camera.core.network.protocol.DeviceStatusSyncDto
import com.dwixlabs.camera.core.network.protocol.LocationUpdateDto
import com.dwixlabs.camera.core.security.AgentKeystoreManager
import com.dwixlabs.camera.core.webrtc.ActiveAgentMediaSession
import com.dwixlabs.camera.core.webrtc.AgentWebRtcManager
import com.dwixlabs.camera.core.work.AgentWorkScheduler
import com.dwixlabs.camera.data.repository.AgentBinding
import com.dwixlabs.camera.data.repository.AgentCompanionRepository
import com.dwixlabs.camera.domain.model.IotCompanionSettings
import com.dwixlabs.camera.domain.model.OperatingMode
import com.dwixlabs.camera.domain.repository.CameraSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DeviceConnectivityUiState(
    val binding: AgentBinding? = null,
    val companionSettings: IotCompanionSettings = IotCompanionSettings(),
    val socketState: AgentSocketState = AgentSocketState.UNCONFIGURED,
    val lastTelemetry: DeviceStatusSyncDto? = null,
    val lastLocation: LocationUpdateDto? = null,
    val activeMediaSession: ActiveAgentMediaSession = ActiveAgentMediaSession(),
    val excludedApps: List<ExcludedNotificationAppEntity> = emptyList(),
    val recentCommands: List<AgentCommandEntity> = emptyList(),
    val keyFingerprint: String = "",
    val feedback: String? = null,
)

@HiltViewModel
class DeviceConnectivityViewModel @Inject constructor(
    private val companionRepository: AgentCompanionRepository,
    private val cameraSettingsRepository: CameraSettingsRepository,
    private val webRtcManager: AgentWebRtcManager,
    private val workScheduler: AgentWorkScheduler,
    private val excludedAppDao: ExcludedNotificationAppDao,
    commandDao: AgentCommandDao,
    keystoreManager: AgentKeystoreManager,
) : ViewModel() {

    private val feedbackFlow = MutableStateFlow<String?>(null)
    private val fingerprint = runCatching { keystoreManager.getPublicKeyFingerprint() }.getOrDefault("UNAVAILABLE")

    val uiState: StateFlow<DeviceConnectivityUiState> = combine(
        companionRepository.bindingFlow,
        cameraSettingsRepository.companionSettings,
        companionRepository.socketState,
        companionRepository.lastTelemetry,
        companionRepository.lastLocation,
        webRtcManager.activeSession,
        excludedAppDao.observeAll(),
        commandDao.observeRecent(),
        feedbackFlow,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        DeviceConnectivityUiState(
            binding = values[0] as AgentBinding?,
            companionSettings = values[1] as IotCompanionSettings,
            socketState = values[2] as AgentSocketState,
            lastTelemetry = values[3] as DeviceStatusSyncDto?,
            lastLocation = values[4] as LocationUpdateDto?,
            activeMediaSession = values[5] as ActiveAgentMediaSession,
            excludedApps = values[6] as List<ExcludedNotificationAppEntity>,
            recentCommands = values[7] as List<AgentCommandEntity>,
            keyFingerprint = fingerprint,
            feedback = values[8] as String?,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DeviceConnectivityUiState(keyFingerprint = fingerprint),
    )

    fun signIn(email: String, password: String) {
        viewModelScope.launch {
            companionRepository.signIn(email, password).fold(
                onSuccess = { feedbackFlow.value = "Operator account linked." },
                onFailure = { feedbackFlow.value = it.message },
            )
        }
    }

    fun signOut() {
        viewModelScope.launch {
            companionRepository.signOut()
            workScheduler.cancelPeriodicSync()
            feedbackFlow.value = "Signed out of IoT companion."
        }
    }

    fun generatePairingCode() {
        viewModelScope.launch {
            companionRepository.generateAgentPairingCode().fold(
                onSuccess = { b -> feedbackFlow.value = "Code ${b.activePairingCode} ready (valid 5 min)." },
                onFailure = { feedbackFlow.value = it.message },
            )
        }
    }

    fun claimPairingCode(code: String, deviceName: String) {
        viewModelScope.launch {
            companionRepository.claimControllerPairingCode(code, deviceName).fold(
                onSuccess = {
                    val settings = uiState.value.companionSettings
                    if (!settings.syncPaused) {
                        workScheduler.schedulePeriodicSync(settings.operatingMode, settings.wifiOnlyMediaSync)
                    }
                    feedbackFlow.value = "Device paired with Controller."
                },
                onFailure = { feedbackFlow.value = it.message },
            )
        }
    }

    fun revokeDevice() {
        viewModelScope.launch {
            companionRepository.revokeLocally()
            webRtcManager.stopSession("DEVICE_REVOKED")
            workScheduler.cancelPeriodicSync()
            feedbackFlow.value = "Device authorization revoked."
        }
    }

    fun setOperatingMode(mode: OperatingMode) {
        viewModelScope.launch {
            cameraSettingsRepository.setOperatingMode(mode)
            val paused = uiState.value.companionSettings.syncPaused
            if (!paused) {
                workScheduler.schedulePeriodicSync(mode, uiState.value.companionSettings.wifiOnlyMediaSync)
            }
        }
    }

    fun setSyncPaused(paused: Boolean) {
        viewModelScope.launch {
            cameraSettingsRepository.setSyncPaused(paused)
            if (paused) {
                workScheduler.cancelPeriodicSync()
            } else {
                val s = uiState.value.companionSettings
                workScheduler.schedulePeriodicSync(s.operatingMode, s.wifiOnlyMediaSync)
            }
        }
    }

    fun setWifiOnlyMediaSync(wifiOnly: Boolean) {
        viewModelScope.launch {
            cameraSettingsRepository.setWifiOnlyMediaSync(wifiOnly)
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

    fun syncAuthorizedGalleryNow() {
        viewModelScope.launch {
            companionRepository.syncAuthorizedGalleryNow().fold(
                onSuccess = { count -> feedbackFlow.value = "Synced $count authorized media item(s)." },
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
