package com.dwixlabs.camera.data.repository

import android.content.Context
import android.content.Intent
import android.os.Build
import com.dwixlabs.camera.BuildConfig
import com.dwixlabs.camera.core.database.AgentCommandDao
import com.dwixlabs.camera.core.database.AgentCommandEntity
import com.dwixlabs.camera.core.datastore.CameraPreferencesDataStore
import com.dwixlabs.camera.core.gallery.RemoteGallerySyncManager
import com.dwixlabs.camera.core.location.LocationSyncManager
import com.dwixlabs.camera.core.monitoring.DeviceTelemetryCollector
import com.dwixlabs.camera.core.network.AgentApiService
import com.dwixlabs.camera.core.network.AgentAuthTokenProvider
import com.dwixlabs.camera.core.network.AgentSocketState
import com.dwixlabs.camera.core.network.AgentWebSocketClient
import com.dwixlabs.camera.core.network.protocol.AgentCommandStatus
import com.dwixlabs.camera.core.network.protocol.AgentCommandType
import com.dwixlabs.camera.core.network.protocol.AgentPairingCodeUtils
import com.dwixlabs.camera.core.network.protocol.CommandErrorDto
import com.dwixlabs.camera.core.network.protocol.CommandRequestEnvelopeDto
import com.dwixlabs.camera.core.network.protocol.CommandResultDto
import com.dwixlabs.camera.core.network.protocol.CommandStatusEnvelopeDto
import com.dwixlabs.camera.core.network.protocol.DeviceRegistrationDto
import com.dwixlabs.camera.core.network.protocol.DeviceStatusSyncDto
import com.dwixlabs.camera.core.network.protocol.LocationUpdateDto
import com.dwixlabs.camera.core.network.protocol.PairingClaimRequestDto
import com.dwixlabs.camera.core.network.protocol.AgentPairingSessionCreateDto
import com.dwixlabs.camera.core.network.protocol.ProtocolConstants
import com.dwixlabs.camera.core.network.protocol.RtcSessionRequestDto
import com.dwixlabs.camera.core.security.AgentKeystoreManager
import com.dwixlabs.camera.core.service.AppForegroundTracker
import com.dwixlabs.camera.core.service.DwixAgentForegroundService
import com.dwixlabs.camera.core.notifications.DwixNotificationListenerService
import com.dwixlabs.camera.core.webrtc.AgentWebRtcManager
import com.dwixlabs.camera.feature.remotesession.MediaProjectionConsentActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class AgentBinding(
    val ownerUid: String,
    val email: String,
    val deviceId: String,
    val deviceCustomName: String,
    val isLocalOnly: Boolean,
    val isPaired: Boolean,
    val isRevoked: Boolean,
    val activePairingCode: String? = null,
    val pairingExpiresAt: Long? = null,
    val sessionExpiresAt: Long,
)

