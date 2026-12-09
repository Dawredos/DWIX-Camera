package com.dwixlabs.camera.core.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.dwixlabs.camera.core.database.ExcludedNotificationAppDao
import com.dwixlabs.camera.core.datastore.CameraPreferencesDataStore
import com.dwixlabs.camera.core.network.AgentWebSocketClient
import com.dwixlabs.camera.core.network.protocol.NotificationSyncDto
import com.dwixlabs.camera.core.security.AgentKeystoreManager
import com.dwixlabs.camera.data.repository.AgentCompanionRepository
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject

@AndroidEntryPoint
class DwixNotificationListenerService : NotificationListenerService() {

    @Inject lateinit var excludedAppDao: ExcludedNotificationAppDao
    @Inject lateinit var preferencesDataStore: CameraPreferencesDataStore
    @Inject lateinit var companionRepository: AgentCompanionRepository
    @Inject lateinit var webSocketClient: AgentWebSocketClient
    @Inject lateinit var keystoreManager: AgentKeystoreManager
    @Inject lateinit var json: Json

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        if (posted.packageName == packageName) return

        scope.launch {
            val companionPrefs = preferencesDataStore.companionSettings.first()
            if (companionPrefs.syncPaused) return@launch

            val binding = companionRepository.getActiveBinding() ?: return@launch
            if (!binding.isPaired || binding.isRevoked) return@launch

            val excluded = excludedAppDao.getExcludedPackages().toSet()
            if (posted.packageName in excluded) return@launch

            val extras = posted.notification.extras
            val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            val appLabel = runCatching {
                val appInfo = packageManager.getApplicationInfo(posted.packageName, 0)
                packageManager.getApplicationLabel(appInfo).toString()
            }.getOrDefault(posted.packageName)

            val notificationId = keystoreManager.sha256Hex("${posted.key}:${posted.postTime}").take(24)
            val dto = NotificationSyncDto(
                notificationId = notificationId,
                deviceId = binding.deviceId,
                packageName = posted.packageName,
                appName = appLabel,
                title = title,
                content = text,
                category = posted.notification.category,
                postedAt = posted.postTime,
                isOngoing = posted.isOngoing,
                isSensitiveRedacted = false,
                isRead = false,
            )

            webSocketClient.sendFrame("NOTIFICATION_SYNC", json.encodeToString(dto))
            if (!binding.isLocalOnly) {
                runCatching {
                    FirebaseFirestore.getInstance()
                        .collection("users").document(binding.ownerUid)
                        .collection("devices").document(binding.deviceId)
                        .collection("notifications").document(notificationId)
                        .set(dto)
                }
            }
        }
    }
}
