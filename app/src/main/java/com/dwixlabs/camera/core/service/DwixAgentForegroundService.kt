package com.dwixlabs.camera.core.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.dwixlabs.camera.R
import com.dwixlabs.camera.core.webrtc.AgentWebRtcManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Mandatory visible Foreground Service used ONLY when an authorized remote Camera
 * or MediaProjection screen-sharing session is active.
 */
@AndroidEntryPoint
class DwixAgentForegroundService : Service() {

    @Inject lateinit var webRtcManager: AgentWebRtcManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_SESSION) {
            webRtcManager.stopSession("NOTIFICATION_STOP")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        ensureChannel()
        val sessionType = intent?.getStringExtra(EXTRA_SESSION_TYPE) ?: "CAMERA"
        val fgType = when {
            sessionType == "SCREEN" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            sessionType != "SCREEN" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            else -> 0
        }

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(sessionType),
            fgType,
        )
        _running.value = true
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        _running.value = false
        super.onDestroy()
    }

    private fun buildNotification(sessionType: String): Notification {
        val stopIntent = Intent(this, DwixAgentForegroundService::class.java).apply {
            action = ACTION_STOP_SESSION
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val label = if (sessionType == "SCREEN") "Remote Screen Sharing Active" else "Remote Camera Stream Active"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_dwix_camera_launcher)
            .setContentTitle("DWIX Camera Companion")
            .setContentText("$label — visible to device owner")
            .setOngoing(true)
            .addAction(0, "Stop Session", stopPending)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Authorized Remote Sessions",
            NotificationManager.IMPORTANCE_LOW,
        )
        mgr.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "dwix_agent_active_session"
        private const val NOTIFICATION_ID = 4401
        const val ACTION_STOP_SESSION = "com.dwixlabs.camera.action.STOP_REMOTE_SESSION"
        const val EXTRA_SESSION_TYPE = "extra_session_type"

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running.asStateFlow()

        /** startForegroundService() bersifat asinkron; tunggu sampai notifikasi benar-benar tampil sebelum membuka kamera/proyeksi. */
        suspend fun awaitRunning(timeoutMs: Long = 3_000L): Boolean =
            withTimeoutOrNull(timeoutMs) { running.first { it } } == true

        fun stop(context: Context) {
            context.stopService(Intent(context, DwixAgentForegroundService::class.java))
        }

        fun start(context: Context, sessionType: String) {
            val intent = Intent(context, DwixAgentForegroundService::class.java).apply {
                putExtra(EXTRA_SESSION_TYPE, sessionType)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
