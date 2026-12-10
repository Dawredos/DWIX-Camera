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
    fun `gallery metadata carries thumbnail inline`() {
        val media = GalleryMediaMetadataDto(
            mediaStoreId = 1L, deviceId = "d", bucketId = "b", albumName = "A", displayName = "x.jpg",
            mimeType = "image/jpeg", sizeBytes = 1L, width = 1, height = 1, dateTakenMillis = 1L,
            thumbnailBase64 = "QUJD",
        )
        assertEquals(media, json.decodeFromString<GalleryMediaMetadataDto>(json.encodeToString(media)))
    }

    @Test
    fun `agent hello has no account or key material`() {
        val hello = DeviceHelloDto(
            deviceId = "dev-1", deviceName = "HP", manufacturer = "X", model = "Y",
            androidVersion = "15", sdkInt = 35, agentAppVersion = "1.1.0",
        )
        val text = json.encodeToString(hello)
        assertEquals(hello, json.decodeFromString<DeviceHelloDto>(text))
        assertFalse(text.contains("ownerUid"))
        assertFalse(text.contains("PublicKey"))
        assertFalse(text.contains("fcmToken"))
    }

    @Test
    fun `pair offer body carries only hash secret and name`() {
        val offer = PairOfferRequestDto(codeHash = "a".repeat(64), secret = "s", name = "HP")
        val text = json.encodeToString(offer)
        assertTrue(text.contains("\"codeHash\""))
        assertFalse(text.contains("9K4M"))
        assertEquals(offer, json.decodeFromString<PairOfferRequestDto>(text))
    }

    @Test
    fun `new secrets are 43 url-safe characters and unique`() {
        val secrets = List(20) { RelayProtocol.newSecret() }
        assertEquals(20, secrets.toSet().size)
        secrets.forEach { assertTrue(Regex("^[A-Za-z0-9_-]{43}$").matches(it)) }
    }

    @Test
    fun `room id and code hash match the relay golden vectors`() {
        // Nilai yang sama diverifikasi di relay/test (Worker menurunkan roomId dari header Authorization).
        assertEquals("0wZ0TE37NNKi6AX1QrCrDB", RelayProtocol.roomId("test-secret"))
        val expected = "8535d842c1f2f4808ce1eeb08dda10695cb751666e3c141c78a05d4ec688f6ac"
        assertEquals(expected, RelayProtocol.codeHash("9K4M-2P7Q"))
        assertEquals(RelayProtocol.codeHash("9K4M2P7Q"), RelayProtocol.codeHash(" 9k4m-2p7q "))
    }

    @Test
    fun `relay urls are normalised to https and wss`() {
        assertEquals("https://r.example.dev", RelayProtocol.httpBase("https://r.example.dev/"))
        assertEquals("https://r.example.dev", RelayProtocol.httpBase("wss://r.example.dev"))
        assertTrue(RelayProtocol.isRelayUrlValid("https://r.example.dev"))
        assertFalse(RelayProtocol.isRelayUrlValid(""))
        assertFalse(RelayProtocol.isRelayUrlValid("http://r.example.dev"))
        assertEquals(
            "wss://r.example.dev/v1/room/0wZ0TE37NNKi6AX1QrCrDB",
            RelayProtocol.roomWebSocketUrl("https://r.example.dev/", "test-secret"),
        )
    }

    @Test
    fun `pairing link encodes relay secret and name`() {
        val link = RelayProtocol.pairingLink("https://r.example.dev", "abc_-", "Ana's Phone")
        assertTrue(link.startsWith("dwix://pair?v=1&relay=https%3A%2F%2Fr.example.dev"))
        assertTrue(link.contains("&secret=abc_-"))
        assertTrue(link.contains("&name=Ana%27s+Phone"))
    }
}
