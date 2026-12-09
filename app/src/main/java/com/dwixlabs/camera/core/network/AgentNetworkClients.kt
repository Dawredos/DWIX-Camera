package com.dwixlabs.camera.core.network

import android.content.Context
import com.dwixlabs.camera.BuildConfig
import com.dwixlabs.camera.core.network.protocol.CommandStatusEnvelopeDto
import com.dwixlabs.camera.core.network.protocol.DeviceRegistrationDto
import com.dwixlabs.camera.core.network.protocol.DeviceStatusSyncDto
import com.dwixlabs.camera.core.network.protocol.IceServersResponseDto
import com.dwixlabs.camera.core.network.protocol.PairingClaimRequestDto
import com.dwixlabs.camera.core.network.protocol.AgentPairingSessionCreateDto
import com.dwixlabs.camera.core.network.protocol.ProtocolConstants
import com.dwixlabs.camera.core.network.protocol.WebSocketFrameDto
import com.dwixlabs.camera.domain.model.OperatingMode
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

@Singleton
class AgentAuthTokenProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val isFirebaseReady: Boolean
        get() = BuildConfig.FIREBASE_CONFIGURED && FirebaseApp.getApps(context).isNotEmpty()

    suspend fun getIdToken(): String? {
        if (!isFirebaseReady) return null
        val user = FirebaseAuth.getInstance().currentUser ?: return null
        return runCatching { user.getIdToken(false).await().token }.getOrNull()
    }
}

@Singleton
class AgentAuthInterceptor @Inject constructor(
    private val tokenProvider: AgentAuthTokenProvider,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = runBlocking { tokenProvider.getIdToken() }
        val builder = chain.request().newBuilder()
            .header("X-Dwix-Protocol", BuildConfig.PROTOCOL_VERSION)
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
        }
        return chain.proceed(builder.build())
    }
}

interface AgentApiService {
    @POST("pairing/sessions")
    suspend fun createPairingSession(@Body body: AgentPairingSessionCreateDto): retrofit2.Response<Unit>

    @POST("pairing/claim")
    suspend fun claimPairing(@Body body: PairingClaimRequestDto): retrofit2.Response<DeviceRegistrationDto>

    @POST("devices/{deviceId}/status")
    suspend fun pushStatus(
        @Path("deviceId") deviceId: String,
        @Body body: DeviceStatusSyncDto,
    ): retrofit2.Response<Unit>

    @POST("devices/{deviceId}/commands/{commandId}/ack")
    suspend fun acknowledgeCommand(
        @Path("deviceId") deviceId: String,
        @Path("commandId") commandId: String,
        @Body body: CommandStatusEnvelopeDto,
    ): retrofit2.Response<Unit>

    @GET("webrtc/ice-servers")
    suspend fun getIceServers(): retrofit2.Response<IceServersResponseDto>
}

enum class AgentSocketState {
    UNCONFIGURED,
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
}

