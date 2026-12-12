package com.dwixlabs.camera.core.network

import android.os.Build
import com.dwixlabs.camera.BuildConfig
import com.dwixlabs.camera.core.network.protocol.DeviceHelloDto
import com.dwixlabs.camera.core.network.protocol.IceServerDto
import com.dwixlabs.camera.core.network.protocol.IceServersResponseDto
import com.dwixlabs.camera.core.network.protocol.PairOfferRequestDto
import com.dwixlabs.camera.core.network.protocol.ProtocolConstants
import com.dwixlabs.camera.core.network.protocol.RelayProtocol
import com.dwixlabs.camera.core.network.protocol.WebSocketFrameDto
import com.dwixlabs.camera.core.pairing.PairingStore
import com.dwixlabs.camera.domain.model.OperatingMode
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

/** Panggilan HTTP singkat ke relay: menitipkan kode pairing dan mengambil daftar ICE server. */
@Singleton
class RelayHttpClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val pairingStore: PairingStore,
    private val json: Json,
) {
    suspend fun offerPairing(codeHash: String, secret: String, name: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = RelayProtocol.httpBase(pairingStore.current.relayUrl)
                val body = json.encodeToString(PairOfferRequestDto(codeHash = codeHash, secret = secret, name = name))
                    .toRequestBody(JSON_MEDIA)
                val request = Request.Builder()
                    .url("$base/v1/pair/offer")
                    .header("X-Dwix-Protocol", BuildConfig.PROTOCOL_VERSION)
                    .post(body)
                    .build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("Relay menolak pembuatan kode (${response.code}).")
                }
            }
        }

    /** Kosong bila relay tidak menyediakan /v1/ice; pemanggil memakai STUN bawaan. */
    suspend fun fetchIceServers(): List<IceServerDto> = withContext(Dispatchers.IO) {
        runCatching {
            val base = RelayProtocol.httpBase(pairingStore.current.relayUrl)
            val request = Request.Builder().url("$base/v1/ice").get().build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val text = response.body?.string().orEmpty()
                json.decodeFromString<IceServersResponseDto>(text).iceServers
            }
        }.getOrDefault(emptyList())
    }

    private companion object {
        val JSON_MEDIA = "application/json".toMediaType()
    }
}

enum class AgentSocketState {
    UNCONFIGURED,
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
}

/**
 * WebSocket ke ruang relay milik perangkat ini. Autentikasi hanya header `Authorization: Bearer <secret>`.
 * Keepalive memakai ping tingkat protokol OkHttp (dijawab otomatis oleh relay), bukan frame JSON.
 */
