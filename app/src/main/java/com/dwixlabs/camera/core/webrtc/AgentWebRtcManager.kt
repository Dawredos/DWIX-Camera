package com.dwixlabs.camera.core.webrtc

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjection
import androidx.core.content.ContextCompat
import com.dwixlabs.camera.BuildConfig
import com.dwixlabs.camera.core.network.AgentWebSocketClient
import com.dwixlabs.camera.core.network.RelayHttpClient
import com.dwixlabs.camera.core.network.protocol.RtcIceCandidateDto
import com.dwixlabs.camera.core.network.protocol.RtcQualityUpdateDto
import com.dwixlabs.camera.core.network.protocol.RtcSdpDto
import com.dwixlabs.camera.core.network.protocol.RtcSessionDecisionDto
import com.dwixlabs.camera.core.network.protocol.RtcSessionEndDto
import com.dwixlabs.camera.core.network.protocol.RtcSessionRequestDto
import com.dwixlabs.camera.core.service.DwixAgentForegroundService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton

data class ActiveAgentMediaSession(
    val isActive: Boolean = false,
    val sessionId: String? = null,
    val deviceId: String? = null,
    val sessionType: String? = null, // CAMERA | SCREEN
    val cameraLens: String = "REAR",
    val statusNote: String = "No active remote media session",
)