@Singleton
class AgentCompanionRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val keystoreManager: AgentKeystoreManager,
    private val tokenProvider: AgentAuthTokenProvider,
    private val apiService: AgentApiService,
    private val webSocketClient: AgentWebSocketClient,
    private val webRtcManager: AgentWebRtcManager,
    private val telemetryCollector: DeviceTelemetryCollector,
    private val locationSyncManager: LocationSyncManager,
    private val remoteGallerySyncManager: RemoteGallerySyncManager,
    private val preferencesDataStore: CameraPreferencesDataStore,
    private val commandDao: AgentCommandDao,
    private val json: Json,
) {
    private companion object {
        const val SCREEN_CONSENT_CHANNEL = "dwix_agent_screen_consent"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _lastTelemetry = MutableStateFlow<DeviceStatusSyncDto?>(null)
    val lastTelemetry: StateFlow<DeviceStatusSyncDto?> = _lastTelemetry.asStateFlow()

    private val _lastLocation = MutableStateFlow<LocationUpdateDto?>(null)
    val lastLocation: StateFlow<LocationUpdateDto?> = _lastLocation.asStateFlow()

    val socketState: StateFlow<AgentSocketState> = webSocketClient.state

    val bindingFlow: Flow<AgentBinding?> = preferencesDataStore.encryptedBinding.map { encrypted ->
        if (encrypted == null) return@map null
        val raw = keystoreManager.decrypt(encrypted) ?: return@map null
        // Sesi Firebase diperbarui otomatis lewat refresh token, jadi pairing tidak boleh hilang sendiri setelah 24 jam.
        runCatching { json.decodeFromString<AgentBinding>(raw) }.getOrNull()
    }

    init {
        scope.launch {
            webSocketClient.incomingFrames.collect { frame ->
                when (frame.eventType) {
                    "COMMAND_DISPATCH" -> {
                        val env = runCatching {
                            json.decodeFromString<CommandRequestEnvelopeDto>(frame.payloadJson)
                        }.getOrNull() ?: return@collect
                        handleIncomingCommand(env)
                    }
                    "RTC_SESSION_REQUEST" -> {
                        val req = runCatching {
                            json.decodeFromString<RtcSessionRequestDto>(frame.payloadJson)
                        }.getOrNull() ?: return@collect
                        handleIncomingRtcRequest(req)
                    }
                    "DEVICE_REVOKED" -> revokeLocally()
                }
            }
        }
    }

    suspend fun getOrCreateDeviceId(): String {
        val existingEncrypted = preferencesDataStore.encryptedDeviceId.first()
        val decrypted = existingEncrypted?.let { keystoreManager.decrypt(it) }
        if (!decrypted.isNullOrBlank()) return decrypted
        val fresh = UUID.randomUUID().toString()
        preferencesDataStore.saveEncryptedDeviceId(keystoreManager.encrypt(fresh))
        return fresh
    }

    suspend fun getActiveBinding(): AgentBinding? = bindingFlow.first()

    suspend fun signIn(email: String, password: String): Result<AgentBinding> {
        val cleanEmail = email.trim().lowercase()
        if (!cleanEmail.contains('@') || password.length < 8) {
            return Result.failure(IllegalArgumentException("Enter a valid email and 8+ character password."))
        }
        val deviceId = getOrCreateDeviceId()
        val now = System.currentTimeMillis()
        val expiresAt = now + 365L * 24 * 60 * 60 * 1000L

        val (uid, isLocal) = if (tokenProvider.isFirebaseReady) {
            val res = runCatching {
                FirebaseAuth.getInstance().signInWithEmailAndPassword(cleanEmail, password).await()
            }
            val user = res.getOrElse { return Result.failure(it) }.user
                ?: return Result.failure(IllegalStateException("Firebase user missing."))
            user.uid to false
        } else {
            "local_${keystoreManager.sha256Hex(cleanEmail).take(20)}" to true
        }

        val binding = AgentBinding(
            ownerUid = uid,
            email = cleanEmail,
            deviceId = deviceId,
            deviceCustomName = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            isLocalOnly = isLocal,
            isPaired = false,
            isRevoked = false,
            sessionExpiresAt = expiresAt,
        )
        saveBinding(binding)
        return Result.success(binding)
    }

    suspend fun signOut() {
        if (tokenProvider.isFirebaseReady) {
            runCatching { FirebaseAuth.getInstance().signOut() }
        }
        webSocketClient.disconnect()
        preferencesDataStore.saveEncryptedBinding(null)
    }

    private suspend fun fetchFcmToken(): String? {
        if (!tokenProvider.isFirebaseReady) return null
        return runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
    }

    private suspend fun buildProfile(binding: AgentBinding, name: String, now: Long): DeviceRegistrationDto =
        DeviceRegistrationDto(
            deviceId = binding.deviceId,
            ownerUid = binding.ownerUid,
            customName = name,
            manufacturer = Build.MANUFACTURER ?: "Android",
            model = Build.MODEL ?: "Device",
            androidVersion = Build.VERSION.RELEASE ?: "15",
            sdkInt = Build.VERSION.SDK_INT,
            agentAppVersion = BuildConfig.VERSION_NAME,
            fcmToken = fetchFcmToken(),
            capabilities = listOf("STATUS", "NOTIFICATIONS", "LOCATION", "GALLERY_SYNC", "CAMERA", "SCREEN_MIRROR"),
            authorizationState = "AUTHORIZED",
            devicePublicKey = keystoreManager.getOrCreateDevicePublicKeyBase64(),
            pairedAt = now,
            lastSyncAt = now,
        )

    /** Menyambungkan WebSocket ke gateway bila perangkat sudah dipasangkan. Aman dipanggil berulang. */
    suspend fun ensureConnected() {
        val binding = getActiveBinding() ?: return
        if (binding.isLocalOnly || !binding.isPaired || binding.isRevoked) return
        if (!webSocketClient.isGatewayConfigured()) return
        webSocketClient.connect(binding.deviceId)
    }

    /** Alur B: Controller sudah mengonfirmasi kode dari Agent. Gateway mengirim FCM PAIRING_COMPLETED. */
    suspend fun onPairingCompleted(deviceId: String?, pairingId: String?) {
        val binding = getActiveBinding() ?: return
        if (binding.isLocalOnly || binding.isRevoked) return
        val updated = binding.copy(
            deviceId = deviceId?.takeIf { it == binding.deviceId } ?: binding.deviceId,
            isPaired = true,
            activePairingCode = null,
            pairingExpiresAt = null,
        )
        saveBinding(updated)
        webSocketClient.connect(updated.deviceId)
        syncTelemetryNow()
    }

    /** Dipanggil saat user kembali ke app: kalau Controller sudah mengonfirmasi, sambungkan. */
    suspend fun refreshPairingState() {
        val binding = getActiveBinding() ?: return
        if (binding.isLocalOnly || binding.isPaired || binding.isRevoked || !tokenProvider.isFirebaseReady) return
        val doc = runCatching {
            FirebaseFirestore.getInstance()
                .collection("users").document(binding.ownerUid)
                .collection("devices").document(binding.deviceId)
                .get().await()
        }.getOrNull() ?: return
        if (doc.exists() && doc.getString("authorizationState") == "AUTHORIZED") {
            onPairingCompleted(binding.deviceId, null)
        }
    }

    suspend fun generateAgentPairingCode(): Result<AgentBinding> {
        val binding = getActiveBinding() ?: return Result.failure(IllegalStateException("Sign in first."))
        val code = AgentPairingCodeUtils.generateFormattedCode()
        val normalized = AgentPairingCodeUtils.normalize(code)
        val now = System.currentTimeMillis()
        val expiresAt = now + ProtocolConstants.PAIRING_TTL_MILLIS

        if (webSocketClient.isGatewayConfigured() && !binding.isLocalOnly) {
            // Kode hanya berguna kalau gateway benar-benar menyimpannya, jadi kegagalan harus terlihat.
            val response = runCatching {
                apiService.createPairingSession(
                    AgentPairingSessionCreateDto(
                        pairingId = UUID.randomUUID().toString(),
                        pairingCodeHash = keystoreManager.sha256Hex(normalized),
                        deviceProfile = buildProfile(binding, binding.deviceCustomName, now),
                    ),
                )
            }.getOrElse { return Result.failure(it) }
            if (!response.isSuccessful) {
                return Result.failure(IllegalStateException("Gateway menolak pembuatan kode (${response.code()})."))
            }
        }

        val updated = binding.copy(
            activePairingCode = code,
            pairingExpiresAt = expiresAt,
        )
        saveBinding(updated)
        return Result.success(updated)
    }

    suspend fun claimControllerPairingCode(rawCode: String, customName: String): Result<AgentBinding> {
        val binding = getActiveBinding() ?: return Result.failure(IllegalStateException("Sign in first."))
        if (!AgentPairingCodeUtils.isValid(rawCode)) {
            return Result.failure(IllegalArgumentException("Enter an 8-character pairing code (e.g., 9K4M-2P7Q)."))
        }
        val normalized = AgentPairingCodeUtils.normalize(rawCode)
        val finalName = customName.trim().ifBlank { binding.deviceCustomName }
        val now = System.currentTimeMillis()
        val profile = buildProfile(binding, finalName, now)

        var pairedRemote = false
        if (webSocketClient.isGatewayConfigured() && !binding.isLocalOnly) {
            val response = runCatching {
                apiService.claimPairing(
                    PairingClaimRequestDto(
                        pairingCode = normalized,
                        deviceProfile = profile,
                    ),
                )
            }.getOrElse { return Result.failure(it) }
            if (!response.isSuccessful) {
                return Result.failure(IllegalStateException("Pairing claim rejected (${response.code()})."))
            }
            pairedRemote = true
        } else if (!binding.isLocalOnly) {
            runCatching {
                FirebaseFirestore.getInstance()
                    .collection("users").document(binding.ownerUid)
                    .collection("devices").document(binding.deviceId)
                    .set(profile)
                    .await()
                pairedRemote = true
            }
        }

        val updated = binding.copy(
            deviceCustomName = finalName,
            isPaired = pairedRemote || binding.isLocalOnly,
            isRevoked = false,
            activePairingCode = null,
            pairingExpiresAt = null,
        )
        saveBinding(updated)
        if (!updated.isLocalOnly && updated.isPaired) {
            webSocketClient.connect(updated.deviceId)
        }
        return Result.success(updated)
    }

    suspend fun revokeLocally() {
        val current = getActiveBinding() ?: return
        webSocketClient.disconnect()
        if (!current.isLocalOnly && tokenProvider.isFirebaseReady) {
            runCatching {
                FirebaseFirestore.getInstance()
                    .collection("users").document(current.ownerUid)
                    .collection("devices").document(current.deviceId)
                    .update(mapOf("authorizationState" to "REVOKED", "online" to false, "revokedAt" to System.currentTimeMillis()))
            }
        }
        saveBinding(current.copy(isPaired = false, isRevoked = true, activePairingCode = null))
    }

    suspend fun syncTelemetryNow(): Result<DeviceStatusSyncDto> {
        val binding = getActiveBinding() ?: return Result.failure(IllegalStateException("Not signed in."))
        val companion = preferencesDataStore.companionSettings.first()
        if (companion.syncPaused) {
            return Result.failure(IllegalStateException("Synchronization is paused."))
        }
        val serviceStatus = if (binding.isPaired && !binding.isRevoked) "ACTIVE" else "INACTIVE"
        val dto = telemetryCollector.collect(
            deviceId = binding.deviceId,
            monitoringMode = companion.operatingMode,
            online = webSocketClient.state.value == AgentSocketState.CONNECTED,
            agentServiceStatus = serviceStatus,
        )
        _lastTelemetry.value = dto
        webSocketClient.sendFrame("DEVICE_STATUS_UPDATE", json.encodeToString(dto))
        if (!binding.isLocalOnly && tokenProvider.isFirebaseReady) {
            runCatching {
                FirebaseFirestore.getInstance()
                    .collection("users").document(binding.ownerUid)
                    .collection("devices").document(binding.deviceId)
                    .update(
                        mapOf(
                            "online" to dto.online,
                            "batteryPercent" to dto.batteryPercent,
                            "chargingState" to if (dto.isCharging) "CHARGING" else "DISCHARGING",
                            "networkType" to dto.networkType,
                            "wifiConnected" to dto.wifiConnected,
                            "storageTotalBytes" to dto.storageTotalBytes,
                            "storageAvailableBytes" to dto.storageAvailableBytes,
                            "uptimeMillis" to dto.uptimeMillis,
                            "lastSyncAt" to dto.lastSyncAt,
                        ),
                    )
            }
        }
        return Result.success(dto)
    }

    suspend fun syncLocationNow(): Result<LocationUpdateDto> {
        val binding = getActiveBinding() ?: return Result.failure(IllegalStateException("Not signed in."))
        val companion = preferencesDataStore.companionSettings.first()
        if (companion.syncPaused) {
            return Result.failure(IllegalStateException("Synchronization is paused."))
        }
        val fix = locationSyncManager.fetchSingleLocationFix(binding.deviceId).getOrElse {
            return Result.failure(it)
        }
        _lastLocation.value = fix
        webSocketClient.sendFrame("LOCATION_UPDATE", json.encodeToString(fix))
        if (!binding.isLocalOnly && tokenProvider.isFirebaseReady) {
            runCatching {
                FirebaseFirestore.getInstance()
                    .collection("users").document(binding.ownerUid)
                    .collection("devices").document(binding.deviceId)
                    .collection("locations").document(fix.locationId)
                    .set(fix)
            }
        }
        return Result.success(fix)
    }

    suspend fun syncAuthorizedGalleryNow(): Result<Int> {
        val binding = getActiveBinding() ?: return Result.failure(IllegalStateException("Not signed in."))
        return remoteGallerySyncManager.syncAuthorizedAlbums(binding.ownerUid, binding.deviceId)
    }

    suspend fun handleIncomingCommand(envelope: CommandRequestEnvelopeDto) {
        val now = System.currentTimeMillis()
        commandDao.expireStale(now)

        val binding = getActiveBinding()
        if (binding == null || !binding.isPaired || binding.isRevoked ||
            envelope.targetDeviceId != binding.deviceId || envelope.issuedByUid != binding.ownerUid
        ) {
            reportCommandStatus(
                envelope = envelope,
                status = AgentCommandStatus.FAILED,
                error = CommandErrorDto("UNAUTHORIZED", "Device is not paired/authorized for this account.", false),
            )
            return
        }

        if (now >= envelope.expiresAt) {
            reportCommandStatus(envelope, AgentCommandStatus.EXPIRED)
            return
        }

        reportCommandStatus(envelope, AgentCommandStatus.ACCEPTED)
        reportCommandStatus(envelope, AgentCommandStatus.EXECUTING)

        val type = runCatching { AgentCommandType.valueOf(envelope.commandType) }.getOrNull()
        when (type) {
            AgentCommandType.SYNC_STATUS -> {
                syncTelemetryNow().fold(
                    onSuccess = { reportCommandStatus(envelope, AgentCommandStatus.COMPLETED, CommandResultDto("Telemetry synced")) },
                    onFailure = { reportCommandStatus(envelope, AgentCommandStatus.FAILED, error = CommandErrorDto("SYNC_FAILED", it.message ?: "Failed")) },
                )
            }
            AgentCommandType.REQUEST_LOCATION -> {
                syncLocationNow().fold(
                    onSuccess = { loc ->
                        reportCommandStatus(
                            envelope,
                            AgentCommandStatus.COMPLETED,
                            CommandResultDto("Location fix acquired", loc.locationId),
                        )
                    },
                    onFailure = { err ->
                        reportCommandStatus(
                            envelope,
                            AgentCommandStatus.FAILED,
                            error = CommandErrorDto("LOCATION_UNAVAILABLE", err.message ?: "Location failed"),
                        )
                    },
                )
            }
            AgentCommandType.SYNC_NOTIFICATIONS -> {
                val listener = DwixNotificationListenerService.instance
                if (listener == null) {
                    reportCommandStatus(
                        envelope,
                        AgentCommandStatus.FAILED,
                        error = CommandErrorDto("NOTIFICATION_ACCESS_DISABLED", "Notification access is not enabled on this device.", false),
                    )
                } else {
                    val sent = runCatching { listener.syncActiveNotifications() }.getOrDefault(0)
                    reportCommandStatus(envelope, AgentCommandStatus.COMPLETED, CommandResultDto("$sent notifications synced"))
                }
            }
            AgentCommandType.REVOKE_DEVICE -> {
                revokeLocally()
                reportCommandStatus(envelope, AgentCommandStatus.COMPLETED, CommandResultDto("Device authorization revoked"))
            }
            else -> {
                reportCommandStatus(
                    envelope,
                    AgentCommandStatus.FAILED,
                    error = CommandErrorDto("REQUIRES_FOREGROUND_CONSENT", "Command ${envelope.commandType} requires interactive owner session."),
                )
            }
        }
    }

    private suspend fun handleIncomingRtcRequest(request: RtcSessionRequestDto) {
        val binding = getActiveBinding() ?: return
        if (!binding.isPaired || binding.isRevoked || request.deviceId != binding.deviceId) return

        when (request.sessionType) {
            "CAMERA" -> {
                DwixAgentForegroundService.start(context, "CAMERA")
                webRtcManager.startAuthorizedCameraSession(request)
            }
            "SCREEN" -> {
                val intent = Intent(context, MediaProjectionConsentActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    putExtra(MediaProjectionConsentActivity.EXTRA_SESSION_ID, request.sessionId)
                    putExtra(MediaProjectionConsentActivity.EXTRA_DEVICE_ID, request.deviceId)
                }
                if (AppForegroundTracker.isForeground) {
                    context.startActivity(intent)
                } else {
                    // Android 10+ memblokir activity dari background: minta pemilik menekan notifikasi persetujuan.
                    postScreenConsentNotification(intent)
                }
            }
        }
    }

    private fun postScreenConsentNotification(intent: Intent) {
        val mgr = context.getSystemService(android.app.NotificationManager::class.java) ?: return
        mgr.createNotificationChannel(
            android.app.NotificationChannel(
                SCREEN_CONSENT_CHANNEL,
                "Permintaan berbagi layar",
                android.app.NotificationManager.IMPORTANCE_HIGH,
            ),
        )
        val pending = android.app.PendingIntent.getActivity(
            context,
            1001,
            intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = androidx.core.app.NotificationCompat.Builder(context, SCREEN_CONSENT_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Controller meminta berbagi layar")
            .setContentText("Ketuk untuk menyetujui atau menolak.")
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000L)
            .setContentIntent(pending)
            .build()
        runCatching { mgr.notify(1001, notification) }
    }

    private suspend fun reportCommandStatus(
        envelope: CommandRequestEnvelopeDto,
        status: AgentCommandStatus,
        result: CommandResultDto? = null,
        error: CommandErrorDto? = null,
    ) {
        val now = System.currentTimeMillis()
        commandDao.upsert(
            AgentCommandEntity(
                commandId = envelope.commandId,
                deviceId = envelope.targetDeviceId,
                commandType = envelope.commandType,
                status = status.name,
                createdAt = envelope.createdAt,
                updatedAt = now,
                expiresAt = envelope.expiresAt,
                summary = result?.summary,
                errorCode = error?.code,
                errorMessage = error?.message,
            ),
        )
        val statusDto = CommandStatusEnvelopeDto(
            commandId = envelope.commandId,
            deviceId = envelope.targetDeviceId,
            status = status.name,
            updatedAt = now,
            result = result,
            error = error,
        )
        webSocketClient.sendFrame("COMMAND_STATUS_UPDATE", json.encodeToString(statusDto))
        if (webSocketClient.isGatewayConfigured()) {
            runCatching { apiService.acknowledgeCommand(envelope.targetDeviceId, envelope.commandId, statusDto) }
        }
    }

    private suspend fun saveBinding(binding: AgentBinding) {
        val encrypted = keystoreManager.encrypt(json.encodeToString(binding))
        preferencesDataStore.saveEncryptedBinding(encrypted)
    }
}