@Singleton
class AgentWebSocketClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val pairingStore: PairingStore,
    private val json: Json,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<AgentSocketState> = _state.asStateFlow()

    private val _incomingFrames = MutableSharedFlow<WebSocketFrameDto>(extraBufferCapacity = 64)
    val incomingFrames: SharedFlow<WebSocketFrameDto> = _incomingFrames.asSharedFlow()

    private var socket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var shouldRun = false
    private var reconnectAttempt = 0
    private var operatingMode = OperatingMode.BALANCED

    /** Penanda koneksi aktif. Callback dari socket lama (generasi lain) diabaikan sepenuhnya. */
    @Volatile private var generation = 0

    private fun initialState() =
        if (pairingStore.current.isRelayConfigured) AgentSocketState.DISCONNECTED else AgentSocketState.UNCONFIGURED

    fun isConfigured(): Boolean = pairingStore.current.isRelayConfigured

    /** Berlaku pada koneksi berikutnya (interval ping dipasang saat koneksi dibuka). */
    fun setOperatingMode(mode: OperatingMode) {
        operatingMode = mode
    }

    @Synchronized
    fun connect() {
        if (!isConfigured()) {
            _state.value = AgentSocketState.UNCONFIGURED
            return
        }
        shouldRun = true
        if (_state.value == AgentSocketState.CONNECTED || _state.value == AgentSocketState.CONNECTING) return
        reconnectJob?.cancel() // jangan sampai ada dua socket (satu dari sini, satu dari jadwal reconnect)
        openSocket()
    }

    /** Dipanggil saat jaringan kembali: lewati sisa waktu tunggu backoff. */
    @Synchronized
    fun reconnectNow() {
        if (!shouldRun) return
        if (_state.value == AgentSocketState.RECONNECTING) {
            reconnectJob?.cancel()
            reconnectAttempt = 0
            openSocket()
        }
    }

    @Synchronized
    fun disconnect() {
        shouldRun = false
        generation++
        reconnectJob?.cancel()
        socket?.close(1000, "Agent stopped")
        socket = null
        reconnectAttempt = 0
        _state.value = if (isConfigured()) AgentSocketState.DISCONNECTED else AgentSocketState.UNCONFIGURED
    }

    fun sendFrame(eventType: String, payloadJson: String): Boolean {
        val active = socket ?: return false
        if (_state.value != AgentSocketState.CONNECTED) return false
        return active.send(encodeFrame(eventType, payloadJson))
    }

    /** Kirim ulang profil perangkat (mis. setelah nama diganti) tanpa memutus koneksi. */
    fun sendHello() {
        val snapshot = pairingStore.current
        sendFrame("AGENT_HELLO", json.encodeToString(buildHello(snapshot.deviceId, snapshot.deviceName)))
    }

    private fun encodeFrame(eventType: String, payloadJson: String): String =
        json.encodeToString(
            WebSocketFrameDto(
                protocolVersion = ProtocolConstants.PROTOCOL_VERSION,
                eventType = eventType,
                messageId = UUID.randomUUID().toString(),
                timestamp = System.currentTimeMillis(),
                payloadJson = payloadJson,
            ),
        )

    private fun pingIntervalSeconds(): Long = when (operatingMode) {
        OperatingMode.POWER_SAVING -> 120L
        OperatingMode.BALANCED -> 60L
        OperatingMode.REAL_TIME -> 20L
    }

    private fun openSocket() {
        val snapshot = pairingStore.current
        runCatching { socket?.cancel() } // pastikan tidak ada socket lama yang tertinggal
        val gen = ++generation
        _state.value = AgentSocketState.CONNECTING
        val request = runCatching {
            Request.Builder()
                .url(RelayProtocol.roomWebSocketUrl(snapshot.relayUrl, snapshot.secret))
                .header("Authorization", "Bearer ${snapshot.secret}")
                .header("X-Dwix-Role", "agent")
                .header("X-Dwix-Device-Id", snapshot.deviceId)
                .header("X-Dwix-Protocol", BuildConfig.PROTOCOL_VERSION)
                .build()
        }.getOrElse {
            _state.value = AgentSocketState.UNCONFIGURED
            return
        }
        val client = okHttpClient.newBuilder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(pingIntervalSeconds(), TimeUnit.SECONDS)
            .build()
        socket = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: okhttp3.Response) {
                    if (gen != generation) return
                    reconnectAttempt = 0
                    _state.value = AgentSocketState.CONNECTED
                    webSocket.send(
                        encodeFrame("AGENT_HELLO", json.encodeToString(buildHello(snapshot.deviceId, snapshot.deviceName))),
                    )
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (gen != generation) return
                    runCatching { json.decodeFromString<WebSocketFrameDto>(text) }
                        .onSuccess { _incomingFrames.tryEmit(it) }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    // 4000 hanya berarti "diganti Agent lain" bila yang ditutup adalah koneksi AKTIF.
                    // Socket lama yang kita gantikan sendiri juga menerima 4000; itu tidak boleh menghentikan reconnect.
                    if (gen == generation && code == CLOSE_REPLACED) shouldRun = false
                    webSocket.close(1000, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (gen != generation) return // callback dari koneksi lama
                    scheduleReconnect()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: okhttp3.Response?) {
                    if (gen != generation) return // callback dari koneksi lama
                    val status = response?.code
                    if (status == 401 || status == 403) shouldRun = false // rahasia ditolak: mencoba ulang percuma
                    scheduleReconnect()
                }
            },
        )
    }

    @Synchronized
    private fun scheduleReconnect() {
        socket = null
        if (!shouldRun) {
            _state.value = if (isConfigured()) AgentSocketState.DISCONNECTED else AgentSocketState.UNCONFIGURED
            return
        }
        _state.value = AgentSocketState.RECONNECTING
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val delayMs = min(2_000L * (1L shl reconnectAttempt.coerceIn(0, 10)), 60_000L)
            reconnectAttempt++
            delay(delayMs)
            if (shouldRun) synchronized(this@AgentWebSocketClient) { openSocket() }
        }
    }

    private fun buildHello(deviceId: String, deviceName: String) = DeviceHelloDto(
        deviceId = deviceId,
        deviceName = deviceName,
        manufacturer = Build.MANUFACTURER ?: "Android",
        model = Build.MODEL ?: "Device",
        androidVersion = Build.VERSION.RELEASE ?: "Unknown",
        sdkInt = Build.VERSION.SDK_INT,
        agentAppVersion = BuildConfig.VERSION_NAME,
        capabilities = listOf("STATUS", "NOTIFICATIONS", "LOCATION", "GALLERY_SYNC", "CAMERA", "SCREEN_MIRROR"),
    )

    private companion object {
        /** Relay menutup koneksi Agent lama dengan kode ini saat Agent baru bergabung ke ruang yang sama. */
        const val CLOSE_REPLACED = 4000
    }
}
