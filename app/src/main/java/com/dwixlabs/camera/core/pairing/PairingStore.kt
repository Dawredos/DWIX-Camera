package com.dwixlabs.camera.core.pairing

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.dwixlabs.camera.BuildConfig
import com.dwixlabs.camera.core.network.protocol.RelayProtocol
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Seluruh identitas pairing. Tanpa akun, tanpa Firebase, tanpa key pair:
 * perangkat hanya menyimpan [secret] acak yang dibuat sendiri. Siapa pun yang memegang secret ini
 * bisa masuk ke ruang relay perangkat, jadi simpan hanya di penyimpanan privat aplikasi
 * (allowBackup=false, dikecualikan dari backup/transfer).
 */
data class PairingState(
    val deviceId: String,
    val deviceName: String,
    val relayUrl: String,
    val secret: String,
    val isPaired: Boolean = false,
    val keepConnected: Boolean = true,
    val activeCode: String? = null,
    val codeExpiresAt: Long = 0L,
    /** True bila rahasia ditanam saat build (PAIR_SECRET): otomatis terpasang, tanpa kode/QR/login. */
    val isBuiltIn: Boolean = false,
) {
    val isRelayConfigured: Boolean get() = RelayProtocol.isRelayUrlValid(relayUrl)
    val roomId: String get() = RelayProtocol.roomId(secret)
    fun hasActiveCode(now: Long = System.currentTimeMillis()): Boolean =
        activeCode != null && codeExpiresAt > now
}

@Singleton
class PairingStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("dwix_pairing", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<PairingState> = _state.asStateFlow()
    val current: PairingState get() = _state.value

    @Synchronized
    fun update(transform: (PairingState) -> PairingState): PairingState {
        val next = transform(_state.value)
        persist(next)
        _state.value = next
        return next
    }

    /** Dipakai saat memutus pairing: rahasia lama langsung tidak berguna lagi. */
    fun resetPairing(): PairingState = update {
        if (it.isBuiltIn) return@update it
        it.copy(
            secret = RelayProtocol.newSecret(),
            isPaired = false,
            activeCode = null,
            codeExpiresAt = 0L,
        )
    }

    private fun load(): PairingState {
        val builtInSecret = BuildConfig.PAIR_SECRET.trim().takeIf { RelayProtocol.isValidSecret(it) }
        var deviceId = prefs.getString(K_DEVICE_ID, null)
        var secret = builtInSecret ?: prefs.getString(K_SECRET, null)
        val fresh = deviceId == null || secret == null
        if (deviceId == null) deviceId = UUID.randomUUID().toString()
        if (secret == null) secret = RelayProtocol.newSecret()

        // URL relay: bila build ini membawa RELAY_URL baru (berbeda dari yang tertanam di build sebelumnya),
        // URL build menang atas URL lama yang tersimpan. Jika tidak, URL yang diubah pengguna di layar
        // Device Connectivity tetap dipakai.
        val builtInRelay = BuildConfig.RELAY_URL.trim()
        val storedRelay = prefs.getString(K_RELAY, null)
        val buildRelayChanged = RelayProtocol.isRelayUrlValid(builtInRelay) &&
            builtInRelay != prefs.getString(K_BUILTIN_RELAY, null)
        val relayUrl = if (buildRelayChanged) builtInRelay else (storedRelay ?: builtInRelay)

        val state = PairingState(
            deviceId = deviceId,
            deviceName = prefs.getString(K_NAME, null) ?: defaultName(),
            relayUrl = relayUrl,
            secret = secret,
            isPaired = builtInSecret != null || prefs.getBoolean(K_PAIRED, false),
            keepConnected = prefs.getBoolean(K_KEEP, true),
            activeCode = prefs.getString(K_CODE, null),
            codeExpiresAt = prefs.getLong(K_CODE_EXP, 0L),
            isBuiltIn = builtInSecret != null,
        )
        if (fresh || buildRelayChanged) persist(state)
        return state
    }

    private fun persist(s: PairingState) {
        prefs.edit()
            .putString(K_DEVICE_ID, s.deviceId)
            .putString(K_NAME, s.deviceName)
            .putString(K_RELAY, s.relayUrl)
            .putString(K_BUILTIN_RELAY, BuildConfig.RELAY_URL.trim())
            .putString(K_SECRET, s.secret)
            .putBoolean(K_PAIRED, s.isPaired)
            .putBoolean(K_KEEP, s.keepConnected)
            .putString(K_CODE, s.activeCode)
            .putLong(K_CODE_EXP, s.codeExpiresAt)
            .apply()
    }

    private fun defaultName(): String =
        "${Build.MANUFACTURER.orEmpty()} ${Build.MODEL.orEmpty()}".trim().ifBlank { "Android Camera" }

    private companion object {
        const val K_DEVICE_ID = "device_id"
        const val K_NAME = "device_name"
        const val K_RELAY = "relay_url"
        /** RELAY_URL dari BuildConfig yang terakhir kali ditulis, untuk mendeteksi build dengan URL baru. */
        const val K_BUILTIN_RELAY = "builtin_relay_url"
        const val K_SECRET = "secret"
        const val K_PAIRED = "paired"
        const val K_KEEP = "keep_connected"
        const val K_CODE = "code"
        const val K_CODE_EXP = "code_expires_at"
    }
}
