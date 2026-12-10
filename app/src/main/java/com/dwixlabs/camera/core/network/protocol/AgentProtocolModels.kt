package com.dwixlabs.camera.core.network.protocol

import kotlinx.serialization.Serializable
import java.security.SecureRandom

object ProtocolConstants {
    const val PROTOCOL_VERSION = "1.0.0"
    const val PAIRING_TTL_MILLIS = 5 * 60 * 1000L
    const val DEFAULT_COMMAND_TTL_MILLIS = 60 * 1000L
}

enum class AgentCommandStatus(val isTerminal: Boolean) {
    PENDING(false),
    DELIVERED(false),
    ACCEPTED(false),
    EXECUTING(false),
    COMPLETED(true),
    FAILED(true),
    CANCELLED(true),
    EXPIRED(true),
}

enum class AgentCommandType {
    SYNC_STATUS,
    REQUEST_LOCATION,
    SYNC_NOTIFICATIONS,
    SYNC_GALLERY,
    START_SCREEN_SHARE,
    START_CAMERA_STREAM,
    SWITCH_CAMERA_LENS,
    START_MICROPHONE_STREAM,
    TERMINATE_SESSION,
    REVOKE_DEVICE,
}

/**
 * Dikirim Agent sebagai frame AGENT_HELLO setiap kali tersambung ke relay.
 * Tidak ada akun, UID, FCM token, atau public key: identitas pairing hanyalah rahasia ruang (room secret).
 */
@Serializable
data class DeviceHelloDto(
    val protocolVersion: String = ProtocolConstants.PROTOCOL_VERSION,
    val deviceId: String,
    val deviceName: String,
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdkInt: Int,
    val agentAppVersion: String,
    val capabilities: List<String> = emptyList(),
)

@Serializable
data class DeviceStatusSyncDto(
    val protocolVersion: String = ProtocolConstants.PROTOCOL_VERSION,
    val deviceId: String,
    val online: Boolean,
    val monitoringMode: String,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val chargingSource: String? = null,
    val batteryTempCelsius: Float? = null,
    val networkType: String,
    val wifiConnected: Boolean,
    val wifiSignalDbm: Int? = null,
    val storageTotalBytes: Long? = null,
    val storageAvailableBytes: Long? = null,
    val uptimeMillis: Long? = null,
    val androidVersion: String,
    val agentServiceStatus: String? = null,
    val lastSyncAt: Long,
)

/** Agent menitipkan rahasia ruang ke relay selama 5 menit, ditebus Controller memakai kode 8 karakter. */
@Serializable
data class PairOfferRequestDto(
    val codeHash: String,
    val secret: String,
    val name: String,
)

/** Frame PEER_PRESENCE dari relay: lawan bicara (Controller) masuk/keluar ruang. */
@Serializable
data class PeerPresenceDto(
    val role: String,
    val online: Boolean,
    val count: Int = 0,
)

@Serializable
data class CommandRequestEnvelopeDto(
    val protocolVersion: String = ProtocolConstants.PROTOCOL_VERSION,
    val commandId: String,
    val targetDeviceId: String,
    val issuedByUid: String,
    val commandType: String,
    val params: Map<String, String> = emptyMap(),
    val createdAt: Long,
    val expiresAt: Long,
    val idempotencyKey: String,
)

@Serializable
data class CommandErrorDto(
    val code: String,
    val message: String,
    val recoverable: Boolean = true,
)

@Serializable
data class CommandResultDto(
    val summary: String? = null,
    val referenceId: String? = null,
)

@Serializable
data class CommandStatusEnvelopeDto(
    val protocolVersion: String = ProtocolConstants.PROTOCOL_VERSION,
    val commandId: String,
    val deviceId: String,
    val status: String,
    val updatedAt: Long,
    val result: CommandResultDto? = null,
    val error: CommandErrorDto? = null,
)

@Serializable
data class NotificationSyncDto(
    val protocolVersion: String = ProtocolConstants.PROTOCOL_VERSION,
    val notificationId: String,
    val deviceId: String,
    val packageName: String,
    val appName: String,
    val title: String? = null,
    val content: String? = null,
    val category: String? = null,
    val postedAt: Long,
    val isOngoing: Boolean = false,
    val isSensitiveRedacted: Boolean = false,
    val isRead: Boolean = false,
)

@Serializable
data class LocationUpdateDto(
    val protocolVersion: String = ProtocolConstants.PROTOCOL_VERSION,
    val locationId: String,
    val deviceId: String,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val altitudeMeters: Double? = null,
    val provider: String,
    val recordedAt: Long,
)

@Serializable
data class GalleryMediaMetadataDto(
    val protocolVersion: String = ProtocolConstants.PROTOCOL_VERSION,
    val mediaStoreId: Long,
    val deviceId: String,
    val bucketId: String,
    val albumName: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long? = null,
    val dateTakenMillis: Long,
    val thumbnailStoragePath: String? = null,
    val originalStoragePath: String? = null,
    // Thumbnail JPEG ~320px dikirim langsung lewat relay (tanpa Firebase Storage).
    val thumbnailBase64: String? = null,
)