@Singleton
class AgentWebSocketClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val tokenProvider: AgentAuthTokenProvider,
    private val json: Json,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(
        if (isGatewayConfigured()) AgentSocketState.DISCONNECTED else AgentSocketState.UNCONFIGURED,
    )
    val state: StateFlow<AgentSocketState> = _state.asStateFlow()

    private val _incomingFrames = MutableSharedFlow<WebSocketFrameDto>(extraBufferCapacity = 64)
    val incomingFrames: SharedFlow<WebSocketFrameDto> = _incomingFrames.asSharedFlow()

    private var socket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var keepaliveJob: Job? = null
    private var shouldRun = false
    private var reconnectAttempt = 0
    private var operatingMode = OperatingMode.BALANCED
    private var helloDeviceId: String? = null

    fun isGatewayConfigured(): Boolean =
        BuildConfig.WEBSOCKET_URL.startsWith("wss://") && !BuildConfig.WEBSOCKET_URL.contains(".invalid")

    fun setOperatingMode(mode: OperatingMode) {
        operatingMode = mode
        if (_state.value == AgentSocketState.CONNECTED) {
            restartKeepalive()
        }
    }

    /** [deviceId] wajib: gateway memakainya untuk mengenali koneksi ini sebagai Agent milik perangkat tersebut. */
    fun connect(deviceId: String) {
        if (!isGatewayConfigured() || !tokenProvider.isFirebaseReady) {
            _state.value = AgentSocketState.UNCONFIGURED
            return
        }
        val changed = helloDeviceId != null && helloDeviceId != deviceId
        helloDeviceId = deviceId
        shouldRun = true
        if (_state.value == AgentSocketState.CONNECTED || _state.value == AgentSocketState.CONNECTING) {
            if (changed) socket?.close(1000, "Rebind device") // akan tersambung ulang dengan deviceId baru
            return
        }
        openSocket()
    }

    fun disconnect() {
        shouldRun = false
        reconnectJob?.cancel()
        keepaliveJob?.cancel()
        socket?.close(1000, "Agent stopped")
        socket = null
        reconnectAttempt = 0
        _state.value = if (isGatewayConfigured()) AgentSocketState.DISCONNECTED else AgentSocketState.UNCONFIGURED
    }

    fun sendFrame(eventType: String, payloadJson: String): Boolean {
        val active = socket ?: return false
        val frame = WebSocketFrameDto(
            protocolVersion = ProtocolConstants.PROTOCOL_VERSION,
            eventType = eventType,
            messageId = UUID.randomUUID().toString(),
            timestamp = System.currentTimeMillis(),
            payloadJson = payloadJson,
        )
        return active.send(json.encodeToString(frame))
    }

    private fun openSocket() {
        _state.value = AgentSocketState.CONNECTING
        val req = Request.Builder().url(BuildConfig.WEBSOCKET_URL).build()
        socket = okHttpClient.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: okhttp3.Response) {
                    reconnectAttempt = 0
                    _state.value = AgentSocketState.CONNECTED
                    sendFrame(
                        "AUTH_HELLO",
                        """{"role":"AGENT","protocolVersion":"${ProtocolConstants.PROTOCOL_VERSION}","deviceId":"${helloDeviceId.orEmpty()}"}""",
                    )
                    restartKeepalive()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    runCatching { json.decodeFromString<WebSocketFrameDto>(text) }
                        .onSuccess { _incomingFrames.tryEmit(it) }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    handleRevokedClose(code)
                    webSocket.close(1000, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    handleRevokedClose(code)
                    scheduleReconnect()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: okhttp3.Response?) {
                    scheduleReconnect()
                }
            },
        )
    }

    /** Gateway menutup dengan 4403 jika perangkat sudah di-revoke: berhenti mencoba dan beri tahu repository. */
    private fun handleRevokedClose(code: Int) {
        if (code != CLOSE_DEVICE_REVOKED) return
        shouldRun = false
        _incomingFrames.tryEmit(
            WebSocketFrameDto(
                eventType = "DEVICE_REVOKED",
                messageId = UUID.randomUUID().toString(),
                timestamp = System.currentTimeMillis(),
                payloadJson = "{}",
            ),
        )
    }

    private fun scheduleReconnect() {
        keepaliveJob?.cancel()
        socket = null
        if (!shouldRun) {
            _state.value = AgentSocketState.DISCONNECTED
            return
        }
        _state.value = AgentSocketState.RECONNECTING
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val delayMs = min(2_000L * (1L shl reconnectAttempt.coerceIn(0, 10)), 60_000L)
            reconnectAttempt++
            delay(delayMs)
            if (shouldRun && isActive) openSocket()
        }
    }

    private companion object {
        const val CLOSE_DEVICE_REVOKED = 4403
    }

    private fun restartKeepalive() {
        keepaliveJob?.cancel()
        keepaliveJob = scope.launch {
            while (isActive && _state.value == AgentSocketState.CONNECTED) {
                val interval = when (operatingMode) {
                    OperatingMode.POWER_SAVING -> 120_000L
                    OperatingMode.BALANCED -> 45_000L
                    OperatingMode.REAL_TIME -> 15_000L
                }
                delay(interval)
                sendFrame("PING", "{}")
            }
        }
    }
}
