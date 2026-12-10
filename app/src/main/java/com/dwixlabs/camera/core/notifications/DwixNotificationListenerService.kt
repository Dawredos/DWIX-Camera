package com.dwixlabs.camera.core.notifications

import android.app.KeyguardManager
import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.dwixlabs.camera.core.database.ExcludedNotificationAppDao
import com.dwixlabs.camera.core.datastore.CameraPreferencesDataStore
import com.dwixlabs.camera.core.network.AgentWebSocketClient
import com.dwixlabs.camera.core.network.protocol.Hashing
import com.dwixlabs.camera.core.network.protocol.NotificationSyncDto
import com.dwixlabs.camera.core.pairing.PairingStore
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
    @Inject lateinit var pairingStore: PairingStore
    @Inject lateinit var webSocketClient: AgentWebSocketClient
    @Inject lateinit var json: Json

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        scope.launch { runCatching { forward(posted) } }
    }

    /** Dipakai perintah SYNC_NOTIFICATIONS: kirim ulang notifikasi yang sedang aktif. Mengembalikan jumlah yang dikirim. */
    suspend fun syncActiveNotifications(): Int {
        var sent = 0
        for (sbn in runCatching { activeNotifications }.getOrNull().orEmpty().take(50)) {
            if (forward(sbn)) sent++
        }
        return sent
    }

    private suspend fun forward(posted: StatusBarNotification): Boolean {
        if (posted.packageName == packageName) return false

        val companionPrefs = preferencesDataStore.companionSettings.first()
        if (companionPrefs.syncPaused) return false

        val pairing = pairingStore.current
        if (!pairing.isPaired) return false

        val excluded = excludedAppDao.getExcludedPackages().toSet()
        if (posted.packageName in excluded) return false

        val extras = posted.notification.extras
        val appLabel = runCatching {
            val appInfo = packageManager.getApplicationInfo(posted.packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        }.getOrDefault(posted.packageName)

        // Spesifikasi protokol bagian 6: notifikasi sensitif TIDAK boleh dikirim isinya.
        val keyguardLocked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        val redacted = posted.notification.visibility == Notification.VISIBILITY_SECRET ||
            (posted.notification.visibility == Notification.VISIBILITY_PRIVATE && keyguardLocked)
        val title = if (redacted) null else extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = if (redacted) null else extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()

        val notificationId = Hashing.sha256Hex("${posted.key}:${posted.postTime}").take(24)
        val dto = NotificationSyncDto(
            notificationId = notificationId,
            deviceId = pairing.deviceId,
            packageName = posted.packageName,
            appName = appLabel,
            title = title,
            content = text,
            category = posted.notification.category,
            postedAt = posted.postTime,
            isOngoing = posted.isOngoing,
            isSensitiveRedacted = redacted,
            isRead = false,
        )

        // Hanya terkirim bila WebSocket tersambung; notifikasi tidak disimpan di server mana pun.
        return webSocketClient.sendFrame("NOTIFICATION_SYNC", json.encodeToString(dto))
    }

    companion object {
        @Volatile
        var instance: DwixNotificationListenerService? = null
            private set
    }
}