@Serializable
data class WebSocketFrameDto(
    val protocolVersion: String = ProtocolConstants.PROTOCOL_VERSION,
    val eventType: String,
    val messageId: String,
    val timestamp: Long,
    val payloadJson: String,
)

@Serializable
data class RtcSessionRequestDto(
    val sessionId: String,
    val deviceId: String,
    val sessionType: String, // SCREEN | CAMERA | MICROPHONE
    val qualityProfile: String = "AUTO",
    val cameraLens: String? = null,
)

@Serializable
data class RtcSessionDecisionDto(
    val sessionId: String,
    val deviceId: String,
    val accepted: Boolean,
    val reason: String? = null,
)

@Serializable
data class RtcSdpDto(
    val sessionId: String,
    val deviceId: String,
    val type: String, // OFFER | ANSWER
    val sdp: String,
)

@Serializable
data class RtcIceCandidateDto(
    val sessionId: String,
    val deviceId: String,
    val sdpMid: String,
    val sdpMLineIndex: Int,
    val candidate: String,
)

@Serializable
data class RtcQualityUpdateDto(
    val sessionId: String,
    val deviceId: String,
    val qualityProfile: String,
    val maxBitrateKbps: Int,
    val maxFramerate: Int,
)

@Serializable
data class RtcSessionEndDto(
    val sessionId: String,
    val deviceId: String,
    val reason: String,
)

@Serializable
data class IceServerDto(
    val urls: List<String>,
    val username: String? = null,
    val credential: String? = null,
)

@Serializable
data class IceServersResponseDto(
    val iceServers: List<IceServerDto> = emptyList(),
    val ttlSeconds: Int = 3600,
)

object AgentPairingCodeUtils {
    private const val CROCKFORD = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private val CROCKFORD_REGEX = Regex("^[0-9A-HJKMNP-TV-Z]{8}$")
    private val random = SecureRandom()

    fun generateFormattedCode(): String {
        val raw = CharArray(8) { CROCKFORD[random.nextInt(CROCKFORD.length)] }.concatToString()
        return "${raw.substring(0, 4)}-${raw.substring(4, 8)}"
    }

    fun normalize(raw: String): String =
        raw.trim().uppercase().replace("-", "").replace(" ", "")

    fun isValid(raw: String): Boolean = CROCKFORD_REGEX.matches(normalize(raw))
}


object Hashing {
    fun sha256Hex(value: String): String =
        java.security.MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString(separator = "") { "%02x".format(it) }

    fun sha256Bytes(value: String): ByteArray =
        java.security.MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
}

/**
 * Aturan relay tanpa akun:
 *  - secret   : 32 byte acak (base64url, 43 karakter), dibuat sekali di perangkat Agent.
 *  - roomId   : 22 karakter pertama base64url(SHA-256("dwix-room:" + secret)). Relay memverifikasi ini
 *               dari header Authorization: Bearer <secret>, jadi relay tidak perlu menyimpan apa pun.
 *  - codeHash : SHA-256 hex dari kode pairing yang sudah dinormalisasi (8 karakter Crockford).
 */
object RelayProtocol {
    private val random = SecureRandom()
    private val encoder = java.util.Base64.getUrlEncoder().withoutPadding()

    fun newSecret(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return encoder.encodeToString(bytes)
    }

    fun roomId(secret: String): String =
        encoder.encodeToString(Hashing.sha256Bytes("dwix-room:$secret")).take(22)

    private val SECRET_RE = Regex("^[A-Za-z0-9_-]{32,64}$")

    fun isValidSecret(secret: String): Boolean = SECRET_RE.matches(secret.trim())

    fun codeHash(rawCode: String): String =
        Hashing.sha256Hex(AgentPairingCodeUtils.normalize(rawCode))

    fun httpBase(relayUrl: String): String = relayUrl.trim().trimEnd('/').let {
        when {
            it.startsWith("wss://") -> "https://" + it.removePrefix("wss://")
            it.startsWith("ws://") -> "http://" + it.removePrefix("ws://")
            else -> it
        }
    }

    fun isRelayUrlValid(relayUrl: String): Boolean {
        val base = httpBase(relayUrl)
        return base.startsWith("https://") && base.length > "https://".length + 3 && !base.contains(' ')
    }

    fun roomWebSocketUrl(relayUrl: String, secret: String): String =
        httpBase(relayUrl).replaceFirst("https://", "wss://") + "/v1/room/" + roomId(secret)

    /** Tautan sekali tempel untuk Controller (alternatif kode). Berisi rahasia permanen: perlakukan seperti kata sandi. */
    fun pairingLink(relayUrl: String, secret: String, deviceName: String): String {
        fun enc(v: String) = java.net.URLEncoder.encode(v, "UTF-8")
        return "dwix://pair?v=1&relay=${enc(httpBase(relayUrl))}&secret=${enc(secret)}&name=${enc(deviceName)}"
    }
}