@Singleton
class AgentWebRtcManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val webSocketClient: AgentWebSocketClient,
    private val relayHttp: RelayHttpClient,
    private val json: Json,
    private val preferencesDataStore: com.dwixlabs.camera.core.datastore.CameraPreferencesDataStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Dicache (bukan suspend) karena stopSession() dipanggil dari callback non-suspend (ICE state, dsb).
    @Volatile private var continuousMonitoringEnabled: Boolean = false

    private val _activeSession = MutableStateFlow(ActiveAgentMediaSession())
    val activeSession: StateFlow<ActiveAgentMediaSession> = _activeSession.asStateFlow()

    private var eglBase: EglBase? = null
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var videoCapturer: VideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null

    // Callback PeerConnection lama (mis. CLOSED akibat close()) diabaikan lewat nomor generasi.
    @Volatile private var generation = 0
    // close()/dispose()/stopCapture() tidak boleh jalan di thread callback WebRTC atau thread kamera (crash native / deadlock).
    private val teardownExecutor = Executors.newSingleThreadExecutor()

    init {
        scope.launch {
            webSocketClient.incomingFrames.collect { frame ->
                runCatching { handleSignalingFrame(frame) }
            }
        }
        scope.launch {
            preferencesDataStore.companionSettings.collect {
                continuousMonitoringEnabled = it.continuousMonitoringEnabled
            }
        }
    }

    private fun handleSignalingFrame(frame: com.dwixlabs.camera.core.network.protocol.WebSocketFrameDto) {
        when (frame.eventType) {
            "RTC_ANSWER" -> {
                val sdp = runCatching { json.decodeFromString<RtcSdpDto>(frame.payloadJson) }.getOrNull() ?: return
                if (sdp.sessionId == _activeSession.value.sessionId) {
                    peerConnection?.setRemoteDescription(simpleSdpObserver(), SessionDescription(SessionDescription.Type.ANSWER, sdp.sdp))
                }
            }
            "RTC_ICE_CANDIDATE" -> {
                val ice = runCatching { json.decodeFromString<RtcIceCandidateDto>(frame.payloadJson) }.getOrNull() ?: return
                if (ice.sessionId == _activeSession.value.sessionId) {
                    peerConnection?.addIceCandidate(IceCandidate(ice.sdpMid, ice.sdpMLineIndex, ice.candidate))
                }
            }
            "RTC_QUALITY_UPDATE" -> {
                val q = runCatching { json.decodeFromString<RtcQualityUpdateDto>(frame.payloadJson) }.getOrNull() ?: return
                if (q.sessionId == _activeSession.value.sessionId) {
                    applyBitrateLimit(q.maxBitrateKbps)
                }
            }
            "RTC_SESSION_END" -> {
                val end = runCatching { json.decodeFromString<RtcSessionEndDto>(frame.payloadJson) }.getOrNull() ?: return
                if (end.sessionId == _activeSession.value.sessionId) {
                    stopSession(end.reason)
                }
            }
        }
    }

    suspend fun startAuthorizedCameraSession(
        request: RtcSessionRequestDto,
    ): Result<Unit> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            rejectRequest(request, "CAMERA_PERMISSION_DENIED")
            return Result.failure(SecurityException("Camera permission not granted."))
        }
        val lens = request.cameraLens ?: "REAR"
        val capturer = createCameraCapturer(preferFront = lens == "FRONT")
            ?: run {
                rejectRequest(request, "NO_CAMERA_AVAILABLE")
                return Result.failure(IllegalStateException("Requested camera lens unavailable."))
            }
        return startSessionWithCapturer(request, capturer, lens)
    }

    /** Live mic-only session: tidak ada video track, hanya audio dari mikrofon perangkat ini. */
    suspend fun startAuthorizedMicrophoneSession(
        request: RtcSessionRequestDto,
    ): Result<Unit> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            rejectRequest(request, "MICROPHONE_PERMISSION_DENIED")
            return Result.failure(SecurityException("Microphone permission not granted."))
        }
        stopSession("REPLACED")
        val myGeneration = generation
        val pcf = getOrCreateFactory()
        val iceServers = buildIceServers()

        val pc = pcf.createPeerConnection(
            PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            },
            object : PeerConnection.Observer {
                override fun onSignalingChange(newState: PeerConnection.SignalingState?) = Unit
                override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                    if (myGeneration != generation) return
                    if (newState == PeerConnection.IceConnectionState.FAILED || newState == PeerConnection.IceConnectionState.CLOSED) {
                        stopSession("ICE_${newState.name}")
                    }
                }
                override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) = Unit
                override fun onIceCandidate(candidate: IceCandidate?) {
                    if (candidate == null) return
                    val dto = RtcIceCandidateDto(
                        sessionId = request.sessionId,
                        deviceId = request.deviceId,
                        sdpMid = candidate.sdpMid ?: "",
                        sdpMLineIndex = candidate.sdpMLineIndex,
                        candidate = candidate.sdp,
                    )
                    webSocketClient.sendFrame("RTC_ICE_CANDIDATE", json.encodeToString(dto))
                }
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
                override fun onAddStream(stream: MediaStream?) = Unit
                override fun onRemoveStream(stream: MediaStream?) = Unit
                override fun onDataChannel(channel: DataChannel?) = Unit
                override fun onRenegotiationNeeded() = Unit
                override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) = Unit
            },
        ) ?: return Result.failure(IllegalStateException("Failed to create PeerConnection"))

        peerConnection = pc

        val audioConstraints = MediaConstraints().apply {
            // Mic rumah: tekan derau latar & ruangan, tanpa echo cancellation agresif yang bisa meredam suara pelan anak.
            optional.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            optional.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            optional.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            optional.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
        }
        val source = pcf.createAudioSource(audioConstraints)
        audioSource = source
        val track = pcf.createAudioTrack("dwix_audio_${request.sessionId}", source)
        audioTrack = track
        pc.addTrack(track, listOf("dwix_stream"))

        _activeSession.value = ActiveAgentMediaSession(
            isActive = true,
            sessionId = request.sessionId,
            deviceId = request.deviceId,
            sessionType = request.sessionType,
            statusNote = "Authorized live microphone audio active",
        )

        webSocketClient.sendFrame(
            "RTC_SESSION_READY",
            json.encodeToString(RtcSessionDecisionDto(request.sessionId, request.deviceId, accepted = true)),
        )

        val constraints = MediaConstraints()
        pc.createOffer(
            simpleSdpObserver(
                onCreateSuccess = { offer ->
                    pc.setLocalDescription(
                        simpleSdpObserver(
                            onSetSuccess = {
                                val dto = RtcSdpDto(
                                    sessionId = request.sessionId,
                                    deviceId = request.deviceId,
                                    type = "OFFER",
                                    sdp = offer.description,
                                )
                                webSocketClient.sendFrame("RTC_OFFER", json.encodeToString(dto))
                            },
                        ),
                        offer,
                    )
                },
            ),
            constraints,
        )
        return Result.success(Unit)
    }

    suspend fun startAuthorizedScreenShareSession(
        request: RtcSessionRequestDto,
        mediaProjectionPermissionIntent: Intent,
    ): Result<Unit> {
        val capturer = ScreenCapturerAndroid(
            mediaProjectionPermissionIntent,
            object : MediaProjection.Callback() {
                override fun onStop() {
                    stopSession("SYSTEM_PROJECTION_STOPPED")
                }
            },
        )
        return startSessionWithCapturer(request, capturer, "SCREEN")
    }

    fun switchCameraLens() {
        val camCapturer = videoCapturer as? CameraVideoCapturer ?: return
        camCapturer.switchCamera(
            object : CameraVideoCapturer.CameraSwitchHandler {
                override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                    _activeSession.value = _activeSession.value.copy(
                        cameraLens = if (isFrontCamera) "FRONT" else "REAR",
                    )
                }

                override fun onCameraSwitchError(errorDescription: String?) = Unit
            },
        )
    }

    fun stopSession(reason: String = "USER_STOPPED") {
        val current = _activeSession.value
        if (current.isActive && current.sessionId != null && current.deviceId != null) {
            webSocketClient.sendFrame(
                "RTC_SESSION_END",
                json.encodeToString(RtcSessionEndDto(current.sessionId, current.deviceId, reason)),
            )
        }
        // Ambil semua sumber daya ke variabel lokal, kosongkan field, lalu bongkar di thread terpisah.
        generation++
        val capturer = videoCapturer; videoCapturer = null
        val vTrack = videoTrack; videoTrack = null
        val vSource = videoSource; videoSource = null
        val helper = surfaceTextureHelper; surfaceTextureHelper = null
        val aTrack = audioTrack; audioTrack = null
        val aSource = audioSource; audioSource = null
        val pc = peerConnection; peerConnection = null
        val teardown = Runnable {
            runCatching { capturer?.stopCapture() }
            runCatching { capturer?.dispose() }
            runCatching { vTrack?.dispose() }
            runCatching { vSource?.dispose() }
            runCatching { helper?.dispose() }
            runCatching { aTrack?.dispose() }
            runCatching { aSource?.dispose() }
            runCatching { pc?.close() }
            runCatching { pc?.dispose() }
        }
        // REPLACED dipanggil dari coroutine sesi baru dan kamera harus benar-benar lepas sebelum dibuka lagi => sinkron.
        if (reason == "REPLACED") teardown.run() else teardownExecutor.execute(teardown)
        _activeSession.value = ActiveAgentMediaSession(statusNote = "Session ended ($reason)")
        // Notifikasi "sesi aktif" tidak boleh tersisa setelah sesi selesai. Saat REPLACED, service baru saja dinyalakan untuk sesi pengganti.
        if (reason != "REPLACED") {
            if (continuousMonitoringEnabled) {
                // Jangan matikan service: turun ke notifikasi standby supaya request berikutnya dari
                // Controller tetap bisa langsung jalan tanpa harus buka app ini lagi.
                runCatching { DwixAgentForegroundService.start(context, "STANDBY") }
            } else {
                runCatching { DwixAgentForegroundService.stop(context) }
            }
        }
    }

    private suspend fun startSessionWithCapturer(
        request: RtcSessionRequestDto,
        capturer: VideoCapturer,
        lensLabel: String,
    ): Result<Unit> {
        stopSession("REPLACED")
        val myGeneration = generation
        val pcf = getOrCreateFactory()
        val egl = getOrCreateEgl()
        val iceServers = buildIceServers()

        val pc = pcf.createPeerConnection(
            PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            },
            object : PeerConnection.Observer {
                override fun onSignalingChange(newState: PeerConnection.SignalingState?) = Unit
                override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                    if (myGeneration != generation) return
                    if (newState == PeerConnection.IceConnectionState.FAILED || newState == PeerConnection.IceConnectionState.CLOSED) {
                        stopSession("ICE_${newState.name}")
                    }
                }
                override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) = Unit
                override fun onIceCandidate(candidate: IceCandidate?) {
                    if (candidate == null) return
                    val dto = RtcIceCandidateDto(
                        sessionId = request.sessionId,
                        deviceId = request.deviceId,
                        sdpMid = candidate.sdpMid ?: "",
                        sdpMLineIndex = candidate.sdpMLineIndex,
                        candidate = candidate.sdp,
                    )
                    webSocketClient.sendFrame("RTC_ICE_CANDIDATE", json.encodeToString(dto))
                }
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
                override fun onAddStream(stream: MediaStream?) = Unit
                override fun onRemoveStream(stream: MediaStream?) = Unit
                override fun onDataChannel(channel: DataChannel?) = Unit
                override fun onRenegotiationNeeded() = Unit
                override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) = Unit
            },
        ) ?: return Result.failure(IllegalStateException("Failed to create PeerConnection"))

        peerConnection = pc
        videoCapturer = capturer
        val helper = SurfaceTextureHelper.create("DwixAgentCaptureThread", egl.eglBaseContext)
        surfaceTextureHelper = helper
        val source = pcf.createVideoSource(capturer.isScreencast)
        videoSource = source
        capturer.initialize(helper, context, source.capturerObserver)
        capturer.startCapture(1280, 720, 24)

        val track = pcf.createVideoTrack("dwix_video_${request.sessionId}", source)
        videoTrack = track
        pc.addTrack(track, listOf("dwix_stream"))

        _activeSession.value = ActiveAgentMediaSession(
            isActive = true,
            sessionId = request.sessionId,
            deviceId = request.deviceId,
            sessionType = request.sessionType,
            cameraLens = lensLabel,
            statusNote = "Authorized ${request.sessionType} WebRTC stream active",
        )

        webSocketClient.sendFrame(
            "RTC_SESSION_READY",
            json.encodeToString(RtcSessionDecisionDto(request.sessionId, request.deviceId, accepted = true)),
        )

        val constraints = MediaConstraints()
        pc.createOffer(
            simpleSdpObserver(
                onCreateSuccess = { offer ->
                    pc.setLocalDescription(
                        simpleSdpObserver(
                            onSetSuccess = {
                                val dto = RtcSdpDto(
                                    sessionId = request.sessionId,
                                    deviceId = request.deviceId,
                                    type = "OFFER",
                                    sdp = offer.description,
                                )
                                webSocketClient.sendFrame("RTC_OFFER", json.encodeToString(dto))
                            },
                        ),
                        offer,
                    )
                },
            ),
            constraints,
        )
        return Result.success(Unit)
    }

    fun rejectRequest(request: RtcSessionRequestDto, reason: String) {
        webSocketClient.sendFrame(
            "RTC_SESSION_REJECTED",
            json.encodeToString(RtcSessionDecisionDto(request.sessionId, request.deviceId, accepted = false, reason = reason)),
        )
    }

    private fun applyBitrateLimit(maxBitrateKbps: Int) {
        val pc = peerConnection ?: return
        val sender = pc.senders.firstOrNull { it.track()?.kind() == "video" } ?: return
        val params = sender.parameters
        params.encodings.forEach { encoding ->
            encoding.maxBitrateBps = maxBitrateKbps * 1000
        }
        sender.parameters = params
    }

    private suspend fun buildIceServers(): List<PeerConnection.IceServer> {
        val remote = relayHttp.fetchIceServers()
        if (remote.isNotEmpty()) {
            return remote.map { dto ->
                PeerConnection.IceServer.builder(dto.urls).apply {
                    if (!dto.username.isNullOrBlank()) setUsername(dto.username)
                    if (!dto.credential.isNullOrBlank()) setPassword(dto.credential)
                }.createIceServer()
            }
        }
        return buildList {
            add(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
            add(PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer())
            if (BuildConfig.TURN_URL.isNotBlank()) {
                add(
                    PeerConnection.IceServer.builder(normalizeIceUrl(BuildConfig.TURN_URL)).apply {
                        if (BuildConfig.TURN_USERNAME.isNotBlank()) setUsername(BuildConfig.TURN_USERNAME)
                        if (BuildConfig.TURN_CREDENTIAL.isNotBlank()) setPassword(BuildConfig.TURN_CREDENTIAL)
                    }.createIceServer(),
                )
            }
        }
    }

    /** WebRTC menolak URL tanpa skema ("host:3478"); anggap TURN bila skema tidak ditulis. */
    private fun normalizeIceUrl(raw: String): String {
        val url = raw.trim()
        return if (url.startsWith("turn:") || url.startsWith("turns:") || url.startsWith("stun:")) url else "turn:$url"
    }

    private fun createCameraCapturer(preferFront: Boolean): CameraVideoCapturer? {
        val enumerator = Camera2Enumerator(context)
        val deviceNames = enumerator.deviceNames
        val chosen = deviceNames.firstOrNull {
            if (preferFront) enumerator.isFrontFacing(it) else enumerator.isBackFacing(it)
        } ?: deviceNames.firstOrNull() ?: return null
        return enumerator.createCapturer(
            chosen,
            object : CameraVideoCapturer.CameraEventsHandler {
                override fun onCameraError(errorDescription: String?) {
                    stopSession("CAMERA_ERROR")
                }

                override fun onCameraDisconnected() {
                    stopSession("CAMERA_DISCONNECTED")
                }

                override fun onCameraFreezed(errorDescription: String?) {
                    stopSession("CAMERA_FROZEN")
                }

                override fun onCameraOpening(cameraName: String?) = Unit
                override fun onFirstFrameAvailable() = Unit
                override fun onCameraClosed() = Unit
            },
        )
    }

    private fun getOrCreateEgl(): EglBase = eglBase ?: EglBase.create().also { eglBase = it }

    private fun getOrCreateFactory(): PeerConnectionFactory {
        factory?.let { return it }
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions())
        val egl = getOrCreateEgl()
        return PeerConnectionFactory.builder()
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .createPeerConnectionFactory()
            .also { factory = it }
    }

    private fun simpleSdpObserver(
        onCreateSuccess: ((SessionDescription) -> Unit)? = null,
        onSetSuccess: (() -> Unit)? = null,
    ) = object : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) {
            if (desc != null) onCreateSuccess?.invoke(desc)
        }
        override fun onSetSuccess() {
            onSetSuccess?.invoke()
        }
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }
}
