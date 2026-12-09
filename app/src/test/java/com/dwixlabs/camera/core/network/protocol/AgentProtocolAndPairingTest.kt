package com.dwixlabs.camera.core.network.protocol

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentProtocolAndPairingTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    @Test
    fun `generated pairing codes are valid Crockford Base32`() {
        repeat(40) {
            val code = AgentPairingCodeUtils.generateFormattedCode()
            assertEquals(9, code.length)
            assertTrue(AgentPairingCodeUtils.isValid(code))
        }
        assertFalse(AgentPairingCodeUtils.isValid("9I4M-2P7Q"))
        assertFalse(AgentPairingCodeUtils.isValid("9O4M-2P7Q"))
    }

    @Test
    fun `all eight command states exist with accurate terminal flags`() {
        val expected = setOf(
            "PENDING", "DELIVERED", "ACCEPTED", "EXECUTING",
            "COMPLETED", "FAILED", "CANCELLED", "EXPIRED",
        )
        assertEquals(expected, AgentCommandStatus.entries.map { it.name }.toSet())
        assertTrue(AgentCommandStatus.COMPLETED.isTerminal)
        assertFalse(AgentCommandStatus.EXECUTING.isTerminal)
    }

    @Test
    fun `shared protocol DTOs round trip cleanly`() {
        val status = DeviceStatusSyncDto(
            deviceId = "dev-1",
            online = true,
            monitoringMode = "BALANCED",
            batteryPercent = 88,
            isCharging = false,
            batteryTempCelsius = 31.5f,
            networkType = "WIFI",
            wifiConnected = true,
            androidVersion = "15",
            agentServiceStatus = "ACTIVE",
            lastSyncAt = 123456L,
        )
        assertEquals(status, json.decodeFromString<DeviceStatusSyncDto>(json.encodeToString(status)))

        val media = GalleryMediaMetadataDto(
            mediaStoreId = 99L,
            deviceId = "dev-1",
            bucketId = "b-1",
            albumName = "DWIXCamera",
            displayName = "DWIX_IMG_1.jpg",
            mimeType = "image/jpeg",
            sizeBytes = 204800L,
            width = 1920,
            height = 1080,
            dateTakenMillis = 123456L,
            thumbnailStoragePath = "users/u/devices/d/thumbnails/99.jpg",
        )
        assertEquals(media, json.decodeFromString<GalleryMediaMetadataDto>(json.encodeToString(media)))
    }

    @Test
    fun `agent pairing session body carries profile and hash for gateway flow B`() {
        val dto = AgentPairingSessionCreateDto(
            pairingId = "p1",
            pairingCodeHash = "a".repeat(64),
            deviceProfile = DeviceRegistrationDto(
                deviceId = "dev-1", ownerUid = "uid", customName = "HP", manufacturer = "X", model = "Y",
                androidVersion = "15", sdkInt = 35, agentAppVersion = "1.0", fcmToken = "tok",
                authorizationState = "AUTHORIZED", devicePublicKey = "key", pairedAt = 1L,
            ),
        )
        val text = json.encodeToString(dto)
        assertTrue(text.contains("\"deviceProfile\""))
        assertTrue(text.contains("\"pairingCodeHash\""))
        assertTrue(text.contains("\"fcmToken\":\"tok\""))
    }

    @Test
    fun `claim request omits pairingId when null`() {
        val text = json.encodeToString(
            PairingClaimRequestDto(
                pairingCode = "9K4M2P7Q",
                deviceProfile = DeviceRegistrationDto(
                    deviceId = "d", ownerUid = "u", customName = "n", manufacturer = "m", model = "m",
                    androidVersion = "15", sdkInt = 35, agentAppVersion = "1", authorizationState = "AUTHORIZED",
                    devicePublicKey = "k", pairedAt = 1L,
                ),
            ),
        )
        assertFalse(text.contains("pairingId"))
    }
}
