package com.dwixlabs.camera.core.fcm

import com.dwixlabs.camera.core.network.protocol.CommandRequestEnvelopeDto
import com.dwixlabs.camera.data.repository.AgentCompanionRepository
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import javax.inject.Inject

@AndroidEntryPoint
class DwixAgentMessagingService : FirebaseMessagingService() {

    @Inject lateinit var companionRepository: AgentCompanionRepository
    @Inject lateinit var json: Json

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        scope.launch {
            val binding = companionRepository.getActiveBinding() ?: return@launch
            if (!binding.isLocalOnly && binding.isPaired) {
                runCatching {
                    FirebaseFirestore.getInstance()
                        .collection("users").document(binding.ownerUid)
                        .collection("devices").document(binding.deviceId)
                        .update("fcmToken", token)
                }
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val type = data["type"] ?: return
        scope.launch {
            runCatching {
                when (type) {
                    // Gateway menyimpan command di antrean sampai Agent tersambung: sambungkan WebSocket dulu.
                    "WAKE_FOR_COMMAND" -> {
                        companionRepository.ensureConnected()
                        companionRepository.syncTelemetryNow()
                    }
                    "PAIRING_COMPLETED" -> companionRepository.onPairingCompleted(
                        deviceId = data["deviceId"],
                        pairingId = data["pairingId"],
                    )
                    "DEVICE_REVOKED" -> companionRepository.revokeLocally()
                    "COMMAND_DISPATCH" -> {
                        val payload = data["payload"] ?: return@runCatching
                        val envelope = json.decodeFromString<CommandRequestEnvelopeDto>(payload)
                        companionRepository.handleIncomingCommand(envelope)
                    }
                }
            }
        }
    }
}
