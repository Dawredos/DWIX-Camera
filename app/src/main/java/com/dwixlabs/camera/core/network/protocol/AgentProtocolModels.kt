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
    START_SCREEN_SHARE,
    START_CAMERA_STREAM,
    SWITCH_CAMERA_LENS,
    START_MICROPHONE_STREAM,
    TERMINATE_SESSION,
    REVOKE_DEVICE,
}

@Serializable
data class DeviceRegistrationDto(
    val deviceId: String,
    val ownerUid: String,
    val customName: String,
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdkInt: Int,
    val agentAppVersion: String,
    val protocolVersion: String = ProtocolConstants.PROTOCOL_VERSION,
    val fcmToken: String? = null,
    val capabilities: List<String> = emptyList(),
    val authorizationState: String,
    val devicePublicKey: String,
    val pairedAt: Long,
    val lastSyncAt: Long? = null,
    val revokedAt: Long? = null,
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

@Serializable
data class PairingClaimRequestDto(
    val protocolVersion: String = ProtocolConstants.PROTOCOL_VERSION,
    val pairingCode: String,
    // Opsional: kalau operator hanya mengetik kode (tanpa QR), gateway mencari sesi lewat hash kode.
    val pairingId: String? = null,
    val deviceProfile: DeviceRegistrationDto,
)

/** Flow B: Agent membuat sesi + kode, lalu Controller memasukkan kode itu. Profil perangkat wajib ikut. */
@Serializable
data class AgentPairingSessionCreateDto(
    val protocolVersion: String = ProtocolConstants.PROTOCOL_VERSION,
    val pairingId: String,
    val pairingCodeHash: String,
    val deviceProfile: DeviceRegistrationDto,
)

@Serializable
data class PairingSessionCreateRequestDto(
    val protocolVersion: String = ProtocolConstants.PROTOCOL_VERSION,
    val pairingId: String,
    val pairingCodeHash: String,
    val controllerNonce: String,
    val targetCustomName: String? = null,
    val createdAt: Long,
    val expiresAt: Long,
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
