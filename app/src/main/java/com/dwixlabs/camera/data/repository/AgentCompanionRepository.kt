package com.dwixlabs.camera.data.repository

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import androidx.core.app.NotificationCompat
import com.dwixlabs.camera.MainActivity
import com.dwixlabs.camera.core.database.AgentCommandDao
import com.dwixlabs.camera.core.database.AgentCommandEntity
import com.dwixlabs.camera.core.database.MediaSyncRecordDao
import com.dwixlabs.camera.core.datastore.CameraPreferencesDataStore
import com.dwixlabs.camera.core.gallery.RemoteGallerySyncManager
import com.dwixlabs.camera.core.location.LocationSyncManager
import com.dwixlabs.camera.core.monitoring.DeviceTelemetryCollector
import com.dwixlabs.camera.core.network.AgentSocketState
import com.dwixlabs.camera.core.network.AgentWebSocketClient
import com.dwixlabs.camera.core.network.RelayHttpClient
import com.dwixlabs.camera.core.network.protocol.AgentCommandStatus
import com.dwixlabs.camera.core.network.protocol.AgentCommandType
import com.dwixlabs.camera.core.network.protocol.AgentPairingCodeUtils
import com.dwixlabs.camera.core.network.protocol.CommandErrorDto
import com.dwixlabs.camera.core.network.protocol.CommandRequestEnvelopeDto
import com.dwixlabs.camera.core.network.protocol.CommandResultDto
import com.dwixlabs.camera.core.network.protocol.CommandStatusEnvelopeDto
import com.dwixlabs.camera.core.network.protocol.DeviceStatusSyncDto
import com.dwixlabs.camera.core.network.protocol.LocationUpdateDto
import com.dwixlabs.camera.core.network.protocol.PeerPresenceDto
import com.dwixlabs.camera.core.network.protocol.ProtocolConstants
import com.dwixlabs.camera.core.network.protocol.RelayProtocol
import com.dwixlabs.camera.core.network.protocol.RtcSessionRequestDto
import com.dwixlabs.camera.core.notifications.DwixNotificationListenerService
import com.dwixlabs.camera.core.pairing.PairingState
import com.dwixlabs.camera.core.pairing.PairingStore
import com.dwixlabs.camera.core.service.AppForegroundTracker
import com.dwixlabs.camera.core.service.DwixAgentForegroundService
import com.dwixlabs.camera.core.service.LinkServiceController
import com.dwixlabs.camera.core.webrtc.AgentWebRtcManager
import com.dwixlabs.camera.feature.remotesession.MediaProjectionConsentActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pusat logika Agent. Pairing tanpa akun:
 *  1. Agent membuat kode 8 karakter dan menitipkan rahasia ruangnya ke relay selama 5 menit.
 *  2. Controller menebus kode itu (sekali pakai) lalu masuk ke ruang yang sama.
 *  3. Setelah itu kedua sisi tersambung otomatis lewat rahasia tersebut; tidak ada login ulang.
 */
@Singleton
class AgentCompanionRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val pairingStore: PairingStore,
    private val relayHttp: RelayHttpClient,
    private val webSocketClient: AgentWebSocketClient,
    private val webRtcManager: AgentWebRtcManager,
    private val telemetryCollector: DeviceTelemetryCollector,
    private val locationSyncManager: LocationSyncManager,
    private val remoteGallerySyncManager: RemoteGallerySyncManager,
    private val preferencesDataStore: CameraPreferencesDataStore,
    private val commandDao: AgentCommandDao,
    private val mediaSyncRecordDao: MediaSyncRecordDao,
    private val json: Json,
) {
    private companion object {
        const val CONSENT_CHANNEL = "dwix_agent_screen_consent"
        const val NOTIFICATION_SCREEN = 1001
        const val NOTIFICATION_CAMERA = 1002
        const val NOTIFICATION_MICROPHONE = 1003
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var codeExpiryJob: Job? = null

    private val _lastTelemetry = MutableStateFlow<DeviceStatusSyncDto?>(null)
    val lastTelemetry: StateFlow<DeviceStatusSyncDto?> = _lastTelemetry.asStateFlow()

    private val _lastLocation = MutableStateFlow<LocationUpdateDto?>(null)
    val lastLocation: StateFlow<LocationUpdateDto?> = _lastLocation.asStateFlow()

    private val _controllerOnline = MutableStateFlow(false)
    val controllerOnline: StateFlow<Boolean> = _controllerOnline.asStateFlow()

    val pairingState: StateFlow<PairingState> = pairingStore.state
    val socketState: StateFlow<AgentSocketState> = webSocketClient.state

    init {
        scope.launch {
            webSocketClient.state.collect { state ->
                if (state != AgentSocketState.CONNECTED) _controllerOnline.value = false
            }
        }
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
                        handleIncomingRtcRequestSafely(req)
                    }
                    "PEER_PRESENCE" -> {
                        val presence = runCatching {
                            json.decodeFromString<PeerPresenceDto>(frame.payloadJson)
                        }.getOrNull() ?: return@collect
                        if (presence.role == "controller") onControllerPresence(presence.online)
                    }
                    "PAIR_CLAIMED" -> markPaired()
                    "UNPAIR" -> unpair(notifyPeer = false)
                }
            }
        }
    }

    // ---------------------------------------------------------------- pairing

    /** Menyambungkan WebSocket bila perangkat sudah dipasangkan (atau sedang menunggu kode ditebus). Aman dipanggil berulang. */
    suspend fun ensureConnected() {
        val state = pairingStore.current
        if (!state.isRelayConfigured) return
        if (!state.isPaired && !state.hasActiveCode()) return
        webSocketClient.setOperatingMode(preferencesDataStore.companionSettings.first().operatingMode)
        webSocketClient.connect()
    }

    /** Membuat kode pairing 5 menit. Boleh dipanggil lagi saat sudah terpasang untuk menambah Controller lain. */
    suspend fun startPairing(): Result<PairingState> {
        val current = pairingStore.current
        if (current.isBuiltIn) {
            return Result.failure(IllegalStateException("Pairing bawaan aktif: tidak perlu kode."))
        }
        if (!current.isRelayConfigured) {
            return Result.failure(IllegalStateException("Isi alamat relay terlebih dahulu (bagian Advanced)."))
        }
        val code = AgentPairingCodeUtils.generateFormattedCode()
        relayHttp.offerPairing(RelayProtocol.codeHash(code), current.secret, current.deviceName)
            .onFailure { return Result.failure(it) }

        mediaSyncRecordDao.clearAll() // Controller baru harus menerima thumbnail dari awal
        val expiresAt = System.currentTimeMillis() + ProtocolConstants.PAIRING_TTL_MILLIS
        val updated = pairingStore.update { it.copy(activeCode = code, codeExpiresAt = expiresAt) }
        webSocketClient.setOperatingMode(preferencesDataStore.companionSettings.first().operatingMode)
        webSocketClient.connect()
        scheduleCodeExpiry(expiresAt)
        return Result.success(updated)
    }

    fun cancelPairing() {
        codeExpiryJob?.cancel()
        val updated = pairingStore.update { it.copy(activeCode = null, codeExpiresAt = 0L) }
        if (!updated.isPaired) webSocketClient.disconnect()
    }

    /** Tautan alternatif untuk Controller. Berisi rahasia permanen, jadi hanya bagikan ke Controller milik sendiri. */
    fun pairingLink(): String {
        val state = pairingStore.current
        return RelayProtocol.pairingLink(state.relayUrl, state.secret, state.deviceName)
    }

    /** Memutus pairing: rahasia lama dibuang sehingga Controller lama tidak bisa masuk lagi. */
    suspend fun unpair(notifyPeer: Boolean = true) {
        if (pairingStore.current.isBuiltIn) return // pairing bawaan tidak bisa diputus dari aplikasi
        codeExpiryJob?.cancel()
        webRtcManager.stopSession("UNPAIRED")
        if (notifyPeer) webSocketClient.sendFrame("UNPAIR", "{}")
        webSocketClient.disconnect()
        pairingStore.resetPairing()
        mediaSyncRecordDao.clearAll()
        _controllerOnline.value = false
        LinkServiceController.sync(context, pairingStore.current)
    }

    fun setRelayUrl(raw: String): Result<Unit> {
        val url = raw.trim().trimEnd('/')
        if (!RelayProtocol.isRelayUrlValid(url)) {
            return Result.failure(IllegalArgumentException("Alamat relay harus diawali https:// (contoh: https://dwix-relay.nama.workers.dev)."))
        }
        val wasConnected = webSocketClient.state.value != AgentSocketState.DISCONNECTED &&
            webSocketClient.state.value != AgentSocketState.UNCONFIGURED
        webSocketClient.disconnect()
        pairingStore.update { it.copy(relayUrl = RelayProtocol.httpBase(url)) }
        if (wasConnected) scope.launch { ensureConnected() }
        return Result.success(Unit)
    }

    fun renameDevice(raw: String) {
        val name = raw.trim()
        if (name.isBlank()) return
        pairingStore.update { it.copy(deviceName = name.take(40)) }
        webSocketClient.sendHello()
    }

    fun setKeepConnected(enabled: Boolean) {
        val updated = pairingStore.update { it.copy(keepConnected = enabled) }
        LinkServiceController.sync(context, updated)
    }

    private fun markPaired() {
        codeExpiryJob?.cancel()
        val updated = pairingStore.update {
            it.copy(isPaired = true, activeCode = null, codeExpiresAt = 0L)
        }
        LinkServiceController.sync(context, updated)
    }

    private suspend fun onControllerPresence(online: Boolean) {
        _controllerOnline.value = online
        if (!online) return
        if (!pairingStore.current.isPaired) markPaired()
        webSocketClient.sendHello() // Controller yang baru masuk perlu tahu perangkat ini
        syncTelemetryNow()
        // Galeri (semua album) otomatis dikirim begitu Controller online; hanya item yang belum terkirim.
        scope.launch { runCatching { syncAuthorizedGalleryNow() } }
    }

    private fun scheduleCodeExpiry(expiresAt: Long) {
        codeExpiryJob?.cancel()
        codeExpiryJob = scope.launch {
            delay((expiresAt - System.currentTimeMillis()).coerceAtLeast(0L))
            val updated = pairingStore.update {
                if (it.codeExpiresAt == expiresAt) it.copy(activeCode = null, codeExpiresAt = 0L) else it
            }
            if (!updated.isPaired && updated.activeCode == null) webSocketClient.disconnect()
        }
    }

    // ------------------------------------------------------------------- sync

    suspend fun syncTelemetryNow(): Result<DeviceStatusSyncDto> {
        val state = pairingStore.current
        if (!state.isPaired) return Result.failure(IllegalStateException("Not paired with a Controller."))
        val companion = preferencesDataStore.companionSettings.first()
        if (companion.syncPaused) {
            return Result.failure(IllegalStateException("Synchronization is paused."))
        }
        val dto = telemetryCollector.collect(
            deviceId = state.deviceId,
            monitoringMode = companion.operatingMode,
            online = webSocketClient.state.value == AgentSocketState.CONNECTED,
            agentServiceStatus = "ACTIVE",
        )
        _lastTelemetry.value = dto
        webSocketClient.sendFrame("DEVICE_STATUS_UPDATE", json.encodeToString(dto))
        return Result.success(dto)
    }

    suspend fun syncLocationNow(): Result<LocationUpdateDto> {
        val state = pairingStore.current
        if (!state.isPaired) return Result.failure(IllegalStateException("Not paired with a Controller."))
        val companion = preferencesDataStore.companionSettings.first()
        if (companion.syncPaused) {
            return Result.failure(IllegalStateException("Synchronization is paused."))
        }
        val fix = locationSyncManager.fetchSingleLocationFix(state.deviceId).getOrElse {
            return Result.failure(it)
        }
        _lastLocation.value = fix
        webSocketClient.sendFrame("LOCATION_UPDATE", json.encodeToString(fix))
        return Result.success(fix)
    }

    /** Thumbnail hanya dikirim bila Controller sedang online; kalau tidak, frame akan hilang percuma. */
    suspend fun syncAuthorizedGalleryNow(force: Boolean = false): Result<Int> {
        val state = pairingStore.current
        if (!state.isPaired) return Result.failure(IllegalStateException("Not paired with a Controller."))
        if (!_controllerOnline.value) return Result.failure(IllegalStateException("Controller is offline."))
        return remoteGallerySyncManager.syncAuthorizedAlbums(state.deviceId, force)
    }

    // --------------------------------------------------------------- commands

    suspend fun handleIncomingCommand(envelope: CommandRequestEnvelopeDto) {
        val now = System.currentTimeMillis()
        commandDao.expireStale(now)

        val state = pairingStore.current
        // Hanya pemegang rahasia ruang yang bisa mengirim frame, jadi cukup pastikan perintah ini untuk perangkat ini.
        if (!state.isPaired || (envelope.targetDeviceId.isNotBlank() && envelope.targetDeviceId != state.deviceId)) {
            reportCommandStatus(
                envelope = envelope,
                status = AgentCommandStatus.FAILED,
                error = CommandErrorDto("UNAUTHORIZED", "Device is not paired or the command targets another device.", false),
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
            AgentCommandType.SYNC_GALLERY -> {
                syncAuthorizedGalleryNow(force = true).fold(
                    onSuccess = { count -> reportCommandStatus(envelope, AgentCommandStatus.COMPLETED, CommandResultDto("$count media synced")) },
                    onFailure = { err -> reportCommandStatus(envelope, AgentCommandStatus.FAILED, error = CommandErrorDto("GALLERY_SYNC_FAILED", err.message ?: "Failed")) },
                )
            }
            AgentCommandType.REVOKE_DEVICE -> {
                reportCommandStatus(envelope, AgentCommandStatus.COMPLETED, CommandResultDto("Device authorization revoked"))
                unpair(notifyPeer = false)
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

    /**
     * Error apa pun saat memulai sesi kamera/mic TIDAK boleh menjatuhkan aplikasi (force close).
     * Tanpa try/catch ini, exception di dalam collect{} naik ke thread handler dan aplikasi mati.
     */
    private suspend fun handleIncomingRtcRequestSafely(request: RtcSessionRequestDto) {
        try {
            handleIncomingRtcRequest(request)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            runCatching { webRtcManager.rejectRequest(request, "AGENT_ERROR_${e.javaClass.simpleName}") }
            runCatching { webRtcManager.stopSession("START_FAILED") }
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private suspend fun handleIncomingRtcRequest(request: RtcSessionRequestDto) {
        val state = pairingStore.current
        if (!state.isPaired || (request.deviceId.isNotBlank() && request.deviceId != state.deviceId)) return

        when (request.sessionType) {
            "CAMERA" -> {
                // Android 12+ melarang MEMULAI service kamera dari latar belakang — kecuali foreground service
                // tipe kamera/mic SUDAH berjalan (mode "Pemantauan Berkelanjutan" di Settings). Kalau mode itu
                // aktif, servicenya sudah hidup sejak dinyalakan manual oleh owner, jadi tidak perlu buka app lagi.
                val standbyActive = preferencesDataStore.companionSettings.first().continuousMonitoringEnabled
                if (!AppForegroundTracker.isForeground && !standbyActive) {
                    webRtcManager.rejectRequest(request, "OPEN_APP_REQUIRED")
                    postOwnerNotification(
                        id = NOTIFICATION_CAMERA,
                        title = "Controller ingin melihat kamera",
                        text = "Buka DWIX Camera lalu minta ulang dari Controller, atau aktifkan Pemantauan Berkelanjutan di Settings.",
                        intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                    return
                }
                // Android 14+: service bertipe kamera MELEMPARKAN SecurityException bila izin kamera belum diberikan.
                if (!hasPermission(Manifest.permission.CAMERA)) {
                    webRtcManager.rejectRequest(request, "CAMERA_PERMISSION_DENIED")
                    return
                }
                DwixAgentForegroundService.start(context, "CAMERA")
                if (!DwixAgentForegroundService.awaitRunning()) {
                    webRtcManager.rejectRequest(request, "FOREGROUND_SERVICE_NOT_STARTED")
                    return
                }
                webRtcManager.startAuthorizedCameraSession(request)
            }
            "MICROPHONE" -> {
                // Sama seperti kamera: dibolehkan tanpa membuka app kalau foreground service standby sudah berjalan.
                val standbyActive = preferencesDataStore.companionSettings.first().continuousMonitoringEnabled
                if (!AppForegroundTracker.isForeground && !standbyActive) {
                    webRtcManager.rejectRequest(request, "OPEN_APP_REQUIRED")
                    postOwnerNotification(
                        id = NOTIFICATION_MICROPHONE,
                        title = "Controller ingin mendengar audio live",
                        text = "Buka DWIX Camera lalu minta ulang dari Controller, atau aktifkan Pemantauan Berkelanjutan di Settings.",
                        intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                    return
                }
                if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
                    webRtcManager.rejectRequest(request, "MICROPHONE_PERMISSION_DENIED")
                    return
                }
                DwixAgentForegroundService.start(context, "MICROPHONE")
                if (!DwixAgentForegroundService.awaitRunning()) {
                    webRtcManager.rejectRequest(request, "FOREGROUND_SERVICE_NOT_STARTED")
                    return
                }
                webRtcManager.startAuthorizedMicrophoneSession(request)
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
                    postOwnerNotification(
                        id = NOTIFICATION_SCREEN,
                        title = "Controller meminta berbagi layar",
                        text = "Ketuk untuk menyetujui atau menolak.",
                        intent = intent,
                    )
                }
            }
        }
    }

    private fun postOwnerNotification(id: Int, title: String, text: String, intent: Intent) {
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        mgr.createNotificationChannel(
            NotificationChannel(CONSENT_CHANNEL, "Permintaan dari Controller", NotificationManager.IMPORTANCE_HIGH),
        )
        val pending = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CONSENT_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000L)
            .setContentIntent(pending)
            .build()
        runCatching { mgr.notify(id, notification) }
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
            deviceId = pairingStore.current.deviceId,
            status = status.name,
            updatedAt = now,
            result = result,
            error = error,
        )
        webSocketClient.sendFrame("COMMAND_STATUS_UPDATE", json.encodeToString(statusDto))
    }
}
